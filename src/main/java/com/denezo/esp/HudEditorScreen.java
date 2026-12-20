package com.denezo.esp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * HUD düzenleyici. İki yolla çalışır, biri bozulsa diğeri çalışır:
 *  - Fareyle sürükle (elemana tıkla, tut, bırak).
 *  - Butonlarla: Önceki/Sonraki ile seç, Sol/Sağ/Yukarı/Aşağı ile kaydır, Boyut -/+, Aç/Kapa, Diz (otomatik).
 * Her modülün ayar sayfasında da Konum X / Konum Y kaydırıcıları var.
 */
public final class HudEditorScreen extends BaseScreen {
    private final Screen parent;
    private int drag = -1, sel = -1, grabX, grabY;
    private boolean wasDown;
    private String error = "";
    private static boolean snap = false;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD Düzenleyici"));
        this.parent = parent;
    }

    private Hud.Elem[] elems() { return Hud.Elem.values(); }

    @Override
    protected void init() {
        resetControls();
        wasDown = Minecraft.getInstance().mouseHandler.isLeftPressed();
        if (sel < 0) {
            sel = 0;
            for (Hud.Elem e : elems()) if (Hud.enabled(e)) { sel = e.ordinal(); break; }
        }
        int gap = 3;
        int y1 = this.height - 52, y2 = this.height - 28;

        int n1 = 5, bw1 = Math.min(78, (this.width - 16 - gap * (n1 - 1)) / n1);
        int x = this.width / 2 - (bw1 * n1 + gap * (n1 - 1)) / 2;
        addAction(x, y1, bw1, "< Önceki", () -> select(-1));
        addAction(x + (bw1 + gap), y1, bw1, "Sonraki >", () -> select(1));
        addAction(x + (bw1 + gap) * 2, y1, bw1, "Aç / Kapa", this::toggleSel);
        addAction(x + (bw1 + gap) * 3, y1, bw1, "Boyut -", () -> resize(-10));
        addAction(x + (bw1 + gap) * 4, y1, bw1, "Boyut +", () -> resize(10));

        int n2 = 8, bw2 = Math.min(58, (this.width - 16 - gap * (n2 - 1)) / n2);
        x = this.width / 2 - (bw2 * n2 + gap * (n2 - 1)) / 2;
        int step = snap ? 20 : 6;
        addAction(x, y2, bw2, "Sol", () -> nudge(-step, 0));
        addAction(x + (bw2 + gap), y2, bw2, "Sağ", () -> nudge(step, 0));
        addAction(x + (bw2 + gap) * 2, y2, bw2, "Yukarı", () -> nudge(0, -step));
        addAction(x + (bw2 + gap) * 3, y2, bw2, "Aşağı", () -> nudge(0, step));
        addAction(x + (bw2 + gap) * 4, y2, bw2, "Izgara " + (snap ? "A" : "K"), () -> {
            snap = !snap;
            rebuildWidgets();
        });
        addAction(x + (bw2 + gap) * 5, y2, bw2, "Diz", this::autoArrange);
        addAction(x + (bw2 + gap) * 6, y2, bw2, "Sıfırla", () -> {
            java.util.Arrays.fill(EspConfig.hudOff, 0);
            java.util.Arrays.fill(EspConfig.hudScale, 100);
            EspConfig.save();
        });
        addAction(x + (bw2 + gap) * 7, y2, bw2, "Bitti", this::onClose);
    }

    private void select(int d) {
        int n = elems().length;
        sel = Math.floorMod(sel + d, n);
    }

    private void toggleSel() {
        if (sel < 0) return;
        Hud.modOf(elems()[sel]).toggle();
    }

    private void resize(int d) {
        if (sel < 0) return;
        EspConfig.hudScale[sel] = EspConfig.clamp(EspConfig.hudScale[sel] + d, 50, 200);
        EspConfig.save();
    }

    private void nudge(int dx, int dy) {
        if (sel < 0) return;
        EspConfig.hudOff[sel * 2] = EspConfig.clamp(EspConfig.hudOff[sel * 2] + dx, -1500, 1500);
        EspConfig.hudOff[sel * 2 + 1] = EspConfig.clamp(EspConfig.hudOff[sel * 2 + 1] + dy, -1500, 1500);
        EspConfig.save();
    }

    /** Açık elemanları üst üste binmeyecek şekilde sütunlara dizer. */
    private void autoArrange() {
        int x = 4, y = 4, colW = 0;
        int limit = this.height - 76;
        for (Hud.Elem e : elems()) {
            int i = e.ordinal();
            if (!Hud.enabled(e) || Hud.RW[i] <= 0) continue;
            if (y + Hud.RH[i] > limit && y > 4) {
                x += colW + 6;
                y = 4;
                colW = 0;
            }
            EspConfig.hudOff[i * 2] = x - Hud.BX[i];
            EspConfig.hudOff[i * 2 + 1] = y - Hud.BY[i];
            y += Hud.RH[i] + 4;
            colW = Math.max(colW, Hud.RW[i]);
        }
        EspConfig.save();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0x88000000);
        for (int x = 0; x < this.width; x += 20) g.fill(x, 0, x + 1, this.height, 0x10FFFFFF);
        for (int y = 0; y < this.height; y += 20) g.fill(0, y, this.width, y + 1, 0x10FFFFFF);
    }

    private int pick(int mouseX, int mouseY) {
        Hud.Elem[] all = elems();
        for (int k = all.length - 1; k >= 0; k--) {
            int i = all[k].ordinal();
            if (Hud.RW[i] <= 0) continue;
            if (mouseX >= Hud.RX[i] && mouseX < Hud.RX[i] + Math.max(8, Hud.RW[i])
                    && mouseY >= Hud.RY[i] && mouseY < Hud.RY[i] + Math.max(8, Hud.RH[i])) return i;
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        boolean down = Minecraft.getInstance().mouseHandler.isLeftPressed();
        if (down && !wasDown && mouseY < this.height - 70) {
            int i = pick(mouseX, mouseY);
            if (i >= 0) {
                drag = i;
                sel = i;
                grabX = mouseX - Hud.RX[i];
                grabY = mouseY - Hud.RY[i];
            }
        }
        if (drag >= 0) {
            if (down) {
                int i = drag;
                int nx = Mth.clamp(mouseX - grabX, 0, Math.max(0, this.width - Hud.RW[i]));
                int ny = Mth.clamp(mouseY - grabY, 0, Math.max(0, this.height - Hud.RH[i]));
                if (snap) {
                    nx = Math.round(nx / 10f) * 10;
                    ny = Math.round(ny / 10f) * 10;
                }
                EspConfig.hudOff[i * 2] = nx - Hud.BX[i];
                EspConfig.hudOff[i * 2 + 1] = ny - Hud.BY[i];
            } else {
                drag = -1;
                EspConfig.save();
            }
        }
        wasDown = down;

        super.render(g, mouseX, mouseY, delta);
        try {
            Hud.draw(g, delta, true);
            error = "";
        } catch (RuntimeException e) {
            error = "HUD çizim hatası: " + e.getClass().getSimpleName();
        }

        for (Hud.Elem e : elems()) {
            int i = e.ordinal();
            if (Hud.RW[i] <= 0) continue;
            boolean over = mouseX >= Hud.RX[i] && mouseX < Hud.RX[i] + Hud.RW[i]
                    && mouseY >= Hud.RY[i] && mouseY < Hud.RY[i] + Hud.RH[i];
            int c = drag == i ? 0xFFFFFFFF : sel == i ? Theme.accent(sec) : over ? Theme.accent(sec) : Theme.alpha(Theme.accent(sec), 0.45f);
            Theme.outline(g, Hud.RX[i] - 1, Hud.RY[i] - 1, Hud.RW[i] + 2, Hud.RH[i] + 2, c);
            if (sel == i || over) {
                String name = e.label + " %" + EspConfig.hudScale[i] + (Hud.enabled(e) ? "" : " (kapalı)");
                g.drawString(this.font, name, Hud.RX[i], Math.max(1, Hud.RY[i] - 11), c);
            }
        }
        String hint;
        if (!error.isEmpty()) hint = error;
        else if (sel >= 0) hint = "Seçili: " + elems()[sel].label + "  (%" + EspConfig.hudScale[sel] + ")  - sürükle veya butonları kullan";
        else hint = "Bir elemana tıkla ya da Önceki/Sonraki ile seç";
        g.drawCenteredString(this.font, hint, this.width / 2, this.height - 66, error.isEmpty() ? 0xFFD0D0D8 : 0xFFFF6060);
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
