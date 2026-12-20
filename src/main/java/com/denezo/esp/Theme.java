package com.denezo.esp;

import net.minecraft.client.gui.GuiGraphics;

/** Menü temaları: 0 Eski (mor), 1 Athena (siyah-beyaz, dalgalı), 2 Yılbaşı (kırmızı-yeşil, kar ve ışıklar). */
public final class Theme {
    public static final String[] NAMES = {"Eski", "Athena", "Yılbaşı"};

    private static final int[] PANEL = {0xF0120A1E, 0xF4050505, 0xF00B1812};
    private static final int[] SIDE = {0xF01C0E30, 0xF40A0A0A, 0xF0140D10};
    private static final int[] CARD = {0xFF22143A, 0xFF101010, 0xFF15221B};
    private static final int[] CARD_HOVER = {0xFF2E1A50, 0xFF1B1B1B, 0xFF1F3328};
    private static final int[] EDGE = {0xFF3A2A55, 0xFF262626, 0xFF2E3A30};
    private static final int[] DIM = {0xFF9A8AB0, 0xFF8A8A8A, 0xFFA3B5A8};
    private static final int[] DIM2 = {0xFF6F6385, 0xFF5E5E5E, 0xFF70847A};

    private Theme() {}

    public static int count() { return NAMES.length; }
    private static int t() { return Math.max(0, Math.min(NAMES.length - 1, EspConfig.menuTheme)); }

    public static int panel() { return PANEL[t()]; }
    public static int side() { return SIDE[t()]; }
    public static int card() { return CARD[t()]; }
    public static int cardHover() { return CARD_HOVER[t()]; }
    public static int edge() { return EDGE[t()]; }
    public static int dim() { return DIM[t()]; }
    public static int dim2() { return DIM2[t()]; }
    public static int text() { return 0xFFFFFFFF; }

    /** Animasyonlu vurgu rengi. */
    public static int accent(double sec) {
        return switch (t()) {
            case 0 -> 0xFF000000 | Fx.hsv((float) (275 + 35 * Math.sin(sec * 1.2)), 0.80f, 0.95f);
            case 1 -> {
                int v = (int) (205 + 50 * (0.5 + 0.5 * Math.sin(sec * 1.6)));
                yield 0xFF000000 | (v << 16) | (v << 8) | v;
            }
            default -> 0xFF000000 | Fx.lerpRgb(0xFF3A3A, 0x30D060, (float) (0.5 + 0.5 * Math.sin(sec * 0.9)));
        };
    }

    /** Açık modül / seçili öğe için ikinci vurgu. */
    public static int accent2(double sec) {
        return t() == 2 ? 0xFF000000 | Fx.lerpRgb(0x30D060, 0xFF3A3A, (float) (0.5 + 0.5 * Math.sin(sec * 0.9))) : accent(sec);
    }

