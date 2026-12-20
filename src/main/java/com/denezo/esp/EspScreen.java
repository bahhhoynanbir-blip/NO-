package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

/**
 * Sağ Shift menüsü (sıfırdan yeniden yazıldı).
 * Sol: logo + sekmeler (animasyonlu gösterge). Sağ: modül kartları (tıkla = aç/kapa, dişli = ayarlar) veya Ayarlar.
 * Üç tema (Eski / Athena / Yılbaşı) + kendi resmini arka plan yapma (resmi pencereye sürükle).
 */
public final class EspScreen extends BaseScreen {
    private static final String[] TABS = {"Tümü", "ESP", "Dünya", "Görüş", "HUD", "Diğer", "Optimize", "Ayarlar"};
    private static final int SETTINGS = 7;
    private static final int LEFT = 122, TAB_TOP = 78;

    private static int tab = 0;
    private static int page = 0;
    private static float tabY = -1f;
    private static final float[] HOV = new float[Mod.values().length];
    private static final float[] ONA = new float[Mod.values().length];
    /** Sekme yüksekliği: panel kısaysa sekmeler sıkışır, alttaki butonlara binmez. */
    private int tabH() { return Math.max(15, Math.min(21, (ph - TAB_TOP - 56) / TABS.length)); }

    private static final float[] TAB_HOV = new float[TABS.length];

    private record Card(Mod mod, int x, int y, int w, int h, int index) {}

    private final List<Card> cards = new ArrayList<>();
    private int px, py, pw, ph, rx, rw;
    private final long openTime = System.currentTimeMillis();
    private long changeTime = openTime;

    private final boolean cosmetic;

    public EspScreen() { this(false); }

    /** cosmetic = true: U tuşuyla açılan ayrı kozmetik modül listesi. */
    public EspScreen(boolean cosmetic) {
        super(Component.literal(cosmetic ? "DenezoEsp Kozmetik" : "DenezoEsp"));
        this.cosmetic = cosmetic;
    }

    @Override
    protected boolean drawsOwnOverlays() { return true; }

    @Override
    protected boolean dropIsMenuBg() {
        return true;
    }

    // ------------------------------------------------------------ kurulum

    @Override
    protected void init() {
        resetControls();
        cards.clear();
        pw = Math.min(this.width - 16, 500);
        ph = Math.min(this.height - 28, 282);
        px = (this.width - pw) / 2;
        py = (this.height - ph - 14) / 2;
        rx = px + LEFT + 10;
        rw = pw - LEFT - 20;

        if (cosmetic) { buildCosmeticLeft(); buildCards(); return; }
        buildLeft();
        buildThemeButton();
        if (tab == SETTINGS) buildSettings();
        else buildCards();
    }

    private void switchTab(int t) {
        tab = t;
        page = 0;
        changeTime = System.currentTimeMillis();
        rebuildWidgets();
    }

