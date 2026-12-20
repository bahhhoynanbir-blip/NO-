package com.denezo.esp;

import net.minecraft.client.KeyMapping;

/** Menüdeki her kart bir modüldür. Aç/kapa durumu ve modüle özel görsel ayarlar burada tutulur. */
public enum Mod {
    STORAGE("Depo ESP", Cat.ESP),
    BASE("Üs ESP", Cat.ESP),
    SPAWNER("Spawner ESP", Cat.ESP),
    CPVP("CPVP ESP", Cat.ESP),
    ENTITIES("Varlık ESP", Cat.ESP),
    CUSTOM("Özel Blok ESP", Cat.ESP),
    SUS_CHUNK("Sus Chunk", Cat.WORLD),
    UNDERGROUND("Yer Altı Base", Cat.WORLD),
    VOIDS("Boşluk Bulucu", Cat.WORLD),
    WAYPOINTS("Waypoint", Cat.WORLD),
    CHUNKBORDER("Chunk Sınırı", Cat.WORLD),
    ALERTS("Bildirim", Cat.WORLD),
    MEMORY("Hafıza", Cat.WORLD),
    FREECAM("Free Cam", Cat.VIEW),
    OVERLAY("Blok Overlay", Cat.VIEW),
    SKYBOX("Skybox", Cat.VIEW),
    TRACERS("Tracer (ok)", Cat.VIEW),
    OUTLINE("Kenar Çizgisi", Cat.VIEW),
    FULLBRIGHT("Fullbright", Cat.VIEW),
    FOV("FOV Değiştirici", Cat.VIEW),
    ZOOM("Zoom", Cat.VIEW),
    HUDLIST("Modül Listesi", Cat.HUD),
    ISLAND("Dynamic Island", Cat.HUD),
    LYRICS("Şarkı Sözleri", Cat.HUD),
    INFO("Bilgi HUD", Cat.HUD),
    ARMOR("Zırh HUD", Cat.HUD),
    KEYS("Tuş Göstergesi", Cat.HUD),
    EFFECTS("Efekt HUD", Cat.HUD),
    COUNTER("Sayaç HUD", Cat.HUD),
    SNOW("Kar Efekti", Cat.HUD),
    NAMECHANGER("Name Changer", Cat.MISC),
    KARAMBIT("Bıçak Skin", Cat.MISC),
    GLINT("Enchant Glint", Cat.MISC),
    SWING("El Hızı", Cat.MISC),
    SPRINT("Otomatik Koşu", Cat.MISC),
    OPTIMIZER("FPS Optimizer (hepsi)", Cat.OPT),
    OPT_PARTICLES("Parçacık Kıs", Cat.OPT),
    OPT_CLOUDS("Bulut Kapat", Cat.OPT),
    OPT_SHADOWS("Gölge Kapat", Cat.OPT),
    OPT_DISTANCE("Mesafe Optimizasyonu", Cat.OPT),
    OPT_FRAMERATE("FPS Sınırını Kaldır", Cat.OPT),
    OPT_BIOME("Biyom Geçişi Kapat", Cat.OPT),
    NOTIFY("Açma Animasyonu", Cat.HUD),
    GLOVES("CS Eldiven (HUD)", Cat.MISC),
    NO_BOB("Yürüme Sarsıntısı Kapat", Cat.VIEW),
    NO_TILT("Hasar Sarsıntısı Kapat", Cat.VIEW),
    CALM_FOV("FOV Efekti Kapat", Cat.VIEW),
    NO_DARK("Ekran Efektleri Kapat", Cat.VIEW),
    NO_FLASH("Şimşek Parlaması Kapat", Cat.VIEW),
    INTRO("Açılış Sahnesi", Cat.HUD),
    COMPASS("Pusula", Cat.HUD),
    DEATHPOINT("Ölüm Noktası", Cat.WORLD),
    LOWHP("Düşük Can Uyarısı", Cat.HUD),
    DURABILITY("Dayanıklılık Uyarısı", Cat.MISC),
    RADAR("Radar", Cat.HUD),
    CLOCK("Saat HUD", Cat.HUD),
    SPEED("Hız HUD", Cat.HUD),
    ITEMCOUNT("Eşya Sayacı", Cat.HUD),
    NO_AUTOJUMP("Otomatik Zıplama Kapat", Cat.MISC),
    TOGGLE_SNEAK("Eğilme Toggle", Cat.MISC),
    CHAT_FADE("Şeffaf Sohbet", Cat.MISC),
    COORDS("Koordinat HUD", Cat.HUD),
    FPSHUD("FPS HUD", Cat.HUD),
    PINGHUD("Ping HUD", Cat.HUD),
    RAM("RAM HUD", Cat.HUD),
    HEALTH("Can/Açlık HUD", Cat.HUD),
    PLAYERLIST("Yakın Oyuncular", Cat.HUD),
    TARGET("Hedef HUD", Cat.HUD),
    WATERMARK("Filigran", Cat.HUD),
    BLOCKINFO("Blok Bilgisi", Cat.HUD),
    FRAMEGRAPH("FPS Grafiği", Cat.HUD),
    LIGHT("Işık Seviyesi", Cat.HUD),
    CROSSHAIR("Nişangâh Noktası", Cat.VIEW),
    SCREEN_GLOW("Ekran Parıltısı", Cat.VIEW),
    SCREEN_TINT("Renk Filtresi", Cat.VIEW),
    COPYCOORD("Koordinat Kopyala", Cat.MISC),
    QUICKWP("Hızlı Waypoint", Cat.MISC),
    AFK("AFK Uyarısı", Cat.MISC),
    HOTBARNUM("Hotbar Numaraları", Cat.HUD),
    SUBTITLES("Altyazı Aç", Cat.MISC),
    REDUCED_DEBUG("Debug Sadeleştir", Cat.MISC),
    CHAT_SMALL("Sohbet Küçült", Cat.MISC),
    TEXT_BG("Yazı Arka Planı Kapat", Cat.MISC),
    GLINT_OFF("Büyü Parıltısı Kapat", Cat.VIEW),
    DISTORTION_OFF("Bozulma Efekti Kapat", Cat.VIEW),
    SENS_LOW("Düşük Hassasiyet", Cat.MISC),
    MUTE_MUSIC("Müzik Kapat", Cat.MISC),
    MUTE_WEATHER("Hava Sesi Kapat", Cat.MISC),
    MUTE_AMBIENT("Ortam Sesi Kapat", Cat.MISC),
    TOGGLE_SPRINT("Koşu Toggle", Cat.MISC),
    RAW_INPUT("Ham Fare Girişi", Cat.MISC),
    DISCRETE_SCROLL("Ayrık Kaydırma", Cat.MISC),
    ESP_VISUALS("ESP Görsel Stili", Cat.VIEW),
    KNIFE_TRICKS("Bıçak Çevirme", Cat.MISC),
    HITRING("Vuruş Halkası", Cat.VIEW),
    STOPWATCH("Kronometre", Cat.HUD),
    FRIENDS("Arkadaşlık Sistemi", Cat.MISC),
    VOICE("Sesli Parti", Cat.MISC),
    NAMETAG("Mod Simgesi (Nametag)", Cat.VIEW),
    PARTYHUD("Parti HUD", Cat.HUD),
    AUTOJOIN("Otomatik Giriş ve Yeniden Bağlan", Cat.MISC),
    VIEWMODEL("Eşya Boyutu ve View Model", Cat.COSMETIC),
    TITLEMENU("Denezo Ana Menü", Cat.MISC);

