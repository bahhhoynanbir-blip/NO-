package com.denezo.esp;

import java.lang.reflect.Constructor;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Mod Bağlantıları: Sodium, Iris, Mod Menu ve oyunun görüntü ayarlarına buradan ulaşılır.
 * Mod yüklü değilse Modrinth sayfası açılır. Ekranlar yansıma (reflection) ile açıldığı için
 * bu modlar yüklü olmasa da DenezoEsp sorunsuz çalışır.
 */
public final class ModLinksScreen extends Screen {
    private record Link(String label, String modId, String screenClass, String url, String hint) {}

    private static final Link[] LINKS = {
        new Link("Sodium Ayarları", "sodium", "net.caffeinemc.mods.sodium.client.gui.SodiumOptionsGUI",
                "https://modrinth.com/mod/sodium", "Render motoru: en büyük FPS artışı"),
        new Link("Iris Shader Ayarları", "iris", "net.irisshaders.iris.gui.screen.ShaderPackScreen",
                "https://modrinth.com/mod/iris", "Shader paketleri (Sodium ister)"),
        new Link("Mod Menu", "modmenu", "com.terraformersmc.modmenu.gui.ModsScreen",
                "https://modrinth.com/mod/modmenu", "Yüklü modların listesi"),
        new Link("Lithium", "lithium", null, "https://modrinth.com/mod/lithium", "Sunucu/oyun mantığı optimizasyonu"),
        new Link("Oyun Görüntü Ayarları", null, "net.minecraft.client.gui.screens.options.VideoSettingsScreen",
                null, "Vanilla video ayarları"),
    };

    private final Screen parent;
    private String status = "";

    public ModLinksScreen(Screen parent) {
        super(Component.literal("Mod Bağlantıları"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2, y = 44;
        for (Link l : LINKS) {
            final Link link = l;
            boolean loaded = link.modId == null || FabricLoader.getInstance().isModLoaded(link.modId);
            String text;
            if (!loaded) text = link.label.split(" ")[0] + ": yüklü değil, indir (Modrinth)";
            else if (link.screenClass == null) text = link.label + " (yüklü, ayar ekranı yok)";
            else text = link.label;
            Button b = Button.builder(Component.literal(text), btn -> click(link, loaded))
                    .bounds(cx - 120, y, 240, 20).build();
            b.active = !(loaded && link.screenClass == null);
            addRenderableWidget(b);
            y += 26;
        }
        addRenderableWidget(Button.builder(Component.literal("Geri"), b -> onClose())
                .bounds(cx - 50, this.height - 28, 100, 20).build());
    }

    private void click(Link l, boolean loaded) {
        if (!loaded) {
            try {
                Util.getPlatform().openUri(l.url);
                status = "Tarayıcıda açıldı: " + l.url;
            } catch (RuntimeException e) {
                status = "Bağlantı açılamadı: " + l.url;
            }
            return;
        }
        Screen s = build(l.screenClass);
        if (s != null) Minecraft.getInstance().setScreen(s);
        else status = l.label + " bu sürümde açılamadı.";
    }

    /** Ekran sınıfının uygun kurucusunu bulur: (Screen), (Screen, Options), (Screen, Minecraft, Options) vb. */
    private Screen build(String className) {
        Minecraft mc = Minecraft.getInstance();
        try {
            Class<?> c = Class.forName(className);
            for (Constructor<?> k : c.getConstructors()) {
                Class<?>[] p = k.getParameterTypes();
                Object[] args = new Object[p.length];
                boolean ok = p.length > 0;
                for (int i = 0; i < p.length && ok; i++) {
                    if (p[i].isAssignableFrom(ModLinksScreen.class) && Screen.class.isAssignableFrom(p[i])) args[i] = this;
                    else if (p[i] == Minecraft.class) args[i] = mc;
                    else if (p[i].isInstance(mc.options)) args[i] = mc.options;
                    else ok = false;
                }
                if (ok) return (Screen) k.newInstance(args);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // sürüm uyuşmazlığı: sessizce vazgeç
        }
        return null;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, "Mod Bağlantıları", cx, 14, 0xFFD040FF);
        g.drawCenteredString(this.font, "Optimizasyon modlarının ayarlarına buradan git", cx, 26, 0xFF9A8AB0);
        int y = 44;
        for (Link l : LINKS) {
            g.drawString(this.font, l.hint, cx + 126, y + 6, 0xFF6F6385, false);
            y += 26;
        }
        if (!status.isEmpty()) g.drawCenteredString(this.font, status, cx, this.height - 42, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
