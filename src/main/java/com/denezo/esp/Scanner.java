package com.denezo.esp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Yüklü chunk'ları bütçeli (tick başına N chunk) tarar, sonuçları chunk bazında saklar.
 * Modül aç/kapa işlemi yeniden tarama gerektirmez; sadece liste yeniden süzülür.
 */
public final class Scanner {

    public static final int STORAGE_KIND = 0, BASE_KIND = 1, SUS_KIND = 2, ENTITY_KIND = 3,
            SPAWNER_KIND = 4, CPVP_KIND = 5, UG_KIND = 6, CUSTOM_KIND = 7, VOID_KIND = 8;

    /** Çizilecek kutu (dünya koordinatı) + RGB renk. */
    public record Box(double x0, double y0, double z0, double x1, double y1, double z1, int rgb, int kind) {}

    /** Bir blok türünün sınıfı: çizim türü (-1 = çizme), renk, sus puanı, yer altı puanı. */
    private record Cls(int kind, int color, int weight, int ugWeight) {}

    /** Şüpheli base bildirimi (underground: yer altı mı). */
    public record Alert(boolean underground, int x, int y, int z, int score) {}

    /** Bir chunk'ın tarama sonucu. susPos/ugPos null değilse eşik aşılmıştır (bildirim için). */
    private record ChunkData(List<Box> boxes, int[] susPos, int susScore, int[] ugPos, int ugScore) {}

    // ---- Renkler (RGB) ----
    static final int CHEST = 0xFFA500, ENDER = 0xA020F0, SHULKER = 0xFF55FF, BARREL = 0xC08040,
            MACHINE = 0xB0B0B0, STORAGE_MISC = 0xE0C060;
    static final int BED = 0xFF3333, WORKSTATION = 0x33FF33, UTILITY = 0x33DDFF, RARE = 0xFFFF33,
            PORTAL = 0x8844FF, SIGN = 0xFFFFFF;
    static final int SPAWNER_COLOR = 0xFF2020;
    /** CPVP araçlarının hepsi tek renk: pembe. */
    static final int CPVP_COLOR = 0xFF00AA;
    static final int ENT_STORAGE = 0xFF8800, ENT_DECOR = 0x00FFAA;
    static final int SUS = 0xFF2020;
    static final int UG_COLOR = 0xFF7A00;

    private static final double INSET = 0.04;

    private static volatile List<Box> blockBoxes = Collections.emptyList();
    private static volatile List<Box> entityBoxes = Collections.emptyList();

    private static final Map<Long, ChunkData> cache = new HashMap<>();
    private static final Set<Long> alerted = new HashSet<>();
    private static final ArrayDeque<Alert> pendingAlerts = new ArrayDeque<>();

    private static long[] queue = new long[0];
    private static int cursor = 0, qcx, qcz, qr = -1, cooldown = 0, publishTimer = 0;
    private static boolean dirty = true, rescan = true;
    private static ClientLevel lastLevel;

    private static Map<Block, Cls> table;

    private Scanner() {}

    public static List<Box> blockBoxes() { return blockBoxes; }
    public static List<Box> entityBoxes() { return entityBoxes; }

    /** Sadece listeyi yeniden süz (modül aç/kapa). */
    public static void markDirty() { dirty = true; }

    /** Tüm chunk'ları yeniden tara (eşik/menzil değişti). */
    public static void requestRescan() { rescan = true; dirty = true; }

    public static void clear() {
        blockBoxes = Collections.emptyList();
        entityBoxes = Collections.emptyList();
    }

    public static void clearMemory() {
        cache.clear();
        alerted.clear();
        pendingAlerts.clear();
        blockBoxes = Collections.emptyList();
        requestRescan();
    }

    public static Alert pollAlert() { return pendingAlerts.poll(); }

    // ------------------------------------------------------------ blok sınıflandırma tablosu

    private static Map<Block, Cls> table() {
        if (table == null) {
            table = buildTable();
            // Kullanıcının seçtiği bloklar (kind < 0 olan yer altı işaretçilerinin üstüne yazar)
            for (Block b : CustomBlocks.blocks()) {
                Cls old = table.get(b);
                if (old == null || old.kind() < 0) {
                    table.put(b, new Cls(CUSTOM_KIND, CustomBlocks.color(b), 0, old == null ? 0 : old.ugWeight()));
                }
            }
        }
        return table;
    }

