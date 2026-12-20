package com.denezo.esp;

import java.util.HashMap;
import java.util.Map;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

/**
 * Sesli parti: 16 kHz mono, µ-law (G.711) ile sıkıştırılmış 20 ms'lik paketler.
 * Mikrofon SADECE parti içindeyken ve Ses açıkken dinlenir; konuşma tuşu (PTT) basılıyken veya
 * "açık mikrofon" modunda eşik üstünde ses varken gönderilir. Ses sunucuya kaydedilmez, sadece partiye iletilir.
 */
public final class Voice {
    private Voice() {}

    private static final AudioFormat FMT = new AudioFormat(16000f, 16, 1, true, false);
    private static final int FRAME = 320;      // 20 ms = 320 örnek = 640 bayt

    public static volatile boolean pttDown;
    public static volatile boolean transmitting;
    public static volatile boolean micReady;
    public static volatile String status = "Kapalı";
    public static volatile int volume = 100;   // %
    public static volatile int mode;           // 0 bas-konuş, 1 açık mikrofon
    public static volatile int gate = 900;     // açık mikrofon eşiği (RMS)
    public static final long[] heard = new long[64];   // idx -> son ses zamanı (ms)

    private static volatile boolean wanted;
    private static Thread capThread;
    private static final Map<Integer, SourceDataLine> LINES = new HashMap<>();
    private static final Map<Integer, Long> LAST_USE = new HashMap<>();

    /** Her tick: mikrofon isteniyor mu? (Ses açık + partidesin + bağlısın) */
    public static synchronized void update(boolean enable) {
        wanted = enable;
        if (enable && (capThread == null || !capThread.isAlive())) {
            capThread = new Thread(Voice::captureLoop, "DenezoEsp-Mic");
            capThread.setDaemon(true);
            capThread.start();
        }
        if (!enable) closeLines();
    }

    public static boolean speaking(int idx) {
        return idx >= 0 && idx < heard.length && System.currentTimeMillis() - heard[idx] < 350;
    }

    // ------------------------------------------------------------ yakalama

    private static void captureLoop() {
        TargetDataLine line = null;
        try {
            line = (TargetDataLine) AudioSystem.getLine(new DataLine.Info(TargetDataLine.class, FMT));
            line.open(FMT, FRAME * 2 * 8);
            line.start();
            micReady = true;
            status = "Mikrofon hazır";
            byte[] buf = new byte[FRAME * 2];
            byte[] enc = new byte[FRAME + 1];
            while (wanted) {
                int n = 0;
                while (n < buf.length && wanted) {
                    int r = line.read(buf, n, buf.length - n);
                    if (r <= 0) break;
                    n += r;
                }
                if (n < buf.length) continue;
                boolean send;
                if (mode == 0) send = pttDown;
                else send = rms(buf) > gate;
                transmitting = send;
                if (send) {
                    enc[0] = 1;
                    for (int i = 0; i < FRAME; i++) {
                        short s = (short) ((buf[2 * i] & 0xFF) | (buf[2 * i + 1] << 8));
                        enc[i + 1] = encode(s);
                    }
                    Net.sendVoice(enc);
                }
            }
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            status = "Mikrofon açılamadı";
        } finally {
            if (line != null) {
                line.stop();
                line.close();
            }
            micReady = false;
            transmitting = false;
            if (!status.startsWith("Mikrofon açılamadı")) status = "Kapalı";
        }
    }

    private static double rms(byte[] b) {
        double sum = 0;
        for (int i = 0; i < b.length; i += 2) {
            short s = (short) ((b[i] & 0xFF) | (b[i + 1] << 8));
            sum += (double) s * s;
        }
        return Math.sqrt(sum / (b.length / 2.0));
    }

    // ------------------------------------------------------------ çalma

    /** Ağ iş parçacığından çağrılır: bir partideşin ses paketi geldi. */
    public static void play(int idx, byte[] ulaw) {
        if (!wanted || ulaw.length == 0) return;
        if (idx >= 0 && idx < heard.length) heard[idx] = System.currentTimeMillis();
        SourceDataLine line;
        synchronized (LINES) {
            line = LINES.get(idx);
            if (line == null) {
                try {
                    line = AudioSystem.getSourceDataLine(FMT);
                    line.open(FMT, 16000 * 2 / 4);
                    line.start();
                    LINES.put(idx, line);
                } catch (LineUnavailableException | IllegalArgumentException e) {
                    return;
                }
            }
            LAST_USE.put(idx, System.currentTimeMillis());
        }
        byte[] pcm = new byte[ulaw.length * 2];
        float vol = Math.max(0, volume) / 100f;
        for (int i = 0; i < ulaw.length; i++) {
            int s = Math.round(decode(ulaw[i]) * vol);
            s = Math.max(-32768, Math.min(32767, s));
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
        if (line.available() >= pcm.length) line.write(pcm, 0, pcm.length);
    }

    private static void closeLines() {
        synchronized (LINES) {
            for (SourceDataLine l : LINES.values()) {
                l.stop();
                l.close();
            }
            LINES.clear();
            LAST_USE.clear();
        }
    }

    // ------------------------------------------------------------ µ-law (G.711)

    private static final int BIAS = 0x84, CLIP = 32635;

    static byte encode(short pcm) {
        int sign = (pcm >> 8) & 0x80;
        int s = pcm;
        if (sign != 0) s = -s;
        if (s > CLIP) s = CLIP;
        s += BIAS;
        int exp = 7;
        for (int mask = 0x4000; (s & mask) == 0 && exp > 0; exp--, mask >>= 1) { }
        int mant = (s >> (exp + 3)) & 0x0F;
        return (byte) ~(sign | (exp << 4) | mant);
    }

    static int decode(byte u) {
        int v = ~u & 0xFF;
        int sign = v & 0x80, exp = (v >> 4) & 7, mant = v & 0x0F;
        int s = ((mant << 3) + BIAS) << exp;
        s -= BIAS;
        return sign != 0 ? -s : s;
    }
}
