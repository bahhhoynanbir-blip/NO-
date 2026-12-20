package com.denezo.esp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Denezo Client ile birlikte çalışır: launcher, kayıtlı sunucu bilgilerini DENEZO_LAUNCHER ortam değişkeniyle verir
 * (şifre diske yazılmaz). Sunucuya girince giriş komutunu bir kez gönderir; bağlantı koparsa (atılma, zaman aşımı)
 * ayarlanan gecikmeyle yeniden bağlanır. Kendi isteğinle çıkınca yeniden bağlanmaz.
 */
public final class AutoJoin {
    private AutoJoin() {}

    private static boolean rejoinOn;
    private static int delaySec = 5, maxTries = 10;
    private static final java.util.Map<String, String> COMMANDS = new java.util.HashMap<>();
    private static final java.util.Map<String, Boolean> REJOIN = new java.util.HashMap<>();

    private static String currentAddr = "", lastAddr = "";
    private static int loginTicks = -1;
    private static String loginCmd = "";
    private static int rejoinTicks = -1, attempts;

    public static void register() {
        loadConfig();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> onJoin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onDisconnect());
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof DisconnectedScreen) onDisconnectedScreen();
        });
        ClientTickEvents.END_CLIENT_TICK.register(AutoJoin::tick);
    }

    private static void loadConfig() {
        String raw = System.getenv("DENEZO_LAUNCHER");
        if (raw == null || raw.isBlank()) return;
        try {
            JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
            rejoinOn = o.has("rejoin") && o.get("rejoin").getAsBoolean();
            if (o.has("rejoinDelay")) delaySec = Math.max(2, Math.min(60, o.get("rejoinDelay").getAsInt()));
            if (o.has("rejoinMax")) maxTries = Math.max(1, Math.min(50, o.get("rejoinMax").getAsInt()));
            JsonArray arr = o.has("servers") ? o.getAsJsonArray("servers") : new JsonArray();
            for (JsonElement e : arr) {
                JsonObject s = e.getAsJsonObject();
                String addr = norm(s.get("address").getAsString());
                String cmd = s.has("command") ? s.get("command").getAsString() : "";
                if (!cmd.isEmpty()) COMMANDS.put(addr, cmd);
                REJOIN.put(addr, !s.has("rejoin") || s.get("rejoin").getAsBoolean());
            }
        } catch (RuntimeException ignored) {
            // bozuk yapılandırma: özellik kapalı kalır
        }
    }

    private static String norm(String a) {
        String s = a.trim().toLowerCase();
        return s.endsWith(":25565") ? s.substring(0, s.length() - 6) : s;
    }

    private static void onJoin(Minecraft mc) {
        ServerData sd = mc.getCurrentServer();
        if (sd == null) {
            currentAddr = "";
            return;
        }
        currentAddr = norm(sd.ip);
        attempts = 0;
        rejoinTicks = -1;
        String cmd = COMMANDS.get(currentAddr);
        if (Mod.AUTOJOIN.on && cmd != null && !cmd.isEmpty()) {
            loginCmd = cmd;
            loginTicks = 30;
        }
    }

    private static void onDisconnect() {
        if (!currentAddr.isEmpty()) lastAddr = currentAddr;
        currentAddr = "";
        loginTicks = -1;
    }

    private static void onDisconnectedScreen() {
        if (!Mod.AUTOJOIN.on || !rejoinOn || lastAddr.isEmpty() || rejoinTicks >= 0) return;
        if (!REJOIN.getOrDefault(lastAddr, true)) return;
        if (attempts >= maxTries) {
            Hud.pushNote("Yeniden bağlanma durduruldu (" + maxTries + " deneme)", false);
            lastAddr = "";
            return;
        }
        attempts++;
        rejoinTicks = delaySec * 20;
        Hud.pushNote("Yeniden bağlanılıyor: " + delaySec + " sn (deneme " + attempts + "/" + maxTries + ")", true);
    }

    private static void tick(Minecraft mc) {
        if (loginTicks >= 0 && --loginTicks == 0) {
            var conn = mc.getConnection();
            if (conn != null && mc.player != null && !loginCmd.isEmpty()) conn.sendCommand(loginCmd);
            loginCmd = "";
        }
        if (rejoinTicks >= 0) {
            if (!(mc.screen instanceof DisconnectedScreen)) { // kullanıcı ekrandan çıktı: iptal
                rejoinTicks = -1;
                return;
            }
            if (--rejoinTicks <= 0) {
                rejoinTicks = -1;
                String addr = lastAddr;
                ServerData data = new ServerData("Denezo", addr, ServerData.Type.OTHER);
                ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc,
                        ServerAddress.parseString(addr), data, false, null);
            }
        }
    }
}
