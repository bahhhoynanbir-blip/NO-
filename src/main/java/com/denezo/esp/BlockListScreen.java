package com.denezo.esp;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Özel Blok ESP listesi: id yaz, baktığın bloğu ekle, hazır gruplar, listeden sil. */
public final class BlockListScreen extends Screen {
    private final Screen parent;
    private EditBox input;
    private String status = "";

    public BlockListScreen(Screen parent) {
        super(Component.literal("Özel Blok ESP"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 36;

        input = new EditBox(this.font, cx - 110, y, 160, 20, Component.literal("blok id"));
        input.setMaxLength(64);
        input.setHint(Component.literal("örn. diamond_ore"));
        addRenderableWidget(input);
        addRenderableWidget(Button.builder(Component.literal("Ekle"), b -> {
            status = CustomBlocks.add(input.getValue()) ? "" : "§cBlok bulunamadı";
            input.setValue("");
            rebuildWidgets();
        }).bounds(cx + 54, y, 56, 20).build());

        y += 24;
        addRenderableWidget(Button.builder(Component.literal("Baktığım bloğu ekle"), b -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                CustomBlocks.addBlock(mc.level.getBlockState(hit.getBlockPos()).getBlock());
                status = "";
            } else {
                status = "§cBir bloğa bakmıyorsun";
            }
            rebuildWidgets();
        }).bounds(cx - 110, y, 220, 20).build());

        y += 24;
        String[][] groups = {
                {"Elmas", "diamond_ore", "deepslate_diamond_ore"},
                {"Debris", "ancient_debris"},
                {"Zümrüt", "emerald_ore", "deepslate_emerald_ore"},
                {"Altın", "gold_ore", "deepslate_gold_ore", "nether_gold_ore"},
        };
        int gw = 53;
        for (int i = 0; i < groups.length; i++) {
            final String[] g = groups[i];
            addRenderableWidget(Button.builder(Component.literal(g[0]), b -> {
                for (int k = 1; k < g.length; k++) CustomBlocks.add(g[k]);
                rebuildWidgets();
            }).bounds(cx - 110 + i * (gw + 2), y, gw, 20).build());
        }

        y += 28;
        List<String> ids = CustomBlocks.ids();
        for (int i = 0; i < Math.min(6, ids.size()); i++) {
            final String id = ids.get(i);
            addRenderableWidget(Button.builder(Component.literal("§cX §f" + id.replace("minecraft:", "")), b -> {
                CustomBlocks.remove(id);
                rebuildWidgets();
            }).bounds(cx - 110, y + i * 22, 220, 20).build());
        }

        int by = this.height - 28;
        addRenderableWidget(Button.builder(Component.literal("Hepsini sil"), b -> {
            CustomBlocks.clear();
            rebuildWidgets();
        }).bounds(cx - 110, by, 106, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Geri"), b -> onClose())
                .bounds(cx + 4, by, 106, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, "Özel Blok ESP", cx, 14, 0xFFD040FF);
        g.drawCenteredString(this.font, "Özel Blok ESP modülünü kartlardan aç. Liste: " + CustomBlocks.ids().size()
                + " blok", cx, 24, 0xFF9A8AB0);
        if (!status.isEmpty()) g.drawCenteredString(this.font, status, cx, this.height - 42, 0xFFFFFFFF);
        if (CustomBlocks.ids().size() > 6) {
            g.drawCenteredString(this.font, "(ilk 6 blok gösteriliyor)", cx, this.height - 54, 0xFF6F6385);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
