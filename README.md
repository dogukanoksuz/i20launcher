# i20 Launcher

Android araç teypleri için çevrimdışı, sade bir ana ekran. Kablosuz CarPlay'i ZLink üzerinden arkada bağlar, bekleme ekranlarını gizler ve görüntü hazır olunca CarPlay'e geçer.

![Ana ekran](docs/ekranlar/02-far-yanik.jpg)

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

| Far sönük | Far yanık |
|---|---|
| ![Dururken, far sönük](docs/ekranlar/01-far-sonuk.jpg) | ![Dururken, far yanık](docs/ekranlar/02-far-yanik.jpg) |
| ![Sürerken, far sönük](docs/ekranlar/03-surus-far-sonuk.jpg) | ![Sürerken, far yanık](docs/ekranlar/04-surus-far-yanik.jpg) |

| | |
|---|---|
| ![Tam müzik](docs/ekranlar/05-muzik.jpg) | ![CarPlay bağlanıyor](docs/ekranlar/11-carplay-baglaniyor.jpg) |
| ![Uygulamalar](docs/ekranlar/06-uygulamalar.jpg) | ![Hızlı ayarlar](docs/ekranlar/09-hizli-ayarlar.jpg) |
| ![Ayarlar](docs/ekranlar/07-ayarlar.jpg) | ![CarPlay ayarları](docs/ekranlar/08-ayarlar-carplay.jpg) |
| ![Ses penceresi](docs/ekranlar/10-ses.jpg) | |

## Özellikler

### CarPlay
- Teyp açılınca veya uykudan uyanınca ZLink'i arkada başlatır.
- ZLink'in yeşil ve beyaz bekleme ekranlarını kendi ekranıyla örter.
- Bağlanırken alt sıradaki CarPlay düğmesi genişler ve hangi aşamada olduğunu yazar; bağlanınca yeşile döner.
- Görüntü hazır olunca CarPlay'e kendiliğinden geçer. Başka bir uygulama açıksa araya girmez.
- CarPlay'in Wi-Fi ağını uyanışta erkenden açar. Telefon 30 saniye içinde gelmezse kapatır.
- CarPlay bağlıyken alt sıradaki düğmeler CarPlay'e geçer: Harita, Telefon ve Müzik kendi ekranını, YouTube, tarayıcı ve ayarlar CarPlay'in ana ekranını açar. Uygulamalar düğmesi hep teybin listesini açar. Bağlı değilken teypteki uygulamalar açılır. Komutları ZLink'in sürümü desteklemiyorsa yalnızca CarPlay öne gelir.
- Bağlantı kurulamazsa CarPlay düğmesi kırmızıya döner, dokununca yeniden dener.
- Geri vitese takılınca örtüyü kaldırır, kamera görüntüsü altta kalmaz.

### Ana ekran
- **Sürüş paneli (solda):** hız ve araç; yanında far simgesi ve akü voltajı. Araç dururken bu sürüşün süresi, mesafesi, ortalama ve en yüksek hızı da görünür; CarPlay açıkken de sayılır. Araç dururken önden, sürerken şeritlerin arasında arkadan görünür. Üstünde senin plakan yazar.
- **Uygulama alanı (sağda):** harita ve müzik yan yana, tam harita ya da tam müzik. Kartların köşesindeki büyütme düğmesiyle ya da aradaki tutamağı kaydırarak değişir. Uygulama listesi ve ayarlar da burada açılır.
- **Alt sıra:** ses ve parlaklık ayarı, CarPlay ve uygulama düğmeleri.
- Araç hazır resimdir, canlı çizilmez; teybi yormaz.
- Ekran hep koyudur. Farı yakınca ekrandaki aracın farları ve stopları da yanar, sürerken önündeki yol aydınlanır.
- Türkçe sıralı uygulama listesi. Yeni yüklenen uygulamalar kendiliğinden eklenir.

### İnternetsiz harita
Uygulama alanındaki harita gerçek Türkiye haritasıdır.
- Bütün yollar, sokaklar, sular, yeşil alanlar ve yer adları uygulamanın içindedir, internet istemez.
- Konum izni ve GPS anteni ister. Harita GPS'le kayar, gidiş yönüne döner, hızlanınca uzaklaşır. Bulunduğun yolun adı işaretin altında yazar.
- Rota tarifi, arama ve trafik yoktur. Dokununca CarPlay'deki harita, CarPlay bağlı değilse seçtiğin harita uygulaması açılır.
- GPS yokken son bilinen yeri gri işaretle gösterir. Türkiye dışında "Bu bölgenin haritası yok" yazar.
- Araç dururken yeniden çizilmez.

