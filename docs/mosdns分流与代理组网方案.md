# AdGuard Home 管理中心 · 与 Clash / PassWall / mosdns 组网方案

> 适用版本：luci-app-adguardhome-lite
> 范围：只讨论外部组件如何配合本插件，**不涉及给插件新增分流功能**

覆盖场景：项目 + Clash + mosdns、项目 + PassWall + mosdns。

这是 [DNS分流与代理组网方案](DNS分流与代理组网方案.html) 的 mosdns 版本：把链路里的 SmartDNS 换成 mosdns，角色分工不变。**SmartDNS 与 mosdns 二选一**，不要同时启用；本文让 mosdns 监听 6053，与 SmartDNS 方案保持同一个上游地址，切换时 AGH 上游无需改动。

配置按 **mosdns v5** 编写。先执行 `mosdns version` 确认版本；v4 的配置语法不同，不能照搬下面的 YAML。

---

## 一、设计原则

| 角色 | 负责 | 不该做 |
|---|---|---|
| AdGuard Home（本项目） | 监听 53、过滤、统计、缓存 | 不做国内外分流（交给 mosdns） |
| mosdns | 按域名分流、选择上游、缓存国内结果、转发内网域名 | 不监听 53、不做流量代理 |
| Clash / PassWall | 国外解析 + 流量代理 | 不劫持 53、不改 DNSMasq 上游 |

**全链路只有一个进程监听 53（AdGuard Home）——这是判断配置有没有配错的唯一判据。**

```sh
netstat -lntp | grep -E ':(53|1745|6053|7874)\b'
```

> 提示：mosdns 只监听 `127.0.0.1:6053`，AGH 上游填 `127.0.0.1:6053`，DNSMasq 留在 1745 只做 DHCP 与内网解析；Clash DNS（7874）或 PassWall DNS（114xx / 2001+）只给 mosdns 使用。

不同固件里 mosdns 的服务名与配置路径可能不同：用 `ps w | grep mosdns` 看实际启动参数里的 `-c` 路径，再决定改哪个文件（常见为 `/etc/mosdns/config.yaml`）。如果装了 `luci-app-mosdns`，把配置模式切到「自定义配置文件」，避免面板保存时覆盖手写配置；同时关闭 mosdns 自带的「DNS 劫持 / 接管 53」类选项。

---

## 二、组合一：项目 + Clash + mosdns

```
客户端 → AGH:53（过滤/统计）
          → mosdns:6053（域名分流）
               ├─ 国内域名 → 223.5.5.5 / 119.29.29.29（直连）
               └─ 国外域名 → Clash DNS:7874（Fake-IP）
                             → Clash 代理 → 真实 DoH
DNSMasq:1745 只做 DHCP + 内网解析
```

### 端口分配

| 组件 | 端口 | 说明 |
|---|---|---|
| AGH | 53 / 13800 | LAN 入口 |
| mosdns | 6053 | 仅监听 127.0.0.1 |
| Clash DNS | 7874 | 仅监听本机，Fake-IP |
| DNSMasq | 1745 | 仅供内网解析与 PTR |

### 配置步骤

1. 停用旧的 SmartDNS（如果装了）：先 `/etc/init.d/smartdns stop`，再 `/etc/init.d/smartdns disable`，确认 6053 没有被占用；安装 mosdns v5。
2. 准备国内域名规则文件 `/etc/mosdns/rule/geosite_cn.txt`（纯文本，一行一条，如 `domain:baidu.com`；可由 v2fly geosite 的 `cn` 列表转换，或使用 `luci-app-mosdns` 下载的规则文本）。
3. 把下面的配置写入 mosdns 实际使用的配置文件（常见 `/etc/mosdns/config.yaml`）。
4. 启动并设为开机自启：先 `/etc/init.d/mosdns enable`，再 `/etc/init.d/mosdns restart`，然后用 `netstat -lntp | grep 6053` 确认 `127.0.0.1:6053` 正在监听。
5. OpenClash：关闭「DNS 劫持」「接管 dnsmasq」；只保留 Clash DNS 的 7874 监听；流量模式建议 **TUN / Fake-IP**。Clash 自己的 `nameserver` 用经代理的 DoH/DoT，绝不能写 `127.0.0.1:53` 或 `127.0.0.1:6053`。
6. 本项目面板：DNS 接管方式保持「接管 53 端口」，上游来源选「自定义」，自定义上游列表填 `127.0.0.1:6053`（一行一个），保存并等 AGH 重启完成。
7. 内网 PTR 与 `xxx.lan` 由 mosdns 转给 `127.0.0.1:1745`；AGH 这一侧不需要再写上 1745。

### mosdns 配置（v5，Clash 版）

