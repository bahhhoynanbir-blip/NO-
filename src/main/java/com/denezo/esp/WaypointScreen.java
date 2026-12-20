package com.denezo.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Waypoint listesi: şu anki konumu kaydet, sil. */
public final class WaypointScreen extends BaseScreen {
    private static final int W = 320, PER = 6;
    private static int page = 0;

    private final Screen parent;
    private EditBox nameBox;
    private int px, py, pw, ph;

    public WaypointScreen(Screen parent) {
        super(Component.literal("Waypoint"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        resetControls();
        pw = W + 24;
        ph = 230;
        px = this.width / 2 - pw / 2;
        py = Math.max(8, (this.height - ph) / 2);
        int x = px + 12, y = py + 32;

        nameBox = new EditBox(this.font, x, y, W - 108, 20, Component.literal("ad"));
        nameBox.setMaxLength(24);
        nameBox.setHint(Component.literal("isim (boş = otomatik)"));
        addRenderableWidget(nameBox);
        addAction(x + W - 102, y, 102, "Buraya ekle", () -> {
            Waypoints.addHere(nameBox.getValue());
            rebuildWidgets();
        });

        var list = Waypoints.all();
        int pages = Math.max(1, (list.size() + PER - 1) / PER);
        page = Math.min(page, pages - 1);
        y += 28;
        for (int i = page * PER; i < Math.min(list.size(), (page + 1) * PER); i++) {
            final int idx = i;
            var w = list.get(i);
            addAction(x, y, W - 28, w.name() + "   " + w.x() + " " + w.y() + " " + w.z(), () -> { });
            addAction(x + W - 24, y, 24, "X", () -> {
                Waypoints.remove(idx);
                rebuildWidgets();
            });
            y += 24;
        }
        int by = py + ph - 26;
        addAction(x, by, 36, "<", () -> { page = Math.floorMod(page - 1, pages); rebuildWidgets(); });
        addAction(x + 40, by, 36, ">", () -> { page = Math.floorMod(page + 1, pages); rebuildWidgets(); });
        addAction(x + W - 100, by, 100, "Geri", this::onClose);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        Theme.rr(g, px - 1, py - 1, pw + 2, ph + 2, 5, Theme.accent(sec));
        Theme.rr(g, px, py, pw, ph, 4, Theme.panel() | 0xFF000000);
        g.drawString(this.font, "Waypoint", px + 12, py + 12, Theme.text());
        String hint = Waypoints.all().isEmpty() ? "Henüz waypoint yok" : Waypoints.all().size() + " kayıtlı";
        g.drawString(this.font, hint, px + pw - 12 - this.font.width(hint), py + 12, Theme.dim());
    }

    @Override
    public void onClose() {
        EspConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
