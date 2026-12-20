package com.denezo.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * ESP açılış sahnesi: ilk ESP modülü açılınca kısa bir "cutscene". Siyah şeritler kayar, başlık harf harf
 * belirir, sistem yazısı daktilo gibi yazılır. Sadece ekran katmanıdır, oyunun kamerasına dokunmaz.
 * Stiller: 0 Sinematik, 1 Tarama, 2 Glitch.
 */
public final class Intro {
    private static long start = -1;

    private Intro() {}

    public static void play() { start = System.nanoTime(); }

    public static boolean active() { return start >= 0; }

    /** Açık ESP modülü sayısı (ilk açılışı yakalamak için). */
    public static int espCount() {
        int n = 0;
        for (Mod m : Mod.values()) if (m.cat == Mod.Cat.ESP && m.on) n++;
        return n;
    }

    private static int argb(int rgb, float a) {
        return (Mth.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    public static void draw(GuiGraphics g) {
        if (start < 0) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float dur = EspConfig.introSeconds;
        float t = (System.nanoTime() - start) / 1.0e9f;
        if (t > dur) { start = -1; return; }
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        int style = EspConfig.introStyle;

        float in = Mth.clamp(t / 0.5f, 0f, 1f), out = Mth.clamp((dur - t) / 0.5f, 0f, 1f);
        float env = Math.min(in, out);
        float ease = env * env * (3f - 2f * env);

        g.fill(0, 0, sw, sh, argb(0x000000, 0.5f * ease));
        int bar = (int) (sh * 0.13f * ease);
        g.fill(0, 0, sw, bar, 0xFF000000);
        g.fill(0, sh - bar, sw, sh, 0xFF000000);
        int acc = Fx.hsv(t * 110f, 0.75f, 1f);
        int lineW = (int) (sw * ease);
        g.fill(0, bar, lineW, bar + 1, argb(acc, 1f));
        g.fill(sw - lineW, sh - bar - 1, sw, sh - bar, argb(acc, 1f));

        if (style == 1) {
            for (int y = bar; y < sh - bar; y += 3) g.fill(0, y, sw, y + 1, argb(0x000000, 0.18f * ease));
        }

        String title = "DENEZO ESP";
        float sc = sw >= 520 ? 4f : sw >= 360 ? 3f : 2f;
        int tw = (int) (font.width(title) * sc), th = (int) (9 * sc);
        int x0 = sw / 2 - tw / 2, cy = sh / 2 - th / 2 - 8;

        // başlık
        float sweep = Mth.clamp((t - 0.35f) / 0.9f, 0f, 1f);
        float sweepX = x0 - 24 + (tw + 48) * sweep;
        int cx = 0;
        for (int i = 0; i < title.length(); i++) {
            String ch = String.valueOf(title.charAt(i));
            int cw = font.width(ch);
            float lx = x0 + cx * sc;
            float a;
            float slide = 0f;
            if (style == 1) {
                a = lx < sweepX ? 1f : 0f;
            } else {
                float ti = 0.45f + i * 0.07f;
                a = Mth.clamp((t - ti) / 0.25f, 0f, 1f);
                slide = (1f - a) * 10f;
            }
            a *= out;
            if (a > 0.05f) {
                int col = Fx.hsv(t * 90f + i * 26f, 0.55f, 1f);
                if (style == 2) {
                    boolean burst = Math.sin(t * 9.0) > 0.55;
                    float j = burst ? (float) Math.sin(t * 61.0 + i) * 3f : 0f;
                    glyph(g, font, ch, lx + j - 2, cy, sc, argb(0xFF2030, a * 0.85f));
                    glyph(g, font, ch, lx - j + 2, cy, sc, argb(0x20E8FF, a * 0.85f));
                }
                glyph(g, font, ch, lx, cy + slide, sc, argb(col, a));
            }
            cx += cw;
        }
        if (style == 1 && sweep < 1f && out > 0.5f) {
            g.fill((int) sweepX - 1, cy - 8, (int) sweepX + 2, cy + th + 8, argb(0xFFFFFF, 0.9f));
            g.fill((int) sweepX - 5, cy - 8, (int) sweepX - 1, cy + th + 8, argb(acc, 0.35f));
        }
        if (style == 2) {
            long slot = (long) (t * 18f);
            for (int k = 0; k < 4; k++) {
                int h = (int) ((slot * 7919L + k * 104729L) % 100);
                if (h < 45 || (int) (t * 18f) % 5 != 0) continue;
                int gy = cy + (int) ((slot * 31L + k * 17L) % Math.max(1, th));
                int gx = x0 - 10 + (int) ((slot * 13L + k * 29L) % 20);
                g.fill(gx, gy, gx + tw, gy + 2, argb(0xFFFFFF, 0.22f * out));
            }
        }

        // köşe parantezleri (başlık bloğunu çerçeveler)
        float bk = Mth.clamp((t - 0.2f) / 0.5f, 0f, 1f) * out;
        if (bk > 0.05f) {
            int bx0 = x0 - 14, bx1 = x0 + tw + 14, by0 = cy - 12, by1 = cy + th + 34, l = 10;
            int c = argb(acc, bk);
            g.fill(bx0, by0, bx0 + l, by0 + 1, c); g.fill(bx0, by0, bx0 + 1, by0 + l, c);
            g.fill(bx1 - l, by0, bx1, by0 + 1, c); g.fill(bx1 - 1, by0, bx1, by0 + l, c);
            g.fill(bx0, by1 - 1, bx0 + l, by1, c); g.fill(bx0, by1 - l, bx0 + 1, by1, c);
            g.fill(bx1 - l, by1 - 1, bx1, by1, c); g.fill(bx1 - 1, by1 - l, bx1, by1, c);
        }

        // sistem yazısı (daktilo)
        StringBuilder sb = new StringBuilder("SİSTEM AKTİF");
        String sep = "  //  ";
        boolean first = true;
        for (Mod m : Mod.values()) {
            if (m.cat != Mod.Cat.ESP || !m.on) continue;
            sb.append(first ? sep : " · ").append(m.label);
            first = false;
        }
        String line = sb.toString();
        int chars = Mth.clamp((int) ((t - 0.9f) * 38f), 0, line.length());
        String shown = line.substring(0, chars);
        int maxW = Math.min(sw - 24, 320);
        while (font.width(shown) > maxW && shown.length() > 4) shown = shown.substring(0, shown.length() - 1);
        boolean cursor = ((int) (t * 3)) % 2 == 0 && chars < line.length();
        if (chars > 0) {
            g.drawCenteredString(font, shown + (cursor ? "_" : ""), sw / 2, cy + th + 10, argb(0xE8E8F0, out));
        }
        g.drawCenteredString(font, "v0.4.13  ·  Denezo", sw / 2, cy + th + 22, argb(0x9A8AB0, out * Mth.clamp((t - 1.1f) / 0.4f, 0f, 1f)));

        // ilerleme
        int pw = Math.min(sw / 3, 160), pxl = sw / 2 - pw / 2, py = sh - bar - 12;
        g.fill(pxl, py, pxl + pw, py + 2, argb(0xFFFFFF, 0.15f * out));
        g.fill(pxl, py, pxl + (int) (pw * Mth.clamp(t / dur, 0f, 1f)), py + 2, argb(acc, out));
    }

    private static void glyph(GuiGraphics g, Font font, String ch, float x, float y, float sc, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc, sc);
        g.drawString(font, ch, 0, 0, color, true);
        g.pose().popMatrix();
    }
}
