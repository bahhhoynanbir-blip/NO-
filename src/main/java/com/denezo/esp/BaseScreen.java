package com.denezo.esp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Ortak ekran tabanı.
 *  - Eski yardımcılar: stepper() / button() (vanilla butonlar).
 *  - Yeni kontroller: toggle / slider / choice / action / color. Kendi çizimleriyle, temaya uyumlu ve animasyonlu.
 *    Tıklama için görünmez vanilla butonlar kullanılır (fare olay imzalarına bağımlı değiliz).
 */
public abstract class BaseScreen extends Screen {
    protected String dropStatus = "";
    protected int mx, my;
    protected double sec;
    protected float dt = 0.016f;

    private long lastNs = System.nanoTime();
    private final List<Control> controls = new ArrayList<>();
    private Slider dragging;

    protected BaseScreen(Component title) {
        super(title);
    }

    // ------------------------------------------------------------ eski yardımcılar

    /** rescan=true ise değişince tüm chunk'lar yeniden taranır. */
    protected void stepper(int x, int y, int w, Supplier<String> label, IntConsumer change, boolean rescan) {
        Button middle = Button.builder(Component.literal(label.get()), b -> {})
                .bounds(x + 22, y, w - 44, 20).build();
        middle.active = false;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> {
            change.accept(-1);
            middle.setMessage(Component.literal(label.get()));
            changed(rescan);
        }).bounds(x, y, 20, 20).build());
        addRenderableWidget(middle);
        addRenderableWidget(Button.builder(Component.literal("+"), b -> {
            change.accept(1);
            middle.setMessage(Component.literal(label.get()));
            changed(rescan);
        }).bounds(x + w - 20, y, 20, 20).build());
    }

    protected Button button(int x, int y, int w, String label, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, w, 20).build());
    }

    protected static void changed(boolean rescan) {
        if (rescan) Scanner.requestRescan();
        else Scanner.markDirty();
        EspConfig.save();
    }

    // ------------------------------------------------------------ görünmez tıklama alanı

    /** Görünmez buton: sadece tıklamayı yakalar, çizimi biz yaparız. */
    protected Button hit(int x, int y, int w, int h, Runnable action) {
        Button b = Button.builder(Component.empty(), btn -> action.run()).bounds(x, y, w, h).build();
        addWidget(b); // sadece tıklamayı dinler, hiç çizilmez
        return b;
    }

    protected void resetControls() {
        controls.clear();
        dragging = null;
    }

    @Override
    public void clearWidgets() {
        controls.clear();
        dragging = null;
        super.clearWidgets();
    }

    // ------------------------------------------------------------ çizim döngüsü

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - lastNs) / 1.0e9f);
        lastNs = now;
        sec = System.currentTimeMillis() / 1000.0;

        if (dragging != null) {
            if (Minecraft.getInstance().mouseHandler.isLeftPressed()) {
                dragging.setFromMouse(mouseX);
            } else {
                Slider s = dragging;
                dragging = null;
                changed(s.rescan);
            }
        }
        super.render(g, mouseX, mouseY, delta);
        for (Control c : new ArrayList<>(controls)) c.draw(g);
        if (!drawsOwnOverlays()) drawOverlays(g);
    }

    /** Aç/kapa kartları ve ESP açılış sahnesi menüler açıkken de görünsün. */
    protected final void drawOverlays(GuiGraphics g) {
        Hud.drawNotifications(g);
        Intro.draw(g);
        if (Mod.KNIFE_TRICKS.on) Tricks.draw(g);
    }

    /** true dönen ekran, katmanları kendi çizimlerinin üstünde kendisi çağırır. */
    protected boolean drawsOwnOverlays() { return false; }

    // ------------------------------------------------------------ kontrol ekleme

    protected void addToggle(int x, int y, int w, String label, BooleanSupplier get, Runnable flip) {
        new Toggle(x, y, w, label, get, flip);
    }

    protected void addSlider(int x, int y, int w, String label, IntSupplier get, IntConsumer set,
                             int min, int max, int step, IntFunction<String> fmt, boolean rescan) {
        new Slider(x, y, w, label, get, set, min, max, step, fmt, rescan);
    }

    protected void addChoice(int x, int y, int w, String label, Supplier<String> value, IntConsumer step) {
        new Choice(x, y, w, label, value, step);
    }

    protected void addAction(int x, int y, int w, String label, Runnable run) {
        new Action(x, y, w, label, run);
    }

    protected void addColor(int x, int y, int w, String label, IntSupplier get, IntConsumer set) {
        new ColorRow(x, y, w, label, get, set);
    }

    // ------------------------------------------------------------ kontrol sınıfları

    protected abstract class Control {
        final int x, y, w, h;
        float hov;

        Control(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            controls.add(this);
        }

        boolean over() {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        void tickAnim() {
            hov += ((over() ? 1f : 0f) - hov) * Math.min(1f, dt * 14f);
        }

        abstract void draw(GuiGraphics g);
    }

    protected final class Toggle extends Control {
        private final String label;
        private final BooleanSupplier get;
        private float k = -1f;

        Toggle(int x, int y, int w, String label, BooleanSupplier get, Runnable flip) {
            super(x, y, w, 20);
            this.label = label;
            this.get = get;
            hit(x, y, w, 20, () -> {
                flip.run();
                changed(false);
            });
        }

        @Override
        void draw(GuiGraphics g) {
            tickAnim();
            boolean on = get.getAsBoolean();
            if (k < 0) k = on ? 1f : 0f;
            k += ((on ? 1f : 0f) - k) * Math.min(1f, dt * 14f);
            Theme.rr(g, x, y, w, h, 4, Theme.mix(Theme.card(), Theme.cardHover(), hov));
            g.drawString(font, label, x + 8, y + 6, Theme.text());
            int pw = 26, ph = 12, px = x + w - pw - 8, py = y + 4;
            Theme.rr(g, px, py, pw, ph, 6, Theme.mix(0xFF2A2A2E, Theme.accent2(sec), k));
            int kx = px + 2 + (int) ((pw - ph) * k);
            Theme.rr(g, kx, py + 2, ph - 4, ph - 4, 4, Theme.mix(0xFF8A8A90, 0xFF101010, k));
        }
    }

    protected final class Slider extends Control {
        private final String label;
        private final IntSupplier get;
        private final IntConsumer set;
        private final int min, max, step;
        private final IntFunction<String> fmt;
        final boolean rescan;

        Slider(int x, int y, int w, String label, IntSupplier get, IntConsumer set, int min, int max, int step,
               IntFunction<String> fmt, boolean rescan) {
            super(x, y, w, 26);
            this.label = label;
            this.get = get;
            this.set = set;
            this.min = min;
            this.max = max;
            this.step = Math.max(1, step);
            this.fmt = fmt;
            this.rescan = rescan;
            hit(x, y, w, 26, () -> {
                dragging = this;
                setFromMouse(mx);
            });
        }

        void setFromMouse(int mouseX) {
            double f = (mouseX - (x + 3)) / (double) (w - 6);
            f = Math.max(0, Math.min(1, f));
            int v = min + (int) Math.round(f * (max - min) / step) * step;
            set.accept(Math.max(min, Math.min(max, v)));
            Scanner.markDirty();
        }

        @Override
        void draw(GuiGraphics g) {
            tickAnim();
            int v = get.getAsInt();
            boolean drag = dragging == this;
            Theme.rr(g, x, y, w, h, 4, Theme.mix(Theme.card(), Theme.cardHover(), Math.max(hov, drag ? 1f : 0f)));
            g.drawString(font, label, x + 8, y + 4, Theme.text());
            String s = fmt.apply(v);
            g.drawString(font, s, x + w - 8 - font.width(s), y + 4, Theme.accent(sec));
            int tx = x + 8, tw = w - 16, ty = y + 17;
            float f = (v - min) / (float) Math.max(1, max - min);
            Theme.rr(g, tx, ty, tw, 3, 1, 0xFF2A2A30);
            Theme.rr(g, tx, ty, Math.max(2, (int) (tw * f)), 3, 1, Theme.accent2(sec));
            int kx = tx + (int) (tw * f);
            int r = 3 + (int) (2 * Math.max(hov, drag ? 1f : 0f));
            Theme.rr(g, kx - r, ty + 1 - r, r * 2, r * 2 + 1, r, 0xFFFFFFFF);
        }
    }

    protected final class Choice extends Control {
        private final String label;
        private final Supplier<String> value;
        private float left, right;

        Choice(int x, int y, int w, String label, Supplier<String> value, IntConsumer step) {
            super(x, y, w, 20);
            this.label = label;
            this.value = value;
            hit(x, y, w / 2, 20, () -> {
                step.accept(-1);
                changed(false);
            });
            hit(x + w / 2, y, w - w / 2, 20, () -> {
                step.accept(1);
                changed(false);
            });
        }

        @Override
        void draw(GuiGraphics g) {
            tickAnim();
            boolean l = over() && mx < x + w / 2, r = over() && mx >= x + w / 2;
            left += ((l ? 1f : 0f) - left) * Math.min(1f, dt * 16f);
            right += ((r ? 1f : 0f) - right) * Math.min(1f, dt * 16f);
            Theme.rr(g, x, y, w, h, 4, Theme.mix(Theme.card(), Theme.cardHover(), hov));
            g.drawString(font, label, x + 8, y + 6, Theme.text());
            String v = value.get();
            int vx = x + w - 16 - font.width(v);
            g.drawString(font, "<", vx - 8 - (int) (2 * left), y + 6, Theme.mix(Theme.dim(), Theme.text(), left));
            g.drawString(font, v, vx, y + 6, Theme.accent(sec));
            g.drawString(font, ">", x + w - 12 + (int) (2 * right), y + 6, Theme.mix(Theme.dim(), Theme.text(), right));
        }
    }

    protected final class Action extends Control {
        private final String label;

        Action(int x, int y, int w, String label, Runnable run) {
            super(x, y, w, 20);
            this.label = label;
            hit(x, y, w, 20, () -> {
                run.run();
                EspConfig.save();
            });
        }

        @Override
        void draw(GuiGraphics g) {
            tickAnim();
            int edge = Theme.mix(Theme.edge(), Theme.accent(sec), hov);
            Theme.rr(g, x, y, w, h, 4, edge);
            Theme.rr(g, x + 1, y + 1, w - 2, h - 2, 3, Theme.mix(Theme.card(), Theme.cardHover(), hov));
            g.drawCenteredString(font, label, x + w / 2, y + 6, Theme.text());
        }
    }

    protected final class ColorRow extends Control {
        private final String label;
        private final IntSupplier get;

        ColorRow(int x, int y, int w, String label, IntSupplier get, IntConsumer set) {
            super(x, y, w, 20);
            this.label = label;
            this.get = get;
            int n = Mod.PALETTE.length, sw = swatchW();
            for (int i = 0; i < n; i++) {
                final int idx = i;
                hit(swatchX() + i * (sw + 2), y + 3, sw, 14, () -> {
                    set.accept(idx);
                    changed(false);
                });
            }
        }

        private int swatchW() { return Math.max(8, Math.min(16, (w - 70) / Mod.PALETTE.length - 2)); }
        private int swatchX() { return x + w - 6 - Mod.PALETTE.length * (swatchW() + 2) + 2; }

        @Override
        void draw(GuiGraphics g) {
            tickAnim();
            Theme.rr(g, x, y, w, h, 4, Theme.mix(Theme.card(), Theme.cardHover(), hov * 0.6f));
            g.drawString(font, label, x + 8, y + 6, Theme.text());
            int sel = get.getAsInt(), sw = swatchW(), sx = swatchX();
            for (int i = 0; i < Mod.PALETTE.length; i++) {
                int px = sx + i * (sw + 2), py = y + 3;
                int pal = Mod.PALETTE[i];
                int col = pal == 0 ? 0xFF5A5A62 : 0xFF000000 | Fx.modeColor(pal, 0xFFFFFF, i * 3);
                boolean over = mx >= px && mx < px + sw && my >= py && my < py + 14;
                if (i == sel) Theme.outline(g, px - 2, py - 2, sw + 4, 18, 0xFFFFFFFF);
                else if (over) Theme.outline(g, px - 1, py - 1, sw + 2, 16, 0x80FFFFFF);
                g.fill(px, py, px + sw, py + 14, col);
                if (pal == 0) g.drawCenteredString(font, "A", px + sw / 2, py + 3, 0xFFFFFFFF);
            }
        }
    }

    // ------------------------------------------------------------ resim sürükle-bırak

    /** Hareketli kesikli çerçeveli "buraya bırak" alanı; thumb=true ise mevcut arka plan küçük önizlenir. */
    protected void drawDropZone(GuiGraphics g, int x, int y, int w, int h, String title, String sub, boolean thumb) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(sec * 3);
        int acc = Theme.accent(sec);
        int c = Theme.alpha(acc, 0.55f + 0.35f * pulse);
        g.fill(x, y, x + w, y + h, Theme.alpha(0xFF000000, 0.35f));
        int step = 8, off = (int) ((sec * 14) % step);
        for (int i = -off; i < w; i += step) {
            int a = Math.max(0, i), b = Math.min(w, i + 4);
            if (b > a) {
                g.fill(x + a, y, x + b, y + 1, c);
                g.fill(x + w - b, y + h - 1, x + w - a, y + h, c);
            }
        }
        for (int i = -off; i < h; i += step) {
            int a = Math.max(0, i), b = Math.min(h, i + 4);
            if (b > a) {
                g.fill(x, y + h - b, x + 1, y + h - a, c);
                g.fill(x + w - 1, y + a, x + w, y + b, c);
            }
        }
        int tx = x + 10;
        if (thumb) {
            int tw = Math.min(64, w / 3), th = h - 12;
            MenuBg.draw(g, x + 6, y + 6, tw, th);
            Theme.outline(g, x + 6, y + 6, tw, th, Theme.alpha(acc, 0.7f));
            tx = x + 6 + tw + 8;
        } else {
            int ax = x + 22, ay = y + h / 2 - 8 + (int) (3 * Math.sin(sec * 4));
            g.fill(ax - 1, ay, ax + 1, ay + 9, c);
            for (int r = 0; r < 5; r++) g.fill(ax - (4 - r), ay + 9 + r, ax + 1 + (4 - r), ay + 10 + r, c);
            tx = x + 40;
        }
        g.drawString(this.font, title, tx, y + 8, Theme.text());
        g.drawString(this.font, sub, tx, y + 20, Theme.dim());
    }


    /** true ise bırakılan resim menü arka planı, false ise sky resmi olur. */
    protected boolean dropIsMenuBg() {
        return false;
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        for (Path p : paths) {
            String n = p.getFileName().toString().toLowerCase();
            if (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".bmp") || n.endsWith(".gif")) {
                dropStatus = dropIsMenuBg() ? MenuBg.importFile(p) : SkyImage.importFile(p);
                rebuildWidgets();
                return;
            }
        }
        dropStatus = "Resim dosyası değil (png/jpg bırak)";
    }
}
