package com.denezo.esp;

import com.mojang.blaze3d.vertex.BufferBuilder;
import org.joml.Matrix4fc;

/**
 * Küre şeklinde gökyüzü kubbesi. Her köşe noktasının rengi kareden kareye hesaplanır:
 * Kara Delik, Bulutlu ve DENEZO arka planı animasyonludur; Özel Resim hazır renklerden gelir.
 */
public final class SkyDome {
    public static final int IMG_LON = 256, IMG_LAT = 128;
    public static final SkyDome STD = new SkyDome(144, 72);
    public static final SkyDome IMG = new SkyDome(IMG_LON, IMG_LAT);

    private final int lon, lat;
    private final float[] dx, dy, dz;
    private final int[] colors;

    private SkyDome(int lon, int lat) {
        this.lon = lon;
        this.lat = lat;
        int n = (lon + 1) * (lat + 1);
        dx = new float[n];
        dy = new float[n];
        dz = new float[n];
        colors = new int[n];
        for (int j = 0; j <= lat; j++) {
            double phi = (j / (double) lat - 0.5) * Math.PI;
            for (int i = 0; i <= lon; i++) {
                double th = i / (double) lon * Math.PI * 2;
                int k = j * (lon + 1) + i;
                dx[k] = (float) (Math.cos(phi) * Math.sin(th));
                dy[k] = (float) Math.sin(phi);
                dz[k] = (float) (Math.cos(phi) * Math.cos(th));
            }
        }
    }

    // ------------------------------------------------------------ renk hesabı

    public void fill(int theme, double t) {
        float ft = (float) t;
        if (theme == Sky.IMAGE) {
            int[] img = SkyImage.colors();
            for (int k = 0; k < colors.length; k++) colors[k] = img != null ? img[k] : 0x303040;
            return;
        }
        for (int k = 0; k < colors.length; k++) {
            float x = dx[k], y = dy[k], z = dz[k];
            colors[k] = switch (theme) {
                case Sky.BLACKHOLE -> blackHole(x, y, z, ft);
                case Sky.CLOUDY -> cloudy(x, y, z, ft);
                default -> denezoBg(x, y, z, ft);
            };
        }
    }

    public void emit(Matrix4fc m, BufferBuilder b, float radius) {
        int w = lon + 1;
        for (int j = 0; j < lat; j++) {
            for (int i = 0; i < lon; i++) {
                int a = j * w + i, bb = a + 1, c = bb + w, d = a + w;
                vert(m, b, a, radius); vert(m, b, bb, radius); vert(m, b, c, radius); vert(m, b, d, radius);
            }
        }
    }

