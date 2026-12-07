# AdGuard Home 管理中心 · 与 Clash / PassWall / SmartDNS 组网方案

> 适用版本：luci-app-adguardhome-lite
> 范围：只讨论外部组件如何配合本插件，**不涉及给插件新增分流功能**
> 覆盖场景：
> - 项目 + Clash + SmartDNS
> - 项目 + PassWall + SmartDNS

---

## 一、设计原则

三件套里职责必须清晰，否则一定会互相抢 53 端口：

| 角色 | 负责 | 不该做 |
|---|---|---|
| AdGuard Home（本项目） | 监听 53、过滤、统计、缓存 | 不做国内外分流（交给 SmartDNS） |
| SmartDNS | 域名分流 + 国内优选 + 并发查询 | 不碰 53、不做流量代理 |
| Clash / PassWall | 国外解析 + 流量代理 | 不劫持 53、不改 DNSMasq 上游 |

**全链路只有一个进程监听 53（AdGuard Home）——这是判断配置有没有配错的唯一判据。**

检查命令：

```sh
netstat -lntp | grep -E ':(53|1745|6053|7874)\b'
```

本项目不需要改代码，用现有的「接管 53 + 自定义上游」就能接入。SmartDNS 负责分流的域名清单由 SmartDNS 自己维护，本项目不参与。

---

## 二、组合一：项目 + Clash + SmartDNS

```
客户端 → AGH:53（过滤/统计）
          → SmartDNS:6053（域名分流）
               ├─ 国内组 → 223.5.5.5 / 119.29.29.29
               └─ 国外组 → Clash DNS:7874（Fake-IP）
                             → Clash 代理 → 真实 DoH
DNSMasq:1745 只做 DHCP + 内网 PTR
```

### 端口分配

| 组件 | 端口 | 说明 |
|---|---|---|
| AGH | 53 / 13800 | LAN 入口 |
| SmartDNS | 6053 | bind 含 127.0.0.1 |
| Clash DNS | 7874 | 只监听本机 |
| DNSMasq | 1745 | 仅供 AGH 查内网 PTR |

### 配置步骤

1. SmartDNS 端口设 `6053`，bind 包含 `127.0.0.1`。
2. 关闭 SmartDNS 的「重定向 53 / 接管 DNS / DNSMasq 集成」——53 必须让给 AGH。
3. SmartDNS 分组：
   - 国内组：运营商 DNS，或 `223.5.5.5`、`119.29.29.29`
   - 国外组：`127.0.0.1:7874`（Clash DNS），并标记为独立分组
4. OpenClash 关闭「DNS 劫持」「接管 dnsmasq」，只保留 7874 监听；模式建议 **TUN / Fake-IP**，流量由域名映射接管，不依赖 dnsmasq 的 ipset。
5. 本项目面板：接管方式保持「接管 53」，上游来源选「自定义上游」= `127.0.0.1:6053`。
6. PTR 保持指向 `127.0.0.1:1745`（插件自动处理）。

### 关键风险

- **解析环**：Clash 自身上游只能用 DoH/DoT（经代理），绝不能写 `127.0.0.1:53` 或 `:6053`。
- **Fake-IP 缓存**：AGH 在 Clash 前面，会缓存 SmartDNS 返回的假 IP（`198.18.x.x`）。Clash 重启后 fake-ip 池变化，AGH 旧缓存会指向失效映射。建议把 AGH 缓存 TTL 上限压到 300 秒以内，或关闭 AGH 缓存、只留 SmartDNS 缓存。
- **检测方式**：`nslookup baidu.com 127.0.0.1` 应走国内组；`nslookup google.com 127.0.0.1` 应返回 `198.18.x.x` 假 IP。

---

## 三、组合二：项目 + PassWall + SmartDNS

```
客户端 → AGH:53（过滤/统计）
          → SmartDNS:6053（域名分流）
               ├─ 国内组 → 223.5.5.5 / 119.29.29.29
               └─ 国外组 → PassWall DNS:114xx
                             → dns2socks / 代理 → 真实 DNS
DNSMasq:1745 只做 DHCP + 内网 PTR
```

### 端口分配

| 组件 | 端口 | 说明 |
|---|---|---|
| AGH | 53 / 13800 | LAN 入口 |
| SmartDNS | 6053 | bind 含 127.0.0.1 |
| PassWall DNS | 11400~11499 段 | 实际值从 UCI/运行时读 |
| DNSMasq | 1745 | 仅供 PTR |

