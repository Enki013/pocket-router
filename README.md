# Pocket Router — ilk test sürümü

Pocket Router, root erişimli Android telefonu yönetilebilir bir router'a dönüştürür. KernelSU Core daemon'ı bağlı istemciler için bağımsız indirme/yükleme hız sınırlarını, IPv4 trafik kotasını, erişim engelini ve TTL/Hop-Limit kurallarını yönetir. Hız limitinde yönlerden biri `0` verilerek sınırsız bırakılabilir. Kota günlük, haftalık, aylık veya tarih aralıklı tanımlanabilir; kotanın IPv6/offload kapsamı hedef telefonda doğrulanmalıdır. Cihaz ve sayaç verileri yerelde saklanır; bilinen offline cihazlar son görülme bilgisiyle listelenir.

Uygulama hotspot'u açıp kapatmaz; Android ayarlarından açılmalıdır. Sistem taraması uygulama öne geldiğinde otomatik çalışır ve elle yenilenebilir. Web yönetim paneli hotspot LAN'ında parola korumalı olarak açılabilir.

Arayüz Jetpack Compose ve Material 3 Expressive ile hazırlanmıştır. Antigravity kurulumundaki `material-3` skill’i ve Compose referansları okundu; ayrı bir Android skill’i bulunmadı. `motion-design` ayrıca mevcut genel amaçlı bir skill’dir.

## Android Studio ile çalıştırma

1. Android Studio’yu aç.
2. **Open** seçip bu klasörü aç: `pocket-router`.
3. Gradle sync tamamlanmasını bekle. İlk açılışta Gradle ve Maven bağımlılıkları indirileceği için internet gerekir.
4. `app` çalıştırma hedefini seç.
5. Root erişimli Android telefonu USB ile bağla ve telefonda USB debugging’i etkinleştir. Telefonda görünen bilgisayara güven penceresini onayla.
6. Android Studio’da **Run** düğmesine bas.
7. Root yöneticisi (KernelSU/Magisk/APatch) izin sorarsa bu uygulama için onay ver; uygulama ilk açılışta sistem taramasını otomatik başlatır.
8. Hotspot’u aç, test için başka bir cihaz bağla; **Cihazlar** listesini yenilemek için aşağı çekebilir veya Router ekranından yeniden tarayabilirsin.
9. **Cihazlar** sekmesinde Android tethering servisince raporlanan hotspot istemcilerini kontrol et.
10. Her istemci kartındaki **Hız sınırı ekle** ve **Kota ekle** eylemleri bağımsızdır. Hız sınırı olmadan da MB/GB kota koyabilirsin.
11. Hız sınırı indirme/yükleme değerlerini Mbit/s olarak alır ve aşan paketleri düşürür; işlem bir hız kuyruğu oluşturmaz.
12. Kota 1 MB–1000 GB aralığındadır; toplam IPv4 indirme + yükleme trafiğini sayar. Günlük, haftalık, aylık veya özel başlangıç-bitiş tarihi seçilebilir. Kota dolunca seçilen IPv4 engelleme/uyarı eylemi uygulanır; IPv6/offload kapsamı hedef telefonda doğrulanmalıdır.
13. Deneme bittiğinde aynı istemci kartındaki **Sınırı kaldır** düğmesini kullan.
14. **Sistem** sekmesinde `ip`, `tc`, `nft`, `iptables`, `ip6tables` durumlarını; hotspot arayüzünü ve komşu tablosunu kontrol et. “Tanı özetini kopyala” ile sonucu panoya al.

Sadece arayüzü görmek için root olmayan bir Android/emulator’da da açılabilir; root taraması izin yok/başarısız olarak görünür. Fiziksel rootlu telefon testi gerekir; emülatör gerçek hotspot sürücüsünü doğrulamaz.

## ADB ile kurulum

Android Studio’da Gradle sync sonrasında proje kökünde:

```sh
./gradlew :app:installDebug
```

APK yolu:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Derleme

```sh
./gradlew :app:assembleDebug
```

Android Studio’nun JDK 17+ ile Gradle çalıştırması gerekir. Bu proje AGP 9.1.1, Compose Compiler plugin 2.3.0 ve Compose BOM 2026.12.00 kullanır. AGP 9 ile Kotlin desteği built-in gelir. Compose BOM ve Material 3 sürümleri Android Developers dokümanıyla eşleştirildi.

## Test sırasında paylaşılacak bilgiler

- Telefon üreticisi/modeli.
- Android sürümü/build numarası.
- Root yöneticisi ve sürümü.
- Uygulamanın **Sistem** sekmesindeki tanı özeti.
- Hotspot açık ve en az bir istemci bağlıyken tarama sonucu değişiyor mu.

Tanı özeti yerel IP ve arayüz adlarını içerebilir. Paylaşmadan önce istemiyorsan bu alanları silebilirsin. MAC adresleri ve trafik içeriği kopyalanan özete alınmıyor; MAC adresleri Cihazlar ekranında yerel olarak gösterilir.

