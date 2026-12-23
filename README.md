# Pocket Router

![Version](https://img.shields.io/badge/version-0.8.0-6750A4)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive%201.5.0-4285F4?logo=jetpackcompose&logoColor=white)
![Go](https://img.shields.io/badge/Core%20Daemon-Go%201.22%2B%20(ARM64)-00ADD8?logo=go&logoColor=white)
![Root Module](https://img.shields.io/badge/Root%20Module-KernelSU%20%7C%20Magisk%20%7C%20APatch-FF6D00)

**Pocket Router** turns a rooted Android phone into a full-featured, managed Wi-Fi router. It combines a modern **Jetpack Compose (Material 3 Expressive)** control app, a lightweight **static ARM64 Go daemon (`pocketd`)**, a **native TTL/Hop-Limit helper (`pocket_ttl`)**, and a universal **KernelSU / KernelSU-Next / Magisk / APatch** boot module so your router policies keep running even when the app is closed or after a reboot.

> **Note:** Pocket Router does not toggle Android's Wi-Fi Hotspot on or off — enable the hotspot from Android System Settings, and Pocket Router takes over traffic shaping, DNS, firewalling, routing, VPN, captive portal, and analytics on the hotspot interface.

---

## Screenshots

### Android App (Material 3 Expressive)

| Router | Devices | Device Controls | System | DNS & Security |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/android-router.png" width="180" alt="Router tab" /> | <img src="docs/screenshots/android-devices.png" width="180" alt="Devices tab" /> | <img src="docs/screenshots/android-device-detail.png" width="180" alt="Device controls" /> | <img src="docs/screenshots/android-system.png" width="180" alt="System settings" /> | <img src="docs/screenshots/android-dns.png" width="180" alt="DNS and Security" /> |

### Core Web Admin Panel (Offline M3 Expressive · Dark & Light)

| Overview (Dark) | Devices & Side Sheet (Light) |
| :---: | :---: |
| <img src="docs/screenshots/web-overview.png" width="460" alt="Web Panel Overview" /> | <img src="docs/screenshots/web-devices.png" width="460" alt="Web Panel Devices and Side Sheet" /> |
| **DNS & Security (AdBlock)** | **VPN & Routing (WireGuard / WAN Failover)** |
| <img src="docs/screenshots/web-security.png" width="460" alt="Web Panel DNS and Security" /> | <img src="docs/screenshots/web-routing.png" width="460" alt="Web Panel VPN and Routing" /> |

> Both the Android app and the headless Core Web Admin Panel support live **English / Turkish / Simplified Chinese** localization. Web Panel screenshots above use demo data.

---

## Architecture Overview

Pocket Router is split into **three cooperative components**:

1. **Android Control App (`app/`)**
   - Built with **Kotlin**, **Jetpack Compose**, **Material 3 Expressive (`material3:1.5.0`)**, dynamic theming, and live **English / Turkish / Simplified Chinese** localization (`AppLocale.kt`).
   - Provides a clean 3-tab interface (**Router**, **Devices**, **System**), real-time traffic and per-client telemetry, QR code sharing (Web Panel URL, WireGuard client `.conf`, guest vouchers), and controls for the Core-hosted **Web Admin Panel** (`CoreWebPanelManager.kt`).
2. **Core Daemon (`pocketd`) & Native Helper (`pocket_ttl`)**
   - `pocketd` is a statically linked ARM64 **Go** daemon (`kernelsu/pocket-router-core/pocketd-src/`) exposing a loopback-only control API at `127.0.0.1:47800`.
   - Embeds the offline-first **Web Admin Panel** (works headlessly even without the Android app installed), enforces all rules continuously in the background, handles unknown-client detection, webhooks, Conntrack queries, local DNS/AdBlock (`:5354`), Captive Portal (`:8088`), DHCP reservations (`PR_DHCP`), and WireGuard Netlink configuration.
   - `pocket_ttl` (`app/src/main/cpp/pocket_ttl.c`, built via Android NDK) provides fast IPv4 TTL / IPv6 Hop-Limit manipulation alongside `iptables`/`ip6tables` mangle fallback.
3. **Universal Root Module (`kernelsu/pocket-router-core/`)**
   - Flashable ZIP compatible with **KernelSU**, **KernelSU-Next**, **Magisk**, and **APatch** (`customize.sh`, `service.sh`, `action.sh`, `open.sh`, `uninstall.sh`, `webroot/`).
   - Starts `pocketd` on boot, restores saved rules across hotspot toggles and reboots, exposes Web Panel controls & logs in the KernelSU action menu/WebUI, and preserves all configuration, custom device names, and traffic history under `/data/adb/pocket-router`.

```mermaid
flowchart TD
    UI["Android App (Compose M3 Expressive)"] -->|"Loopback API (127.0.0.1:47800)"| DAEMON["pocketd (ARM64 Go Core Daemon)"]
    WEB["Core Web Admin Panel (HTTP/HTTPS, CSRF)"] -->|"Embedded Static Assets"| DAEMON
    MODULE["KernelSU / Magisk / APatch Module"] -->|"Boot & Service Lifecycle"| DAEMON
    DAEMON --> FW["iptables / ip6tables (NAT, Filter, Mangle)"]
    DAEMON --> QOS["tc Traffic Shaping (HTB / CAKE / fq_codel)"]
    DAEMON --> RT["Policy Routing (Tables 190 VPN / 191 WAN / 192 Static)"]
    DAEMON --> DNS["Local DNS & AdBlock Proxy (:5354, DoH/DoT/UDP)"]
    DAEMON --> PORTAL["Captive Portal (:8088) & Vouchers"]
    DAEMON --> DHCP["PR_DHCP Server (MAC Reservations & Leases)"]
    DAEMON --> WG["WireGuard (Kernel Netlink) & OpenVPN"]
    DAEMON --> TTL["pocket_ttl Native Helper (IPv4 TTL / IPv6 HL)"]
    DAEMON --> CT["Conntrack Live Flows & Session Kill"]
```

---

## Features

### Device Control, Quotas & Groups
- Per-client independent download & upload speed limits (`tc` HTB/CAKE/police; set either direction to `0` for unlimited).
- Daily, weekly, monthly, and custom date-range IPv4 quotas with **Block**, **Throttle**, or **Warn** actions.
- Shared **global hotspot quota** and **shared total bandwidth cap** across all clients.
- Instant access toggle, **timed blocks**, and **overnight-capable schedules** (per device and per group).
- **Device Groups** (templates for Kids, Guests, Work, or custom profiles) applying shared speed caps, schedules, DNS, and QoS priority.
- **L2 Wi-Fi Deauth** kick, **Wake-on-LAN (WoL)**, custom persistent device names, and live **Conntrack** per-device flow inspection with 1-tap session kill.
- Background **unknown-client detection** with alerts and optional automatic blocking.

### Hotspot DNS, AdBlock & Firewall
- Unified 3-mode **Hotspot DNS** control: **Default** / **Custom IPv4** / **Local AdBlock Proxy (`:5354`)**.
- Built-in **AdBlock & Local DNS** with **DoH / DoT / UDP** upstream selection, category blocking (ads, malware, adult, social, gambling), custom block/allow domain lists, automatic `router.lan` resolution, custom `*.lan` DNS records, and live DNS query log.
- Optional **DoT (port 853)** and **IPv6 DNS** enforcement to prevent clients from bypassing DNS rules (respects per-client bypass overrides).
- **L3 client isolation**, router local-access guard (with optional Web Panel allow rule), hotspot IPv6 blocking, **SYN flood** rate-limiting, **Allowlist mode**, target port blocking, and custom MAC / IP / CIDR / port firewall rules.

### VPN, WAN Failover & Routing
- Built-in **WireGuard** (client & server mode via Kernel Netlink) with `.conf` import and **QR code** client config sharing, plus **OpenVPN** support.
- **VPN tunnel routing (`table 190`)** with per-client split-tunneling (`inherit`, `force VPN`, `bypass`) and **Kill-Switch**.
- **WAN uplink selector (`table 191`)** across Cellular, Wi-Fi, USB tethering, or custom interfaces, with **automatic Failover & ping Watchdog**.
- Built-in **DHCP server (`PR_DHCP`)** supporting MAC-to-static-IP reservations, custom subnets/pools without replacing Android's `network_stack`, and active lease viewing.
- **DNAT port forwarding** (MAC or IPv4/IPv6 targets) and **static IPv4/IPv6 routes (`table 192`)**.
- **SoftAP radio & channel scanner** (2.4 GHz / 5 GHz congestion analysis, band & channel width forcing, read-only SSID/security/L2 isolation view).
- Global and per-client **IPv4 TTL / IPv6 Hop-Limit** overrides.

### Guest Portal, Analytics & Local Web Panel
- **Captive Portal (`:8088`)** with click-through agreement or **voucher codes** (duration, max uses, QR code sharing, bypass list, and live session revocation).
- **24-hour hourly** and **30-day daily** stacked traffic charts with touch/scrub inspection and **CSV export**.
- **8-view headless Core Web Admin Panel** (*Overview*, *Devices*, *Wi-Fi & Guest*, *DNS & Security*, *VPN & Routing*, *QoS & Groups*, *Connections & Tools*, *System*) embedded directly in `pocketd` with offline Material 3 Expressive Light/Dark themes, live **English / Turkish / Simplified Chinese** toggle, HTTP or self-signed **HTTPS/TLS**, first-time setup, password lockout, CSRF protection, session timeout, and QR URL sharing.
- **Diagnostics & Tools** (ping, traceroute, DNS test, interface/neighbor inspection), **Webhook & local alerts**, **JSON backup/restore**, **local audit log**, and 1-tap **Remove All Rules / Emergency Recovery**.

---

## Requirements & Compatibility

- **Device:** Rooted **ARM64** Android phone running **Android 8.0+ (API 26+)**.
- **Root Manager:** **KernelSU**, **KernelSU-Next**, **Magisk**, or **APatch**.
- **Target SDK / Stack:** `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`, JDK 17+.
- Kernel capabilities (e.g., `HTB`, `CAKE`, `fq_codel`, kernel WireGuard, IPv6/mangle TTL support) are automatically probed at runtime and transparently reported in the app.

---

## Installation & Quick Start

1. **Install the Core Module:** Flash `kernelsu/dist/pocket-router-core.zip` in **KernelSU**, **KernelSU-Next**, **Magisk**, or **APatch**, then **reboot** your device.
2. **Install the Android App:** Install the APK and grant root access when prompted.
3. **Enable Hotspot:** Turn on Android's Wi-Fi Hotspot from System Settings.
4. **Configure & Monitor:**
   - Open the **Router** tab to verify live hotspot radio, traffic, protection status, and quick actions.
   - Manage connected clients, speed caps, quotas, schedules, DNS/QoS/VPN overrides, and live connections from **Devices**.
   - Configure AdBlock, WireGuard, WAN failover, DHCP, Captive Portal, Web Panel, backups, and diagnostics under **System**.
5. **Check Daemon Health (optional):**
   ```sh
   curl -s http://127.0.0.1:47800/api/health
   ```

Module updates preserve all user settings, device names, and traffic counters in `/data/adb/pocket-router`.

---

## Building from Source

### Prerequisites
- **JDK 17+** & Android SDK (`compileSdk 37`)
- **Go 1.22+** (toolchain pinned in `kernelsu/pocket-router-core/pocketd-src/go.mod`)
- **Android NDK** (for compiling `pocket_ttl`)

### Android App
This project uses **AGP 9.1.1**, **Compose Compiler plugin 2.3.0**, **Compose BOM 2026.12.00**, and **Material 3 `1.5.0`**.

```sh
# Unit tests
./gradlew testDebugUnitTest

# Debug APK & install on connected device
./gradlew assembleDebug
./gradlew :app:installDebug

# Release APK (R8 full mode + resource shrinking enabled)
./gradlew assembleRelease
```

`app/proguard-rules.pro` is intentionally minimal and relies on Compose's consumer ProGuard rules.

### Core Daemon & Root Module ZIP
Build everything (Go tests, static ARM64 `pocketd`, NDK `pocket_ttl`, and flashable `pocket-router-core.zip`) with one command:

```sh
./tools/build_core.sh --ndk /path/to/android-ndk
```

Or run each step manually:

```sh
# Run Go daemon unit tests
go -C kernelsu/pocket-router-core/pocketd-src test ./...

# Cross-compile static ARM64 pocketd
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 \
  go -C kernelsu/pocket-router-core/pocketd-src build \
  -trimpath -ldflags='-s -w' -o ../bin/pocketd .

# Build native TTL helper via NDK
ANDROID_NDK_ROOT=/path/to/android-ndk ./tools/build_pocket_ttl.sh
```

---

## Repository Structure

```text
pocket-router/
├── app/                                 # Android Jetpack Compose (M3 Expressive) app
│   └── src/main/
│       ├── cpp/pocket_ttl.c             # Native IPv4 TTL / IPv6 Hop-Limit helper
│       └── java/dev/pocketrouter/
│           ├── MainActivity.kt          # Navigation shell, state & root orchestration
│           ├── RouterScreen.kt          # Status hero, live traffic, protection & quick actions
│           ├── DevicesScreen.kt         # Segmented client list, filters & 3-tab client settings
│           ├── SystemScreen.kt          # Searchable 6-category settings hub & tools
│           ├── NetworkSections.kt       # DNS/AdBlock, Firewall, QoS, VPN, WAN, DHCP, Portal, Conntrack
│           ├── QuotaChartSections.kt    # Shared quota/speed cap, 24h/30d charts & CSV export
│           ├── AppLocale.kt             # Runtime English / Turkish / Simplified Chinese locale manager
│           ├── CoreWebPanelManager.kt   # Loopback control client for Core Web Panel
│           ├── QrCodeGenerator.kt       # Pure-Kotlin ISO/IEC 18004 QR generator
│           └── UiComponents.kt          # Shared M3 Expressive ButtonGroups, switches, search & dialogs
├── docs/screenshots/                    # English Android & Web Panel screenshots
├── kernelsu/pocket-router-core/         # Universal KernelSU / Magisk / APatch module
│   ├── customize.sh / service.sh        # Installer & boot lifecycle scripts
│   ├── action.sh / open.sh / uninstall.sh # Manager action menu, Web Panel toggle & uninstall
│   ├── module.prop                      # Module metadata (v0.8.0)
│   ├── bin/                             # Compiled ARM64 pocketd & pocket_ttl
│   ├── webroot/                         # KernelSU WebUI entry (EN / TR)
│   └── pocketd-src/                     # Go daemon source, i18n.go, embedded webpanel/ & tests
└── tools/
    ├── build_core.sh                    # End-to-end Core + ZIP builder
    └── build_pocket_ttl.sh              # NDK build helper for pocket_ttl
```

---

## Security & Privacy

- **100% Local & Offline:** No cloud backend, telemetry, or external analytics. All policies, logs, and usage stats remain on the device.
- **Hardened LAN Web Panel:** Binds strictly to the hotspot LAN interface; supports self-signed **HTTPS/TLS**, password lockout, CSRF tokens, session timeouts, and strict CSP headers.
- **Sensitive Data Hygiene:** Android SoftAP passphrases are never read, logged, or exported; WireGuard private keys, preshared keys, Web Panel passwords, and raw voucher codes are excluded from logs and diagnostics summaries.
- **Safe Recovery:** A single confirmed **Remove All Rules** action cleanly strips all `PR_*` chains without wiping custom device names, Web Panel credentials, or traffic history.

---

## Known Limitations

- Traffic accounting, quotas, and blocking primarily target **IPv4**; IPv6 blocking is available as a toggle to prevent bypass, and hardware tethering offload behavior varies by device/SoC.
- **DNAT port forwarding** requires a routable WAN address and will not accept inbound connections behind carrier-grade NAT (**CGNAT**).
- Starting and stopping the Android Wi-Fi Hotspot remains controlled by Android System Settings.
