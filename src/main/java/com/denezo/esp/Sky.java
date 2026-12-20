package com.denezo.esp;

/**
 * Skybox temaları.
 *  0–11: gradyan temalar (üst / ufuk / alt renk, bazıları yıldızlı)
 *  12 Kara Delik (animasyonlu), 13 Bulutlu (hareketli bulutlar), 14 DENEZO yazılı gökyüzü, 15 Özel Resim.
 */
public final class Sky {
    private record Theme(String name, int top, int mid, int bottom, boolean stars) {}

    private static final Theme[] THEMES = {
            new Theme("Gündüz", 0x2A6FD6, 0x8FC2FF, 0xCFE8FF, false),
            new Theme("Gün batımı", 0x2B1B5A, 0xFF7A3D, 0xFFC27A, false),
            new Theme("Gece", 0x02030F, 0x0B1030, 0x141B3A, true),
            new Theme("Neon mor", 0x12002B, 0xB000FF, 0xFF00C8, false),
            new Theme("Okyanus", 0x00334D, 0x00A9A0, 0x00D1B2, false),
            new Theme("Kızıl", 0x1A0000, 0xA01000, 0xFF2A00, false),
            new Theme("Galaksi", 0x05001A, 0x3A0F7A, 0x0A0A2A, true),
            new Theme("Aurora", 0x001A14, 0x00C27A, 0x2A0F5C, true),
            new Theme("Buzul", 0x6FB6E8, 0xDDF3FF, 0xFFFFFF, false),
            new Theme("Çöl", 0xF2B860, 0xFFE0A0, 0xC98A3A, false),
            new Theme("Siber", 0x000814, 0x00F0FF, 0xFF00A0, true),
            new Theme("Kan ayı", 0x120000, 0x6B0A0A, 0x2A0000, true),
    };

    // switch/case için derleme zamanı sabiti olmalı (THEMES.length sabit sayılmaz). THEMES'e tema eklersen 12'yi güncelle.
    public static final int GRADIENTS = 12;
    public static final int BLACKHOLE = 12, CLOUDY = 13, DENEZO = 14, IMAGE = 15;
    private static final String[] EXTRA = {"Kara Delik", "Bulutlu", "DENEZO", "Özel Resim"};

    public static int count() { return GRADIENTS + EXTRA.length; }

    private static Theme t(int i) { return THEMES[EspConfig.clamp(i, 0, GRADIENTS - 1)]; }

    public static String name(int i) {
        return i >= GRADIENTS ? EXTRA[EspConfig.clamp(i - GRADIENTS, 0, EXTRA.length - 1)] : t(i).name();
    }
    public static int top(int i) { return t(i).top(); }
    public static int mid(int i) { return t(i).mid(); }
    public static int bottom(int i) { return t(i).bottom(); }

    public static boolean stars(int i) {
        if (i < GRADIENTS) return t(i).stars();
        return i == BLACKHOLE || i == DENEZO;
    }

    private Sky() {}
}
