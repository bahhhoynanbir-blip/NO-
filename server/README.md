# DenezoEsp Arkadaşlık Sunucusu

Arkadaşlık, parti, sesli sohbet ve mini oyun için küçük bir aktarım sunucusu. Moddaki **Arkadaşlar > Ayarlar**
sekmesine bu sunucunun adresini yazarsın. Sadece aynı sunucuya bağlanan DenezoEsp kullanıcıları birbirini görür.
Mod kendisi sunucu barındırmaz; bunu sen (veya bir arkadaşın) çalıştırmalısın.

## Çalıştırma
1. Node.js 18 veya üstünü kur (nodejs.org).
2. Bu `server` klasöründe: `npm install` ardından `npm start`.
3. Sunucu `ws://localhost:8080` adresinde açılır. Aynı bilgisayardaki oyun için bu yeterli.

## Başkalarının bağlanması için
- **Kendi bilgisayarın:** router'da 8080 portunu aç ya da Tailscale / Cloudflare Tunnel kullan.
  Adres `ws://IP:8080` olur.
- **Barındırma servisi:** Render, Railway veya Fly.io gibi bir yerde Node uygulaması olarak çalıştır.
  Bu servisler `wss://` (şifreli) adres verir. Mümkünse `wss://` kullan.
- `PORT` ortam değişkeni portu, `DATA_FILE` arkadaş listelerinin kaydedileceği dosyayı belirler.

## Bilmen gerekenler
- Sunucu Minecraft adını, UUID'yi ve arkadaş listelerini tutar. Ses ve mesajlar kaydedilmez, sadece iletilir.
- Kimlik doğrulaması Mojang ile yapılmaz. Bir ismi sunucuda ilk kaydeden anahtar sahibi olur
  (anahtar oyunda `config/denezoesp.properties` içinde `friendToken` olarak durur, kimseyle paylaşma).
- Bir istemci saniyede en fazla 15 mesaj ve 90 ses paketi gönderebilir. Parti en fazla 8 kişi, arkadaş listesi 100 kişidir.
