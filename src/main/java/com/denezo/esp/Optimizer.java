package com.denezo.esp;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundSource;

/**
 * Optimize modülleri: her biri oyunun bir görsel ayar grubunu düşürür, kapatınca senin eski değerini geri yükler.
 * "FPS Optimizer (hepsi)" ilk 6 grubu birden uygular. Render mesafesine ve DenezoEsp ayarlarına dokunmaz.
 * Rahatlık modülleri (sarsıntı, FOV efekti vb.) aynı mantıkla çalışır.
 */
public final class Optimizer {
    private Optimizer() {}

    private record Group(String id, Mod mod, boolean master, Function<Options, String> get,
                         BiConsumer<Options, String> set, Consumer<Options> apply) {}

    private static final Group[] GROUPS = {
        new Group("particles", Mod.OPT_PARTICLES, true,
            o -> Integer.toString(o.particles().get().ordinal()),
            (o, v) -> o.particles().set(ParticleStatus.values()[idx(v, ParticleStatus.values().length)]),
            o -> o.particles().set(ParticleStatus.MINIMAL)),
        new Group("clouds", Mod.OPT_CLOUDS, true,
            o -> Integer.toString(o.cloudStatus().get().ordinal()),
            (o, v) -> o.cloudStatus().set(CloudStatus.values()[idx(v, CloudStatus.values().length)]),
            o -> o.cloudStatus().set(CloudStatus.OFF)),
        new Group("shadows", Mod.OPT_SHADOWS, true,
            o -> Boolean.toString(o.entityShadows().get()),
            (o, v) -> o.entityShadows().set(Boolean.parseBoolean(v)),
            o -> o.entityShadows().set(false)),
        new Group("distance", Mod.OPT_DISTANCE, true,
            o -> o.entityDistanceScaling().get() + "|" + o.simulationDistance().get(),
            (o, v) -> {
                String[] a = v.split("\\|");
                o.entityDistanceScaling().set(Double.parseDouble(a[0]));
                o.simulationDistance().set(Integer.parseInt(a[1]));
            },
            o -> {
                boolean hard = EspConfig.optLevel >= 2;
                o.entityDistanceScaling().set(hard ? 0.5 : 0.75);
                if (hard) o.simulationDistance().set(Math.min(o.simulationDistance().get(), 6));
            }),
        new Group("framerate", Mod.OPT_FRAMERATE, true,
            o -> o.enableVsync().get() + "|" + o.framerateLimit().get(),
            (o, v) -> {
                String[] a = v.split("\\|");
                o.enableVsync().set(Boolean.parseBoolean(a[0]));
                o.framerateLimit().set(Integer.parseInt(a[1]));
            },
            o -> {
                o.enableVsync().set(false);
                o.framerateLimit().set(260);
            }),
        new Group("biome", Mod.OPT_BIOME, true,
            o -> Integer.toString(o.biomeBlendRadius().get()),
            (o, v) -> o.biomeBlendRadius().set(Integer.parseInt(v)),
            o -> o.biomeBlendRadius().set(0)),
        // ---- rahatlık (hepsi modülüne dahil değil)
        new Group("bob", Mod.NO_BOB, false,
            o -> Boolean.toString(o.bobView().get()),
            (o, v) -> o.bobView().set(Boolean.parseBoolean(v)),
            o -> o.bobView().set(false)),
        new Group("tilt", Mod.NO_TILT, false,
            o -> Double.toString(o.damageTiltStrength().get()),
            (o, v) -> o.damageTiltStrength().set(Double.parseDouble(v)),
            o -> o.damageTiltStrength().set(0.0)),
        new Group("fovfx", Mod.CALM_FOV, false,
            o -> Double.toString(o.fovEffectScale().get()),
            (o, v) -> o.fovEffectScale().set(Double.parseDouble(v)),
            o -> o.fovEffectScale().set(0.0)),
        new Group("screenfx", Mod.NO_DARK, false,
            o -> Double.toString(o.darknessEffectScale().get()),
            (o, v) -> o.darknessEffectScale().set(Double.parseDouble(v)),
            o -> o.darknessEffectScale().set(0.0)),
        new Group("autojump", Mod.NO_AUTOJUMP, false,
            o -> Boolean.toString(o.autoJump().get()),
            (o, v) -> o.autoJump().set(Boolean.parseBoolean(v)),
            o -> o.autoJump().set(false)),
        new Group("togglesneak", Mod.TOGGLE_SNEAK, false,
            o -> Boolean.toString(o.toggleCrouch().get()),
            (o, v) -> o.toggleCrouch().set(Boolean.parseBoolean(v)),
            o -> o.toggleCrouch().set(true)),
        new Group("chatfade", Mod.CHAT_FADE, false,
            o -> Double.toString(o.chatOpacity().get()),
            (o, v) -> o.chatOpacity().set(Double.parseDouble(v)),
            o -> o.chatOpacity().set(0.35)),
        bool("subtitles", Mod.SUBTITLES, Options::showSubtitles, true),
        bool("reduceddebug", Mod.REDUCED_DEBUG, Options::reducedDebugInfo, true),
        dbl("chatscale", Mod.CHAT_SMALL, Options::chatScale, 0.7),
        dbl("textbg", Mod.TEXT_BG, Options::textBackgroundOpacity, 0.0),
        dbl("glintstrength", Mod.GLINT_OFF, Options::glintStrength, 0.0),
        dbl("distortion", Mod.DISTORTION_OFF, Options::screenEffectScale, 0.0),
        dbl("sensitivity", Mod.SENS_LOW, Options::sensitivity, 0.25),
        dbl("mutemusic", Mod.MUTE_MUSIC, o -> o.getSoundSourceOptionInstance(SoundSource.MUSIC), 0.0),
        dbl("muteweather", Mod.MUTE_WEATHER, o -> o.getSoundSourceOptionInstance(SoundSource.WEATHER), 0.0),
        dbl("muteambient", Mod.MUTE_AMBIENT, o -> o.getSoundSourceOptionInstance(SoundSource.AMBIENT), 0.0),
        bool("togglesprint", Mod.TOGGLE_SPRINT, Options::toggleSprint, true),
        bool("rawinput", Mod.RAW_INPUT, Options::rawMouseInput, true),
        bool("discretescroll", Mod.DISCRETE_SCROLL, Options::discreteMouseScroll, true),
        new Group("flash", Mod.NO_FLASH, false,
            o -> Boolean.toString(o.hideLightningFlash().get()),
            (o, v) -> o.hideLightningFlash().set(Boolean.parseBoolean(v)),
            o -> o.hideLightningFlash().set(true)),
    };

