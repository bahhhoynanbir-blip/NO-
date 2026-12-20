package com.denezo.esp;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * Mod içine gömülü isteğe bağlı kaynak paketleri: bıçak skinleri (knife_0..3) ve enchant glint renkleri (glint_1..5).
 * Menüden seçince ilgili paket etkinleştirilir, diğerleri kapatılır; kaynaklar yeniden yüklenir.
 */
public final class Packs {
    public static final String[] KNIFE_NAMES = {"Karambit Gece", "Karambit Fade", "Kelebek Alev", "Kelebek Buz"};
    public static final String[] GLINT_NAMES = {"Vanilla (mor)", "Camgöbeği", "Kırmızı", "Yeşil", "Altın", "Pembe"};
    public static String status = "";

    private Packs() {}

    public static void register() {
        FabricLoader.getInstance().getModContainer(EspClient.MOD_ID).ifPresent(container -> {
            for (int i = 0; i < KNIFE_NAMES.length; i++) {
                reg(container, "knife_" + i, "Denezo " + KNIFE_NAMES[i]);
            }
            for (int i = 1; i < GLINT_NAMES.length; i++) {
                reg(container, "glint_" + i, "Denezo Glint " + GLINT_NAMES[i]);
            }
        });
    }

    private static void reg(net.fabricmc.loader.api.ModContainer c, String id, String title) {
        ResourceManagerHelper.registerBuiltinResourcePack(Identifier.fromNamespaceAndPath(EspClient.MOD_ID, id), c,
                Component.literal(title), ResourcePackActivationType.NORMAL);
    }

    private static String find(Collection<String> ids, String name) {
        for (String s : ids) {
            if (s.contains(EspClient.MOD_ID) && s.endsWith(name)) return s;
        }
        for (String s : ids) {
            if (s.contains(name)) return s;
        }
        return null;
    }

    /** Menüdeki seçimle seçili paketleri eşitler. Fark yoksa hiçbir şey yeniden yüklenmez. */
    public static void sync() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        try {
            PackRepository repo = mc.getResourcePackRepository();
            Collection<String> avail = repo.getAvailableIds();
            List<String> selected = new ArrayList<>(repo.getSelectedIds());
            List<String> next = new ArrayList<>(selected);
            next.removeIf(id -> id.contains(EspClient.MOD_ID) && (id.contains("knife_") || id.contains("glint_")));

            StringBuilder st = new StringBuilder();
            if (Mod.GLINT.on && EspConfig.glintStyle > 0) {
                String id = find(avail, "glint_" + EspConfig.glintStyle);
                if (id != null) { next.add(id); st.append("Glint: ").append(GLINT_NAMES[EspConfig.glintStyle]); }
            }
            if (Mod.KARAMBIT.on) {
                String id = find(avail, "knife_" + EspConfig.knifeStyle);
                if (id != null) {
                    next.add(id);
                    if (st.length() > 0) st.append("  ");
                    st.append("Bıçak: ").append(KNIFE_NAMES[EspConfig.knifeStyle]);
                } else {
                    status = "Bıçak paketi bulunamadı";
                    Mod.KARAMBIT.on = false;
                    return;
                }
            }
            status = st.length() > 0 ? st.toString() : "Paketler kapalı";
            if (next.equals(selected)) return;
            repo.setSelected(next);
            mc.options.updateResourcePacks(repo);
        } catch (RuntimeException e) {
            status = "Paket hatası: " + e.getClass().getSimpleName();
        }
    }
}
