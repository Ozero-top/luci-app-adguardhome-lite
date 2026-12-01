package top.ozero.aghmanage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.ozero.aghmanage.data.AghClient
import top.ozero.aghmanage.data.QueryLogEntry

@Composable
fun LogsScreen(client: AghClient) {
    var tab by remember { mutableStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = AghDimens.gutter)
            .padding(top = AghDimens.gutter, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTitle(
            title = "日志",
            subtitle = if (tab == 0) "最近 50 条查询记录" else "路由器运行日志",
            trailing = { Pill("自动刷新") }
        )
        SegmentedControl(
            options = listOf("0" to "查询日志", "1" to "系统日志"),
            selected = tab.toString(),
            onSelect = { tab = it.toInt() },
            modifier = Modifier.fillMaxWidth()
        )
        if (tab == 0) {
            Box(Modifier.fillMaxWidth().weight(1f)) { QueryLogPane(client) }
        } else {
            Box(Modifier.fillMaxWidth().weight(1f)) { SystemLogPane(client) }
        }
    }
}

/** 胶囊式筛选条，对应预览稿的 chips。 */
@Composable
private fun FilterChips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val palette = LocalAghPalette.current
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) ->
            val active = key == selected
            val shape = RoundedCornerShape(50)
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (active) palette.background else palette.textSecondary,
                modifier = Modifier
                    .clip(shape)
                    .background(if (active) palette.mint else palette.glass, shape)
                    .border(1.dp, if (active) palette.mint else palette.stroke, shape)
                    .clickable { onSelect(key) }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit
) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.glassStrong, shape)
            .border(1.dp, palette.stroke, shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.width(15.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
            cursorBrush = SolidColor(palette.mint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary
                    )
                }
                inner()
            }
        )
        TextButton(onClick = onSearch) { Text("搜索", color = palette.mint) }
    }
}

@Composable
private fun SystemLogPane(client: AghClient) {
    var level by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(level, refreshKey) {
        busy = true
        try {
            text = withContext(Dispatchers.IO) { client.fetchLogs(level) }
            error = null
        } catch (e: Exception) {
            error = e.message ?: "读取日志失败"
        } finally {
            busy = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChips(
                options = listOf("" to "全部", "error" to "错误", "warn" to "警告", "info" to "信息"),
                selected = level,
                onSelect = { level = it }
            )
            Box(Modifier.weight(1f))
            TextButton(onClick = { refreshKey++ }, enabled = !busy) {
                Text(if (busy) "读取中…" else "刷新")
            }
        }

        NoticeText(error, error = true)

        GlassSurface(Modifier.fillMaxWidth().weight(1f)) {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(
                        text = when {
                            text.isNotEmpty() -> text
                            busy -> "读取中…"
                            else -> "暂无日志"
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = LocalAghPalette.current.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun QueryLogPane(client: AghClient) {
    var status by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<QueryLogEntry>>(emptyList()) }
    var cursor by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load(reset: Boolean, statusValue: String, searchValue: String) {
        if (loading) return
        loading = true
        try {
            val page = withContext(Dispatchers.IO) {
                client.fetchQueryLog(
                    limit = 50,
                    status = statusValue,
                    search = searchValue.trim(),
                    olderThan = if (reset) "" else cursor
                )
            }
            entries = if (reset) page.items else entries + page.items
            cursor = page.cursor
            more = page.more
            error = null
        } catch (e: Exception) {
            error = e.message ?: "读取查询日志失败"
        } finally {
            loading = false
            loadedOnce = true
        }
    }

    LaunchedEffect(Unit) { load(true, "", "") }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SearchField(
            value = search,
            onValueChange = { search = it },
            placeholder = "搜索域名或客户端",
            onSearch = { scope.launch { load(true, status, search) } }
        )

        FilterChips(
            options = listOf("" to "全部", "blocked" to "已拦截", "allowed" to "已放行"),
            selected = status,
            onSelect = {
                status = it
                scope.launch { load(true, it, search) }
            }
        )

        NoticeText(error, error = true)

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = AghDimens.navClearance),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (entries.isNotEmpty()) {
                item {
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            entries.forEachIndexed { index, entry ->
                                QueryLogRow(entry, divider = index != entries.lastIndex)
                            }
                        }
                    }
                }
            }
            if (more) {
                item {
                    GhostButton(
                        text = if (loading) "加载中…" else "加载更多",
                        compact = true,
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { scope.launch { load(false, status, search) } }
                    )
                }
            }
            if (!loading && loadedOnce && entries.isEmpty()) {
                item {
                    Text(
                        text = "没有匹配的查询记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAghPalette.current.textSecondary
                    )
                }
            }
        }
    }
}

/** 单行日志：左侧时间、中间域名与元信息、右侧拦截/放行标签。 */
@Composable
private fun QueryLogRow(entry: QueryLogEntry, divider: Boolean = true) {
    val palette = LocalAghPalette.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatQueryTime(entry.time),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                modifier = Modifier
                    .width(52.dp)
                    .padding(top = 2.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = entry.domain.ifEmpty { "(未知域名)" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildList {
                    add(entry.clientName.ifEmpty { entry.client })
                    if (entry.qtype.isNotEmpty()) add(entry.qtype)
                    entry.elapsedMs.toDoubleOrNull()?.let {
                        add(if (it < 1) "%.1f ms".format(it) else "%.0f ms".format(it))
                    }
                }.filter { it.isNotEmpty() }.joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.rule.isNotEmpty() || entry.filterName.isNotEmpty()) {
                    Text(
                        text = listOf(entry.rule, entry.filterName).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.mint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (entry.reason.isNotEmpty()) {
                    Text(
                        text = entry.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Pill(
                text = if (entry.blocked) "拦截" else "放行",
                tone = if (entry.blocked) PillTone.Bad else PillTone.Ok
            )
        }
        if (divider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 1.dp,
                color = palette.stroke
            )
        }
    }
}