```yaml
log:
  level: info

include: []

plugins:
  # 内网域名：.lan / .local 等
  - tag: "local_domain"
    type: "domain_set"
    args:
      exps:
        - "lan"
        - "local"

  # 国内域名规则（文本文件，一行一条，可写 domain:/full:/keyword:）
  - tag: "geosite_cn"
    type: "domain_set"
    args:
      files:
        - "/etc/mosdns/rule/geosite_cn.txt"

  # 内网域名与 PTR 交给本机 DNSMasq（1745）
  - tag: "forward_dnsmasq"
    type: "forward"
    args:
      upstreams:
        - addr: "127.0.0.1:1745"

  # 国内上游：并发查询两个国内公共 DNS，取最先返回的
  - tag: "forward_local"
    type: "forward"
    args:
      concurrent: 2
      upstreams:
        - addr: "223.5.5.5"
        - addr: "119.29.29.29"

  # 国外上游：Clash DNS（Fake-IP）
  - tag: "forward_clash"
    type: "forward"
    args:
      upstreams:
        - addr: "127.0.0.1:7874"

  - tag: "dnsmasq_sequence"
    type: "sequence"
    args:
      - exec: "$forward_dnsmasq"

  # 国内域名：带缓存
  - tag: "local_sequence"
    type: "sequence"
    args:
      - exec: "cache 8192"
      - matches:
          - "!has_resp"
        exec: "$forward_local"

  # 国外域名：交给 Clash，TTL 压到 1 秒，避免假 IP 被长缓存
  - tag: "clash_sequence"
    type: "sequence"
    args:
      - exec: "$forward_clash"
      - exec: "ttl 1"

  - tag: "main_sequence"
    type: "sequence"
    args:
      - matches: "qtype 12"
        exec: "jump dnsmasq_sequence"
      - matches: "has_resp"
        exec: "accept"
      - matches: "qname $local_domain"
        exec: "jump dnsmasq_sequence"
      - matches: "has_resp"
        exec: "accept"
      - matches: "qname $geosite_cn"
        exec: "jump local_sequence"
      - matches: "has_resp"
        exec: "accept"
      - exec: "jump clash_sequence"

  - tag: "udp_server"
    type: "udp_server"
    args:
      entry: "main_sequence"
      listen: "127.0.0.1:6053"

  - tag: "tcp_server"
    type: "tcp_server"
    args:
      entry: "main_sequence"
      listen: "127.0.0.1:6053"
```

> 注意：`sequence` 里引用的插件 tag 必须写在使用之前，否则 mosdns 启动会报找不到插件；上面配置的先后顺序不要打乱。

> 提示：mosdns 启动失败时先看 `logread -e mosdns`，日志通常会直接给出出错的插件与字段名。

### 验证

```sh
# 直连 mosdns：国内应返回真实 IP，国外应返回 198.18.x.x（Fake-IP）
nslookup -port=6053 baidu.com 127.0.0.1
nslookup -port=6053 google.com 127.0.0.1

# 经过 AGH：结果应与上面一致
nslookup baidu.com 127.0.0.1
nslookup google.com 127.0.0.1

# 直连 Clash DNS：也应返回 198.18.x.x
nslookup -port=7874 google.com 127.0.0.1
```

如果路由器装了 `dig`，可用 `dig @127.0.0.1 -p 6053 google.com` 代替 `nslookup`。

### 关键风险

- **解析环**：Clash 上游只能用经代理的 DoH/DoT，绝不能写 `127.0.0.1:53` 或 `127.0.0.1:6053`；mosdns 的 `clash_sequence` 也不能再指回 53 / 6053。
- **Fake-IP 缓存**：链路上有 AGH 与 mosdns 两层缓存。本配置已让 Clash 分支不经过 mosdns 缓存，并把 TTL 压到 1 秒；AGH 侧仍建议关闭「乐观缓存」，并把「最大 TTL」限制在 300 秒以内，避免 Clash 重启后旧假 IP 继续生效。
- **规则文件缺失**：`geosite_cn.txt` 不存在或路径写错，mosdns 会起不来；文件为空则所有域名都走 Clash 分支（表现为国内网站也绕代理）。
- **内网域名解析**：AGH 用「自定义上游」会绕过 DNSMasq，本文通过 mosdns 把 `.lan` / `.local` 与 PTR 送回 1745；不要删掉 `dnsmasq_sequence` 相关分支。
- **Clash 未启动**：国外域名会直接解析失败；保持 Clash 随系统启动，或临时把 AGH 上游切回自动 / 1745 恢复直连。
- **IPv6**：AAAA 与 A 走同一条分流；Clash Fake-IP 需要开启 IPv6 假地址支持，或关闭局域网 IPv6 解析，避免 AAAA 超时拖慢。
- **不要同时开 SmartDNS / mosdns**：功能重叠、各自缓存，且本文与 SmartDNS 方案都使用 6053，同时启用会端口冲突。

