package top.ozero.aghmanage.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** 操作结果用 Toast 提示，避免提示只停留在页面顶部而被忽略。 */
@Composable
fun rememberFeedback(): (String, Boolean) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text, isError ->
            if (text.isNotBlank()) {
                Toast.makeText(
                    context,
                    text,
                    if (isError || text.length > 20) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

/** 需要二次确认的操作。 */
class PendingAction(
    val title: String,
    val text: String,
    val confirmLabel: String = "确定",
    val destructive: Boolean = false,
    val action: suspend () -> Unit
)

/** 玻璃面容器：半透明底 + 细描边 + 顶部内高光，对应预览里的卡片质感。 */
/** 页面底色：纯色 + 左上薄荷、右上蓝色两团柔光，对应预览稿的 bg-glow。 */
@Composable
fun Modifier.aghBackground(): Modifier {
    val palette = LocalAghPalette.current
    return drawBehind {
        drawRect(palette.background)
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(palette.glowMint, Color.Transparent),
                center = Offset(w * 0.12f, -h * 0.08f),
                radius = w * 0.95f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(palette.glowBlue, Color.Transparent),
                center = Offset(w * 0.88f, h * 0.04f),
                radius = w * 0.85f
            )
        )
    }
}

/** 玻璃面：半透明底 + 1dp 描边 + 顶部 1dp 内高光，替代真实模糊。 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(AghDimens.cardRadius),
    color: Color = LocalAghPalette.current.glass,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAghPalette.current
    Column(
        modifier = modifier
            .clip(shape)
            .background(color, shape)
            .border(1.dp, palette.stroke, shape)
            // 顶部 1dp 内高光用绘制实现，避免占用布局高度导致内容被裁切
            .drawBehind {
                drawRect(
                    color = palette.edge,
                    size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())
                )
            },
        content = content
    )
}

/** 分组小标题，位于卡片上方。 */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LocalAghPalette.current.textSecondary,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun GroupCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) GroupLabel(title)
        GlassSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

/** 分组列表行：左标题 + 右值，可选尾部自定义控件与点击。 */
@Composable
fun GroupRow(
    label: String,
    value: String? = null,
    valueColor: Color = Color.Unspecified,
    hint: String? = null,
    divider: Boolean = true,
    compact: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalAghPalette.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
                .heightIn(min = if (compact) 44.dp else AghDimens.rowMinHeight)
                .padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
                if (hint != null) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    color = if (valueColor == Color.Unspecified) palette.textSecondary else valueColor
                )
            }
            trailing?.invoke()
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

/** 列表行左侧的薄荷色图标块，对应预览稿 .row__icon（30×30、圆角 9）。 */
@Composable
fun RowIcon(text: String) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(shape)
            .background(palette.mintSoft, shape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = palette.mint
        )
    }
}

enum class PillTone { Ok, Warn, Bad, Neutral }
/** 状态胶囊，按语义分色并带描边。 */
@Composable
fun Pill(text: String, tone: PillTone = PillTone.Neutral) {
    val palette = LocalAghPalette.current
    val fg = when (tone) {
        PillTone.Ok -> palette.mint
        PillTone.Warn -> palette.amber
        PillTone.Bad -> palette.red
        PillTone.Neutral -> palette.textSecondary
    }
    val bg = when (tone) {
        PillTone.Ok -> palette.mintSoft
        PillTone.Warn -> palette.amber.copy(alpha = 0.16f)
        PillTone.Bad -> palette.red.copy(alpha = 0.16f)
        PillTone.Neutral -> palette.glassStrong
    }
    val shape = RoundedCornerShape(50)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier = Modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, fg.copy(alpha = 0.32f), shape)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

@Composable
fun ScreenTitle(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalAghPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = palette.textPrimary
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) GroupLabel(title)
        GlassSurface(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    val palette = LocalAghPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            color = if (valueColor == Color.Unspecified) palette.textPrimary else valueColor,
            modifier = Modifier.weight(1.4f)
        )
    }
}

/** 提示条：错误用红色描边底，普通信息用薄荷色。 */
@Composable
fun NoticeText(text: String?, error: Boolean = false) {
    if (text == null) return
    val palette = LocalAghPalette.current
    val fg = if (error) palette.red else palette.mint
    val shape = RoundedCornerShape(14.dp)
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = fg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fg.copy(alpha = 0.12f), shape)
            .border(1.dp, fg.copy(alpha = 0.28f), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    )
}

