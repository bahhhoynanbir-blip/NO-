package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Bıçak çevirme: karambit ve kelebek bıçağı ekranda döner, fırlar, açılıp kapanır (CS tarzı "inspect").
 * Tamamen ekran katmanıdır (elindeki gerçek item modeline dokunmaz), parçacık izi bırakır.
 * Çevirmek için Bıçak Çevir tuşu (varsayılan G) veya "boşta otomatik" ayarı.
 */
public final class Tricks {
    private Tricks() {}

    /** Desenler: blade, handle, accent (RGB). */
    private static final int[][] PAL = {
        {0x8FA6C8, 0x1B2A4A, 0x3070FF},   // Gece
        {0xD8E0F0, 0x7A2CF0, 0xFF60C0},   // Fade
        {0xFFC080, 0x601008, 0xFF6000},   // Alev
        {0xE8FAFF, 0x2A6A9A, 0x00E5FF}    // Buz
    };
    public static final String[] STYLE_NAMES = {"Gece", "Fade", "Alev", "Buz"};
    public static final String[] ANIM_NAMES = {"Çevir", "Fırlat", "Oyna", "Kombo"};

    private static long start = -1;
    private static float duration = 1.6f;
    private static int anim, type;
    private static final Random RND = new Random();

    private record Spark(float x, float y, float vx, float vy, float life, float max, int rgb) {}
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static long lastNs = System.nanoTime();

    // boşta otomatik
    private static long lastInput = System.currentTimeMillis();
    private static long nextAuto;
    private static double ax, ay, az;
    private static float ayaw, apitch;

    public static boolean active() { return start >= 0; }

    public static void play() {
        type = EspConfig.trickType == 2 ? (EspConfig.knifeStyle >= 2 ? 1 : 0) : EspConfig.trickType;
        anim = EspConfig.trickAnim == 4 ? RND.nextInt(4) : EspConfig.trickAnim;
        duration = switch (anim) { case 0 -> 1.5f; case 1 -> 1.7f; case 2 -> 1.6f; default -> 2.6f; };
        start = System.nanoTime();
        SPARKS.clear();
    }

    /** Her tick: boşta otomatik çevirme için hareketsizliği izler. */
    public static void tick(Minecraft mc) {
        if (mc.player == null || !Mod.KNIFE_TRICKS.on) return;
        var p = mc.player;
        boolean moved = Math.abs(p.getX() - ax) > 0.01 || Math.abs(p.getY() - ay) > 0.01 || Math.abs(p.getZ() - az) > 0.01
                || Math.abs(p.getYRot() - ayaw) > 0.5f || Math.abs(p.getXRot() - apitch) > 0.5f
                || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown() || mc.screen != null;
        ax = p.getX(); ay = p.getY(); az = p.getZ(); ayaw = p.getYRot(); apitch = p.getXRot();
        long now = System.currentTimeMillis();
        if (moved) { lastInput = now; return; }
        if (EspConfig.trickAuto && start < 0 && now - lastInput > 6000 && now > nextAuto) {
            play();
            nextAuto = now + 9000;
        }
    }