### Müzik ve ses
- Çalan şarkının adı, sanatçısı, kapağı ve ilerleme çubuğu. Uygulama destekliyorsa çubuktan sarılır; önceki ve sonraki düğmelerini basılı tutmak da sarar.
- Çal, duraklat, önceki ve sonraki komutları. Uygulamanın tepki verdiği komut yolu öğrenilip hatırlanır.
- Teybin kendi ses seviyesini değiştiren kalın kaydırıcı. Dokunulan yere atlamaz, parmağın kaydığı kadar değişir. Android'in medya sesine dokunmaz.
- Ses tuşu çevrilince teybin penceresi yerine aynı kaydırıcı çıkar. CarPlay'in üstünde de çalışır.

### Sürüş bilgileri
- GPS hızı ve isteğe bağlı hız sınırı uyarısı.
- Akü voltajı. 11,8 V altına düşünce renk değiştirir.
- Açılışta 10 saniyelik kemer hatırlatması.
- Teyp 2 saat açık kalınca mola hatırlatması. CarPlay açıkken de görünür.

### Hızlı ayarlar
Ekranın üstünden aşağı kaydırınca, zile ya da alttaki ses sayısına dokununca açılır:

| Öğe | Görevi |
|---|---|
| Wi-Fi | Açar veya kapatır. CarPlay bağlıyken kapatmak için ikinci dokunuş ister. |
| Bluetooth | Teybin Bluetooth ekranını açar |
| Sessiz | Teybin sesini kapatır veya açar |
| Uygulamalar | Uygulama listesini açar |
| Ayarlar | Launcher ayarlarını açar |
| Parlaklık | Ekran parlaklığı |
| Ses | Teybin ses seviyesi |

### Gizlilik
- Dışarıya bağlanmaz, hiçbir yere veri göndermez. İnternet izni yalnızca teybin içindeki ZLink servisinden (127.0.0.1) şarkı adını okumak içindir.
- Ayarlar ve son konum yalnızca teypte saklanır.

## Ayarlar

Sol alttaki araç simgesine dokununca uygulama alanında açılır.

### CarPlay

| Ayar | Açıklama | Varsayılan |
|---|---|---|
| CarPlay uygulaması | Bağlantıyı kuracak ZLink uygulaması | Seçilmemiş |
| CarPlay'i kendiliğinden bağla | Kapalıysa CarPlay düğmesine basınca bağlanır | Açık |
| Wi-Fi ağını erken aç | CarPlay ağını uyanışta telefonu beklemeden açar. Bağlantının hemen kopmasına yol açabilir. | Kapalı |
| Sistem ayarlarını değiştirme izni | Wi-Fi ağını erken açmak için. İzin verilince gizlenir. | |
| Bağlanınca CarPlay'e geç | Ana ekran açıkken kendiliğinden geçer | Açık |
| ZLink'in bekleme ekranını ört | CarPlay gelene kadar ana ekranı gösterir | Açık |
| Üstte gösterme izni | Örtü için. İzin verilince gizlenir. | |
| ZLink ekranını izle | Erişilebilirlik servisiyle bekleme yazısını okuyup geçişi buna göre yapar. İsteğe bağlıdır. | Kapalı |
| Bekleme süresi | Hazır sinyali gelmezse en çok kaç saniye bekleneceği: 4, 6, 8, 12, 16 | 8 |
| ZLink tanı kaydı | Bağlantı adımlarının ve ZLink bileşenlerinin kaydı | |

### Görünüm

| Ayar | Açıklama | Varsayılan |
|---|---|---|
| Vurgu rengi | Mavi, Turkuaz, Yeşil, Altın, Turuncu, Kırmızı, Pembe, Mor, Lacivert, Gri | Mavi |
| Far bilgisi | Teypten gelen far durumu: Yanıyor, Sönük, Gelmiyor | |
| Far yanınca parlaklığı koru | Teybin parlaklık kipini "Gündüz" yapar, far yanınca ekran kısılmaz. Kapatınca "Otomatik"e döner. | Açık |
| Uygulama alanı | Harita ve müzik, Harita, Müzik | Harita |
| Plaka | Aracın üstünde görünür, en çok 12 karakter | Boş |
| İsmin | Hızlı ayarlardaki karşılamada görünür, en çok 20 karakter | Boş |

### Düğmeler

Harita, Telefon, YouTube ve Chrome düğmelerinin açacağı uygulamalar. Ana ekranda düğmeye uzun basarak da değişir.

### Sürüş