    /** Özel blok listesi değişti: tabloyu yeniden kur ve tara. */
    public static void invalidateTable() {
        table = null;
        requestRescan();
    }

    private static Map<Block, Cls> buildTable() {
        Map<Block, Cls> m = new HashMap<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            BlockState s = b.defaultBlockState();
            if (b instanceof ChestBlock) m.put(b, new Cls(STORAGE_KIND, CHEST, 1, 1));
            else if (s.is(BlockTags.SHULKER_BOXES)) m.put(b, new Cls(STORAGE_KIND, SHULKER, 5, 4));
            else if (s.is(BlockTags.BEDS)) m.put(b, new Cls(BASE_KIND, BED, 4, 4));
            else if (s.is(BlockTags.ALL_SIGNS)) m.put(b, new Cls(BASE_KIND, SIGN, 2, 0));
            else if (s.is(BlockTags.DOORS)) m.put(b, new Cls(-1, 0, 0, 2));
        }
        // Depo
        m.put(Blocks.ENDER_CHEST, new Cls(STORAGE_KIND, ENDER, 2, 4));
        m.put(Blocks.BARREL, new Cls(STORAGE_KIND, BARREL, 1, 1));
        for (Block b : new Block[]{Blocks.HOPPER, Blocks.DROPPER, Blocks.DISPENSER, Blocks.FURNACE,
                Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.CRAFTER, Blocks.BREWING_STAND}) {
            m.put(b, new Cls(STORAGE_KIND, MACHINE, 1, 1));
        }
        m.put(Blocks.CHISELED_BOOKSHELF, new Cls(STORAGE_KIND, STORAGE_MISC, 1, 0));
        m.put(Blocks.DECORATED_POT, new Cls(STORAGE_KIND, STORAGE_MISC, 1, 0));
        // Üs
        for (Block b : new Block[]{Blocks.CRAFTING_TABLE, Blocks.SMITHING_TABLE, Blocks.FLETCHING_TABLE,
                Blocks.CARTOGRAPHY_TABLE, Blocks.STONECUTTER, Blocks.GRINDSTONE, Blocks.LOOM}) {
            m.put(b, new Cls(BASE_KIND, WORKSTATION, 1, 2));
        }
        for (Block b : new Block[]{Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL, Blocks.ENCHANTING_TABLE}) {
            m.put(b, new Cls(BASE_KIND, UTILITY, 3, 3));
        }
        for (Block b : new Block[]{Blocks.LECTERN, Blocks.JUKEBOX, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE,
                Blocks.COMPOSTER, Blocks.BELL}) {
            m.put(b, new Cls(BASE_KIND, UTILITY, 1, 1));
        }
        for (Block b : new Block[]{Blocks.BEACON, Blocks.CONDUIT, Blocks.LODESTONE}) {
            m.put(b, new Cls(BASE_KIND, RARE, 4, 4));
        }
        m.put(Blocks.NETHER_PORTAL, new Cls(BASE_KIND, PORTAL, 0, 0));
        // Spawner
        m.put(Blocks.SPAWNER, new Cls(SPAWNER_KIND, SPAWNER_COLOR, 0, 0));
        m.put(Blocks.TRIAL_SPAWNER, new Cls(SPAWNER_KIND, SPAWNER_COLOR, 0, 0));
        // CPVP: tek renk
        m.put(Blocks.RESPAWN_ANCHOR, new Cls(CPVP_KIND, CPVP_COLOR, 0, 0));
        m.put(Blocks.TNT, new Cls(CPVP_KIND, CPVP_COLOR, 0, 0));
        // Sadece yer altı işaretleyicileri (çizilmez, puan verir)
        for (Block b : new Block[]{Blocks.TORCH, Blocks.WALL_TORCH, Blocks.SOUL_TORCH, Blocks.SOUL_WALL_TORCH}) {
            m.put(b, new Cls(-1, 0, 0, 1));
        }
        for (Block b : new Block[]{Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.SEA_LANTERN, Blocks.REDSTONE_LAMP}) {
            m.put(b, new Cls(-1, 0, 0, 3));
        }
        m.put(Blocks.GLASS, new Cls(-1, 0, 0, 2));
        m.put(Blocks.GLASS_PANE, new Cls(-1, 0, 0, 1));
        return m;
    }

    // ------------------------------------------------------------ blok taraması

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /** Her tick çağrılır: bütçe kadar chunk tarar, gerektiğinde çizim listesini günceller. */
    public static void tickBlocks(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;

        if (level != lastLevel) {
            cache.clear();
            alerted.clear();
            pendingAlerts.clear();
            lastLevel = level;
            rescan = true;
        }

        int pcx = SectionPos.blockToSectionCoord(mc.player.getBlockX());
        int pcz = SectionPos.blockToSectionCoord(mc.player.getBlockZ());
        int r = EspConfig.effectiveRadius();

        if (rescan || qr != r || Math.abs(pcx - qcx) > 1 || Math.abs(pcz - qcz) > 1
                || (cursor >= queue.length && --cooldown <= 0)) {
            rebuildQueue(pcx, pcz, r);
            rescan = false;
        }

        Map<Block, Cls> t = table();
        int scanned = 0, checked = 0, budget = EspConfig.blockBudget();
        while (cursor < queue.length && scanned < budget && checked < 4000) {
            long k = queue[cursor++];
            checked++;
            int cx = (int) (k >> 32), cz = (int) k;
            if (!level.hasChunk(cx, cz)) continue; // yüklü değil: hafızadaki kayıt (varsa) kalır
            ChunkData d = scanChunk(level, level.getChunk(cx, cz), cx, cz, t);
            scanned++;
            if (d == null) {
                cache.remove(k);
            } else {
                cache.put(k, d);
                queueAlerts(k, d);
            }
        }
        if (scanned > 0) dirty = true;
        if (scanned > 0 && cursor >= queue.length) cooldown = EspConfig.cycleCooldown();

        if (++publishTimer >= 20) {
            publishTimer = 0;
            dirty = true;
        }
        if (dirty) {
            dirty = false;
            publish(level, pcx, pcz, r);
        }
    }

    /** Oyuncuya en yakın chunk'tan dışa doğru halkalar halinde sıra oluşturur. */
    private static void rebuildQueue(int pcx, int pcz, int r) {
        int n = (2 * r + 1) * (2 * r + 1);
        long[] q = new long[n];
        int i = 0;
        q[i++] = key(pcx, pcz);
        for (int d = 1; d <= r; d++) {
            for (int x = -d; x <= d; x++) {
                q[i++] = key(pcx + x, pcz - d);
                q[i++] = key(pcx + x, pcz + d);
            }
            for (int z = -d + 1; z <= d - 1; z++) {
                q[i++] = key(pcx - d, pcz + z);
                q[i++] = key(pcx + d, pcz + z);
            }
        }
        queue = q;
        cursor = 0;
        qcx = pcx;
        qcz = pcz;
        qr = r;
        cooldown = 0;
    }

    private static void publish(ClientLevel level, int pcx, int pcz, int r) {
        boolean memory = Mod.MEMORY.on;
        int keep = memory ? EspConfig.memoryChunks : r + 1;
        cache.keySet().removeIf(k -> {
            int cx = (int) (k >> 32), cz = (int) (long) k;
            if (Math.abs(cx - pcx) > keep || Math.abs(cz - pcz) > keep) return true;
            return !memory && !level.hasChunk(cx, cz);
        });

        int max = EspConfig.maxBoxes();
        List<Box> out = new ArrayList<>();
        outer:
        for (ChunkData d : cache.values()) {
            for (Box b : d.boxes()) {
                if (!enabled(b.kind())) continue;
                out.add(b);
                if (out.size() >= max) break outer;
            }
        }
        blockBoxes = out;
    }

    private static boolean enabled(int kind) {
        return switch (kind) {
            case STORAGE_KIND -> Mod.STORAGE.on;
            case BASE_KIND -> Mod.BASE.on;
            case SPAWNER_KIND -> Mod.SPAWNER.on;
            case CPVP_KIND -> Mod.CPVP.on;
            case SUS_KIND -> Mod.SUS_CHUNK.on;
            case UG_KIND -> Mod.UNDERGROUND.on;
            case CUSTOM_KIND -> Mod.CUSTOM.on;
            case VOID_KIND -> Mod.VOIDS.on;
            default -> false;
        };
    }

    private static void queueAlerts(long k, ChunkData d) {
        if (!Mod.ALERTS.on || pendingAlerts.size() > 40) return;
        if (d.susPos() != null && alerted.add(k * 2)) {
            int[] p = d.susPos();
            pendingAlerts.add(new Alert(false, p[0], p[1], p[2], d.susScore()));
        }
        if (d.ugPos() != null && alerted.add(k * 2 + 1)) {
            int[] p = d.ugPos();
            pendingAlerts.add(new Alert(true, p[0], p[1], p[2], d.ugScore()));
        }
    }

    private static ChunkData scanChunk(ClientLevel level, LevelChunk chunk, int cx, int cz, Map<Block, Cls> t) {
        boolean overworld = level.dimension() == Level.OVERWORLD;
        LevelChunkSection[] sections = chunk.getSections();
        List<Box> out = new ArrayList<>();
        List<Box> ugBoxes = new ArrayList<>();
        int sus = 0, ug = 0;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int ux0 = Integer.MAX_VALUE, uy0 = Integer.MAX_VALUE, uz0 = Integer.MAX_VALUE;
        int ux1 = Integer.MIN_VALUE, uy1 = Integer.MIN_VALUE, uz1 = Integer.MIN_VALUE;
        int baseX = SectionPos.sectionToBlockCoord(cx);
        int baseZ = SectionPos.sectionToBlockCoord(cz);

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            if (!section.getStates().maybeHas(s -> t.containsKey(s.getBlock()))) continue;

            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));

            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState s = section.getBlockState(x, y, z);
                        if (s.isAir()) continue;
                        Cls c = t.get(s.getBlock());
                        if (c == null) continue;

                        int wx = baseX + x, wy = baseY + y, wz = baseZ + z;

                        if (c.kind() >= 0) {
                            out.add(new Box(wx + INSET, wy + INSET, wz + INSET,
                                    wx + 1 - INSET, wy + 1 - INSET, wz + 1 - INSET, c.color(), c.kind()));
                            // Yüzey (yer üstü) base puanı: yüzeyin 6+ altındakiler yer altı sayılır
                            boolean under = overworld && wy < chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 6;
                            if (c.weight() > 0 && !under) {
                                sus += c.weight();
                                minY = Math.min(minY, wy);
                                maxY = Math.max(maxY, wy);
                            }
                        }

                        // Yer altı: yüzeyin en az 6 blok altındaki oyuncu yapımı işaretleyiciler
                        if (overworld && c.ugWeight() > 0
                                && wy < chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 6) {
                            ug += c.ugWeight();
                            ugBoxes.add(new Box(wx + 0.3, wy + 0.3, wz + 0.3, wx + 0.7, wy + 0.7, wz + 0.7,
                                    UG_COLOR, UG_KIND));
                            ux0 = Math.min(ux0, wx); uy0 = Math.min(uy0, wy); uz0 = Math.min(uz0, wz);
                            ux1 = Math.max(ux1, wx); uy1 = Math.max(uy1, wy); uz1 = Math.max(uz1, wz);
                        }
                    }
                }
            }
        }

        int[] susPos = null, ugPos = null;
        if (sus >= EspConfig.susThreshold && minY <= maxY) {
            addWire(out, baseX, minY, baseZ, baseX + 16, maxY + 1, baseZ + 16, 0.08, SUS, SUS_KIND);
            for (int ry = (Math.floorDiv(minY, 16) + 1) * 16; ry < maxY; ry += 16) {
                double rt = 0.06;
                out.add(new Box(baseX, ry, baseZ, baseX + 16, ry + rt, baseZ + rt, SUS, SUS_KIND));
                out.add(new Box(baseX, ry, baseZ + 16 - rt, baseX + 16, ry + rt, baseZ + 16, SUS, SUS_KIND));
                out.add(new Box(baseX, ry, baseZ, baseX + rt, ry + rt, baseZ + 16, SUS, SUS_KIND));
                out.add(new Box(baseX + 16 - rt, ry, baseZ, baseX + 16, ry + rt, baseZ + 16, SUS, SUS_KIND));
            }
            susPos = new int[]{baseX + 8, (minY + maxY) / 2, baseZ + 8};
        }
        if (ug >= EspConfig.ugThreshold) {
            out.addAll(ugBoxes);
            addSlabs(out, baseX, baseZ, uy0 - 1, uy1 + 2, UG_COLOR, UG_KIND);
            ugPos = new int[]{(ux0 + ux1) / 2, (uy0 + uy1) / 2, (uz0 + uz1) / 2};
        }
        if (Mod.VOIDS.on) out.addAll(VoidFinder.scan(chunk, cx, cz));
        if (out.isEmpty()) return null;
        return new ChunkData(out, susPos, sus, ugPos, ug);
    }

    /** Alanın 12 kenarını ince çubuklarla çizer (tel kafes). */
    static void addWire(List<Box> list, double x0, double y0, double z0, double x1, double y1, double z1,
                        double t, int color, int kind) {
        list.add(new Box(x0, y0, z0, x0 + t, y1, z0 + t, color, kind));
        list.add(new Box(x1 - t, y0, z0, x1, y1, z0 + t, color, kind));
        list.add(new Box(x0, y0, z1 - t, x0 + t, y1, z1, color, kind));
        list.add(new Box(x1 - t, y0, z1 - t, x1, y1, z1, color, kind));
        for (double y : new double[]{y0, y1 - t}) {
            list.add(new Box(x0, y, z0, x1, y + t, z0 + t, color, kind));
            list.add(new Box(x0, y, z1 - t, x1, y + t, z1, color, kind));
            list.add(new Box(x0, y, z0, x0 + t, y + t, z1, color, kind));
            list.add(new Box(x1 - t, y, z0, x1, y + t, z1, color, kind));
        }
    }

    /** Chunk'ın tamamını kaplayan iki ince plaka: biri en alt, biri en üst yükseklikte (üstten ve alttan görünür). */
    private static void addSlabs(List<Box> list, int x, int z, double yBottom, double yTop, int color, int kind) {
        double t = 0.12;
        list.add(new Box(x, yBottom, z, x + 16, yBottom + t, z + 16, color, kind));
        list.add(new Box(x, yTop - t, z, x + 16, yTop, z + 16, color, kind));
    }

    // ------------------------------------------------------------ varlık taraması

    public static void scanEntities(Minecraft mc) {
        boolean ent = Mod.ENTITIES.on, cp = Mod.CPVP.on;
        if ((!ent && !cp) || mc.level == null || mc.player == null) {
            if (!entityBoxes.isEmpty()) entityBoxes = Collections.emptyList();
            return;
        }
        double maxDist = EspConfig.effectiveRadius() * 16.0;
        double maxDistSq = maxDist * maxDist;
        double px = mc.player.getX(), pz = mc.player.getZ();
        int cap = EspConfig.maxEntities();

        List<Box> out = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            double dx = e.getX() - px, dz = e.getZ() - pz;
            if (dx * dx + dz * dz > maxDistSq) continue;

            EntityType<?> type = e.getType();
            int color = 0, kind = ENTITY_KIND;
            if (cp && (type == EntityType.END_CRYSTAL || type == EntityType.TNT || type == EntityType.TNT_MINECART)) {
                color = CPVP_COLOR;
                kind = CPVP_KIND;
            } else if (ent) {
                color = entityColor(type);
            }
            if (color == 0) continue;
            AABB bb = e.getBoundingBox();
            out.add(new Box(bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ, color, kind));
            if (out.size() >= cap) break;
        }
        entityBoxes = out;
    }

    static int entityColor(EntityType<?> type) {
        if (type == EntityType.CHEST_MINECART || type == EntityType.HOPPER_MINECART) return ENT_STORAGE;
        String path = EntityType.getKey(type).getPath();
        if (path.endsWith("chest_boat") || path.endsWith("chest_raft")) return ENT_STORAGE;
        if (type == EntityType.ITEM_FRAME || type == EntityType.GLOW_ITEM_FRAME
                || type == EntityType.ARMOR_STAND || type == EntityType.PAINTING) return ENT_DECOR;
        return 0;
    }
}
