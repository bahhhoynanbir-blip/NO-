package com.denezo.esp;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * DenezoEsp — sadece istemci. İki küçük, isteğe bağlı mixin (FOV ve el hızı); hedef bulunamazsa sessizce atlanır.
 * Sağ Shift: menü. Her modülün kısayolu Kontroller > Tuş Atamaları > Diğer altında (varsayılan boş).
 */
public final class EspClient implements ClientModInitializer {
    public static final String MOD_ID = "denezoesp";

    private static KeyMapping menuKey;
    private static KeyMapping trickKey;
    private static KeyMapping friendsKey;
    private static KeyMapping pttKey;
    private static KeyMapping cosmeticsKey;
    private int entityCounter = 0;
    private int alertCounter = 0;

    @Override
    public void onInitializeClient() {
        EspConfig.load();

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.denezoesp.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC));
        trickKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.denezoesp.trick", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, KeyMapping.Category.MISC));
        friendsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.denezoesp.friends", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, KeyMapping.Category.MISC));
        cosmeticsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.denezoesp.cosmetics", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, KeyMapping.Category.MISC));
        pttKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.denezoesp.ptt", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, KeyMapping.Category.MISC));
        for (Mod m : Mod.values()) {
            m.key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                    "key.denezoesp." + m.name().toLowerCase(), InputConstants.Type.KEYSYM,
                    m == Mod.ZOOM ? GLFW.GLFW_KEY_C : GLFW.GLFW_KEY_UNKNOWN, KeyMapping.Category.MISC));
        }

        AutoJoin.register();
        TitleMenu.register();
        Toasts.register();
        NameChanger.register();
        Packs.register();
        Hud.register();

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            Packs.sync();
            MediaInfo.sync();
            Optimizer.sync();
        });
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(EspRenderer::render);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            EspConfig.save();
            Social.shutdown();
            EspRenderer.close();
        });
    }

    private void onTick(Minecraft mc) {
        while (menuKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new EspScreen());
        }
        while (cosmeticsKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new EspScreen(true));
        }
        while (friendsKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new FriendsScreen(null));
        }
        Social.tick(mc, mc.screen == null && pttKey.isDown());
        while (trickKey.consumeClick()) {
            if (Mod.KNIFE_TRICKS.on && mc.screen == null) Tricks.play();
        }
        Tricks.tick(mc);
        for (Mod m : Mod.values()) {
            if (m == Mod.ZOOM) continue; // zoom tuşu basılı tutularak kullanılır
            while (m.key.consumeClick()) {
                m.toggle();
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.literal(
                            "[DenezoEsp] " + m.label + ": " + (m.on ? "§aAÇIK" : "§cKAPALI")), true);
                }
            }
        }

        FreeCam.tick(mc);
        Extras.tick(mc);

        if (mc.level == null || mc.player == null) {
            Scanner.clear();
            return;
        }

        if (Mod.entityScanWanted()) {
            if (++entityCounter >= EspConfig.entityInterval()) {
                entityCounter = 0;
                Scanner.scanEntities(mc);
            }
        } else {
            Scanner.scanEntities(mc); // boş listeye çeker
        }

        if (Mod.blockScanWanted()) {
            Scanner.tickBlocks(mc);
        } else {
            Scanner.clear();
        }

        // Bildirimler: ayarlanan aralıkta bir tane, sağ üstte toast olarak
        if (Mod.ALERTS.on && ++alertCounter >= EspConfig.alertSeconds * 20) {
            Scanner.Alert alert = Scanner.pollAlert();
            if (alert != null) {
                alertCounter = 0;
                Toasts.show(alert);
            } else {
                alertCounter = EspConfig.alertSeconds * 20; // bir sonraki bulunanı hemen göster
            }
        }
    }
}
