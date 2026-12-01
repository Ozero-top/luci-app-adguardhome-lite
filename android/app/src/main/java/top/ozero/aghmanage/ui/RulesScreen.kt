package top.ozero.aghmanage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.ozero.aghmanage.data.AghClient
import top.ozero.aghmanage.data.FilterItem
import top.ozero.aghmanage.data.FiltersData

@Composable
fun RulesScreen(client: AghClient) {
    var data by remember { mutableStateOf<FiltersData?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf<PendingAction?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var addName by remember { mutableStateOf("") }
    var addUrl by remember { mutableStateOf("") }
    var addWhitelist by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var rulesText by remember { mutableStateOf("") }
    var rulesInitialized by remember { mutableStateOf(false) }
    var dohOn by remember { mutableStateOf(false) }
    var tier by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(message, messageIsError) {
        message?.let { feedback(it, messageIsError) }
    }

    suspend fun load() {
        try {
            val fetched = withContext(Dispatchers.IO) { client.fetchFilters() }
            data = fetched
            if (!rulesInitialized) {
                rulesText = fetched.userRules.joinToString("\n")
                // DoH 开关以 9 条规则是否全部写入为准，与插件判定一致
                val trimmed = fetched.userRules.map { it.trim() }
                dohOn = DOH_RULES.all { trimmed.contains(it) }
                rulesInitialized = true
            }
            // 高亮必须跟随真实安装的档位，不能硬编码
            fetched.filters
                .mapNotNull { Regex("/(\\d+)/[^/]+\\.txt$").find(it.url)?.groupValues?.get(1) }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
                ?.let { tier = it }
            loadError = null
        } catch (e: Exception) {
            loadError = e.message ?: "读取规则失败"
        }
    }

    /** 执行一次写操作，block 返回要提示的文案。 */
    fun perform(block: suspend () -> String) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) { block() }
                message = text
                messageIsError = false
            } catch (e: Exception) {
                message = e.message ?: "操作失败"
                messageIsError = true
            } finally {
                busy = false
                reloadKey++
            }
        }
    }

    LaunchedEffect(reloadKey) { load() }

    val current = data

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
                title = "规则",
                subtitle = current?.let { "订阅 ${it.filters.size} 个 · 自定义 ${it.userRules.size} 条" }
                    ?: "读取中…",
                trailing = {
                    if (busy) Pill("同步中", PillTone.Warn)
                    else if (current?.filteringEnabled == true) Pill("已生效", PillTone.Ok)
                    else Pill("已暂停", PillTone.Neutral)
                }
            )
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item { NoticeText(loadError, error = true) }
        item { NoticeText(message, error = messageIsError) }

        if (current == null) {
            item {
                GroupCard {
                    GroupRow("正在读取过滤规则…", divider = false)
                }
            }
        } else {
            val adult = current.adultFilter()
            val adultOn = adult?.enabled == true
            // 总开关关闭时，其余功能开关置灰，避免误以为单项仍在生效
            val masterOn = current.filteringEnabled
            val childEnabled = !busy && masterOn

            item {
                GroupCard {
                    ToggleRow("过滤总开关", current.filteringEnabled, !busy) { on ->
                        perform {
                            client.filterAction(feature("filtering", on))
                            "已更新"
                        }
                    }
                    ToggleRow("安全搜索", current.safeSearch, childEnabled) { on ->
                        perform {
                            client.filterAction(feature("safesearch", on))
                            "已更新"
                        }
                    }
                    ToggleRow("家长控制", current.parental, childEnabled) { on ->
                        perform {
                            if (on && adultOn) adult?.let { removeAdultFilter(client, it) }
                            client.filterAction(feature("parental", on))
                            "已更新"
                        }
                    }
                    ToggleRow("成人内容", adultOn, childEnabled, hint = "与家长控制互斥") { on ->
                        perform {
                            if (on && current.parental) {
                                client.filterAction(feature("parental", false))
                            }
                            if (on) enableAdultFilter(client, adult) else adult?.let { removeAdultFilter(client, it) }
                            "已更新"
                        }
                    }
                    ToggleRow("安全浏览", current.safeBrowsing, childEnabled, divider = false) { on ->
                        perform {
                            client.filterAction(feature("safebrowsing", on))
                            "已更新"
                        }
                    }
                }
            }

            item {
                Column {
                    GroupLabel("预置规则档位")
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            SegmentedControl(
                                options = listOf(
                                    "512" to "512 MB",
                                    "1024" to "1 GB",
                                    "2048" to "2 GB"
                                ),
                                selected = tier,
                                onSelect = { picked ->
                                    if (picked == tier) return@SegmentedControl
                                    val label = when (picked) {
                                        "512" -> "512 MB"
                                        "1024" -> "1 GB"
                                        else -> "2 GB"
                                    }
                                    pending = PendingAction(
                                        title = "切换预置档位",
                                        text = "将应用 $label 内存档的规则列表，并移除其它档位的内置列表。确定继续？",
                                        confirmLabel = "应用"
                                    ) {
                                        perform {
                                            val result = client.filterAction(
                                                mapOf("action" to "trim", "tier" to picked)
                                            )
                                            "$label：已订阅 ${result.optInt("kept", 0)} 个列表，" +
                                                "变更 ${result.optInt("changed", 0)} 项"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "切换会自动添加 / 移除对应档位的内置列表。",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAghPalette.current.textSecondary,
                                modifier = Modifier.padding(top = 9.dp)
                            )
                        }
                    }
                }
            }

            item {
                Column {
                    GroupLabel("下载源")
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            ChoiceChips(
                                label = "规则列表下载源",
                                options = listOf(
                                    "jsdelivr" to "jsDelivr",
                                    "github" to "GitHub 直连"
                                ),
                                selected = if (current.presetSource == "github") "github" else "jsdelivr"
                            ) { source ->
                                if (source != current.presetSource) {
                                    pending = PendingAction(
                                        title = "切换下载源",
                                        text = "将把已有内置列表迁移到新下载源并重新下载，确定继续？",
                                        confirmLabel = "切换"
                                    ) {
                                        perform {
                                            val result = client.filterAction(
                                                mapOf("action" to "preset_source", "source" to source)
                                            )
                                            val failed = result.optJSONArray("failed")?.length() ?: 0
                                            var text = "下载源已切换，迁移 ${result.optInt("migrated", 0)} 个列表"
                                            if (failed > 0) text += "，失败 $failed 个"
                                            text
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (current.filters.isNotEmpty()) {
                item { GroupLabel("订阅列表") }
                item {
                    GroupCard {
                        current.filters.forEachIndexed { index, item ->
                            GroupRow(
                                label = item.name.ifEmpty { item.url },
                                hint = "${sourceLabel(item.url)} · ${formatNumber(item.rulesCount)} 条",
                                divider = index != current.filters.lastIndex,
                                leading = {
                                    RowIcon(item.name.take(1).uppercase().ifEmpty { "订" })
                                },
                                trailing = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (item.whitelist) Pill("白名单", PillTone.Ok)
                                        Switch(
                                            checked = item.enabled,
                                            enabled = !busy,
                                            onCheckedChange = { checked ->
                                                perform {
                                                    client.filterAction(
                                                        mapOf(
                                                            "action" to "toggle",
                                                            "url" to item.url,
                                                            "name" to item.name,
                                                            "enabled" to if (checked) "1" else "0",
                                                            "whitelist" to if (item.whitelist) "1" else "0"
                                                        )
                                                    )
                                                    "已更新订阅"
                                                }
                                            }
                                        )
                                        Text(
                                            text = "删除",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = LocalAghPalette.current.red,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = !busy) {
                                                    pending = PendingAction(
                                                        title = "删除规则列表",
                                                        text = "删除「${item.name.ifEmpty { item.url }}」？",
                                                        confirmLabel = "删除",
                                                        destructive = true
                                                    ) {
                                                        perform {
                                                            client.filterAction(
                                                                mapOf(
                                                                    "action" to "remove",
                                                                    "url" to item.url,
                                                                    "whitelist" to if (item.whitelist) "1" else "0"
                                                                )
                                                            )
                                                            "已删除订阅"
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GhostButton(
                        text = "添加订阅",
                        compact = true,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = { showAdd = true }
                    )
                    GhostButton(
                        text = "自定义规则",
                        compact = true,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = { showRules = true }
                    )
                }
            }
        }
    }

    pending?.let { p -> ConfirmDialog(p) { pending = null } }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("添加订阅") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogField("名称（可留空）", addName, { addName = it })
                    DialogField("订阅地址", addUrl, { addUrl = it }, placeholder = "https://…")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("加入白名单", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        Switch(checked = addWhitelist, onCheckedChange = { addWhitelist = it })
                    }
                    Text(
                        text = "规则订阅项目地址",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAghPalette.current.mint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { uriHandler.openUri(RULES_PROJECT_URL) }
                            .padding(vertical = 4.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = addUrl.isNotBlank() && !busy,
                    onClick = {
                        val url = addUrl.trim()
                        val name = addName.trim()
                        val whitelist = addWhitelist
                        showAdd = false
                        addName = ""
                        addUrl = ""
                        addWhitelist = false
                        perform {
                            client.filterAction(
                                mapOf(
                                    "action" to "add",
                                    "url" to url,
                                    "name" to name,
                                    "whitelist" to if (whitelist) "1" else "0"
                                )
                            )
                            "已添加订阅"
                        }
                    }
                ) {
                    Text("添加")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("取消") }
            }
        )
    }

    if (showRules) {
        val palette = LocalAghPalette.current
        val shape = RoundedCornerShape(12.dp)
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("自定义规则") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "每行一条，支持 AdGuard Home 过滤语法。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    BasicTextField(
                        value = rulesText,
                        onValueChange = { rulesText = it },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = palette.textPrimary
                        ),
                        cursorBrush = SolidColor(palette.mint),
                        minLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(shape)
                            .background(palette.glassStrong, shape)
                            .border(1.dp, palette.stroke, shape)
                            .padding(12.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "拦截 DoH 服务器",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = "阻止浏览器和应用绕过 AdGuard Home 直连 dns.google、doh.pub 等加密 DNS。开启后这 9 条规则会同步写入自定义规则。",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        Switch(
                            checked = dohOn,
                            onCheckedChange = { dohOn = it },
                            enabled = !busy
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        val body = mergeDoh(rulesText.lines(), dohOn)
                        showRules = false
                        pending = PendingAction(
                            title = "保存自定义规则",
                            text = "将用当前编辑框内容覆盖 AdGuard Home 的自定义规则列表。确定继续？",
                            confirmLabel = "保存"
                        ) {
                            perform {
                                client.filterAction(mapOf("action" to "rules", "rules" to body))
                                "自定义规则已保存"
                            }
                        }
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRules = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    hint: String? = null,
    divider: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    GroupRow(
        label = label,
        hint = hint,
        divider = divider,
        compact = true,
        trailing = {
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
    )
}

@Composable
private fun DialogField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String? = null
) {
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
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.mint),
            decorationBox = { inner ->
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary
                    )
                }
                inner()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 3.dp)
        )
    }
}

private fun feature(key: String, on: Boolean) = mapOf(
    "action" to "feature",
    "feature" to key,
    "value" to if (on) "1" else "0"
)

/** 订阅来源：先解析域名再比较，避免用 substring 判断被伪造地址绕过。 */
private fun sourceLabel(url: String): String {
    val match = Regex("^[a-z][a-z0-9+.-]*://([^/?#]*)", RegexOption.IGNORE_CASE).find(url) ?: return ""
    val host = match.groupValues[1]
        .lowercase()
        .substringAfterLast('@')
        .substringBefore(':')
    if (host.isEmpty()) return ""
    fun isHost(name: String) = host == name || host.endsWith(".$name")
    return when {
        isHost("cdn.jsdelivr.net") -> "jsDelivr"
        isHost("agh.ozero.top") -> "作者自建"
        Regex("(^|\\.)gh-?proxy(\\.|$)").containsMatchIn(host) ||
            Regex("(^|\\.)ghfast(\\.|$)").containsMatchIn(host) -> "GitHub 反代"
        isHost("github.com") || isHost("githubusercontent.com") -> "GitHub 直连"
        else -> host
    }
}

/** DoH 拦截：写入 9 条规则；关闭时把裸域名与 ||domain^ 两种写法一并清理。 */
private fun mergeDoh(lines: List<String>, on: Boolean): String {
    val out = LinkedHashSet<String>()
    for (raw in lines) {
        val s = raw.trim()
        if (s.isEmpty()) continue
        if (s in DOH_RULES || s in DOH_DOMAINS) continue
        out.add(s)
    }
    if (on) out.addAll(DOH_RULES)
    return out.joinToString("\n")
}

private const val RULES_PROJECT_URL = "https://github.com/Ozero-top/AdguardHome-Rrules"

private val DOH_DOMAINS = listOf(
    "dns.google", "cloudflare-dns.com", "dns.quad9.net",
    "doh.opendns.com", "dns.mozilla.org", "doh.cleanbrowsing.org",
    "dns.nextdns.io", "doh.pub", "doh.360.cn"
)

private val DOH_RULES = DOH_DOMAINS.map { "||$it^" }

private const val ADULT_FILTER_URL =
    "https://cdn.jsdelivr.net/gh/Ozero-top/AdguardHome-Rrules@dist/manual/nsfw.txt"
private const val ADULT_FILTER_NAME = "HaGeZi NSFW（成人内容）"

private val ADULT_FILTER_URLS = setOf(
    ADULT_FILTER_URL,
    "https://raw.githubusercontent.com/Ozero-top/AdguardHome-Rrules/refs/heads/dist/manual/nsfw.txt",
    "https://raw.githubusercontent.com/Ozero-top/AdguardHome-Rrules/dist/manual/nsfw.txt",
    "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/nsfw.txt"
)

private fun FiltersData.adultFilter(): FilterItem? =
    filters.firstOrNull { !it.whitelist && it.url in ADULT_FILTER_URLS }

private fun removeAdultFilter(client: AghClient, filter: FilterItem) {
    client.filterAction(
        mapOf(
            "action" to "remove",
            "url" to filter.url,
            "whitelist" to "0"
        )
    )
}

private fun enableAdultFilter(client: AghClient, existing: FilterItem?) {
    if (existing == null) {
        client.filterAction(
            mapOf(
                "action" to "add",
                "url" to ADULT_FILTER_URL,
                "name" to ADULT_FILTER_NAME,
                "whitelist" to "0"
            )
        )
        return
    }
    if (existing.enabled) return

    if (existing.url == ADULT_FILTER_URL) {
        client.filterAction(
            mapOf(
                "action" to "toggle",
                "url" to existing.url,
                "name" to existing.name.ifEmpty { ADULT_FILTER_NAME },
                "whitelist" to "0",
                "enabled" to "1"
            )
        )
        return
    }

    // 旧地址先移除，再按 CDN 地址重新添加；AGH 的 set_url 不支持直接改地址
    removeAdultFilter(client, existing)
    client.filterAction(
        mapOf(
            "action" to "add",
            "url" to ADULT_FILTER_URL,
            "name" to ADULT_FILTER_NAME,
            "whitelist" to "0"
        )
    )
}
