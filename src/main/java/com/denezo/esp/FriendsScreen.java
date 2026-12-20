package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Arkadaşlar, Parti (sesli), Refleks mini oyunu ve bağlantı ayarları.
 * Sadece DenezoEsp kullananlar aynı aktarım sunucusunda buluşur.
 */
public final class FriendsScreen extends BaseScreen {
    private static final String[] TABS = {"Arkadaşlar", "Parti", "Oyun", "Ayarlar"};
    private static final int LEFT = 100;

    // ekran kapanıp açılınca kalsın
    private static int tab;
    private static String selected = "";
    private static String draftAdd = "", draftDm = "", draftParty = "", draftUrl = null;
    private static int listOff;
    private static int myMs = -1;

    private final Screen parent;
    private int px, py, pw, ph, rx, rw, cy;
    private int seenVersion = -1;
    private long openTime = System.currentTimeMillis();
    private long tabTime = openTime;
    private EditBox addBox, dmBox, partyBox, urlBox;
    private int focusBox;

    public FriendsScreen(Screen parent) {
        super(Component.literal("Arkadaşlar"));
        this.parent = parent;
    }

    @Override
    protected boolean drawsOwnOverlays() { return true; }

    @Override
    protected boolean dropIsMenuBg() { return false; }

    @Override
    public void onClose() {
        EspConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    // ------------------------------------------------------------ kurulum

    @Override
    protected void init() {
        pw = Math.min(this.width - 16, 500);
        ph = Math.min(this.height - 28, 282);
        px = (this.width - pw) / 2;
        py = (this.height - ph - 14) / 2;
        rx = px + LEFT + 10;
        rw = pw - LEFT - 20;
        cy = py + 44;
        seenVersion = Net.version;
        addBox = dmBox = partyBox = urlBox = null;

        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            hit(px + 6, py + 40 + i * 26, LEFT - 12, 25, () -> switchTab(idx));
        }
        addAction(px + 8, py + ph - 26, LEFT - 16, "Geri", this::onClose);

        switch (tab) {
            case 0 -> buildFriends();
            case 1 -> buildParty();
            case 2 -> buildGame();
            default -> buildSettings();
        }

        EditBox f = focusBox == 1 ? addBox : focusBox == 2 ? dmBox : focusBox == 3 ? partyBox : focusBox == 4 ? urlBox : null;
        if (f != null) {
            setFocused(f);
            f.setFocused(true);
        }
        focusBox = 0;
    }

    private void switchTab(int t) {
        tab = t;
        tabTime = System.currentTimeMillis();
        rebuildWidgets();
    }

    private void rememberFocus() {
        focusBox = addBox != null && addBox.isFocused() ? 1 : dmBox != null && dmBox.isFocused() ? 2
                : partyBox != null && partyBox.isFocused() ? 3 : urlBox != null && urlBox.isFocused() ? 4 : 0;
    }

    @Override
    public void tick() {
        if (Net.version != seenVersion) {
            rememberFocus();
            rebuildWidgets();
        }
    }

    private EditBox box(int x, int y, int w, String hint, String value, int max, java.util.function.Consumer<String> on) {
        EditBox b = new EditBox(this.font, x, y, w, 20, Component.literal(hint));
        b.setMaxLength(max);
        b.setHint(Component.literal(hint));
        b.setValue(value);
        b.setResponder(on);
        addRenderableWidget(b);
        return b;
    }

    // ------------------------------------------------------------ Arkadaşlar sekmesi

    private static final int LIST_W = 150;

    private List<String> listKeys() {
        List<String> k = new ArrayList<>();
        for (String r : Net.requests) k.add("R:" + r);
        for (Net.Friend f : Net.friends) k.add("F:" + f.name);
        return k;
    }

    private int listRows() {
        return Math.max(3, (py + ph - 40 - (cy + 26)) / 20);
    }

