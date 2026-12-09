# AdGuard Home 管理中心

OpenWrt / ImmortalWrt / iStoreOS 的 AdGuard Home LuCI 管理中心：安装、DNS 接管、过滤与看护一体化，三步上手，低侵入接管。

> 插件只负责「装内核、接 DNS、看状态」；更细的过滤与高级项仍由 AdGuard Home 面板管理。

<div align=center>
<img src="https://ozero.top/media/2026/12/6b17f537863415.90682401.png" width="1100" height="781">
</div>

## 目录

- **了解**：[概览](#概览) · [功能特性](#功能特性) · [兼容性](#兼容性)
- **使用**：[安装](#安装) · [三步上手](#三步上手) · [DNS 接管方式](#dns-接管方式) · [常见问题](#常见问题)
- **开发**：[项目结构](#项目结构) · [构建](#构建) · [文档](#文档) · [更新日志](#更新日志) · [许可证](#许可证)
- **组网**：[SmartDNS 组网设置说明](docs/DNS分流与代理组网方案.md)

---

## 概览

**一句话**：把 AdGuard Home 的「安装、DNS 接管、过滤、看护、统计」收进一个 LuCI 页面，三步完成，不需要手改配置。

- **不用懂 DNS**：默认接管 53，DNSMasq 自动移到 1745，停止或卸载原样还原；
- **不用找内核**：自动识别架构下载，国内网络与 fake-IP 环境都有方案；
- **不用提前配**：内置账号、规则、中文界面与日志周期，启用即用；
- **不挑固件**：新旧 LuCI 均支持，覆盖 OpenWrt、ImmortalWrt、iStoreOS 及衍生固件。

不适用 Docker、NAS、普通 Linux 发行版；LoongArch 架构暂不支持。详细说明见 [Wiki](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki)。

---

## 功能特性

| 模块 | 能力 |
|---|---|
| 安装与内核 | 三步引导（装内核 → 一键启用 → 打开面板）；自动识别架构下载官方内核，可选正式 / 预发布 / 旧版本；多反代与官方 CDN 兜底，fake-IP 环境自动解析真实 IP，换内核前备份配置 |
| DNS 接入 | 接管 53、PassWall / PassWall2 前置、DNSMasq 上游、Clash 前置、仅面板五种方式；与 Clash 劫持 / 转发、PassWall 劫持共存，不关闭对方功能 |
| 过滤规则 | 按内存 512MB / 1GB / 2GB+ 切换 3 / 4 / 6 个分类订阅，广告根域兜底；安全搜索、浏览安全、家长控制、成人内容、DoH 拦截各自开关 |
| 看护与维护 | procd 托管，内核异常退出自动恢复 DNSMasq；PassWall 端口自动跟随；家长控制探活保护；内核与配置更新前备份、校验失败回滚 |
| 可观测 | 概览四项统计每 2 秒刷新；查询日志与分级运行日志（带原因码）；一键只读自检；页面内检查与更新版本 |

完整的开关说明、档位细节与日志说明见 [功能说明](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/功能说明)。

---

## 兼容性

| 项目 | 说明 |
|---|---|
| 固件 | OpenWrt 23.05 / 24.10、ImmortalWrt、iStoreOS，以及基于新版 LuCI 的衍生固件 |
| 25.12 及 apk 系统 | iStoreOS 25.12、OpenWrt 25.12 使用 `apk`，不能装 `.ipk`；下载 `.apk` 安装包后用 `apk add` 安装，或用 `install.sh` |
| 旧固件 | OpenWrt 22.03 及更早的原生 Lua LuCI 使用 `legacy` 版本（不依赖 `luci-compat`） |
| 架构 | x86_64 / 386、ARM64、ARM v5/v6/v7/v8、MIPS / MIPSel / MIPS64 / MIPS64el、RISC-V 64、PPC64LE（暂不支持 LoongArch） |
| 实测环境 | Kwrt aarch64、iStoreOS 24.10 / 25.12 x86_64；内核实测 AdGuard Home v0.107.80 与 v1.0.0-b.2 |

> ⚠️ 与旧版 `luci-app-adguardhome` 冲突，安装前先卸载旧插件及中文语言包。

---

## Android App（AGHTools 管理器）

配套 Android 手机端提供两种模式：

- **路由器管理**：连接同一局域网内的 LuCI，管理服务、日志、过滤规则、设置、内核与插件更新；
- **手机端过滤**：不连接路由器，使用手机 VPN 仅接管 DNS，内置 2GB 六类规则，支持应用分流、开机自启、通知栏 / 快捷磁贴暂停 30 秒与拦截日志。

到 [Releases](../../releases) 下载 `AGHTools<版本>.apk`；首次开启手机端过滤需授权 VPN。详见 [android/README.md](android/README.md)。

---

## 安装

到 [Releases](../../releases) 下载，**同一设备只装其中一个**：

| 安装包 | 适用固件 |
|---|---|
| `luci-app-adguardhome-lite_<版本>_all.ipk` | OpenWrt 23.05 / 24.10、ImmortalWrt、iStoreOS 等新版 LuCI |
| `luci-app-adguardhome-lite_<版本>-legacy_all.ipk` | OpenWrt 22.03 及更早的原生 Lua LuCI |
| `luci-app-adguardhome-lite_<版本>.run` | 离线自解压包，内含 ipk 与 apk 安装包，自动识别 opkg / apk 系统，22.03 及更早 / 23.05 / 24.10 / 25.12+（含 iStoreOS）均可安装 |
| `luci-app-adguardhome-lite-<版本>.apk` | OpenWrt / iStoreOS 25.12+（apk 包格式），见下方 |
| `AGHTools<版本>.apk` | Android 手机端（路由器管理 / 手机端 DNS 过滤） |

> **建议**：优先用 SSH 工具或终端命令行安装，报错直观、一条命令完成；不想上传安装包时下载 `.run` 离线包，`sh /tmp/luci-app-adguardhome-lite_<版本>.run` 全版本固件通用。

**LuCI 上传（推荐）**

1. 打开 `http://路由器IP` → **系统 → 软件包**；
2. 找到 **上传安装包**，选择对应 `.ipk`；
3. 等依赖装完，在 **服务** 菜单打开 **AdGuard Home 管理中心**。

**命令行**

```sh
opkg install /tmp/luci-app-adguardhome-lite_*.ipk
```

**25.12 / apk 系统**（`.ipk` 装不上，下载 `.apk` 安装）：

```sh
# 先上传 luci-app-adguardhome-lite-1.3.13-r13.apk 到 /tmp
apk add --allow-untrusted /tmp/luci-app-adguardhome-lite-1.3.13-r13.apk
```

> **注意**：LuCI「软件包管理器」上传安装执行的是不带 `--allow-untrusted` 的 `apk add`。未导入公钥时会报 `UNTRUSTED signature`；先按下方导入公钥后即可直接上传安装，也无需添加软件源。

apk 会记住安装记录，升级时重复执行即可覆盖安装，卸载用 `apk del luci-app-adguardhome-lite`（保留配置与内核）。

**SSH 或路由器终端添加软件源安装**（用 SSH 工具连接，或在 LuCI「终端」里，逐条命令输入即可安装；一次配置，之后 `apk add` 直接安装 / 更新）：

```sh
# 1. 导入签名公钥，让 apk 信任该源
mkdir -p /etc/apk/keys
curl -fsSL https://agh.ten-zero.xyz/agh-apk.pem -o /etc/apk/keys/agh-apk.pem

# 2. 删除旧的目录写法，写入 packages.adb 软件源
sed -i '\#^https://agh.ten-zero.xyz/all$#d' /etc/apk/repositories.d/customfeeds.list
echo "https://agh.ten-zero.xyz/all/packages.adb" >> /etc/apk/repositories.d/customfeeds.list

# 3. 刷新索引并安装
apk update
apk add luci-app-adguardhome-lite
```

> 也可在 LuCI「软件包」页的软件源里新增 `https://agh.ten-zero.xyz/all/packages.adb`，公钥仍需先按第 1 步导入。

不便传文件时也可用脚本安装（OpenWrt 23.05 / 24.10 同样可用）：

```sh
curl -fsSL https://raw.githubusercontent.com/Ozero-top/luci-app-adguardhome-lite/main/install.sh | sh
```

> `.apk` 与 `install.sh` 二选一：脚本安装不写入 apk 数据库，混用会出现「apk 认为没装 / 文件被覆盖」。

国内网络、指定版本、强制更新、卸载与参数说明见 [安装与升级](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/安装与升级)。

---

## 三步上手

1. **安装内核**：概览页点「安装/更新内核」，等进度完成；
2. **一键启用**：点「一键启用」，插件从模板生成配置并接管 DNS；
3. **打开 AGH 面板**：点「打开 AGH 面板」，用 `admin` / `admin123` 登录（首次登录建议修改密码）。

默认配置：

- 面板：`0.0.0.0:13800`；DNS：默认「接管 53 端口」，DNSMasq 移到 `1745`；
- 过滤规则：按内存选档（512MB 3 个 / 1GB 4 个 / 2GB+ 6 个分类列表），白名单默认添加但不启用；
- 日志与统计保留 30 天，查询日志只存内存不写闪存；DNS 缓存开启（16MB、最小 TTL 0）；
- 加密上游默认关闭（仅「Clash 前置」可开启）；DNSSEC 与 fallback 默认关闭，避免 fake-IP 污染与查询绕过。

完整上手步骤与首次登录说明见 [快速上手](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/快速上手)。

---

## DNS 接管方式

| 方式 | 完整链路 | 适用场景 |
|---|---|---|
| **接管 53 端口**（默认） | 客户端 → 53 AdGuard Home → 1745 DNSMasq → 上游（开了 Clash「DNS 转发」才是 7874 Clash DNS，否则 WAN / ISP DNS） | 想逐设备统计；装了 Clash、开着 DNS 劫持/转发也能用 |
| PassWall / PassWall2 前置 | 客户端 → 53 AdGuard Home → PassWall DNS → 分流 | 装了 PassWall，不想关它的 DNS 劫持，又要过滤与逐设备统计 |
| DNSMasq 上游 | 客户端 → 53 DNSMasq → 5333 AdGuard Home → 自动上游 | 不想让 AdGuard Home 占 53，且没有程序抢 53 |
| Clash 前置 | 客户端 → Clash 劫持 → 7874 Clash DNS → 5335 AdGuard Home → 真实 DNS | 不想让 AdGuard Home 占 53、不需要逐设备统计 |
| 仅面板模式 | 不接管 DNS，仅提供管理面板 | 先体验面板或手动接管 |

**要点**

- **推荐组合「接管 53 + Clash」**：插件写入 `agh_dns_redirect` 链（`priority -101`），在 Clash 规则前收回局域网 53 查询，劫持目标写 `:53`、`:1745` 或 `:7874` 都绕不过过滤。只有 Clash 开「DNS 转发」时才走 7874，否则 DNSMasq 直接走 WAN / ISP DNS；可用 `uci get dhcp.@dnsmasq[0].server` 确认。
- **PassWall 前置**：无需关闭 PassWall 的 DNS 劫持，上游自动指向其动态 DNS 端口（1.x `11400` 起 / 2.x `2001` 起）并跟随端口变化。
- **排除接口 / 客户端**：仅「接管 53」，命中的查询交给 DNSMasq（1745），不进 AdGuard Home、不计入统计。
- **自定义域名转发**：需要这些域名也走过滤时，把 `server=/域名/IP` 改到 AdGuard Home 的 `[/域名/]IP` 上游写法。
- **「Clash 串联」已下线**，旧配置在保存或启动时自动迁移为「接管 53 端口」。
- **配合 SmartDNS**：AdGuard Home 只做过滤与统计，国内外分流交给 SmartDNS（6053），本插件上游填 `127.0.0.1:6053`；与 Clash / PassWall 三件套的链路、端口、Fake-IP 缓存与排障说明见 [SmartDNS 组网设置说明](docs/DNS分流与代理组网方案.md)。

完整链路、检查命令、启动顺序与模式对比见 [DNS 接管方式](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/DNS-接管方式)。

---

## 常见问题

- **装不上 / 25.12 用 apk？** 25.12+ 下载 Release 中的 `.apk`，上传后 `apk add --allow-untrusted` 安装，升级重复执行即可；也可用 `install.sh`，但脚本安装不写入 apk 数据库，升级卸载继续用它。见 [安装与升级](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/安装与升级)。
- **启用后不能上网、面板打不开？** 概览点「停止并关闭自启」会恢复接管前的 DNSMasq 设置；仍异常按 [排障手册](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/排障手册) 逐项检查。
- **同时运行 Clash 时去广告不生效？** 先看 `nft list chain inet fw4 agh_dns_redirect` 是否有 `redirect to :53`，没有就重新保存一次「接管 53 端口」。见 [常见问题](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/常见问题)。
- **内核下载失败或重启后消失？** 检查网络与系统时间、启用 GitHub 反代；内核默认在 `/tmp`，重启会消失，可改到内置存储。
- **卸载后 DNS 会恢复吗？** 会，只写回接管前记录的值；`--uninstall` 保留配置与内核，`--purge` 才删除。见 [卸载与回滚](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/卸载与回滚)。

---

## 项目结构

```text
.
├── src/luci-app-adguardhome-lite/       # 插件源码（OpenWrt 包结构）
│   ├── luasrc/                          # Lua 控制器与页面模板
│   ├── htdocs/luci-static/resources/    # 页面样式与脚本
│   ├── root/usr/share/adguardhome-lite/ # 安装、接管、更新等核心脚本
│   ├── root/etc/init.d/                 # procd 服务脚本
│   └── Makefile                         # OpenWrt SDK 构建入口
├── install.sh                          # 脚本安装入口（25.12 / apk 系统，无需安装包）
├── android/                            # AGHTools Android 客户端（Kotlin + Compose）
├── tools/build_ipk.py                   # 免 SDK 直接构建 ipk
├── tools/build_run.py                   # 构建离线自解压 .run 安装包
├── docs/安装与使用说明.md                # 安装、验证与排障文档
└── README.md
```

---

## 构建

**直接生成 ipk（无需 OpenWrt SDK，需要 Python 3）**

```sh
python tools/build_ipk.py   # 生成 modern / legacy 两个 ipk 与 SHA256SUMS
python tools/build_run.py   # 生成 .run 并把校验值追加到 SHA256SUMS
```

**使用 OpenWrt SDK**

把 `src/luci-app-adguardhome-lite/` 放进 SDK 的 `package/` 或 feed 目录：

```sh
make menuconfig   # LuCI → Applications → luci-app-adguardhome-lite
make package/luci-app-adguardhome-lite/compile V=s
```

---

## 文档

| 内容 | 位置 |
|---|---|
| 安装、升级与卸载 | [安装与升级](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/安装与升级) · [卸载与回滚](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/卸载与回滚) |
| 三步上手与默认配置 | [快速上手](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/快速上手) |
| DNS 接管、Clash / PassWall 共存 | [DNS 接管方式](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/DNS-接管方式) |
| 搭配 SmartDNS 组网（Clash / PassWall） | [DNS 分流与代理组网方案](docs/DNS分流与代理组网方案.md) |
| 功能与规则档位 | [功能说明](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/功能说明) |
| 常见问题与排障 | [常见问题](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/常见问题) · [排障手册](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/排障手册) |
| 完整更新日志 | [版本记录](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/版本记录) |
| 仓库内详细文档 | [安装与使用说明](docs/安装与使用说明.md) |
| 预置规则仓库 | [AdguardHome-Rrules](https://github.com/Ozero-top/AdguardHome-Rrules) |

插件内「使用说明」标签也包含三步上手、接管方式选择与常见问题。

---

## 更新日志

### 1.3.13-13

- **设置页排版重整**：启用开关与 DNS 接管方式各占一整行，端口/监听地址/更新通道/反代、接口/安装位置/工作目录/布局分两行四列
- **开关分组更清晰**：启用开关行与 DNS 缓存两个开关加上线框，缓存两开关并排并以竖线分隔
- **并排紧凑**：修改密码、统计与日志保留两卡内的输入项改为一行并排；密码框补充灰色占位提示

### 1.3.13-12

- **界面布局可切换**：基本设置新增「界面布局」，默认居中 1200，可切换为自动适应铺满可用宽度
- **设置页排版优化**：表单项改为两栏对齐，界面布局放到最后
- **视觉细节**：过滤统计表格线改用主题绿、卡片底色恢复浅绿；顶栏按钮与图标缩小，布局切换图标改为左右双箭头

### 1.3.13-11

- **下拉框更贴合主题**：设置页、过滤规则页等处改为自定义下拉弹层，选中项使用主题色，不再出现系统蓝色高亮
- **修复登录过期误报**：登录令牌自动刷新；普通接口错误不再误报过期，后台任务轮询失败只提示一次
- **新增文档**：补充《DNS 分流与代理组网方案》，说明本插件与 Clash / PassWall / SmartDNS 的搭配方式

### 1.3.13-10

- **品牌标识**：插件面板顶栏改用新的绿底盾牌 Logo
- **概览排版**：统一概览页卡片间距为 10px；设置页两栏间距 12px，并移除两栏之间的竖分隔线
- **Android App 0.1.22**：底部导航胶囊改为悬浮磨砂半透明（半透明底 + 渐变高光 + 描边），页面内容不再被胶囊截断，可从胶囊下方穿过；支持左右滑动切换导航页，点击胶囊平滑滚动到对应页

### 1.3.13-9

- **界面优化**：导航改为胶囊标签，顶栏加入定位说明与主题图标按钮；过滤规则页按功能拆成「订阅 / 规则列表」与「自定义规则」两张卡片
- **过滤规则**：订阅列表与「添加订阅」之间加分隔线并收紧间距，新增规则订阅项目入口；移除「下载源」中的自建备用选项
- **页脚改版**：「过滤效果测试」改为玻璃质感按钮，右侧改为项目官网与 GitHub 图标入口
- **状态更实时**：顶栏状态胶囊显示当前动作（接管 DNS / 重启 / 关闭 / 应用配置等）

### 1.3.13-8

- **修复 25.12 系统安装**：适配 apk 包格式，提供 `.apk` 安装包，OpenWrt / iStoreOS 25.12+ 可正常安装与升级
- **概览显示 Clash DNS 转发状态**：「当前链路」按 Clash 的「DNS 转发」实际状态显示，区分经 Clash DNS（fake-IP、分流）与走 WAN / ISP DNS
- **使用指南补充**：Clash「DNS 转发」的链路说明，以及 Clash 停止后解析失败的排查方法
- **离线 .run 覆盖全版本**：内含 ipk 与 apk 安装包，安装时自动识别 opkg / apk 系统，22.03 及更早 / 23.05 / 24.10 / 25.12+（含 iStoreOS）均可一键安装

### 1.3.13-7

- **统计更实时**：概览过滤统计刷新周期由 10 秒缩短到 2 秒，切回页面立即刷新，数值与 AdGuard Home 面板基本一致
- **修复自检无弹窗**：静态资源版本号改用安装后文件的修改时间，升级后浏览器自动加载新脚本，不再因缓存导致点击「开始检测」没有反应
- **升级提示**：如页面仍显示旧界面，按 Ctrl+F5 强制刷新一次

### 1.3.13-6

- **适配手机 App 控制**：配置、规则、日志、内核与插件更新接口与 Android 版「AGHTools 管理器」对齐
- **保存设置保留面板地址**；PassWall 上游端口检查加入概览提示；修正主题监听与页面初始化顺序
- **Android App**：同步发布 0.1.12，新增手机端本地过滤

### 1.3.13-5

- **页签记忆**：刷新页面后停留在当前页签，不再跳回概览
- **自检弹窗**：DNS 自检结果改为弹窗显示
- **修复**：「自定义上游」输入框与提示挤压；移除无引用的旧逻辑

更早版本见 [版本记录](https://github.com/Ozero-top/luci-app-adguardhome-lite/wiki/版本记录) 与 [Releases](../../releases)。

---

> **搭配浏览器扩展效果更佳**
>
> 路由器端只能按域名拦截，页面内广告位与追踪脚本需要浏览器端过滤。建议叠加 AdGuard 浏览器扩展或 uBlock Origin：
> [官方下载页](https://adguard.com/zh_cn/adguard-browser-extension/overview.html) · [Chrome 商店](https://chromewebstore.google.com/detail/adguard-adblocker/bgnkhhnnamicmpeenaelnjfhikgbkllg)。只装扩展，手机、电视过滤不到；只装路由器端，页面里仍会剩广告。

---

## 反馈与贡献

- 问题反馈：[GitHub Issues](https://github.com/Ozero-top/luci-app-adguardhome-lite/issues)
- 欢迎提交 Pull Request 改进插件或文档；如果这个项目帮到了你，欢迎点一个 Star

---

## 安全建议

- 不要将 `13800` 面板端口映射到公网；默认密码仅供首次登录，请及时修改。
- 「接管 53 端口」会调整系统 DNSMasq，若同时运行 Pi-hole、旧版 AdGuard Home 或自建 DNS，请先确认端口不冲突。
- 高级配置会直接修改 `/etc/AdGuardHome.yaml`，修改前请备份。

---

## 许可证

[GPL-3.0-or-later](https://www.gnu.org/licenses/gpl-3.0.html)

## 声明

本项目为社区开源插件，与 AdGuard 官方无关；AdGuard Home 内核版权归其作者所有。请遵守当地法律法规与网络服务条款。
