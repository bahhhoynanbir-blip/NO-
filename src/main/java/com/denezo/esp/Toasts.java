package com.denezo.esp;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Sağ üstte kayarak gelen "olası base" bildirimi. */
public final class Toasts {
    private static Scanner.Alert current;
    private static int dist;
    private static long start;

    private Toasts() {}

    public static void register() {
        HudRenderCallback.EVENT.register(Toasts::render);
    }

    public static void show(Scanner.Alert alert) {
        Minecraft mc = Minecraft.getInstance();
        dist = 0;
        if (mc.player != null) {
            double dx = alert.x() - mc.player.getX(), dy = alert.y() - mc.player.getY(), dz = alert.z() - mc.player.getZ();
            dist = (int) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        current = alert;
        start = System.currentTimeMillis();
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (current == null) return;
        Minecraft mc = Minecraft.getInstance();
        long total = EspConfig.toastSeconds * 1000L;
        long el = System.currentTimeMillis() - start;
        if (el > total) {
            current = null;
            return;
        }

        int w = 196, h = 50, margin = 8;
        float in = Math.min(1f, el / 300f);               // içeri kayma
        float out = Math.min(1f, (total - el) / 300f);    // dışarı kayma
        float vis = Math.min(1f - (1f - in) * (1f - in), out);
        int x = mc.getWindow().getGuiScaledWidth() - margin - (int) (w * vis);
        int y = 10;

        boolean ug = current.underground();
        int accent = 0xFF000000 | (ug ? 0xFF7A00 : 0xFF2020);
        int glow = 0xFF000000 | Fx.hsv((float) (el * 0.12), 0.5f, 1f);

        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, glow);                // renk değiştiren çerçeve
        g.fill(x, y, x + w, y + h, 0xF0120A1E);                          // gövde
        g.fill(x, y, x + 4, y + h, accent);                              // sol vurgu şeridi
        g.drawString(mc.font, Component.literal("OLASI BASE BULUNDU").withStyle(ChatFormatting.BOLD),
                x + 10, y + 6, accent);
        g.drawString(mc.font, "Yakınında bir base olabilir", x + 10, y + 18, 0xFFFFFFFF);
        g.drawString(mc.font, "X " + current.x() + "  Y " + current.y() + "  Z " + current.z(), x + 10, y + 29, 0xFFE0D0FF);
        String tag = (ug ? "YER ALTI" : "YER ÜSTÜ") + " | " + dist + " blok";
        g.drawString(mc.font, tag, x + w - 6 - mc.font.width(tag), y + 39, 0xFF9A8AB0);

        int bar = (int) ((w - 4) * (1f - el / (float) total));           // kalan süre çubuğu
        g.fill(x + 4, y + h - 2, x + 4 + bar, y + h, accent);
    }
}
