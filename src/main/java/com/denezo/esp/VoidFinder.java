package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Boşluk Bulucu: yer altında, dışarıyla bağlantısı olmayan, kutuya benzeyen kapalı hava boşluklarını (gizli oda) bulur.
 * Chunk içinde tamamen kapalı olmalı; mağaralar düzensiz olduğu için "kutu benzerliği" ile elenir.
 */
public final class VoidFinder {
    private static final int SCAN_TOP = 56; // bu yüksekliğe kadar tara
    static final int VOID_COLOR = 0x00FFE0;

    private VoidFinder() {}

    public static List<Scanner.Box> scan(LevelChunk chunk, int cx, int cz) {
        List<Scanner.Box> out = new ArrayList<>();
        LevelChunkSection[] sections = chunk.getSections();
        if (sections.length == 0) return out;

        int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(0));
        int top = Math.min(SCAN_TOP, minY + sections.length * 16);
        int h = top - minY;
        if (h <= 4) return out;

        boolean[] air = new boolean[16 * h * 16];
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection sec = sections[i];
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int ly = 0; ly < 16; ly++) {
                int gy = baseY + ly - minY;
                if (gy < 0 || gy >= h) continue;
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        boolean a = sec == null || sec.hasOnlyAir() || sec.getBlockState(x, ly, z).isAir();
                        air[(gy * 16 + z) * 16 + x] = a;
                    }
                }
            }
        }

        int[] surf = new int[256];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) surf[z * 16 + x] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        }

        boolean[] seen = new boolean[air.length];
        int[] stack = new int[air.length];
        int baseX = SectionPos.sectionToBlockCoord(cx), baseZ = SectionPos.sectionToBlockCoord(cz);

        for (int start = 0; start < air.length && out.size() < 6 * 12; start++) {
            if (!air[start] || seen[start]) continue;

            int sp = 0, count = 0;
            boolean open = false;
            int x0 = 99, y0 = 99999, z0 = 99, x1 = -1, y1 = -1, z1 = -1;
            stack[sp++] = start;
            seen[start] = true;
            while (sp > 0) {
                int idx = stack[--sp];
                int x = idx & 15, z = (idx >> 4) & 15, y = idx >> 8;
                count++;
                x0 = Math.min(x0, x); x1 = Math.max(x1, x);
                z0 = Math.min(z0, z); z1 = Math.max(z1, z);
                y0 = Math.min(y0, y); y1 = Math.max(y1, y);
                if (x == 0 || x == 15 || z == 0 || z == 15) open = true;           // chunk sınırına dayanıyor
                if (y == h - 1 || minY + y >= surf[z * 16 + x] - 3) open = true;   // yüzeye / üste açık
                if (count > 1500) open = true;                                     // çok büyük: mağara

                if (x > 0) sp = push(air, seen, stack, sp, idx - 1);
                if (x < 15) sp = push(air, seen, stack, sp, idx + 1);
                if (z > 0) sp = push(air, seen, stack, sp, idx - 16);
                if (z < 15) sp = push(air, seen, stack, sp, idx + 16);
                if (y > 0) sp = push(air, seen, stack, sp, idx - 256);
                if (y < h - 1) sp = push(air, seen, stack, sp, idx + 256);
            }

            if (open || count < 12 || count > 1200) continue;
            int dx = x1 - x0 + 1, dy = y1 - y0 + 1, dz = z1 - z0 + 1;
            if (dx < 3 || dz < 3 || dy < 2 || dy > 12) continue;
            if (count < 0.65 * dx * dy * dz) continue; // düzensiz = doğal mağara

            Scanner.addWire(out, baseX + x0, minY + y0, baseZ + z0, baseX + x1 + 1, minY + y1 + 1, baseZ + z1 + 1,
                    0.05, VOID_COLOR, Scanner.VOID_KIND);
        }
        return out;
    }

    private static int push(boolean[] air, boolean[] seen, int[] stack, int sp, int idx) {
        if (air[idx] && !seen[idx]) {
            seen[idx] = true;
            stack[sp++] = idx;
        }
        return sp;
    }
}