## Kota modülü

`kernelsu/pocket-router-core/` KernelSU modülünü içerir. `service.sh` yalnızca `pocketd.sh` supervisor’ını başlatır; kota, hız, engelleme ve TTL kurallarını Go daemon’ı `pocketd` uygular. `pocket_ttl` modülle taşınır ve yalnız NFQUEUE backend’inde kullanılır; sürüm 2'den itibaren IPv4 ve IPv6 kuyruklarını ayrı aralıklarda ve doğru adres ailesiyle bağlar. Daemon, IPv6 kuyruğu gerektiğinde yardımcının sürümünü doğrular ve eski ikilide IPv6 kurallarını kurmayıp IPv4 ile devam eder. Android uygulaması mevcut ayar dosyalarına yazmaya devam eder; eski `clients/*.conf` ve yedi alanlı `clients/*.state` biçimleri korunur, özel kota tarihleri config satırına ek alan olarak yazılır. Günlük/haftalık/aylık/özel dönemler cihazın yerel tarihine göre hesaplanır. Modül ARM64 cihazları hedefler; politika işlemleri için Core 0.7.0 veya üzeri gerekir. Güncellemeden sonra reboot yap. Eski modül kimliği değiştiği için eski modülü kaldır, ancak `/data/adb/pocket-router` içindeki ayar ve sayaçlara dokunma.

Tüm zinciri (testler, daemon, yardımcı, modül zip'i) tek komutla üretmek için:

```sh
./tools/build_core.sh
```

Bu betik Go ve Android NDK'yı host'ta arar; Claude masaüstü uygulamasının sandbox'ında çalışmaz.

Adım adım üretmek için:

```sh
go -C kernelsu/pocket-router-core/pocketd-src test ./...
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 go -C kernelsu/pocket-router-core/pocketd-src build -trimpath -ldflags='-s -w' -o ../bin/pocketd .
```

Go araç zinciri `pocketd-src/go.mod` dosyasındaki `toolchain go1.27.1` satırıyla sabitlenmiştir; derlemeyi bu sürümle yap.

`pocket_ttl` C kaynağı `app/src/main/cpp/pocket_ttl.c` dosyasındadır ve NDK ile derlenir. Çıktılar ABI dizinlerine `libpocket_ttl.so` adıyla yazılır (paylaşımlı kütüphane değil, PIE yürütülebilir). Derleme betiği:

```sh
ANDROID_NDK_ROOT=/yol/ndk ./tools/build_pocket_ttl.sh
# tek ABI: ./tools/build_pocket_ttl.sh --ndk /yol/ndk --abi arm64-v8a
```

Modülle taşınan kopyayı güncellemek için:

```sh
cp app/src/main/jniLibs/arm64-v8a/libpocket_ttl.so kernelsu/pocket-router-core/bin/pocket_ttl
```

Daemon’ın sağlık adresi `127.0.0.1:47800/api/health` şeklindedir. Modülün quota/filter davranışları fiziksel rootlu telefonda, hotspot istemcisi bağlıyken ayrıca test edilmelidir.

## P0 telefon kabul testleri

1. İki istemcide indirme/yükleme limitlerini tek yönlü ve çift yönlü ayrı ölç; offload açık ve kapalı sonuçları karşılaştır.
2. Kontrollü IPv4 aktarımında sayaç ve kota eşiğini doğrula; IPv6 ve tethering offload kapsamını ayrıca kontrol et.
3. Hotspot’u kapat/aç, tethered interface adını değiştir ve telefonu reboot et; kuralların Core tarafından yeniden bağlandığını ve status/error alanlarının güncellendiğini doğrula.
4. Özel kota için başlangıç/bitiş günü dahil kullanım, öncesindeki bekleme ve bitiş sonrası kota davranışını test et.
5. Uygulama ekranı kapalıyken ikinci hotspot cihazından parola ile web paneline gir; değişikliklerin iki arayüzde de göründüğünü doğrula.
6. Desteklenmeyen çekirdek/offload durumlarında politikanın “uygulandı” gösterilmediğini kontrol et.

IPv6 kota ve engel desteği bu sürümde yok; arayüz kota/engel kapsamını IPv4 olarak belirtir. `tc police` aşan paketleri düşürür. P1/P2 backlog: ortak toplam hız/kota, zamanlanmış kurallar, bilinmeyen cihaz bildirimleri, kullanım grafikleri/CSV, yedekleme/geri yükleme, QoS, DNS/VPN ve desteklenen cihazlarda ileri yönlendirme seçenekleri.

Kapsam ve kararlar için üst dizindeki [PRD](../hotspot-control-prd.md), kaynakların açıklaması için [araştırma kataloğu](../hotspot-router-research.md) dosyasına bak.
