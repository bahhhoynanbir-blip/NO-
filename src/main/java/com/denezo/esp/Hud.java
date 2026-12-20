package com.denezo.esp;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Tüm HUD elemanları: modül listesi, Dynamic Island, sözler, bilgi, zırh, tuşlar, efektler, sayaç, kar. */
public final class Hud {
    public enum Elem {
        LIST("Modül Listesi"), ISLAND("Dynamic Island"), INFO("Bilgi"), ARMOR("Zırh"),
        KEYS("Tuşlar"), EFFECTS("Efektler"), COUNTER("Sayaç"), LYRICS("Sözler"), COMPASS("Pusula"),
        RADAR("Radar"), CLOCK("Saat"), SPEED("Hız"), ITEMCOUNT("Eşya Sayacı"),
        COORDS("Koordinat"), FPSHUD("FPS"), PINGHUD("Ping"), RAM("RAM"), HEALTH("Can/Açlık"), PLAYERLIST("Yakın Oyuncular"),
        TARGET("Hedef"), WATERMARK("Filigran"), BLOCKINFO("Blok Bilgisi"), FRAMEGRAPH("FPS Grafiği"), LIGHT("Işık"), STOPWATCH("Kronometre"), PARTYHUD("Parti");
        public final String label;
        Elem(String l) { label = l; }
    }

    /** Son çizimdeki konum/boyut ve ofsetsiz taban konum (HUD düzenleyici için). */
    public static final int[] RX = new int[32], RY = new int[32], RW = new int[32], RH = new int[32], BX = new int[32], BY = new int[32];

    private static final Mod[] ALL = Mod.values();
    private static final Map<Mod, Float> LIST_ANIM = new EnumMap<>(Mod.class);
    private static final float[] KEY_ANIM = new float[6];
    private static final ArrayDeque<Long> CLICKS_L = new ArrayDeque<>(), CLICKS_R = new ArrayDeque<>();
    private static boolean lastL, lastR;
    private static int frames, fps;
    private static long fpsStamp = System.currentTimeMillis();
    private static long lastNs = System.nanoTime();
    private static float dt = 0.016f;
    private static double sec;

    private static float iw = 92, ih = 18;
    private static int lyricIdx = -2;
    private static long lyricT;

    /** Çizilmekte olan elemanın ölçeği (1 = normal). Konumlar mantıksal (ölçeklenmemiş) pikseldir. */
    private static float S = 1f;

    private Hud() {}

    private static int lw() { return (int) (Minecraft.getInstance().getWindow().getGuiScaledWidth() / S); }
    private static int lh() { return (int) (Minecraft.getInstance().getWindow().getGuiScaledHeight() / S); }

    private static void begin(GuiGraphics g, Elem e) {
        S = EspConfig.hudScale[e.ordinal()] / 100f;
        if (S != 1f) {
            g.pose().pushMatrix();
            g.pose().scale(S, S);
        }
    }

    private static void end(GuiGraphics g) {
        if (S != 1f) {
            g.pose().popMatrix();
            S = 1f;
        }
    }

    public static void register() {
        HudRenderCallback.EVENT.register(Hud::render);
        ClientTickEvents.END_CLIENT_TICK.register(Hud::tick);
    }

    public static boolean enabled(Elem e) {
        return switch (e) {
            case LIST -> Mod.HUDLIST.on;
            case ISLAND -> Mod.ISLAND.on;
            case INFO -> Mod.INFO.on;
            case ARMOR -> Mod.ARMOR.on;
            case KEYS -> Mod.KEYS.on;
            case EFFECTS -> Mod.EFFECTS.on;
            case COUNTER -> Mod.COUNTER.on;
            case LYRICS -> Mod.LYRICS.on && !EspConfig.lyricsInIsland;
            case COMPASS -> Mod.COMPASS.on;
            case RADAR -> Mod.RADAR.on;
            case CLOCK -> Mod.CLOCK.on;
            case SPEED -> Mod.SPEED.on;
            case ITEMCOUNT -> Mod.ITEMCOUNT.on;
            case COORDS -> Mod.COORDS.on;
            case FPSHUD -> Mod.FPSHUD.on;
            case PINGHUD -> Mod.PINGHUD.on;
            case RAM -> Mod.RAM.on;
            case HEALTH -> Mod.HEALTH.on;
            case PLAYERLIST -> Mod.PLAYERLIST.on;
            case TARGET -> Mod.TARGET.on;
            case WATERMARK -> Mod.WATERMARK.on;
            case BLOCKINFO -> Mod.BLOCKINFO.on;
            case FRAMEGRAPH -> Mod.FRAMEGRAPH.on;
            case LIGHT -> Mod.LIGHT.on;
            case STOPWATCH -> Mod.STOPWATCH.on;
            case PARTYHUD -> Mod.PARTYHUD.on;
        };
    }

    // ------------------------------------------------------------ tick (CPS)

    private static boolean wasDead;
    private static int durTick;
    private static final boolean[] DUR_WARNED = new boolean[6];
    private static final EquipmentSlot[] DUR_SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD,
        EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    /** Küçük bildirim kartı (kendi metninle). */
    public static void pushNote(String text, boolean good) {
        NOTES.add(new Note(text, good, System.nanoTime()));
        while (NOTES.size() > 4) NOTES.remove(0);
    }

    private static double lastPx, lastPz;
    private static boolean hadPos;
    private static float speed;
    private static long sessionStart = System.currentTimeMillis();

    private static double afkX, afkY, afkZ;
    private static float afkYaw, afkPitch;
    private static long afkSince = System.currentTimeMillis(), afkNext;

