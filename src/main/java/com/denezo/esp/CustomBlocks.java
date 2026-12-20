package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Kullanıcının seçtiği "Özel Blok ESP" listesi (blok id'leri, örn. minecraft:diamond_ore). */
public final class CustomBlocks {
    private static final List<String> ids = new ArrayList<>();

    private CustomBlocks() {}

    public static List<String> ids() { return ids; }

    public static String joined() { return String.join(",", ids); }

    /** Config'den yükleme (tarama tetiklemez). */
    public static void setAll(String csv) {
        ids.clear();
        for (String part : csv.split(",")) {
            Block b = resolve(part);
            if (b != null) {
                String id = BuiltInRegistries.BLOCK.getKey(b).toString();
                if (!ids.contains(id)) ids.add(id);
            }
        }
    }

    /** "diamond_ore" veya "minecraft:diamond_ore" -> Block, yoksa null. */
    public static Block resolve(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (t.isEmpty()) return null;
        if (!t.contains(":")) t = "minecraft:" + t;
        Identifier id = Identifier.tryParse(t);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return null;
        Block b = BuiltInRegistries.BLOCK.getValue(id);
        return b == Blocks.AIR ? null : b;
    }

    public static boolean add(String text) {
        Block b = resolve(text);
        if (b == null) return false;
        String id = BuiltInRegistries.BLOCK.getKey(b).toString();
        if (!ids.contains(id)) ids.add(id);
        changed();
        return true;
    }

    public static void addBlock(Block b) {
        String id = BuiltInRegistries.BLOCK.getKey(b).toString();
        if (!ids.contains(id)) ids.add(id);
        changed();
    }

    public static void remove(String id) {
        ids.remove(id);
        changed();
    }

    public static void clear() {
        ids.clear();
        changed();
    }

    private static void changed() {
        EspConfig.save();
        Scanner.invalidateTable();
    }

    public static List<Block> blocks() {
        List<Block> out = new ArrayList<>();
        for (String id : ids) {
            Block b = resolve(id);
            if (b != null) out.add(b);
        }
        return out;
    }

    /** Her bloğa id'sinden türetilmiş parlak, sabit bir renk (HSV -> RGB). */
    public static int color(Block b) {
        int h = BuiltInRegistries.BLOCK.getKey(b).toString().hashCode();
        float hue = ((h & 0x7FFFFFFF) % 360) / 60f;
        float x = 1f - Math.abs(hue % 2f - 1f);
        float r, g, bl;
        switch ((int) hue) {
            case 0 -> { r = 1; g = x; bl = 0; }
            case 1 -> { r = x; g = 1; bl = 0; }
            case 2 -> { r = 0; g = 1; bl = x; }
            case 3 -> { r = 0; g = x; bl = 1; }
            case 4 -> { r = x; g = 0; bl = 1; }
            default -> { r = 1; g = 0; bl = x; }
        }
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (bl * 255);
    }
}
