package com.denezo.esp;

import com.mojang.blaze3d.vertex.BufferBuilder;
import org.joml.Matrix4fc;

/** Gökyüzüne 4 yönde "DENEZO" yazısı çizer (5x7 piksel font, renk animasyonlu). */
public final class SkyText {
    private static final String[][] GLYPHS = {
            // D
            {"11110", "10001", "10001", "10001", "10001", "10001", "11110"},
            // E
            {"11111", "10000", "10000", "11110", "10000", "10000", "11111"},
            // N
            {"10001", "11001", "10101", "10011", "10001", "10001", "10001"},
            // Z
            {"11111", "00001", "00010", "00100", "01000", "10000", "11111"},
            // O
            {"01110", "10001", "10001", "10001", "10001", "10001", "01110"},
    };
    private static final int[] WORD = {0, 1, 2, 1, 3, 4}; // D E N E Z O

    private SkyText() {}

    public static void emit(Matrix4fc m, BufferBuilder b, double t, float radius) {
        float pix = 0.045f;           // bir piksel = ~2.6 derece
        float phiC = 0.45f;           // yazı yüksekliği (yukarı doğru ~26 derece)
        float cosP = (float) Math.cos(phiC);
        float hTh = pix * 0.5f / cosP * 0.92f, hPh = pix * 0.5f * 0.92f;

        for (int face = 0; face < 4; face++) {
            float thC = face * (float) (Math.PI / 2);
            for (int li = 0; li < WORD.length; li++) {
                String[] g = GLYPHS[WORD[li]];
                for (int row = 0; row < 7; row++) {
                    for (int col = 0; col < 5; col++) {
                        if (g[row].charAt(col) != '1') continue;
                        int cc = li * 6 + col; // 0..34
                        // Soldan sağa okunsun: bakış yönünde sağ = azalan theta
                        float th = thC - (cc - 17) * pix / cosP;
                        float ph = phiC + (3 - row) * pix;
                        int rgb = Fx.hsv((float) (cc * 9 + t * 70), 0.75f, 1f);
                        quad(m, b, th - hTh, th + hTh, ph - hPh, ph + hPh, rgb, radius);
                    }
                }
            }
        }
    }

    private static void quad(Matrix4fc m, BufferBuilder b, float t0, float t1, float p0, float p1, int rgb, float r) {
        v(m, b, t0, p0, rgb, r); v(m, b, t1, p0, rgb, r); v(m, b, t1, p1, rgb, r); v(m, b, t0, p1, rgb, r);
    }

    private static void v(Matrix4fc m, BufferBuilder b, float th, float ph, int rgb, float R) {
        float cp = (float) Math.cos(ph);
        b.addVertex(m, R * cp * (float) Math.sin(th), R * (float) Math.sin(ph), R * cp * (float) Math.cos(th))
                .setColor((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, 255);
    }
}