    /** Koordinat Kopyala / Hızlı Waypoint: tek seferlik eylemler (modül açık kalmaz). */
    public static void runAction(Mod m) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        String xyz = p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ();
        if (m == Mod.COPYCOORD) {
            mc.keyboardHandler.setClipboard(xyz);
            pushNote("Koordinat kopyalandı: " + xyz, true);
        } else {
            Waypoints.addHere("");
            pushNote("Waypoint eklendi: " + xyz, true);
        }
    }

    private static void tickUtility(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (Mod.AFK.on) {
            boolean moved = Math.abs(p.getX() - afkX) > 0.01 || Math.abs(p.getY() - afkY) > 0.01
                    || Math.abs(p.getZ() - afkZ) > 0.01 || Math.abs(p.getYRot() - afkYaw) > 0.5f
                    || Math.abs(p.getXRot() - afkPitch) > 0.5f;
            long now = System.currentTimeMillis();
            if (moved) { afkSince = now; afkNext = 0; }
            else if (now - afkSince >= EspConfig.afkMin * 60_000L && now >= afkNext) {
                pushNote("AFK: " + (now - afkSince) / 60_000L + " dakikadır hareketsizsin", false);
                afkNext = now + 60_000L;
            }
            afkX = p.getX(); afkY = p.getY(); afkZ = p.getZ();
            afkYaw = p.getYRot(); afkPitch = p.getXRot();
        }
        if (hadPos) {
            double v = Math.hypot(p.getX() - lastPx, p.getZ() - lastPz) * 20.0;
            speed += (float) ((v - speed) * 0.3);
        }
        lastPx = p.getX();
        lastPz = p.getZ();
        hadPos = true;
        if (Mod.DEATHPOINT.on) {
            boolean dead = p.isDeadOrDying() || mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen;
            if (dead && !wasDead) {
                int n = 1;
                for (Waypoints.WP w : Waypoints.all()) if (w.name().startsWith("Ölüm")) n++;
                Waypoints.add("Ölüm " + n, p.getBlockX(), p.getBlockY(), p.getBlockZ());
                pushNote("Ölüm noktası kaydedildi: " + p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ(), false);
            }
            wasDead = dead;
        } else {
            wasDead = false;
        }
        if (Mod.DURABILITY.on && ++durTick >= 20) {
            durTick = 0;
            for (int i = 0; i < DUR_SLOTS.length; i++) {
                ItemStack st = p.getItemBySlot(DUR_SLOTS[i]);
                if (st.isEmpty() || !st.isDamageableItem() || st.getMaxDamage() <= 0) { DUR_WARNED[i] = false; continue; }
                int left = st.getMaxDamage() - st.getDamageValue();
                int pct = left * 100 / st.getMaxDamage();
                if (pct <= EspConfig.durPct) {
                    if (!DUR_WARNED[i]) {
                        DUR_WARNED[i] = true;
                        pushNote(st.getHoverName().getString() + " dayanıklılığı %" + pct, false);
                    }
                } else if (pct > EspConfig.durPct + 5) {
                    DUR_WARNED[i] = false;
                }
            }
        }
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) return;
        tickUtility(mc);
        boolean l = mc.options.keyAttack.isDown() && mc.screen == null;
        boolean r = mc.options.keyUse.isDown() && mc.screen == null;
        long now = System.currentTimeMillis();
        if (l && !lastL) CLICKS_L.add(now);
        if (r && !lastR) CLICKS_R.add(now);
        lastL = l;
        lastR = r;
        while (!CLICKS_L.isEmpty() && now - CLICKS_L.peekFirst() > 1000) CLICKS_L.pollFirst();
        while (!CLICKS_R.isEmpty() && now - CLICKS_R.peekFirst() > 1000) CLICKS_R.pollFirst();
    }

    // ------------------------------------------------------------ giriş noktaları

    private static boolean hudFailed;

    private static void render(GuiGraphics g, DeltaTracker d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.screen instanceof HudEditorScreen) return;
        try {
            draw(g, d.getGameTimeDeltaPartialTick(false), false);
            S = 1f;
        } catch (RuntimeException e) {
            // tek bir HUD parçası bozulsa bile oyun çökmesin; matris yığınını da bozma
            S = 1f;
            if (!hudFailed) {
                hudFailed = true;
                System.err.println("[DenezoEsp] HUD çizim hatası: " + e);
            }
        }
    }

    /** HUD elemanının ait olduğu modül. */
    public static Mod modOf(Elem e) {
        return e == Elem.LIST ? Mod.HUDLIST : Mod.valueOf(e.name());
    }

    public static long stopwatchStart = System.nanoTime();

    /** preview = true: HUD düzenleyici, kapalı elemanlar da örnek verilerle çizilir. */
    public static void draw(GuiGraphics g, float pt, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;
        Fx.tick();
        sec = Fx.nowSec;
        frames++;
        if (System.currentTimeMillis() - fpsStamp >= 1000) {
            fps = frames;
            frames = 0;
            fpsStamp = System.currentTimeMillis();
        }
        int sw = lw(), sh = lh();

        if (Mod.SNOW.on && !preview) Theme.snow(g, 0, 0, sw, sh, sec, EspConfig.snowAmount, 0xFFFFFFFF);
        if (Mod.GLOVES.on && !preview) drawGloves(g, mc, pt, sw, sh);
        if (Mod.LOWHP.on && !preview) drawLowHp(g, mc, sw, sh);
        if (!preview) drawScreenFx(g, mc, font, sw, sh);
        frameMs[frameIdx++ % frameMs.length] = dt * 1000f;
        if (preview || enabled(Elem.LIST)) { begin(g, Elem.LIST); drawList(g, font, lw(), preview); end(g); }
        if (preview || enabled(Elem.INFO)) { begin(g, Elem.INFO); drawInfo(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.ARMOR)) { begin(g, Elem.ARMOR); drawArmor(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.KEYS)) { begin(g, Elem.KEYS); drawKeys(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.EFFECTS)) { begin(g, Elem.EFFECTS); drawEffects(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.COUNTER)) { begin(g, Elem.COUNTER); drawCounter(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.LYRICS)) { begin(g, Elem.LYRICS); drawLyrics(g, font, lw(), lh(), preview); end(g); }
        if (preview || enabled(Elem.COMPASS)) { begin(g, Elem.COMPASS); drawCompass(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.COORDS)) { begin(g, Elem.COORDS); drawCoords(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.FPSHUD)) { begin(g, Elem.FPSHUD); drawFps(g, font); end(g); }
        if (preview || enabled(Elem.PINGHUD)) { begin(g, Elem.PINGHUD); drawPing(g, font, mc); end(g); }
        if (preview || enabled(Elem.RAM)) { begin(g, Elem.RAM); drawRam(g, font); end(g); }
        if (preview || enabled(Elem.HEALTH)) { begin(g, Elem.HEALTH); drawHealth(g, font, mc); end(g); }
        if (preview || enabled(Elem.PLAYERLIST)) { begin(g, Elem.PLAYERLIST); drawPlayers(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.TARGET)) { begin(g, Elem.TARGET); drawTarget(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.WATERMARK)) { begin(g, Elem.WATERMARK); drawWatermark(g, font); end(g); }
        if (preview || enabled(Elem.BLOCKINFO)) { begin(g, Elem.BLOCKINFO); drawBlockInfo(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.FRAMEGRAPH)) { begin(g, Elem.FRAMEGRAPH); drawFrameGraph(g, font); end(g); }
        if (preview || enabled(Elem.LIGHT)) { begin(g, Elem.LIGHT); drawLight(g, font, mc); end(g); }
        if (preview || enabled(Elem.RADAR)) { begin(g, Elem.RADAR); drawRadar(g, mc, preview); end(g); }
        if (preview || enabled(Elem.CLOCK)) { begin(g, Elem.CLOCK); drawClock(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.SPEED)) { begin(g, Elem.SPEED); drawSpeed(g, font, preview); end(g); }
        if (preview || enabled(Elem.ITEMCOUNT)) { begin(g, Elem.ITEMCOUNT); drawItemCount(g, font, mc, preview); end(g); }
        if (preview || enabled(Elem.STOPWATCH)) { begin(g, Elem.STOPWATCH); drawStopwatch(g, font); end(g); }
        if (preview || enabled(Elem.PARTYHUD)) { begin(g, Elem.PARTYHUD); drawPartyHud(g, font, preview); end(g); }
        if (preview || enabled(Elem.ISLAND)) { begin(g, Elem.ISLAND); drawIsland(g, font, lw(), preview); end(g); }
        if (!preview && !(mc.screen instanceof BaseScreen)) {
            drawNotifications(g);
            Intro.draw(g);
            if (Mod.KNIFE_TRICKS.on) Tricks.draw(g);
        }
        if (!preview) drawFreecamName(g, font, mc, pt, sw, sh);
        if (!preview) drawNametags(g, font, mc, pt, sw, sh);
    }

    // ------------------------------------------------------------ parti HUD ve nametag simgesi

    private static void drawPartyHud(GuiGraphics g, Font font, boolean preview) {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<Boolean> talking = new java.util.ArrayList<>();
        if (Net.partyId != 0 && Net.connected) {
            for (Net.Member m : Net.partyMembers) {
                names.add(m.name());
                talking.add(m.name().equalsIgnoreCase(Net.myName) ? Voice.transmitting : Voice.speaking(m.idx()));
            }
        } else if (preview) {
            names.add("Arkadaş1"); talking.add(true);
            names.add("Arkadaş2"); talking.add(false);
        } else {
            return;
        }
        int w = 90;
        for (String n : names) w = Math.max(w, font.width(n) + 28);
        int h = 14 + names.size() * 12;
        int[] pos = place(Elem.PARTYHUD, 4, lh() / 2 - h / 2, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, "PARTİ", pos[0] + 6, pos[1] + 4, Theme.dim(), false);
        for (int i = 0; i < names.size(); i++) {
            int y = pos[1] + 15 + i * 12;
            boolean t = talking.get(i);
            int dot = t ? 0xFF55FF55 : 0xFF555566;
            g.fill(pos[0] + 6, y + 2, pos[0] + 12, y + 8, dot);
            if (t) g.fill(pos[0] + 5, y + 1, pos[0] + 13, y + 9, Theme.alpha(0xFF55FF55, 0.35f));
            g.drawString(font, names.get(i), pos[0] + 18, y, t ? 0xFFFFFFFF : 0xFFC8C8D8, false);
        }
    }

    /** DenezoEsp kullanan oyuncuların başının üstüne elmas simge + BETA çizer (ekran katmanı). */
    private static void drawNametags(GuiGraphics g, Font font, Minecraft mc, float pt, int sw, int sh) {
        if (!Mod.NAMETAG.on || !Net.connected || mc.player == null || mc.level == null) return;
        boolean free = FreeCam.active();
        if (!free && !mc.options.getCameraType().isFirstPerson()) return;
        Set<String> online = Net.onlineUuids;
        if (online.isEmpty()) return;

        Vec3 eye = free ? FreeCam.eye(pt) : mc.player.getEyePosition(pt);
        if (eye == null) return;
        double yaw = Math.toRadians(mc.player.getViewYRot(pt)), pitch = Math.toRadians(mc.player.getViewXRot(pt));
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        double fov = Math.toRadians(Mod.FOV.on ? EspConfig.fovValue : mc.options.fov().get());
        double focal = (sh / 2.0) / Math.tan(fov / 2.0);

        int drawn = 0;
        for (net.minecraft.world.entity.player.Player pl : mc.level.players()) {
            if (drawn >= 24) break;
            if (pl == mc.player && !(EspConfig.nametagSelf && free)) continue;
            if (!online.contains(pl.getUUID().toString().toLowerCase())) continue;
            double dx = pl.getX() - eye.x, dy = pl.getY() + pl.getBbHeight() + 0.95 - eye.y, dz = pl.getZ() - eye.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > 64) continue;
            double f = dx * fx + dy * fy + dz * fz;
            if (f < 0.1) continue;
            double right = dx * rx + dz * rz, up = dx * ux + dy * uy + dz * uz;
            int sx = (int) (sw / 2.0 + right / f * focal), sy = (int) (sh / 2.0 - up / f * focal);
            if (sx < -40 || sx > sw + 40 || sy < -20 || sy > sh + 20) continue;
            drawn++;

            int acc = Theme.accent(sec);
            String tag = "BETA";
            int w = font.width(tag) + 18;
            Theme.rr(g, sx - w / 2, sy - 11, w, 11, 3, 0xB4000000);
            int ix = sx - w / 2 + 6, iy = sy - 6;      // küçük elmas
            g.fill(ix, iy - 3, ix + 1, iy + 4, acc);
            g.fill(ix - 1, iy - 2, ix + 2, iy + 3, acc);
            g.fill(ix - 2, iy - 1, ix + 3, iy + 2, acc);
            g.fill(ix - 3, iy, ix + 4, iy + 1, acc);
            g.drawString(font, tag, sx - w / 2 + 12, sy - 9, 0xFFFFD84A, false);
        }
    }

    // ------------------------------------------------------------ yerleşim

    private static int[] place(Elem e, int ax, int ay, int w, int h, int align) {
        int sw = lw(), sh = lh();
        int i = e.ordinal();
        int bx = align == 0 ? ax : align == 1 ? ax - w / 2 : ax - w;
        BX[i] = Math.round(bx * S);
        BY[i] = Math.round(ay * S);
        int x = Mth.clamp(bx + Math.round(EspConfig.hudOff[i * 2] / S), 0, Math.max(0, sw - w));
        int y = Mth.clamp(ay + Math.round(EspConfig.hudOff[i * 2 + 1] / S), 0, Math.max(0, sh - h));
        RX[i] = Math.round(x * S);
        RY[i] = Math.round(y * S);
        RW[i] = Math.round(w * S);
        RH[i] = Math.round(h * S);
        return new int[]{x, y};
    }

    private static int rgb(int c) { return 0xFF000000 | c; }

    // ------------------------------------------------------------ modül listesi

    private static int listAccent(int row) {
        return switch (EspConfig.listColor) {
            case 2 -> rgb(Fx.lerpRgb(0xB040FF, 0xFF40C0, (float) (0.5 + 0.5 * Math.sin(sec * 1.5 + row * 0.5))));
            case 3 -> 0xFFFFFFFF;
            default -> rgb(Fx.hsv((float) (sec * 70 + row * 18), 0.8f, 1f));
        };
    }

    private static int listText(int row, int ch) {
        return switch (EspConfig.listColor) {
            case 0 -> rgb(Fx.hsv((float) (sec * 70 + row * 18 + ch * 9), 0.55f, 1f));
            case 2 -> rgb(Fx.lerpRgb(0xC8A0FF, 0xFFA0E0, (float) (0.5 + 0.5 * Math.sin(sec * 1.5 + row * 0.5 + ch * 0.3))));
            default -> 0xFFEDEDED;
        };
    }

    private static void drawList(GuiGraphics g, Font font, int sw, boolean preview) {
        List<Mod> sample = new ArrayList<>();
        boolean any = false;
        for (Mod m : ALL) if (m != Mod.HUDLIST && m.on) any = true;
        if (preview && !any) {
            sample.add(Mod.STORAGE); sample.add(Mod.SUS_CHUNK); sample.add(Mod.FREECAM);
            sample.add(Mod.SKYBOX); sample.add(Mod.ISLAND);
        }
        List<Mod> rows = new ArrayList<>();
        for (Mod m : ALL) {
            if (m == Mod.HUDLIST) continue;
            float target = (m.on || sample.contains(m)) ? 1f : 0f;
            float a = LIST_ANIM.getOrDefault(m, 0f);
            a += (target - a) * Math.min(1f, dt * 10f);
            if (Math.abs(a - target) < 0.01f) a = target;
            LIST_ANIM.put(m, a);
            if (a > 0.02f) rows.add(m);
        }
        rows.sort(Comparator.comparingInt((Mod m) -> -font.width(m.label)));

        int rowH = 12, maxW = 40;
        float totalH = 0;
        for (Mod m : rows) {
            maxW = Math.max(maxW, font.width(m.label) + 10);
            totalH += rowH * LIST_ANIM.get(m);
        }
        int[] p = place(Elem.LIST, sw - 4, 4, maxW, Math.max(rowH, (int) totalH), 2);
        int right = p[0] + maxW;
        float y = p[1];
        int style = EspConfig.listStyle;
        int i = 0;
        for (Mod m : rows) {
            float a = LIST_ANIM.get(m);
            int rw = font.width(m.label) + 10;
            int rx = right - rw + (int) ((1f - a) * (rw + 6));
            int ry = (int) y;
            int bar = listAccent(i);
            if (style == 0) {
                g.fill(rx, ry, right + 2, ry + rowH, EspConfig.listColor == 1 ? 0xC8000000 : 0x90000000);
                g.fill(right, ry, right + 2, ry + rowH, bar);
            } else if (style == 2) {
                g.fill(rx, ry, right + 2, ry + rowH, 0x55000000);
                g.fill(rx, ry + rowH - 1, right + 2, ry + rowH, Theme.alpha(bar, 0.9f));
                g.fill(rx, ry, rx + 1, ry + rowH - 1, bar);
            }
            int tx = rx + 5;
            int k = 0;
            for (char ch : m.label.toCharArray()) {
                String s = String.valueOf(ch);
                g.drawString(font, s, tx, ry + 2, listText(i, k));
                tx += font.width(s);
                k++;
            }
            y += rowH * a;
            i++;
        }
    }

    // ------------------------------------------------------------ bilgi

    private static void kv(GuiGraphics g, Font font, int x, int y, String k, String v) {
        g.drawString(font, k, x, y, 0xFF9AA0B0);
        g.drawString(font, v, x + font.width(k) + 4, y, 0xFFFFFFFF);
    }

    private static final String[] DIRS = {"G (+Z)", "GB", "B (-X)", "KB", "K (-Z)", "KD", "D (+X)", "GD"};

    private static void drawInfo(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"FPS", String.valueOf(fps)});
        int ping = -1;
        if (mc.getConnection() != null && p != null) {
            var info = mc.getConnection().getPlayerInfo(p.getUUID());
            if (info != null) ping = info.getLatency();
        }
        rows.add(new String[]{"PING", ping < 0 ? "-" : ping + " ms"});
        if (p != null) {
            rows.add(new String[]{"XYZ", p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ()});
            int dir = Math.floorMod(Math.round(Mth.wrapDegrees(p.getYRot()) / 45f), 8);
            rows.add(new String[]{"YÖN", DIRS[dir]});
            Waypoints.WP w = Waypoints.nearest();
            if (w != null) {
                double dx = w.x() + 0.5 - p.getX(), dz = w.z() + 0.5 - p.getZ();
                rows.add(new String[]{"WP", w.name() + "  " + (int) Math.sqrt(dx * dx + dz * dz) + "m"});
            }
        } else {
            rows.add(new String[]{"XYZ", "0 64 0"});
        }
        rows.add(new String[]{"SAAT", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))});

        int w = 60;
        for (String[] r : rows) w = Math.max(w, font.width(r[0]) + font.width(r[1]) + 18);
        int h = rows.size() * 11 + 8;
        int[] pos = place(Elem.INFO, 4, 4, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.fill(pos[0], pos[1] + 3, pos[0] + 2, pos[1] + h - 3, listAccent(0));
        int y = pos[1] + 5;
        for (String[] r : rows) {
            kv(g, font, pos[0] + 8, y, r[0], r[1]);
            y += 11;
        }
    }

    // ------------------------------------------------------------ zırh

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static void drawArmor(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        List<ItemStack> stacks = new ArrayList<>();
        if (p != null) {
            for (EquipmentSlot s : SLOTS) stacks.add(p.getItemBySlot(s));
            stacks.add(p.getMainHandItem());
        }
        stacks.removeIf(ItemStack::isEmpty);
        int rows = stacks.isEmpty() ? (preview ? 5 : 0) : stacks.size();
        if (rows == 0) return;
        int w = 58, h = rows * 18 + 4;
        int sh = lh();
        int[] pos = place(Elem.ARMOR, 4, sh / 2 - h / 2 - 10, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        int y = pos[1] + 2;
        for (int i = 0; i < rows; i++) {
            if (stacks.isEmpty()) {
                g.fill(pos[0] + 4, y + 1, pos[0] + 20, y + 17, 0x40FFFFFF);
                g.drawString(font, "100%", pos[0] + 24, y + 5, 0xFF60FF60);
            } else {
                ItemStack st = stacks.get(i);
                g.renderItem(st, pos[0] + 4, y + 1);
                if (st.isDamageableItem()) {
                    int max = st.getMaxDamage();
                    int pct = Math.max(0, 100 - st.getDamageValue() * 100 / Math.max(1, max));
                    g.drawString(font, pct + "%", pos[0] + 24, y + 5, rgb(Fx.hsv(pct * 1.2f, 0.85f, 1f)));
                } else if (st.getCount() > 1) {
                    g.drawString(font, "x" + st.getCount(), pos[0] + 24, y + 5, 0xFFFFFFFF);
                }
            }
            y += 18;
        }
    }

    // ------------------------------------------------------------ tuşlar

    private static void cell(GuiGraphics g, Font font, int idx, boolean down, int x, int y, int w, int h, String label) {
        KEY_ANIM[idx] += ((down ? 1f : 0f) - KEY_ANIM[idx]) * Math.min(1f, dt * 18f);
        float k = KEY_ANIM[idx];
        Theme.rr(g, x, y, w, h, 3, Theme.mix(0x96000000, 0xE6FFFFFF, k));
        int tc = Theme.mix(0xFFFFFFFF, 0xFF101010, k);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2 + 1, tc);
    }

    private static void drawKeys(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        var o = mc.options;
        boolean live = mc.screen == null && !preview;
        int sh = lh();
        int[] pos = place(Elem.KEYS, 4, sh - 74, 64, 64, 0);
        int x = pos[0], y = pos[1];
        cell(g, font, 0, live && o.keyUp.isDown(), x + 22, y, 20, 20, "W");
        cell(g, font, 1, live && o.keyLeft.isDown(), x, y + 22, 20, 20, "A");
        cell(g, font, 2, live && o.keyDown.isDown(), x + 22, y + 22, 20, 20, "S");
        cell(g, font, 3, live && o.keyRight.isDown(), x + 44, y + 22, 20, 20, "D");
        cell(g, font, 4, live && o.keyAttack.isDown(), x, y + 44, 31, 20, "LMB " + CLICKS_L.size());
        cell(g, font, 5, live && o.keyUse.isDown(), x + 33, y + 44, 31, 20, "RMB " + CLICKS_R.size());
    }

    // ------------------------------------------------------------ efektler

    private static String time(int ticks) {
        int s = ticks / 20;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    private static void drawEffects(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        List<String[]> rows = new ArrayList<>();
        if (p != null) {
            for (MobEffectInstance e : p.getActiveEffects()) {
                if (Mod.FULLBRIGHT.on && e.getEffect() == MobEffects.NIGHT_VISION) continue;
                String name = e.getEffect().value().getDisplayName().getString();
                if (e.getAmplifier() > 0) name += " " + (e.getAmplifier() + 1);
                rows.add(new String[]{name, e.isInfiniteDuration() ? "∞" : time(e.getDuration())});
            }
        }
        if (rows.isEmpty()) {
            if (!preview) return;
            rows.add(new String[]{"Hız 2", "1:24"});
            rows.add(new String[]{"Güç", "0:42"});
        }
        int w = 70;
        for (String[] r : rows) w = Math.max(w, font.width(r[0]) + font.width(r[1]) + 20);
        int h = rows.size() * 11 + 6;
        int[] pos = place(Elem.EFFECTS, 4, 86, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.fill(pos[0], pos[1] + 3, pos[0] + 2, pos[1] + h - 3, listAccent(3));
        int y = pos[1] + 4;
        for (String[] r : rows) {
            g.drawString(font, r[0], pos[0] + 8, y, 0xFFFFFFFF);
            g.drawString(font, r[1], pos[0] + w - 6 - font.width(r[1]), y, 0xFF9AA0B0);
            y += 11;
        }
    }

    // ------------------------------------------------------------ sayaç

    private static ItemStack[] counterIcons;

    private static void drawCounter(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        if (counterIcons == null) {
            counterIcons = new ItemStack[]{new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.SPLASH_POTION),
                    new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.END_CRYSTAL)};
        }
        int[] counts = new int[5];
        LocalPlayer p = mc.player;
        if (p != null) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.isEmpty()) continue;
                for (int k = 0; k < 5; k++) {
                    if (st.is(counterIcons[k].getItem())) counts[k] += st.getCount();
                }
            }
        }
        int w = 5 * 22 + 6, h = 30;
        int sw = lw(), sh = lh();
        int[] pos = place(Elem.COUNTER, sw - 4, sh - 70, w, h, 2);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        for (int k = 0; k < 5; k++) {
            int x = pos[0] + 4 + k * 22;
            g.renderItem(counterIcons[k], x + 1, pos[1] + 2);
            String s = String.valueOf(preview && p == null ? k + 1 : counts[k]);
            g.drawCenteredString(font, s, x + 9, pos[1] + 20, counts[k] == 0 ? 0xFFFF6060 : 0xFFFFFFFF);
        }
    }

    // ------------------------------------------------------------ Dynamic Island

    private static String sampleTitle() { return "Örnek Şarkı"; }

    private static void drawIsland(GuiGraphics g, Font font, int sw, boolean preview) {
        boolean media = MediaInfo.present || preview;
        String title = MediaInfo.present ? MediaInfo.title : sampleTitle();
        String artist = MediaInfo.present ? MediaInfo.artist : "Sanatçı";
        boolean playing = MediaInfo.present ? MediaInfo.playing : true;
        double dur = MediaInfo.present ? MediaInfo.duration : 200;
        double pos = MediaInfo.present ? MediaInfo.position() : (sec * 3) % 200;
        boolean lyr = Mod.LYRICS.on && EspConfig.lyricsInIsland && media;

        if (MediaInfo.present && (Mod.LYRICS.on)) Lyrics.update(title, artist, dur);

        float tw = media ? 210 : 94, th = media ? (lyr ? 48 : 30) : 18;
        long since = System.currentTimeMillis() - MediaInfo.trackChanged;
        if (MediaInfo.present && since < 600) {
            float k = since / 600f;
            tw += 18 * (float) Math.sin(k * Math.PI);
            th += 5 * (float) Math.sin(k * Math.PI);
        }
        iw += (tw - iw) * Math.min(1f, dt * 9f);
        ih += (th - ih) * Math.min(1f, dt * 9f);
        int w = Math.round(iw), h = Math.round(ih);
        int r = Math.min(h / 2, 12);
        int[] p = place(Elem.ISLAND, sw / 2, 4, w, h, 1);
        int x = p[0], y = p[1];

        int acc = Theme.accent(sec);
        Theme.rr(g, x - 1, y - 1, w + 2, h + 2, r + 1, Theme.alpha(acc, playing && media ? 0.45f : 0.2f));
        Theme.rr(g, x, y, w, h, r, 0xFF000000);

        if (!media) {
            g.drawString(font, Component.literal("DENEZO").withStyle(ChatFormatting.BOLD), x + 10, y + 5, acc);
            String t = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            g.drawString(font, t, x + w - 10 - font.width(t), y + 5, 0xFFB0B0B8);
            return;
        }

        // albüm kutusu
        int hc = 0xFF000000 | Fx.hsv(Math.abs(title.hashCode()) % 360, 0.55f, 0.9f);
        Theme.rr(g, x + 7, y + 6, 18, 18, 5, hc);
        g.drawCenteredString(font, "♪", x + 16, y + 11, 0xFFFFFFFF);

        // başlık (uzunsa kayar)
        int avail = w - 36 - 34;
        int tx = x + 31;
        int titleW = font.width(title);
        if (titleW <= avail) {
            g.drawString(font, title, tx, y + 7, 0xFFFFFFFF);
        } else {
            int off = (int) ((sec * 22) % (titleW + 24));
            g.enableScissor(tx, y + 4, tx + avail, y + 16);
            g.drawString(font, title, tx - off, y + 7, 0xFFFFFFFF);
            g.drawString(font, title, tx - off + titleW + 24, y + 7, 0xFFFFFFFF);
            g.disableScissor();
        }
        g.drawString(font, font.plainSubstrByWidth(artist, avail), tx, y + 17, 0xFF9AA0B0);

        // ekolayzer
        int ex = x + w - 28, base = y + 22;
        for (int i = 0; i < 4; i++) {
            int bh = playing ? 3 + (int) (10 * (0.5 + 0.5 * Math.sin(sec * 7 + i * 1.7 + Math.sin(sec * 2 + i)))) : 3;
            g.fill(ex + i * 5, base - bh, ex + i * 5 + 3, base, Theme.alpha(acc, 0.95f));
        }

        // ilerleme çubuğu
        if (dur > 0) {
            int bx = x + 8, bw = w - 16, by = y + 27;
            g.fill(bx, by, bx + bw, by + 2, 0xFF2A2A2E);
            g.fill(bx, by, bx + (int) (bw * Math.min(1.0, pos / dur)), by + 2, acc);
        }

        // şarkı sözü satırı
        if (lyr) {
            String line = currentLyric(pos);
            int idx = Lyrics.index(pos);
            if (idx != lyricIdx) {
                lyricIdx = idx;
                lyricT = System.currentTimeMillis();
            }
            float k = Math.min(1f, (System.currentTimeMillis() - lyricT) / 260f);
            int yy = y + 34 + (int) ((1f - k) * 5);
            String s = font.plainSubstrByWidth(line, w - 20);
            g.drawCenteredString(font, s, x + w / 2, yy, Theme.alpha(0xFFFFFFFF, Math.max(0.15f, k)));
        }
    }

    private static String currentLyric(double pos) {
        List<Lyrics.Line> l = Lyrics.lines;
        if (l.isEmpty()) return Lyrics.status.isEmpty() ? "♪" : Lyrics.status;
        int i = Lyrics.index(pos);
        if (i < 0) return "♪";
        String t = l.get(i).text();
        return t.isEmpty() ? "♪" : t;
    }

    // ------------------------------------------------------------ ayrı sözler penceresi

    private static void drawLyrics(GuiGraphics g, Font font, int sw, int sh, boolean preview) {
        boolean live = MediaInfo.present;
        double pos = live ? MediaInfo.position() : 0;
        if (live) Lyrics.update(MediaInfo.title, MediaInfo.artist, MediaInfo.duration);
        else if (!preview) return;

        List<Lyrics.Line> l = Lyrics.lines;
        int idx = live ? Lyrics.index(pos) : 1;
        if (idx != lyricIdx) {
            lyricIdx = idx;
            lyricT = System.currentTimeMillis();
        }
        float k = Math.min(1f, (System.currentTimeMillis() - lyricT) / 300f);
        String prev = "", cur, next = "";
        if (!live) { prev = "Önceki satır"; cur = "Şarkı sözü burada görünür"; next = "Sonraki satır"; }
        else if (l.isEmpty()) cur = Lyrics.status.isEmpty() ? "♪" : Lyrics.status;
        else {
            cur = idx < 0 ? "♪" : l.get(idx).text();
            if (idx - 1 >= 0) prev = l.get(idx - 1).text();
            if (idx + 1 < l.size()) next = l.get(idx + 1).text();
            if (cur.isEmpty()) cur = "♪";
        }
        int w = 280, h = 52;
        int[] p = place(Elem.LYRICS, sw / 2, sh - 100, w, h, 1);
        Theme.rr(g, p[0], p[1], w, h, 8, 0x80000000);
        int cx = p[0] + w / 2;
        int shift = (int) ((1f - k) * 10);
        g.drawCenteredString(font, font.plainSubstrByWidth(prev, w - 16), cx, p[1] + 6 + shift, Theme.alpha(0xFFFFFFFF, 0.35f));
        g.drawCenteredString(font, Component.literal(font.plainSubstrByWidth(cur, w - 16)).withStyle(ChatFormatting.BOLD),
                cx, p[1] + 20 + shift / 2, Theme.alpha(Theme.accent(sec), Math.max(0.3f, k)));
        g.drawCenteredString(font, font.plainSubstrByWidth(next, w - 16), cx, p[1] + 36, Theme.alpha(0xFFFFFFFF, 0.45f));
    }

    // ------------------------------------------------------------ free cam: Name Changer etiketi

    private static void drawFreecamName(GuiGraphics g, Font font, Minecraft mc, float pt, int sw, int sh) {
        if (!FreeCam.active() || !Mod.NAMECHANGER.on || mc.player == null) return;
        String name = EspConfig.fakeName;
        if (name == null || name.isBlank()) return;
        LocalPlayer p = mc.player;
        Vec3 eye = FreeCam.eye(pt);
        if (eye == null) return;

        double yaw = Math.toRadians(p.getViewYRot(pt)), pitch = Math.toRadians(p.getViewXRot(pt));
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), ry = 0, rz = -Math.sin(yaw);
        double ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;

        double dx = p.getX() - eye.x, dy = p.getY() + p.getBbHeight() + 0.5 - eye.y, dz = p.getZ() - eye.z;
        double f = dx * fx + dy * fy + dz * fz;
        if (f < 0.1) return;
        double right = dx * rx + dy * ry + dz * rz, up = dx * ux + dy * uy + dz * uz;
        double fov = Math.toRadians(Mod.FOV.on ? EspConfig.fovValue : mc.options.fov().get());
        double focal = (sh / 2.0) / Math.tan(fov / 2.0);
        int sx = (int) (sw / 2.0 + right / f * focal), sy = (int) (sh / 2.0 - up / f * focal);

        int tw = font.width(name) + 8;
        Theme.rr(g, sx - tw / 2, sy - 10, tw, 12, 3, 0x78000000);
        g.drawCenteredString(font, name, sx, sy - 8, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------ aç/kapa animasyonu

    private record Note(String text, boolean on, long start) {}
    private static final ArrayList<Note> NOTES = new ArrayList<>();
    private static final float NOTE_SEC = 1.9f;

    /** Modül açılıp kapanınca küçük bir "AÇILDI / KAPANDI" kartı gösterir. */
    public static void notifyToggle(Mod m) {
        if (!Mod.NOTIFY.on || m == Mod.NOTIFY && !m.on) return;
        String text = m == Mod.NOTIFY ? "Açma Animasyonu AÇILDI" : m.label + (m.on ? " AÇILDI" : " KAPANDI");
        NOTES.removeIf(n -> n.text.startsWith(m.label));
        NOTES.add(new Note(text, m.on, System.nanoTime()));
        while (NOTES.size() > 4) NOTES.remove(0);
    }

    private static int argb(int rgb, float a) {
        int al = Mth.clamp((int) (a * 255), 0, 255);
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    /** Ekranın altında, hotbar'ın üstünde kayarak gelen kartlar. Menü açıkken menü kendisi çağırır. */
    public static void drawNotifications(GuiGraphics g) {
        if (NOTES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float sc = S;
        S = 1f;
        int sw = lw(), sh = lh();
        long now = System.nanoTime();
        NOTES.removeIf(n -> (now - n.start) / 1.0e9f > NOTE_SEC);
        int slot = 0;
        for (int k = NOTES.size() - 1; k >= 0; k--, slot++) {
            Note n = NOTES.get(k);
            float t = (now - n.start) / 1.0e9f;
            float in = Mth.clamp(t / 0.28f, 0f, 1f);
            float out = Mth.clamp((NOTE_SEC - t) / 0.45f, 0f, 1f);
            float a = Math.min(in, out);
            if (a < 0.04f) continue;
            float ease = 1f - (1f - in) * (1f - in) * (1f - in);
            float pop = 0.8f + 0.2f * ease + (in < 1f ? 0f : (float) Math.sin(Math.min(1f, (t - 0.28f) / 0.2f) * Math.PI) * 0.04f);
            int tw = font.width(n.text);
            int w = Math.round((tw + 38) * pop), h = 20;
            int x = sw / 2 - w / 2;
            int y = sh - 72 - slot * 24 + Math.round((1f - ease) * 14f);
            int accent = n.on ? 0x55FF55 : 0xFF5555;
            Theme.rr(g, x - 1, y - 1, w + 2, h + 2, 6, argb(accent, a * 0.35f));
            Theme.rr(g, x, y, w, h, 5, argb(0x0C0C14, a * 0.86f));
            // sol nokta nabız atar
            float pulse = 0.6f + 0.4f * (float) Math.sin(sec * 8);
            g.fill(x + 8, y + 7, x + 14, y + 13, argb(accent, a * pulse));
            g.drawString(font, n.text, x + 20, y + 6, argb(0xFFFFFF, a), false);
            // alt ilerleme çizgisi
            int bw = Math.round((w - 10) * Mth.clamp(1f - t / NOTE_SEC, 0f, 1f));
            g.fill(x + 5, y + h - 3, x + 5 + bw, y + h - 2, argb(accent, a * 0.8f));
        }
        S = sc;
    }

    // ------------------------------------------------------------ radar

    private static void drawRadar(GuiGraphics g, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        int size = 76, half = size / 2;
        int[] pos = place(Elem.RADAR, 4, lh() - 170, size, size, 0);
        int x = pos[0], y = pos[1], cx = x + half, cy = y + half;
        int acc = Theme.accent(sec);
        Theme.rr(g, x, y, size, size, 6, 0x96000000);
        Theme.outline(g, x, y, size, size, Theme.alpha(acc, 0.6f));
        g.fill(x + 3, cy, x + size - 3, cy + 1, 0x30FFFFFF);
        g.fill(cx, y + 3, cx + 1, y + size - 3, 0x30FFFFFF);
        // tarama çizgisi
        int sweep = (int) ((sec * 40) % (size - 6));
        g.fill(x + 3, y + 3 + sweep, x + size - 3, y + 4 + sweep, Theme.alpha(acc, 0.12f));
        double yaw = Math.toRadians(p.getYRot());
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        float scale = (half - 4) / (float) EspConfig.radarRange;
        int shown = 0;
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e == p || shown > 80) continue;
            boolean player = e instanceof net.minecraft.world.entity.player.Player;
            boolean hostile = e instanceof net.minecraft.world.entity.monster.Monster;
            if (!player && !hostile) continue;
            double dx = e.getX() - p.getX(), dz = e.getZ() - p.getZ();
            double rx = dx * -cos + dz * -sin;
            double fwd = dx * -sin + dz * cos;
            int ex = cx + (int) Math.round(rx * scale), ey = cy - (int) Math.round(fwd * scale);
            if (Math.abs(ex - cx) > half - 3 || Math.abs(ey - cy) > half - 3) continue;
            int col = player ? 0xFFFF3030 : 0xFFFF9A00;
            g.fill(ex - 1, ey - 1, ex + 2, ey + 2, col);
            shown++;
        }
        if (preview) {
            g.fill(cx + 14, cy - 10, cx + 17, cy - 7, 0xFFFF3030);
            g.fill(cx - 18, cy + 12, cx - 15, cy + 15, 0xFFFF9A00);
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
        g.fill(cx, cy - 6, cx + 1, cy - 2, acc);
    }

    // ------------------------------------------------------------ saat

    private static void drawClock(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        long day = preview && mc.level == null ? 0 : mc.level != null ? mc.level.getDayTime() : 0;
        long t = day % 24000;
        int hour = (int) ((t / 1000 + 6) % 24), min = (int) ((t % 1000) * 60 / 1000);
        long sec2 = (System.currentTimeMillis() - sessionStart) / 1000;
        String[] lines = {
            String.format("Oyun   %02d:%02d  (Gün %d)", hour, min, day / 24000 + 1),
            "Gerçek " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
            String.format("Oturum %02d:%02d:%02d", sec2 / 3600, (sec2 / 60) % 60, sec2 % 60)
        };
        int w = 0;
        for (String l : lines) w = Math.max(w, font.width(l));
        w += 12;
        int h = 36;
        int[] pos = place(Elem.CLOCK, 4, 90, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        for (int i = 0; i < lines.length; i++) {
            g.drawString(font, lines[i], pos[0] + 6, pos[1] + 4 + i * 10, i == 0 ? Theme.accent(sec) : 0xFFE0E0E8, false);
        }
    }

    // ------------------------------------------------------------ hız

    private static void drawSpeed(GuiGraphics g, Font font, boolean preview) {
        float v = preview && speed < 0.1f ? 5.6f : speed;
        String text = String.format("%.1f blok/sn", v);
        int w = Math.max(84, font.width(text) + 12), h = 22;
        int[] pos = place(Elem.SPEED, lw() / 2, lh() - 90, w, h, 1);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawCenteredString(font, text, pos[0] + w / 2, pos[1] + 3, 0xFFFFFFFF);
        int bw = w - 12, fill = Math.round(bw * Mth.clamp(v / 40f, 0f, 1f));
        g.fill(pos[0] + 6, pos[1] + h - 6, pos[0] + 6 + bw, pos[1] + h - 4, 0x40FFFFFF);
        g.fill(pos[0] + 6, pos[1] + h - 6, pos[0] + 6 + fill, pos[1] + h - 4, Theme.accent(sec));
    }

    // ------------------------------------------------------------ eşya sayacı

    private static void drawItemCount(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        ItemStack held = p.getMainHandItem();
        int count = 0;
        if (held.isEmpty()) {
            if (!preview) return;
            held = new ItemStack(Items.DIAMOND);
            count = 64;
        } else {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty() && ItemStack.isSameItem(st, held)) count += st.getCount();
            }
        }
        String text = "x" + count;
        int w = 24 + font.width(text), h = 20;
        int[] pos = place(Elem.ITEMCOUNT, lw() / 2 + 98, lh() - 24, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.renderItem(held, pos[0] + 2, pos[1] + 2);
        g.drawString(font, text, pos[0] + 21, pos[1] + 6, 0xFFFFFFFF, false);
    }

    // ------------------------------------------------------------ küçük bilgi kutuları

    private static final float[] frameMs = new float[60];
    private static int frameIdx;

    private static int okColor(float v, float good, float mid) {
        return v >= good ? 0xFF55FF55 : v >= mid ? 0xFFFFD040 : 0xFFFF5555;
    }

    private static void pill(GuiGraphics g, Font font, Elem e, int ax, int ay, int align, String text, int color) {
        int w = font.width(text) + 12, h = 16;
        int[] pos = place(e, ax, ay, w, h, align);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, text, pos[0] + 6, pos[1] + 4, color, false);
    }

    private static void drawCoords(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        boolean nether = Waypoints.dimension().contains("the_nether");
        int ox = nether ? p.getBlockX() * 8 : Math.floorDiv(p.getBlockX(), 8);
        int oz = nether ? p.getBlockZ() * 8 : Math.floorDiv(p.getBlockZ(), 8);
        String l1 = "XYZ  " + p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ();
        String l2 = (nether ? "Overworld  " : "Nether  ") + ox + " " + oz;
        int w = Math.max(font.width(l1), font.width(l2)) + 12, h = 26;
        int[] pos = place(Elem.COORDS, 4, 24, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, l1, pos[0] + 6, pos[1] + 4, 0xFFFFFFFF, false);
        g.drawString(font, l2, pos[0] + 6, pos[1] + 14, nether ? 0xFF55FF55 : 0xFFFF7050, false);
    }

    private static void drawFps(GuiGraphics g, Font font) {
        pill(g, font, Elem.FPSHUD, 4, 4, 0, "FPS " + fps, okColor(fps, 60, 30));
    }

    private static void drawPing(GuiGraphics g, Font font, Minecraft mc) {
        int ping = -1;
        if (mc.getConnection() != null && mc.player != null) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = info.getLatency();
        }
        int col = ping < 0 ? 0xFFAAAAAA : ping < 80 ? 0xFF55FF55 : ping < 180 ? 0xFFFFD040 : 0xFFFF5555;
        pill(g, font, Elem.PINGHUD, 64, 4, 0, "PING " + (ping < 0 ? "-" : ping + " ms"), col);
    }

    private static void drawRam(GuiGraphics g, Font font) {
        Runtime rt = Runtime.getRuntime();
        double used = (rt.totalMemory() - rt.freeMemory()) / 1073741824.0, max = rt.maxMemory() / 1073741824.0;
        String text = String.format("RAM %.1f / %.1f GB", used, max);
        int w = font.width(text) + 12, h = 20;
        int[] pos = place(Elem.RAM, 4, 44, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, text, pos[0] + 6, pos[1] + 3, 0xFFFFFFFF, false);
        float k = Mth.clamp((float) (used / max), 0f, 1f);
        g.fill(pos[0] + 6, pos[1] + h - 5, pos[0] + w - 6, pos[1] + h - 3, 0x40FFFFFF);
        g.fill(pos[0] + 6, pos[1] + h - 5, pos[0] + 6 + Math.round((w - 12) * k), pos[1] + h - 3, okColor(1f - k, 0.4f, 0.15f));
    }

    private static void drawHealth(GuiGraphics g, Font font, Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        float hp = p.getHealth(), max = Math.max(1f, p.getMaxHealth()), abs = p.getAbsorptionAmount();
        int food = p.getFoodData().getFoodLevel();
        String l1 = String.format("Can %.1f / %.0f%s", hp, max, abs > 0 ? String.format(" (+%.0f)", abs) : "");
        String l2 = "Açlık " + food + " / 20";
        int w = Math.max(96, Math.max(font.width(l1), font.width(l2)) + 12), h = 40;
        int[] pos = place(Elem.HEALTH, 4, lh() - 120, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, l1, pos[0] + 6, pos[1] + 3, 0xFFFFFFFF, false);
        g.fill(pos[0] + 6, pos[1] + 13, pos[0] + w - 6, pos[1] + 16, 0x40FFFFFF);
        g.fill(pos[0] + 6, pos[1] + 13, pos[0] + 6 + Math.round((w - 12) * Mth.clamp(hp / max, 0f, 1f)), pos[1] + 16, 0xFFFF4040);
        g.drawString(font, l2, pos[0] + 6, pos[1] + 21, 0xFFFFFFFF, false);
        g.fill(pos[0] + 6, pos[1] + 31, pos[0] + w - 6, pos[1] + 34, 0x40FFFFFF);
        g.fill(pos[0] + 6, pos[1] + 31, pos[0] + 6 + Math.round((w - 12) * Mth.clamp(food / 20f, 0f, 1f)), pos[1] + 34, 0xFFFF9A30);
    }

    private static void drawPlayers(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        List<String> rows = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
        List<net.minecraft.world.entity.player.Player> list = new ArrayList<>(mc.level.players());
        list.remove(p);
        list.sort(Comparator.comparingDouble(p::distanceTo));
        for (int i = 0; i < Math.min(6, list.size()); i++) {
            var o = list.get(i);
            float d = p.distanceTo(o);
            rows.add(o.getName().getString() + "  " + Math.round(d) + "m  " + Math.round(o.getHealth()) + "hp");
            cols.add(d < 16 ? 0xFFFF5555 : d < 48 ? 0xFFFFD040 : 0xFFE0E0E8);
        }
        if (rows.isEmpty()) {
            if (!preview) return;
            rows.add("Oyuncu  12m  20hp");
            cols.add(0xFFFFD040);
        }
        int w = 90;
        for (String r : rows) w = Math.max(w, font.width(r) + 12);
        int h = 14 + rows.size() * 10;
        int[] pos = place(Elem.PLAYERLIST, 4, 100, w, h, 0);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, "Yakın oyuncular", pos[0] + 6, pos[1] + 3, Theme.accent(sec), false);
        for (int i = 0; i < rows.size(); i++) g.drawString(font, rows.get(i), pos[0] + 6, pos[1] + 14 + i * 10, cols.get(i), false);
    }

    private static void drawTarget(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        String name;
        float hp, max, dist;
        if (mc.crosshairPickEntity instanceof net.minecraft.world.entity.LivingEntity le && mc.player != null) {
            name = le.getName().getString();
            hp = le.getHealth();
            max = Math.max(1f, le.getMaxHealth());
            dist = mc.player.distanceTo(le);
        } else if (preview) {
            name = "Hedef"; hp = 14; max = 20; dist = 4.2f;
        } else {
            return;
        }
        String sub = String.format("%.1f / %.0f   %.1f m", hp, max, dist);
        int w = Math.max(110, Math.max(font.width(name), font.width(sub)) + 12), h = 34;
        int[] pos = place(Elem.TARGET, lw() / 2, lh() / 2 + 24, w, h, 1);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, name, pos[0] + 6, pos[1] + 3, 0xFFFFFFFF, false);
        g.fill(pos[0] + 6, pos[1] + 14, pos[0] + w - 6, pos[1] + 17, 0x40FFFFFF);
        float k = Mth.clamp(hp / max, 0f, 1f);
        g.fill(pos[0] + 6, pos[1] + 14, pos[0] + 6 + Math.round((w - 12) * k), pos[1] + 17, okColor(k, 0.6f, 0.3f));
        g.drawString(font, sub, pos[0] + 6, pos[1] + 21, 0xFFC8C8D0, false);
    }

    private static void drawWatermark(GuiGraphics g, Font font) {
        pill(g, font, Elem.WATERMARK, lw() / 2, 4, 1, "DenezoEsp BETA 4  ·  Denezo", Theme.accent(sec));
    }

    private static void drawBlockInfo(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        String name, pos2;
        if (mc.level != null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            var bp = hit.getBlockPos();
            name = mc.level.getBlockState(bp).getBlock().getName().getString();
            pos2 = bp.getX() + " " + bp.getY() + " " + bp.getZ();
        } else if (preview) {
            name = "Blok"; pos2 = "0 64 0";
        } else {
            return;
        }
        int w = Math.max(font.width(name), font.width(pos2)) + 12, h = 26;
        int[] pos = place(Elem.BLOCKINFO, lw() / 2, lh() / 2 + 64, w, h, 1);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, name, pos[0] + 6, pos[1] + 4, 0xFFFFFFFF, false);
        g.drawString(font, pos2, pos[0] + 6, pos[1] + 14, 0xFFC8C8D0, false);
    }

    private static void drawFrameGraph(GuiGraphics g, Font font) {
        int w = 130, h = 42;
        int[] pos = place(Elem.FRAMEGRAPH, lw() - 4, lh() - 110, w, h, 2);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        float sum = 0;
        for (float f : frameMs) sum += f;
        g.drawString(font, String.format("%.1f ms", sum / frameMs.length), pos[0] + 6, pos[1] + 3, 0xFFFFFFFF, false);
        for (int i = 0; i < frameMs.length; i++) {
            float ms = frameMs[(frameIdx + i) % frameMs.length];
            int bh = Math.round(Mth.clamp(ms / 50f, 0f, 1f) * 24f) + 1;
            int col = ms < 16.7f ? 0xFF55FF55 : ms < 33f ? 0xFFFFD040 : 0xFFFF5555;
            int bx = pos[0] + 5 + i * 2;
            g.fill(bx, pos[1] + h - 4 - bh, bx + 2, pos[1] + h - 4, col);
        }
    }

    private static void drawLight(GuiGraphics g, Font font, Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        int l = mc.level.getMaxLocalRawBrightness(mc.player.blockPosition());
        String text = "Işık " + l + (l == 0 ? "  (mob doğar)" : l <= 7 ? "  (karanlık)" : "");
        pill(g, font, Elem.LIGHT, 4, lh() - 150, 0, text, l == 0 ? 0xFFFF5555 : l <= 7 ? 0xFFFFD040 : 0xFF55FF55);
    }

    private static void drawStopwatch(GuiGraphics g, Font font) {
        long ms = (System.nanoTime() - stopwatchStart) / 1_000_000L;
        String text = String.format("%02d:%02d.%02d", ms / 60000, (ms / 1000) % 60, (ms / 10) % 100);
        int w = font.width(text) + 40, h = 18;
        int[] pos = place(Elem.STOPWATCH, lw() - 4, lh() - 60, w, h, 2);
        Theme.rr(g, pos[0], pos[1], w, h, 4, 0x96000000);
        g.drawString(font, "KRONO", pos[0] + 6, pos[1] + 5, Theme.dim(), false);
        g.drawString(font, text, pos[0] + 40, pos[1] + 5, Theme.accent(sec), false);
    }

    // ------------------------------------------------------------ ekran efektleri (nişangâh, parıltı, filtre, hotbar numarası)

    private static int modColor(Mod m, int base) {
        return 0xFF000000 | Fx.modeColor(Mod.PALETTE[m.colorIdx], base, 0);
    }

    private static void drawScreenFx(GuiGraphics g, Minecraft mc, Font font, int sw, int sh) {
        if (mc.screen != null) return;
        if (Mod.SCREEN_TINT.on) {
            int a = Mth.clamp(Mod.SCREEN_TINT.alpha / 2, 8, 110);
            g.fill(0, 0, sw, sh, (a << 24) | (modColor(Mod.SCREEN_TINT, 0x3070FF) & 0xFFFFFF));
        }
        if (Mod.SCREEN_GLOW.on) {
            int rgb = modColor(Mod.SCREEN_GLOW, 0xB040FF) & 0xFFFFFF;
            float base = Mod.SCREEN_GLOW.alpha / 255f * 0.6f;
            int layers = 8, step = Math.max(2, sh / 160);
            for (int k = 0; k < layers; k++) {
                int c = argb(rgb, base * (1f - k / (float) layers));
                int d = k * step;
                g.fill(0, d, sw, d + step, c);
                g.fill(0, sh - d - step, sw, sh - d, c);
                g.fill(d, 0, d + step, sh, c);
                g.fill(sw - d - step, 0, sw - d, sh, c);
            }
        }
        if (Mod.CROSSHAIR.on) {
            int cx = sw / 2, cy = sh / 2;
            g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFF000000);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, modColor(Mod.CROSSHAIR, 0x00E5FF));
        }
        if (Mod.HITRING.on) {
            long nowMs = System.currentTimeMillis();
            int cx = sw / 2, cy = sh / 2, rgb = modColor(Mod.HITRING, 0xFF4060) & 0xFFFFFF;
            for (Long c : CLICKS_L) {
                float u = (nowMs - c) / 380f;
                if (u < 0f || u > 1f) continue;
                int rr = 5 + Math.round(26f * u);
                for (int k = 0; k < 24; k++) {
                    double a = k / 24.0 * Math.PI * 2;
                    int x = cx + (int) Math.round(Math.cos(a) * rr), y = cy + (int) Math.round(Math.sin(a) * rr);
                    g.fill(x - 1, y - 1, x + 1, y + 1, argb(rgb, 1f - u));
                }
            }
        }
        if (Mod.HOTBARNUM.on && mc.player != null) {
            int sel = mc.player.getInventory().getSelectedSlot();
            for (int i = 0; i < 9; i++) {
                int x = sw / 2 - 91 + i * 20 + 10;
                g.drawCenteredString(font, String.valueOf(i + 1), x, sh - 32, i == sel ? Theme.accent(sec) : 0xB0FFFFFF);
            }
        }
    }

    // ------------------------------------------------------------ düşük can uyarısı

    private static void drawLowHp(GuiGraphics g, Minecraft mc, int sw, int sh) {
        LocalPlayer p = mc.player;
        if (p == null || mc.screen != null || p.isDeadOrDying() || p.getHealth() > EspConfig.lowHp) return;
        float danger = 1f - Math.max(0f, p.getHealth() - 1f) / Math.max(1f, EspConfig.lowHp);
        float pulse = 0.55f + 0.45f * (float) Math.sin(sec * (4.0 + 5.0 * danger));
        float base = (0.18f + 0.30f * danger) * pulse;
        int layers = 10, step = Math.max(3, sh / 90);
        for (int k = 0; k < layers; k++) {
            int c = argb(0xFF1010, base * (1f - k / (float) layers));
            int d = k * step;
            g.fill(0, d, sw, d + step, c);
            g.fill(0, sh - d - step, sw, sh - d, c);
            g.fill(d, 0, d + step, sh, c);
            g.fill(sw - d - step, 0, sw - d, sh, c);
        }
    }

    // ------------------------------------------------------------ pusula

    private static final String[] COMPASS_DIRS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private static void drawCompass(GuiGraphics g, Font font, Minecraft mc, boolean preview) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        int w = 200, h = 16;
        int[] pos = place(Elem.COMPASS, lw() / 2, 30, w, h, 1);
        int x = pos[0], y = pos[1], cx = x + w / 2;
        Theme.rr(g, x, y, w, h, 4, 0x96000000);
        float heading = Mth.wrapDegrees(p.getYRot()) + 180f;      // 0 = kuzey, 90 = doğu
        float pxDeg = 2.2f;
        int range = (int) ((w / 2 - 8) / pxDeg);
        int acc = Theme.accent(sec);
        int start = (int) (Math.floor((heading - range) / 5f) * 5);
        for (int d = start; d <= heading + range; d += 5) {
            int dn = Math.floorMod(d, 360);
            int tx = cx + Math.round((d - heading) * pxDeg);
            if (tx < x + 4 || tx > x + w - 4) continue;
            if (dn % 45 == 0) {
                String label = COMPASS_DIRS[dn / 45];
                int col = dn == 0 ? 0xFFFF5050 : 0xFFFFFFFF;
                g.drawString(font, label, tx - font.width(label) / 2, y + 4, col, false);
            } else if (dn % 15 == 0) {
                g.fill(tx, y + 8, tx + 1, y + 13, 0xB0FFFFFF);
            } else {
                g.fill(tx, y + 10, tx + 1, y + 13, 0x60FFFFFF);
            }
        }
        // waypoint işaretleri
        String dim = Waypoints.dimension();
        for (Waypoints.WP wp : Waypoints.all()) {
            if (!wp.dim().equals(dim)) continue;
            double dx = wp.x() + 0.5 - p.getX(), dz = wp.z() + 0.5 - p.getZ();
            float bearing = (float) Math.toDegrees(Math.atan2(-dx, dz)) + 180f;
            float diff = Mth.wrapDegrees(bearing - heading);
            if (Math.abs(diff) > range) continue;
            int tx = cx + Math.round(diff * pxDeg);
            g.fill(tx - 1, y + 1, tx + 2, y + 4, 0xFF00E5FF);
            g.fill(tx, y, tx + 1, y + 5, 0xFF00E5FF);
        }
        g.fill(cx, y + 1, cx + 1, y + h - 1, acc);
        String deg = Math.round(heading) % 360 + "°";
        g.drawString(font, deg, x + w + 4, y + 4, 0xFFC8C8D0, false);
    }

    // ------------------------------------------------------------ CS eldiven (HUD katmanı)

    private static final String[] GLOVE = {
        "...LLLLLLLL...",
        "..LGGGGGGGGL..",
        "..LGGLGGLGGL..",
        "..LGGLGGLGGL..",
        ".LLGGLGGLGGLL.",
        ".LGGGGGGGGGGGL",
        ".LGGGGGGGGGGGL",
        "LLGGGGGGGGGGGL",
        "LGGGGGGGGGGGGL",
        "LGGGGGGGGGGGL.",
        ".LGGGGGGGGGGL.",
        ".LLSSSSSSSSLL.",
        "..LCCCCCCCCL..",
        "..LCCCCCCCCL..",
        "..LCCCCCCCCL..",
        "..LLLLLLLLLL.."
    };
    private static final int[][] GLOVE_COL = {   // gövde, şerit, manşet
        {0x1A1A2E, 0x00E5FF, 0xFF40C0},
        {0x101828, 0x3070FF, 0x203060},
        {0x401008, 0xFF9A00, 0xFF3030},
        {0xBFE9FF, 0x00E5FF, 0xFFFFFF}
    };

    private static void drawGlove(GuiGraphics g, int style, boolean flame, double ph) {
        int[] c = GLOVE_COL[style];
        int cell = 4;
        for (int r = 0; r < GLOVE.length; r++) {
            String row = GLOVE[r];
            for (int q = 0; q < row.length(); q++) {
                char ch = row.charAt(q);
                if (ch == '.') continue;
                int col;
                switch (ch) {
                    case 'L' -> col = style == 3 ? 0x5A7A90 : 0x050508;
                    case 'S' -> col = c[1];
                    case 'C' -> col = c[2];
                    default -> {
                        // gövde: üstten alta hafif koyulaşma, parmak boğumlarında parlama
                        float shade = 0.25f - r * 0.012f;
                        col = Fx.lerpRgb(c[0], style == 3 ? 0xFFFFFF : c[1], Math.max(0f, shade));
                        if (style == 2) col = Fx.lerpRgb(col, 0xFF6000, (float) (0.12 + 0.1 * Math.sin(ph * 3 + q * 0.7 + r * 0.4)));
                        if (r == 5 || r == 6) col = Fx.lerpRgb(col, c[1], 0.35f);
                    }
                }
                g.fill(q * cell, r * cell, (q + 1) * cell, (r + 1) * cell, 0xFF000000 | col);
            }
        }
    }

    private static void drawGloves(GuiGraphics g, Minecraft mc, float pt, int sw, int sh) {
        if (mc.screen != null || mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        float sc = EspConfig.gloveScale / 100f;
        float swing = mc.player.getAttackAnim(pt);
        float punch = (float) Math.sin(swing * Math.PI);
        float bob = (float) Math.sin(sec * 1.8) * 2f;
        int style = EspConfig.gloveStyle;
        for (int side = 0; side < (EspConfig.gloveBoth ? 2 : 1); side++) {
            boolean left = side == 1;
            float px = left ? sw * 0.2f : sw * 0.8f;
            float py = sh - 38f * sc + bob + (left ? 6f : 0f);
            g.pose().pushMatrix();
            g.pose().translate(px - punch * (left ? -18f : 18f), py - punch * 34f);
            g.pose().rotate((left ? -1f : 1f) * (0.28f - punch * 0.25f));
            g.pose().scale((left ? -1f : 1f) * sc, sc);
            g.pose().translate(-28f, -32f);
            drawGlove(g, style, style == 2, sec);
            g.pose().popMatrix();
        }
    }
}
