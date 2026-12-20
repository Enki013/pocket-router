# Pocket Router v0.8.0

Pocket Router, root erişimli Android telefonu yönetilebilir bir router'a dönüştürür. Evrensel KernelSU / Magisk / APatch Core modülü (`pocketd` Go daemon'ı) bağlı istemciler için hız sınırlarını, trafik kotalarını, zamanlanmış kuralları, erişim engellemeyi, DNS/Firewall/QoS/VPN/WAN politikalarını, DNAT port yönlendirmeyi, statik rotaları ve TTL/Hop-Limit kurallarını yönetir.

Uygulama hotspot'u açıp kapatmaz; Android ayarlarından açılmalıdır. Sistem taraması uygulama öne geldiğinde otomatik çalışır ve elle yenilenebilir. Yerel web yönetim paneli yalnızca hotspot LAN arayüzünde parola ve CSRF korumalı olarak çalışır.

Arayüz **Jetpack Compose** ve **Material 3 Expressive (`material3:1.5.0`)** ile modüler olarak yapılandırılmıştır (`MainActivity.kt`, `RouterScreen.kt`, `DevicesScreen.kt`, `SystemScreen.kt`, `QuotaChartSections.kt`, `NetworkSections.kt`, `UiComponents.kt`).

## Özellikler

### Cihaz & Politika Yönetimi (P0 + P1)
- Root, arayüz, çekirdek ve Core modül tanılama (uygulanamayan özellikler açıkça raporlanır).
- Çevrimiçi/çevrimdışı istemci listesi, özel adlandırma, anlık ve toplam trafik görünümü.
- Bağımsız indirme/yükleme hız sınırı (`tc police`; bir yön `0` verilerek sınırsız bırakılabilir).
- Günlük, haftalık, aylık ve özel tarih aralıklı IPv4 trafik kotası (**Engelle**, **Hızı düşür** veya **Uyar**).
- Süreli engelleme ve gece yarısını aşabilen zamanlanmış engelleme/hız planları.
- Ortak toplam kota ve ortak toplam hız sınırı.
- Bilinmeyen yeni cihazları daemon tarafında algılama, bildirim ve isteğe bağlı otomatik engelleme.
- Saatlik (24 sa) ve günlük (30 gün) yığılmış trafik grafikleri (dokunarak/uzun basıp sürükleyerek inceleme) ve CSV dışa aktarma.
- Uygulama içi JSON yedekleme ve geri yükleme (cihaz adları dahil).
- Tek dokunuşla onaylı **Tüm kuralları kaldır / Acil kurtarma** (`PolicyCleanupManager`).
- Yalnızca cihazda saklanan **Yerel işlem ve olay günlüğü** (`AuditLogManager`) + `pocketd.err` hata özeti (uygulama ve web panel).

### Ağ, Güvenlik & Yönlendirme (P1 + P2)
- Genel ve cihaz bazlı IPv4 TTL / IPv6 Hop-Limit kontrolü (`pocket_ttl` v2 / çekirdek desteği varsa mangle).
- Genel ve cihaz bazlı DNS politikası (isteğe bağlı DoT/853 ve IPv6 DNS engeli + bağlantı testi).
- L3 istemci izolasyonu, telefona yerel erişim kısıtlama ve hedef port engelleme.
- Genel QoS DSCP profilleri (`balanced`, `gaming`, `streaming`, `work`), cihaz bazlı öncelik (`high`/`low`) ve `fq_codel` adil kuyruklama.
- VPN tünel yönlendirme, cihaz bazlı split-tunnel ve kill-switch (`table 190`).
- WAN kaynağı seçimi (Mobil veri, Wi-Fi, USB tethering veya özel arayüz, `table 191`).
- MAC veya IP hedefli DNAT port yönlendirme, statik rotalar (`table 192`) ve aktif DHCP kirası görüntüleme.
- Hotspot SSID/bant/güvenlik/izolasyon bilgilerini salt-okunur gösterme ve parola güvenliği nedeniyle düzenleme için Android hotspot ayarlarına yönlendirme.