---

## 三、组合二：项目 + PassWall + mosdns

```
客户端 → AGH:53（过滤/统计）
          → mosdns:6053（域名分流）
               ├─ 国内域名 → 223.5.5.5 / 119.29.29.29（直连）
               └─ 国外域名 → PassWall DNS:192.168.100.254:114xx
                             → dns2socks / 代理 → 真实 DNS
DNSMasq:1745 只做 DHCP + 内网解析
```

### 端口分配

| 组件 | 端口 | 说明 |
|---|---|---|
| AGH | 53 / 13800 | LAN 入口 |
| mosdns | 6053 | 仅监听 127.0.0.1 |
| PassWall DNS | 1.x 从 11400 起；PassWall2 从 2001 起 | 实际值从运行时读，通常监听 LAN 地址 |
| DNSMasq | 1745 | 仅供内网解析与 PTR |

### 配置步骤

1. mosdns 的安装与 6053 监听同组合一；先停用 SmartDNS，确保 6053 空闲。
2. 查 PassWall 实际的 DNS 端口与监听地址：

```sh
# PassWall 1.x
cat /tmp/etc/passwall/var | grep -i dns_port
# PassWall2
cat /tmp/etc/passwall2/var | grep -i dns_port
# 或直接看监听
netstat -lntp | grep -E ':(114[0-9]{2}|20[0-9]{2})\b'
```

3. PassWall：关闭「DNS 劫持」，不要接管 53；DNS 模式选走代理的解析方式（如 dns2socks / 代理 DoH），保证国外域名经代理解析；流量模式建议「绕过中国大陆 IP」。
4. 把 mosdns 配置里的国外分支改成 PassWall 的地址：**必须用局域网 IP**（如 `192.168.100.254:11400`），不要写 `127.0.0.1:114xx`。PassWall 自带的 dnsmasq 开了 `local-service`，来自 127.0.0.1 的查询会被拒绝，表现为「缓存能解析、新域名全部失败」。
5. 本项目面板：DNS 接管方式「接管 53 端口」，上游来源「自定义」= `127.0.0.1:6053`。
6. 内网域名 / PTR 仍由 mosdns 转 `127.0.0.1:1745`。

### mosdns 配置改动（PassWall 版）

把组合一配置中的 `forward_clash` 插件和 `clash_sequence` 换成下面这段，并把 `main_sequence` 最后一条的 `jump clash_sequence` 改成 `jump passwall_sequence`，其余不变：

```yaml
  # 国外上游：交给 PassWall 自己的 DNS
  # 地址必须是 <路由器 LAN IP>:<PassWall DNS 端口>，不要用 127.0.0.1
  - tag: "forward_pw"
    type: "forward"
    args:
      upstreams:
        - addr: "192.168.100.254:11400"

  - tag: "passwall_sequence"
    type: "sequence"
    args:
      - exec: "$forward_pw"
```

> 注意：PassWall 的 DNS 端口是动态分配的，重启 PassWall、切换 DNS 方案或增删 ACL 后都可能变化。mosdns 是手写配置，不会自动跟随；端口变化后必须同步修改上面的地址并重启 mosdns，否则国外域名全部超时。这是本方案比「AGH 直接用 PassWall DNS」多出来的维护点。

### 验证

```sh
# 直连 mosdns：国内真实 IP，国外应为 PassWall 解析出的真实 IP
nslookup -port=6053 baidu.com 127.0.0.1
nslookup -port=6053 google.com 127.0.0.1

# 经过 AGH：结果应与上面一致
nslookup baidu.com 127.0.0.1
nslookup google.com 127.0.0.1

# 直连 PassWall DNS（端口按实际替换）
nslookup -port=11400 google.com 192.168.100.254
```

PassWall 组合下 `google.com` 返回真实 IP，不是 `198.18.x.x`；同时在 PassWall 日志里应能看到对应的代理连接。

### 关键风险

