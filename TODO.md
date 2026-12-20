# Pocket Router — Gerçek Router Yol Haritası (TODO)

`v0.8.0` sonrasında gerçek bir SOHO / OpenWrt / GL.iNet router deneyimine yaklaşmak için eksik özellikler öncelik sırasına göre listelenmiştir.

---

## Faz 1 — Hızlı Kazanımlar (Telemetri, Tanılama ve IPv6 Koruması)
- [x] **Wi-Fi İstasyon Telemetrisi (`iw dev <ap> station dump`):** Her bağlı cihaz kartında (uygulama + web panel) sinyal gücü (RSSI dBm), TX/RX link hızı (Mbps) ve bağlı kalma süresi gösterme.
- [x] **Ağ Tanılama Araçları:** Uygulama ve web panel içinde `ping`, `traceroute`, DNS sorgu testi ve **Wake-on-LAN** (seçili cihaza magic packet gönderme).
- [x] **Hotspot IPv6 Anahtarı (Kota/Engel Bypass Koruması):** Hotspot yönlendirmesinde IPv6 trafiğini tek anahtarla kapatabilme/açabilme (`ip6tables` + `PR_*` zincirleri).
- [x] **Hız Sınırı Birim Seçici:** Hız sınırı formlarında `Mbps` ↔ `MB/s` dönüşümü ve görünümü.

## Faz 2 — Görünürlük ve Yerel DNS / İçerik Kontrolü
- [x] **Canlı Bağlantı İzleyici (`conntrack`):** Hangi cihazın hangi hedef IP:porta bağlı olduğunu, protokolünü ve aktarımını canlı listeleme; tek tıkla oturum sonlandırma.
- [x] **Yerel DNS Sunucusu & Domain / Reklam Engelleme:** AdGuard/Pi-hole benzeri domain listesi engelleme (reklam, izleyici, ebeveyn/sosyal medya kategorileri), özel yerel DNS kayıtları (`*.lan`), DoH/DoT upstream ve DNS sorgu günlüğü.

## Faz 3 — Seyahat Router'ı Güvenilirliği ve Toplu Yönetim
- [x] **Otomatik WAN Failover & Watchdog:** Birincil WAN (Wi-Fi/USB) koptuğunda otomatik mobil veriye geçiş, bağlantı geri gelince dönüş ve periyodik sağlık kontrolü (`ping` watchdog).
- [x] **Cihaz Grupları / Profilleri:** Örneğin *Çocuklar*, *Misafirler*, *İş* grupları tanımlayarak toplu hız sınırı, zamanlama, DNS ve QoS atama.
- [x] **İleri Güvenlik Duvarı:** Cihaz bazlı IP/CIDR/port kuralları, *allowlist* ("yalnızca izin verilenlere çık") modu ve temel SYN flood / rate-limit koruması.
- [x] **Web Panel HTTPS (Yerel TLS):** Hotspot LAN üzerinde kendinden imzalı TLS sertifikası ile şifreli web panel erişimi.
- [x] **Olay Bildirimleri / Webhook:** Kota `%80` / `%100`, bilinmeyen yeni cihaz ve WAN kesintisi için yerel bildirim ve isteğe bağlı webhook desteği.

## Faz 4 — Gerçek Trafik Şekillendirme ve IPv6 Paritesi
- [x] **Gerçek Trafik Şekillendirme (`HTB` / `CAKE`):** Çekirdek desteklediğinde `tc police` yerine bant genişliği paylaşımı ve minimum hız garantisi sunan `htb`/`cake` desteği.
- [x] **IPv6 Tam Paritesi:** Kota sayacı, engelleme, port/güvenlik duvarı ve statik rotalarda IPv4 ile eşdeğer IPv6 desteği.

## Faz 5 — İleri Seviye (Yüksek Mühendislik Maliyetli)
- [x] **DHCP Rezervasyonu (`MAC → Sabit IP`) ve Özel Alt Ağ / Havuz:** Android `network_stack` DHCP sunucusuna güvenli alternatif veya `dnsmasq` entegrasyonu.
- [ ] **Dahili VPN İstemci / Sunucu (WireGuard / OpenVPN):** `.conf` içe aktarma ile `pocketd` üzerinden doğrudan tünel yönetimi ve uzaktan erişim (WireGuard server).
- [ ] **Hotspot (SoftAP) Doğrudan Kontrol & L2 İstemci Atma:** Kanal tarama/seçme, SSID/bant düzenleme ve Wi-Fi katmanında istemci bağlantısını kesme (`kick`/`deauth`).
- [ ] **Captive Portal / Misafir Erişim Kodu (Voucher):** Misafir cihazlar için karşılama/onay sayfası veya süreli erişim kodu.

---

## Kalite, Test ve Doğrulama
- [x] **Android/Kotlin Unit Testleri:** `app/src/test` altında yönetici ve yardımcı sınıflar için birim testleri (`testDebugUnitTest` şu an `NO-SOURCE`).
- [ ] **Fiziksel Kabul Testleri:**
  - [ ] İki istemciyle indirme/yükleme hız limiti doğrulaması (offload açık/kapalı karşılaştırmalı).
  - [ ] Kontrollü IPv4 aktarımı ile sayaç, kota eşiği ve `Hızı düşür` / `Engelle` doğrulaması.
  - [ ] Hotspot kapat/aç ve telefon yeniden başlatma sonrası kural kalıcılığı.
  - [ ] Magisk ve APatch üzerinde evrensel Core modül testi.
  - [x] `SystemScreen.kt` içindeki deprecated `VisualTransformation` / `PasswordVisualTransformation` kullanımını `BasicSecureTextField` / `SecureTextField` ile güncelleme.

---

## Android Donanım / OS Sınırları (Kapsam Dışı)
- Çoklu eşzamanlı SSID / ayrı misafir Wi-Fi'si ve 802.1Q VLAN (çoğu telefon Wi-Fi yongası ve SoftAP yığını desteklemez).
- Donanım switch / çoklu Ethernet portu / Mesh (802.11r/k/v) ve donanım NAT offload ile QoS'in aynı anda çalışması.
- Operatör CGNAT arkasındaki mobil hatlarda dışarıdan gelen DNAT port yönlendirme ve DDNS.
