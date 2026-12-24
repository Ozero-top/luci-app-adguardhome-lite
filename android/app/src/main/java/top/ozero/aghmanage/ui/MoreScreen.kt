package top.ozero.aghmanage.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.ozero.aghmanage.data.AghClient
import top.ozero.aghmanage.data.BackupImportResult
import top.ozero.aghmanage.data.DashboardStatus
import top.ozero.aghmanage.data.LegacyScan
import top.ozero.aghmanage.data.ProgressInfo
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MoreScreen(client: AghClient, onLogout: () -> Unit) {
    var status by remember { mutableStateOf<DashboardStatus?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<PendingAction?>(null) }

    var watchCore by remember { mutableStateOf(false) }
    var coreProgress by remember { mutableStateOf<ProgressInfo?>(null) }
    var watchPlugin by remember { mutableStateOf(false) }
    var pluginProgress by remember { mutableStateOf<ProgressInfo?>(null) }

    var legacy by remember { mutableStateOf<LegacyScan?>(null) }
    var legacyNote by remember { mutableStateOf<String?>(null) }
    var exportText by remember { mutableStateOf<String?>(null) }

    var showPassword by remember { mutableStateOf(false) }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val feedback = rememberFeedback()

    LaunchedEffect(message, messageIsError) {
        message?.let { feedback(it, messageIsError) }
    }
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }

    fun perform(success: String?, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
                val text = success ?: message
                if (text != null) message = text
                messageIsError = false
                refreshKey++
            } catch (e: Exception) {
                message = e.message ?: "操作失败"
                messageIsError = true
            } finally {
                busy = false
            }
        }
    }

    // 导出：先取回备份 JSON，再让用户选择保存位置写入文件
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val text = exportText
        exportText = null
        if (uri != null && text != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val out = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IOException("无法打开所选文件")
                        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    }
                    message = "配置备份已导出"
                    messageIsError = false
                } catch (e: Exception) {
                    message = e.message ?: "写入备份文件失败"
                    messageIsError = true
                }
            }
        }
    }

    // 导入：选中 JSON 文件后先读取校验，再走二次确认
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !busy) {
            busy = true
            message = null
            scope.launch {
                try {
                    val payload = withContext(Dispatchers.IO) { readBackupFile(context, uri) }
                    pending = PendingAction(
                        title = "导入配置备份",
                        text = "导入会覆盖当前 AdGuard Home 配置并重启服务，确定继续？",
                        confirmLabel = "导入",
                        destructive = true
                    ) {
                        perform(null) {
                            val result = client.backupImport(payload)
                            message = backupImportSummary(result)
                        }
                    }
                } catch (e: Exception) {
                    message = e.message ?: "读取备份文件失败"
                    messageIsError = true
                } finally {
                    busy = false
                }
            }
        }
    }

    LaunchedEffect(refreshKey) {
        while (true) {
            try {
                status = withContext(Dispatchers.IO) { client.fetchStatus() }
                loadError = null
            } catch (e: Exception) {
                loadError = e.message ?: "请求失败"
            }
            delay(10000)
        }
    }

    LaunchedEffect(watchCore) {
        if (!watchCore) return@LaunchedEffect
        delay(1500)
        repeat(120) {
            val info = withContext(Dispatchers.IO) {
                runCatching { client.coreProgress() }.getOrNull()
            }
            if (info != null) coreProgress = info
            if (info == null) {
                delay(2000)
                return@repeat
            }
            if (!info.running) {
                watchCore = false
                refreshKey++
                return@LaunchedEffect
            }
            delay(2000)
        }
        watchCore = false
    }

    LaunchedEffect(watchPlugin) {
        if (!watchPlugin) return@LaunchedEffect
        delay(1500)
        repeat(120) {
            val info = withContext(Dispatchers.IO) {
                runCatching { client.pluginProgress() }.getOrNull()
            }
            if (info != null) pluginProgress = info
            if (info == null) {
                delay(2000)
                return@repeat
            }
            if (!info.running) {
                watchPlugin = false
                refreshKey++
                return@LaunchedEffect
            }
            delay(2000)
        }
        watchPlugin = false
    }

    val s = status
    val coreInstalled = s?.coreInstalled == true
    val coreUpdate = coreInstalled && s?.coreLatest?.isNotEmpty() == true &&
        s.coreLatest != s.coreVersion

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AghDimens.gutter,
            end = AghDimens.gutter,
            top = AghDimens.gutter,
            bottom = AghDimens.navClearance
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenTitle(
                title = "更多",
                subtitle = "内核、插件与维护",
                trailing = {
                    if (busy) Pill("处理中", PillTone.Warn) else Pill("已连接", PillTone.Ok)
                }
            )
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item { NoticeText(loadError, error = true) }
        item { NoticeText(message, error = messageIsError) }

        item {
            VersionCard(
                status = s,
                onAction = {
                    pending = PendingAction(
                        title = if (coreInstalled) "更新内核" else "安装内核",
                        text = "将从网络下载 AdGuard Home 内核，过程中会短暂中断 DNS 服务。确定继续？",
                        confirmLabel = "开始"
                    ) {
                        perform("已启动内核任务") { client.installCore() }
                        watchCore = true
                    }
                },
                onLogs = { refreshKey++ }
            )
        }
        coreProgress?.let { info ->
            item { ProgressCard("内核任务日志", info) }
        }

        item {
            GroupCard("插件") {
                GroupRow("当前版本", s?.pluginVersion?.ifEmpty { "未知" } ?: "-")
                GroupRow(
                    label = "最新版本",
                    value = s?.pluginLatest?.ifEmpty { "未知" }?.let { versionLabel(it) } ?: "-",
                    valueColor = if (s?.pluginUpdate == true) LocalAghPalette.current.mint else androidx.compose.ui.graphics.Color.Unspecified
                )
                GroupRow(
                    label = "检查更新",
                    hint = if (s?.pluginUpdate == true) "有新版本可更新" else null,
                    onClick = {
                        perform(null) {
                            val result = client.pluginCheck()
                            var current = result.current
                            var latest = result.latest
                            var update = result.update
                            var tries = 0
                            while (latest.isEmpty() && tries < 10) {
                                delay(2000)
                                val st = client.fetchStatus()
                                current = st.pluginVersion
                                latest = st.pluginLatest
                                update = st.pluginUpdate
                                tries++
                            }
                            message = when {
                                latest.isNotEmpty() && update ->
                                    "发现新版本 ${versionLabel(latest)}"
                                latest.isNotEmpty() ->
                                    "已是最新版本 ${versionLabel(current.ifEmpty { latest })}"
                                else ->
                                    "检查已发起，暂未获取到最新版本，请稍后查看"
                            }
                        }
                    },
                    trailing = { Chevron() }
                )
                GroupRow(
                    label = "更新插件",
                    hint = "更新过程中管理页面可能短暂不可用",
                    divider = false,
                    onClick = {
                        val latest = s?.pluginLatest.orEmpty()
                        pending = PendingAction(
                            title = "更新插件",
                            text = "将更新到 v$latest，更新过程中管理页面可能短暂不可用。确定继续？",
                            confirmLabel = "更新"
                        ) {
                            perform("已启动插件更新") {
                                client.pluginUpdate(latest, force = false, channel = "cn", method = "source")
                            }
                            watchPlugin = true
                        }
                    },
                    trailing = { Chevron() }
                )
            }
        }
        pluginProgress?.let { info ->
            item { ProgressCard("插件任务日志", info) }
        }

        item {
            GroupCard("维护") {
                GroupRow(
                    label = "修改面板密码",
                    hint = "只改 AdGuard Home 面板密码，不影响 LuCI 账号",
                    onClick = {
                        newPass = ""
                        confirmPass = ""
                        showPassword = true
                    },
                    trailing = { Chevron() }
                )
                GroupRow(
                    label = "旧版残留清理",
                    hint = "清理前自动备份到 /etc/adguardhome_lite",
                    onClick = {
                        perform("扫描完成") {
                            legacy = withContext(Dispatchers.IO) { client.scanLegacy() }
                            legacyNote = null
                        }
                    },
                    trailing = { Chevron() }
                )
                GroupRow(
                    label = "导出配置备份",
                    hint = "导出 AdGuard Home 配置、订阅、自定义规则与插件选项为 JSON 文件",
                    onClick = {
                        if (!busy) {
                            busy = true
                            message = null
                            scope.launch {
                                try {
                                    val text = withContext(Dispatchers.IO) { client.backupExport() }
                                    exportText = text
                                    exportLauncher.launch(backupFileName())
                                } catch (e: Exception) {
                                    message = e.message ?: "导出失败"
                                    messageIsError = true
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    trailing = { Chevron() }
                )
                GroupRow(
                    label = "导入配置备份",
                    hint = "从导出的 JSON 文件恢复配置，会覆盖当前配置并重启服务",
                    divider = false,
                    onClick = {
                        if (!busy) importLauncher.launch(arrayOf("*/*"))
                    },
                    trailing = { Chevron() }
                )
            }
        }

        item { NoticeText(legacyNote) }

        legacy?.let { scan ->
            item {
                GroupCard("扫描结果") {
                    if (scan.items.isEmpty()) {
                        GroupRow("未发现旧版残留", divider = false)
                    } else {
                        GroupRow("发现条目", "${scan.count} 项")
                        scan.items.forEach { item ->
                            GroupRow(
                                label = "${item.name}（${item.kind}）",
                                hint = buildString {
                                    append(item.path)
                                    if (item.note.isNotEmpty()) append("\n").append(item.note)
                                }
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            PrimaryButton(
                                text = "清理残留",
                                enabled = !busy,
                                compact = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    pending = PendingAction(
                                        title = "清理旧版残留",
                                        text = "将删除扫描到的旧插件文件与旧内核，并备份到 /etc/adguardhome_lite。确定继续？",
                                        confirmLabel = "清理",
                                        destructive = true
                                    ) {
                                        perform("清理完成") {
                                            val result = client.cleanLegacy()
                                            legacy = null
                                            legacyNote = "已删除 ${result.removed} 项，备份位置：${result.backup}"
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            GroupCard("关于") {
                GroupRow("应用版本", appVersion.ifEmpty { "-" })
                GroupRow(
                    label = "退出登录",
                    divider = false,
                    onClick = {
                        pending = PendingAction(
                            title = "退出登录",
                            text = "将清除本机保存的路由器凭据，需要重新输入账号密码。确定继续？",
                            confirmLabel = "退出",
                            destructive = true
                        ) { onLogout() }
                    },
                    trailing = { Chevron() }
                )
            }
        }

        item {
            Text(
                text = "本应用包含路由器插件管理与手机端过滤。手机端过滤只接管 DNS，可在登录页进入后开启或暂停。",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAghPalette.current.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    if (showPassword) {
        PasswordDialog(
            newPass = newPass,
            confirmPass = confirmPass,
            onNewPass = { newPass = it },
            onConfirmPass = { confirmPass = it },
            onDismiss = { showPassword = false },
            onConfirm = {
                val pass = newPass
                when {
                    pass.length < 8 -> {
                        message = "新密码至少需要 8 个字符"
                        messageIsError = true
                    }
                    pass != confirmPass -> {
                        message = "两次输入的密码不一致"
                        messageIsError = true
                    }
                    else -> {
                        showPassword = false
                        pending = PendingAction(
                            title = "修改面板密码",
                            text = "修改后需要使用新密码登录 AdGuard Home 面板。确定继续？",
                            confirmLabel = "修改"
                        ) {
                            perform("面板密码已更新") { client.changePassword(pass) }
                        }
                    }
                }
            }
        )
    }

    pending?.let { p -> ConfirmDialog(p) { pending = null } }
}

/** 版本卡：内核当前版本 + 目标版本 + 主次操作，对应预览稿的 Version Card。 */
@Composable
private fun VersionCard(
    status: DashboardStatus?,
    onAction: () -> Unit,
    onLogs: () -> Unit
) {
    val palette = LocalAghPalette.current
    val installed = status?.coreInstalled == true
    val current = status?.coreVersion?.ifEmpty { "未安装" } ?: "读取中…"
    val latest = status?.coreLatest.orEmpty()
    // 内核版本可能带 v 前缀，比较前统一去掉，避免同版本误报可更新
    fun normalize(v: String) = v.removePrefix("v").trim()
    val hasUpdate = installed && latest.isNotEmpty() &&
        normalize(latest) != normalize(status?.coreVersion.orEmpty())

    GlassSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "内核版本",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                when {
                    status?.updateRunning == true -> Pill("更新中", PillTone.Warn)
                    hasUpdate -> Pill("可更新", PillTone.Warn)
                    installed -> Pill("已安装", PillTone.Ok)
                    status != null -> Pill("未安装", PillTone.Neutral)
                    else -> Pill("读取中", PillTone.Neutral)
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Text(
                    text = if (current.startsWith("v")) current else "v$current",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                if (hasUpdate) {
                    Text(
                        text = "→ ${versionLabel(latest)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 14.dp)
            ) {
                PrimaryButton(
                    text = if (installed) "更新内核" else "安装内核",
                    compact = true,
                    modifier = Modifier.weight(1.4f),
                    onClick = onAction
                )
                GhostButton(
                    text = "日志",
                    compact = true,
                    modifier = Modifier.weight(1f),
                    onClick = onLogs
                )
            }
        }
    }
}

/** 面板密码修改弹层：两个密码框 + 校验提示。 */
@Composable
private fun PasswordDialog(
    newPass: String,
    confirmPass: String,
    onNewPass: (String) -> Unit,
    onConfirmPass: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改面板密码") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PasswordField("新密码（至少 8 位）", newPass, onNewPass)
                PasswordField("确认新密码", confirmPass, onConfirmPass)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("修改") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun PasswordField(label: String, value: String, onValueChange: (String) -> Unit) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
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
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.mint),
            modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
        )
    }
}

@Composable
private fun ProgressCard(title: String, info: ProgressInfo) {
    Column(Modifier.fillMaxWidth()) {
        GroupLabel(title + if (info.running) " · 进行中" else " · 已结束")
        GlassSurface(Modifier.fillMaxWidth().height(200.dp)) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = info.log.ifEmpty { "暂无日志" },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = LocalAghPalette.current.textSecondary
                    )
                }
            }
        }
    }
}

private fun versionLabel(value: String): String =
    if (value.isEmpty() || value.startsWith("v")) value else "v$value"

private const val MAX_BACKUP_BYTES = 1 shl 20

/** 读取用户选择的备份文件并做大小校验，后端同样限制 1MB。 */
private fun readBackupFile(context: Context, uri: Uri): String {
    val text = context.contentResolver.openInputStream(uri)
        ?.bufferedReader(Charsets.UTF_8)
        ?.use { it.readText() }
        ?: throw IOException("无法读取所选文件")
    if (text.isBlank()) {
        throw IOException("所选文件内容为空")
    }
    if (text.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
        throw IOException("配置文件过大，最大支持 1MB")
    }
    return text
}

private fun backupFileName(): String =
    "adguardhome-lite-backup-" +
        SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"

private fun backupImportSummary(result: BackupImportResult): String {
    var text = "配置已导入：插件选项 ${result.options} 项、订阅 ${result.filters} 个、" +
        "自定义规则 ${result.rules} 条"
    if (result.optionsSkipped > 0) {
        text += "，跳过无效选项 ${result.optionsSkipped} 项"
    }
    text += "，正在重启服务"
    if (result.warning.isNotBlank()) {
        text += "；${result.warning}"
    }
    return text
}