| Ayar | Açıklama | Varsayılan |
|---|---|---|
| GPS hızı | Hız göstergesi. Konum izni ve GPS anteni ister. | Açık |
| GPS durumu | Görülen uydu sayısı ve sinyal gücü. Konum bulma ve kopma anları Rapor'daki kayda yazılır. | |
| Hız uyarısı | Kapalı, 50, 82, 90, 110, 120, 130 km/sa. Ana ekran açıkken çalışır. | Kapalı |
| Kemer hatırlatması | Açılışta 10 saniye görünür. Kemerin takılı olduğunu bilmez. | Açık |
| Mola hatırlatması | Teyp 2 saat açık kalınca | Açık |

### Sistem

| Ayar | Açıklama |
|---|---|
| Marşta launcher kapanmasın | Launcher'ı teybin kapatmadığı uygulamalar listesine yazar (`.Tcfg/sleepKillPackage.cfg`). Topway teyplerde görünür. |
| Kontak açıkken ekranı açık tut | Marşta ekran sönerse geri açar. Kontak kapanınca karışmaz. Varsayılan: açık. |
| Konum izni | Harita ve hız göstergesi için |
| Yakındaki cihazlar izni | "iPhone bulundu" aşaması için. Yalnızca Android 12 ve üstünde görünür. |
| Müzik bilgisi izni | Çalan şarkıyı göstermek için bildirim erişimi |
| Kapak resmi izni | CarPlay kapak resmi için depolama okuma. Android 12 ve altında görünür. |
| Varsayılan ana ekran | Eski ana ekrana dönmek için |
| Android ayarları | Sistem ayarlarını açar |

### Rapor

| Bölüm | Açıklama |
|---|---|
| Raporu kopyala | Cihaz, ZLink ve uygulama bilgilerini panoya kopyalar. Yüklü uygulamaların listesini de içerir, paylaşmadan önce göz at. |
| Kontak, ekran ve far kaydı | Son olaylar. Launcher ya da teyp kapansa da silinmez, marş sorunlarında ilk bakılacak yer. |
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
| Sol alttaki araç simgesi ya da saate uzun basma | Ayarları açar |
| Üstten aşağı kaydırma | Hızlı ayarları açar |
| Harita ile müzik arasındaki tutamağı kaydırma | O yandaki kartı tüm alana yayar |
| CarPlay düğmesine uzun basma | ZLink uygulamasını yeniden seçtirir |
| Chrome, YouTube, Harita veya Telefon'a uzun basma | Düğmenin uygulamasını değiştirir |
| Ses simgesine dokunma | Sessize alır |
| Bağlanırken boş bir yere dokunma | Örtüyü kaldırıp ZLink'i gösterir |

## Kurulum

1. APK'yı [Releases](../../releases) sayfasından indirip teybe kur.
2. Ana ekran tuşuna basıp **i20 Launcher**'ı seç. Eski ana ekranını silme, yedek olarak kalsın.
3. **CarPlay** düğmesine dokunup ZLink'i seç.
4. Sol alttaki araç simgesine dokunup **CarPlay** ve **Sistem** bölümlerinden izinleri ver.
5. **Görünüm** bölümünden ismini, plakanı ve rengini ayarla.

iPhone'un ZLink ile daha önce en az bir kez eşleşmiş olmalı.

## İzinler

Hiçbiri zorunlu değildir. Verilmeyen iznin yalnızca kendi özelliği çalışmaz.

| İzin | Ne için |
|---|---|
| Üstte gösterme | Bekleme ekranını örtmek ve ses penceresi |
| İnternet | Yalnızca teybin içindeki ZLink servisinden şarkı bilgisini okumak; dışarıya bağlanılmaz |
| Bildirim erişimi | Çalan şarkıyı göstermek ve kontrol etmek |
| Konum | Harita ve GPS hızı |
| Depolama okuma | CarPlay kapak resmi |
| Depolama yazma | Yalnızca teybin marşta kapatmayacağı uygulamalar listesine launcher'ı eklemek (Android 10 ve altı) |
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
2. Teyp son açık uygulama diye ZLink'i öne alırsa launcher geri gelir, ZLink arkada bağlanmayı sürdürür.
3. ZLink telefonu bulup öne geçerken örtü görünür yapılır.
4. Bağlantı kurulunca, ZLink görüntüyü çizene kadar kısa bir süre beklenir.
5. Örtü kalkar, altında hazır CarPlay ekranı vardır.
6. Bağlantı ilk 30 saniyede koparsa ana ekrana dönülür ve en fazla 3 kez yeniden bağlanılır.

Geliştirme sırasında aynı teypte ölçülen değerler:

| Ölçüm | Önce | Sonra |
|---|---|---|
| Uyanıştan CarPlay ekranına | yaklaşık 21 sn | yaklaşık 18,5 sn* |
| Launcher'ın açılışı | 1,4 - 2,2 sn | 0,6 - 1,3 sn |
| Uygulama listesi, ortanca kare süresi | 101 ms | 10 - 20 ms |