- **解析环**：PassWall 的 DNS 上游不能再回指 `6053` 或 `53`；mosdns 的国外分支也不要写 `127.0.0.1:53`。
- **端口漂移**：见上；重启或改 PassWall 配置后要核对端口，必要时同步 mosdns 配置并重启。
- **重复分流**：PassWall 自带的 chinadns-ng 也做国内外分流。省事做法是只让 mosdns 分流（PW 基本只收到国外域名，chinadns 的国内判断不会命中，无害）；彻底做法是关掉 PW 内置分流，只保留「代理 DNS + 流量代理」。
- **流量捕获**：用「绕过中国大陆 IP」或 chnroute，不要依赖 dnsmasq 的 ipset / nftset 登记——客户端 DNS 已被 AGH 接走，DNSMasq 看不到查询，登记表不会更新。
- **双层缓存**：AGH 与 mosdns 都有缓存；PassWall 返回真实 IP，冲突较小，但改规则或换节点后仍可能看到旧结果，清 AGH 缓存并重启 mosdns 即可。
- **不要同时开 Clash 和 PassWall**：两者都会抢流量捕获和 DNS 入口。

---

## 四、两种组合对比

| 维度 | Clash + mosdns | PassWall + mosdns |
|---|---|---|
| 分流归属 | mosdns 分域名，Clash 只扛国外 | mosdns 分域名，PW 只扛国外 |
| 国外解析形态 | Fake-IP 为主 | 真实 IP |
| mosdns 国外上游 | `127.0.0.1:7874`（固定） | `LAN IP:114xx / 2001+`（动态） |
| 缓存冲突 | Fake-IP 需限制 TTL | 真实 IP，冲突小 |
| 重复分流 | 无（Clash 规则仍会跑一遍） | PW 的 chinadns 会重复判断 |
| 端口稳定性 | 固定 7874 | 重启 / 改 ACL 后可能漂移 |
| 推荐流量模式 | TUN / Fake-IP | 绕过大陆 IP |

---

## 五、端口速查

| 组件 | 推荐端口 | 是否对 LAN 暴露 |
|---|---|---|
| AGH | 53（DNS）/ 13800（面板） | 是 / 按需 |
| DNSMasq | 1745 | 否（仅本机） |
| mosdns | 6053 | 否（仅 127.0.0.1） |
| Clash DNS | 7874 | 否（仅本机） |
| PassWall DNS | 11400+ / 2001+ | 仅 mosdns 使用 |
| SmartDNS | 6053 | 与 mosdns 二选一 |

---

## 六、常见故障速查

| 现象 | 可能原因 | 排查 |
|---|---|---|
| 网页打不开 / 解析超时 | 上游形成解析环，或 mosdns 未启动 | 按 53 → 6053 → 7874 / 114xx 逐层测，核对上游没有互指 |
| 国内网站变慢或走了代理 | `geosite_cn` 没命中，或规则文件缺失 / 为空 | 看 mosdns 日志；检查 `/etc/mosdns/rule/geosite_cn.txt` 是否存在且有内容 |
| 国外域名无法解析 | Clash / PW 未启动，或 PW 端口变化 | `nslookup -port=6053 google.com 127.0.0.1`；再直连 7874 或 PW 实际端口 |
| 旧域名能解析，新域名全失败（PassWall） | mosdns 上游写了 `127.0.0.1`，被 PW 的 dnsmasq `local-service` 拒绝 | 改成 `LAN IP:端口` |
| 改了分流 / 规则不生效 | AGH + mosdns 双层缓存，或 Clash 旧 Fake-IP 映射 | 清 AGH 缓存、重启 mosdns，必要时重启 Clash |
| `.lan` / 内网域名打不开 | mosdns 没把内网域名 / PTR 转给 1745 | 检查 `dnsmasq_sequence` 和 `127.0.0.1:1745` 是否在监听 |
| mosdns 起不来 | 配置语法、插件顺序或规则文件路径错误 | 看 `logread -e mosdns`，核对 tag 顺序与文件是否存在 |
| 53 被多个进程抢 | SmartDNS / Clash / PW 劫持没关 | 用 `netstat -lntp` 看 53 的持有者 |

---

## 七、选型建议

| 场景 | 建议 |
|---|---|
| 已经在用 OpenClash（TUN / Fake-IP） | 优先 Clash + mosdns：7874 固定不漂移，mosdns 只负责把国内域名直连、国外交给 Clash |
| 已经在用 PassWall | 优先 PassWall + mosdns：接受 PW DNS 端口漂移，改 PW 配置后同步 mosdns |
| 只想「国内直连、国外代理、AGH 过滤统计」 | AGH 上游直接用 Clash / PW 的 DNS（插件自动模式）就够，不必额外叠 mosdns |
| 需要 geosite 级分流、缓存 / TTL 精细控制、hosts 或回退上游 | 用 mosdns；规则生态更灵活，但需要手写 YAML |
| 想要直观配置、多上游并发与测速 | 用 SmartDNS（见另一篇教程）；配置更直观，但规则与缓存控制不如 mosdns 灵活 |

**结论**：能用一层解决就不要叠三层。mosdns 与 SmartDNS 只选一个；无论选哪种，53 只留给 AGH。
