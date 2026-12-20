package com.denezo.esp;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

/** Ayarlar: config/denezoesp.properties dosyasına kaydedilir. */
public final class EspConfig {
    public static final int MIN_RADIUS = 2, MAX_RADIUS = 64;
    public static final int FPS_RADIUS_CAP = 12;

    public static boolean fpsMode = false;   // false = Tam Kapsam, true = FPS Dostu
    public static int radius = 16;           // Tarama menzili (chunk), 2–64
    public static int tracerWidth = 50;      // Tracer kalınlığı (%), 20–200
    public static int tracerMax = 100;       // En fazla tracer sayısı, 10–200
    public static int tracerRange = 128;     // Tracer menzili (blok), 32–256
    public static int outlineRange = 64;     // Kenar çizgisi menzili (blok), 16–128
    public static int outlineThick = 2;      // Kenar çizgisi kalınlığı, 1–6
    public static int toastSeconds = 5;      // Bildirim ekranda kalma süresi, 2–12
    public static int memoryChunks = 96;     // Hafıza menzili (chunk), 16–128
    public static String serverUrl = "";       // arkadaşlık aktarım sunucusu (ws:// veya wss://)
    public static String friendToken = "";     // bu bilgisayara özel rastgele anahtar (isim kaydını korur)
    public static int voiceVol = 100;          // gelen ses seviyesi %
    public static int voiceMode;               // 0 bas-konuş, 1 açık mikrofon
    public static int voiceGate = 900;         // açık mikrofon eşiği
    public static boolean notifyDm = true, notifyPresence = true, notifyParty = true, nametagSelf = true;
    public static String fakeName = "";      // Name Changer: gösterilecek isim
    public static int knifeStyle = 0;        // 0 Karambit Gece, 1 Karambit Fade, 2 Kelebek Alev, 3 Kelebek Buz
    public static int glintStyle = 1;        // 0 Mor(vanilla), 1 Camgöbeği, 2 Kırmızı, 3 Yeşil, 4 Altın, 5 Pembe
    public static int menuTheme = 1;         // 0 Eski, 1 Athena, 2 Yılbaşı
    public static boolean menuBgOn = true;   // kendi resmini menü arka planı yap
    public static int menuBgDim = 55;        // arka plan karartma (%), 0–90
    public static int listStyle = 0;         // modül listesi: 0 çubuklu, 1 düz, 2 neon
    public static int listColor = 0;         // 0 RGB, 1 Black RGB, 2 Mor, 3 Beyaz
    public static int lyricsOffset = 0;      // şarkı sözü kaydırma (ms), -3000..3000
    public static boolean lyricsInIsland = true;
    public static int fovValue = 110;        // FOV (30–150)
    public static int zoomLevel = 4;         // zoom katsayısı (2–10)
    public static int vmScale = 100, vmX = 0, vmY = 0, vmZ = 0, vmRot = 0; // view model: boyut %, konum, dönüş
    public static int titleArt = 0, titleWave = 100;   // ana menü: 0 Denezo fotoğraf / 1 kendi resmim / 2 çizim, saç dalgası %
    public static boolean titleParticles = true, titleBlink = true;
    public static int swingPct = 100;        // el animasyon hızı (%), 50–250
    public static int optLevel = 1;          // FPS Optimizer: 1 güvenli, 2 agresif
    /** Optimizer'ın değiştirmeden önce sakladığı oyun ayarları (grup kimliği -> değer). */
    public static final java.util.Map<String, String> optOrig = new java.util.HashMap<>();
    /** HUD eleman boyutları (%), Hud.Elem sırasıyla. */
    public static final int[] hudScale = new int[32];
    static { java.util.Arrays.fill(hudScale, 100); }
    public static int gloveStyle = 0;        // 0 Neon, 1 Gece, 2 Alev, 3 Buz
    public static int gloveScale = 100;      // %, 50–200
    public static boolean gloveBoth = true;  // iki el
    public static int notifyScale = 100;
    public static int introStyle = 0;        // 0 Sinematik, 1 Tarama, 2 Glitch
    public static int introSeconds = 3;      // 2–6
    public static int lowHp = 6;             // düşük can eşiği (yarım kalp), 2–10
    public static int radarRange = 48;       // radar menzili (blok), 16–128
    public static int espStyle = 1;          // 0 Dolu, 1 Parıltı, 2 Köşe, 3 Çerçeve
    public static boolean espFade = true;    // uzaktaki kutular solar
    public static int espPulse = 100;        // parıltı hızı (%)
    public static int trickType = 2;         // 0 Karambit, 1 Kelebek, 2 Skin'e göre
    public static int trickAnim = 4;         // 0 Çevir, 1 Fırlat, 2 Oyna, 3 Kombo, 4 Rastgele
    public static int trickStyle = 0;        // 0 Gece, 1 Fade, 2 Alev, 3 Buz
    public static int trickScale = 100;      // %, 50–200
    public static int trickPos = 0;          // 0 sağ, 1 orta, 2 sol
    public static boolean trickAuto = false; // boşta kendiliğinden çevir
    public static int afkMin = 3;            // AFK uyarısı (dakika), 1–15
    public static int durPct = 10;           // dayanıklılık uyarı eşiği (%), 5–30
    public static int snowAmount = 60;       // kar efekti yoğunluğu
    /** HUD elemanı konum ofsetleri: [eleman*2] = dx, [eleman*2+1] = dy. */
    public static final int[] hudOff = new int[64];
    public static int susThreshold = 10;     // Sus chunk puan eşiği
    public static int ugThreshold = 8;       // Yer altı base puan eşiği
    public static int alertSeconds = 20;     // Bildirim sıklığı (sn)
    public static int freecamSpeed = 5;      // 1–10
    public static int skyTheme = 0;          // 0–5