### 配置步骤

1. SmartDNS 端口设 `6053`，bind 包含 `127.0.0.1`；关闭其「重定向 53」。
2. PassWall 关闭「DNS 劫持」，不接管 53；DNS 模式选「通过代理 DNS」或自定义，保证国外域名经代理解析。
3. SmartDNS 国内组填运营商或公共 DNS；国外组填 PassWall 的 DNS 端口。
4. 本项目面板：接管方式保持「接管 53」，上游来源选「自定义上游」= `127.0.0.1:6053`。
5. PTR 保持指向 `127.0.0.1:1745`。

### 关键风险

- **单向链路**：PW 的 DNS 上游不能再回指 `6053` 或 `53`，否则形成解析环。
- **重复分流**：PassWall 自带的 chinadns-ng 也做国内外分流，与 SmartDNS 重复。两种处理：
  - 省事：只让 SmartDNS 做分流，PW 只收到国外域名，chinadns 的“国内判断”基本不会命中，无害；
  - 彻底：关掉 PW 内置分流，PW 只保留「通过代理 DNS + 流量代理」。
- **流量捕获**：建议用「绕过中国大陆 IP」或 chnroute 模式，不要依赖 dnsmasq 的 ipset 登记（DNS 已经绕开了 dnsmasq）。
- **检测方式**：`nslookup google.com 127.0.0.1` 应能解析，且 PW 日志里能看到对应的代理连接。

---

## 四、两种组合对比

| 维度 | Clash + SmartDNS | PassWall + SmartDNS |
|---|---|---|
| 分流归属 | SmartDNS 分域名，Clash 只扛国外 | SmartDNS 分域名，PW 只扛国外 |
| 国外解析形态 | Fake-IP 为主，域名路由最稳 | 真实 IP + chnroute/ipset |
| 缓存冲突 | 假 IP 需限制 AGH TTL | 真实 IP，冲突小 |
| 重复分流 | 无（Clash 规则仍会跑一遍） | PW 的 chinadns 会重复判断 |
| 调试难度 | 中（fake-ip 映射要理清） | 中偏高（PW 的 nftset 登记） |
| 推荐流量模式 | TUN / Fake-IP | 绕过大陆 IP |

Clash 和 PassWall **不能同时启用**，两者都会抢流量捕获和 DNS 入口。

---

## 五、端口速查

| 组件 | 推荐端口 | 是否对 LAN 暴露 |
|---|---|---|
| AGH | 53（DNS）/ 13800（面板） | 是 / 按需 |
| DNSMasq | 1745 | 否 |
| SmartDNS | 6053 | 否（仅本机） |
| Clash DNS | 7874 | 否（仅本机） |
| PassWall DNS | 11400~11499 | 否（仅本机） |

---

## 六、常见故障速查

| 现象 | 可能原因 | 排查 |
|---|---|---|
| 网页打不开、几秒后恢复 | 上游形成环 | 检查 SmartDNS/Clash/PW 上游是否写了 `127.0.0.1:53` |
| 时通时不通、DNSMasq 反复重启 | 53 被两个进程抢 | `netstat -lntp` 看 53 的持有者 |
| 国内网站变慢 | 国内域名走了代理 DNS | 检查 SmartDNS 国内组与分流规则是否命中 |
| 国外网站无法解析 | 国外组不可达 / 代理未启动 | 逐层测：`nslookup google.com 127.0.0.1:6053` → `127.0.0.1:7874`（或 PW 端口） |
| 改了规则不生效 | 双层缓存 | 清 AGH 缓存 + 重启 SmartDNS，核对 TTL |
| 客户端统计全是 127.0.0.1 | AGH 被放到了链路末端 | 必须 AGH 在 53 前端 |

---

## 七、选型建议

| 场景 | 推荐组合 |
|---|---|
| 追求省心、规则简单 | Clash + SmartDNS，Clash 用 TUN + Fake-IP，SmartDNS 管国内优选，AGH 管过滤 |
| 已重度使用 PassWall（规则细、节点多） | PassWall + SmartDNS，PW 用「绕过大陆 IP」，SmartDNS 只管国内 |

原则：**能用一层解决就不要叠三层。** SmartDNS 只有在需要「国内多上游优选、并发查询、DoH 加密」时才值得引入；否则 AGH 自己的上游 + Clash/PW 已经够用。
