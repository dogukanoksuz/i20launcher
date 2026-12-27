# i20 Launcher

Android araç teypleri için çevrimdışı, sade bir ana ekran. Kablosuz CarPlay'i ZLink üzerinden arkada bağlar, bekleme ekranlarını gizler ve görüntü hazır olunca CarPlay'e geçer.

![Ana ekran](docs/ekranlar/1-ana-ekran-gece.png)

> *An offline home screen for Topway-based Android head units. It connects wireless CarPlay through ZLink in the background, hides the loading screens and switches over when the picture is ready. The interface is in Turkish.*

## İçindekiler

- [Ekran görüntüleri](#ekran-görüntüleri)
- [Özellikler](#özellikler)
- [Ayarlar](#ayarlar)
- [Dokunma kısayolları](#dokunma-kısayolları)
- [Kurulum](#kurulum)
- [İzinler](#i̇zinler)
- [Uyumluluk](#uyumluluk)
- [CarPlay geçişi nasıl çalışıyor](#carplay-geçişi-nasıl-çalışıyor)
- [Bilinen sınırlar](#bilinen-sınırlar)
- [Derleme](#derleme)
- [Kod yapısı](#kod-yapısı)
- [Lisans](#lisans)

## Ekran görüntüleri

| | |
|---|---|
| ![Gündüz görünümü](docs/ekranlar/2-ana-ekran-gunduz.png) | ![CarPlay bağlanıyor](docs/ekranlar/3-carplay-baglaniyor.png) |
| ![Hızlı ayarlar](docs/ekranlar/4-hizli-ayarlar.png) | ![Uygulamalar](docs/ekranlar/5-uygulamalar.png) |
| ![Ayarlar](docs/ekranlar/6-ayarlar.png) | |

## Özellikler

### CarPlay
- Teyp açılınca veya uykudan uyanınca ZLink'i arkada başlatır.
- ZLink'in yeşil ve beyaz bekleme ekranlarını kendi ekranıyla örter.
- Bağlantıyı dört aşamada gösterir: ZLink başlatıldı, iPhone bulundu, iPhone bağlandı, CarPlay ekranı hazır.
- Görüntü hazır olunca CarPlay'e kendiliğinden geçer. Başka bir uygulama açıksa araya girmez.
- CarPlay'in Wi-Fi ağını uyanışta erkenden açar. Telefon 30 saniye içinde gelmezse kapatır.
- Bağlantı kurulamazsa CarPlay düğmesinde **Tekrar dene** çıkar.
- Geri vitese takılınca örtüyü kaldırır, kamera görüntüsü altta kalmaz.

### 3D araç
- OpenGL ES 2 ile gerçek zamanlı çizilen, dokunarak döndürülebilen Hyundai i20 modeli.
- Ön ve arka plakada senin yazdığın plaka görünür.
- Gökyüzü ve ışık, güneşin konumuna göre gündüzden geceye değişir. Hesap internet istemez.
- Yol, GPS hızına göre akar.
- Bağlantı sırasında araç öne döner ve selektör yapar.
- Teyp zorlanırsa grafik kalitesi kendiliğinden düşer. Araç dururken yeniden çizim yapılmaz.

### Ana ekran
- Saat, tarih ve günün saatine göre isimli karşılama.
- Alt çubukta CarPlay, Chrome, YouTube, Harita, Telefon ve Uygulamalar düğmeleri. Chrome, YouTube, Harita ve Telefon düğmelerinin açtığı uygulama değiştirilebilir.
- Türkçe sıralı uygulama listesi. Yeni yüklenen uygulamalar kendiliğinden eklenir.

### Müzik ve ses
- Çalan şarkının adı, sanatçısı, kapağı ve ilerleme çubuğu.
- CarPlay'de büyük kapak resmi ve oynatma düğmeleri.
- Çal, duraklat, önceki ve sonraki komutları. Uygulamanın tepki verdiği komut yolu öğrenilip hatırlanır.
- Teybin kendi ses seviyesini değiştiren çubuk. Android'in medya sesine dokunmaz.
- Ses tuşu çevrilince teybin penceresi yerine temaya uygun bir ses penceresi.

### Sürüş bilgileri
- Yay biçiminde GPS hız göstergesi ve isteğe bağlı hız sınırı uyarısı.
- Akü voltajı. 11,8 V altına düşünce renk değiştirir.
- Açılışta 10 saniyelik kemer hatırlatması.
- Teyp 2 saat açık kalınca mola hatırlatması. CarPlay açıkken de görünür.

### Hızlı ayarlar
Ekranın üstünden aşağı kaydırınca açılır:

| Öğe | Görevi |
|---|---|
| Wi-Fi | Açar veya kapatır. CarPlay bağlıyken kapatmak için ikinci dokunuş ister. |
| Bluetooth | Teybin Bluetooth ekranını açar |
| Sessiz | Teybin sesini kapatır veya açar |
| Görünüm | Otomatik, gündüz ve gece arasında geçer |
| Ayarlar | Launcher ayarlarını açar |
| Parlaklık | Ekran parlaklığı |
| Ses | Teybin ses seviyesi |

### Gizlilik
- İnternet izni yoktur, hiçbir yere veri göndermez.
- Ayarlar ve son konum yalnızca teypte saklanır.

## Ayarlar

Ayarlar ana ekranda görünmez. Açmak için **saate uzun bas** ya da hızlı ayarlardaki **Ayarlar** düğmesine dokun.

### CarPlay

| Ayar | Açıklama | Varsayılan |
|---|---|---|
| CarPlay uygulaması | Bağlantıyı kuracak ZLink uygulaması | Seçilmemiş |
| CarPlay'i kendiliğinden bağla | Kapalıysa CarPlay düğmesine basınca bağlanır | Açık |
| Wi-Fi ağını erken aç | CarPlay ağını uyanışta telefonu beklemeden açar | Açık |
| Sistem ayarlarını değiştirme izni | Wi-Fi ağını erken açmak için. İzin verilince gizlenir. | |
| Bağlanınca CarPlay'e geç | Ana ekran açıkken kendiliğinden geçer | Açık |
| ZLink'in bekleme ekranını ört | CarPlay gelene kadar aracı ve aşamaları gösterir | Açık |
| Üstte gösterme izni | Örtü için. İzin verilince gizlenir. | |
| ZLink ekranını izle | Erişilebilirlik servisiyle bekleme yazısını okuyup geçişi buna göre yapar. İsteğe bağlıdır. | Kapalı |
| Bekleme süresi | Hazır sinyali gelmezse en çok kaç saniye bekleneceği: 4, 6, 8, 12, 16 | 8 |
| ZLink tanı kaydı | Bağlantı adımlarının ve ZLink bileşenlerinin kaydı | |

### Görünüm

| Ayar | Açıklama | Varsayılan |
|---|---|---|
| İsmin | Karşılama yazısında görünür, en çok 20 karakter | Boş |
| Plaka | Araç modelinde görünür, en çok 12 karakter | Boş |
| Gökyüzü | Otomatik, Gündüz, Gece | Otomatik |
| Renk | Gün batımı, Buz, Nane, Beyaz | Gün batımı |
| Grafik kalitesi | Otomatik, Yüksek, Orta, Düşük | Otomatik |
| Chrome butonu | Düğmenin açacağı uygulama | Chrome |
| YouTube butonu | Düğmenin açacağı uygulama | YouTube |
| Harita butonu | Düğmenin açacağı uygulama | Seçilmemiş |
| Telefon butonu | Düğmenin açacağı uygulama | Seçilmemiş |

### Sürüş

| Ayar | Açıklama | Varsayılan |
|---|---|---|
| GPS hızı | Hız göstergesi. Konum izni ve GPS anteni ister. | Açık |
| Hız uyarısı | Kapalı, 50, 82, 90, 110, 120, 130 km/sa. Ana ekran açıkken çalışır. | Kapalı |
| Kemer hatırlatması | Açılışta 10 saniye görünür. Kemerin takılı olduğunu bilmez. | Açık |
| Mola hatırlatması | Teyp 2 saat açık kalınca | Açık |

### Sistem

| Ayar | Açıklama |
|---|---|
| Konum izni | Hız göstergesi ve gün batımı için |
| Yakındaki cihazlar izni | "iPhone bulundu" aşaması için. Yalnızca Android 12 ve üstünde görünür. |
| Müzik bilgisi izni | Çalan şarkıyı göstermek için bildirim erişimi |
| Kapak resmi izni | CarPlay kapak resmi için depolama okuma. Android 12 ve altında görünür. |
| Varsayılan ana ekran | Eski ana ekrana dönmek için |
| Android ayarları | Sistem ayarlarını açar |

### Rapor

| Bölüm | Açıklama |
|---|---|
| Raporu kopyala | Cihaz, ZLink ve uygulama bilgilerini panoya kopyalar. Yüklü uygulamaların listesini de içerir, paylaşmadan önce göz at. |
| Uygulama listesi | Yüklü uygulamaları "Kapatılabilir", "Sonradan yüklenenler", "Emin değilim" ve "Dokunma" diye ayırır. Kendisi hiçbir şeyi kapatmaz ya da silmez, uygulamanın Android sayfasını açar. |

### adb

Geliştiriciler içindir, normal kullanımda gerekmez.

| Ayar | Açıklama |
|---|---|
| İzin penceresini sabitle | Bazı teyplerde hemen kapanan adb izin penceresini ekranda tutmayı dener |
| Kablosuz hata ayıklama | Teybin gizlediği Android ekranını açar. Android 11 ve üstünde görünür. |
| Geliştirici seçenekleri | Android'in geliştirici ekranını açar |
| USB hata ayıklama | Açık mı kapalı mı olduğunu gösterir. İşin bitince kapat. |

## Dokunma kısayolları

| Hareket | Sonuç |
|---|---|
| Saate uzun basma | Ayarları açar |
| Üstten aşağı kaydırma | Hızlı ayarları açar |
| Aracı sağa sola sürükleme | Aracı döndürür |
| CarPlay düğmesine uzun basma | ZLink uygulamasını yeniden seçtirir |
| Chrome, YouTube, Harita veya Telefon'a uzun basma | Düğmenin uygulamasını değiştirir |
| Ses simgesine dokunma | Sessize alır |
| Bağlanırken boş bir yere dokunma | Örtüyü kaldırıp ZLink'i gösterir |

## Kurulum

1. APK'yı [Releases](../../releases) sayfasından indirip teybe kur.
2. Ana ekran tuşuna basıp **i20 Launcher**'ı seç. Eski ana ekranını silme, yedek olarak kalsın.
3. **CarPlay** düğmesine dokunup ZLink'i seç.
4. Saate uzun basıp **CarPlay** ve **Sistem** bölümlerinden izinleri ver.
5. **Görünüm** bölümünden ismini, plakanı ve rengini ayarla.

iPhone'un ZLink ile daha önce en az bir kez eşleşmiş olmalı.

## İzinler

Hiçbiri zorunlu değildir. Verilmeyen iznin yalnızca kendi özelliği çalışmaz.

| İzin | Ne için |
|---|---|
| Üstte gösterme | Bekleme ekranını örtmek ve ses penceresi |
| Bildirim erişimi | Çalan şarkıyı göstermek ve kontrol etmek |
| Konum | GPS hızı ve gün batımı |
| Depolama okuma | CarPlay kapak resmi |
| Sistem ayarlarını değiştirme | Wi-Fi ağını erken açmak |
| Yakındaki cihazlar | iPhone'un bağlandığını fark etmek |
| Erişilebilirlik | ZLink'in bekleme yazısını okumak, isteğe bağlı |

## Uyumluluk

Yalnızca şu teypte denendi:

| | |
|---|---|
| Teyp | FOR-X, Topway yazılımı |
| İşlemci ve bellek | Allwinner A133, 4 GB RAM |
| Android | 10 (API 29) |
| Ekran | 1280x720 |
| ZLink | 6.2.12, kablosuz CarPlay |

Android 8.0 ve üstüne kurulabilir. Arayüz ekran boyutuna göre ölçeklenir, tasarım 16:9 içindir.

| Özellik | Neye bağlı |
|---|---|
| Ses, parlaklık, akü voltajı, ses penceresi | Topway yazılımı. Diğer teyplerde gizlenir. |
| CarPlay örtüsü ve geçişi | ZLink 6'nın durum yayınları |
| Wi-Fi ağını erken açma | Android 10'da denendi |

## CarPlay geçişi nasıl çalışıyor

ZLink değiştirilmez. Launcher onun sistem içinde yayınladığı durumları dinler:

1. Teyp uyanınca ZLink servisi başlatılır ve görünmez bir örtü hazırlanır.
2. Teyp uçak modunu kapatıp Wi-Fi'yi açınca CarPlay ağı başlatılır.
3. ZLink telefonu bulup öne geçerken örtü görünür yapılır.
4. Bağlantı kurulunca, ZLink görüntüyü çizene kadar kısa bir süre beklenir.
5. Örtü kalkar, altında hazır CarPlay ekranı vardır.

Geliştirme sırasında aynı teypte ölçülen değerler:

| Ölçüm | Önce | Sonra |
|---|---|---|
| Uyanıştan CarPlay ekranına | yaklaşık 21 sn | yaklaşık 18,5 sn* |
| Launcher'ın açılışı | 1,4 - 2,2 sn | 0,6 - 1,3 sn |
| Uygulama listesi, ortanca kare süresi | 101 ms | 10 - 20 ms |

\* 17,5 saniye ölçüldü. Sonradan beyaz ekranı gizlemek için eklenen 1 saniye bu değere katıldı.

## Bilinen sınırlar

- Bağlantı süresinin çoğu teybin Bluetooth'u açmasına ve telefonun bağlanmasına gider, launcher bunu kısaltamaz.
- ZLink, CarPlay'de çalan şarkının adını paylaşmaz. Yalnızca kapak resmi gösterilir.
- Müzik yalnızca Bluetooth'tan çalarken çal ve duraklat düğmeleri çalışmayabilir.
- Wi-Fi ağı erken açılınca teybin o anki Wi-Fi bağlantısı kopar.
- Araç modeli ve rengi değiştirilemez.
- Arayüz yalnızca Türkçedir.

## Derleme

JDK 17 ve Android SDK 35 gerekir.

```sh
./gradlew :app:assembleRelease
```

APK `app/build/outputs/apk/release/app-release.apk` olarak oluşur. Derleme yerel hata ayıklama anahtarıyla imzalanır. Dağıtacaksan `app/build.gradle.kts` içinde kendi anahtarını tanımla. Farklı anahtarla imzalanan sürümler birbirinin üstüne kurulamaz.

Uygulama `targetSdk 28` kullanır. Android, Wi-Fi'yi açıp kapatmaya yalnızca bu düzeyi hedefleyen uygulamalarda izin verir.

## Kod yapısı

Kotlin ve standart Android görünümleri kullanılır, üçüncü taraf kütüphane yoktur.

| Dosya | Görevi |
|---|---|
| `App.kt` | Başlangıç, renkler, yazı tipi, animasyon |
| `MainActivity.kt`, `HomeView.kt` | Ana ekran. Aynı görünüm örtü olarak da kullanılır. |
| `ZLink.kt` | CarPlay durumu, örtü, geçiş ve tanı kaydı |
| `Hotspot.kt` | Wi-Fi ağını erken açma |
| `StagePanel.kt` | Bağlantı aşamaları |
| `CarView.kt`, `Meshes.kt` | 3D araç, gökyüzü ve model yükleme |
| `MediaService.kt` | Müzik bilgisi ve komutları |
| `Tw.kt` | Topway arayüzü: ses, parlaklık, akü |
| `VolumePopup.kt` | Ses penceresi |
| `QuickPanel.kt` | Hızlı ayarlar |
| `SpeedView.kt` | Hız göstergesi |
| `Apps.kt`, `AppsActivity.kt` | Uygulama listesi ve uygulama seçimi |
| `SettingsActivity.kt`, `Prefs.kt` | Ayar ekranı ve kayıtlı ayarlar |
| `WatchService.kt` | İsteğe bağlı ZLink ekranı izleme |
| `Bloat.kt`, `Adb.kt` | Uygulama raporu ve adb yardımcıları |

- `tools/convert_car.mjs`: GLB modelini uygulamanın biçimine çevirir.
- `app/tether/`: `app/libs/tether.jar` dosyasının kaynağı.

## Lisans

Kod [MIT lisansı](LICENSE) ile yayınlanır. Şu dosyaların kendi lisansları vardır:

- **Araç modeli** (`car_hi.bin`, `car_lo.bin`): "Hyundai Elite i20 2017", zapkolenko07 (Sketchfab), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Sadeleştirildi ve renklendirildi.
- **Yazı tipi** (`inter.ttf`): [Inter](https://rsms.me/inter/), SIL Open Font License 1.1.

Bu bağımsız bir projedir. Hyundai, Apple, Google, ZLink ya da teyp üreticisiyle bağlantısı yoktur. Adı geçen markalar sahiplerine aittir.

Sürüş sırasında ekranla ilgilenme. Uygulama olduğu gibi sunulur, teybine kurmak senin sorumluluğundadır.
