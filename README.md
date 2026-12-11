<p align="center">
  <img src="src/main/resources/ikon/uygulama_ikonu.png" alt="GameArc Logo" width="112" />
</p>

# GameArc

Java 17, Swing (FlatLaf Dark + Özel Java2D Arayüz) ve MySQL kullanılarak geliştirilmiş masaüstü oyun yönetim merkezidir. Steam, Epic Games, Riot Games ve yerel oyunları tek bir modern arayüzde toplar; Türkçe yama, klip, save yedeği, disk analizi ve RAM optimizasyonu işlemlerini otomatikleştirir.

## Öne Çıkan Özellikler

- **Çoklu Platform Kütüphane Çekme:** Steam, Epic Games ve Riot Games kütüphanelerindeki oyunları ve resmi kapak görsellerini otomatik algılar.
- **Dinamik Renk Teması (Adaptive UI) & 3D Kartlar:** Seçilen oyunun kapak görselindeki baskın renklere göre 60 FPS yumuşak tema geçişi ve fareyi takip eden 3D parallax poster kartları.
- **Otomatik Oynama Süresi Takibi:** Uygulama içinden veya masaüstünden açılan oyunların oynama sürelerini arka planda algılayıp MySQL veritabanına işler.
- **Türkçe Yama Yöneticisi:** `.zip`, `.rar`, `.7z`, `.pak` veya klasör halindeki Türkçe yamaları otomatik oyun klasörüne yedek alarak kurar ve tek tıkla geri kaldırır.
- **Oyun Klipleri Merkezi:** NVIDIA App (ShadowPlay), Xbox Game Bar, SteelSeries GG ve AMD Adrenalin ile entegre çalışır; kısayol tuşuyla klip alır, klipleri oyunlarla eşleştirir ve istenmeyenleri tek tıkla siler.
- **Save (Kayıt) Yedekleyici:** Oyunların kayıt dosyalarını tek tıkla veya otomatik olarak yedekler ve geri yükler.
- **Disk Alanı Analizörü:** Yüklü oyunların, yamaların ve eski yedeklerin kapladığı alanı görselleştirir; gereksiz eski yedekleri temizler.
- **Oyun Modu (RAM Temizleyici):** Oyun açılmadan önce seçili arka plan uygulamalarını kapatır, oyun kapandığında tekrar başlatır.
- **Oynanacaklar Listesi, "Ne Oynasam?" Çarkı ve Raporlama:** Favoriler, puan/not sistemi, rastgele oyun seçici ve kütüphaneyi HTML/CSV olarak dışa aktarma.

## Kullanılan Teknolojiler

- **Dil:** Java 17
- **Arayüz (GUI):** Java Swing, FlatLaf 3.5.4, Java2D
- **Veritabanı:** MySQL (`mysql-connector-j 8.4.0`)
- **Araçlar:** Maven, Gson 2.11.00

## Kurulum ve Çalıştırma

1. MySQL üzerinde `veritabani.sql` dosyasını çalıştırarak `oyun_hub` veritabanını oluşturun.
2. `db.properties.example` dosyasını `db.properties` adıyla kopyalayıp kendi MySQL kullanıcı adı ve şifrenizi yazın.
3. Projeyi Maven ile derleyip çalıştırın:
   ```bash
   mvn compile package
   ```
