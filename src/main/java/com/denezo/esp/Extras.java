package com.denezo.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Küçük yardımcı modüller: Fullbright, Otomatik Koşu, FOV/Zoom ölçeği, el hızı. */
public final class Extras {
    private static boolean nvApplied, sprintForced;
    private static double zoomAnim = 1.0;

    private Extras() {}

    // ------------------------------------------------------------ mixin tarafından okunur (render thread)

    /** FOV çarpanı: FOV Değiştirici (30–150) ve Zoom (tuş basılıyken) birlikte. */
    public static double fovScale() {
        double k = 1.0;
        Minecraft mc = Minecraft.getInstance();
        if (Mod.FOV.on && mc.options != null) {
            int vanilla = Math.max(30, mc.options.fov().get());
            k = EspConfig.fovValue / (double) vanilla;
        }
        boolean zoom = Mod.ZOOM.on && Mod.ZOOM.key != null && Mod.ZOOM.key.isDown() && mc.screen == null;
        double target = zoom ? 1.0 / EspConfig.zoomLevel : 1.0;
        zoomAnim += (target - zoomAnim) * 0.25;
        if (Math.abs(zoomAnim - target) < 0.002) zoomAnim = target;
        return k * zoomAnim;
    }

    public static boolean isLocalPlayer(Object o) {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null && o == mc.player;
    }

    public static boolean viewModelOn() { return Mod.VIEWMODEL.on; }
    public static float vmScale() { return EspConfig.vmScale / 100f; }
    public static float vmX() { return EspConfig.vmX / 100f * 0.6f; }
    public static float vmY() { return EspConfig.vmY / 100f * 0.6f; }
    public static float vmZ() { return EspConfig.vmZ / 100f * 0.6f; }
    public static float vmRot() { return EspConfig.vmRot; }

    public static int swingDuration(int base) {
        if (!Mod.SWING.on) return base;
        return Math.max(2, Math.round(base * 100f / EspConfig.swingPct));
    }

    // ------------------------------------------------------------ her tick

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) {
            nvApplied = false;
            sprintForced = false;
            return;
        }

        // Fullbright: yalnızca istemci tarafında gece görüşü efekti (sunucuya bildirilmez)
        if (Mod.FULLBRIGHT.on) {
            MobEffectInstance cur = p.getEffect(MobEffects.NIGHT_VISION);
            if (cur == null || cur.getDuration() < 600) {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 2400, 0, false, false, false));
            }
            nvApplied = true;
        } else if (nvApplied) {
            p.removeEffect(MobEffects.NIGHT_VISION);
            nvApplied = false;
        }

        // Otomatik Koşu: ileri tuşuna basılıyken koş tuşunu basılı tutar (vanilla "koşu" ile aynı girdi)
        if (Mod.SPRINT.on && !FreeCam.active() && mc.screen == null) {
            boolean forward = mc.options.keyUp.isDown();
            if (forward && !p.isShiftKeyDown()) {
                mc.options.keySprint.setDown(true);
                sprintForced = true;
            } else if (sprintForced) {
                mc.options.keySprint.setDown(false);
                sprintForced = false;
            }
        } else if (sprintForced) {
            mc.options.keySprint.setDown(false);
            sprintForced = false;
        }
    }
}
