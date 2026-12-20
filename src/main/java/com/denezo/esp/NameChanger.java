package com.denezo.esp;

import java.util.Optional;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Name Changer (yerel): sunucu / sistem mesajlarında kendi kullanıcı adını seçtiğin isimle değiştirir.
 * Sadece SEN görürsün; sunucu ve diğer oyuncular gerçek adını görmeye devam eder.
 */
public final class NameChanger {
    private NameChanger() {}

    public static void register() {
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> apply(message));
    }

    static Component apply(Component msg) {
        if (!Mod.NAMECHANGER.on) return msg;
        String fake = EspConfig.fakeName;
        if (fake == null || fake.isBlank()) return msg;
        String real = Minecraft.getInstance().getUser().getName();
        if (real == null || real.isEmpty() || !msg.getString().contains(real)) return msg;

        MutableComponent out = Component.empty();
        msg.visit((style, text) -> {
            out.append(Component.literal(text.replace(real, fake)).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
