package com.denezo.esp;

/** Küçük görsel yardımcılar. */
public final class Fx {
    private Fx() {}

    /** HSV -> RGB (0xRRGGBB). hue derece, s ve v 0..1. */
    public static int hsv(float hue, float s, float v) {
        float h = ((hue % 360f) + 360f) % 360f / 60f;
        float c = v * s;
        float x = c * (1f - Math.abs(h % 2f - 1f));
        float m = v - c;
        float r, g, b;
        switch ((int) h) {
            case 0 -> { r = c; g = x; b = 0; }
            case 1 -> { r = x; g = c; b = 0; }
            case 2 -> { r = 0; g = c; b = x; }
            case 3 -> { r = 0; g = x; b = c; }
            case 4 -> { r = x; g = 0; b = c; }
            default -> { r = c; g = 0; b = x; }
        }
        return (clamp8(r + m) << 16) | (clamp8(g + m) << 8) | clamp8(b + m);
    }

    public static int clamp8(float v) {
        return Math.max(0, Math.min(255, (int) (v * 255f)));
    }

    public static int lerpRgb(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** Çizim karesinin saniyesi; kare başına bir kez güncellenir (her kutu için saat okumayı önler). */
    public static double nowSec = System.currentTimeMillis() / 1000.0;

    public static void tick() { nowSec = System.currentTimeMillis() / 1000.0; }

    /** Palet değeri -> renk. -1 = RGB, -2 = Black RGB, 0 = base, diğerleri düz renk. phase: dalga kayması. */
    public static int modeColor(int pal, int base, double phase) {
        if (pal == 0) return base;
        double sec = nowSec;
        if (pal == -1) return hsv((float) (sec * 90 + phase * 8), 1f, 1f);
        if (pal == -2) {
            return hsv((float) (sec * 90 + phase * 8), 1f, (float) (0.18 + 0.22 * (0.5 + 0.5 * Math.sin(sec * 3 + phase * 0.2))));
        }
        return pal;
    }
}