    private void buildLeft() {
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            hit(px + 6, py + TAB_TOP + i * tabH(), LEFT - 12, tabH() - 1, () -> switchTab(idx));
        }
        int x = px + 8, w = LEFT - 16, y = py + ph - 50;
        addAction(x, y, w, "Mod: " + (EspConfig.fpsMode ? "FPS Dostu" : "Tam Kapsam"), () -> {
            EspConfig.fpsMode = !EspConfig.fpsMode;
            Scanner.requestRescan();
            rebuildWidgets();
        });
        addAction(x, y + 24, w, "Tuş Atamaları", () -> {
            EspConfig.save();
            Minecraft.getInstance().setScreen(new KeyBindsScreen(this, Minecraft.getInstance().options));
        });
    }

    private void buildCosmeticLeft() {
        int x = px + 8, w = LEFT - 16, y = py + ph - 26;
        addAction(x, y, w, "Ana menü", () -> {
            EspConfig.save();
            Minecraft.getInstance().setScreen(new EspScreen());
        });
    }

    private List<Mod> visibleMods() {
        List<Mod> list = new ArrayList<>();
        for (Mod m : Mod.values()) {
            if (cosmetic) { if (m.cat == Mod.Cat.COSMETIC) list.add(m); continue; }
            if (m.cat == Mod.Cat.COSMETIC) continue; // kozmetikler U menüsünde
            if (tab == 0 || (tab == 1 && m.cat == Mod.Cat.ESP) || (tab == 2 && m.cat == Mod.Cat.WORLD)
                    || (tab == 3 && m.cat == Mod.Cat.VIEW) || (tab == 4 && m.cat == Mod.Cat.HUD)
                    || (tab == 5 && m.cat == Mod.Cat.MISC) || (tab == 6 && m.cat == Mod.Cat.OPT)) {
                list.add(m);
            }
        }
        return list;
    }

    private void buildCards() {
        List<Mod> mods = visibleMods();
        int gap = 6, cols = rw >= 340 ? 3 : 2;
        int cw = (rw - gap * (cols - 1)) / cols, ch = 46;
        int top = py + 44;
        int rows = Math.max(1, (ph - 44 - 30) / (ch + gap));
        int perPage = rows * cols;
        int pages = Math.max(1, (mods.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);

        for (int i = 0; i < perPage; i++) {
            int idx = page * perPage + i;
            if (idx >= mods.size()) break;
            Mod m = mods.get(idx);
            int cx = rx + (i % cols) * (cw + gap);
            int cy = top + (i / cols) * (ch + gap);
            cards.add(new Card(m, cx, cy, cw, ch, i));
            // önce dişli (öncelik), sonra kartın tamamı
            hit(cx + cw - 22, cy + 2, 20, 18, () -> Minecraft.getInstance().setScreen(new ModSettingsScreen(m, this)));
            hit(cx, cy, cw, ch, () -> {
                m.toggle();
                EspConfig.save();
            });
        }

        if (pages > 1) {
            int by = py + ph - 26;
            addAction(rx + rw - 62, by, 28, "<", () -> {
                page = (page + pages - 1) % pages;
                changeTime = System.currentTimeMillis();
                rebuildWidgets();
            });
            addAction(rx + rw - 30, by, 28, ">", () -> {
                page = (page + 1) % pages;
                changeTime = System.currentTimeMillis();
                rebuildWidgets();
            });
        }
        if (!cosmetic && tab == 6) {
            addAction(rx + rw - 250, py + 8, 120, "Mod Bağlantıları",
                    () -> Minecraft.getInstance().setScreen(new ModLinksScreen(this)));
        }
        if (!cosmetic && tab == 4) {
            addAction(rx + rw - 250, py + 8, 120, "HUD Düzenleyici",
                    () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
        }
    }

    /** Başlıkta tema değiştirme butonu (her sekmede). */
    private void buildThemeButton() {
        addAction(rx + rw - 126 - 88, py + 8, 82, "Arkadaşlar", () ->
                Minecraft.getInstance().setScreen(new FriendsScreen(this)));
        addAction(rx + rw - 126, py + 8, 126, "Tema: " + Theme.NAMES[EspConfig.menuTheme], () -> {
            EspConfig.menuTheme = (EspConfig.menuTheme + 1) % Theme.count();
            changeTime = System.currentTimeMillis();
            rebuildWidgets();
        });
    }

    private void buildSettings() {
        int gap = 8, colW = (rw - gap) / 2;
        int x1 = rx, x2 = rx + colW + gap;
        int y = py + 44;

        // sol sütun
        addSlider(x1, y, colW, "Menzil", () -> EspConfig.radius, v -> EspConfig.radius = v,
                EspConfig.MIN_RADIUS, EspConfig.MAX_RADIUS, 1, v -> v + " chunk", true);
        y += 30;
        addChoice(x1, y, colW, "Tema", () -> Theme.NAMES[EspConfig.menuTheme], d -> {
            EspConfig.menuTheme = Math.floorMod(EspConfig.menuTheme + d, Theme.count());
            changeTime = System.currentTimeMillis();
        });
        y += 24;
        addToggle(x1, y, colW, "Resim arka plan", () -> EspConfig.menuBgOn, () -> EspConfig.menuBgOn = !EspConfig.menuBgOn);
        y += 24;
        addSlider(x1, y, colW, "Arka plan karartma", () -> EspConfig.menuBgDim, v -> EspConfig.menuBgDim = v,
                0, 90, 5, v -> "%" + v, false);
        y += 30;
        addAction(x1, y, colW, "Arka plan resmini sil", () -> dropStatus = MenuBg.remove());
        y += 24;
        addAction(x1, y, colW, "Sky resmini yeniden yükle", () -> {
            dropStatus = SkyImage.reload();
        });

        // sağ sütun: presetler
        int y2 = py + 44;
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            boolean has = !EspConfig.presets[i].isEmpty();
            addAction(x2, y2, colW - 56, "Preset " + (i + 1) + (has ? "  (kayıtlı)" : "  (boş)"), () -> {
                if (!EspConfig.presets[idx].isEmpty()) {
                    Mod.applyMask(EspConfig.presets[idx]);
                    Scanner.markDirty();
                    rebuildWidgets();
                }
            });
            addAction(x2 + colW - 52, y2, 52, "Kaydet", () -> {
                EspConfig.presets[idx] = Mod.mask();
                rebuildWidgets();
            });
            y2 += 24;
        }
        y2 += 8;
        addAction(x2, y2, colW, "Özel blok listesi (" + CustomBlocks.ids().size() + ")",
                () -> Minecraft.getInstance().setScreen(new BlockListScreen(this)));
        y2 += 24;
        addAction(x2, y2, colW, "Hafızayı temizle", Scanner::clearMemory);
        y2 += 24;
        addAction(x2, y2, colW, "Yeniden tara", Scanner::requestRescan);
        y2 += 24;
        addAction(x2, y2, colW, "HUD Düzenleyici", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
    }

    // ------------------------------------------------------------ çizim

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        int acc = Theme.accent(sec);

        // panel
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.alpha(acc, 0.85f));
        g.fill(px, py, px + pw, py + ph, 0xFF000000 | (Theme.panel() & 0xFFFFFF));
        g.enableScissor(px, py, px + pw, py + ph);
        if (EspConfig.menuBgOn && MenuBg.has()) MenuBg.draw(g, px, py, pw, ph);
        else Theme.backdrop(g, px, py, pw, ph, sec);
        g.fill(px, py, px + LEFT, py + ph, Theme.side());
        g.fill(px + LEFT, py, px + LEFT + 1, py + ph, Theme.alpha(acc, 0.6f));
        g.disableScissor();

        // üstte gezen ışık çizgisi
        int pos = (int) ((System.currentTimeMillis() / 5) % (pw + 80)) - 40;
        int s0 = px + Math.max(0, Math.min(pw, pos - 40)), s1 = px + Math.max(0, Math.min(pw, pos));
        if (s1 > s0) g.fill(s0, py - 1, s1, py + 1, 0xFFFFFFFF);

        drawLogo(g, acc);
        if (cosmetic) drawCosmeticTab(g, acc); else drawTabs(g, acc);

        // sağ başlık
        int on = 0;
        int total = 0;
        for (Mod m : Mod.values()) if (!cosmetic ? m.cat != Mod.Cat.COSMETIC : m.cat == Mod.Cat.COSMETIC) { total++; if (m.on) on++; }
        String title = cosmetic ? "Kozmetik" : tab == SETTINGS ? "Ayarlar" : tab == 0 ? "Tüm modüller" : TABS[tab];
        g.drawString(this.font, Component.literal(title).withStyle(ChatFormatting.BOLD), rx, py + 10, Theme.text());
        g.drawString(this.font, on + " / " + total + " açık", rx, py + 22, Theme.dim());
        g.fill(rx, py + 35, rx + rw, py + 36, Theme.alpha(acc, 0.35f));

        for (Card c : cards) drawCard(g, c, mouseX, mouseY, acc);
    }

    private void drawLogo(GuiGraphics g, int acc) {
        int cx = px + LEFT / 2;
        switch (EspConfig.menuTheme) {
            case 1 -> {
                Theme.logo(g, cx, py + 8, sec);
                String t = "D E N E Z O";
                g.drawString(this.font, t, cx - this.font.width(t) / 2, py + 44, 0xFFD8D8D8);
                int shimmer = (int) ((sec * 40) % (LEFT - 36));
                g.fill(px + 18, py + 57, px + LEFT - 18, py + 58, 0x40FFFFFF);
                g.fill(px + 18 + shimmer, py + 57, px + 18 + Math.min(shimmer + 24, LEFT - 36), py + 58, 0xFFFFFFFF);
                g.drawCenteredString(this.font, "BETA 4  v0.4.13", cx, py + 63, Theme.dim2());
            }
            case 2 -> {
                String title = "DENEZO";
                int tx = cx - (this.font.width(title) + title.length() * 2) / 2;
                for (int i = 0; i < title.length(); i++) {
                    String ch = String.valueOf(title.charAt(i));
                    int col = (i % 2 == 0) ? 0xFFFF4040 : 0xFF40E070;
                    int bob = (int) Math.round(Math.sin(sec * 3 + i * 0.7));
                    g.drawString(this.font, Component.literal(ch).withStyle(ChatFormatting.BOLD), tx, py + 14 + bob, col);
                    tx += this.font.width(ch) + 2;
                }
                Theme.tree(g, px + LEFT - 20, py + 54, sec);
                g.drawString(this.font, "BETA 4  v0.4.13", px + 10, py + 30, Theme.dim());
                g.drawString(this.font, "Mutlu yıllar!", px + 10, py + 42, 0xFFFFD040);
            }
            default -> {
                String title = "DENEZO";
                int tx = cx - (this.font.width(title) + title.length() * 2) / 2;
                for (int i = 0; i < title.length(); i++) {
                    String ch = String.valueOf(title.charAt(i));
                    int col = 0xFF000000 | Fx.hsv((float) (sec * 60 + i * 28), 0.65f, 1f);
                    int bob = (int) Math.round(Math.sin(sec * 3 + i * 0.7));
                    g.drawString(this.font, Component.literal(ch).withStyle(ChatFormatting.BOLD), tx, py + 14 + bob, col);
                    tx += this.font.width(ch) + 2;
                }
                g.drawCenteredString(this.font, "BETA 4  v0.4.13", cx, py + 30, Theme.dim());
            }
        }
    }

    private void drawCosmeticTab(GuiGraphics g, int acc) {
        Theme.rr(g, px + 6, py + TAB_TOP, LEFT - 12, 20, 4, Theme.alpha(acc, 0.16f));
        g.fill(px + 6, py + TAB_TOP + 3, px + 8, py + TAB_TOP + 17, acc);
        g.drawString(this.font, "Kozmetik", px + 16, py + TAB_TOP + 6, Theme.text());
        g.drawString(this.font, "Daha fazlası yakında", px + 10, py + TAB_TOP + 28, Theme.dim2());
    }

    private void drawTabs(GuiGraphics g, int acc) {
        float target = py + TAB_TOP + tab * tabH();
        if (tabY < 0) tabY = target;
        tabY += (target - tabY) * Math.min(1f, dt * 14f);
        Theme.rr(g, px + 6, (int) tabY, LEFT - 12, tabH() - 1, 4, Theme.alpha(acc, 0.16f));
        g.fill(px + 6, (int) tabY + 3, px + 8, (int) tabY + tabH() - 4, acc);

        for (int i = 0; i < TABS.length; i++) {
            int y = py + TAB_TOP + i * tabH();
            boolean over = mx >= px + 6 && mx < px + LEFT - 6 && my >= y && my < y + tabH() - 1;
            TAB_HOV[i] += ((over ? 1f : 0f) - TAB_HOV[i]) * Math.min(1f, dt * 14f);
            int col = Theme.mix(i == tab ? Theme.text() : Theme.dim(), Theme.text(), TAB_HOV[i]);
            g.drawString(this.font, TABS[i], px + 16 + (int) (3 * TAB_HOV[i]), y + 7, col);
            if (i > 0 && i < SETTINGS) {
                int total = 0, active = 0;
                for (Mod m : Mod.values()) {
                    if (m.cat.ordinal() == i - 1) {
                        total++;
                        if (m.on) active++;
                    }
                }
                String s = active + "/" + total;
                g.drawString(this.font, s, px + LEFT - 12 - this.font.width(s), y + 7, active > 0 ? Theme.accent2(sec) : Theme.dim2());
            }
        }
    }

    private void drawCard(GuiGraphics g, Card c, int mouseX, int mouseY, int acc) {
        Mod m = c.mod();
        int oi = m.ordinal();
        boolean over = mouseX >= c.x() && mouseX < c.x() + c.w() && mouseY >= c.y() && mouseY < c.y() + c.h();
        HOV[oi] += ((over ? 1f : 0f) - HOV[oi]) * Math.min(1f, dt * 14f);
        ONA[oi] += ((m.on ? 1f : 0f) - ONA[oi]) * Math.min(1f, dt * 12f);
        float hv = HOV[oi], on = ONA[oi];

        int lift = (int) (2 * hv);
        int y = c.y() - lift;
        int edge = Theme.mix(Theme.edge(), Theme.accent2(sec), Math.min(1f, on * 0.9f + hv * 0.35f));
        Theme.rr(g, c.x() - 1, y - 1, c.w() + 2, c.h() + 2, 6, edge);
        Theme.rr(g, c.x(), y, c.w(), c.h(), 5, Theme.mix(Theme.card(), Theme.cardHover(), hv));
        if (on > 0.02f) {
            g.fill(c.x() + 1, y + 6, c.x() + 3, y + c.h() - 6, Theme.alpha(Theme.accent2(sec), on));
        }
        g.drawString(this.font, m.label, c.x() + 9, y + 7, Theme.text());
        g.drawString(this.font, m.cat.label.toUpperCase(), c.x() + 9, y + 18, Theme.dim2());

        // aç/kapa şalteri
        int sx = c.x() + 9, sy = y + c.h() - 14;
        Theme.rr(g, sx, sy, 24, 10, 5, Theme.mix(0xFF2A2A30, Theme.accent2(sec), on));
        Theme.rr(g, sx + 2 + (int) (12 * on), sy + 2, 6, 6, 3, Theme.mix(0xFF8A8A90, 0xFF101010, on));
        g.drawString(this.font, m.on ? "AÇIK" : "KAPALI", sx + 30, sy + 1, m.on ? Theme.accent2(sec) : Theme.dim());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        long now = System.currentTimeMillis();

        for (Card c : cards) {
            // kartlar sırayla belirir
            long el = now - changeTime - c.index() * 40L;
            if (el < 260) {
                float k = Math.max(0f, el / 260f);
                g.fill(c.x() - 1, c.y() - 3, c.x() + c.w() + 1, c.y() + c.h() + 1, Theme.alpha(0xFF000000, 1f - k * k));
                continue;
            }
            boolean hover = mouseX >= c.x() + c.w() - 22 && mouseX < c.x() + c.w() - 2
                    && mouseY >= c.y() + 2 && mouseY < c.y() + 20;
            drawGear(g, c.x() + c.w() - 12, c.y() + 11 - (int) (2 * HOV[c.mod().ordinal()]),
                    hover ? now / 250.0 : 0.0, hover ? Theme.text() : Theme.dim());
        }

        if (!cosmetic && tab == SETTINGS) {
            int zy = py + ph - 54;
            drawDropZone(g, rx, zy, rw, 46, "Resmi buraya sürükle-bırak = menü arka planı",
                    "png / jpg. Sky resmi için: Görüş > Skybox ayarı.", MenuBg.has());
            String st = !dropStatus.isEmpty() ? dropStatus : MenuBg.status;
            if (!st.isEmpty()) g.drawString(this.font, st, rx, zy - 11, Theme.text());
        }

        // imza
        g.drawCenteredString(this.font, "Bu mod Denezo tarafından yapılmıştır. Sahiplenemezsiniz.",
                this.width / 2, py + ph + 6, Theme.accent(sec));

        // açılış animasyonu
        long el = now - openTime;
        if (el < 350) {
            float k = el / 350f;
            g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.alpha(0xFF000000, (1f - k) * (1f - k)));
        }
        drawOverlays(g);
    }

    /** Piksel dişli: 8 diş + gövde + delik. */
    static void drawGear(GuiGraphics g, int cx, int cy, double angle, int color) {
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, color);
        for (int k = 0; k < 8; k++) {
            double a = angle + k * Math.PI / 4;
            int tx = cx + (int) Math.round(Math.cos(a) * 5), ty = cy + (int) Math.round(Math.sin(a) * 5);
            g.fill(tx - 1, ty - 1, tx + 1, ty + 1, color);
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, Theme.card());
    }

    @Override
    public void onClose() {
        EspConfig.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