    private void buildFriends() {
        addBox = box(rx, cy, LIST_W - 46, "arkadaş adı", draftAdd, 16, s -> draftAdd = s);
        addAction(rx + LIST_W - 42, cy, 42, "Ekle", () -> {
            String n = draftAdd.trim();
            if (!n.isEmpty()) { Net.addFriend(n); draftAdd = ""; rebuildWidgets(); }
        });

        List<String> keys = listKeys();
        int rows = listRows();
        listOff = Math.max(0, Math.min(listOff, Math.max(0, keys.size() - rows)));
        int y0 = cy + 26;
        for (int i = 0; i < rows && listOff + i < keys.size(); i++) {
            String k = keys.get(listOff + i);
            String name = k.substring(2);
            int y = y0 + i * 20;
            if (k.startsWith("R:")) {
                addAction(rx + LIST_W - 40, y, 18, "+", () -> Net.accept(name));
                addAction(rx + LIST_W - 20, y, 18, "x", () -> Net.decline(name));
            } else {
                hit(rx, y, LIST_W, 19, () -> {
                    selected = name;
                    for (Net.Friend f : Net.friends) if (f.name.equalsIgnoreCase(name)) f.unread = 0;
                    rebuildWidgets();
                });
            }
        }
        int by = py + ph - 32;
        addAction(rx, by, 72, "Yukarı", () -> { listOff = Math.max(0, listOff - 1); rebuildWidgets(); });
        addAction(rx + 76, by, 72, "Aşağı", () -> { listOff++; rebuildWidgets(); });

        int cx = rx + LIST_W + 8, cw = rw - LIST_W - 8;
        if (!selected.isEmpty()) {
            final String sel = selected;
            addAction(cx + cw - 110, cy, 56, "Davet", () -> {
                if (Net.partyId == 0) Net.createParty();
                Net.invite(sel);
            });
            addAction(cx + cw - 50, cy, 50, "Sil", () -> {
                Net.removeFriend(sel);
                selected = "";
                rebuildWidgets();
            });
            dmBox = box(cx, py + ph - 32, cw - 54, "mesaj yaz", draftDm, 200, s -> draftDm = s);
            addAction(cx + cw - 50, py + ph - 32, 50, "Gönder", () -> {
                String t = draftDm.trim();
                if (!t.isEmpty()) { Net.dm(sel, t); draftDm = ""; rebuildWidgets(); }
            });
        }
    }

    // ------------------------------------------------------------ Parti sekmesi

    private boolean inParty() { return Net.partyId != 0 && Net.connected; }

    private boolean iAmHost() { return Net.partyHost.equalsIgnoreCase(Net.myName); }

    private void buildParty() {
        int lw = 170;
        if (!inParty()) {
            addAction(rx, cy + 6, 130, "Parti oluştur", () -> {
                if (!Net.connected) { Hud.pushNote("Önce bağlan (Ayarlar sekmesi)", false); return; }
                Net.createParty();
            });
            if (!Net.inviteFrom.isEmpty()) {
                final int pid = Net.invitePid;
                addAction(rx, cy + 62, 130, "Daveti kabul et", () -> { Net.joinParty(pid); });
            }
            return;
        }
        int memberRows = Math.max(1, Net.partyMembers.size());
        int y = cy + 16;
        if (iAmHost()) {
            for (int i = 0; i < Net.partyMembers.size(); i++) {
                Net.Member m = Net.partyMembers.get(i);
                if (m.name().equalsIgnoreCase(Net.myName)) continue;
                final String n = m.name();
                addAction(rx + lw - 34, y + i * 14 - 3, 30, "At", () -> Net.kick(n));
            }
        }
        int by = y + memberRows * 14 + 6;
        addToggle(rx, by, lw, "Mikrofon", () -> Mod.VOICE.on, () -> { Mod.VOICE.toggle(); EspConfig.save(); });
        addAction(rx, by + 24, lw / 2 - 2, "Ayrıl", () -> Net.leaveParty());
        addAction(rx + lw / 2 + 2, by + 24, lw / 2 - 2, "Konum yolla", () -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            Net.partyMsg("Konumum: " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ()
                    + " (" + Waypoints.dimension() + ")");
        });

