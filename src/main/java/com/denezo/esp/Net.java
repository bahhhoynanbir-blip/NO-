package com.denezo.esp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.function.BiConsumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * DenezoEsp arkadaşlık ağı: aktarım sunucusuna bağlanır, durumu (arkadaşlar, parti, oyun) tutar.
 * Sadece DenezoEsp kullanan oyuncular aynı sunucuya bağlanır. Bu sınıf Minecraft'a bağlı değildir;
 * ağ iş parçacığı mesajları kuyruğa koyar, {@link #process()} ana iş parçacığında durumu günceller.
 */
public final class Net {
    private Net() {}

    public static final class Friend {
        public String name;
        public boolean online, inParty;
        public int unread;
        Friend(String n, boolean o, boolean p) { name = n; online = o; inParty = p; }
    }

    public record Member(String name, int idx) {}

    public static final class Game {
        public String phase = "";          // "", "wait", "go", "result", "end"
        public int round, total;
        public long goNano;                // "go" geldiği an (yerel saat)
        public boolean early, clicked;
        public Map<String, Integer> times = new HashMap<>();
        public Map<String, Integer> scores = new HashMap<>();
        public List<String> winners = new ArrayList<>();
    }

    // ---- durum (ana iş parçacığında okunur/yazılır)
    public static volatile String status = "Bağlı değil";
    public static volatile boolean connected;
    public static volatile Set<String> onlineUuids = new HashSet<>();
    public static volatile int version;                       // arayüz yenilensin diye artar
    public static final List<Friend> friends = new ArrayList<>();
    public static final List<String> requests = new ArrayList<>();
    public static final List<String> sent = new ArrayList<>();
    public static final Map<String, List<String>> chats = new HashMap<>();   // küçük harf isim veya "#parti"
    public static int partyId;
    public static String partyHost = "";
    public static final List<Member> partyMembers = new ArrayList<>();
    public static String partyGameName = "";
    public static String inviteFrom = "";
    public static int invitePid;
    public static String lastInfo = "";
    public static Game game = new Game();
    public static String myName = "";

    /** (tür, metin) - ana iş parçacığında bildirim göstermek için. */
    public static BiConsumer<String, String> notifier = (k, t) -> { };

    // ---- bağlantı
    private static volatile boolean wanted;
    private static volatile MiniWs ws;
    private static Thread thread;
    private static String url = "", name = "", uuid = "", token = "";
    private static final ConcurrentLinkedQueue<JsonObject> INBOX = new ConcurrentLinkedQueue<>();

    public static synchronized void start(String serverUrl, String playerName, String playerUuid, String key) {
        boolean same = serverUrl.equals(url) && playerName.equals(name) && wanted;
        url = serverUrl;
        name = playerName;
        uuid = playerUuid;
        token = key;
        myName = playerName;
        if (same && thread != null && thread.isAlive()) return;
        wanted = true;
        if (thread == null || !thread.isAlive()) {
            thread = new Thread(Net::loop, "DenezoEsp-Net");
            thread.setDaemon(true);
            thread.start();
        }
    }

    public static synchronized void stop() {
        wanted = false;
        MiniWs w = ws;
        if (w != null) w.close();
        connected = false;
        status = "Bağlı değil";
        clearState();
    }

    public static boolean isWanted() { return wanted; }

    private static void clearState() {
        friends.clear();
        requests.clear();
        sent.clear();
        partyId = 0;
        partyMembers.clear();
        game = new Game();
        onlineUuids = new HashSet<>();
        version++;
    }

    private static void loop() {
        int backoff = 3;
        while (wanted) {
            try {
                status = "Bağlanıyor...";
                if (url.isBlank()) {
                    status = "Sunucu adresi girilmemiş";
                    sleep(1000);
                    continue;
                }
                connectOnce();
                backoff = 3;
            } catch (java.io.IOException | RuntimeException e) {
                status = "Bağlanamadı: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
            connected = false;
            if (!wanted) break;
            for (int i = 0; i < backoff * 10 && wanted; i++) sleep(100);
            backoff = Math.min(30, backoff * 2);
        }
        connected = false;
    }

    private static void connectOnce() throws java.io.IOException {
        CountDownLatch closed = new CountDownLatch(1);
        String[] reason = {""};
        MiniWs w = MiniWs.connect(url, new MiniWs.Listener() {
            @Override public void onText(String text) {
                try {
                    JsonElement e = JsonParser.parseString(text);
                    if (!e.isJsonObject()) return;
                    JsonObject o = e.getAsJsonObject();
                    String t = str(o, "t");
                    if (t.equals("welcome")) { connected = true; status = "Bağlı"; }
                    else if (t.equals("pong")) return;
                    INBOX.add(o);
                } catch (RuntimeException ignored) { }
            }
            @Override public void onBinary(byte[] d) {
                if (d.length > 2 && d[0] == 1) Voice.play(d[1] & 0xFF, Arrays.copyOfRange(d, 2, d.length));
            }
            @Override public void onClose(String r) { reason[0] = r; closed.countDown(); }
        });
        ws = w;
        JsonObject hello = new JsonObject();
        hello.addProperty("t", "hello");
        hello.addProperty("name", name);
        hello.addProperty("uuid", uuid);
        hello.addProperty("token", token);
        w.sendText(hello.toString());
        long lastPing = System.currentTimeMillis();
        try {
            while (wanted && w.isOpen() && closed.getCount() > 0) {
                if (closed.await(1, java.util.concurrent.TimeUnit.SECONDS)) break;
                if (System.currentTimeMillis() - lastPing > 20000) {
                    w.sendText("{\"t\":\"ping\"}");
                    lastPing = System.currentTimeMillis();
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        w.close();
        connected = false;
        status = wanted ? "Bağlantı koptu: " + reason[0] : "Bağlı değil";
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }

    // ---- gönderme
    private static void send(JsonObject o) {
        MiniWs w = ws;
        if (w != null && connected) w.sendText(o.toString());
    }

    private static JsonObject msg(String t) {
        JsonObject o = new JsonObject();
        o.addProperty("t", t);
        return o;
    }

    private static void withName(String t, String n) {
        JsonObject o = msg(t);
        o.addProperty("name", n);
        send(o);
    }

    public static void addFriend(String n) { withName("friend_add", n); }
    public static void accept(String n) { withName("friend_accept", n); }
    public static void decline(String n) { withName("friend_decline", n); }
    public static void removeFriend(String n) { withName("friend_remove", n); }
    public static void invite(String n) { withName("party_invite", n); }
    public static void kick(String n) { withName("party_kick", n); }
    public static void createParty() { send(msg("party_create")); }
    public static void leaveParty() { send(msg("party_leave")); }
    public static void joinParty(int pid) {
        JsonObject o = msg("party_join");
        o.addProperty("pid", pid);
        send(o);
    }
    public static void startGame() { send(msg("game_start")); }
    public static void stopGame() { send(msg("game_stop")); }
    public static void gameClick() {
        if (game.clicked) return;
        game.clicked = true;
        send(msg("game_click"));
    }

    public static void dm(String to, String text) {
        JsonObject o = msg("dm");
        o.addProperty("to", to);
        o.addProperty("text", text);
        send(o);
        addChat(to.toLowerCase(), "Sen: " + text);
    }

    public static void partyMsg(String text) {
        JsonObject o = msg("party_msg");
        o.addProperty("text", text);
        send(o);
        addChat("#parti", "Sen: " + text);
    }

    public static void sendVoice(byte[] frame) {
        MiniWs w = ws;
        if (w != null && connected) w.sendBinary(frame);
    }

    // ---- gelen mesajları işle (ana iş parçacığı)
    public static void process() {
        JsonObject o;
        int guard = 0;
        while ((o = INBOX.poll()) != null && guard++ < 200) handle(o);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static void addChat(String key, String line) {
        List<String> l = chats.computeIfAbsent(key, k -> new ArrayList<>());
        l.add(line);
        while (l.size() > 120) l.remove(0);
        version++;
    }

    private static Friend find(String n) {
        for (Friend f : friends) if (f.name.equalsIgnoreCase(n)) return f;
        return null;
    }

    private static void handle(JsonObject o) {
        String t = str(o, "t");
        switch (t) {
            case "welcome" -> version++;
            case "error" -> { lastInfo = str(o, "msg"); notifier.accept("error", lastInfo); version++; }
            case "info" -> { lastInfo = str(o, "msg"); notifier.accept("info", lastInfo); version++; }
            case "state" -> {
                Map<String, Integer> unread = new HashMap<>();
                for (Friend f : friends) unread.put(f.name.toLowerCase(), f.unread);
                friends.clear();
                for (JsonElement e : o.getAsJsonArray("friends")) {
                    JsonObject f = e.getAsJsonObject();
                    Friend nf = new Friend(str(f, "name"), f.get("online").getAsBoolean(), f.get("party").getAsBoolean());
                    nf.unread = unread.getOrDefault(nf.name.toLowerCase(), 0);
                    friends.add(nf);
                }
                friends.sort((a, b) -> a.online != b.online ? (a.online ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
                requests.clear();
                for (JsonElement e : o.getAsJsonArray("requests")) requests.add(e.getAsString());
                sent.clear();
                for (JsonElement e : o.getAsJsonArray("sent")) sent.add(e.getAsString());
                version++;
            }
            case "presence" -> {
                Friend f = find(str(o, "name"));
                boolean on = o.get("online").getAsBoolean();
                if (f != null) {
                    if (f.online != on) notifier.accept("presence", f.name + (on ? " çevrimiçi" : " çevrimdışı"));
                    f.online = on;
                    if (!on) f.inParty = false;
                    friends.sort((a, b) -> a.online != b.online ? (a.online ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
                    version++;
                }
            }
            case "friend_req" -> notifier.accept("friend", str(o, "from") + " arkadaşlık isteği gönderdi");
            case "dm" -> {
                String from = str(o, "from");
                addChat(from.toLowerCase(), from + ": " + str(o, "text"));
                Friend f = find(from);
                if (f != null) f.unread++;
                notifier.accept("dm", from + ": " + str(o, "text"));
            }
            case "online" -> {
                Set<String> s = new HashSet<>();
                JsonArray a = o.getAsJsonArray("uuids");
                for (JsonElement e : a) s.add(e.getAsString().toLowerCase());
                onlineUuids = s;
            }
            case "party" -> {
                int id = o.get("id").getAsInt();
                partyMembers.clear();
                partyId = id;
                if (id == 0) {
                    partyHost = "";
                    partyGameName = "";
                    game = new Game();
                } else {
                    partyHost = str(o, "host");
                    for (JsonElement e : o.getAsJsonArray("members")) {
                        JsonObject m = e.getAsJsonObject();
                        partyMembers.add(new Member(str(m, "name"), m.get("idx").getAsInt()));
                    }
                    partyGameName = o.has("game") && o.get("game").isJsonObject() ? str(o.getAsJsonObject("game"), "name") : "";
                    if (inviteFrom.length() > 0 && invitePid == id) inviteFrom = "";
                }
                version++;
            }
            case "party_msg" -> {
                String from = str(o, "from");
                addChat("#parti", from.isEmpty() ? "* " + str(o, "text") : from + ": " + str(o, "text"));
                if (!from.isEmpty()) notifier.accept("party", "[Parti] " + from + ": " + str(o, "text"));
            }
            case "party_invite" -> {
                inviteFrom = str(o, "from");
                invitePid = o.get("pid").getAsInt();
                notifier.accept("invite", inviteFrom + " seni partiye davet etti");
                version++;
            }
            case "game" -> handleGame(o);
            default -> { }
        }
    }

    private static void handleGame(JsonObject o) {
        String ev = str(o, "ev");
        Game g = game;
        switch (ev) {
            case "round" -> {
                g.phase = "wait";
                g.round = o.get("n").getAsInt();
                g.total = o.get("total").getAsInt();
                g.early = false;
                g.clicked = false;
            }
            case "go" -> { g.phase = "go"; g.goNano = System.nanoTime(); }
            case "early" -> { g.early = true; g.clicked = true; }
            case "result" -> {
                g.phase = "result";
                g.times.clear();
                for (var e : o.getAsJsonObject("times").entrySet()) g.times.put(e.getKey(), e.getValue().getAsInt());
                g.scores.clear();
                for (var e : o.getAsJsonObject("scores").entrySet()) g.scores.put(e.getKey(), e.getValue().getAsInt());
            }
            case "end" -> {
                g.phase = "end";
                g.scores.clear();
                for (var e : o.getAsJsonObject("scores").entrySet()) g.scores.put(e.getKey(), e.getValue().getAsInt());
                g.winners.clear();
                for (JsonElement e : o.getAsJsonArray("winners")) g.winners.add(e.getAsString());
                notifier.accept("game", "Oyun bitti: " + String.join(", ", g.winners) + " kazandı");
            }
            case "stop" -> game = new Game();
            default -> { }
        }
        version++;
    }
}