    private static int argb(int rgb, float a) {
        return (Mth.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static float ease(float u) { return u * u * (3f - 2f * u); }

    public static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        long nowNs = System.nanoTime();
        float dt = Math.min(0.05f, (nowNs - lastNs) / 1.0e9f);
        lastNs = nowNs;
        if (start < 0) return;
        float t = (nowNs - start) / 1.0e9f;
        if (t > duration) { start = -1; SPARKS.clear(); return; }
        float u = t / duration;
        float alpha = Math.min(1f, Math.min(t / 0.15f, (duration - t) / 0.3f));

        float bx = switch (EspConfig.trickPos) { case 1 -> sw * 0.5f; case 2 -> sw * 0.22f; default -> sw * 0.78f; };
        float by = sh * 0.70f;
        float rot = 0f, ox = 0f, oy = 0f, open = 1f, scl = 1f;

        int phase = anim;
        float pu = u;
        if (anim == 3) {                    // kombo: çevir -> fırlat -> oyna
            if (u < 0.38f) { phase = 0; pu = u / 0.38f; }
            else if (u < 0.70f) { phase = 1; pu = (u - 0.38f) / 0.32f; }
            else { phase = 2; pu = (u - 0.70f) / 0.30f; }
        }
        switch (phase) {
            case 0 -> {                     // parmak etrafında çift tur
                rot = (float) (Math.PI * 4 * ease(pu));
                ox = (float) Math.sin(pu * Math.PI * 2) * 14f;
                oy = -(float) Math.sin(pu * Math.PI) * 12f;
            }
            case 1 -> {                     // havaya at, dönerken yakala
                oy = -(float) Math.sin(pu * Math.PI) * 96f;
                rot = (float) (Math.PI * 6 * pu);
                scl = 1f + (float) Math.sin(pu * Math.PI) * 0.18f;
                if (pu > 0.9f) scl *= 1f - (pu - 0.9f) * 1.2f * (float) Math.sin((pu - 0.9f) * 31.4f) * 0.4f;
            }
            default -> {                    // oyna: sallan, kelebek açılıp kapanır
                rot = (float) (Math.sin(pu * Math.PI * 6) * 0.6);
                open = 0.5f + 0.5f * (float) Math.sin(pu * Math.PI * 8);
                oy = (float) Math.sin(pu * Math.PI * 12) * 3f;
            }
        }
        if (anim == 0 && type == 1) open = 0.55f + 0.45f * (float) Math.sin(pu * Math.PI * 6);
        if (anim == 1 && type == 1) open = pu < 0.5f ? 1f : 0.2f + 0.8f * (float) Math.abs(Math.cos(pu * Math.PI * 4));

        float s = EspConfig.trickScale / 100f * 1.15f * Math.max(1f, sh / 300f);
        float cx = bx + ox, cy = by + oy;
        int[] pal = PAL[EspConfig.trickStyle];

        // parçacık izi
        for (int k = 0; k < 2; k++) {
            float a = RND.nextFloat() * 6.283f, r = 14f + RND.nextFloat() * 40f * s;
            SPARKS.add(new Spark(cx + (float) Math.cos(a) * r * 0.6f, cy + (float) Math.sin(a) * r * 0.6f - 20f * s,
                    (RND.nextFloat() - 0.5f) * 30f, -10f - RND.nextFloat() * 24f, 0.5f, 0.5f,
                    RND.nextInt(3) == 0 ? 0xFFFFFF : pal[2]));
        }
        if (SPARKS.size() > 70) SPARKS.subList(0, SPARKS.size() - 70).clear();
        for (int i = SPARKS.size() - 1; i >= 0; i--) {
            Spark sp = SPARKS.get(i);
            float life = sp.life - dt;
            if (life <= 0) { SPARKS.remove(i); continue; }
            Spark n = new Spark(sp.x + sp.vx * dt, sp.y + sp.vy * dt, sp.vx, sp.vy, life, sp.max, sp.rgb);
            SPARKS.set(i, n);
            float fa = life / sp.max * alpha;
            int sz = fa > 0.5f ? 2 : 1;
            g.fill((int) n.x, (int) n.y, (int) n.x + sz, (int) n.y + sz, argb(sp.rgb, fa));
        }

        // gölge
        g.fill((int) (cx - 26 * s), (int) (by + 26 * s), (int) (cx + 26 * s), (int) (by + 27 * s), argb(0x000000, 0.25f * alpha * (1f - Math.min(1f, -oy / 120f))));

        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().rotate(rot);
        g.pose().scale(s * scl, s * scl);
        if (type == 0) drawKarambit(g, pal, alpha, rot);
        else drawButterfly(g, pal, open, alpha);
        g.pose().popMatrix();
    }

    private static int mix(int a, int b, float t) { return Fx.lerpRgb(a, b, Mth.clamp(t, 0f, 1f)); }

    /** Karambit: halka orijinde (parmak), sap yukarı, bıçak pençe gibi kıvrılır. */
    private static void drawKarambit(GuiGraphics g, int[] pal, float alpha, float rot) {
        // halka
        for (int k = 0; k < 16; k++) {
            double a = k / 16.0 * Math.PI * 2;
            int x = (int) Math.round(Math.cos(a) * 6.5), y = (int) Math.round(Math.sin(a) * 6.5);
            g.fill(x - 1, y - 1, x + 1, y + 1, argb(mix(pal[1], pal[2], 0.4f), alpha));
        }
        // sap
        g.fill(-3, -32, 4, -6, argb(0x000000, alpha));
        g.fill(-2, -31, 3, -7, argb(pal[1], alpha));
        for (int y = -29; y < -8; y += 6) g.fill(-2, y, 3, y + 1, argb(pal[2], alpha * 0.9f));
        // bıçak: eğri boyunca küçülen kareler (önce koyu kenar, sonra parlak gövde)
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i <= 26; i++) {
                float t = i / 26f;
                float x = 18f * t * t, y = -32f - 32f * t;
                float th = 7f * (1f - t) + 1.5f + (pass == 0 ? 1.5f : 0f);
                int c = pass == 0 ? 0x101018 : mix(pal[0], 0xFFFFFF, t * 0.55f);
                int x0 = Math.round(x - th / 2), y0 = Math.round(y - th / 2);
                g.fill(x0, y0, x0 + Math.round(th) + 1, y0 + Math.round(th) + 1, argb(c, alpha));
            }
        }
        // parlama: dönüşe göre kayan beyaz çizgi
        float glint = (float) ((Math.sin(rot * 1.3) + 1) / 2);
        int gi = Math.round(glint * 20);
        float gt = gi / 26f;
        int gx = Math.round(18f * gt * gt), gy = Math.round(-32f - 32f * gt);
        g.fill(gx, gy, gx + 2, gy + 2, argb(0xFFFFFF, alpha * 0.9f));
    }

    /** Kelebek: menteşe orijinde; iki sap açılıp kapanır, bıçak ortada sabit. */
    private static void drawButterfly(GuiGraphics g, int[] pal, float open, float alpha) {
        // bıçak
        for (int y = -3; y >= -58; y--) {
            float tip = Math.max(0f, (-y - 40f) / 18f);
            int hw = Math.max(1, Math.round(4f - 3.4f * tip));
            g.fill(-hw - 1, y, hw + 2, y + 1, argb(0x101018, alpha));
            g.fill(-hw, y, hw + 1, y + 1, argb(mix(pal[0], 0xFFFFFF, (y == -20 ? 0.5f : 0.15f)), alpha));
            if (hw > 1) g.fill(0, y, 1, y + 1, argb(0xFFFFFF, alpha * 0.45f));
        }
        // saplar: kapalıyken bıçağı sarar (açı ~8°), açıkken aşağı açılır (~160°)
        float ang = (float) Math.toRadians(8 + 152 * Mth.clamp(open, 0f, 1f));
        for (int side = -1; side <= 1; side += 2) {
            g.pose().pushMatrix();
            g.pose().rotate(side * ang);
            g.fill(-3, -36, 4, -2, argb(0x000000, alpha));
            g.fill(-2, -35, 3, -3, argb(pal[1], alpha));
            for (int y = -32; y < -6; y += 6) g.fill(-2, y, 3, y + 1, argb(pal[2], alpha * 0.9f));
            g.fill(-2, -35, 3, -33, argb(pal[2], alpha));
            g.pose().popMatrix();
        }
        // menteşe
        g.fill(-2, -3, 3, 2, argb(0xC0C0C8, alpha));
        g.fill(-1, -2, 2, 1, argb(pal[2], alpha));
    }
}