/** 分段控件，用于二到三选一的模式切换。 */
@Composable
fun SegmentedControl(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAghPalette.current
    val outer = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .clip(outer)
            .background(palette.glassStrong, outer)
            .border(1.dp, palette.stroke, outer)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { (key, label) ->
            val active = key == selected
            val inner = RoundedCornerShape(9.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(inner)
                    .then(if (active) Modifier.background(palette.glassSolid, inner) else Modifier)
                    .clickable { onSelect(key) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) palette.textPrimary else palette.textSecondary
                )
            }
        }
    }
}

/**
 * 防护环：拦截率环形图，用 Canvas 画弧而不是第三方图表库，
 * 保证线宽与圆角端点能精确对齐预览。
 */
@Composable
fun GuardRing(
    percent: Float,
    centerTop: String,
    centerMain: String,
    centerBottom: String,
    modifier: Modifier = Modifier,
    size: Dp = 208.dp,
    strokeWidth: Dp = 14.dp
) {
    val palette = LocalAghPalette.current
    val ratio = percent.coerceIn(0f, 100f) / 100f
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2
            val arcSize = androidx.compose.ui.geometry.Size(
                this.size.width - stroke,
                this.size.height - stroke
            )
            drawArc(
                color = palette.ringTrack,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (ratio > 0f) {
                drawArc(
                    color = palette.mint,
                    startAngle = -90f,
                    sweepAngle = 360f * ratio,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerTop,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
            Text(
                text = centerMain,
                fontSize = 38.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Text(
                text = centerBottom,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
fun ConfirmDialog(pending: PendingAction, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pending.title) },
        text = { Text(pending.text) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                scope.launch { pending.action() }
            }) {
                Text(
                    text = pending.confirmLabel,
                    color = if (pending.destructive) MaterialTheme.colorScheme.error else Color.Unspecified
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    TextButton(
                        onClick = {
                            onSelect(key)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (key == selected) "✓  $label" else label,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                            fontWeight = if (key == selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
fun ChoiceChips(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val palette = LocalAghPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (key, text) ->
                val active = key == selected
                val shape = RoundedCornerShape(50)
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) palette.mintInk else palette.textSecondary,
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
}

@Composable
fun StatusPill(text: String, ok: Boolean) {
    Pill(text, if (ok) PillTone.Ok else PillTone.Bad)
}

/** 行尾箭头，对应预览稿的 row__chev。 */
@Composable
fun Chevron() {
    Text(
        text = "›",
        fontSize = 17.sp,
        color = LocalAghPalette.current.textTertiary
    )
}

/** 主按钮：薄荷渐变 + 深色文字，对应预览稿的 btn--primary。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false
) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(if (compact) 12.dp else 16.dp)
    Box(
        modifier = modifier
            .heightIn(min = if (compact) 40.dp else 50.dp)
            .clip(shape)
            .background(
                brush = Brush.linearGradient(listOf(Color(0xFF30BD19), Color(0xFF28A514))),
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF06170A).copy(alpha = if (enabled) 1f else 0.5f)
        )
    }
}

/** 次按钮：玻璃底 + 强描边，对应预览稿的 btn--ghost。danger 用红色描边字。 */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    danger: Boolean = false
) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(if (compact) 12.dp else 16.dp)
    val borderColor = if (danger) palette.red.copy(alpha = 0.5f) else palette.strokeStrong
    Box(
        modifier = modifier
            .heightIn(min = if (compact) 40.dp else 50.dp)
            .clip(shape)
            .background(palette.glassStrong, shape)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = (if (danger) palette.red else palette.textPrimary)
                .copy(alpha = if (enabled) 1f else 0.45f)
        )
    }
}

fun dnsModeLabel(mode: String): String = when (mode) {
    "takeover" -> "接管 53 端口"
    "passwall" -> "PassWall 前置"
    "clashfirst" -> "Clash 前置"
    "upstream" -> "DNSMasq 上游"
    "none" -> "仅面板"
    else -> mode.ifEmpty { "未知" }
}

fun channelLabel(value: String): String = when (value) {
    "beta" -> "预发布版"
    "legacy" -> "旧版本"
    else -> "正式版"
}

fun formatNumber(value: Long): String = String.format("%,d", value)

private val queryTimePattern = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})""")

fun formatQueryTime(raw: String): String {
    // AGH 返回的是 UTC 时间（结尾带 Z），换算成本地时区后只保留时分秒
    val match = queryTimePattern.find(raw.trim()) ?: return raw
    val (year, month, day, hour, minute, second) = match.destructured
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            year.toInt(), month.toInt() - 1, day.toInt(),
            hour.toInt(), minute.toInt(), second.toInt()
        )
    }
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(utc.time)
}