### Yerel Web Yönetim Paneli
- 4 sekmeli, CSP-uyumlu yerel panel: **Genel & Grafikler**, **Cihazlar**, **Ağ & Güvenlik**, **Sistem & Yedek**.
- Yalnızca hotspot LAN arayüzüne bağlanır; oturum zaman aşımı, parola kilitleme ve CSRF koruması içerir.

## Bilinen Kapsam & Notlar
- IPv4 kota ve engelleme kapsamındadır; IPv6 ve tethering offload davranışı hedef telefonda doğrulanmalıdır.
- DHCP rezervasyonu (`MAC → sabit IP`) Android'in `network_stack` DHCP sunucusunu devralmayı gerektirdiğinden bu sürümde yalnızca aktif DHCP kiraları salt-okunur gösterilir.
- Operatör CGNAT arkasındaki hatlarda dışarıdan gelen DNAT port yönlendirme çalışmayabilir.
- SoftAP parolası uygulama ve web panel tarafından okunmaz veya dışa aktarılmaz.

## Derleme & Kurulum

Bu proje **AGP 9.1.1**, **Compose Compiler plugin 2.3.0**, **Compose BOM 2026.12.00** ve **Material 3 `1.5.0`** kullanır (JDK 17+ gerekir).

### Android Uygulaması
```sh
# Debug derleme ve kurulum
./gradlew assembleDebug
./gradlew :app:installDebug

# Release (R8 full mode + resource shrinking aktif)
./gradlew assembleRelease
```
`app/proguard-rules.pro` dosyası kasıtlı olarak minimal tutulur; Compose'un kendi consumer ProGuard kuralları kullanılır.

### Core Modülü (KernelSU / Magisk / APatch)
`kernelsu/pocket-router-core/` dizini evrensel modül paketini (`v0.8.0`) içerir (`META-INF`, `customize.sh`, `service.sh`, `action.sh`, `uninstall.sh`). Modül güncellemesinden sonra telefonu yeniden başlatın; `/data/adb/pocket-router` altındaki kullanıcı ayar ve sayaçları korunur.

```sh
# Tüm zinciri (Go testleri, ARM64 pocketd, pocket_ttl, modül zip'i) tek komutla üret:
./tools/build_core.sh --ndk /yol/ndk

# Adım adım:
go -C kernelsu/pocket-router-core/pocketd-src test ./...
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 go -C kernelsu/pocket-router-core/pocketd-src build -trimpath -ldflags='-s -w' -o ../bin/pocketd .
ANDROID_NDK_ROOT=/yol/ndk ./tools/build_pocket_ttl.sh
```

Daemon sağlık ucu: `127.0.0.1:47800/api/health`.

## Kabul Testleri (Fiziksel Rootlu Cihaz)
1. İki istemcide indirme/yükleme limitlerini tek ve çift yönlü ayrı ölç; offload açık/kapalı karşılaştır.
2. Kontrollü IPv4 aktarımında sayaç, kota eşiği ve **Hızı düşür** / **Engelle** eylemlerini doğrula.
3. Hotspot kapat/aç ve telefon reboot sonrasında kuralların Core tarafından geri yüklendiğini kontrol et.
4. **Tüm kuralları kaldır** eyleminin `PR_*` zincirlerini temizleyip cihaz adları, web parolası ve kullanım geçmişini koruduğunu doğrula.
5. Uygulama ekranı kapalıyken ikinci cihazdan parola ile web paneline bağlan; değişikliklerin **Yerel işlem günlüğü** ve telefon arayüzünde göründüğünü doğrula.

Kapsam ve kararlar için üst dizindeki [PRD](../hotspot-control-prd.md), kaynakların açıklaması için [araştırma kataloğu](../hotspot-router-research.md) dosyasına bak.
