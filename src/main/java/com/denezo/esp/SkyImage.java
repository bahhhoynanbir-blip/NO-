package com.denezo.esp;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Özel skybox resmi: .minecraft/config/denezoesp/sky.png (veya sky.jpg).
 * En iyisi 2:1 panorama (equirectangular, örn. 4096x2048). Başka oranlar gerilerek sığdırılır.
 */
public final class SkyImage {
    private static int[] colors;
    private static boolean loaded;

    private SkyImage() {}

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("denezoesp");
    }

    /** Dome ızgarası (SkyDome.IMG_LON x SkyDome.IMG_LAT) için hazır renkler; resim yoksa null. */
    public static int[] colors() {
        if (!loaded) {
            loaded = true;
            reload();
        }
        return colors;
    }

    /** Sürüklenen resmi sky.png olarak kaydeder (diğer sky.* dosyaları silinir), yükler ve temayı seçer. */
    public static String importFile(java.nio.file.Path src) {
        try {
            BufferedImage img = ImageIO.read(src.toFile());
            if (img == null) return "Bu dosya resim olarak okunamadı";
            Files.createDirectories(dir());
            for (String old : new String[]{"sky.png", "sky.jpg", "sky.jpeg"}) Files.deleteIfExists(dir().resolve(old));
            ImageIO.write(img, "png", dir().resolve("sky.png").toFile());
            String st = reload();
            EspConfig.skyTheme = Sky.IMAGE;
            Mod.SKYBOX.on = true;
            EspConfig.save();
            return st;
        } catch (Exception e) {
            return "Hata: " + e.getClass().getSimpleName();
        }
    }

    /** Resmi yeniden okur, kullanıcıya gösterilecek durum metnini döndürür. */
    public static String reload() {
        loaded = true;
        colors = null;
        try {
            Files.createDirectories(dir());
            for (String name : new String[]{"sky.png", "sky.jpg", "sky.jpeg"}) {
                Path f = dir().resolve(name);
                if (!Files.exists(f)) continue;
                BufferedImage img = ImageIO.read(f.toFile());
                if (img == null) return "Resim okunamadı: " + name;
                colors = sample(img);
                return "Yüklendi: " + name + " (" + img.getWidth() + "x" + img.getHeight() + ")";
            }
        } catch (Exception e) {
            return "Hata: " + e.getClass().getSimpleName();
        }
        return "sky.png bulunamadı";
    }

    private static int[] sample(BufferedImage img) {
        int lon = SkyDome.IMG_LON, lat = SkyDome.IMG_LAT;
        int w = img.getWidth(), h = img.getHeight();
        int[] out = new int[(lon + 1) * (lat + 1)];
        float stepX = Math.max(1f, w / (float) lon / 3f), stepY = Math.max(1f, h / (float) lat / 3f);
        for (int j = 0; j <= lat; j++) {
            float v = 1f - j / (float) lat; // j=lat -> resmin üstü
            for (int i = 0; i <= lon; i++) {
                float u = i / (float) lon;
                float cx = u * w, cy = v * (h - 1);
                int r = 0, g = 0, b = 0, n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int px = Math.floorMod((int) (cx + dx * stepX), w);
                        int py = Math.max(0, Math.min(h - 1, (int) (cy + dy * stepY)));
                        int rgb = img.getRGB(px, py);
                        r += (rgb >> 16) & 0xFF;
                        g += (rgb >> 8) & 0xFF;
                        b += rgb & 0xFF;
                        n++;
                    }
                }
                out[j * (lon + 1) + i] = ((r / n) << 16) | ((g / n) << 8) | (b / n);
            }
        }
        return out;
    }
}