    private static Group dbl(String id, Mod m, Function<Options, OptionInstance<Double>> f, double value) {
        return new Group(id, m, false, o -> Double.toString(f.apply(o).get()),
            (o, s) -> f.apply(o).set(Double.parseDouble(s)), o -> f.apply(o).set(value));
    }

    private static Group bool(String id, Mod m, Function<Options, OptionInstance<Boolean>> f, boolean value) {
        return new Group(id, m, false, o -> Boolean.toString(f.apply(o).get()),
            (o, s) -> f.apply(o).set(Boolean.parseBoolean(s)), o -> f.apply(o).set(value));
    }

    private static int idx(String v, int len) {
        try { return Math.max(0, Math.min(len - 1, Integer.parseInt(v))); }
        catch (NumberFormatException e) { return 0; }
    }

    /** Bu modül Optimizer tarafından yönetiliyor mu? */
    public static boolean handles(Mod m) {
        if (m == Mod.OPTIMIZER) return true;
        for (Group g : GROUPS) if (g.mod == m) return true;
        return false;
    }

    /** Her grup için: isteniyorsa uygular (eskiyi saklayarak), istenmiyorsa eski değeri geri yükler. */
    public static void sync() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;
        Options o = mc.options;
        boolean changed = false;
        for (Group g : GROUPS) {
            boolean want = g.mod.on || (g.master && Mod.OPTIMIZER.on);
            boolean saved = EspConfig.optOrig.containsKey(g.id);
            try {
                if (want) {
                    if (!saved) {
                        EspConfig.optOrig.put(g.id, g.get.apply(o));
                        changed = true;
                    }
                    g.apply.accept(o);
                } else if (saved) {
                    g.set.accept(o, EspConfig.optOrig.remove(g.id));
                    changed = true;
                }
            } catch (RuntimeException ignored) {
                // ayar aralığı uyuşmazsa oyunu bozma
                EspConfig.optOrig.remove(g.id);
            }
        }
        if (changed) {
            try { o.save(); } catch (RuntimeException ignored) { }
        }
        EspConfig.save();
    }
}
