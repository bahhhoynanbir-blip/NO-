package com.denezo.esp;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Kendi resmini menü arka planı yap: resmi menüye sürükle-bırak. config/denezoesp/menu_bg.png olarak saklanır.
 * Resim küçük bir hücre ızgarasına örneklenip yumuşak bir mozaik olarak çizilir (hızlı, ek doku gerektirmez).
 */
public final class MenuBg {
    private static final int COLS = 72, ROWS = 40;
    private static int[] cells;
    private static boolean loaded;
    public static String status = "";

    private MenuBg() {}

    private static Path file() { return SkyImage.dir().resolve("menu_bg.png"); }

    public static boolean has() {
        if (!loaded) reload();
        return cells != null;
    }

    public static String reload() {
        loaded = true;
        cells = null;
        try {
            Path f = file();
            if (!Files.exists(f)) return status = "Arka plan resmi yok";
            BufferedImage img = ImageIO.read(f.toFile());
            if (img == null) return status = "Resim okunamadı";
            cells = sample(img);
            return status = "Arka plan yüklendi (" + img.getWidth() + "x" + img.getHeight() + ")";
        } catch (Exception e) {
            return status = "Hata: " + e.getClass().getSimpleName();
        }
    }

    public static String importFile(Path src) {
        try {
            BufferedImage img = ImageIO.read(src.toFile());
            if (img == null) return status = "Bu dosya resim olarak okunamadı";
            Files.createDirectories(SkyImage.dir());
            ImageIO.write(img, "png", file().toFile());
            EspConfig.menuBgOn = true;
            EspConfig.save();
            return reload();
        } catch (Exception e) {
            return status = "Hata: " + e.getClass().getSimpleName();
        }
    }

    public static String remove() {
        try {
            Files.deleteIfExists(file());
        } catch (Exception ignored) {
        }
        cells = null;
        loaded = true;
        return status = "Arka plan resmi silindi";
    }

    private static int[] sample(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        // kırp: hedef oran 16:9 (kaplama)
        double target = COLS / (double) ROWS;
        int cw = w, ch = h, ox = 0, oy = 0;
        if (w / (double) h > target) { cw = (int) (h * target); ox = (w - cw) / 2; }
        else { ch = (int) (w / target); oy = (h - ch) / 2; }
        int[] out = new int[COLS * ROWS];
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int x0 = ox + i * cw / COLS, x1 = Math.max(x0 + 1, ox + (i + 1) * cw / COLS);
                int y0 = oy + j * ch / ROWS, y1 = Math.max(y0 + 1, oy + (j + 1) * ch / ROWS);
                long r = 0, g = 0, b = 0;
                int n = 0;
                int sx = Math.max(1, (x1 - x0) / 3), sy = Math.max(1, (y1 - y0) / 3);
                for (int y = y0; y < y1; y += sy) {
                    for (int x = x0; x < x1; x += sx) {
                        int rgb = img.getRGB(Math.min(w - 1, x), Math.min(h - 1, y));
                        r += (rgb >> 16) & 0xFF;
                        g += (rgb >> 8) & 0xFF;
                        b += rgb & 0xFF;
                        n++;
                    }
                }
                n = Math.max(1, n);
                out[j * COLS + i] = ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n);
            }
        }
        return out;
    }

    /** Verilen alanı resimle doldurur, ardından karartır. */
    public static void draw(GuiGraphics g, int x, int y, int w, int h) {
        int[] c = cells;
        if (c == null) return;
        for (int j = 0; j < ROWS; j++) {
            int y0 = y + j * h / ROWS, y1 = y + (j + 1) * h / ROWS;
            for (int i = 0; i < COLS; i++) {
                int x0 = x + i * w / COLS, x1 = x + (i + 1) * w / COLS;
                g.fill(x0, y0, x1, y1, 0xFF000000 | c[j * COLS + i]);
            }
        }
        int dim = (int) (255 * EspConfig.menuBgDim / 100.0);
        g.fill(x, y, x + w, y + h, (dim << 24));
    }
}