    public static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        int al = (int) (((a >>> 24) & 0xFF) * (1 - k) + ((b >>> 24) & 0xFF) * k);
        int r = (int) (((a >> 16) & 0xFF) * (1 - k) + ((b >> 16) & 0xFF) * k);
        int g = (int) (((a >> 8) & 0xFF) * (1 - k) + ((b >> 8) & 0xFF) * k);
        int bl = (int) ((a & 0xFF) * (1 - k) + (b & 0xFF) * k);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    public static int alpha(int argb, float a) {
        int al = (int) (((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    // ------------------------------------------------------------ çizim yardımcıları

    /** Köşeleri yuvarlatılmış dolu dikdörtgen. */
    public static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    // ------------------------------------------------------------ arka plan

    /** Temaya özel animasyonlu arka plan (panel alanını boyar). */
    public static void backdrop(GuiGraphics g, int x, int y, int w, int h, double sec) {
        switch (t()) {
            case 0 -> {
                g.fillGradient(x, y, x + w, y + h, 0xFF1A0F2E, 0xFF0C0716);
                for (int k = 0; k < 14; k++) {
                    int dx = x + 6 + (k * 53) % Math.max(1, w - 12);
                    int dy = y + h - (int) ((sec * 40 + k * 37) % h);
                    int a = 0x20 + (int) (0x40 * (0.5 + 0.5 * Math.sin(sec * 2 + k)));
                    g.fill(dx, dy, dx + 2, dy + 2, (a << 24) | 0xB060FF);
                }
            }
            case 1 -> waves(g, x, y, w, h, sec);
            default -> {
                g.fillGradient(x, y, x + w, y + h, 0xFF0A1E14, 0xFF2A0C10);
                snow(g, x, y, w, h, sec, 46, 0xFFFFFFFF);
                garland(g, x, y, w, sec);
            }
        }
    }

    /** Athena: siyah ipek gibi, çapraz akan yumuşak dalgalar. */
    private static void waves(GuiGraphics g, int x, int y, int w, int h, double sec) {
        g.fill(x, y, x + w, y + h, 0xFF050505);
        for (int k = 0; k < 3; k++) {
            for (int cx = 0; cx < w; cx += 5) {
                double u = cx / (double) w;
                double yy = y + h * (0.10 + 0.30 * k) + Math.sin(cx * 0.022 + sec * 0.5 + k * 2.1) * h * 0.11 + u * h * 0.34;
                int th = 14 + k * 6;
                for (int j = 0; j < th; j += 3) {
                    double f = 1.0 - Math.abs(j - th / 2.0) / (th / 2.0);
                    int a = (int) (f * (0x16 + 0x0A * Math.sin(sec * 0.7 + k)));
                    int yy0 = (int) yy + j;
                    if (yy0 < y || yy0 + 2 > y + h) continue;
                    g.fill(x + cx, yy0, x + cx + 5, yy0 + 3, (a << 24) | 0xFFFFFF);
                }
            }
        }
    }

    public static void snow(GuiGraphics g, int x, int y, int w, int h, double sec, int count, int color) {
        for (int i = 0; i < count; i++) {
            double fx = ((i * 73L) % Math.max(1, w)) + Math.sin(sec * 0.8 + i) * 6;
            double fy = (sec * (14 + (i % 5) * 7) + i * 41L) % Math.max(1, h);
            int px = x + (int) ((fx % w + w) % w), py = y + (int) fy;
            int s = (i % 4 == 0) ? 2 : 1;
            int a = 0x90 + (i % 3) * 0x30;
            g.fill(px, py, px + s, py + s, ((a & 0xFF) << 24) | (color & 0xFFFFFF));
        }
    }

    /** Yılbaşı ışık zinciri: kenarda sarkan, yanıp sönen ampuller. */
    private static void garland(GuiGraphics g, int x, int y, int w, double sec) {
        int n = Math.max(6, w / 14);
        int[] cols = {0xFF3A3A, 0x40E070, 0xFFD040, 0x50A0FF};
        int prevX = x, prevY = y + 3;
        for (int i = 1; i <= n; i++) {
            int bx = x + i * w / n;
            int by = y + 3 + (int) Math.round(4 * Math.abs(Math.sin(i * 0.9)));
            g.fill(Math.min(prevX, bx), Math.min(prevY, by), Math.max(prevX, bx) + 1, Math.min(prevY, by) + 1, 0xFF1C3A24);
            double b = 0.45 + 0.55 * (0.5 + 0.5 * Math.sin(sec * 3 + i * 1.3));
            int c = cols[i % cols.length];
            g.fill(bx - 2, by, bx + 3, by + 5, alpha(0xFF000000 | c, (float) (0.15 * b)));
            g.fill(bx - 1, by + 1, bx + 2, by + 4, alpha(0xFF000000 | c, (float) b));
            prevX = bx;
            prevY = by;
        }
    }

    /** Küçük çam ağacı (Yılbaşı teması sol panel). */
    public static void tree(GuiGraphics g, int cx, int baseY, double sec) {
        g.fill(cx - 2, baseY - 5, cx + 3, baseY, 0xFF5A3A1E);
        int[] widths = {13, 10, 7};
        int y = baseY - 5;
        for (int layer = 0; layer < 3; layer++) {
            int wMax = widths[layer];
            for (int r = 0; r < 9; r++) {
                int half = (int) Math.round(wMax * (r + 1) / 9.0);
                g.fill(cx - half, y - r, cx + half + 1, y - r + 1, layer % 2 == 0 ? 0xFF1E8A3C : 0xFF26A04A);
            }
            y -= 7;
        }
        g.fill(cx - 1, y - 2, cx + 2, y + 1, (0xFF000000 | 0xFFD040));
        int[] cols = {0xFF3A3A, 0xFFD040, 0x50A0FF, 0xFF70D0};
        for (int i = 0; i < 6; i++) {
            double b = 0.4 + 0.6 * (0.5 + 0.5 * Math.sin(sec * 3 + i * 1.7));
            int ox = cx + ((i * 7) % 15) - 7, oy = baseY - 9 - (i * 5) % 22;
            g.fill(ox, oy, ox + 2, oy + 2, alpha(0xFF000000 | cols[i % 4], (float) b));
        }
    }

    private static void line(GuiGraphics g, double x0, double y0, double x1, double y1, int color) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : i / (double) n;
            int x = (int) Math.round(x0 + (x1 - x0) * t), y = (int) Math.round(y0 + (y1 - y0) * t);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void diamond(GuiGraphics g, double cx, double cy, double r, double ang, int color) {
        double[] px = new double[4], py = new double[4];
        for (int i = 0; i < 4; i++) {
            double a = ang + i * Math.PI / 2;
            px[i] = cx + Math.cos(a) * r;
            py[i] = cy + Math.sin(a) * r;
        }
        for (int i = 0; i < 4; i++) line(g, px[i], py[i], px[(i + 1) % 4], py[(i + 1) % 4], color);
    }

    /**
     * DenezoEsp logosu (özgün): iki ters yönde dönen elmas çerçeve, ortada kalın "D" harfi ve yörüngede 4 nokta.
     * cx = orta, y = tepe (yükseklik ~42).
     */
    public static void logo(GuiGraphics g, int cx, int y, double sec) {
        double cy = y + 21;
        int acc = accent(sec);
        diamond(g, cx, cy, 20, Math.PI / 4 + sec * 0.5, acc);
        diamond(g, cx, cy, 15, Math.PI / 4 - sec * 0.8, alpha(acc, 0.55f));
        // "D" harfi
        int c = 0xFFFFFFFF;
        g.fill(cx - 7, (int) cy - 9, cx - 4, (int) cy + 9, c);
        g.fill(cx - 7, (int) cy - 9, cx + 2, (int) cy - 6, c);
        g.fill(cx - 7, (int) cy + 6, cx + 2, (int) cy + 9, c);
        g.fill(cx + 2, (int) cy - 7, cx + 5, (int) cy - 4, c);
        g.fill(cx + 4, (int) cy - 4, cx + 7, (int) cy + 4, c);
        g.fill(cx + 2, (int) cy + 4, cx + 5, (int) cy + 7, c);
        // yörünge noktaları
        for (int i = 0; i < 4; i++) {
            double a = sec * 1.2 + i * Math.PI / 2;
            int ox = (int) Math.round(cx + Math.cos(a) * 25), oy = (int) Math.round(cy + Math.sin(a) * 25 * 0.55);
            g.fill(ox - 1, oy - 1, ox + 2, oy + 2, alpha(acc, 0.9f));
        }
    }
}
