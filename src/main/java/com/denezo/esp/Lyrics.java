package com.denezo.esp;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Zamanlı şarkı sözleri (LRC). LRCLIB'den (lrclib.net, ücretsiz, anahtarsız) arka planda getirilir.
 * Sadece şarkı adı / sanatçı gönderilir. Sonuçlar bellekte tutulur.
 */
public final class Lyrics {
    public record Line(long ms, String text) {}

    public static volatile List<Line> lines = List.of();
    public static volatile String status = "";

    private static volatile String key = "";
    private static final Pattern TS = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)]");

    private Lyrics() {}

    /** Şarkı değiştiyse aramayı başlatır (ucuz: her karede çağrılabilir). */
    public static void update(String title, String artist, double duration) {
        String k = title + "\u0001" + artist;
        if (k.equals(key)) return;
        key = k;
        lines = List.of();
        if (title.isEmpty()) {
            status = "";
            return;
        }
        status = "Sözler aranıyor...";
        Thread t = new Thread(() -> fetch(k, title, artist, duration), "DenezoEsp-Lyrics");
        t.setDaemon(true);
        t.start();
    }

    /** Verilen saniyede söylenen satırın indeksi (-1 = henüz başlamadı). */
    public static int index(double posSec) {
        List<Line> l = lines;
        long ms = (long) (posSec * 1000) + EspConfig.lyricsOffset;
        int idx = -1;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).ms() <= ms) idx = i;
            else break;
        }
        return idx;
    }

    // ------------------------------------------------------------ getirme

    private static void fetch(String k, String rawTitle, String rawArtist, double duration) {
        String artist = rawArtist.replaceAll("(?i)\\s*-\\s*topic$", "").trim();
        String title = clean(rawTitle);
        if (title.contains(" - ")) {
            String[] sp = title.split(" - ", 2);
            artist = sp[0].trim();
            title = sp[1].trim();
        }
        try {
            String synced = null;
            // 1) tam eşleşme
            String body = http("https://lrclib.net/api/get?track_name=" + enc(title) + "&artist_name=" + enc(artist)
                    + (duration > 0 ? "&duration=" + (int) Math.round(duration) : ""));
            if (body != null) synced = syncedOf(JsonParser.parseString(body));
            // 2) arama
            if (synced == null) {
                body = http("https://lrclib.net/api/search?track_name=" + enc(title)
                        + (artist.isEmpty() ? "" : "&artist_name=" + enc(artist)));
                synced = firstSynced(body);
            }
            if (synced == null) {
                body = http("https://lrclib.net/api/search?q=" + enc((artist + " " + title).trim()));
                synced = firstSynced(body);
            }
            if (!key.equals(k)) return; // şarkı değişmiş
            if (synced == null) {
                status = "Bu şarkı için zamanlı söz bulunamadı";
                return;
            }
            List<Line> parsed = parse(synced);
            lines = parsed;
            status = parsed.isEmpty() ? "Bu şarkı için zamanlı söz bulunamadı" : "";
        } catch (Exception e) {
            if (key.equals(k)) status = "Sözler alınamadı (internet?)";
        }
    }

    private static String clean(String t) {
        String s = t.replaceAll("(?i)[\\(\\[][^\\)\\]]*(official|video|audio|lyrics?|visuali[sz]er|hd|4k|mv|clip|remaster)[^\\)\\]]*[\\)\\]]", "");
        s = s.replaceAll("(?i)\\b(official\\s+)?(music\\s+)?(video|audio|lyrics?)\\b", "");
        return s.replaceAll("\\s{2,}", " ").trim();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String syncedOf(JsonElement e) {
        if (e == null || !e.isJsonObject()) return null;
        JsonObject o = e.getAsJsonObject();
        if (o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()) {
            String s = o.get("syncedLyrics").getAsString();
            if (!s.isBlank()) return s;
        }
        return null;
    }

    private static String firstSynced(String body) {
        if (body == null) return null;
        JsonElement e = JsonParser.parseString(body);
        if (!e.isJsonArray()) return null;
        JsonArray a = e.getAsJsonArray();
        for (JsonElement x : a) {
            String s = syncedOf(x);
            if (s != null) return s;
        }
        return null;
    }

    private static String http(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "DenezoEsp/1.0 (Minecraft Fabric mod)");
        if (c.getResponseCode() != 200) return null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        }
    }

    static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\n")) {
            Matcher m = TS.matcher(raw);
            List<Long> stamps = new ArrayList<>();
            int end = 0;
            while (m.find()) {
                if (m.start() != end) break;
                stamps.add((long) ((Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2))) * 1000));
                end = m.end();
            }
            if (stamps.isEmpty()) continue;
            String text = raw.substring(end).trim();
            for (long ms : stamps) out.add(new Line(ms, text));
        }
        out.sort((a, b) -> Long.compare(a.ms(), b.ms()));
        return out;
    }
}
