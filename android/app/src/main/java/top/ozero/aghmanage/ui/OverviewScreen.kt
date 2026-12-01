package top.ozero.aghmanage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.ozero.aghmanage.data.AghClient
import top.ozero.aghmanage.data.DashboardStatus
import top.ozero.aghmanage.data.SelfTestResult

@Composable
fun OverviewScreen(client: AghClient, onLogout: () -> Unit) {
    var status by remember { mutableStateOf<DashboardStatus?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var selfTest by remember { mutableStateOf<SelfTestResult?>(null) }
    var pending by remember { mutableStateOf<PendingAction?>(null) }
    var showChannel by remember { mutableStateOf(false) }
    var coreLog by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    val palette = LocalAghPalette.current

    LaunchedEffect(message, messageIsError) {
        message?.let { feedback(it, messageIsError) }
    }

    LaunchedEffect(refreshKey) {
        while (true) {
            try {
                status = withContext(Dispatchers.IO) { client.fetchStatus() }
                loadError = null
            } catch (e: Exception) {
                loadError = e.message ?: "请求失败"
            }
            delay(5000)
        }
    }

    fun perform(success: String?, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
                message = success
                messageIsError = false
            } catch (e: Exception) {
                message = e.message ?: "操作失败"
                messageIsError = true
            } finally {
                busy = false
                refreshKey++
            }
        }
    }

    fun switchChannel(target: String) {
        val label = channelLabel(target)
        val legacyHint = if (target == "legacy") {
            "旧版本可能无法读取已升级的配置，若没有兼容备份会自动取消安装。"
        } else {
            ""
        }
        pending = PendingAction(
            title = "切换到${label}内核",
            text = "将把更新通道改为${label}并下载安装该通道的最新内核（约 30MB），安装期间 DNS 会短暂中断。${legacyHint}确定继续？",
            confirmLabel = "开始切换"
        ) {
            coreLog = ""
            perform("内核已切换到$label") {
                val settings = withContext(Dispatchers.IO) { client.fetchSettings() }
                withContext(Dispatchers.IO) {
                    client.saveSettings(settings.toSaveParams(target))
                }
                delay(1500)
                withContext(Dispatchers.IO) { client.installCore() }

                var sawRunning = false
                var finished = false
                var exitCode: Int? = null
                repeat(180) {
                    if (finished) return@repeat
                    delay(2000)
                    val progress = withContext(Dispatchers.IO) {
                        runCatching { client.coreProgress() }.getOrNull()
                    } ?: return@repeat
                    coreLog = progress.log
                    if (progress.running) sawRunning = true
                    if (!progress.running && (sawRunning || progress.code != null)) {
                        finished = true
                        exitCode = progress.code
                    }
                }
                if (!finished) {
                    throw IllegalStateException("内核任务超时，请到「更多」页查看进度")
                }
                if (exitCode != null && exitCode != 0) {
                    throw IllegalStateException("内核安装失败（退出码 $exitCode），请查看日志")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AghDimens.gutter)
            .padding(top = AghDimens.gutter, bottom = AghDimens.navClearance),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        ScreenTitle(
            title = "AGHTools管理器",
            subtitle = status?.let {
                when {
                    it.running -> "服务运行中 · ${dnsModeLabel(it.dnsMode)}"
                    it.coreInstalled -> "服务已停止"
                    else -> "尚未安装内核"
                }
            } ?: "读取中…",
            trailing = {
                TextButton(onClick = onLogout) {
                    Text("退出", color = palette.textSecondary)
                }
            }
        )

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        NoticeText(loadError, error = true)
        NoticeText(message, error = messageIsError)

        val s = status
        if (s == null) {
            SectionCard { Text("正在连接路由器…", style = MaterialTheme.typography.bodyMedium) }
        } else {
            HeroPanel(s)
            StatGrid(s)

            GroupCard("运行状态") {
                GroupRow(
                    label = "服务",
                    value = if (s.running) "运行中" else "已停止",
                    valueColor = if (s.running) palette.mint else palette.textSecondary,
                    trailing = { Pill(if (s.running) "在线" else "离线", if (s.running) PillTone.Ok else PillTone.Bad) }
                )
                GroupRow("开机自启", if (s.enabled) "已开启" else "已关闭")
                GroupRow("DNS 接管", dnsModeLabel(s.dnsMode))
                GroupRow("DNS 端口", s.dnsPort.toString())
                GroupRow("面板端口", s.webPort.toString(), divider = false)
            }

            if (s.dnsMode == "passwall" && s.passwallDnsPort > 0 &&
                s.upstreamCurrent.isNotBlank() && !s.upstreamCurrent.contains(":${s.passwallDnsPort}")
            ) {
                NoticeText(
                    "上游未指向当前 PassWall DNS 端口（${s.passwallDnsPort}），可在设置里重新保存一次",
                    error = true
                )
            }

            GroupCard("内核") {
                GroupRow(
                    label = "已安装",
                    value = if (s.coreInstalled) "是" else "否",
                    trailing = { Pill(if (s.coreInstalled) "正常" else "缺失", if (s.coreInstalled) PillTone.Ok else PillTone.Warn) }
                )
                GroupRow("版本", s.coreVersion.ifEmpty { "未安装" })
                if (s.coreLatest.isNotEmpty()) {
                    GroupRow(
                        label = "最新版本",
                        value = s.coreLatest + if (s.coreUpdate) "（可更新）" else "",
                        valueColor = if (s.coreUpdate) palette.amber else palette.textPrimary
                    )
                }
                GroupRow("更新通道", channelLabel(s.channel))
                if (s.coreChannel.isNotEmpty() && s.coreChannel != s.channel) {
                    GroupRow("已安装通道", channelLabel(s.coreChannel))
                }
                GroupRow(
                    label = "切换内核通道",
                    value = "›",
                    divider = false,
                    onClick = { showChannel = true }
                )
            }

            Column {
                GroupLabel("快捷操作")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(
                        label = if (s.running) "停止服务" else "启动服务",
                        icon = Icons.Filled.PlayArrow,
                        modifier = Modifier.weight(1f),
                        enabled = !busy
                    ) {
                        if (s.running) {
                            pending = PendingAction(
                                title = "停止服务",
                                text = "停止后全屋 DNS 过滤会立即失效，确定继续？",
                                confirmLabel = "停止",
                                destructive = true
                            ) { perform("已停止服务") { client.serviceAction("stop") } }
                        } else {
                            perform("已提交启动请求") { client.serviceAction("start") }
                        }
                    }
                    QuickAction(
                        label = "清空统计",
                        icon = Icons.Filled.Delete,
                        modifier = Modifier.weight(1f),
                        enabled = !busy
                    ) {
                        pending = PendingAction(
                            title = "清空统计",
                            text = "将清空查询总数、拦截数与排行数据，无法撤销。",
                            confirmLabel = "清空",
                            destructive = true
                        ) { perform("统计已清空") { client.clearStats() } }
                    }
                    QuickAction(
                        label = "自检",
                        icon = Icons.Filled.CheckCircle,
                        modifier = Modifier.weight(1f),
                        enabled = !busy
                    ) {
                        perform(null) {
                            selfTest = withContext(Dispatchers.IO) { client.runSelfTest() }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            pending = PendingAction(
                                title = "重启服务",
                                text = "重启期间 DNS 会短暂不可用，确定继续？",
                                confirmLabel = "重启"
                            ) { perform("已提交重启请求") { client.serviceAction("restart") } }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("重启服务")
                    }
                    OutlinedButton(
                        onClick = { showChannel = true },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("切换内核")
                    }
                }
            }

            if (coreLog.isNotEmpty()) {
                SectionCard("内核任务") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        SelectionContainer {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = coreLog.takeLast(6000),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        selfTest?.let { result ->
            SectionCard("自检结果 · DNS 端口 ${result.dnsPort}") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (result.ok) "全部通过" else "存在异常项",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Pill(
                        if (result.ok) "正常" else "异常",
                        if (result.ok) PillTone.Ok else PillTone.Bad
                    )
                }
                result.checks.forEach { check ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            Modifier
                                .padding(top = 6.dp)
                                .size(8.dp)
                                .background(
                                    if (check.ok) palette.mint else palette.red,
                                    CircleShape
                                )
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                check.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                            if (check.detail.isNotEmpty()) {
                                Text(
                                    text = check.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { refreshKey++ },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Text("立即刷新")
        }
    }

    pending?.let { p ->
        ConfirmDialog(p) { pending = null }
    }

    if (showChannel) {
        val current = status?.channel ?: "stable"
        ChoiceDialog(
            title = "切换内核通道",
            options = listOf("stable" to "正式版", "beta" to "预发布版", "legacy" to "旧版本"),
            selected = current,
            onSelect = { target ->
                if (target != current) switchChannel(target)
            },
            onDismiss = { showChannel = false }
        )
    }
}

/** 概览主对象：防护环 + 三项关键指标。 */
@Composable
private fun HeroPanel(s: DashboardStatus) {
    val palette = LocalAghPalette.current
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AghDimens.heroRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            GuardRing(
                percent = s.blockedPercent.toFloat(),
                centerTop = "拦截率",
                centerMain = String.format("%.1f%%", s.blockedPercent),
                centerBottom = if (s.running) "防护生效中" else "防护已停止"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroStat("查询总数", formatNumber(s.queries), Modifier.weight(1f))
                HeroStat("平均耗时", String.format("%.0f ms", s.avgMs * 1000), Modifier.weight(1f))
            }
        }
    }
}

/** 预览稿里的两格统计：已拦截与内核版本。 */
@Composable
private fun StatGrid(s: DashboardStatus) {
    val palette = LocalAghPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatCard(
            label = "已拦截",
            value = formatNumber(s.blocked),
            sub = "占比 ${String.format("%.1f%%", s.blockedPercent)}",
            modifier = Modifier.weight(1f)
        )
        StatCard(
            label = "内核",
            value = s.coreVersion.ifEmpty { "未安装" },
            sub = channelLabel(s.channel) + if (s.coreUpdate) " · 可更新" else "",
            valueColor = if (s.coreUpdate) palette.amber else palette.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified
) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.glass, shape)
            .border(1.dp, palette.stroke, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = if (valueColor == Color.Unspecified) palette.textPrimary else valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(sub, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}

/** 图标式快捷操作，对应预览稿的 qa 方块。 */
@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.glass, shape)
            .border(1.dp, palette.stroke, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(19.dp),
            tint = palette.mint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
        )
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .background(palette.glass, shape)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary
        )
    }
}
