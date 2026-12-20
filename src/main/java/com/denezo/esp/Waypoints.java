package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

/** Kayıtlı koordinatlar. Dünyada ışın + disk olarak, HUD'da en yakın hedef olarak gösterilir. */
public final class Waypoints {
    public record WP(String name, int x, int y, int z, String dim) {}

    private static final List<WP> LIST = new ArrayList<>();

    private Waypoints() {}

    public static List<WP> all() { return LIST; }

    public static String dimension() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? "" : mc.level.dimension().toString();
    }

    public static void addHere(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String n = name == null || name.isBlank() ? "WP " + (LIST.size() + 1) : name.trim();
        LIST.add(new WP(n.replace(";", " ").replace("|", " "), mc.player.getBlockX(), mc.player.getBlockY(),
                mc.player.getBlockZ(), dimension()));
        EspConfig.save();
    }

    public static void add(String name, int x, int y, int z) {
        LIST.add(new WP(name.replace(";", " ").replace("|", " "), x, y, z, dimension()));
        EspConfig.save();
    }

    public static void remove(int i) {
        if (i >= 0 && i < LIST.size()) LIST.remove(i);
        EspConfig.save();
    }

    /** Bulunduğun boyuttaki en yakın waypoint (yoksa null). */
    public static WP nearest() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        String dim = dimension();
        WP best = null;
        double bd = Double.MAX_VALUE;
        for (WP w : LIST) {
            if (!w.dim().equals(dim)) continue;
            double dx = w.x() + 0.5 - mc.player.getX(), dz = w.z() + 0.5 - mc.player.getZ();
            double d = dx * dx + dz * dz;
            if (d < bd) { bd = d; best = w; }
        }
        return best;
    }

    public static String serialize() {
        StringBuilder sb = new StringBuilder();
        for (WP w : LIST) {
            if (sb.length() > 0) sb.append(';');
            sb.append(w.name()).append('|').append(w.x()).append('|').append(w.y()).append('|').append(w.z())
                    .append('|').append(w.dim());
        }
        return sb.toString();
    }

    public static void load(String s) {
        LIST.clear();
        if (s == null || s.isBlank()) return;
        for (String part : s.split(";")) {
            String[] f = part.split("\\|");
            if (f.length < 5) continue;
            try {
                LIST.add(new WP(f[0], Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4]));
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
