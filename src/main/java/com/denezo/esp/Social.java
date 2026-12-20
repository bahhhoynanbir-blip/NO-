package com.denezo.esp;

import java.security.SecureRandom;

import net.minecraft.client.Minecraft;

/**
 * Arkadaşlık sistemi ile oyun arasındaki köprü: bağlantıyı açıp kapatır, mikrofonu yönetir,
 * gelen olayları bildirim kartına çevirir. Ağ ve ses kodu {@link Net} ve {@link Voice} içindedir.
 */
public final class Social {
    private Social() {}

    private static boolean inited;
    private static String lastUrl = "";

    public static void init() {
        if (inited) return;
        inited = true;
        Voice.volume = EspConfig.voiceVol;
        Voice.mode = EspConfig.voiceMode;
        Voice.gate = EspConfig.voiceGate;
        Net.notifier = (kind, text) -> {
            switch (kind) {
                case "dm" -> { if (EspConfig.notifyDm) Hud.pushNote(text, true); }
                case "presence" -> { if (EspConfig.notifyPresence) Hud.pushNote(text, true); }
                case "party", "invite", "game" -> { if (EspConfig.notifyParty) Hud.pushNote(text, true); }
                case "error" -> Hud.pushNote(text, false);
                default -> Hud.pushNote(text, true);
            }
        };
    }

    /** Bu bilgisayara özel rastgele anahtar; sunucuda isminin başkası tarafından kapılmasını önler. */
    public static String token() {
        if (EspConfig.friendToken == null || EspConfig.friendToken.length() < 16) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x));
            EspConfig.friendToken = sb.toString();
            EspConfig.save();
        }
        return EspConfig.friendToken;
    }

    /** Her tick, ana iş parçacığında. */
    public static void tick(Minecraft mc, boolean pttDown) {
        init();
        boolean want = Mod.FRIENDS.on;
        String url = EspConfig.serverUrl == null ? "" : EspConfig.serverUrl.trim();
        if (want && url.isEmpty()) {
            Net.status = "Sunucu adresi girilmedi (Arkadaşlar > Ayarlar)";
            want = false;
        }
        if (want && (url.startsWith("ws://") || url.startsWith("wss://"))) {
            if (!url.equals(lastUrl) && Net.isWanted()) Net.stop();
            lastUrl = url;
            if (!Net.isWanted()) {
                var user = mc.getUser();
                Net.start(url, user.getName(), user.getProfileId().toString().toLowerCase(), token());
            }
        } else if (want) {
            Net.status = "Adres ws:// veya wss:// ile başlamalı";
            if (Net.isWanted()) Net.stop();
        } else if (Net.isWanted()) {
            Net.stop();
        }
        Net.process();

        Voice.pttDown = pttDown;
        Voice.update(Mod.VOICE.on && Mod.FRIENDS.on && Net.connected && Net.partyId != 0);
    }

    public static void shutdown() {
        if (Net.isWanted()) Net.stop();
        Voice.update(false);
    }
}