\* 17,5 saniye ölçüldü. Sonradan beyaz ekranı gizlemek için eklenen 1 saniye bu değere katıldı.

## Bilinen sınırlar

- Bağlantı süresinin çoğu teybin Bluetooth'u açmasına ve telefonun bağlanmasına gider, launcher bunu kısaltamaz.
- Marşta kontak bir an düşünce teybin servisi açık uygulamaları zorla kapatır. Launcher, teybin istisna listesindeyse açık kalır; ZLink yine kapanır, CarPlay yeniden bağlanır.
- Marşta ekran yaklaşık 1 saniye kararabilir. Denenen teypte bunu denetleyici, büyük olasılıkla voltaj düştüğü için yapıyor; launcher engelleyemez.
- "Bu sürüş" 5 km/sa altındaki ilerlemeyi saymaz, böylece dururken GPS titremesi yazılmaz.
- Marşta teybin açılış logosu görünüyorsa elektriği kesiliyordur; bu yazılımla değil, besleme kablosu ya da aküyle ilgilidir.
- CarPlay'de şarkı adı ve süresi, ZLink'in arka plan servisinin teybin içinde açtığı bağlantıdan (127.0.0.1:1555) okunur. ZLink sürümü bunu sunmuyorsa yalnızca kapak görünür. CarPlay'de şarkı çubuktan sarılamaz.
- Müzik yalnızca Bluetooth'tan çalarken çal ve duraklat düğmeleri çalışmayabilir.
- Wi-Fi ağı erken açılınca teybin o anki Wi-Fi bağlantısı kopar.
- Araç resmi beyaz i20'dir, değiştirilemez.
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
| `Dials.kt` | Hız göstergesi, ses ve parlaklık kaydırıcısı |
| `OfflineMap.kt` | İnternetsiz harita: dosya okuma, kare çizimi ve görünüm |
| `PhotoView.kt` | Araç resimleri ve üstündeki plaka |
| `ZLink.kt` | CarPlay durumu, örtü, geçiş ve tanı kaydı |
| `Hotspot.kt` | Wi-Fi ağını erken açma |
| `MediaService.kt` | Müzik bilgisi ve komutları |
| `Car.kt` | Kontak ve far: marş kesintisi, far durumu |
| `PhoneSong.kt` | CarPlay'de çalan şarkının adı ve süresi |
| `Trip.kt` | Bu sürüşün mesafesi ve hızları |
| `Tw.kt` | Topway arayüzü: ses, parlaklık, akü, far, kontak |
| `VolumePopup.kt` | Ses penceresi |
| `QuickPanel.kt` | Hızlı ayarlar |
| `Apps.kt` | Uygulama çekmecesi ve uygulama seçimi |
| `SettingsPanel.kt`, `Prefs.kt` | Ayarlar ve kayıtlı değerler |
| `WatchService.kt` | İsteğe bağlı ZLink ekranı izleme |
| `Bloat.kt`, `Adb.kt` | Uygulama raporu ve adb yardımcıları |

- `tools/foto/fotograf.swift`: Düz zeminli araç fotoğrafından arabayı keser, gölge ve far ışığı ekler (macOS).
- `tools/foto/yol.swift`: Sürüş görünümünün yolunu ve far hüzmesini çizer, `fotograf.swift` ile birlikte derlenir.
- `tools/harita/harita.cpp`: OpenStreetMap dosyasını `app/src/main/assets/harita.bin` biçimine çevirir. Haritayı güncellemek için [Geofabrik](https://download.geofabrik.de/europe/turkey.html)'ten `turkey-latest.osm.pbf` dosyasını indirip yeniden çalıştır.
- `app/tether/`: `app/libs/tether.jar` dosyasının kaynağı.

## Lisans

Kod [MIT lisansı](LICENSE) ile yayınlanır. Şu dosyaların kendi lisansları vardır:

- **Araç resimleri** (`foto_*.png`): Yapay zekâyla (Google Gemini) üretildi.
- **Harita** (`harita.bin`): © [OpenStreetMap](https://www.openstreetmap.org/copyright) katkıcıları, Open Database License (ODbL) 1.0. 30 Aralık 2026 verisi, sadeleştirildi.
- **Yazı tipi** (`inter.ttf`): [Inter](https://rsms.me/inter/), SIL Open Font License 1.1.

Bu bağımsız bir projedir. Hyundai, Apple, Google, ZLink ya da teyp üreticisiyle bağlantısı yoktur. Adı geçen markalar sahiplerine aittir.

Sürüş sırasında ekranla ilgilenme. Uygulama olduğu gibi sunulur, teybine kurmak senin sorumluluğundadır.