    private void vert(Matrix4fc m, BufferBuilder b, int k, float r) {
        int c = colors[k];
        b.addVertex(m, dx[k] * r, dy[k] * r, dz[k] * r).setColor((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, 255);
    }

    // ------------------------------------------------------------ Kara Delik

    private static final float[] BH_F = norm(0.25f, 0.22f, -1f);
    private static final float[] BH_R = norm(-BH_F[2], 0f, BH_F[0]); // F x yukarı yönü
    private static final float[] BH_U = cross(BH_R, BH_F);

    private static int blackHole(float x, float y, float z, float t) {
        // Derin uzay + hafif mor nebula
        float n = fbm(x * 3f + y * 2f + 7f, z * 3f + y * 2f, 3);
        float r = 0.012f + n * 0.05f, g = 0.008f + n * 0.015f, b = 0.03f + n * 0.09f;

        float lz = x * BH_F[0] + y * BH_F[1] + z * BH_F[2];
        if (lz > 0.2f) {
            float X = x * BH_R[0] + y * BH_R[1] + z * BH_R[2];
            float Y = x * BH_U[0] + y * BH_U[1] + z * BH_U[2];
            float rr = (float) Math.sqrt(X * X + Y * Y);
            float ang = (float) Math.atan2(Y, X);

            // Dış parıltı
            float glow = (float) Math.exp(-rr * 5f) * 0.35f;
            r += 1.0f * glow; g += 0.5f * glow; b += 0.18f * glow;

            // Merceklenmiş halka (foton halkası)
            float q = (rr - 0.15f) / 0.03f;
            float ring = (float) Math.exp(-q * q) * (0.8f + 0.2f * (float) Math.sin(t * 2f + ang * 3f));
            r += 1.0f * ring; g += 0.8f * ring; b += 0.5f * ring;

            // Yassı birikim diski (dönen)
            float Yd = Y * 4.5f;
            float rd = (float) Math.sqrt(X * X + Yd * Yd);
            if (rd > 0.12f && rd < 0.5f) {
                float k = (rd - 0.12f) / 0.38f;
                float inten = (1f - k) * (1f - k);
                float sw = 0.65f + 0.35f * (float) Math.sin(7f * (float) Math.atan2(Yd, X) - t * 3f + rd * 35f);
                float d = inten * sw * 1.3f;
                r += 1.0f * d; g += (0.9f - 0.6f * k) * d; b += (0.7f - 0.65f * k) * d;
            }

            // Gölge (olay ufku): önden geçen disk şeridi hariç simsiyah
            boolean frontDisk = Y < 0 && Math.abs(Y) < 0.025f && rr > 0.05f;
            if (rr < 0.10f && !frontDisk) {
                r = 0; g = 0; b = 0;
            }
        }
        return pack(r, g, b);
    }

    // ------------------------------------------------------------ Bulutlu

    private static int cloudy(float x, float y, float z, float t) {
        float h = Math.max(0f, y);
        float k = (float) Math.pow(h, 0.6);
        // Gökyüzü: ufukta açık, yukarıda koyu mavi
        float r = lerp(0.75f, 0.18f, k), g = lerp(0.88f, 0.45f, k), b = lerp(1.0f, 0.90f, k);
        if (y < 0f) { // zemin siste kaybolur
            float f = Math.min(1f, -y * 3f);
            r = lerp(0.75f, 0.62f, f); g = lerp(0.88f, 0.74f, f); b = lerp(1.0f, 0.88f, f);
        }
        // Güneş parıltısı
        float sun = x * 0.42f + y * 0.62f + z * -0.66f;
        if (sun > 0.9f) {
            float s = (float) Math.pow((sun - 0.9f) / 0.1f, 3);
            r += 1.0f * s; g += 0.9f * s; b += 0.6f * s;
        }
        // Hareketli bulutlar
        if (y > -0.05f) {
            float u = x / (y + 0.3f) * 1.6f + t * 0.05f;
            float v = z / (y + 0.3f) * 1.6f + t * 0.012f;
            float nz = fbm(u, v, 4);
            float c = smooth(0.48f, 0.78f, nz) * Math.min(1f, (y + 0.05f) * 5f);
            float shade = smooth(0.55f, 0.95f, nz); // yoğun yerler biraz gri
            float cr = lerp(1.0f, 0.72f, shade), cg = lerp(1.0f, 0.77f, shade), cb = lerp(1.0f, 0.85f, shade);
            c *= 0.95f;
            r = lerp(r, cr, c); g = lerp(g, cg, c); b = lerp(b, cb, c);
        }
        return pack(r, g, b);
    }

    // ------------------------------------------------------------ DENEZO arka planı

    private static int denezoBg(float x, float y, float z, float t) {
        float k = (y + 1f) / 2f; // 0 alt .. 1 üst
        float hor = 1f - Math.min(1f, Math.abs(y) * 2.2f); // ufuk parlaklığı
        float pulse = 0.85f + 0.15f * (float) Math.sin(t * 0.8f);
        float r = lerp(0.08f, 0.02f, k) + 0.28f * hor * pulse;
        float g = lerp(0.00f, 0.00f, k) + 0.04f * hor;
        float b = lerp(0.15f, 0.08f, k) + 0.45f * hor * pulse;
        return pack(r, g, b);
    }

    // ------------------------------------------------------------ yardımcılar

    private static int pack(float r, float g, float b) {
        return (Fx.clamp8(r) << 16) | (Fx.clamp8(g) << 8) | Fx.clamp8(b);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static float smooth(float e0, float e1, float v) {
        float t = Math.max(0f, Math.min(1f, (v - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }

    private static float[] norm(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    private static float noise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
        return lerp(lerp(a, b, fx), lerp(c, d, fx), fy);
    }

    private static float fbm(float x, float y, int octaves) {
        float sum = 0f, amp = 0.5f, norm = 0f;
        for (int i = 0; i < octaves; i++) {
            sum += noise(x, y) * amp;
            norm += amp;
            x *= 2.03f;
            y *= 2.03f;
            amp *= 0.5f;
        }
        return sum / norm;
    }
}