    public enum Cat {
        ESP("ESP"), WORLD("Dünya"), VIEW("Görüş"), HUD("HUD"), MISC("Diğer"), OPT("Optimize"), COSMETIC("Kozmetik");
        public final String label;
        Cat(String label) { this.label = label; }
    }

    /** Modül başına renk seçenekleri (0 = modülün varsayılan rengi). */
    public static final int[] PALETTE = {0, 0xFF3030, 0xFF9A00, 0xFFE000, 0x30FF60, 0x00E5FF,
            0x3070FF, 0xB040FF, 0xFF40C0, 0xFFFFFF, -1, -2};
    /** -1 = RGB (gökkuşağı), -2 = Black RGB (koyu, nabız atan gökkuşağı). */
    public static final String[] PALETTE_NAMES = {"Varsayılan", "Kırmızı", "Turuncu", "Sarı", "Yeşil",
            "Camgöbeği", "Mavi", "Mor", "Pembe", "Beyaz", "RGB", "Black RGB"};

    public final String label;
    public final Cat cat;
    public boolean on = false;
    public KeyMapping key;

    // ---- Modüle özel görsel ayarlar ----
    public int alpha = 80;       // opaklık 20–220
    public int size = 100;       // kutu boyutu % 50–110
    public int colorIdx = 0;     // PALETTE indeksi
    public boolean tracer = true; // bu modülün hedeflerine ok çizilsin mi

