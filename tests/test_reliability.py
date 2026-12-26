#!/usr/bin/env python3
"""可靠性不变量：看护回退、更新锁、完整性校验、持久化状态、卸载恢复。"""

import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src" / "luci-app-adguardhome-lite"
INIT = (SRC / "root" / "etc" / "init.d" / "adguardhome_lite").read_text(encoding="utf-8")
WATCHDOG = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "watchdog.sh").read_text(encoding="utf-8")
UPDATE = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "update_core.sh").read_text(encoding="utf-8")
COMMON = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "common.sh").read_text(encoding="utf-8")
APPLY = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "apply_settings.sh").read_text(encoding="utf-8")
DNS_MODE = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "dns_mode.sh").read_text(encoding="utf-8")
KEEP = (SRC / "root" / "lib" / "upgrade" / "keep.d" / "luci-app-adguardhome-lite").read_text(encoding="utf-8")
RULES = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "rules.lua").read_text(encoding="utf-8")
PRESET = (SRC / "luasrc" / "model" / "adguardhome_lite" / "preset.lua").read_text(encoding="utf-8")
CHECK = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "check_core_update.sh").read_text(encoding="utf-8")
VERSIONS = (SRC / "luasrc" / "model" / "adguardhome_lite" / "versions.lua").read_text(encoding="utf-8")
SETTINGS = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "settings.lua").read_text(encoding="utf-8")
DASHBOARD = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "dashboard.lua").read_text(encoding="utf-8")
CORE = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "core.lua").read_text(encoding="utf-8")
SET_PASSWORD = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "set_password.sh").read_text(encoding="utf-8")
BACKUP = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "backup.lua").read_text(encoding="utf-8")
YAML_EDIT = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "yaml_edit.lua").read_text(encoding="utf-8")
BOOTSTRAP = (SRC / "root" / "usr" / "share" / "adguardhome-lite" / "bootstrap.sh").read_text(encoding="utf-8")
ENV = (SRC / "luasrc" / "model" / "adguardhome_lite" / "env.lua").read_text(encoding="utf-8")
PANEL_JS = "\n".join(p.read_text(encoding="utf-8") for p in (SRC / "panel").glob("*.js"))
PANEL_CSS = "\n".join(p.read_text(encoding="utf-8") for p in (SRC / "panel" / "css").glob("*.css"))