        int cx = rx + lw + 8, cw = rw - lw - 8;
        partyBox = box(cx, py + ph - 32, cw - 54, "parti mesajı", draftParty, 200, s -> draftParty = s);
        addAction(cx + cw - 50, py + ph - 32, 50, "Gönder", () -> {
            String t = draftParty.trim();
            if (!t.isEmpty()) { Net.partyMsg(t); draftParty = ""; rebuildWidgets(); }
        });
    }

    // ------------------------------------------------------------ Oyun sekmesi (Refleks Yarışı)

    private void buildGame() {
        if (!inParty()) return;
        int w = 80;
        if (iAmHost()) {
            addAction(rx, cy + 30, w, "Başlat", () -> Net.startGame());
            addAction(rx + w + 6, cy + 30, w, "Durdur", () -> Net.stopGame());
        }
        hit(rx, cy + 56, rw, 64, () -> {
            Net.Game g = Net.game;
            if (g.clicked) return;
            if ("go".equals(g.phase)) myMs = (int) ((System.nanoTime() - g.goNano) / 1_000_000L);
            if ("wait".equals(g.phase) || "go".equals(g.phase)) Net.gameClick();
        });
    }

    // ------------------------------------------------------------ Ayarlar sekmesi

    private void buildSettings() {
        if (draftUrl == null) draftUrl = EspConfig.serverUrl;
        urlBox = box(rx, cy + 12, rw - 62, "ws://adres:8080  veya  wss://...", draftUrl, 120, s -> draftUrl = s);
        addAction(rx + rw - 58, cy + 12, 58, "Kaydet", () -> {
            EspConfig.serverUrl = draftUrl.trim();
            EspConfig.save();
            if (Net.isWanted()) Net.stop();   // yeni adresle yeniden bağlanır
            rebuildWidgets();
        });

        int gap = 8, colW = (rw - gap) / 2, x1 = rx, x2 = rx + colW + gap, y = cy + 42;
        addToggle(x1, y, colW, "Arkadaşlık (bağlan)", () -> Mod.FRIENDS.on, () -> { Mod.FRIENDS.toggle(); EspConfig.save(); });
        addToggle(x1, y + 24, colW, "Sesli parti", () -> Mod.VOICE.on, () -> { Mod.VOICE.toggle(); EspConfig.save(); });
        addToggle(x1, y + 48, colW, "Nametag simgesi", () -> Mod.NAMETAG.on, () -> { Mod.NAMETAG.toggle(); EspConfig.save(); });
        addToggle(x1, y + 72, colW, "DM bildirimi", () -> EspConfig.notifyDm, () -> EspConfig.notifyDm = !EspConfig.notifyDm);

        addChoice(x2, y, colW, "Mikrofon", () -> EspConfig.voiceMode == 0 ? "Bas-konuş" : "Açık",
                d -> { EspConfig.voiceMode = Math.floorMod(EspConfig.voiceMode + d, 2); Voice.mode = EspConfig.voiceMode; });
        addSlider(x2, y + 24, colW, "Ses", () -> EspConfig.voiceVol, v -> { EspConfig.voiceVol = v; Voice.volume = v; },
                0, 200, 10, v -> "%" + v, false);
        addSlider(x2, y + 54, colW, "Eşik", () -> EspConfig.voiceGate, v -> { EspConfig.voiceGate = v; Voice.gate = v; },
                200, 4000, 100, v -> Integer.toString(v), false);
        addToggle(x2, y + 84, colW, "Çevrimiçi bildirimi", () -> EspConfig.notifyPresence,
                () -> EspConfig.notifyPresence = !EspConfig.notifyPresence);
    }

    // ------------------------------------------------------------ çizim

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        int acc = Theme.accent(sec);
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.alpha(acc, 0.85f));
        g.fill(px, py, px + pw, py + ph, 0xFF000000 | (Theme.panel() & 0xFFFFFF));
        g.enableScissor(px, py, px + pw, py + ph);
        if (EspConfig.menuBgOn && MenuBg.has()) MenuBg.draw(g, px, py, pw, ph);
        else Theme.backdrop(g, px, py, pw, ph, sec);
        g.fill(px, py, px + LEFT, py + ph, Theme.side());
        g.fill(px + LEFT, py, px + LEFT + 1, py + ph, Theme.alpha(acc, 0.6f));
        g.disableScissor();

        g.drawString(this.font, Component.literal("ARKADAŞLIK").withStyle(ChatFormatting.BOLD), px + 10, py + 9, Theme.text());
        int dot = Net.connected ? 0xFF55FF55 : Net.isWanted() ? 0xFFFFD040 : 0xFF666677;
        g.fill(px + 10, py + 24, px + 16, py + 30, dot);
        g.drawString(this.font, Net.connected ? "bağlı" : Net.isWanted() ? "bağlanıyor" : "kapalı", px + 21, py + 23, Theme.dim());

        long now = System.currentTimeMillis();
        for (int i = 0; i < TABS.length; i++) {
            int y = py + 40 + i * 26;
            boolean sel = i == tab;
            boolean over = mx >= px + 6 && mx < px + LEFT - 6 && my >= y && my < y + 25;
            if (sel) {
                g.fill(px + 6, y, px + LEFT - 6, y + 25, Theme.alpha(acc, 0.22f));
                g.fill(px + 6, y, px + 9, y + 25, acc);
            } else if (over) {
                g.fill(px + 6, y, px + LEFT - 6, y + 25, 0x22FFFFFF);
            }
            g.drawString(this.font, TABS[i], px + 16, y + 8, sel ? Theme.text() : Theme.dim());
            if (i == 0) {
                int unread = 0;
                for (Net.Friend f : Net.friends) unread += f.unread;
                unread += Net.requests.size();
                if (unread > 0) {
                    String s = Integer.toString(Math.min(99, unread));
                    int bw = this.font.width(s) + 6;
                    Theme.rr(g, px + LEFT - 12 - bw, y + 7, bw, 11, 4, 0xFFE04848);
                    g.drawString(this.font, s, px + LEFT - 9 - bw, y + 9, 0xFFFFFFFF, false);
                }
            }
            if (i == 1 && !Net.inviteFrom.isEmpty()) g.fill(px + LEFT - 16, y + 10, px + LEFT - 10, y + 16, 0xFFFFD040);
        }

        g.drawString(this.font, Component.literal(TABS[tab]).withStyle(ChatFormatting.BOLD), rx, py + 10, Theme.text());
        String sub = Net.connected ? Net.myName : Net.status;
        g.drawString(this.font, sub, rx, py + 22, Theme.dim());
        g.fill(rx, py + 35, rx + rw, py + 36, Theme.alpha(acc, 0.35f));

        // sekme değişince hafif perde
        long el = now - tabTime;
        if (el < 200) g.fill(rx, py + 37, px + pw, py + ph, Theme.alpha(0xFF000000, 0.5f * (1f - el / 200f)));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        try {
            switch (tab) {
                case 0 -> drawFriends(g);
                case 1 -> drawParty(g);
                case 2 -> drawGame(g);
                default -> drawSettings(g);
            }
        } catch (RuntimeException e) {
            g.drawString(this.font, "Hata: " + e.getClass().getSimpleName(), rx, cy + 20, 0xFFFF5555);
        }
        g.drawCenteredString(this.font, "Bu mod Denezo tarafından yapılmıştır. Sahiplenemezsiniz.",
                this.width / 2, py + ph + 6, Theme.accent(sec));
        long el = System.currentTimeMillis() - openTime;
        if (el < 300) {
            float k = el / 300f;
            g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.alpha(0xFF000000, (1f - k) * (1f - k)));
        }
        drawOverlays(g);
    }

    private void drawChat(GuiGraphics g, int x, int y, int w, int h, String key) {
        g.fill(x, y, x + w, y + h, 0x70000000);
        List<String> lines = Net.chats.getOrDefault(key, List.of());
        int maxRows = Math.max(1, (h - 4) / 10);
        List<FormattedCharSequence> out = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0 && out.size() < maxRows; i--) {
            List<FormattedCharSequence> parts = this.font.split(Component.literal(lines.get(i)), w - 8);
            for (int k = parts.size() - 1; k >= 0; k--) out.add(parts.get(k));
        }
        int rows = Math.min(out.size(), maxRows);
        for (int i = 0; i < rows; i++) {
            g.drawString(this.font, out.get(i), x + 4, y + h - 12 - i * 10, 0xFFE8E8F0, false);
        }
        if (lines.isEmpty()) g.drawString(this.font, "Henüz mesaj yok.", x + 4, y + 4, Theme.dim2(), false);
    }

    private void drawFriends(GuiGraphics g) {
        int acc = Theme.accent(sec);
        List<String> keys = listKeys();
        int rows = listRows();
        int y0 = cy + 26;
        for (int i = 0; i < rows && listOff + i < keys.size(); i++) {
            String k = keys.get(listOff + i);
            String name = k.substring(2);
            int y = y0 + i * 20;
            boolean over = mx >= rx && mx < rx + LIST_W && my >= y && my < y + 19;
            boolean req = k.startsWith("R:");
            boolean sel = !req && name.equalsIgnoreCase(selected);
            g.fill(rx, y, rx + LIST_W, y + 19, sel ? Theme.alpha(acc, 0.28f) : over && !req ? 0x33FFFFFF : 0x40000000);
            if (req) {
                g.drawString(this.font, name, rx + 5, y + 6, 0xFFFFD040, false);
            } else {
                Net.Friend f = null;
                for (Net.Friend x : Net.friends) if (x.name.equalsIgnoreCase(name)) f = x;
                boolean on = f != null && f.online;
                g.fill(rx + 5, y + 7, rx + 11, y + 13, on ? 0xFF55FF55 : 0xFF555566);
                g.drawString(this.font, name, rx + 16, y + 6, on ? 0xFFFFFFFF : 0xFF9A9AAA, false);
                if (f != null && f.inParty) g.drawString(this.font, "P", rx + LIST_W - 24, y + 6, 0xFFB080FF, false);
                if (f != null && f.unread > 0) {
                    String s = Integer.toString(Math.min(99, f.unread));
                    int bw = this.font.width(s) + 6;
                    Theme.rr(g, rx + LIST_W - bw - 4, y + 4, bw, 11, 4, 0xFFE04848);
                    g.drawString(this.font, s, rx + LIST_W - bw - 1, y + 6, 0xFFFFFFFF, false);
                }
            }
        }
        if (keys.isEmpty()) {
            g.drawString(this.font, "Liste boş.", rx + 4, y0 + 4, Theme.dim2(), false);
            g.drawString(this.font, "Üstten ad yazıp Ekle'ye bas.", rx + 4, y0 + 16, Theme.dim2(), false);
        }

        int cx = rx + LIST_W + 8, cw = rw - LIST_W - 8;
        if (selected.isEmpty()) {
            g.drawString(this.font, "Soldan bir arkadaş seç.", cx, cy + 6, Theme.dim());
            g.drawString(this.font, "Sarı satırlar gelen istek: + kabul, x red.", cx, cy + 20, Theme.dim2());
            if (!Net.lastInfo.isEmpty()) g.drawString(this.font, Net.lastInfo, cx, cy + 40, Theme.dim());
            return;
        }
        Net.Friend f = null;
        for (Net.Friend x : Net.friends) if (x.name.equalsIgnoreCase(selected)) f = x;
        if (f != null) f.unread = 0;
        boolean on = f != null && f.online;
        g.fill(cx, cy + 6, cx + 6, cy + 12, on ? 0xFF55FF55 : 0xFF555566);
        g.drawString(this.font, selected + (on ? "" : "  (çevrimdışı)"), cx + 11, cy + 5, Theme.text(), false);
        drawChat(g, cx, cy + 26, cw, py + ph - 38 - (cy + 26), selected.toLowerCase());
    }

    private void drawParty(GuiGraphics g) {
        int acc = Theme.accent(sec);
        int lw = 170;
        if (!inParty()) {
            g.drawString(this.font, Net.connected ? "Bir partide değilsin." : "Önce bağlan (Ayarlar sekmesi).", rx, cy - 4, Theme.dim());
            if (!Net.inviteFrom.isEmpty()) {
                g.drawString(this.font, Net.inviteFrom + " seni partiye çağırıyor.", rx, cy + 46, 0xFFFFD040);
            } else {
                g.drawString(this.font, "Arkadaşlar sekmesinden 'Davet' ile arkadaşını çağır.", rx, cy + 40, Theme.dim2());
            }
            return;
        }
        g.drawString(this.font, "Üyeler (" + Net.partyMembers.size() + ")", rx, cy + 3, Theme.dim());
        int y = cy + 16;
        for (int i = 0; i < Net.partyMembers.size(); i++) {
            Net.Member m = Net.partyMembers.get(i);
            boolean me = m.name().equalsIgnoreCase(Net.myName);
            boolean talk = me ? Voice.transmitting : Voice.speaking(m.idx());
            int yy = y + i * 14;
            g.fill(rx, yy - 1, rx + 6, yy + 6, talk ? 0xFF55FF55 : 0xFF555566);
            if (talk) g.fill(rx - 1, yy - 2, rx + 7, yy + 7, Theme.alpha(0xFF55FF55, 0.3f + 0.2f * (float) Math.sin(sec * 12)));
            boolean host = m.name().equalsIgnoreCase(Net.partyHost);
            g.drawString(this.font, (host ? "* " : "") + m.name() + (me ? " (sen)" : ""), rx + 11, yy - 1,
                    host ? 0xFFFFD84A : 0xFFFFFFFF, false);
        }
        int by = y + Math.max(1, Net.partyMembers.size()) * 14 + 6;
        g.drawString(this.font, Voice.status, rx, by + 52, Voice.micReady ? Theme.dim() : 0xFFFF9A55, false);
        if (Voice.transmitting) g.drawString(this.font, "KONUŞUYORSUN", rx, by + 63, 0xFF55FF55, false);
        else if (Mod.VOICE.on && EspConfig.voiceMode == 0) g.drawString(this.font, "V tuşuna basılı tutarak konuş", rx, by + 63, Theme.dim2(), false);

        int cx = rx + lw + 8, cw = rw - lw - 8;
        drawChat(g, cx, cy + 6, cw, py + ph - 38 - (cy + 6), "#parti");
        g.fill(cx - 4, cy + 6, cx - 3, py + ph - 38, Theme.alpha(acc, 0.2f));
    }

    private void drawGame(GuiGraphics g) {
        if (!inParty()) {
            g.drawString(this.font, "Mini oyun için bir partide olmalısın.", rx, cy + 4, Theme.dim());
            g.drawString(this.font, "Parti sekmesinden parti kur, arkadaşlarını davet et.", rx, cy + 18, Theme.dim2());
            return;
        }
        Net.Game gm = Net.game;
        g.drawString(this.font, "REFLEKS YARIŞI", rx, cy + 4, Theme.text(), false);
        g.drawString(this.font, "Ekran yeşile dönünce herkesten hızlı tıkla. Erken basan puan alamaz. 5 tur.", rx, cy + 16, Theme.dim());
        if (!iAmHost()) g.drawString(this.font, "Oyunu partinin sahibi başlatır.", rx + 172, cy + 36, Theme.dim2(), false);

        int bx = rx, by = cy + 56, bw = rw, bh = 64;
        int col;
        String big, small = "";
        switch (gm.phase) {
            case "wait" -> { col = gm.early ? 0xFFB06020 : 0xFFA02828; big = gm.early ? "ERKEN BASTIN!" : "BEKLE..."; small = "Tur " + gm.round + " / " + gm.total; }
            case "go" -> {
                col = gm.clicked ? 0xFF2060B0 : 0xFF28A044;
                big = gm.clicked ? (myMs >= 0 ? myMs + " ms" : "GÖNDERİLDİ") : "TIKLA!";
                small = "Tur " + gm.round + " / " + gm.total;
            }
            case "result" -> { col = 0xFF303060; big = "Tur sonucu"; small = myMs >= 0 ? "Senin süren: " + myMs + " ms" : "Sonraki tur geliyor"; }
            case "end" -> { col = 0xFF705020; big = "Kazanan: " + String.join(", ", gm.winners); small = "Oyun bitti"; }
            default -> { col = 0xFF2A2A44; big = "Oyun bekleniyor"; small = iAmHost() ? "Başlat'a bas" : "Sahibin başlatması bekleniyor"; }
        }
        g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, Theme.alpha(0xFFFFFFFF, 0.25f));
        g.fill(bx, by, bx + bw, by + bh, col);
        boolean over = mx >= bx && mx < bx + bw && my >= by && my < by + bh;
        if (over && ("wait".equals(gm.phase) || "go".equals(gm.phase))) g.fill(bx, by, bx + bw, by + bh, 0x22FFFFFF);
        g.drawCenteredString(this.font, Component.literal(big).withStyle(ChatFormatting.BOLD), bx + bw / 2, by + bh / 2 - 8, 0xFFFFFFFF);
        g.drawCenteredString(this.font, small, bx + bw / 2, by + bh / 2 + 6, 0xFFE0E0F0);

        // puan tablosu
        java.util.List<java.util.Map.Entry<String, Integer>> sc = new ArrayList<>(gm.scores.entrySet());
        sc.sort((a, b) -> b.getValue() - a.getValue());
        int ty = by + bh + 8;
        g.drawString(this.font, "Puan", rx, ty, Theme.dim(), false);
        g.drawString(this.font, "Bu tur", rx + rw / 2, ty, Theme.dim(), false);
        int i = 0;
        for (var e : sc) {
            if (i >= 7) break;
            g.drawString(this.font, e.getKey() + "  " + e.getValue(), rx, ty + 12 + i * 11, 0xFFFFFFFF, false);
            i++;
        }
        i = 0;
        for (var e : gm.times.entrySet()) {
            if (i >= 7) break;
            int t = e.getValue();
            g.drawString(this.font, e.getKey() + "  " + (t < 0 ? "-" : t + " ms"), rx + rw / 2, ty + 12 + i * 11, 0xFFFFFFFF, false);
            i++;
        }
    }

    private void drawSettings(GuiGraphics g) {
        g.drawString(this.font, "Sunucu adresi", rx, cy + 1, Theme.dim(), false);
        int y = cy + 42 + 110;
        g.drawString(this.font, Net.status, rx, y, Net.connected ? 0xFF55FF55 : Theme.dim(), false);
        g.drawString(this.font, Voice.status, rx, y + 11, Theme.dim2(), false);
        g.drawString(this.font, "Gizlilik: sunucu Minecraft adını ve UUID'ni görür.", rx, y + 24, Theme.dim2(), false);
        g.drawString(this.font, "Ses kaydedilmez, sadece partideyken iletilir.", rx, y + 35, Theme.dim2(), false);
    }
}
