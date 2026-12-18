# Pocket Router — ilk test sürümü

Pocket Router, root erişimli Android telefonu yönetilebilir bir router’a dönüştürme projesidir. V0.7, birden fazla hotspot istemcisine MAC adresi başına bağımsız `tc` indirme/yükleme hız sınırı ve KernelSU tabanlı IPv4 trafik kotası tanımlar. Kota MB veya GB olarak girilebilir. Kota dolunca istemci IPv4 filtresiyle engellenir. IPv6 trafik bu prototipte sayılmaz ve engellenmez. Sayaçlar `/data/adb/pocket-router` altında saklanır. Tethering istemci bilgisi alınamazsa komşu tablosu yalnızca doğrulanmamış yedek liste olarak gösterilir.

Bu prototip henüz hotspot’u açıp kapatmaz; TTL/hop-limit ayarı ve uzaktaki web paneli sonraki aşamalardadır.

Arayüz Jetpack Compose ve Material 3 Expressive ile hazırlanmıştır. Antigravity kurulumundaki `material-3` skill’i ve Compose referansları okundu; ayrı bir Android skill’i bulunmadı. `motion-design` ayrıca mevcut genel amaçlı bir skill’dir.

## Android Studio ile çalıştırma

1. Android Studio’yu aç.
2. **Open** seçip bu klasörü aç: `pocket-router`.
3. Gradle sync tamamlanmasını bekle. İlk açılışta Gradle ve Maven bağımlılıkları indirileceği için internet gerekir.
4. `app` çalıştırma hedefini seç.
5. Root erişimli Android telefonu USB ile bağla ve telefonda USB debugging’i etkinleştir. Telefonda görünen bilgisayara güven penceresini onayla.
6. Android Studio’da **Run** düğmesine bas.
7. Uygulamada **Router → Root & ağ taraması** düğmesine dokun. Root yöneticisi (KernelSU/Magisk/APatch) izin sorarsa bu uygulama için onay ver.
8. Hotspot’u aç, test için başka bir cihaz bağla ve taramayı yeniden çalıştır.
9. **Cihazlar** sekmesinde Android tethering servisince raporlanan hotspot istemcilerini kontrol et.
10. Her istemci kartındaki **Hız sınırı ekle** ve **Kota ekle** eylemleri bağımsızdır. Hız sınırı olmadan da MB/GB kota koyabilirsin.
11. Hız sınırı indirme/yükleme değerlerini Mbit/s olarak alır ve aşan paketleri düşürür; işlem bir hız kuyruğu oluşturmaz.
12. Kota 1 MB–1000 GB aralığındadır; toplam IPv4 indirme + yükleme trafiğini sayar. Kota dolunca istemcinin IPv4 erişimi durur. Yeni kota tanımlamak sayacı sıfırlar. Bu prototip IPv6 trafiğini hesaba katmaz.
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

`kernelsu/pocket-router-core/` KernelSU modülünü içerir. `service.sh` yalnızca `pocketd.sh` supervisor’ını başlatır; kota, hız, engelleme ve TTL kurallarını Go daemon’ı `pocketd` uygular. `pocket_ttl` değişmeden modülle taşınır ve yalnız NFQUEUE backend’inde kullanılır. Android uygulaması mevcut ayar dosyalarına yazmaya devam eder; `clients/*.conf`, `clients/*.state`, `ttl.conf` ve `ttl_clients.conf` biçimleri korunmuştur. Günlük/haftalık/aylık sayaç dönemleri Android’in saat dilimini izleyen `date` komutuyla hesaplanır. Modül ARM64 cihazları hedefler; kurulum ve güncelleme KernelSU Manager’dan yapılmalı ve reboot sonrası telefonda doğrulanmalıdır. Modül kimliği değiştiği için yeni paketi kurmadan önce eski modülü KernelSU Manager’dan kaldır; `/data/adb/pocket-router` içindeki ayar ve sayaçlara dokunma.

Go daemon testleri ve ARM64 ikilisi proje kökünden şu şekilde üretilebilir:

```sh
go -C kernelsu/pocket-router-core/pocketd-src test ./...
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 go -C kernelsu/pocket-router-core/pocketd-src build -trimpath -ldflags='-s -w' -o ../bin/pocketd .
```

Daemon’ın sağlık adresi `127.0.0.1:47800/api/health` şeklindedir. Modülün quota/filter davranışları fiziksel rootlu telefonda, hotspot istemcisi bağlıyken ayrıca test edilmelidir.

## Sonraki geliştirme adımları

1. Android tethering servisinin istemci listesini farklı hotspot durumlarında doğrulama.
2. `tc police` hız tavanını kontrollü istemcide indirme/yükleme testiyle ölçme; paket düşümü etkisini inceleme.
3. Kotayı telefonda hotspot kapat/aç ve reboot senaryolarında gerçek trafikle doğrulama.
4. Günlük/aylık kota yenileme döngüleri ve kota uyarıları.
5. Daha iyi kuyruk tabanlı shaping seçeneği.

Uygulama, kurulu modülün arka plan sayaçlarını “Sayaçları yenile” ile okur. Kota muhasebesi her cihaz için toplam IPv4 indirme + yükleme byte’ıdır. IPv6 trafiği ve günlük/aylık yenileme henüz desteklenmez. MAC başına çoklu profil desteği için KernelSU modülü 0.3.0 gerekir. 0.2.0’daki tek cihaz profili yükseltme sonrası taramada uygun MAC ile eşleştirilir.

6. TTL/hop-limit’i ayrı, görünür ve kapatılabilir bir test özelliği olarak doğrulama.
7. Hotspot LAN’ında erişilen, parola korumalı web yönetim paneli.

Kapsam ve kararlar için üst dizindeki [PRD](../hotspot-control-prd.md), kaynakların açıklaması için [araştırma kataloğu](../hotspot-router-research.md) dosyasına bak.
