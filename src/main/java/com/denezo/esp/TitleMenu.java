package com.denezo.esp;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Denezo ana menüsü: vanilla başlık ekranının yerine geçer.
 * Arka plan: orijinal çizim (title_art.txt, tools/gen_title_art.py ile üretilir). Saçlar dalgalanır, göz kırpar,
 * fareyle hafif kayar, yaprak parçacıkları süzülür. Mod 0: Denezo fotoğrafı (blit), saç şeritleri dalgalanır. Mod 1: kendi resmin. Mod 2: çizim.
 */
public final class TitleMenu extends BaseScreen {
    // ------------------------------------------------------------ resim verisi

    private static final class Art {
        int w = 384, h = 216;
        final int[] pal = new int[4096];
        boolean builtin = true;
        int bgColor = 0xFFA79AE4;
        final List<int[]> bg = new ArrayList<>();    // {x, y, w, h, renk}  arka plan daire/noktalar
        final List<int[]> fg = new ArrayList<>();    // sabit ön katman
        final List<int[]> hair = new ArrayList<>();  // {y, x, len, renk}  dalgalanan saç satırları
    }

    private static Art art;
    private static boolean artFailed;

    private static Art art() {
        if (art != null || artFailed) return art;
        try (InputStream in = TitleMenu.class.getResourceAsStream("/assets/denezoesp/title_art.txt")) {
            if (in == null) { artFailed = true; return null; }
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            Art a = new Art();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') continue;
                String[] t = line.split(" ");
                switch (t[0]) {
                    case "S" -> { a.w = Integer.parseInt(t[1]); a.h = Integer.parseInt(t[2]); }
                    case "P" -> a.pal[Integer.parseInt(t[1])] = 0xFF000000 | Integer.parseInt(t[2], 16);
                    case "R" -> {
                        int[] r = {Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4]), Integer.parseInt(t[5])};
                        if (r[4] == 1 || r[4] == 17) a.bg.add(r); else a.fg.add(r);
                    }
                    case "W" -> a.hair.add(new int[]{Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4])});
                    default -> { }
                }
            }
            art = a;
        } catch (Exception e) {
            artFailed = true;
        }
        return art;
    }

    // ------------------------------------------------------------ fotoğraf modu (title_girl.png + saç şeritleri)

    private static final Identifier GIRL = Identifier.fromNamespaceAndPath(EspClient.MOD_ID, "textures/gui/title_girl.png");
    private static final Identifier HAIR = Identifier.fromNamespaceAndPath(EspClient.MOD_ID, "textures/gui/title_hair.png");
    private static int phW = 1906, phH = 1076, phStrip = 4;
    private static List<int[]> strips;          // {seg, şerit, x0, x1}
    private static int photoState;              // 0 bilinmiyor, 1 hazır, -1 yok

    private static boolean photoReady() {
        if (photoState != 0) return photoState > 0;
        photoState = -1;
        try (InputStream in = TitleMenu.class.getResourceAsStream("/assets/denezoesp/title_hair.txt")) {
            if (in == null) return false;
            if (Minecraft.getInstance().getResourceManager().getResource(GIRL).isEmpty()) return false;
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            List<int[]> list = new ArrayList<>();
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') continue;
                String[] t = line.split(" ");
                if (t[0].equals("T")) {
                    phW = Integer.parseInt(t[1]); phH = Integer.parseInt(t[2]); phStrip = Integer.parseInt(t[3]);
                } else if (t[0].equals("S")) {
                    list.add(new int[]{Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4])});
                }
            }
            strips = list;
            photoState = 1;
        } catch (Exception e) {
            photoState = -1;
        }
        return photoState > 0;
    }

    private void renderPhoto(GuiGraphics g, int sw, int sh, int mouseX, int mouseY) {
        float sc = Math.max(sw / (float) phW, sh / (float) phH) * 1.02f;
        float px = -(mouseX / (float) sw) * 8f, py = -((mouseY - sh / 2f) / sh) * 6f;
        float fx = sw - phW * sc + px, fy = (sh - phH * sc) / 2f + py;
        g.blit(RenderPipelines.GUI_TEXTURED, GIRL, Math.round(fx), Math.round(fy),
                0f, 0f, Math.round(phW * sc), Math.round(phH * sc), phW, phH, phW, phH);
        float k = EspConfig.titleWave / 100f;
        if (k <= 0f) return;
        for (int[] s : strips) {
            int row = s[1], x0 = s[2], x1 = s[3];
            float ty = row * phStrip;
            float wgt = Math.max(0.04f, Math.min(1f, (ty - 120f) / 520f));
            float amp = (s[0] == 0 ? 22f : 9f) * wgt * k;
            float dx = (float) (Math.sin(sec * 1.7 + ty * 0.0052 + x0 * 0.0016) * amp
                    + Math.sin(sec * 0.8 + ty * 0.003) * amp * 0.45);
            int dxs = Math.round(fx + (x0 + dx) * sc);
            int dy0 = Math.round(fy + ty * sc), dy1 = Math.round(fy + (ty + phStrip) * sc);
            int dw = Math.max(1, Math.round((x1 - x0) * sc));
            if (dy1 <= dy0) continue;
            g.blit(RenderPipelines.GUI_TEXTURED, HAIR, dxs, dy0, (float) x0, ty, dw, dy1 - dy0, x1 - x0, phStrip, phW, phH);
        }
    }

    // ------------------------------------------------------------ kendi resmin (menü arka planı olarak bırakılan)

    private static Art custom;
    private static long customStamp = -1, lastCheck;

    private static Art custom() {
        long now = System.nanoTime();
        if (now - lastCheck < 1_000_000_000L && customStamp != -1) return custom;
        lastCheck = now;
        try {
            Path f = SkyImage.dir().resolve("menu_bg.png");
            long m = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
            if (m != customStamp) {
                customStamp = m;
                custom = m == 0 ? null : buildCustom(f);
            }
        } catch (Exception e) {
            custom = null;
        }
        return custom;
    }

    /** Resmi 16:9 hücrelere indirir, renkleri sadeleştirir, satır ve dikey birleştirme ile az dikdörtgene çevirir. */
    private static Art buildCustom(Path f) throws Exception {
        BufferedImage src = ImageIO.read(f.toFile());
        if (src == null) return null;
        for (int cw : new int[]{192, 128, 96}) {
            int ch = cw * 9 / 16;
            Art a = new Art();
            a.builtin = false;
            a.w = cw;
            a.h = ch;
            int sw = src.getWidth(), sh = src.getHeight();
            float want = 16f / 9f;
            int cropW = sw, cropH = sh, cx = 0, cy = 0;
            if (sw / (float) sh > want) { cropW = Math.round(sh * want); cx = (sw - cropW) / 2; }
            else { cropH = Math.round(sw / want); cy = (sh - cropH) / 2; }
            int[] key = new int[cw * ch];
            Map<Integer, Integer> count = new HashMap<>();
            for (int y = 0; y < ch; y++) {
                for (int x = 0; x < cw; x++) {
                    int x0 = cx + x * cropW / cw, x1 = Math.max(x0 + 1, cx + (x + 1) * cropW / cw);
                    int y0 = cy + y * cropH / ch, y1 = Math.max(y0 + 1, cy + (y + 1) * cropH / ch);
                    long r = 0, g = 0, b = 0;
                    int n = 0, stepX = Math.max(1, (x1 - x0) / 4), stepY = Math.max(1, (y1 - y0) / 4);
                    for (int yy = y0; yy < y1 && yy < sh; yy += stepY) {
                        for (int xx = x0; xx < x1 && xx < sw; xx += stepX) {
                            int p = src.getRGB(xx, yy);
                            r += (p >> 16) & 0xFF; g += (p >> 8) & 0xFF; b += p & 0xFF; n++;
                        }
                    }
                    n = Math.max(1, n);
                    int k = (int) ((r / n) >> 4) << 8 | (int) ((g / n) >> 4) << 4 | (int) ((b / n) >> 4);
                    key[y * cw + x] = k;
                    count.merge(k, 1, Integer::sum);
                }
            }
            int bg = 0, best = -1;
            for (var e : count.entrySet()) if (e.getValue() > best) { best = e.getValue(); bg = e.getKey(); }
            for (int k : count.keySet()) a.pal[k] = 0xFF000000 | ((k >> 8) & 15) * 17 << 16 | ((k >> 4) & 15) * 17 << 8 | (k & 15) * 17;
            a.bgColor = a.pal[bg];
            Map<Long, Integer> open = new HashMap<>();
            for (int y = 0; y <= ch; y++) {
                Map<Long, Boolean> cur = new HashMap<>();
                if (y < ch) {
                    int x = 0;
                    while (x < cw) {
                        int k = key[y * cw + x], x0 = x;
                        while (x < cw && key[y * cw + x] == k) x++;
                        if (k == bg) continue;
                        cur.put(((long) x0 << 40) | ((long) (x - x0) << 20) | k, true);
                        int lum = (((k >> 8) & 15) * 30 + ((k >> 4) & 15) * 59 + (k & 15) * 11) / 100;
                        if (lum < 5) a.hair.add(new int[]{y, x0, x - x0, k});
                    }
                }
                for (var it = open.entrySet().iterator(); it.hasNext(); ) {
                    var e = it.next();
                    if (!cur.containsKey(e.getKey())) {
                        long kk = e.getKey();
                        a.fg.add(new int[]{(int) (kk >> 40), e.getValue(), (int) ((kk >> 20) & 0xFFFFF), y - e.getValue(), (int) (kk & 0xFFFFF)});
                        it.remove();
                    }
                }
                for (long kk : cur.keySet()) open.putIfAbsent(kk, y);
            }
            if (a.fg.size() + a.hair.size() < 9000 || cw == 96) return a;
        }
        return null;
    }

    // ------------------------------------------------------------ ana ekranı değiştirme

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (Mod.TITLEMENU.on && screen.getClass() == TitleScreen.class) {
                client.execute(() -> {
                    if (client.screen == screen) client.setScreen(new TitleMenu());
                });
            }
        });
    }

    // ------------------------------------------------------------ ekran

    private record Btn(String label, int x, int y, int w, int h, Runnable run) {}

    private final List<Btn> btns = new ArrayList<>();
    private final float[] hov = new float[8];
    private final long openTime = System.currentTimeMillis();
    private float ox, oy, scale;

    public TitleMenu() {
        super(Component.literal("Denezo Client"));
    }

    @Override
    protected boolean dropIsMenuBg() { return true; }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        resetControls();
        btns.clear();
        Minecraft mc = Minecraft.getInstance();
        int bw = Math.max(170, Math.min(240, (int) (this.width * 0.27)));
        int bh = 26, gap = 6;
        int x = Math.max(20, (int) (this.width * 0.06));
        int y = (int) (this.height * 0.42);
        String[] names = {"Tek Oyunculu", "Çok Oyunculu", "Denezo Menüsü", "Ayarlar", "Oyundan Çık"};
        Runnable[] acts = {
                () -> mc.setScreen(new SelectWorldScreen(this)),
                () -> mc.setScreen(new JoinMultiplayerScreen(this)),
                () -> mc.setScreen(new EspScreen()),
                () -> mc.setScreen(new OptionsScreen(this, mc.options)),
                mc::stop,
        };
        int half = (bw - gap) / 2;
        for (int i = 0; i < names.length; i++) {
            Btn b;
            if (i < 3) b = new Btn(names[i], x, y + i * (bh + gap), bw, bh, acts[i]);
            else b = new Btn(names[i], x + (i - 3) * (half + gap), y + 3 * (bh + gap), i == 3 ? half : bw - half - gap, bh, acts[i]);
            btns.add(b);
            hit(b.x(), b.y(), b.w(), b.h(), b.run());
        }
    }

    // ------------------------------------------------------------ çizim

    private void box(GuiGraphics g, float x, float y, float w, float h, int color) {
        int x0 = (int) Math.floor(ox + x * scale), x1 = (int) Math.floor(ox + (x + w) * scale);
        int y0 = (int) Math.floor(oy + y * scale), y1 = (int) Math.floor(oy + (y + h) * scale);
        if (x1 > x0 && y1 > y0) g.fill(x0, y0, x1, y1, color);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int sw = this.width, sh = this.height;

        boolean photo = EspConfig.titleArt == 0 && photoReady();
        if (photo) {
            g.fill(0, 0, sw, sh, 0xFFB9A8DC);
            renderPhoto(g, sw, sh, mouseX, mouseY);
        } else {
            Art a = EspConfig.titleArt == 1 ? custom() : art();
            if (a != null && !a.builtin) g.fill(0, 0, sw, sh, a.bgColor);
            else g.fillGradient(0, 0, sw, sh, 0xFFA79AE4, 0xFF8A7DD2);
            if (a != null) {
                scale = Math.max(sw / (float) a.w, sh / (float) a.h);
                float px = -((mouseX - sw / 2f) / sw) * 7f, py = -((mouseY - sh / 2f) / sh) * 4f;
                ox = sw - a.w * scale + px;
                oy = (sh - a.h * scale) / 2f + py;
                for (int[] r : a.bg) box(g, r[0], r[1], r[2], r[3], a.pal[r[4]]);
                float k = EspConfig.titleWave / 100f;
                if (k > 0f) {
                    for (int[] r : a.hair) {
                        float yy = r[0] * 216f / a.h, xx = r[1] * 384f / a.w;
                        float wgt = Math.max(0f, Math.min(1f, (yy - 36) / 110f));
                        float dx = (float) (Math.sin(sec * 1.8 + yy * 0.065 + xx * 0.015) * 2.6
                                + Math.sin(sec * 0.7 + yy * 0.03) * 1.2) * wgt * k * a.w / 384f;
                        box(g, r[1] + dx, r[0], r[2] + Math.abs(dx) * 0.5f, 1, a.pal[r[3]]);
                    }
                }
                for (int[] r : a.fg) box(g, r[0], r[1], r[2], r[3], a.pal[r[4]]);
                if (a.builtin) blink(g, a);
            } else {
                Theme.backdrop(g, 0, 0, sw, sh, sec);
            }
            // sol tarafı okunur yapan yumuşak karartma (sadece çizim / kendi resim modunda)
            for (int i = 0; i < 6; i++) {
                int wBand = (int) (sw * (0.62 - i * 0.07));
                g.fill(0, 0, wBand, sh, ((10 + i * 2) << 24) | 0x1A0F3A);
            }
        }
        if (EspConfig.titleParticles) petals(g, sw, sh);
        drawUi(g, mouseX, mouseY);
    }

    private void blink(GuiGraphics g, Art a) {
        if (!EspConfig.titleBlink) return;
        double t = sec % 4.6;
        if (t > 0.16) return;
        int skin = a.pal[2], line = a.pal[11];
        box(g, 238, 93, 20, 19, skin);
        box(g, 240, 104, 16, 1.6f, line);
        box(g, 274, 95, 20, 19, skin);
        box(g, 276, 106, 16, 1.6f, line);
    }

    private void petals(GuiGraphics g, int sw, int sh) {
        for (int i = 0; i < 34; i++) {
            double fall = (sec * (12 + (i % 5) * 5) + i * 53) % (sh + 24);
            double x = ((i * 83) % sw) + Math.sin(sec * 1.1 + i) * 16 - fall * 0.18;
            x = ((x % sw) + sw) % sw;
            int sz = (i % 3 == 0) ? 3 : 2;
            int col = (i % 2 == 0) ? 0xB0FFB7D5 : 0x90FFFFFF;
            g.fill((int) x, (int) fall - 12, (int) x + sz, (int) fall - 12 + sz, col);
        }
    }

    private void drawUi(GuiGraphics g, int mouseX, int mouseY) {
        int x = Math.max(20, (int) (this.width * 0.07));
        long since = System.currentTimeMillis() - openTime;
        float intro = Math.min(1f, since / 700f);

        // başlık: harfler hafifçe sallanır
        String title = "DENEZO";
        float ts = 4f;
        int ty = (int) (this.height * 0.14);
        g.pose().pushMatrix();
        g.pose().translate(x, ty);
        g.pose().scale(ts, ts);
        int cx = 0;
        for (int i = 0; i < title.length(); i++) {
            String ch = String.valueOf(title.charAt(i));
            int bob = (int) Math.round(Math.sin(sec * 2.2 + i * 0.8) * 0.8);
            g.drawString(this.font, ch, cx + 1, bob + 1, 0xFF1A0F3A, false);
            g.drawString(this.font, ch, cx, bob, 0xFFFFFFFF, false);
            cx += this.font.width(ch) + 1;
        }
        g.pose().popMatrix();
        String sub = "C  L  I  E  N  T";
        g.drawString(this.font, sub, x + 2, ty + 40, 0xFFE9E2FF, true);
        int sx = x + 2 + this.font.width(sub) + 8;
        g.fill(sx, ty + 44, sx + 36, ty + 45, 0xAAFFFFFF);

        // butonlar
        for (int i = 0; i < btns.size(); i++) {
            Btn b = btns.get(i);
            boolean over = mouseX >= b.x() && mouseX < b.x() + b.w() && mouseY >= b.y() && mouseY < b.y() + b.h();
            hov[i] += ((over ? 1f : 0f) - hov[i]) * Math.min(1f, dt * 14f);
            float e = Math.max(0f, Math.min(1f, (since - i * 70L) / 400f));
            int off = (int) ((1f - e) * -26);
            int bx = b.x() + off, by = b.y();
            int alpha = (int) (e * (86 + 70 * hov[i]));
            Theme.rr(g, bx, by, b.w(), b.h(), 6, (alpha << 24) | Theme.mix(0x7A7A8C, 0xB8B0D8, hov[i]) & 0xFFFFFF);
            g.fill(bx + 6, by + 1, bx + b.w() - 6, by + 2, (int) (e * (60 + 80 * hov[i])) << 24 | 0xFFFFFF);
            int tc = Theme.mix(0xFFEDEAF8, 0xFFFFFFFF, hov[i]);
            int tw = this.font.width(b.label());
            g.drawString(this.font, b.label(), bx + (b.w() - tw) / 2, by + (b.h() - 8) / 2, (int) (e * 255) << 24 | (tc & 0xFFFFFF), true);
        }

        String user = Minecraft.getInstance().getUser().getName();
        g.drawString(this.font, "Denezo Client  ·  BETA 4 v0.4.13  ·  Minecraft 1.21.11  ·  " + user, 8, this.height - 12, 0xCCFFFFFF, true);
        g.drawCenteredString(this.font, "Bu mod Denezo tarafından yapılmıştır. Sahiplenemezsiniz.", this.width / 2, this.height - 24, 0x99FFFFFF);
        if (!dropStatus.isEmpty()) g.drawString(this.font, dropStatus, 8, this.height - 36, 0xFFFFFFFF, true);
    }
}
