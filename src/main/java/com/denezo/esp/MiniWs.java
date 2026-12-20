package com.denezo.esp;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Minik WebSocket istemcisi (sadece java.base). Oyunun gömülü Java'sında java.net.http olmayabileceği için
 * kendi çerçeve okuyucu/yazıcımı yazdım. ws:// ve wss:// desteklenir.
 */
public final class MiniWs {
    public interface Listener {
        void onText(String text);
        void onBinary(byte[] data);
        void onClose(String reason);
    }

    private static final SecureRandom RNG = new SecureRandom();
    private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

    private final Socket sock;
    private final InputStream in;
    private final OutputStream out;
    private final Listener listener;
    private volatile boolean open = true;

    private MiniWs(Socket s, InputStream in, OutputStream out, Listener l) {
        this.sock = s;
        this.in = in;
        this.out = out;
        this.listener = l;
    }

    public boolean isOpen() { return open; }

    public static MiniWs connect(String url, Listener l) throws IOException {
        URI u = URI.create(url.trim());
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
        boolean tls = scheme.equals("wss");
        if (!tls && !scheme.equals("ws")) throw new IOException("Adres ws:// veya wss:// ile başlamalı");
        String host = u.getHost();
        if (host == null) throw new IOException("Geçersiz adres");
        int port = u.getPort() > 0 ? u.getPort() : (tls ? 443 : 80);
        String path = (u.getRawPath() == null || u.getRawPath().isEmpty()) ? "/" : u.getRawPath();
        if (u.getRawQuery() != null) path += "?" + u.getRawQuery();

        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(host, port), 8000);
        raw.setTcpNoDelay(true);
        Socket s = raw;
        if (tls) {
            SSLSocket ss = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, host, port, true);
            ss.startHandshake();
            s = ss;
        }
        s.setSoTimeout(10000);
        InputStream in = s.getInputStream();
        OutputStream out = s.getOutputStream();

        byte[] kb = new byte[16];
        RNG.nextBytes(kb);
        String key = Base64.getEncoder().encodeToString(kb);
        String req = "GET " + path + " HTTP/1.1\r\nHost: " + host + ":" + port + "\r\nUpgrade: websocket\r\n"
                + "Connection: Upgrade\r\nSec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n\r\n";
        out.write(req.getBytes(StandardCharsets.ISO_8859_1));
        out.flush();

        // yanıt başlıkları
        StringBuilder head = new StringBuilder();
        int b, state = 0;
        while ((b = in.read()) != -1) {
            head.append((char) b);
            if (b == '\r' && (state == 0 || state == 2)) state++;
            else if (b == '\n' && (state == 1 || state == 3)) state++;
            else state = 0;
            if (state == 4) break;
            if (head.length() > 8192) throw new IOException("Geçersiz yanıt");
        }
        String h = head.toString();
        if (!h.startsWith("HTTP/1.1 101")) throw new IOException("Sunucu WebSocket'i kabul etmedi");
        try {
            String accept = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-1").digest((key + GUID).getBytes(StandardCharsets.ISO_8859_1)));
            if (!h.toLowerCase().contains(accept.toLowerCase())) throw new IOException("Sunucu doğrulanamadı");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        s.setSoTimeout(0);

        MiniWs ws = new MiniWs(s, in, out, l);
        Thread t = new Thread(ws::readLoop, "DenezoEsp-WS");
        t.setDaemon(true);
        t.start();
        return ws;
    }

    private void readLoop() {
        String reason = "bağlantı koptu";
        ByteArrayOutputStream frag = new ByteArrayOutputStream();
        int fragOp = 0;
        try {
            DataInputStream d = new DataInputStream(in);
            while (open) {
                int b0 = d.readUnsignedByte();
                boolean fin = (b0 & 0x80) != 0;
                int op = b0 & 0x0F;
                int b1 = d.readUnsignedByte();
                boolean masked = (b1 & 0x80) != 0;
                long len = b1 & 0x7F;
                if (len == 126) len = d.readUnsignedShort();
                else if (len == 127) len = d.readLong();
                if (len < 0 || len > (1 << 20)) throw new IOException("çerçeve çok büyük");
                byte[] mask = null;
                if (masked) { mask = new byte[4]; d.readFully(mask); }
                byte[] p = new byte[(int) len];
                d.readFully(p);
                if (mask != null) for (int i = 0; i < p.length; i++) p[i] ^= mask[i & 3];

                switch (op) {
                    case 8 -> { reason = "sunucu kapattı"; open = false; }
                    case 9 -> sendFrame(10, p);
                    case 10 -> { }
                    default -> {
                        if (op == 1 || op == 2) { frag.reset(); fragOp = op; }
                        frag.write(p);
                        if (frag.size() > (1 << 20)) throw new IOException("mesaj çok büyük");
                        if (fin) {
                            byte[] all = frag.toByteArray();
                            frag.reset();
                            if (fragOp == 1) listener.onText(new String(all, StandardCharsets.UTF_8));
                            else listener.onBinary(all);
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            if (open) reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        } finally {
            open = false;
            try { sock.close(); } catch (IOException ignored) { }
            listener.onClose(reason);
        }
    }

    private synchronized void sendFrame(int op, byte[] p) throws IOException {
        byte[] mask = new byte[4];
        RNG.nextBytes(mask);
        ByteArrayOutputStream h = new ByteArrayOutputStream(p.length + 14);
        h.write(0x80 | op);
        if (p.length < 126) h.write(0x80 | p.length);
        else if (p.length < 65536) { h.write(0x80 | 126); h.write(p.length >> 8); h.write(p.length); }
        else {
            h.write(0x80 | 127);
            for (int i = 7; i >= 0; i--) h.write((int) (((long) p.length) >> (8 * i)));
        }
        h.write(mask);
        for (int i = 0; i < p.length; i++) h.write(p[i] ^ mask[i & 3]);
        out.write(h.toByteArray());
        out.flush();
    }

    public boolean sendText(String s) {
        try {
            if (open) sendFrame(1, s.getBytes(StandardCharsets.UTF_8));
            return open;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    public boolean sendBinary(byte[] b) {
        try {
            if (open) sendFrame(2, b);
            return open;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    public void close() {
        open = false;
        try { sock.close(); } catch (IOException ignored) { }
    }
}
