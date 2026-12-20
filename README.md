# DenezoEsp BETA 4 (v0.4.13) — Fabric 1.21.11

Sadece istemci. Fabric API gerekir. Sağ Shift = menü.

## Jar'ı derleme (GitHub, bilgisayara kurulum yok)
1. github.com'da yeni repo aç, bu klasörün **içindekileri** (`.github` dahil) yükle.
2. **Actions** sekmesinde "Build jar" çalışır; bitince **DenezoEsp-jar** dosyasını indir.
3. Jar + Fabric API (1.21.11) dosyalarını `.minecraft/mods` içine koy, Fabric 1.21.11 profiliyle aç.

Kaynak paketleri (bıçak/glint) derleme sırasında `tools/gen_packs.py` ile üretilir (GitHub'da otomatik). Yerelde derlerken önce `python3 tools/gen_packs.py` çalıştır.

## Menü
Temalar: Eski, Athena, Yılbaşı. Ayarlar sekmesinden değişir. Bir resmi menüye sürükleyip bırakırsan arka plan olur.
Her kartta dişli = o modülün ayarı. RGB ve Black RGB renk seçenekleri tüm renkli modüllerde var.

## Notlar
- Dynamic Island / Şarkı Sözleri: Windows medya oturumunu PowerShell ile okur (sadece bu modüller açıkken). Sözler lrclib.net'ten gelir.
- FOV (150'ye kadar) ve El Hızı: iki küçük mixin kullanır. Hedef metot bulunamazsa sessizce atlanır, oyun açılışı bozulmaz.
- Bıçak skinleri ve Glint: mod içindeki isteğe bağlı kaynak paketleri.
- Name Changer yereldir; sadece senin ekranında görünür.


## Arkadaşlık, parti ve sesli sohbet (BETA 4.7)
- **O** tuşu veya menüdeki **Arkadaşlar** butonu arkadaş menüsünü açar. Arkadaş ekleme, özel mesaj, parti, sesli sohbet ve **Refleks Yarışı** mini oyunu burada.
- Bu sistem bir aktarım sunucusu ister. Kurulumu `server/README.md` içinde. Adresi **Arkadaşlar > Ayarlar** sekmesine yaz, **Arkadaşlık Sistemi** modülünü aç.
- **Sesli Parti:** Sadece bir partideyken mikrofon açılır. Bas-konuş tuşu V (Kontroller'den değişir) veya açık mikrofon.
- **Mod Simgesi (Nametag):** DenezoEsp kullanan oyuncuların başında elmas simge ve BETA yazısı çıkar (ekran katmanı, birinci kişi ve Free Cam).
- **Parti HUD:** Partideki kişiler ve konuşan kişi HUD'da görünür.

## Denezo Client ile birlikte (BETA 4.9)
- **Otomatik Giriş ve Yeniden Bağlan** modülü, Denezo Client'ın kayıtlı sunucu bilgileriyle çalışır. Sunucuya girince giriş komutunu bir kez gönderir, bağlantı kopunca ayarlanan gecikmeyle yeniden bağlanır.
- Launcher olmadan hiçbir şey yapmaz; şifre diske değil sadece oyun sürecinin ortam değişkenine yazılır.

## Kozmetik menüsü (BETA 4.10)
**U** tuşu ayrı bir "Kozmetik" modül listesi açar (Sağ Shift menüsünden ayrıdır, tuş Kontroller > Tuş Atamaları'ndan değişir). Şimdilik tek modül var: **Eşya Boyutu ve View Model** (dişliye bas): elindeki eşyanın boyutu, sağa-sola / yukarı-aşağı / ileri-geri konumu ve eğimi. Sadece senin ekranında görünür. Küçük bir mixin (`HeldItemMixin`) kullanır, ayrı ve zorunlu olmayan ayar dosyasındadır: Minecraft sürümünde hedef metot farklıysa bu özellik devre dışı kalır, mod açılmaya devam eder.

## Denezo ana menü (BETA 4.11)
Oyun açılınca vanilla başlık ekranı yerine Denezo ana menüsü gelir: mor, animasyonlu orijinal çizim (saçlar dalgalanır, göz kırpar, fareyle hafifçe kayar, yaprak parçacıkları). Tek Oyunculu, Çok Oyunculu, Denezo Menüsü, Ayarlar, Oyundan Çık. "Denezo Ana Menü" modülünü kapatırsan normal menü döner; dişlisinden saç dalgası, parçacık ve göz kırpmayı ayarlarsın ya da kendi resmini sürükle-bırak yaparsın. Resim `tools/gen_title_art.py` ile üretilir.

## Ana menüde kendi resmin (BETA 4.12)
"Denezo Ana Menü" dişlisinden Resim: "Kendi resmim" yap, ana menüdeyken bir resmi pencereye sürükle-bırak. Resim 16:9 hücrelere indirilip sadeleştirilir; koyu saç bölgeleri dalgalanır, fareyle hafifçe kayar. Düz renkli (anime/vektör tarzı) resimler en iyi görünür.

## Ana menüde Denezo resmi (BETA 4.13)
- Ana menü artık direkt Denezo resmini gösterir (`textures/gui/title_girl.png`). Sadece saç şeritleri dalgalanır (`title_hair.png` + `title_hair.txt`, `tools/gen_title_photo.py` ile üretilir).
- Butonlar solda, yarı saydam gri cam stilinde: 3 tam genişlik + altta yarım genişlikte Ayarlar | Oyundan Çık.
- Resim seçenekleri: Denezo resmi / Kendi resmim / Çizim (Denezo Ana Menü ayarlarından değişir).
- Not: resim sana ait kaynaktan alındı; yayınlarsan kullanım hakkı senin sorumluluğundadır.
