package com.denezo.esp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Her modülün kendi ayar sayfası (kartın dişlisine basınca açılır). Temaya uyumlu, animasyonlu kontroller. */
public final class ModSettingsScreen extends BaseScreen {
    private static final int W = 300;

    private final Mod mod;
    private final Screen parent;
    private int px, py, pw, ph, rowY;
    private boolean dry;
    private final List<Object[]> notes = new ArrayList<>(); // {String text, Integer y}
    private EditBox nameBox;

    public ModSettingsScreen(Mod mod, Screen parent) {
        super(Component.literal(mod.label + " ayarları"));
        this.mod = mod;
        this.parent = parent;
    }

    private int x() { return this.width / 2 - W / 2; }

    @Override
    protected boolean dropIsMenuBg() {
        return false;
    }

    // ------------------------------------------------------------ satır sarmalayıcıları (dry = sadece yükseklik say)

    private void tog(String label, BooleanSupplier get, Runnable flip) {
        if (!dry) addToggle(x(), rowY, W, label, get, flip);
        rowY += 24;
    }

    private void sld(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set,
                     int min, int max, int step, java.util.function.IntFunction<String> fmt, boolean rescan) {
        if (!dry) addSlider(x(), rowY, W, label, get, set, min, max, step, fmt, rescan);
        rowY += 30;
    }

    private void chc(String label, java.util.function.Supplier<String> value, java.util.function.IntConsumer step) {
        if (!dry) addChoice(x(), rowY, W, label, value, step);
        rowY += 24;
    }

    private void act(String label, Runnable r) {
        if (!dry) addAction(x(), rowY, W, label, r);
        rowY += 24;
    }

    private void col() {
        if (!dry) addColor(x(), rowY, W, "Renk", () -> mod.colorIdx, i -> mod.colorIdx = i);
        rowY += 24;
    }

    private void note(String text) {
        if (!dry) notes.add(new Object[]{text, rowY});
        rowY += 11;
    }

    private void gap() { rowY += 4; }


    // ------------------------------------------------------------ içerik

    private void hudSize(Hud.Elem e) {
        int i = e.ordinal();
        sld("Boyut", () -> EspConfig.hudScale[i], v -> EspConfig.hudScale[i] = v, 50, 200, 10, v -> "%" + v, false);
        sld("Konum X", () -> EspConfig.hudOff[i * 2], v -> EspConfig.hudOff[i * 2] = v, -600, 600, 5, v -> (v > 0 ? "+" : "") + v + " px", false);
        sld("Konum Y", () -> EspConfig.hudOff[i * 2 + 1], v -> EspConfig.hudOff[i * 2 + 1] = v, -400, 400, 5, v -> (v > 0 ? "+" : "") + v + " px", false);
    }

    private void opacity() {
        sld("Opaklık", () -> mod.alpha, v -> mod.alpha = v, 20, 220, 10, EspScreenText::num, false);
    }

