# Pocket Router

![版本](https://img.shields.io/badge/version-0.8.0-6750A4)
![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive%201.5.0-4285F4?logo=jetpackcompose&logoColor=white)
![Go](https://img.shields.io/badge/Core%20Daemon-Go%201.22%2B%20(ARM64)-00ADD8?logo=go&logoColor=white)
![Root Module](https://img.shields.io/badge/Root%20Module-KernelSU%20%7C%20Magisk%20%7C%20APatch-FF6D00)

**Pocket Router** 能把一台已 root 的 Android 手机变成一台功能完整、可集中管理的 Wi-Fi 路由器。它由现代化的 **Jetpack Compose（Material 3 Expressive）** 控制端 App、轻量的 **静态 ARM64 Go 守护进程（`pocketd`）**、**原生 TTL/跳数限制辅助程序（`pocket_ttl`）**，以及通用的 **KernelSU / KernelSU-Next / Magisk / APatch** 开机模块组成——即使 App 已关闭或设备重启，路由策略也能持续生效。

> **注意：** Pocket Router 不会开启或关闭 Android 的 Wi-Fi 热点。请先在 Android 系统设置中开启热点，Pocket Router 会接管热点接口上的流量整形、DNS、防火墙、路由、VPN、认证门户和统计分析。

---

## 界面截图

### Android App（Material 3 Expressive）

| 路由 | 设备 | 设备控制 | 系统 | DNS 与安全 |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/android-router.png" width="180" alt="路由页" /> | <img src="docs/screenshots/android-devices.png" width="180" alt="设备页" /> | <img src="docs/screenshots/android-device-detail.png" width="180" alt="设备控制页" /> | <img src="docs/screenshots/android-system.png" width="180" alt="系统设置页" /> | <img src="docs/screenshots/android-dns.png" width="180" alt="DNS 与安全页" /> |

### 核心 Web 管理面板（离线 M3 Expressive · 深色与浅色）

| 总览（深色） | 设备与侧边详情（浅色） |
| :---: | :---: |
| <img src="docs/screenshots/web-overview.png" width="460" alt="Web 面板总览" /> | <img src="docs/screenshots/web-devices.png" width="460" alt="Web 面板设备与侧边详情" /> |
| **DNS 与安全（AdBlock）** | **VPN 与路由（WireGuard / WAN 故障转移）** |
| <img src="docs/screenshots/web-security.png" width="460" alt="Web 面板 DNS 与安全" /> | <img src="docs/screenshots/web-routing.png" width="460" alt="Web 面板 VPN 与路由" /> |

> Android App 与无界面的核心 Web 管理面板都支持实时切换 **English / Türkçe / 简体中文**。上方 Web 面板截图使用的是演示数据。

---

## 架构概览

Pocket Router 由**三个相互协作的组件**构成：

1. **Android 控制端 App（`app/`）**
   - 使用 **Kotlin**、**Jetpack Compose**、**Material 3 Expressive（`material3:1.5.0`）** 构建，支持动态主题与实时切换 **English / Türkçe / 简体中文**（`AppLocale.kt`）。
   - 提供简洁的三标签界面（**路由**、**设备**、**系统**）、实时流量与逐客户端遥测、二维码分享（Web 面板 URL、WireGuard 客户端 `.conf`、访客兑换码），以及对核心托管的 **Web 管理面板**（`CoreWebPanelManager.kt`）的控制。
2. **核心守护进程（`pocketd`）与原生辅助程序（`pocket_ttl`）**
   - `pocketd` 是静态链接的 ARM64 **Go** 守护进程（`kernelsu/pocket-router-core/pocketd-src/`），在 `127.0.0.1:47800` 提供仅限本地回环的控制 API。
   - 内置离线优先的 **Web 管理面板**（即使未安装 Android App 也能独立运行），持续在后台执行全部规则，负责未知客户端检测、Webhook、Conntrack 查询、本地 DNS/AdBlock（`:5354`）、认证门户（`:8088`）、DHCP 静态保留（`PR_DHCP`）以及 WireGuard Netlink 配置。
   - `pocket_ttl`（`app/src/main/cpp/pocket_ttl.c`，通过 Android NDK 构建）提供快速的 IPv4 TTL / IPv6 跳数限制修改，并在不适用时回退到 `iptables`/`ip6tables` mangle。
3. **通用 Root 模块（`kernelsu/pocket-router-core/`）**
   - 可刷入的 ZIP，兼容 **KernelSU**、**KernelSU-Next**、**Magisk** 与 **APatch**（`customize.sh`、`service.sh`、`action.sh`、`open.sh`、`uninstall.sh`、`webroot/`）。
   - 开机自动启动 `pocketd`，在热点开关与设备重启后恢复已保存规则，在 KernelSU 操作菜单/WebUI 中提供 Web 面板控制与日志，并将所有配置、自定义设备名称与流量历史保存在 `/data/adb/pocket-router`。

```mermaid
flowchart TD
    UI["Android App（Compose M3 Expressive）"] -->|"本地回环 API（127.0.0.1:47800）"| DAEMON["pocketd（ARM64 Go 核心守护进程）"]
    WEB["核心 Web 管理面板（HTTP/HTTPS、CSRF）"] -->|"内嵌静态资源"| DAEMON
    MODULE["KernelSU / Magisk / APatch 模块"] -->|"启动与服务生命周期"| DAEMON
    DAEMON --> FW["iptables / ip6tables（NAT、Filter、Mangle）"]
    DAEMON --> QOS["tc 流量整形（HTB / CAKE / fq_codel）"]
    DAEMON --> RT["策略路由（表 190 VPN / 191 WAN / 192 静态路由）"]
    DAEMON --> DNS["本地 DNS 与 AdBlock 代理（:5354、DoH/DoT/UDP）"]
    DAEMON --> PORTAL["认证门户（:8088）与兑换码"]
    DAEMON --> DHCP["PR_DHCP 服务器（MAC 保留与租约）"]
    DAEMON --> WG["WireGuard（Kernel Netlink）与 OpenVPN"]
    DAEMON --> TTL["pocket_ttl 原生辅助程序（IPv4 TTL / IPv6 跳数限制）"]
    DAEMON --> CT["Conntrack 实时连接与会话终止"]
```

---

## 功能特性

### 设备控制、配额与分组
- 为每个客户端独立限制下载与上传速率（`tc` HTB/CAKE/police；任一方向设为 `0` 表示不限速）。
- 支持每日、每周、每月及自定义日期范围的 IPv4 配额，可执行**阻止**、**限速**或**提醒**动作。
- 共享的**全局热点配额**与所有客户端合计的**总带宽上限**。
- 即时访问开关、**限时阻止**以及可跨夜的**时间表**（支持按设备和按分组）。
- **设备分组**（儿童、访客、工作或自定义模板），统一应用共享的速率上限、时间表、DNS 与 QoS 优先级。
- **L2 Wi-Fi 去认证**踢下线、**网络唤醒（WoL）**、自定义且持久化的设备名称，以及实时 **Conntrack** 逐设备连接查看和一键终止会话。
- 后台**未知设备检测**，支持告警并可选择自动阻止。

### 热点 DNS、AdBlock 与防火墙
- 统一的三种**热点 DNS** 模式：**默认** / **自定义 IPv4** / **本地 AdBlock 代理（`:5354`）**。
- 内置 **AdBlock 与本地 DNS**：支持 **DoH / DoT / UDP** 上游、按类别拦截（广告、恶意软件、成人、社交、赌博）、自定义域名黑/白名单、自动解析 `router.lan`、自定义 `*.lan` DNS 记录以及实时 DNS 查询日志。
- 可选的 **DoT（853 端口）**与 **IPv6 DNS** 强制启用，防止客户端绕过 DNS 规则（保留逐客户端的绕过覆盖设置）。
- **L3 客户端隔离**、路由器本地访问保护（可选允许 Web 面板访问）、热点 IPv6 阻止、**SYN flood** 限速、**白名单模式**、目标端口阻止，以及自定义 MAC / IP / CIDR / 端口防火墙规则。

### VPN、WAN 故障转移与路由
- 内置 **WireGuard**（客户端与服务端模式，基于 Kernel Netlink），支持导入 `.conf`、通过**二维码**分享客户端配置，并支持 **OpenVPN**。
- **VPN 隧道路由（`table 190`）**：支持逐客户端分流（`inherit` 继承 / `force VPN` 强制走 VPN / `bypass` 绕过）与 **Kill-Switch**。
- **WAN 上行选择（`table 191`）**：可在移动数据、Wi-Fi、USB 网络共享或自定义接口间选择，支持**自动故障转移与 ping 看门狗**。
- 内置 **DHCP 服务器（`PR_DHCP`）**：支持 MAC 到静态 IP 的保留、在不替换 Android `network_stack` 的前提下自定义子网/地址池，以及查看活动租约。
- **DNAT 端口转发**（目标可为 MAC 或 IPv4/IPv6）与**静态 IPv4/IPv6 路由（`table 192`）**。
- **SoftAP 射频与信道扫描器**（2.4 GHz / 5 GHz 拥塞分析、频段与信道宽度强制设置、只读查看 SSID/安全性/L2 隔离）。
- 全局与逐客户端的 **IPv4 TTL / IPv6 跳数限制**覆盖。

### 访客门户、统计与本地 Web 面板
- **认证门户（`:8088`）**：支持点击同意或**兑换码**（有效期、最大使用次数、二维码分享、绕过名单以及实时撤销会话）。
- **24 小时逐时**与 **30 天逐日**堆叠流量图表，支持触摸/拖动查看与 **CSV 导出**。
- **8 个视图的无界面核心 Web 管理面板**（*总览*、*设备*、*Wi-Fi 与访客*、*DNS 与安全*、*VPN 与路由*、*QoS 与分组*、*连接与工具*、*系统*），直接内嵌于 `pocketd`，支持离线的 Material 3 Expressive 深色/浅色主题、实时切换 **English / Türkçe / 简体中文**、HTTP 或自签名 **HTTPS/TLS**、首次设置、密码锁定、CSRF 防护、会话超时与二维码 URL 分享。
- **诊断与工具**（ping、traceroute、DNS 测试、接口/邻居查看）、**Webhook 与本地告警**、**JSON 备份/恢复**、**本地审计日志**，以及一键**清除所有规则 / 紧急恢复**。

---

## 环境要求与兼容性

- **设备：** 已 root 的 **ARM64** Android 手机，系统 **Android 8.0+（API 26+）**。
- **Root 管理器：** **KernelSU**、**KernelSU-Next**、**Magisk** 或 **APatch**。
- **目标 SDK / 技术栈：** `compileSdk = 37`、`targetSdk = 36`、`minSdk = 26`、JDK 17+。
- 内核能力（例如 `HTB`、`CAKE`、`fq_codel`、内核 WireGuard、IPv6/mangle TTL 支持）会在运行时自动探测，并在 App 中透明报告。

---

## 安装与快速开始

1. **安装核心模块：** 在 **KernelSU**、**KernelSU-Next**、**Magisk** 或 **APatch** 中刷入 `kernelsu/dist/pocket-router-core.zip`，然后**重启**设备。
2. **安装 Android App：** 安装 APK，并在提示时授予 root 权限。
3. **开启热点：** 在系统设置中打开 Android 的 Wi-Fi 热点。
4. **配置与监控：**
   - 打开**路由**标签页，查看实时热点射频、流量、保护状态与快捷操作。
   - 在**设备**页管理已连接客户端、限速、配额、时间表、DNS/QoS/VPN 覆盖设置与实时连接。
   - 在**系统**页配置 AdBlock、WireGuard、WAN 故障转移、DHCP、认证门户、Web 面板、备份与诊断。
5. **检查守护进程状态（可选）：**
   ```sh
   curl -s http://127.0.0.1:47800/api/health
   ```

模块更新会保留 `/data/adb/pocket-router` 中的全部用户设置、设备名称与流量计数。

---

## 从源码构建

### 前置要求
- **JDK 17+** 与 Android SDK（`compileSdk 37`）
- **Go 1.22+**（工具链版本固定在 `kernelsu/pocket-router-core/pocketd-src/go.mod`）
- **Android NDK**（用于编译 `pocket_ttl`）

### Android App
本项目使用 **AGP 9.1.1**、**Compose Compiler plugin 2.3.0**、**Compose BOM 2026.12.00** 和 **Material 3 `1.5.0`**。

```sh
# 单元测试
./gradlew testDebugUnitTest

# 构建 Debug APK 并安装到已连接设备
./gradlew assembleDebug
./gradlew :app:installDebug

# Release APK（启用 R8 完整模式与资源压缩）
./gradlew assembleRelease
```

`app/proguard-rules.pro` 有意保持精简，依赖 Compose 自带的 consumer ProGuard 规则。

### 核心守护进程与 Root 模块 ZIP
用一条命令构建全部内容（Go 测试、静态 ARM64 `pocketd`、NDK `pocket_ttl` 以及可刷入的 `pocket-router-core.zip`）：

```sh
./tools/build_core.sh --ndk /path/to/android-ndk
```

也可以逐步手动执行：

```sh
# 运行 Go 守护进程单元测试
go -C kernelsu/pocket-router-core/pocketd-src test ./...

# 交叉编译静态 ARM64 pocketd
GOOS=linux GOARCH=arm64 CGO_ENABLED=0 \\
  go -C kernelsu/pocket-router-core/pocketd-src build \\
  -trimpath -ldflags='-s -w' -o ../bin/pocketd .

# 通过 NDK 构建原生 TTL 辅助程序
ANDROID_NDK_ROOT=/path/to/android-ndk ./tools/build_pocket_ttl.sh
```

---

## 仓库结构

```text
pocket-router/
├── app/                                 # Android Jetpack Compose（M3 Expressive）App
│   └── src/main/
│       ├── cpp/pocket_ttl.c             # 原生 IPv4 TTL / IPv6 跳数限制辅助程序
│       └── java/dev/pocketrouter/
│           ├── MainActivity.kt          # 导航壳、状态与 root 编排
│           ├── RouterScreen.kt          # 状态主卡片、实时流量、保护状态与快捷操作
│           ├── DevicesScreen.kt         # 分段客户端列表、筛选与三标签客户端设置
│           ├── SystemScreen.kt          # 可搜索的六分类设置中心与工具
│           ├── NetworkSections.kt       # DNS/AdBlock、防火墙、QoS、VPN、WAN、DHCP、认证门户、Conntrack
│           ├── QuotaChartSections.kt    # 共享配额/限速、24h/30d 图表与 CSV 导出
│           ├── AppLocale.kt             # 运行时 English / Türkçe / 简体中文语言管理器
│           ├── CoreWebPanelManager.kt   # 核心 Web 面板的本地回环控制客户端
│           ├── QrCodeGenerator.kt       # 纯 Kotlin 实现的 ISO/IEC 18004 二维码生成器
│           └── UiComponents.kt          # 共享的 M3 Expressive ButtonGroups、开关、搜索与对话框
├── docs/screenshots/                    # 英文 Android 与 Web 面板截图
├── kernelsu/pocket-router-core/         # 通用 KernelSU / Magisk / APatch 模块
│   ├── customize.sh / service.sh        # 安装与开机生命周期脚本
│   ├── action.sh / open.sh / uninstall.sh # 管理器操作菜单、Web 面板开关与卸载
│   ├── module.prop                      # 模块元数据（v0.8.0）
│   ├── bin/                             # 编译好的 ARM64 pocketd 与 pocket_ttl
│   ├── webroot/                         # KernelSU WebUI 入口（EN / TR）
│   └── pocketd-src/                     # Go 守护进程源码、i18n.go、内嵌 webpanel/ 与测试
└── tools/
    ├── build_core.sh                    # 核心组件与 ZIP 的端到端构建脚本
    └── build_pocket_ttl.sh              # pocket_ttl 的 NDK 构建辅助脚本
```

---

## 安全与隐私

- **100% 本地与离线：** 无云端后端、遥测或外部统计。所有策略、日志与用量数据都保留在设备上。
- **加固的局域网 Web 面板：** 仅绑定热点局域网接口；支持自签名 **HTTPS/TLS**、密码锁定、CSRF 令牌、会话超时与严格的 CSP 响应头。
- **敏感数据处理：** 从不读取、记录或导出 Android SoftAP 密码；WireGuard 私钥、预共享密钥、Web 面板密码与原始兑换码不会出现在日志和诊断摘要中。
- **安全恢复：** 经确认的**清除所有规则**操作会干净地移除所有 `PR_*` 链，同时不会删除自定义设备名称、Web 面板凭据或流量历史。

---

## 已知限制

- 流量统计、配额与阻止主要针对 **IPv4**；IPv6 阻止作为开关提供以防止绕过，硬件网络共享卸载行为会因设备/SoC 而异。
- **DNAT 端口转发**需要可路由的公网 WAN 地址，在运营商级 NAT（**CGNAT**）之后无法接受入站连接。
- 启动和停止 Android Wi-Fi 热点仍由 Android 系统设置控制。
