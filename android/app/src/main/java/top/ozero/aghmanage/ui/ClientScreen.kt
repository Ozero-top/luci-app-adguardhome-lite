package top.ozero.aghmanage.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import top.ozero.aghmanage.client.AghVpnService
import top.ozero.aghmanage.client.AppList
import top.ozero.aghmanage.client.BlockLog
import top.ozero.aghmanage.client.BlockedEntry
import top.ozero.aghmanage.client.ClientPrefs
import top.ozero.aghmanage.client.ClientState
import top.ozero.aghmanage.client.InstalledApp
import top.ozero.aghmanage.client.RuleStore
import top.ozero.aghmanage.client.RuleUpdater

@Composable
fun ClientScreen(onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val prefs = remember { ClientPrefs(context) }
    val state by ClientState.flow.collectAsState()
    val scope = rememberCoroutineScope()

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var upstream by remember { mutableStateOf(prefs.upstream) }
    var updating by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }

    var autoStart by remember { mutableStateOf(prefs.autoStart) }
    var splitMode by remember { mutableStateOf(prefs.splitMode) }
    var selectedApps by remember { mutableStateOf(prefs.selectedApps) }
    var showAppPicker by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var appsLoaded by remember { mutableStateOf(false) }
    var appsLoading by remember { mutableStateOf(false) }
    var appQuery by remember { mutableStateOf("") }
    var draftSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var blockLog by remember { mutableStateOf<List<BlockedEntry>>(emptyList()) }
    var logPage by remember { mutableStateOf(0) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var showUpdatePrompt by remember { mutableStateOf(false) }
    var customAllow by remember { mutableStateOf(prefs.customAllow) }
    var customBlock by remember { mutableStateOf(prefs.customBlock) }
    val feedback = rememberFeedback()

    LaunchedEffect(message, messageIsError) {
        message?.let { feedback(it, messageIsError) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            blockLog = withContext(Dispatchers.IO) { BlockLog.snapshot(context) }
            delay(2000)
        }
    }

    fun startClient() {
        val intent = Intent(context, AghVpnService::class.java)
            .setAction(AghVpnService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        message = "正在开启手机端过滤…"
        messageIsError = false
    }

    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startClient()
        } else {
            message = "未授予 VPN 权限，无法开启手机端过滤"
            messageIsError = true
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun requestVpn() {
        val prepare = VpnService.prepare(context)
        if (prepare != null) {
            vpnLauncher.launch(prepare)
        } else {
            startClient()
        }
    }

    /** 开启前先比对云端规则版本，有更新时提示用户，避免长期使用过期规则。 */
    fun enableClient() {
        if (checkingUpdate) return
        checkingUpdate = true
        message = "正在检查规则更新…"
        messageIsError = false
        scope.launch {
            val hasUpdate = withContext(Dispatchers.IO) {
                withTimeoutOrNull(6000) { RuleUpdater.checkUpdate(context) } ?: false
            }
            checkingUpdate = false
            message = null
            if (hasUpdate) {
                showUpdatePrompt = true
            } else {
                requestVpn()
            }
        }
    }

    fun stopClient() {
        context.startService(
            Intent(context, AghVpnService::class.java).setAction(AghVpnService.ACTION_STOP)
        )
        message = "已停止手机端过滤"
        messageIsError = false
    }

    fun togglePause() {
        context.startService(
            Intent(context, AghVpnService::class.java).setAction(AghVpnService.ACTION_TOGGLE_PAUSE)
        )
    }

    fun updateRules() {
        if (updating) return
        updating = true
        message = null
        scope.launch {
            val result = RuleUpdater.update(context) { progress = it }
            result.onSuccess {
                message = "规则已更新，共 ${RuleStore.count} 条"
                messageIsError = false
            }.onFailure {
                message = it.message ?: "规则更新失败"
                messageIsError = true
            }
            updating = false
            progress = ""
            ClientState.update { it.copy(rules = RuleStore.count) }
        }
    }

    fun saveCustomDomains() {
        prefs.customAllow = customAllow
        prefs.customBlock = customBlock
        scope.launch {
            withContext(Dispatchers.IO) { RuleStore.load(context) }
            ClientState.update { it.copy(rules = RuleStore.count) }
            message = "自定义域名已生效"
            messageIsError = false
        }
    }

    fun saveUpstream() {
        val servers = upstream.split(',', ' ', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val valid = servers.isNotEmpty() && servers.all {
            it.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))
        }
        if (!valid) {
            message = "上游 DNS 必须是 IPv4 地址，多个用逗号分隔"
            messageIsError = true
            return
        }
        prefs.upstream = servers.joinToString(", ")
        upstream = prefs.upstream
        message = "上游 DNS 已保存"
        messageIsError = false
    }

    fun restartFilterIfRunning() {
        if (ClientState.snapshot().running) {
            context.startService(
                Intent(context, AghVpnService::class.java)
                    .setAction(AghVpnService.ACTION_RESTART)
            )
        }
    }

    fun changeSplitMode(mode: String) {
        splitMode = mode
        prefs.splitMode = mode
        restartFilterIfRunning()
        message = "应用分流已应用"
        messageIsError = false
    }

    fun openAppPicker() {
        draftSelection = selectedApps
        appQuery = ""
        showAppPicker = true
    }

    fun saveApps() {
        prefs.selectedApps = draftSelection
        selectedApps = draftSelection
        showAppPicker = false
        restartFilterIfRunning()
        message = "已选择 ${draftSelection.size} 个应用"
        messageIsError = false
    }

    LaunchedEffect(Unit) {
        if (ClientState.snapshot().rules == 0) {
            withContext(Dispatchers.IO) { RuleStore.load(context) }
        }
        ClientState.update {
            it.copy(
                rules = RuleStore.count,
                blocked = maxOf(it.blocked, prefs.blockedTotal),
                pausedUntil = prefs.pausedUntil
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    LaunchedEffect(showAppPicker) {
        if (showAppPicker && !appsLoaded) {
            appsLoading = true
            apps = withContext(Dispatchers.IO) { AppList.launcherApps(context) }
            appsLoaded = true
            appsLoading = false
        }
    }

    val paused = state.isPaused(now)
    val remaining = ((state.pausedUntil - now) / 1000).coerceAtLeast(0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .aghBackground()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = AghDimens.gutter, vertical = AghDimens.gutter),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenTitle(
                title = "手机端过滤",
                subtitle = "仅接管手机 DNS，不代理其它流量",
                trailing = {
                    when {
                        paused -> Pill("已暂停", PillTone.Warn)
                        state.running -> Pill("运行中", PillTone.Ok)
                        else -> Pill("已关闭", PillTone.Neutral)
                    }
                }
            )
        }

        if (onBack != null) {
            item {
                GhostButton(
                    text = "返回登录",
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onBack
                )
            }
        }

        item { NoticeText(message, error = messageIsError) }

        item {
            ClientHero(
                running = state.running,
                paused = paused,
                remaining = remaining,
                rules = state.rules.toLong(),
                blocked = state.blocked,
                onToggle = { on -> if (on) enableClient() else stopClient() },
                onPause = { togglePause() },
                onStop = { stopClient() }
            )
        }

        item {
            GroupCard("过滤规则") {
                GroupRow(
                    label = "当前规则",
                    value = "${formatNumber(state.rules.toLong())} 条"
                )
                GroupRow(
                    label = "上次更新",
                    value = formatTime(prefs.lastUpdate),
                    divider = state.updateMessage.isNotEmpty()
                )
                if (state.updateMessage.isNotEmpty()) {
                    GroupRow(
                        label = "状态",
                        hint = state.updateMessage,
                        divider = false
                    )
                }
                if (updating) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (progress.isNotEmpty()) {
                            Text(
                                text = progress,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAghPalette.current.textSecondary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    PrimaryButton(
                        text = if (updating) "正在更新…" else "更新规则",
                        enabled = !updating,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { updateRules() }
                    )
                }
                Text(
                    text = "六类规则：安全防护、中文广告、全站广告、跟踪统计、网页干扰、外语分区。内置清单可离线使用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalAghPalette.current.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        item {
            GroupCard("应用分流") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    SegmentedControl(
                        options = listOf(
                            ClientPrefs.SPLIT_ALL to "全部应用",
                            ClientPrefs.SPLIT_ALLOW to "仅选中",
                            ClientPrefs.SPLIT_DENY to "排除选中"
                        ),
                        selected = splitMode,
                        onSelect = { mode -> changeSplitMode(mode) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = when (splitMode) {
                            ClientPrefs.SPLIT_ALLOW -> "只有选中的应用使用手机端过滤，其余应用直连。"
                            ClientPrefs.SPLIT_DENY -> "选中的应用直连，不使用手机端过滤。"
                            else -> "所有应用都使用手机端过滤。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAghPalette.current.textSecondary,
                        modifier = Modifier.padding(top = 9.dp)
                    )
                }
                if (splitMode != ClientPrefs.SPLIT_ALL) {
                    GroupRow("已选应用", "${selectedApps.size} 个")
                    if (selectedApps.isEmpty()) {
                        Text(
                            text = "尚未选择应用，当前按「全部应用」处理。",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAghPalette.current.amber,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        GhostButton(
                            text = "选择应用",
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { openAppPicker() }
                        )
                    }
                }
                GroupRow(
                    label = "开机自启",
                    hint = "需已授权 VPN，且关机前处于开启状态",
                    divider = false,
                    trailing = {
                        Switch(
                            checked = autoStart,
                            onCheckedChange = {
                                autoStart = it
                                prefs.autoStart = it
                            }
                        )
                    }
                )
            }
        }

        item {
            GroupCard("上游 DNS") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    PlainField(
                        label = "IPv4，多个用逗号分隔",
                        value = upstream,
                        onValueChange = { upstream = it }
                    )
                    PrimaryButton(
                        text = "保存上游 DNS",
                        compact = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        onClick = { saveUpstream() }
                    )
                }
            }
        }

        item {
            GroupCard("自定义域名") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    PlainTextArea(
                        label = "放行（永不拦截）",
                        value = customAllow,
                        placeholder = "一行一个，例如 example.com",
                        onValueChange = { customAllow = it }
                    )
                    PlainTextArea(
                        label = "拦截（额外屏蔽）",
                        value = customBlock,
                        placeholder = "一行一个，支持 ||domain^ 语法",
                        onValueChange = { customBlock = it },
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    GhostButton(
                        text = "保存自定义域名",
                        compact = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        onClick = { saveCustomDomains() }
                    )
                    Text(
                        text = "放行优先于拦截与订阅规则；保存后立即生效，无需重启过滤。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAghPalette.current.textSecondary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        item { GroupLabel("拦截日志") }

        item {
            GlassSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    GroupRow(
                        label = "记录条数",
                        value = "${blockLog.size} 条",
                        divider = blockLog.isNotEmpty(),
                        trailing = {
                            if (blockLog.isNotEmpty()) {
                                Text(
                                    text = "清空",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LocalAghPalette.current.red,
                                    modifier = Modifier
                                        .clickable {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { BlockLog.clear(context) }
                                                blockLog = emptyList()
                                                logPage = 0
                                            }
                                        }
                                        .padding(start = 8.dp)
                                )
                            }
                        }
                    )
                    if (blockLog.isEmpty()) {
                        Text(
                            text = "暂无拦截记录",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalAghPalette.current.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    } else {
                        val pageSize = 15
                        val pageCount = ((blockLog.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                        val currentPage = logPage.coerceIn(0, pageCount - 1)
                        blockLog.drop(currentPage * pageSize).take(pageSize).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = formatClock(entry.time),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalAghPalette.current.textTertiary,
                                    modifier = Modifier.width(62.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = entry.domain,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocalAghPalette.current.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.qtype,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAghPalette.current.textSecondary
                                    )
                                }
                            }
                        }
                        if (pageCount > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GhostButton(
                                    text = "上一页",
                                    compact = true,
                                    enabled = currentPage > 0,
                                    onClick = { logPage = currentPage - 1 }
                                )
                                Text(
                                    text = "第 ${currentPage + 1} / $pageCount 页",
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalAghPalette.current.textSecondary
                                )
                                GhostButton(
                                    text = "下一页",
                                    compact = true,
                                    enabled = currentPage < pageCount - 1,
                                    onClick = { logPage = currentPage + 1 }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "仅 DNS 流量经过手机 VPN，网页与应用流量仍走原网络。浏览器或应用内置 DoH / 系统私人 DNS 可能绕过过滤。",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAghPalette.current.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        item { Column(Modifier.height(4.dp)) {} }
    }

    if (showUpdatePrompt) {
        AlertDialog(
            onDismissRequest = {
                showUpdatePrompt = false
                requestVpn()
            },
            title = { Text("发现规则更新") },
            text = {
                Text("云端规则比你手机上的更新，建议先更新再开启过滤。更新需要下载约 30 MB 流量。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showUpdatePrompt = false
                    updateRules()
                    requestVpn()
                }) { Text("更新并开启") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUpdatePrompt = false
                    requestVpn()
                }) { Text("跳过后开启") }
            }
        )
    }

    if (showAppPicker) {
        val filtered = remember(apps, appQuery) {
            val query = appQuery.trim().lowercase()
            if (query.isEmpty()) {
                apps
            } else {
                apps.filter {
                    it.label.lowercase().contains(query) ||
                        it.packageName.lowercase().contains(query)
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("选择应用") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlainField(
                        label = "搜索应用",
                        value = appQuery,
                        onValueChange = { appQuery = it }
                    )
                    if (appsLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "正在读取应用列表…",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    LazyColumn(Modifier.height(320.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            val checked = app.packageName in draftSelection
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        draftSelection = if (checked) {
                                            draftSelection - app.packageName
                                        } else {
                                            draftSelection + app.packageName
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        draftSelection = if (on) {
                                            draftSelection + app.packageName
                                        } else {
                                            draftSelection - app.packageName
                                        }
                                    }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAghPalette.current.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { saveApps() }) {
                    Text("确定（${draftSelection.size}）")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("取消") }
            }
        )
    }
}

/** 手机端过滤 Hero 卡：开关 + 拦截计数 + 暂停/停止，对应预览稿的 Status Hero。 */
@Composable
private fun ClientHero(
    running: Boolean,
    paused: Boolean,
    remaining: Long,
    rules: Long,
    blocked: Long,
    onToggle: (Boolean) -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit
) {
    val palette = LocalAghPalette.current
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(AghDimens.heroRadius)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "手机端过滤",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary
                    )
                    Text(
                        text = when {
                            paused -> "暂停中"
                            running -> "过滤已开启"
                            else -> "过滤已关闭"
                        },
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (running) palette.mint else palette.textPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Switch(checked = running, onCheckedChange = onToggle)
            }
            Text(
                text = when {
                    paused -> "${remaining} 秒后自动恢复"
                    running -> "通知栏或快捷磁贴可暂停 30 秒"
                    else -> "开启后使用手机端规则拦截广告域名"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 14.dp)
            ) {
                HeroMetric("已拦截", formatNumber(blocked), Modifier.weight(1f))
                HeroMetric("规则条数", formatNumber(rules), Modifier.weight(1f))
            }
            if (running) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    GhostButton(
                        text = if (paused) "继续过滤" else "暂停 30 秒",
                        compact = true,
                        modifier = Modifier.weight(1f),
                        onClick = onPause
                    )
                    GhostButton(
                        text = "停止过滤",
                        compact = true,
                        danger = true,
                        modifier = Modifier.weight(1f),
                        onClick = onStop
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.glassStrong, shape)
            .border(1.dp, palette.stroke, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Text(
            text = value,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** 无边框输入行，与设置页字段风格一致。 */
/** 多行输入，用于自定义域名列表。 */
@Composable
private fun PlainTextArea(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(shape)
                .background(palette.glassStrong, shape)
                .border(1.dp, palette.stroke, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                cursorBrush = SolidColor(palette.mint),
                modifier = Modifier.fillMaxWidth().height(76.dp)
            )
        }
    }
}

@Composable
private fun PlainField(label: String, value: String, onValueChange: (String) -> Unit) {
    val palette = LocalAghPalette.current
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.mint),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
    }
}

private fun formatTime(timestamp: Long): String {
    if (timestamp <= 0) return "从未更新"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

private fun formatClock(timestamp: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