class ReliabilityTest(unittest.TestCase):
    def test_watchdog_is_procd_managed(self):
        # 看护必须由 procd 作为独立实例运行：后台子进程会继承 rc.common 的锁 fd
        self.assertIn("procd_open_instance \"watchdog\"", INIT)
        self.assertIn("watchdog.sh", INIT)
        self.assertNotIn("sleep 12", INIT, "应使用持续看护而不是一次性 12 秒检查")
        self.assertNotIn(") 1000>&-", INIT, "看护不应以 shell 后台子进程方式运行")

    def test_watchdog_reverts_without_recursion(self):
        self.assertIn("state_write last_fallback", WATCHDOG)
        self.assertIn("dns_mode.sh revert", WATCHDOG)
        self.assertIn("ubus call service delete", WATCHDOG)
        self.assertNotIn("/etc/init.d/adguardhome_lite stop", WATCHDOG)
        self.assertIn("-lt 30", WATCHDOG)

    def test_update_lock_uses_flock_with_safe_fallback(self):
        self.assertIn("flock -n", UPDATE)
        self.assertIn(".stale.", UPDATE, "目录锁回收必须先改名再删除")
        self.assertIn("mv \"$LOCK\" \"$stale\"", UPDATE, "回收前应先改名，避免删掉并发进程刚建的锁")

    def test_download_integrity_checks(self):
        self.assertIn("sha256", UPDATE)
        self.assertIn("AdGuardHome/AdGuardHome", UPDATE)
        self.assertIn("target_ver", UPDATE)
        # 官方 tar 包路径带 ./ 前缀，结构检查必须归一化后再匹配
        self.assertIn("sed 's#^\\./##'", UPDATE)

    def test_state_helpers_are_atomic(self):
        self.assertIn("state_write()", COMMON)
        self.assertIn("mv -f", COMMON)

    def test_apply_refuses_broken_config(self):
        self.assertIn("config_restore", APPLY)
        self.assertIn("state_write last_apply", APPLY)

    def test_state_survives_upgrade(self):
        self.assertIn("/etc/adguardhome_lite", KEEP.splitlines())

    def test_revert_restores_dnsmasq_to_53(self):
        # 曾经的实现会在 revert 时把 DNSMasq 跟着 Clash 劫持端口搬到 1745，
        # 实测「关 AGH 再关 Clash」后 53 无人监听、全屋断解析。
        # 现在只允许 restore_original 把端口放回接管前的值（通常 53）。
        self.assertNotIn("port_held_by_other", DNS_MODE)
        self.assertNotIn('set_dnsmasq_port "$_hj2"', DNS_MODE)
        # 恢复后的自检必须查询 DNSMasq 实际端口，而不是写死 53
        self.assertIn('-port="$_chk_port"', DNS_MODE)
        self.assertIn("restore_original", DNS_MODE)
        # 移除转发块后 Clash 的运行规则不会自更新，必须让它重建，
        # 否则残留「53 → 无服务端口」会让关掉 AGH 后直接断网。
        # 优先只删掉失效的劫持规则（不中断 DNS），删不掉才整只重启 Clash。
        self.assertIn("openclash_hijack_drop_stale", DNS_MODE)
        self.assertIn("openclash_hijack_drop_stale()", COMMON)
        self.assertIn("for _od_chain in dstnat nat_output", COMMON)
        self.assertIn('nft delete rule inet fw4 "$_od_chain" handle', COMMON)
        self.assertIn("openclash_rule_refresh", DNS_MODE)
        self.assertIn("openclash_rule_refresh()", COMMON)

    def test_local_dns_probe_detects_nat_output_hijack(self):
        # PassWall/Clash 的 nat_output 会把本机发往 127.0.0.1:53 的查询改道，
        # 此时 nslookup 探测的不是本机 DNS 服务，直接判定失败会误报断网。
        self.assertIn("local_dns_hijack_port()", COMMON)
        self.assertIn('oif \\"lo\\"', COMMON)
        self.assertIn("local_dns_hijack_port", DNS_MODE)
        self.assertIn("dns_local_probe_hijacked", DNS_MODE)
        # 劫持目标有服务时不应告警，只有目标无人监听才算真故障
        self.assertIn('port_listening "$_lo_hj"', DNS_MODE)
        # selftest 同样要识别劫持，否则面板自检恒为红
        selftest = (SRC / "luasrc" / "model" / "adguardhome_lite" / "selftest.lua").read_text(encoding="utf-8")
        self.assertIn("redirect to :", selftest)
        self.assertIn("PassWall/Clash 劫持", selftest)

    def test_selftest_distinguishes_warn_from_fail(self):
        # 自检要区分「提示」与「异常」：劫持目标端口有服务属预期行为，不应拉红整体结论；
        # 端口无人监听才是真故障。level 字段是三态，ok 只表示非 fail。
        selftest = (SRC / "luasrc" / "model" / "adguardhome_lite" / "selftest.lua").read_text(encoding="utf-8")
        self.assertIn('level = level', selftest)
        self.assertIn('hport_ok and "warn" or "fail"', selftest)
        self.assertIn('check.level == "fail"', selftest)
        # 前端必须按 level 渲染，否则 warn 会显示成「异常」
        panel = (SRC / "panel" / "06-stats-selftest.js").read_text(encoding="utf-8")
        self.assertIn("c.level || (c.ok ? 'ok' : 'fail')", panel)
        self.assertIn("'提示'", panel)

    def test_mode_switch_syncs_upstream(self):
        # init.d 的 restart 只跑 dns_mode.sh，不跑 apply_settings.sh；
        # 若不在此同步上游，从「PassWall 前置」切回「接管 53」后上游仍指向
        # PassWall 已失效的端口，全网查询 SERVFAIL（实测）。
        self.assertIn("sync_agh_upstream()", DNS_MODE)
        self.assertIn("\n    sync_agh_upstream\n", DNS_MODE)
        self.assertIn('takeover) _up="127.0.0.1:1745"', DNS_MODE)
        # 只改插件自己写入的上游，用户自定义的保持不动
        self.assertIn('upstream_source" = "custom" ] && return 0', DNS_MODE)
        self.assertIn('"$_is_auto" = "1" ] || return 0', DNS_MODE)
        # PassWall 被手动关闭后其 DNS 端口消失，看护必须跟随回退到 1745，
        # 不能因为 passwall_enabled=0 就直接返回。
        self.assertNotIn("passwall_enabled || return 0", WATCHDOG)
        self.assertIn("passwall_upstream_dns", WATCHDOG)
        # /etc/init.d/passwall stop 不会改 UCI 的 enabled，只看标志会继续指向
        # 已无人监听的 PassWall DNS 端口，必须按端口实际监听状态判断。
        self.assertIn('port_listening "$_pw_port"', COMMON)

    def test_upstream_follow_waits_for_stable_port(self):
        # PassWall 重启期间其 DNS 端口会短暂消失，若立刻回退再跟回，
        # 每轮都要结束 AdGuard Home，实测形成 procd crash loop 并误触发整体回退。
        self.assertIn("PSW_STABLE_SECONDS", WATCHDOG)
        self.assertIn("PSW_PENDING", WATCHDOG)
        self.assertIn("_now - PSW_PENDING_SINCE", WATCHDOG)
        # 进程未就绪时不得再次 kill，否则会加剧 crash loop
        self.assertIn("is_agh_running || return 0", WATCHDOG)

    def test_disabled_start_reverts_dangling_takeover(self):
        # 断电/升级中断/直接改 UCI 关闭后，DNSMasq 可能仍停在 1745 而 AGH 不再启动，
        # 53 无人监听会断网。禁用分支必须先检测 mode_applied 并恢复。
        disabled = INIT.split('当前设置为未启用')[1].split("fi")[0]
        self.assertIn("mode_applied", disabled)
        self.assertIn("dns_mode.sh revert", disabled)

    def test_revert_guarantees_dns_on_53(self):
        # 实测故障：DNSMasq 跟随 Clash 劫持端口 1745 后，Clash 退出、nft 残留规则被
        # fw4 reload 清掉，mode_applied 已是 none，53 从此无人监听，全屋断网。
        # 收尾必须按客户端路径探测 53，无应答且无有效劫持时把 DNSMasq 拉回。
        self.assertIn("ensure_dns_on_53()", DNS_MODE)
        self.assertIn("probe_dns_53()", DNS_MODE)
        self.assertIn("-port=53", DNS_MODE)
        # 判定依据是 53 的实际应答，而不是 DNSMasq 自己的端口
        self.assertIn("port_listening 53", DNS_MODE)
        # 劫持仍在且目标端口有服务时不能挪回 53，否则会把可用链路打断
        self.assertIn('port_listening "$_hj53"', DNS_MODE)
        # revert 收尾必须调用兜底；劫持规则可能被 Clash 晚删，再安排一次延迟复查
        self.assertIn("\n    ensure_dns_on_53\n", DNS_MODE)
        self.assertIn("schedule_dns53_recheck", DNS_MODE)
        # 本机 53 被 nat_output 劫持时不能拿探测结果当「53 正常」
        self.assertIn("local_dns_hijack_port 53", DNS_MODE)
        # revert 不能再跟随 Clash 劫持端口：restore_original 已把 DNSMasq 放回 53，
        # 跟随劫持会把 53 让空，Clash 一停就全屋断解析（实测复现）
        self.assertNotIn('set_dnsmasq_port "$_hj2"', DNS_MODE)
        self.assertNotIn("port_held_by_other", DNS_MODE)
        # 禁用启动时即使 mode_applied 已归位也要补齐 53
        disabled = INIT.split('当前设置为未启用')[1].split("fi")[0]
        self.assertIn("port_listening 53", disabled)

    def test_yaml_write_keeps_600(self):
        # 实测：awk 重定向的临时文件受 umask 影响是 644，直接 mv 会让
        # AdGuardHome.yaml 里的 bcrypt 哈希与 http_proxy 变成全局可读。
        self.assertIn("yaml_commit_tmp()", COMMON)
        self.assertIn('chmod 600 "$_ct_tmp"', COMMON)
        self.assertNotIn('> "$_file.tmp.$$" && mv -f', COMMON)
        self.assertEqual(COMMON.count("yaml_commit_tmp \"$_file\" \"$_file.tmp.$$\""), 5)
        self.assertIn('yaml_commit_tmp "$configpath" "$TMPFILE"', SET_PASSWORD)

    def test_backup_import_only_restores_whitelisted_options(self):
        # 导入的备份是外部文件：任意键写入 UCI 可覆盖 binpath、config 等
        # 内部不变量，后续 shell 拼接会直接使用这些值。
        self.assertNotIn("pairs(data.options)", BACKUP)
        self.assertIn("ipairs(OPTION_KEYS)", BACKUP)
        self.assertIn("option_value_ok", BACKUP)
        self.assertIn("options_skipped", BACKUP)

    def test_sensitive_reads_require_token(self):
        # yaml_get 返回含密码哈希的整份配置，与 backup_export 一样必须校验令牌
        self.assertIn("ctx.check_token()", YAML_EDIT)
        self.assertIn("check_token()", BACKUP)

    def test_old_config_gets_defaults(self):
        # 1.3.11 时期配置缺少的新字段必须全部有兜底，否则脚本读到空值会写坏 YAML
        for key, default in [
            ("webaddr", "0.0.0.0"),
            ("dns_mode", "takeover"),
            ("channel", "stable"),
            ("upstream_source", "auto"),
            ("dns_crypto", "off"),
            ("mode_applied", "none"),
        ]:
            self.assertIn('config_get %s "main" %s "%s"' % (key, key, default), COMMON)
        # 缓存四件套允许为空（表示沿用 YAML 现值），不能被兜底成非法数字
        for key in ("cache_enabled", "cache_size_mb", "cache_ttl_min", "cache_ttl_max", "cache_optimistic"):
            self.assertIn('config_get %s "main" %s ""' % (key, key), COMMON)
        # 老配置里的 dns_mode 取值不能落到 dnsport 分支之外
        self.assertIn('*) dnsport="5333"', COMMON)

    def test_dns_mode_actions_are_serialized(self):
        # apply 与 revert 同时改写 DNSMasq 端口 / DHCP option 6 / nft 规则 / mode_applied，
        # 并发时后完成的一方用旧快照覆盖，实测会留下「mode_applied=takeover 但 53 无监听」。
        self.assertIn("lock_action()", COMMON)
        self.assertIn("flock -n 8", COMMON)
        self.assertIn("AGH_LOCK_HELD", COMMON)
        # 子脚本继承环境变量后不再重复加锁，避免 apply -> init stop -> revert 自锁
        self.assertIn('"$AGH_LOCK_HELD" = "1"', COMMON)
        self.assertIn("dns_mode_busy", COMMON)
        # dns_mode.sh 的 apply/revert 必须取锁并透传返回码，否则 init.d 的失败判断永远为真
        self.assertIn('apply|revert)', DNS_MODE)
        self.assertIn("lock_action || exit 1", DNS_MODE)
        self.assertIn('exit "$_act_rc"', DNS_MODE)
        # 整段应用过程持锁，覆盖 stop/start 触发的嵌套 dns_mode.sh 调用
        self.assertIn("lock_action || exit 1", APPLY)

    def test_stop_skips_revert_while_reapplying(self):
        # 保存设置时 stop 之后立刻重新接管，此时 revert 会把 DNSMasq 抢回 53，
        # 与尚未退出的 AGH 抢端口，实测 dnsmasq 连崩 6 次。
        self.assertIn("AGH_APPLYING", INIT)
        stopped = INIT.split("service_stopped()")[1].split("fi")[0]
        self.assertIn("AGH_APPLYING", stopped)
        self.assertIn("跳过 DNSMasq 恢复", stopped)
        self.assertIn("AGH_APPLYING=1", APPLY)
        self.assertIn("unset AGH_APPLYING", APPLY)
        # 禁用分支跳过了 stop 的自动恢复，必须显式 revert，否则 53 无人监听
        tail = APPLY.split("服务已停止，并已取消开机自启")[0]
        self.assertIn("dns_mode.sh revert", tail.split("/etc/init.d/adguardhome_lite disable")[-1])

    def test_rule_trim_handles_empty_filters_and_proxy_fallback(self):
        # AGH 没有任何黑名单订阅时返回 "filters": null，不能当成读取失败
        self.assertIn('type(st) ~= "table"', RULES)
        self.assertNotIn("type(st.filters) ~= \"table\"", RULES)
        # 直连拿不到预置列表时按配置的反代重试
        self.assertIn("add_preset", RULES)
        self.assertIn("github_proxy", PRESET)
        self.assertIn("preset_path", RULES)

    def test_core_channels_are_selected_independently(self):
        # 正式版与预发布版各自保留标签列表，避免 1.0.0 把 1.0.0-b.2 盖掉
        self.assertIn("stable_tags=", CHECK)
        self.assertIn("beta_tags=", CHECK)
        self.assertIn("latest_tag(", VERSIONS)
        self.assertIn('latest = beta_tag ~= "" and beta_tag or stable', VERSIONS)
        # Atom 正文里有被转义的 changelog 链接，标签只能取合法字符
        self.assertIn("releases/tag/[A-Za-z0-9._-]*", CHECK)
        # 旧版本通道取上一条正式版本线，安装脚本按标签直连且不回退最新正式版
        self.assertIn("legacy_tag(", VERSIONS)
        self.assertIn("stable|beta|legacy", UPDATE)
        self.assertIn("legacy_github", UPDATE)
        self.assertIn('url_list="$stable_list"', UPDATE)
        self.assertIn("legacy = true", SETTINGS)
        # 旧版本内核读不了新 schema 配置时，改用兼容备份；没有备份则安全取消
        self.assertIn("cfg_from_backup", UPDATE)
        self.assertIn("旧版本内核无法解析当前配置", UPDATE)
        # 备份必须先于 --check-config：新版校验会原地迁移 schema，晚了就备份不到旧配置
        self.assertLess(UPDATE.index("更新前已备份配置"), UPDATE.index('"$newbin" --check-config'))
        # 概览提前提示配置风险；没有旧版本目标时拒绝启动安装
        self.assertIn("legacy_config_risk", DASHBOARD)
        self.assertIn("旧版本通道暂无可用目标版本", CORE)

    def test_backup_import_restores_disabled_filters(self):
        # AGH 新增订阅默认启用，导入导出备份时必须还原停用状态
        self.assertIn("if f.enabled == false then", BACKUP)
        self.assertIn("/control/filtering/set_url", BACKUP)

    def test_bootstrap_respects_preset_source(self):
        # 首次生成配置必须遵循 UCI 的 preset_source，而不是写死 jsDelivr
        self.assertIn('config_get preset_source "main" preset_source "auto"', COMMON)
        self.assertIn("resolve_preset_base", BOOTSTRAP)
        self.assertIn('_base="$preset_base_url"', BOOTSTRAP)
        self.assertNotIn('_base="https://cdn.jsdelivr.net/gh/Ozero-top/AdguardHome-Rrules@dist"', BOOTSTRAP)

    def test_interval_days_handles_minutes(self):
        self.assertIn('elseif unit == "m" then', ENV)

    def test_dead_openclash_branches_removed(self):
        # openclash 模式已下线：迁移/归一化与 OpenClash 检测函数保留，仅移除不可达分支
        self.assertNotIn("openclash)", APPLY)
        self.assertNotIn("openclash)", DNS_MODE)
        self.assertNotIn("'openclash'", PANEL_JS)
        self.assertIn("openclash_hijack_port", COMMON)
        self.assertIn("openclash_hijack_drop_stale", COMMON)

    def test_unused_css_classes_removed(self):
        for cls in (
            "agh-core-badge", "agh-pill-bad", "agh-stats-notice",
            "agh-progress-wrap", "agh-progress-head", "agh-form-grid-tight",
            "agh-details-body",
        ):
            self.assertNotIn("." + cls, PANEL_CSS)


    def test_logs_toggle_disables_querylog_and_runtime_log(self):
        # 日志总开关默认开启；关闭后同步关闭 querylog 与 log 两个区块
        cfg = (SRC / "root" / "etc" / "config" / "adguardhome_lite").read_text(encoding="utf-8")
        self.assertIn("option logs_enabled '1'", cfg)
        self.assertIn('config_get logs_enabled "main" logs_enabled "1"', COMMON)
        self.assertIn('if [ "${logs_enabled:-1}" = "0" ]; then', COMMON)
        # init.d 停止钩子未调用 load_conf，log_event 需直接回读 UCI 兜底
        self.assertIn('uci -q get "$CONF.main.logs_enabled"', COMMON)
        self.assertIn("apply_logs_conf", APPLY)
        self.assertIn("apply_logs_conf", BOOTSTRAP)
        self.assertIn('yaml_set_section_scalar "$_al_file" "querylog" "enabled" "$_al_bool"', COMMON)
        self.assertIn('yaml_set_section_scalar "$_al_file" "log" "enabled" "$_al_bool"', COMMON)
        # 必须按区块替换，不能误伤 statistics 等其它区块的同名 enabled
        self.assertIn("in_sec && /^[^[:space:]#]/ { in_sec = 0 }", COMMON)

    def test_logs_toggle_api_and_ui_contract(self):
        self.assertIn('logs_enabled = cfg("logs_enabled", "1") ~= "0"', SETTINGS)
        self.assertIn('uci:set(CONF, "main", "logs_enabled", logs_enabled)', SETTINGS)
        self.assertIn("if logs_enabled == nil then", SETTINGS)
        self.assertIn('logs_enabled = cfg("logs_enabled", "1") ~= "0"', DASHBOARD)
        logs_action = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "logs.lua").read_text(encoding="utf-8")
        self.assertIn('ctx.cfg("logs_enabled", "1") == "0"', logs_action)
        self.assertIn('ctx.cfg("logs_enabled", "1") == "0"', RULES)
        tab_settings = (SRC / "luasrc" / "view" / "adguardhome_lite" / "panel" / "tab-settings.htm").read_text(encoding="utf-8")
        self.assertIn('id="agh-set-logs-enabled"', tab_settings)
        self.assertIn("agh-cache-switch-row agh-span-full", tab_settings)
        self.assertIn("agh-logs-off", PANEL_CSS)
        self.assertIn(".agh-logs-off .agh-tab[data-tab='logs']", PANEL_CSS)
        panel_htm = (SRC / "luasrc" / "view" / "adguardhome_lite" / "panel.htm").read_text(encoding="utf-8")
        self.assertIn('logsEnabled: <%= _logs_disabled and "false" or "true" %>', panel_htm)
        self.assertIn('if (name === \'logs\' && state.logsEnabled === false) name = \'overview\';', PANEL_JS)
        self.assertIn("applyLogsEnabled(d.logs_enabled !== false)", PANEL_JS)
        self.assertIn("state.logsEnabled === false", PANEL_JS)

    def test_stats_auth_failure_is_reported_and_throttled(self):
        # AGH 用 YAML 哈希校验、插件用 UCI 明文；在 AGH 原生面板改过密码后会持续 401，
        # 必须明确提示密码不一致，并暂停轮询，避免触发 AGH 登录封禁与日志刷屏。
        runtime = (SRC / "luasrc" / "model" / "adguardhome_lite" / "runtime.lua").read_text(encoding="utf-8")
        self.assertIn('code == "401"', runtime)
        self.assertIn("auth_failed = true", runtime)
        self.assertIn("env.STATS_AUTH_FAIL", runtime)
        self.assertIn("面板密码与插件保存的密码不一致", runtime)
        panel = (SRC / "panel" / "06-stats-selftest.js").read_text(encoding="utf-8")
        self.assertIn("state.statsAuthFailed", panel)
        self.assertIn("d.stats.auth_failed", panel)
        boot = (SRC / "panel" / "16-boot.js").read_text(encoding="utf-8")
        self.assertIn("state.statsAuthFailed && Date.now() < (state.statsRetryAt || 0)", boot)
        self.assertIn("state.statsRetryAt = authFailed ? Date.now() + 30000 : 0", panel)
        self.assertIn("adguardhome_lite_stats_auth_fail", SET_PASSWORD)
        status = (SRC / "panel" / "05-status.js").read_text(encoding="utf-8")
        self.assertIn("d.stats.auth_failed", status)
        self.assertIn("修改面板密码", status)
        service = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "service.lua").read_text(encoding="utf-8")
        self.assertIn('RUN .. "_stats_auth_fail"', service)

    def test_panel_password_has_no_min_length(self):
        # 去掉 8 位下限：只校验非空与控制字符，前端与后端保持一致
        service = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "service.lua").read_text(encoding="utf-8")
        self.assertNotIn("#password < 8", service)
        self.assertIn("新密码不能为空", service)
        self.assertNotIn("至少需要 8 个字符", PANEL_JS)
        self.assertIn("新密码不能为空", PANEL_JS)
        tab_settings = (SRC / "luasrc" / "view" / "adguardhome_lite" / "panel" / "tab-settings.htm").read_text(encoding="utf-8")
        self.assertNotIn("至少 8 个字符", tab_settings)
        self.assertNotIn("≥8 位", tab_settings)
        android = (ROOT / "android" / "app" / "src" / "main" / "java" / "top" / "ozero" / "aghmanage" / "ui" / "MoreScreen.kt").read_text(encoding="utf-8")
        self.assertNotIn("pass.length < 8", android)
        self.assertNotIn("至少 8 位", android)

    def test_password_sync_one_click_flow(self):
        # AGH 原生面板改密后 YAML 哈希已更新、UCI 明文过期：用新密码探测 AGH，
        # 通过后只回写 UCI 并清标记，不重写 YAML、不重启服务。
        service = (SRC / "luasrc" / "model" / "adguardhome_lite" / "actions" / "service.lua").read_text(encoding="utf-8")
        self.assertIn("function M.password_sync(ctx)", service)
        sync_body = service.split("function M.password_sync(ctx)", 1)[1].split("function M.selftest", 1)[0]
        self.assertIn("agh_request_as(", sync_body)
        self.assertIn("/control/stats", sync_body)
        self.assertIn('uci:set(CONF, "main", "adminpass", password)', sync_body)
        self.assertIn('fs.remove(RUN .. "_stats_auth_fail")', sync_body)
        self.assertNotIn("start_action", sync_body)
        self.assertNotIn('start_action("set_password")', sync_body)
        self.assertIn('fs.chmod("/etc/config/" .. CONF, "600")', sync_body)
        agh = (SRC / "luasrc" / "model" / "adguardhome_lite" / "agh.lua").read_text(encoding="utf-8")
        self.assertIn("function M.request_as(user, pass, port, path, method, body, timeout)", agh)
        runtime = (SRC / "luasrc" / "model" / "adguardhome_lite" / "runtime.lua").read_text(encoding="utf-8")
        self.assertIn("agh_request_as = M.agh_request_as", runtime)
        controller = (SRC / "luasrc" / "controller" / "adguardhome_lite.lua").read_text(encoding="utf-8")
        self.assertIn('api("password_sync", "action_password_sync")', controller)
        panel_htm = (SRC / "luasrc" / "view" / "adguardhome_lite" / "panel.htm").read_text(encoding="utf-8")
        self.assertIn("passwordSync:", panel_htm)
        modals = (SRC / "luasrc" / "view" / "adguardhome_lite" / "panel" / "modals.htm").read_text(encoding="utf-8")
        self.assertIn('id="agh-password-sync-modal"', modals)
        self.assertIn('id="agh-sync-pass"', modals)
        self.assertIn('id="agh-sync-save"', modals)
        self.assertIn("agh-stats-auth-sync-btn", PANEL_JS)
        self.assertIn("同步 AGH 新密码", PANEL_JS)
        self.assertIn("U.passwordSync", PANEL_JS)
        self.assertIn("openPasswordSyncModal", PANEL_JS)
        events = (SRC / "panel" / "15-events.js").read_text(encoding="utf-8")
        self.assertIn("$('agh-sync-save').onclick = syncPassword", events)
        # nixio.fs 没有 read()，误写会在路由器上 500（fs.read 触发 gettable loop）
        for lua in (SRC / "luasrc").rglob("*.lua"):
            self.assertNotIn("fs.read(", lua.read_text(encoding="utf-8"), str(lua))


if __name__ == "__main__":
    unittest.main()