    private void content() {
        switch (mod) {
            case STORAGE, BASE, SPAWNER, CPVP, ENTITIES, CUSTOM -> {
                opacity();
                sld("Kutu boyutu", () -> mod.size, v -> mod.size = v, 50, 110, 10, v -> "%" + v, false);
                col();
                tog("Tracer (ok)", () -> mod.tracer, () -> mod.tracer = !mod.tracer);
                if (mod == Mod.CUSTOM) {
                    act("Blok listesini düzenle (" + CustomBlocks.ids().size() + ")",
                            () -> Minecraft.getInstance().setScreen(new BlockListScreen(this)));
                }
            }
            case SUS_CHUNK -> {
                opacity();
                col();
                sld("Hassasiyet eşiği", () -> EspConfig.susThreshold, v -> EspConfig.susThreshold = v, 3, 60, 1, EspScreenText::num, true);
                note("Chunk'ın dört kenarı ve her 16 blokta bir halka çizilir (tel kafes).");
            }
            case UNDERGROUND -> {
                opacity();
                col();
                sld("Yer altı eşiği", () -> EspConfig.ugThreshold, v -> EspConfig.ugThreshold = v, 2, 40, 1, EspScreenText::num, true);
                note("Yüzeyin altında meşale, kapı, yatak ve depo yoğunluğuna bakar.");
            }
            case VOIDS -> {
                opacity();
                col();
                note("Yer altında dışarıyla bağlantısı olmayan kutu şeklindeki boşlukları işaretler.");
            }
            case WAYPOINTS -> {
                opacity();
                col();
                act("Buraya waypoint ekle", () -> Waypoints.addHere(""));
                act("Waypoint listesi (" + Waypoints.all().size() + ")",
                        () -> Minecraft.getInstance().setScreen(new WaypointScreen(this)));
                note("Dünyada disk + ışın, HUD bilgisinde en yakın waypoint gösterilir.");
            }
            case CHUNKBORDER -> {
                opacity();
                col();
                note("Bulunduğun chunk'ın sınırlarını çizer.");
            }
            case ALERTS -> {
                sld("Bildirim sıklığı", () -> EspConfig.alertSeconds, v -> EspConfig.alertSeconds = v, 5, 120, 5, v -> v + " sn", false);
                sld("Ekranda kalma", () -> EspConfig.toastSeconds, v -> EspConfig.toastSeconds = v, 2, 12, 1, v -> v + " sn", false);
                act("Test bildirimi göster", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    int bx = mc.player != null ? mc.player.getBlockX() + 40 : 0;
                    int by = mc.player != null ? mc.player.getBlockY() : 64;
                    int bz = mc.player != null ? mc.player.getBlockZ() + 25 : 0;
                    Toasts.show(new Scanner.Alert(false, bx, by, bz, 14));
                });
            }
            case MEMORY -> {
                sld("Hafıza menzili", () -> EspConfig.memoryChunks, v -> EspConfig.memoryChunks = v, 16, 128, 8, v -> v + " chunk", false);
                act("Hafızayı temizle", Scanner::clearMemory);
            }
            case FREECAM -> {
                sld("Hız", () -> EspConfig.freecamSpeed, v -> EspConfig.freecamSpeed = v, 1, 10, 1, EspScreenText::num, false);
                note("W/A/S/D + Space/Shift ile uç, Sprint 2x. Karakter yerinde kalır.");
            }
            case OVERLAY -> {
                opacity();
                col();
                note("Baktığın blok animasyonlu çizilir (nabız, kayan ışık, kenar çubukları).");
            }
            case SKYBOX -> {
                chc("Tema", () -> Sky.name(EspConfig.skyTheme),
                        d -> EspConfig.skyTheme = Math.floorMod(EspConfig.skyTheme + d, Sky.count()));
                act("Özel sky resmini yeniden yükle", () -> {
                    dropStatus = SkyImage.reload();
                    rebuildWidgets();
                });
                gap();
                note("Bir resmi bu pencereye sürükleyip bırak: otomatik 'Özel Resim' olur.");
                note("2:1 panorama en iyisidir. Sky, render mesafene göre ayarlanır.");
                if (!dropStatus.isEmpty()) note(dropStatus);
            }
            case TRACERS -> {
                sld("Kalınlık", () -> EspConfig.tracerWidth, v -> EspConfig.tracerWidth = v, 20, 200, 10, v -> "%" + v, false);
                sld("En fazla ok", () -> EspConfig.tracerMax, v -> EspConfig.tracerMax = v, 10, 200, 10, EspScreenText::num, false);
                sld("Menzil", () -> EspConfig.tracerRange, v -> EspConfig.tracerRange = v, 32, 256, 16, v -> v + " blok", false);
            }
            case OUTLINE -> {
                sld("Menzil", () -> EspConfig.outlineRange, v -> EspConfig.outlineRange = v, 16, 128, 8, v -> v + " blok", false);
                sld("Kalınlık", () -> EspConfig.outlineThick, v -> EspConfig.outlineThick = v, 1, 6, 1, EspScreenText::num, false);
            }
            case FULLBRIGHT -> {
                note("İstemci tarafında gece görüşü efekti uygular. Sunucuya bildirilmez.");
                note("Kapatınca efekt hemen kalkar.");
            }
            case FOV -> {
                sld("FOV", () -> EspConfig.fovValue, v -> EspConfig.fovValue = v, 30, 150, 1, EspScreenText::num, false);
                note("Oyundaki FOV çubuğunun 110 sınırını aşar (en fazla 150).");
                note("Kamera hesabına küçük bir ek takılır; sürüm uyuşmazsa FOV değişmez.");
            }
            case ZOOM -> {
                sld("Zoom katsayısı", () -> EspConfig.zoomLevel, v -> EspConfig.zoomLevel = v, 2, 10, 1, v -> v + "x", false);
                note("Tuş: Ayarlar > Kontroller > Tuş Atamaları > Diğer > Zoom (varsayılan C).");
                note("Tuşu basılı tutunca yakınlaşır, bırakınca yumuşakça döner.");
            }
            case HUDLIST -> {
                hudSize(Hud.Elem.LIST);
                chc("Yazı stili", () -> new String[]{"Çubuklu", "Düz", "Neon"}[EspConfig.listStyle],
                        d -> EspConfig.listStyle = Math.floorMod(EspConfig.listStyle + d, 3));
                chc("Renk", () -> new String[]{"RGB", "Black RGB", "Mor", "Beyaz"}[EspConfig.listColor],
                        d -> EspConfig.listColor = Math.floorMod(EspConfig.listColor + d, 4));
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note("Sağ üstte açık olan özelliklerin listesi, harf harf renk geçişli.");
            }
            case ISLAND -> {
                hudSize(Hud.Elem.ISLAND);
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                gap();
                note("Çalan müziği gösterir (Spotify, YouTube vb., tarayıcı dahil).");
                note("Windows medya oturumunu okur; Island/Sözler kapalıyken hiçbir şey çalışmaz.");
                if (!MediaInfo.error.isEmpty()) note(MediaInfo.error);
                else note(MediaInfo.present ? "Şu an: " + MediaInfo.title : "Şu an çalan müzik algılanmadı");
            }
            case LYRICS -> {
                hudSize(Hud.Elem.LYRICS);
                chc("Gösterim", () -> EspConfig.lyricsInIsland ? "Island içinde" : "Ayrı pencere",
                        d -> EspConfig.lyricsInIsland = !EspConfig.lyricsInIsland);
                sld("Söz kaydırma", () -> EspConfig.lyricsOffset, v -> EspConfig.lyricsOffset = v, -3000, 3000, 100,
                        v -> (v > 0 ? "+" : "") + v + " ms", false);
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note("Sözler lrclib.net'ten alınır (sadece şarkı adı ve sanatçı gönderilir).");
                note("Söz geç/erken kalıyorsa kaydırmayı ayarla.");
                if (!Lyrics.status.isEmpty()) note(Lyrics.status);
            }
            case INFO, ARMOR, KEYS, EFFECTS, COUNTER -> {
                hudSize(Hud.Elem.valueOf(mod.name()));
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note(switch (mod) {
                    case INFO -> "FPS, ping, koordinat, yön, saat ve en yakın waypoint.";
                    case ARMOR -> "Zırh ve eldeki eşyanın dayanıklılığı.";
                    case KEYS -> "W/A/S/D ve fare tıkları, CPS sayacı.";
                    case EFFECTS -> "Aktif iksir efektleri ve kalan süre.";
                    default -> "Totem, patlayıcı iksir, inci, altın elma ve kristal sayısı.";
                });
            }
            case SNOW -> {
                sld("Yoğunluk", () -> EspConfig.snowAmount, v -> EspConfig.snowAmount = v, 10, 200, 10, EspScreenText::num, false);
                note("Ekranda yağan kar efekti (sadece görsel).");
            }
            case NAMECHANGER -> {
                if (!dry) {
                    nameBox = new EditBox(this.font, x(), rowY, W - 70, 20, Component.literal("isim"));
                    nameBox.setMaxLength(32);
                    nameBox.setValue(EspConfig.fakeName);
                    nameBox.setHint(Component.literal("gösterilecek isim"));
                    addRenderableWidget(nameBox);
                    addAction(x() + W - 66, rowY, 66, "Uygula", () -> {
                        EspConfig.fakeName = nameBox.getValue().trim();
                        Mod.NAMECHANGER.on = !EspConfig.fakeName.isEmpty();
                        EspConfig.save();
                        rebuildWidgets();
                    });
                }
                rowY += 28;
                note("Sadece SENİN ekranında: sunucu/sistem mesajlarında ve free cam'de");
                note("kendi vücudunun üstünde gerçek adın yerine bu isim görünür.");
                note("Diğer oyuncular ve sunucu gerçek adını görmeye devam eder.");
                note("Şu an: " + (EspConfig.fakeName.isEmpty() ? "(boş)" : EspConfig.fakeName));
            }
            case KARAMBIT -> {
                chc("Desen", () -> Packs.KNIFE_NAMES[EspConfig.knifeStyle], d -> {
                    EspConfig.knifeStyle = Math.floorMod(EspConfig.knifeStyle + d, Packs.KNIFE_NAMES.length);
                    if (mod.on) Packs.sync();
                });
                gap();
                note("Tüm kılıçlar seçtiğin bıçağa dönüşür (2 karambit, 2 kelebek bıçağı).");
                note("Dokular animasyonludur. Değişince kaynaklar yeniden yüklenir.");
                if (!Packs.status.isEmpty()) note(Packs.status);
            }
            case GLINT -> {
                chc("Renk", () -> Packs.GLINT_NAMES[EspConfig.glintStyle], d -> {
                    EspConfig.glintStyle = Math.floorMod(EspConfig.glintStyle + d, Packs.GLINT_NAMES.length);
                    if (mod.on) Packs.sync();
                });
                gap();
                note("Büyülü eşyaların parıltı rengini değiştirir (kaynak paketi).");
            }
            case TITLEMENU -> {
                chc("Resim", () -> new String[]{"Denezo resmi", "Kendi resmim", "Çizim"}[Math.max(0, Math.min(2, EspConfig.titleArt))], d -> EspConfig.titleArt = (EspConfig.titleArt + 1) % 3);
                sld("Saç dalgası", () -> EspConfig.titleWave, v -> EspConfig.titleWave = v, 0, 200, 10, v -> "%" + v, false);
                tog("Yaprak parçacıkları", () -> EspConfig.titleParticles, () -> EspConfig.titleParticles = !EspConfig.titleParticles);
                tog("Göz kırpma", () -> EspConfig.titleBlink, () -> EspConfig.titleBlink = !EspConfig.titleBlink);
                note("Vanilla ana menünün yerine Denezo ana menüsü açılır. Kapatırsan normal menü döner.");
                note("Kendi resmim: ana menüdeyken sevdiğin resmi pencereye sürükle-bırak. Resim sadeleştirilir, koyu saç bölgeleri dalgalanır.");
                note("Düz renkli, koyu saçlı çizimlerde en iyi sonucu verir.");
            }
            case VIEWMODEL -> {
                sld("Eşya boyutu", () -> EspConfig.vmScale, v -> EspConfig.vmScale = v, 20, 250, 5, v -> "%" + v, false);
                sld("Sağa / sola", () -> EspConfig.vmX, v -> EspConfig.vmX = v, -100, 100, 5, v -> (v > 0 ? "+" : "") + v, false);
                sld("Yukarı / aşağı", () -> EspConfig.vmY, v -> EspConfig.vmY = v, -100, 100, 5, v -> (v > 0 ? "+" : "") + v, false);
                sld("İleri / geri", () -> EspConfig.vmZ, v -> EspConfig.vmZ = v, -100, 100, 5, v -> (v > 0 ? "+" : "") + v, false);
                sld("Eğim (dönüş)", () -> EspConfig.vmRot, v -> EspConfig.vmRot = v, -180, 180, 5, v -> v + "°", false);
                act("Sıfırla", () -> {
                    EspConfig.vmScale = 100; EspConfig.vmX = 0; EspConfig.vmY = 0; EspConfig.vmZ = 0; EspConfig.vmRot = 0;
                    rebuildWidgets();
                });
                note("Elindeki eşyanın ve elinin ekrandaki boyutunu ve yerini değiştirir.");
                note("Sadece senin ekranında görünür, başkaları normal görür. Sunucuya etkisi yoktur.");
                note("Kamera koduna küçük bir ek takılır; sürüm uyuşmazsa değişmez.");
            }
            case SWING -> {
                sld("El animasyon hızı", () -> EspConfig.swingPct, v -> EspConfig.swingPct = v, 5, 250, 5, v -> "%" + v, false);
                note("Sadece kendi vuruş animasyonunun hızı (%5 = çok yavaş, %100 = normal). Vuruş hızını/cooldown'u değiştirmez.");
                note("Kamera/animasyon koduna küçük bir ek takılır; sürüm uyuşmazsa değişmez.");
            }
            case OPTIMIZER -> {
                chc("Seviye", () -> EspConfig.optLevel == 1 ? "Güvenli" : "Agresif", d -> {
                    EspConfig.optLevel = EspConfig.optLevel == 1 ? 2 : 1;
                    Optimizer.sync();
                });
                gap();
                note("Altı optimize modülünün hepsini birden açar: parçacık, bulut, gölge, mesafe, FPS sınırı, biyom geçişi.");
                note("Agresif: ek olarak simülasyon mesafesini 6 chunk'a indirir.");
                note("Render mesafesine ve DenezoEsp modüllerine dokunmaz (ESP menzili aynı kalır).");
                note("Kapatınca senin eski oyun ayarların geri yüklenir.");
                act("Mod Bağlantıları (Sodium, Iris...)", () -> Minecraft.getInstance().setScreen(new ModLinksScreen(this)));
            }
            case OPT_PARTICLES -> note("Parçacıkları en aza indirir. Kapatınca eski değer geri gelir.");
            case OPT_CLOUDS -> note("Bulutları kapatır. Kapatınca eski değer geri gelir.");
            case OPT_SHADOWS -> note("Varlık gölgelerini kapatır; çok oyuncu/mob olan yerde FPS kazandırır.");
            case OPT_DISTANCE -> {
                chc("Seviye", () -> EspConfig.optLevel == 1 ? "Güvenli" : "Agresif", d -> {
                    EspConfig.optLevel = EspConfig.optLevel == 1 ? 2 : 1;
                    Optimizer.sync();
                });
                note("Varlık çizim mesafesini kısar. Agresif: simülasyon mesafesi de 6 chunk'a iner.");
                note("Render mesafesine dokunmaz, ESP menzili aynı kalır.");
            }
            case OPT_FRAMERATE -> note("VSync'i kapatır ve FPS sınırını kaldırır (260). Ekranda yırtılma olabilir.");
            case OPT_BIOME -> note("Biyom renk geçişini kapatır; sınırlarda keskin renk değişimi olur, FPS artar.");
            case NOTIFY -> note("Bir modülü açıp kapatınca altta 'AÇILDI / KAPANDI' kartı kayarak gelir.");
            case GLOVES -> {
                chc("Stil", () -> new String[]{"Neon", "Gece", "Alev", "Buz"}[EspConfig.gloveStyle],
                        d -> EspConfig.gloveStyle = Math.floorMod(EspConfig.gloveStyle + d, 4));
                sld("Boyut", () -> EspConfig.gloveScale, v -> EspConfig.gloveScale = v, 50, 200, 10, v -> "%" + v, false);
                tog("İki el", () -> EspConfig.gloveBoth, () -> EspConfig.gloveBoth = !EspConfig.gloveBoth);
                note("Ekranın altında CS tarzı eldiven çizer; vuruşta yumruk atar.");
                note("Bu bir ekran katmanıdır, elindeki gerçek kol modelini değiştirmez.");
            }
            case NO_BOB -> note("Yürürken kameranın sallanmasını kapatır (oyun ayarı, kapatınca eski değer gelir).");
            case NO_TILT -> note("Hasar alınca kameranın yana yatmasını kapatır.");
            case CALM_FOV -> note("Koşma/hız efektinin FOV'u değiştirmesini kapatır.");
            case NO_DARK -> note("Bulantı ve karanlık efektlerinin ekranı bozmasını azaltır.");
            case NO_FLASH -> note("Şimşek çakınca gökyüzünün beyaza dönmesini kapatır.");
            case INTRO -> {
                chc("Stil", () -> new String[]{"Sinematik", "Tarama", "Glitch"}[EspConfig.introStyle],
                        d -> EspConfig.introStyle = Math.floorMod(EspConfig.introStyle + d, 3));
                sld("Süre", () -> EspConfig.introSeconds, v -> EspConfig.introSeconds = v, 2, 6, 1, v -> v + " sn", false);
                act("Önizle", Intro::play);
                note("İlk ESP modülünü açınca kısa bir giriş sahnesi oynar (siyah şeritler, başlık, sistem yazısı).");
                note("Sadece ekran katmanıdır, kamerana dokunmaz.");
            }
            case COMPASS -> {
                hudSize(Hud.Elem.COMPASS);
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note("Üstte yön çubuğu: N/E/S/W, derece ve waypoint işaretleri.");
            }
            case DEATHPOINT -> note("Öldüğünde koordinatını otomatik Waypoint olarak kaydeder ve kart gösterir.");
            case LOWHP -> {
                sld("Can eşiği", () -> EspConfig.lowHp, v -> EspConfig.lowHp = v, 2, 10, 1, v -> (v / 2f) + " kalp", false);
                note("Canın eşiğin altına düşünce ekran kenarları kırmızı nabız atar.");
            }
            case DURABILITY -> {
                sld("Uyarı eşiği", () -> EspConfig.durPct, v -> EspConfig.durPct = v, 5, 30, 1, v -> "%" + v, false);
                note("Elindeki eşya veya zırhın dayanıklılığı eşiğin altına inince kart gösterir.");
            }
            case RADAR -> {
                hudSize(Hud.Elem.RADAR);
                sld("Menzil", () -> EspConfig.radarRange, v -> EspConfig.radarRange = v, 16, 128, 8, v -> v + " blok", false);
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note("Yakındaki oyuncuları (kırmızı) ve düşman mobları (turuncu) kuşbakışı gösterir.");
                note("Sadece sunucunun sana zaten gönderdiği varlıkları gösterir; baktığın yön yukarıdır.");
            }
            case CLOCK -> {
                hudSize(Hud.Elem.CLOCK);
                note("Oyun içi saat ve gün, gerçek saat ve oturum süresi.");
            }
            case SPEED -> {
                hudSize(Hud.Elem.SPEED);
                note("Yatay hızını blok/sn olarak gösterir (koşu yaklaşık 5.6).");
            }
            case ITEMCOUNT -> {
                hudSize(Hud.Elem.ITEMCOUNT);
                note("Elindeki eşyadan envanterinde toplam kaç tane olduğunu gösterir.");
            }
            case NO_AUTOJUMP -> note("Otomatik zıplamayı kapatır (oyun ayarı, kapatınca eski değer gelir).");
            case TOGGLE_SNEAK -> note("Eğilme tuşunu bas-bırak (toggle) yapar: bir kez bas eğil, bir daha bas kalk.");
            case CHAT_FADE -> note("Sohbet arka planını ve yazısını şeffaflaştırır.");
            case COORDS, FPSHUD, PINGHUD, RAM, HEALTH, PLAYERLIST, TARGET, WATERMARK, BLOCKINFO, FRAMEGRAPH, LIGHT -> {
                hudSize(Hud.Elem.valueOf(mod.name()));
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note(switch (mod) {
                    case COORDS -> "XYZ ve karşı boyuttaki koordinat (Nether/Overworld 8 kat).";
                    case FPSHUD -> "FPS sayacı: yeşil 60+, sarı 30+, kırmızı altı.";
                    case PINGHUD -> "Sunucu gecikmesi (ms).";
                    case RAM -> "Oyunun kullandığı bellek ve üst sınırı.";
                    case HEALTH -> "Can, emilim kalpleri ve açlık çubukları.";
                    case PLAYERLIST -> "Yakındaki oyuncular: isim, mesafe, can (en yakın 6).";
                    case TARGET -> "Baktığın canlının adı, canı ve mesafesi.";
                    case WATERMARK -> "Üstte küçük DenezoEsp etiketi.";
                    case BLOCKINFO -> "Baktığın bloğun adı ve koordinatı.";
                    case FRAMEGRAPH -> "Son 60 karenin süresi (ms) çubuk grafik olarak.";
                    default -> "Bulunduğun noktanın ışık seviyesi; 0 ise düşman mob doğabilir (yaklaşık).";
                });
            }
            case CROSSHAIR -> {
                opacity();
                col();
                note("Ekranın ortasına renkli bir nokta çizer (vanilla artı da durur).");
            }
            case SCREEN_GLOW -> {
                opacity();
                col();
                note("Ekranın kenarlarında renkli parıltı çerçevesi. RGB seçersen renk akar.");
            }
            case SCREEN_TINT -> {
                opacity();
                col();
                note("Tüm ekrana hafif renk filtresi koyar (göz yormayan tonlar için).");
            }
            case COPYCOORD -> note("Kartı açınca koordinatın panoya kopyalanır (tek seferlik, modül açık kalmaz).");
            case QUICKWP -> note("Kartı açınca bulunduğun yere waypoint ekler (tek seferlik).");
            case AFK -> {
                sld("Süre", () -> EspConfig.afkMin, v -> EspConfig.afkMin = v, 1, 15, 1, v -> v + " dk", false);
                note("Bu süre boyunca hareket etmezsen kart gösterir.");
            }
            case HOTBARNUM -> note("Hotbar yuvalarının üstüne 1-9 numaraları yazar; seçili olan renkli.");
            case SUBTITLES, REDUCED_DEBUG, CHAT_SMALL, TEXT_BG, GLINT_OFF, DISTORTION_OFF, SENS_LOW, MUTE_MUSIC,
                 MUTE_WEATHER, MUTE_AMBIENT, TOGGLE_SPRINT, RAW_INPUT, DISCRETE_SCROLL -> {
                note("Oyunun bir ayarını değiştirir; kapatınca senin eski değerin geri gelir.");
                note(switch (mod) {
                    case SUBTITLES -> "Altyazıları açar.";
                    case REDUCED_DEBUG -> "F3 ekranında koordinatları gizler.";
                    case CHAT_SMALL -> "Sohbet yazı boyutunu %70'e düşürür.";
                    case TEXT_BG -> "Sohbet ve yazı arka planını kaldırır.";
                    case GLINT_OFF -> "Büyülü eşyaların parıltısını kapatır.";
                    case DISTORTION_OFF -> "Portal ve hasar gibi bozulma efektlerini kapatır.";
                    case SENS_LOW -> "Fare hassasiyetini %25'e düşürür (hassas nişan için).";
                    case MUTE_MUSIC -> "Müzik ses seviyesini sıfırlar.";
                    case MUTE_WEATHER -> "Yağmur/fırtına sesini sıfırlar.";
                    case MUTE_AMBIENT -> "Ortam (mağara vb.) seslerini sıfırlar.";
                    case TOGGLE_SPRINT -> "Koşu tuşunu bas-bırak (toggle) yapar.";
                    case RAW_INPUT -> "Ham fare girişini açar (işletim sistemi ivmesi olmadan).";
                    default -> "Fare tekerleğini adım adım kaydırır.";
                });
            }
            case ESP_VISUALS -> {
                chc("Stil", () -> new String[]{"Dolu", "Parıltı", "Köşe", "Çerçeve"}[EspConfig.espStyle],
                        d -> EspConfig.espStyle = Math.floorMod(EspConfig.espStyle + d, 4));
                sld("Parıltı hızı", () -> EspConfig.espPulse, v -> EspConfig.espPulse = v, 50, 250, 10, v -> "%" + v, false);
                tog("Uzakta sol", () -> EspConfig.espFade, () -> EspConfig.espFade = !EspConfig.espFade);
                note("Parıltı: kutular nabız atar ve dış ışık kabuğu çizer. Köşe/Çerçeve: sadece 56 blok içinde.");
                note("Çok kutu varsa FPS için bir kısmı sade çizilir.");
            }
            case KNIFE_TRICKS -> {
                chc("Bıçak", () -> new String[]{"Karambit", "Kelebek", "Skin'e göre"}[EspConfig.trickType],
                        d -> EspConfig.trickType = Math.floorMod(EspConfig.trickType + d, 3));
                chc("Hareket", () -> new String[]{"Çevir", "Fırlat", "Oyna", "Kombo", "Rastgele"}[EspConfig.trickAnim],
                        d -> EspConfig.trickAnim = Math.floorMod(EspConfig.trickAnim + d, 5));
                chc("Desen", () -> Tricks.STYLE_NAMES[EspConfig.trickStyle],
                        d -> EspConfig.trickStyle = Math.floorMod(EspConfig.trickStyle + d, 4));
                chc("Konum", () -> new String[]{"Sağ", "Orta", "Sol"}[EspConfig.trickPos],
                        d -> EspConfig.trickPos = Math.floorMod(EspConfig.trickPos + d, 3));
                sld("Boyut", () -> EspConfig.trickScale, v -> EspConfig.trickScale = v, 50, 200, 10, v -> "%" + v, false);
                tog("Boşta kendiliğinden", () -> EspConfig.trickAuto, () -> EspConfig.trickAuto = !EspConfig.trickAuto);
                act("Çevir (önizle)", Tricks::play);
                note("Bıçak Çevir tuşu (varsayılan G, Kontroller'den değişir) ile oynar.");
                note("Ekran katmanıdır; elindeki gerçek eşya modeli değişmez.");
            }
            case HITRING -> {
                opacity();
                col();
                note("Vurduğunda nişangâhın çevresinde genişleyen halka çıkar.");
            }
            case STOPWATCH -> {
                hudSize(Hud.Elem.STOPWATCH);
                act("Sıfırla", () -> Hud.stopwatchStart = System.nanoTime());
                note("Modülü açınca saymaya başlar; 'Sıfırla' veya kapat-aç ile baştan.");
            }
            case FRIENDS -> {
                act("Arkadaşlar menüsünü aç", () -> Minecraft.getInstance().setScreen(new FriendsScreen(this)));
                tog("DM bildirimi", () -> EspConfig.notifyDm, () -> EspConfig.notifyDm = !EspConfig.notifyDm);
                tog("Çevrimiçi bildirimi", () -> EspConfig.notifyPresence, () -> EspConfig.notifyPresence = !EspConfig.notifyPresence);
                tog("Parti bildirimi", () -> EspConfig.notifyParty, () -> EspConfig.notifyParty = !EspConfig.notifyParty);
                note("Durum: " + Net.status);
                note("Sadece DenezoEsp kullananlar birbirini görür. Sunucu adresi menüden girilir.");
            }
            case VOICE -> {
                chc("Mod", () -> EspConfig.voiceMode == 0 ? "Bas-konuş" : "Açık mikrofon",
                        d -> { EspConfig.voiceMode = Math.floorMod(EspConfig.voiceMode + d, 2); Voice.mode = EspConfig.voiceMode; });
                sld("Ses seviyesi", () -> EspConfig.voiceVol, v -> { EspConfig.voiceVol = v; Voice.volume = v; }, 0, 200, 10, v -> "%" + v, false);
                sld("Mikrofon eşiği", () -> EspConfig.voiceGate, v -> { EspConfig.voiceGate = v; Voice.gate = v; }, 200, 4000, 100, v -> Integer.toString(v), false);
                note("Mikrofon sadece bir partideyken ve bu modül açıkken kullanılır.");
                note("Bas-konuş tuşu: Kontroller > 'Sesli Parti: Bas-Konuş' (varsayılan V).");
            }
            case NAMETAG -> {
                tog("Kendi simgem de görünsün", () -> EspConfig.nametagSelf, () -> EspConfig.nametagSelf = !EspConfig.nametagSelf);
                note("DenezoEsp kullanan oyuncuların üstünde küçük simge ve BETA yazısı çıkar.");
                note("Ekran katmanıdır; birinci kişi görünümünde ve Free Cam'de çizilir.");
            }
            case AUTOJOIN -> {
                note("Denezo Client ile kayıtlı sunucuya girince giriş komutunu bir kez gönderir.");
                note("Atılırsan veya bağlantı koparsa kendiliğinden yeniden girer (ayarlar launcher'da).");
                note("Kendi isteğinle çıkınca tekrar girmez. Launcher olmadan hiçbir şey yapmaz.");
            }
            case PARTYHUD -> {
                hudSize(Hud.Elem.PARTYHUD);
                act("HUD Düzenleyici (konum)", () -> Minecraft.getInstance().setScreen(new HudEditorScreen(this)));
                note("Partideki kişileri ve konuşanı gösterir.");
            }
            case SPRINT -> note("İleri tuşuna basınca otomatik koşar (vanilla koşu tuşuyla aynı girdi).");
        }
    }

    // ------------------------------------------------------------ kurulum

    @Override
    protected void init() {
        resetControls();
        notes.clear();

        dry = true;
        rowY = 0;
        content();
        int contentH = rowY;
        dry = false;

        pw = W + 28;
        ph = Math.min(this.height - 12, contentH + 84);
        px = this.width / 2 - pw / 2;
        py = (this.height - ph) / 2;
        rowY = py + 40;
        notes.clear();
        content();

        addAction(x(), py + ph - 28, W, "Geri", this::onClose);
    }

    // ------------------------------------------------------------ çizim

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        int acc = Theme.accent(sec);
        Theme.rr(g, px - 1, py - 1, pw + 2, ph + 2, 6, Theme.alpha(acc, 0.85f));
        Theme.rr(g, px, py, pw, ph, 5, 0xFF000000 | (Theme.panel() & 0xFFFFFF));
        g.enableScissor(px, py, px + pw, py + ph);
        Theme.backdrop(g, px, py, pw, ph, sec);
        g.disableScissor();

        EspScreen.drawGear(g, px + 18, py + 18, sec * 1.5, acc);
        g.drawString(this.font, Component.literal(mod.label).withStyle(ChatFormatting.BOLD), px + 34, py + 11, Theme.text());
        g.drawString(this.font, mod.cat.label.toUpperCase() + (mod.on ? "  •  AÇIK" : "  •  KAPALI"),
                px + 34, py + 22, mod.on ? Theme.accent2(sec) : Theme.dim());
        g.fill(px + 12, py + 33, px + pw - 12, py + 34, Theme.alpha(acc, 0.5f));

        for (Object[] n : notes) {
            g.drawString(this.font, (String) n[0], x(), (Integer) n[1], Theme.dim());
        }
    }

    @Override
    public void onClose() {
        EspConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Küçük biçimlendirme yardımcısı. */
    static final class EspScreenText {
        static String num(int v) { return String.valueOf(v); }
    }
}