    Mod(String label, Cat cat) {
        this.label = label;
        this.cat = cat;
        switch (name()) {
            case "SUS_CHUNK" -> { alpha = 140; colorIdx = 5; }  // camgöbeği tel kafes
            case "UNDERGROUND" -> alpha = 60;
            case "OVERLAY" -> { alpha = 70; colorIdx = 10; }    // animasyonlu RGB
            case "CHUNKBORDER" -> { alpha = 120; colorIdx = 3; }
            case "WAYPOINTS" -> { alpha = 150; colorIdx = 5; }
            case "VOIDS" -> alpha = 140;
            case "NOTIFY", "INTRO" -> on = true;
            case "CROSSHAIR" -> colorIdx = 5;
            case "HITRING" -> colorIdx = 2;
            case "ESP_VISUALS", "NAMETAG", "AUTOJOIN", "TITLEMENU" -> on = true;
            case "SCREEN_TINT" -> { colorIdx = 6; alpha = 40; }
            case "SCREEN_GLOW" -> { colorIdx = 10; alpha = 120; }
            default -> { }
        }
    }

    public void toggle() {
        if (this == COPYCOORD || this == QUICKWP) { Hud.runAction(this); return; }
        on = !on;
        Scanner.markDirty();
        switch (this) {
            case KARAMBIT, GLINT -> Packs.sync();
            case VOIDS -> Scanner.requestRescan();
            case ISLAND, LYRICS -> MediaInfo.sync();
            case STOPWATCH -> Hud.stopwatchStart = System.nanoTime();
            default -> { if (Optimizer.handles(this)) Optimizer.sync(); }
        }
        if (on && cat == Cat.ESP && INTRO.on && Intro.espCount() == 1) Intro.play();
        Hud.notifyToggle(this);
    }

    /** Blok taraması gereken herhangi bir modül açık mı? */
    public static boolean blockScanWanted() {
        return STORAGE.on || BASE.on || SPAWNER.on || CPVP.on || CUSTOM.on || VOIDS.on
                || SUS_CHUNK.on || UNDERGROUND.on || ALERTS.on;
    }

    public static boolean entityScanWanted() {
        return ENTITIES.on || CPVP.on;
    }

    /** Preset için açık modüllerin ad listesi ("#" = kayıtlı, hiçbiri açık değil). */
    public static String mask() {
        StringBuilder sb = new StringBuilder("#");
        for (Mod mod : values()) if (mod.presetable() && mod.on) sb.append(sb.length() > 1 ? "," : "").append(mod.name());
        return sb.toString();
    }

    public static void applyMask(String m) {
        java.util.Set<String> set = new java.util.HashSet<>(java.util.Arrays.asList(m.replace("#", "").split(",")));
        for (Mod mod : values()) if (mod.presetable()) mod.on = set.contains(mod.name());
        MediaInfo.sync();
    }

    /** Kalıcı kaydedilmeyen / preset'e girmeyen modüller. */
    private boolean presetable() {
        return this != FREECAM && this != KARAMBIT && this != GLINT && this != NOTIFY && this != INTRO && this != COPYCOORD && this != QUICKWP && this != FRIENDS && this != VOICE && this != AUTOJOIN && this != TITLEMENU && !Optimizer.handles(this);
    }

    public boolean persisted() {
        return this != FREECAM;
    }
}