    /** 3 preset: açık modüllerin bit maskesi, -1 = boş. */
    public static final String[] presets = {"", "", ""};

    // ---- Moda göre etkin değerler ----
    public static int effectiveRadius() { return fpsMode ? Math.min(radius, FPS_RADIUS_CAP) : radius; }
    /** Tick başına taranacak chunk sayısı. */
    public static int blockBudget() { return fpsMode ? 4 : 24; }
    /** İki tam tarama turu arası bekleme (tick). */
    public static int cycleCooldown() { return fpsMode ? 100 : 20; }
    public static int entityInterval() { return fpsMode ? 5 : 1; }
    public static int maxBoxes() { return fpsMode ? 3000 : 20000; }
    public static int maxEntities() { return fpsMode ? 300 : 2000; }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("denezoesp.properties");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(f)) {
            p.load(r);
            for (Mod m : Mod.values()) {
                m.on = m.persisted() && Boolean.parseBoolean(p.getProperty("mod." + m.name(), Boolean.toString(m.on)));
            }
            fpsMode = Boolean.parseBoolean(p.getProperty("fpsMode", "false"));
            radius = clamp(geti(p, "radius", 16), MIN_RADIUS, MAX_RADIUS);
            tracerWidth = clamp(geti(p, "tracerWidth", 50), 20, 200);
            tracerMax = clamp(geti(p, "tracerMax", 100), 10, 200);
            tracerRange = clamp(geti(p, "tracerRange", 128), 32, 256);
            outlineRange = clamp(geti(p, "outlineRange", 64), 16, 128);
            outlineThick = clamp(geti(p, "outlineThick", 2), 1, 6);
            toastSeconds = clamp(geti(p, "toastSeconds", 5), 2, 12);
            memoryChunks = clamp(geti(p, "memoryChunks", 96), 16, 128);
            fakeName = p.getProperty("fakeName", "");
            serverUrl = p.getProperty("serverUrl", "").trim();
            friendToken = p.getProperty("friendToken", "").trim();
            voiceVol = clamp(geti(p, "voiceVol", 100), 0, 200);
            voiceMode = clamp(geti(p, "voiceMode", 0), 0, 1);
            voiceGate = clamp(geti(p, "voiceGate", 900), 200, 4000);
            notifyDm = Boolean.parseBoolean(p.getProperty("notifyDm", "true"));
            notifyPresence = Boolean.parseBoolean(p.getProperty("notifyPresence", "true"));
            notifyParty = Boolean.parseBoolean(p.getProperty("notifyParty", "true"));
            nametagSelf = Boolean.parseBoolean(p.getProperty("nametagSelf", "true"));
            knifeStyle = clamp(geti(p, "knifeStyle", 0), 0, 3);
            glintStyle = clamp(geti(p, "glintStyle", 1), 0, 5);
            menuTheme = clamp(geti(p, "menuTheme", 1), 0, Theme.count() - 1);
            menuBgOn = Boolean.parseBoolean(p.getProperty("menuBgOn", "true"));
            menuBgDim = clamp(geti(p, "menuBgDim", 55), 0, 90);
            listStyle = clamp(geti(p, "listStyle", 0), 0, 2);
            listColor = clamp(geti(p, "listColor", 0), 0, 3);
            lyricsOffset = clamp(geti(p, "lyricsOffset", 0), -3000, 3000);
            lyricsInIsland = Boolean.parseBoolean(p.getProperty("lyricsInIsland", "true"));
            fovValue = clamp(geti(p, "fovValue", 110), 30, 150);
            zoomLevel = clamp(geti(p, "zoomLevel", 4), 2, 10);
            swingPct = clamp(geti(p, "swingPct", 100), 5, 250);
            titleArt = clamp(geti(p, "titleArt", 0), 0, 2);
            titleWave = clamp(geti(p, "titleWave", 100), 0, 200);
            titleParticles = Boolean.parseBoolean(p.getProperty("titleParticles", "true"));
            titleBlink = Boolean.parseBoolean(p.getProperty("titleBlink", "true"));
            vmScale = clamp(geti(p, "vmScale", 100), 20, 250);
            vmX = clamp(geti(p, "vmX", 0), -100, 100);
            vmY = clamp(geti(p, "vmY", 0), -100, 100);
            vmZ = clamp(geti(p, "vmZ", 0), -100, 100);
            vmRot = clamp(geti(p, "vmRot", 0), -180, 180);
            snowAmount = clamp(geti(p, "snowAmount", 60), 10, 200);
            optLevel = clamp(geti(p, "optLevel", 1), 1, 2);
            optOrig.clear();
            for (String k : p.stringPropertyNames()) if (k.startsWith("orig.")) optOrig.put(k.substring(5), p.getProperty(k));
            for (int i = 0; i < hudScale.length; i++) hudScale[i] = clamp(geti(p, "hudScale" + i, 100), 50, 200);
            gloveStyle = clamp(geti(p, "gloveStyle", 0), 0, 3);
            gloveScale = clamp(geti(p, "gloveScale", 100), 50, 200);
            gloveBoth = Boolean.parseBoolean(p.getProperty("gloveBoth", "true"));
            introStyle = clamp(geti(p, "introStyle", 0), 0, 2);
            introSeconds = clamp(geti(p, "introSeconds", 3), 2, 6);
            lowHp = clamp(geti(p, "lowHp", 6), 2, 10);
            durPct = clamp(geti(p, "durPct", 10), 5, 30);
            radarRange = clamp(geti(p, "radarRange", 48), 16, 128);
            afkMin = clamp(geti(p, "afkMin", 3), 1, 15);
            espStyle = clamp(geti(p, "espStyle", 1), 0, 3);
            espFade = Boolean.parseBoolean(p.getProperty("espFade", "true"));
            espPulse = clamp(geti(p, "espPulse", 100), 50, 250);
            trickType = clamp(geti(p, "trickType", 2), 0, 2);
            trickAnim = clamp(geti(p, "trickAnim", 4), 0, 4);
            trickStyle = clamp(geti(p, "trickStyle", 0), 0, 3);
            trickScale = clamp(geti(p, "trickScale", 100), 50, 200);
            trickPos = clamp(geti(p, "trickPos", 0), 0, 2);
            trickAuto = Boolean.parseBoolean(p.getProperty("trickAuto", "false"));
            for (int i = 0; i < hudOff.length; i++) hudOff[i] = clamp(geti(p, "hudOff" + i, 0), -3000, 3000);
            for (Mod m : Mod.values()) {
                m.alpha = clamp(geti(p, "alpha." + m.name(), m.alpha), 20, 220);
                m.size = clamp(geti(p, "size." + m.name(), m.size), 50, 110);
                m.colorIdx = clamp(geti(p, "color." + m.name(), m.colorIdx), 0, Mod.PALETTE.length - 1);
                m.tracer = Boolean.parseBoolean(p.getProperty("tracer." + m.name(), "true"));
            }
            susThreshold = clamp(geti(p, "susThreshold", 10), 3, 60);
            ugThreshold = clamp(geti(p, "ugThreshold", 8), 2, 40);
            alertSeconds = clamp(geti(p, "alertSeconds", 20), 5, 120);
            freecamSpeed = clamp(geti(p, "freecamSpeed", 5), 1, 10);
            skyTheme = clamp(geti(p, "skyTheme", 0), 0, Sky.count() - 1);
            for (int i = 0; i < 3; i++) {
                String v = p.getProperty("preset" + i, "");
                presets[i] = v.startsWith("#") ? v : "";
            }
            CustomBlocks.setAll(p.getProperty("customBlocks", ""));
            Waypoints.load(p.getProperty("waypoints", ""));
        } catch (Exception ignored) {
            // Bozuk dosya: varsayılanlarla devam
        }
    }

    public static void save() {
        Properties p = new Properties();
        for (Mod m : Mod.values()) p.setProperty("mod." + m.name(), Boolean.toString(m.persisted() && m.on));
        p.setProperty("fpsMode", Boolean.toString(fpsMode));
        p.setProperty("radius", Integer.toString(radius));
        p.setProperty("tracerWidth", Integer.toString(tracerWidth));
        p.setProperty("tracerMax", Integer.toString(tracerMax));
        p.setProperty("tracerRange", Integer.toString(tracerRange));
        p.setProperty("outlineRange", Integer.toString(outlineRange));
        p.setProperty("outlineThick", Integer.toString(outlineThick));
        p.setProperty("toastSeconds", Integer.toString(toastSeconds));
        p.setProperty("memoryChunks", Integer.toString(memoryChunks));
        p.setProperty("fakeName", fakeName);
        p.setProperty("serverUrl", serverUrl);
        p.setProperty("friendToken", friendToken);
        p.setProperty("voiceVol", Integer.toString(voiceVol));
        p.setProperty("voiceMode", Integer.toString(voiceMode));
        p.setProperty("voiceGate", Integer.toString(voiceGate));
        p.setProperty("notifyDm", Boolean.toString(notifyDm));
        p.setProperty("notifyPresence", Boolean.toString(notifyPresence));
        p.setProperty("notifyParty", Boolean.toString(notifyParty));
        p.setProperty("nametagSelf", Boolean.toString(nametagSelf));
        p.setProperty("knifeStyle", Integer.toString(knifeStyle));
        p.setProperty("glintStyle", Integer.toString(glintStyle));
        p.setProperty("menuTheme", Integer.toString(menuTheme));
        p.setProperty("menuBgOn", Boolean.toString(menuBgOn));
        p.setProperty("menuBgDim", Integer.toString(menuBgDim));
        p.setProperty("listStyle", Integer.toString(listStyle));
        p.setProperty("listColor", Integer.toString(listColor));
        p.setProperty("lyricsOffset", Integer.toString(lyricsOffset));
        p.setProperty("lyricsInIsland", Boolean.toString(lyricsInIsland));
        p.setProperty("fovValue", Integer.toString(fovValue));
        p.setProperty("zoomLevel", Integer.toString(zoomLevel));
        p.setProperty("swingPct", Integer.toString(swingPct));
        p.setProperty("titleArt", Integer.toString(titleArt));
        p.setProperty("titleWave", Integer.toString(titleWave));
        p.setProperty("titleParticles", Boolean.toString(titleParticles));
        p.setProperty("titleBlink", Boolean.toString(titleBlink));
        p.setProperty("vmScale", Integer.toString(vmScale));
        p.setProperty("vmX", Integer.toString(vmX));
        p.setProperty("vmY", Integer.toString(vmY));
        p.setProperty("vmZ", Integer.toString(vmZ));
        p.setProperty("vmRot", Integer.toString(vmRot));
        p.setProperty("snowAmount", Integer.toString(snowAmount));
        p.setProperty("optLevel", Integer.toString(optLevel));
        for (var e : optOrig.entrySet()) p.setProperty("orig." + e.getKey(), e.getValue());
        for (int i = 0; i < hudScale.length; i++) p.setProperty("hudScale" + i, Integer.toString(hudScale[i]));
        p.setProperty("gloveStyle", Integer.toString(gloveStyle));
        p.setProperty("gloveScale", Integer.toString(gloveScale));
        p.setProperty("gloveBoth", Boolean.toString(gloveBoth));
        p.setProperty("introStyle", Integer.toString(introStyle));
        p.setProperty("introSeconds", Integer.toString(introSeconds));
        p.setProperty("lowHp", Integer.toString(lowHp));
        p.setProperty("durPct", Integer.toString(durPct));
        p.setProperty("radarRange", Integer.toString(radarRange));
        p.setProperty("afkMin", Integer.toString(afkMin));
        p.setProperty("espStyle", Integer.toString(espStyle));
        p.setProperty("espFade", Boolean.toString(espFade));
        p.setProperty("espPulse", Integer.toString(espPulse));
        p.setProperty("trickType", Integer.toString(trickType));
        p.setProperty("trickAnim", Integer.toString(trickAnim));
        p.setProperty("trickStyle", Integer.toString(trickStyle));
        p.setProperty("trickScale", Integer.toString(trickScale));
        p.setProperty("trickPos", Integer.toString(trickPos));
        p.setProperty("trickAuto", Boolean.toString(trickAuto));
        for (int i = 0; i < hudOff.length; i++) p.setProperty("hudOff" + i, Integer.toString(hudOff[i]));
        p.setProperty("waypoints", Waypoints.serialize());
        for (Mod m : Mod.values()) {
            p.setProperty("alpha." + m.name(), Integer.toString(m.alpha));
            p.setProperty("size." + m.name(), Integer.toString(m.size));
            p.setProperty("color." + m.name(), Integer.toString(m.colorIdx));
            p.setProperty("tracer." + m.name(), Boolean.toString(m.tracer));
        }
        p.setProperty("susThreshold", Integer.toString(susThreshold));
        p.setProperty("ugThreshold", Integer.toString(ugThreshold));
        p.setProperty("alertSeconds", Integer.toString(alertSeconds));
        p.setProperty("freecamSpeed", Integer.toString(freecamSpeed));
        p.setProperty("skyTheme", Integer.toString(skyTheme));
        for (int i = 0; i < 3; i++) p.setProperty("preset" + i, presets[i]);
        p.setProperty("customBlocks", CustomBlocks.joined());
        try {
            Files.createDirectories(file().getParent());
            try (Writer w = Files.newBufferedWriter(file())) {
                p.store(w, "DenezoEsp");
            }
        } catch (Exception ignored) {
        }
    }

    private static int geti(Properties p, String k, int def) {
        try { return Integer.parseInt(p.getProperty(k, Integer.toString(def))); }
        catch (NumberFormatException e) { return def; }
    }

    public static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private EspConfig() {}
}
