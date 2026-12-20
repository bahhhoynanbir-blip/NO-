package com.denezo.esp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Kendi pipeline'larını kullanır, vanilla'ya dokunmaz.
 *  - BOXES: derinlik testi kapalı (duvar arkası görünür), yarı saydam kutular.
 *  - SKY: derinlik testi açık, sadece boş (gökyüzü) pikselleri boyar; yarıçap render mesafesine göre ayarlanır,
 *         böylece uzaktaki arazi örtülmez.
 */
public final class EspRenderer {

    private static final RenderPipeline BOXES = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath(EspClient.MOD_ID, "pipeline/esp_boxes"))
                    .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                    .withCull(false)
                    .withDepthWrite(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .build());

    private static final RenderPipeline SKY = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath(EspClient.MOD_ID, "pipeline/esp_sky"))
                    .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                    .withCull(false)
                    .withDepthWrite(false)
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .build());

    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(1 << 18);
    private static MappableRingBuffer boxRing, skyRing;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private EspRenderer() {}

    public static void render(WorldRenderContext context) {
        Fx.tick();
        styled = 0;
        boolean sky = Mod.SKYBOX.on, overlay = Mod.OVERLAY.on;
        List<Scanner.Box> blocks = Scanner.blockBoxes();
        List<Scanner.Box> entities = Scanner.entityBoxes();
        BlockPos target = overlay ? targetedBlock() : null;
        boolean extra = Mod.CHUNKBORDER.on || (Mod.WAYPOINTS.on && !Waypoints.all().isEmpty());
        if (!sky && !extra && target == null && blocks.isEmpty() && entities.isEmpty()) return;

        Vec3 cam = context.worldState().cameraRenderState.pos;
        Matrix4fc pose = context.matrices().last().pose();

        if (sky) drawSky(pose);

        if (!extra && target == null && blocks.isEmpty() && entities.isEmpty()) return;

        BufferBuilder buffer = new BufferBuilder(ALLOCATOR, BOXES.getVertexFormatMode(), BOXES.getVertexFormat());
        Entity viewer = Minecraft.getInstance().getCameraEntity();
        Vec3 look = viewer != null ? viewer.getViewVector(1f) : null;
        for (Scanner.Box b : blocks) if (!behind(b, cam, look)) addBox(pose, buffer, b, cam);
        for (Scanner.Box b : entities) if (!behind(b, cam, look)) addBox(pose, buffer, b, cam);
        if (Mod.OUTLINE.on) addOutlines(pose, buffer, blocks, entities, cam);
        if (Mod.TRACERS.on) addTracers(pose, buffer, blocks, entities, cam);
        if (Mod.CHUNKBORDER.on) addChunkBorder(pose, buffer, cam);
        if (Mod.WAYPOINTS.on) addWaypoints(pose, buffer, cam);
        if (target != null) addOverlay(pose, buffer, target, cam);

        MeshData mesh = buffer.build();
        if (mesh == null) return;
        boxRing = draw(mesh, BOXES, boxRing);
    }

    /** Kameranın arkasındaki kutuları çizme (FPS kazancı). Büyük kutular için pay bırakılır. */
    private static boolean behind(Scanner.Box box, Vec3 cam, Vec3 look) {
        if (look == null) return false;
        double dx = (box.x0() + box.x1()) / 2 - cam.x, dy = (box.y0() + box.y1()) / 2 - cam.y,
                dz = (box.z0() + box.z1()) / 2 - cam.z;
        return dx * look.x + dy * look.y + dz * look.z < -24.0;
    }

    private static BlockPos targetedBlock() {
        HitResult hr = Minecraft.getInstance().hitResult;
        if (hr instanceof BlockHitResult bhr && hr.getType() == HitResult.Type.BLOCK) return bhr.getBlockPos();
        return null;
    }

    // ------------------------------------------------------------ modül eşlemesi

    private static Mod modOf(int kind) {
        return switch (kind) {
            case Scanner.STORAGE_KIND -> Mod.STORAGE;
            case Scanner.BASE_KIND -> Mod.BASE;
            case Scanner.SPAWNER_KIND -> Mod.SPAWNER;
            case Scanner.CPVP_KIND -> Mod.CPVP;
            case Scanner.ENTITY_KIND -> Mod.ENTITIES;
            case Scanner.CUSTOM_KIND -> Mod.CUSTOM;
            case Scanner.SUS_KIND -> Mod.SUS_CHUNK;
            case Scanner.UG_KIND -> Mod.UNDERGROUND;
            case Scanner.VOID_KIND -> Mod.VOIDS;
            default -> null;
        };
    }

    private static int colorOf(Scanner.Box box) {
        Mod m = modOf(box.kind());
        if (m == null) return box.rgb();
        return Fx.modeColor(Mod.PALETTE[m.colorIdx], box.rgb(), box.x0() + box.z0());
    }

    private static boolean isFrameKind(int kind) {
        return kind == Scanner.SUS_KIND || kind == Scanner.UG_KIND || kind == Scanner.VOID_KIND;
    }

    // ------------------------------------------------------------ skybox

    /** Sky yarıçapı: görünen arazinin en uzak noktasından büyük, far plane'den küçük -> görüşü kısıtlamaz. */
    private static float skyRadius() {
        int rd = Minecraft.getInstance().options.renderDistance().get();
        return Math.max(64f, (rd + 1) * 24f);
    }

    private static final int STAR_COUNT = 160;
    private static final float[][] STARS = new float[STAR_COUNT][4]; // x, y, z (birim yön), parlaklık
    static {
        Random rnd = new Random(1337);
        for (float[] st : STARS) {
            double u = rnd.nextDouble() * 2 - 1, th = rnd.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(1 - u * u);
            st[0] = (float) (r * Math.cos(th));
            st[1] = (float) u;
            st[2] = (float) (r * Math.sin(th));
            st[3] = 0.5f + rnd.nextFloat() * 0.5f;
        }
    }

    private static void drawSky(Matrix4fc m) {
        int idx = EspConfig.skyTheme;
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        float s = skyRadius();
        BufferBuilder b = new BufferBuilder(ALLOCATOR, SKY.getVertexFormatMode(), SKY.getVertexFormat());

        if (idx < Sky.GRADIENTS) {
            int top = Sky.top(idx), mid = Sky.mid(idx), bot = Sky.bottom(idx);
            // 4 yan yüz: alt yarı (alt -> ufuk), üst yarı (ufuk -> üst)
            float[][] faces = {{-s, -s, s, -s}, {-s, s, s, s}, {-s, -s, -s, s}, {s, -s, s, s}};
            for (float[] f : faces) {
                quadV(m, b, f[0], f[1], f[2], f[3], -s, 0, bot, mid);
                quadV(m, b, f[0], f[1], f[2], f[3], 0, s, mid, top);
            }
            quadFlat(m, b, s, s, top);
            quadFlat(m, b, -s, s, bot);
        } else {
            SkyDome dome = idx == Sky.IMAGE ? SkyDome.IMG : SkyDome.STD;
            dome.fill(idx, t);
            dome.emit(m, b, s * 0.99f);
        }

        if (Sky.stars(idx)) addStars(m, b, t, s);
        if (idx == Sky.DENEZO) SkyText.emit(m, b, t, s * 0.95f);

        MeshData mesh = b.build();
        if (mesh != null) skyRing = draw(mesh, SKY, skyRing);
    }

    /** (x0,z0)-(x1,z1) üzerinde dikey yüz; ya yüksekliğinde renk ca, yb yüksekliğinde cb. */
    private static void quadV(Matrix4fc m, BufferBuilder b, float x0, float z0, float x1, float z1,
                              float ya, float yb, int ca, int cb) {
        vc(m, b, x0, ya, z0, ca); vc(m, b, x1, ya, z1, ca); vc(m, b, x1, yb, z1, cb); vc(m, b, x0, yb, z0, cb);
    }

    private static void addStars(Matrix4fc m, BufferBuilder b, double t, float radius) {
        float dist = radius * 0.97f, size = radius * 0.005f;
        for (float[] st : STARS) {
            float dx = st[0], dy = st[1], dz = st[2];
            // d'ye dik iki birim vektör: r = d x h, u = d x r
            float hx = Math.abs(dy) < 0.9f ? 0 : 1, hy = Math.abs(dy) < 0.9f ? 1 : 0;
            float rx = -dz * hy, ry = dz * hx, rz = dx * hy - dy * hx;
            float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (rl < 1e-4f) continue;
            rx = rx / rl * size; ry = ry / rl * size; rz = rz / rl * size;
            float ux = dy * rz - dz * ry, uy = dz * rx - dx * rz, uz = dx * ry - dy * rx;
            float cx = dx * dist, cy = dy * dist, cz = dz * dist;
            float tw = 0.75f + 0.25f * (float) Math.sin(t * 2.0 + st[0] * 20f); // göz kırpma
            int v = (int) (255 * st[3] * tw);
            int rgb = (v << 16) | (v << 8) | v;
            vc(m, b, cx - rx - ux, cy - ry - uy, cz - rz - uz, rgb);
            vc(m, b, cx + rx - ux, cy + ry - uy, cz + rz - uz, rgb);
            vc(m, b, cx + rx + ux, cy + ry + uy, cz + rz + uz, rgb);
            vc(m, b, cx - rx + ux, cy - ry + uy, cz - rz + uz, rgb);
        }
    }

    private static void quadFlat(Matrix4fc m, BufferBuilder b, float y, float s, int color) {
        vc(m, b, -s, y, -s, color); vc(m, b, s, y, -s, color); vc(m, b, s, y, s, color); vc(m, b, -s, y, s, color);
    }

    private static void vc(Matrix4fc m, BufferBuilder b, float x, float y, float z, int rgb) {
        b.addVertex(m, x, y, z).setColor((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, 255);
    }

    // ------------------------------------------------------------ kutular

    private static void addBox(Matrix4fc m, BufferBuilder b, Scanner.Box box, Vec3 cam) {
        Mod mod = modOf(box.kind());
        int a = mod != null ? mod.alpha : 80;
        if (box.kind() == Scanner.SUS_KIND || box.kind() == Scanner.VOID_KIND) a = Math.min(255, a * 2 + 40); // tel kafes çubukları belirgin
        float scale = mod != null ? mod.size / 100f : 1f;
        double x0 = box.x0(), y0 = box.y0(), z0 = box.z0(), x1 = box.x1(), y1 = box.y1(), z1 = box.z1();
        // Kutu boyutu ayarı: kutunun merkezinden küçült/büyüt (plakalar ve işaretçiler hariç)
        if (scale != 1f && !isFrameKind(box.kind())) {
            double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, cz = (z0 + z1) / 2;
            x0 = cx + (x0 - cx) * scale; x1 = cx + (x1 - cx) * scale;
            y0 = cy + (y0 - cy) * scale; y1 = cy + (y1 - cy) * scale;
            z0 = cz + (z0 - cz) * scale; z1 = cz + (z1 - cz) * scale;
        }
        int col = colorOf(box);
        if (Mod.ESP_VISUALS.on && !isFrameKind(box.kind())) {
            double dx = (x0 + x1) / 2 - cam.x, dy = (y0 + y1) / 2 - cam.y, dz = (z0 + z1) / 2 - cam.z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (EspConfig.espFade) {
                double span = Math.max(48.0, EspConfig.radius * 16.0);
                double f = 1.0 - Math.sqrt(d2) / span * 0.6;
                a = (int) (a * Math.max(0.35, Math.min(1.0, f)));
            }
            int style = EspConfig.espStyle;
            if (style == 1) {
                double pulse = 0.72 + 0.28 * Math.sin(Fx.nowSec * 3.0 * EspConfig.espPulse / 100.0 + (x0 + z0) * 0.6);
                int ap = (int) (a * pulse);
                raw(m, b, x0, y0, z0, x1, y1, z1, col, cam, ap);
                if (styled++ < 300) {
                    double e = 0.07;
                    raw(m, b, x0 - e, y0 - e, z0 - e, x1 + e, y1 + e, z1 + e, col, cam, Math.max(10, ap / 3));
                }
                return;
            }
            if ((style == 2 || style == 3) && d2 < 56 * 56 && styled++ < 400) {
                if (style == 2) raw(m, b, x0, y0, z0, x1, y1, z1, col, cam, Math.max(10, a / 3));
                bars(m, b, x0, y0, z0, x1, y1, z1, col, cam, style == 2);
                return;
            }
        }
        raw(m, b, x0, y0, z0, x1, y1, z1, col, cam, a);
    }

    private static int styled;

    /** Çerçeve çubukları: köşe modunda her köşeden kısa üçer çubuk, çerçeve modunda 12 kenar. */
    private static void bars(Matrix4fc m, BufferBuilder b, double x0, double y0, double z0,
                             double x1, double y1, double z1, int c, Vec3 cam, boolean cornersOnly) {
        double t = 0.025;
        if (!cornersOnly) {
            for (double y : new double[]{y0, y1}) for (double z : new double[]{z0, z1}) raw(m, b, x0, y - t, z - t, x1, y + t, z + t, c, cam, 255);
            for (double x : new double[]{x0, x1}) for (double z : new double[]{z0, z1}) raw(m, b, x - t, y0, z - t, x + t, y1, z + t, c, cam, 255);
            for (double x : new double[]{x0, x1}) for (double y : new double[]{y0, y1}) raw(m, b, x - t, y - t, z0, x + t, y + t, z1, c, cam, 255);
            return;
        }
        double lx = Math.min((x1 - x0) * 0.32, 0.45), ly = Math.min((y1 - y0) * 0.32, 0.45), lz = Math.min((z1 - z0) * 0.32, 0.45);
        for (int xi = 0; xi < 2; xi++) for (int yi = 0; yi < 2; yi++) for (int zi = 0; zi < 2; zi++) {
            double cx = xi == 0 ? x0 : x1, cy = yi == 0 ? y0 : y1, cz = zi == 0 ? z0 : z1;
            double sx = xi == 0 ? 1 : -1, sy = yi == 0 ? 1 : -1, sz = zi == 0 ? 1 : -1;
            raw(m, b, Math.min(cx, cx + sx * lx), cy - t, cz - t, Math.max(cx, cx + sx * lx), cy + t, cz + t, c, cam, 255);
            raw(m, b, cx - t, Math.min(cy, cy + sy * ly), cz - t, cx + t, Math.max(cy, cy + sy * ly), cz + t, c, cam, 255);
            raw(m, b, cx - t, cy - t, Math.min(cz, cz + sz * lz), cx + t, cy + t, Math.max(cz, cz + sz * lz), c, cam, 255);
        }
    }

    /** Dünya koordinatlı kutu; kamera-göreli float'a çevrilir (uzak koordinatlarda titreme olmasın). */
    private static void raw(Matrix4fc m, BufferBuilder b, double x0, double y0, double z0,
                            double x1, double y1, double z1, int c, Vec3 cam, int a) {
        float ax = (float) (x0 - cam.x), ay = (float) (y0 - cam.y), az = (float) (z0 - cam.z);
        float bx = (float) (x1 - cam.x), by = (float) (y1 - cam.y), bz = (float) (z1 - cam.z);
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, bl = c & 0xFF;

        v(m, b, ax, ay, az, r, g, bl, a); v(m, b, bx, ay, az, r, g, bl, a); v(m, b, bx, ay, bz, r, g, bl, a); v(m, b, ax, ay, bz, r, g, bl, a);
        v(m, b, ax, by, az, r, g, bl, a); v(m, b, ax, by, bz, r, g, bl, a); v(m, b, bx, by, bz, r, g, bl, a); v(m, b, bx, by, az, r, g, bl, a);
        v(m, b, ax, ay, az, r, g, bl, a); v(m, b, ax, by, az, r, g, bl, a); v(m, b, bx, by, az, r, g, bl, a); v(m, b, bx, ay, az, r, g, bl, a);
        v(m, b, ax, ay, bz, r, g, bl, a); v(m, b, bx, ay, bz, r, g, bl, a); v(m, b, bx, by, bz, r, g, bl, a); v(m, b, ax, by, bz, r, g, bl, a);
        v(m, b, ax, ay, az, r, g, bl, a); v(m, b, ax, ay, bz, r, g, bl, a); v(m, b, ax, by, bz, r, g, bl, a); v(m, b, ax, by, az, r, g, bl, a);
        v(m, b, bx, ay, az, r, g, bl, a); v(m, b, bx, by, az, r, g, bl, a); v(m, b, bx, by, bz, r, g, bl, a); v(m, b, bx, ay, bz, r, g, bl, a);
    }

    private static void v(Matrix4fc m, BufferBuilder b, float x, float y, float z, int r, int g, int bl, int a) {
        b.addVertex(m, x, y, z).setColor(r, g, bl, a);
    }

    // ------------------------------------------------------------ blok overlay (animasyonlu)

    private static void addOverlay(Matrix4fc m, BufferBuilder b, BlockPos t, Vec3 cam) {
        double sec = System.currentTimeMillis() / 1000.0;
        int pal = Mod.PALETTE[Mod.OVERLAY.colorIdx];
        int c = Fx.modeColor(pal, 0xFFFFFF, 0);
        int base = Mod.OVERLAY.alpha;
        double pulse = 0.5 + 0.5 * Math.sin(sec * 3.0);
        double e = 0.004 + 0.012 * pulse; // nabız gibi şişip iner
        double x0 = t.getX() - e, y0 = t.getY() - e, z0 = t.getZ() - e;
        double x1 = t.getX() + 1 + e, y1 = t.getY() + 1 + e, z1 = t.getZ() + 1 + e;

        // dolgu: nabız atan opaklık
        raw(m, b, x0, y0, z0, x1, y1, z1, c, cam, (int) (base * (0.45 + 0.55 * pulse)));

        // kayan ışık dilimi: blok boyunca yukarı süzülür
        double f = (sec * 0.8) % 1.0;
        double sy = t.getY() + f;
        int c2 = Fx.modeColor(pal == 0 ? -1 : pal, 0xFFFFFF, 6);
        raw(m, b, x0 - 0.002, sy, z0 - 0.002, x1 + 0.002, sy + 0.07, z1 + 0.002, c2, cam, (int) (190 * (1.0 - Math.abs(f - 0.5) * 1.2)));

        // kenar çubukları (renk kayar)
        double w = 0.02;
        for (double y : new double[]{y0, y1}) {
            for (double z : new double[]{z0, z1}) raw(m, b, x0, y - w, z - w, x1, y + w, z + w, Fx.modeColor(pal == 0 ? -1 : pal, 0xFFFFFF, y + z), cam, 255);
        }
        for (double x : new double[]{x0, x1}) {
            for (double z : new double[]{z0, z1}) raw(m, b, x - w, y0, z - w, x + w, y1, z + w, Fx.modeColor(pal == 0 ? -1 : pal, 0xFFFFFF, x + z), cam, 255);
            for (double y : new double[]{y0, y1}) raw(m, b, x - w, y - w, z0, x + w, y + w, z1, Fx.modeColor(pal == 0 ? -1 : pal, 0xFFFFFF, x + y), cam, 255);
        }
    }

    // ------------------------------------------------------------ chunk sınırı

    private static void addChunkBorder(Matrix4fc m, BufferBuilder b, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double cx = Math.floor(cam.x / 16.0) * 16.0, cz = Math.floor(cam.z / 16.0) * 16.0;
        double yMin = mc.level.getMinY(), yMax = mc.level.getMaxY();
        int pal = Mod.PALETTE[Mod.CHUNKBORDER.colorIdx];
        int a = Math.min(255, Mod.CHUNKBORDER.alpha + 80);
        double t = 0.03;
        for (int i = 0; i < 4; i++) {
            double x = cx + (i % 2) * 16, z = cz + (i / 2) * 16;
            raw(m, b, x - t, yMin, z - t, x + t, yMax, z + t, Fx.modeColor(pal, 0xFFE000, i * 4), cam, a);
        }
        // yatay halkalar: oyuncunun etrafında, her 16 blokta (alt-chunk sınırı)
        double y0 = Math.floor((cam.y - 24) / 16.0) * 16.0;
        for (double y = y0; y <= cam.y + 24; y += 16) {
            if (y < yMin || y > yMax) continue;
            int c = Fx.modeColor(pal, 0xFFE000, y);
            raw(m, b, cx, y - t, cz - t, cx + 16, y + t, cz + t, c, cam, a);
            raw(m, b, cx, y - t, cz + 16 - t, cx + 16, y + t, cz + 16 + t, c, cam, a);
            raw(m, b, cx - t, y - t, cz, cx + t, y + t, cz + 16, c, cam, a);
            raw(m, b, cx + 16 - t, y - t, cz, cx + 16 + t, y + t, cz + 16, c, cam, a);
        }
    }

    // ------------------------------------------------------------ waypoint: disk + ışın

    private static void addWaypoints(Matrix4fc m, BufferBuilder b, Vec3 cam) {
        String dim = Waypoints.dimension();
        int pal = Mod.PALETTE[Mod.WAYPOINTS.colorIdx];
        double sec = System.currentTimeMillis() / 1000.0;
        int idx = 0;
        for (Waypoints.WP w : Waypoints.all()) {
            idx++;
            if (!w.dim().equals(dim)) continue;
            double dx = w.x() + 0.5 - cam.x, dz = w.z() + 0.5 - cam.z;
            if (dx * dx + dz * dz > 4096.0 * 4096.0) continue;
            int c = Fx.modeColor(pal, 0x00E5FF, idx * 6);
            double cx = w.x() + 0.5, cz = w.z() + 0.5, y = w.y();
            double pulse = 0.85 + 0.15 * Math.sin(sec * 2 + idx);
            double r = 0.9 * pulse;
            int a = Mod.WAYPOINTS.alpha;
            raw(m, b, cx - r, y, cz - r, cx + r, y + 0.05, cz + r, c, cam, a);           // disk
            raw(m, b, cx - r * 0.55, y + 0.05, cz - r * 0.55, cx + r * 0.55, y + 0.09, cz + r * 0.55, c, cam, 255);
            raw(m, b, cx - 0.07, y, cz - 0.07, cx + 0.07, y + 256, cz + 0.07, c, cam, Math.min(255, a + 40)); // ışın
            raw(m, b, cx - 0.16, y, cz - 0.16, cx + 0.16, y + 256, cz + 0.16, c, cam, a / 4);
        }
    }

    // ------------------------------------------------------------ kenar çizgisi

    private static final int OUTLINE_MAX = 2500;

    /** Yakındaki kutuların 12 kenarını opak ince çubuklarla çizer: dolgu + net kontur. */
    private static void addOutlines(Matrix4fc m, BufferBuilder b, List<Scanner.Box> blocks,
                                    List<Scanner.Box> ents, Vec3 cam) {
        int[] count = {0};
        for (Scanner.Box box : blocks) { if (!outline(m, b, box, cam, count)) return; }
        for (Scanner.Box box : ents) { if (!outline(m, b, box, cam, count)) return; }
    }

    private static boolean outline(Matrix4fc m, BufferBuilder b, Scanner.Box box, Vec3 cam, int[] count) {
        if (isFrameKind(box.kind())) return true;
        double range = EspConfig.outlineRange;
        double cx = (box.x0() + box.x1()) / 2 - cam.x, cy = (box.y0() + box.y1()) / 2 - cam.y,
                cz = (box.z0() + box.z1()) / 2 - cam.z;
        if (cx * cx + cy * cy + cz * cz > range * range) return true;
        if (count[0]++ >= OUTLINE_MAX) return false;

        double t = 0.009 * EspConfig.outlineThick;
        double x0 = box.x0(), y0 = box.y0(), z0 = box.z0(), x1 = box.x1(), y1 = box.y1(), z1 = box.z1();
        int c = colorOf(box);
        for (double y : new double[]{y0, y1}) {
            for (double z : new double[]{z0, z1}) raw(m, b, x0, y - t, z - t, x1, y + t, z + t, c, cam, 255);
        }
        for (double x : new double[]{x0, x1}) {
            for (double z : new double[]{z0, z1}) raw(m, b, x - t, y0, z - t, x + t, y1, z + t, c, cam, 255);
            for (double y : new double[]{y0, y1}) raw(m, b, x - t, y - t, z0, x + t, y + t, z1, c, cam, 255);
        }
        return true;
    }

    // ------------------------------------------------------------ tracer (imleçten ok)

    private record Tracer(double dist, double ex, double ey, double ez, int rgb) {}

    /** Crosshair'den en yakın hedeflere uzayan ince çizgiler (plakalar hariç, modülde tracer açıksa). */
    private static void addTracers(Matrix4fc m, BufferBuilder b, List<Scanner.Box> blocks,
                                   List<Scanner.Box> ents, Vec3 cam) {
        Entity ce = Minecraft.getInstance().getCameraEntity();
        if (ce == null) return;
        Vec3 look = ce.getViewVector(1f);

        List<Tracer> list = new ArrayList<>();
        collectTracers(list, blocks, cam);
        collectTracers(list, ents, cam);
        if (list.isEmpty()) return;
        list.sort(Comparator.comparingDouble(Tracer::dist));
        int n = Math.min(list.size(), EspConfig.tracerMax);

        double wk = EspConfig.tracerWidth / 50.0; // 1.0 = varsayılan kalınlık
        double sx = look.x * 0.6, sy = look.y * 0.6, sz = look.z * 0.6; // imlecin hemen önü (kamera-göreli)
        for (int i = 0; i < n; i++) {
            Tracer t = list.get(i);
            double dx = t.ex() - sx, dy = t.ey() - sy, dz = t.ez() - sz;
            // çizgi yönü x bakış yönü = çizgiye dik, ekrana paralel genişlik vektörü
            double px = dy * look.z - dz * look.y, py = dz * look.x - dx * look.z, pz = dx * look.y - dy * look.x;
            double pl = Math.sqrt(px * px + py * py + pz * pz);
            if (pl < 1e-6) continue;
            px /= pl; py /= pl; pz /= pl;
            double w0 = 0.0008 * wk, w1 = (0.0015 + t.dist() * 0.0006) * wk; // ince: ekranda ~1 piksel
            int c = t.rgb(), r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, bl = c & 0xFF;
            v(m, b, (float) (sx - px * w0), (float) (sy - py * w0), (float) (sz - pz * w0), r, g, bl, 200);
            v(m, b, (float) (sx + px * w0), (float) (sy + py * w0), (float) (sz + pz * w0), r, g, bl, 200);
            v(m, b, (float) (t.ex() + px * w1), (float) (t.ey() + py * w1), (float) (t.ez() + pz * w1), r, g, bl, 200);
            v(m, b, (float) (t.ex() - px * w1), (float) (t.ey() - py * w1), (float) (t.ez() - pz * w1), r, g, bl, 200);
        }
    }

    private static void collectTracers(List<Tracer> out, List<Scanner.Box> boxes, Vec3 cam) {
        double range = EspConfig.tracerRange;
        for (Scanner.Box box : boxes) {
            if (isFrameKind(box.kind())) continue;
            Mod mod = modOf(box.kind());
            if (mod == null || !mod.tracer) continue;
            double ex = (box.x0() + box.x1()) / 2 - cam.x, ey = (box.y0() + box.y1()) / 2 - cam.y,
                    ez = (box.z0() + box.z1()) / 2 - cam.z;
            double d = Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (d > range || d < 1.0) continue;
            out.add(new Tracer(d, ex, ey, ez, colorOf(box)));
        }
    }

    // ------------------------------------------------------------ çizim

    /** Mesh'i verilen pipeline ile çizer; (gerekirse yeniden oluşturulmuş) halka tamponu döndürür. */
    private static MappableRingBuffer draw(MeshData mesh, RenderPipeline pipeline, MappableRingBuffer ring) {
        MeshData.DrawState state = mesh.drawState();
        int size = mesh.vertexBuffer().remaining();

        if (ring == null || ring.size() < size) {
            if (ring != null) ring.close();
            ring = new MappableRingBuffer(() -> "denezoesp vertices",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, size);
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView view = encoder.mapBuffer(ring.currentBuffer().slice(0, size), false, true)) {
            MemoryUtil.memCopy(mesh.vertexBuffer(), view.data());
        }

        RenderSystem.AutoStorageIndexBuffer seq = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer indices = seq.getBuffer(state.indexCount());

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
                RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        try (RenderPass pass = encoder.createRenderPass(() -> "denezoesp",
                target.getColorTextureView(), OptionalInt.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setVertexBuffer(0, ring.currentBuffer());
            pass.setIndexBuffer(indices, seq.type());
            pass.drawIndexed(0, 0, state.indexCount(), 1);
        }

        mesh.close();
        ring.rotate();
        return ring;
    }

    public static void close() {
        ALLOCATOR.close();
        if (boxRing != null) { boxRing.close(); boxRing = null; }
        if (skyRing != null) { skyRing.close(); skyRing = null; }
    }
}
