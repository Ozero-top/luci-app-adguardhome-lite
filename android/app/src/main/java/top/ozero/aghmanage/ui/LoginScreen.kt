package top.ozero.aghmanage.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.ozero.aghmanage.data.Profile

@Composable
fun LoginScreen(
    initial: Profile,
    onClientOnly: () -> Unit = {},
    onLogin: suspend (Profile) -> Unit
) {
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var https by remember { mutableStateOf(initial.https) }
    var user by remember { mutableStateOf(initial.user) }
    var pass by remember { mutableStateOf(initial.pass) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val palette = LocalAghPalette.current

    fun submit() {
        if (busy) return
        val target = Profile(
            host = host.trim(),
            port = port.toIntOrNull() ?: 80,
            https = https,
            user = user.trim(),
            pass = pass
        )
        if (target.host.isEmpty()) {
            error = "请填写路由器地址"
            return
        }
        error = null
        busy = true
        scope.launch {
            try {
                onLogin(target)
            } catch (e: Exception) {
                error = e.message ?: "连接失败"
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .aghBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AghDimens.gutter),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        LoginHero()

        GlassSurface(Modifier.fillMaxWidth()) {
            LoginFieldRow(
                label = "路由器地址",
                value = host,
                onValueChange = { host = it },
                placeholder = "192.168.1.1"
            )
            LoginFieldRow(
                label = "端口",
                value = port,
                onValueChange = { port = it },
                numeric = true
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AghDimens.rowMinHeight)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "使用 HTTPS",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = https, onCheckedChange = { https = it })
            }
        }

        Spacer(Modifier.height(20.dp))
        GroupLabel("登录凭据")
        GlassSurface(Modifier.fillMaxWidth()) {
            LoginFieldRow(
                label = "用户名",
                value = user,
                onValueChange = { user = it }
            )
            LoginFieldRow(
                label = "密码",
                value = pass,
                onValueChange = { pass = it },
                password = true,
                divider = false
            )
        }

        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = palette.red,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = if (busy) "连接中…" else "连接路由器",
            enabled = !busy,
            onClick = { submit() },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        GhostButton(
            text = "仅使用手机端过滤",
            onClick = onClientOnly,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "凭据保存在系统加密存储中，仅用于登录路由器 LuCI。",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, start = 8.dp, end = 8.dp, bottom = 24.dp)
        )
    }
}

/** 顶部品牌区：渐变图标 + 居中标题与说明，对应预览稿的 login-hero。 */
@Composable
private fun LoginHero() {
    val palette = LocalAghPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp, bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppMark()
        Text(
            text = "AGHTools 管理器",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.8).sp,
            color = palette.textPrimary,
            modifier = Modifier.padding(top = 16.dp)
        )
        Text(
            text = "连接局域网路由器，管理 DNS 过滤、查询日志与内核",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 6.dp)
                .widthIn(max = 260.dp)
        )
    }
}

/** 应用图标：森林渐变圆角块 + 亮绿盾牌勾选，与预览稿的 app-mark 一致。 */
@Composable
private fun AppMark() {
    val shape = RoundedCornerShape(20.dp)
    val glow = Color(0x6130BD19)
    Box(
        modifier = Modifier
            .size(72.dp)
            .shadow(18.dp, shape, ambientColor = glow, spotColor = glow)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF24563B), Color(0xFF1B412D)))),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(36.dp)) {
            val scale = size.minDimension / 24f
            fun pt(x: Float, y: Float) = Offset(x * scale, y * scale)
            val shield = Path().apply {
                moveTo(pt(12f, 3f).x, pt(12f, 3f).y)
                lineTo(pt(4.5f, 6f).x, pt(4.5f, 6f).y)
                lineTo(pt(4.5f, 11.5f).x, pt(4.5f, 11.5f).y)
                cubicTo(
                    pt(4.5f, 15.9f).x, pt(4.5f, 15.9f).y,
                    pt(7.6f, 19.7f).x, pt(7.6f, 19.7f).y,
                    pt(12f, 21f).x, pt(12f, 21f).y
                )
                cubicTo(
                    pt(16.4f, 19.7f).x, pt(16.4f, 19.7f).y,
                    pt(19.5f, 15.9f).x, pt(19.5f, 15.9f).y,
                    pt(19.5f, 11.5f).x, pt(19.5f, 11.5f).y
                )
                lineTo(pt(19.5f, 6f).x, pt(19.5f, 6f).y)
                lineTo(pt(12f, 3f).x, pt(12f, 3f).y)
                close()
            }
            val check = Path().apply {
                moveTo(pt(8.8f, 12.2f).x, pt(8.8f, 12.2f).y)
                lineTo(pt(11f, 14.4f).x, pt(11f, 14.4f).y)
                lineTo(pt(15.2f, 9.8f).x, pt(15.2f, 9.8f).y)
            }
            val stroke = Stroke(
                width = 1.8f * scale,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            val ink = Color(0xFF30BD19)
            drawPath(shield, ink, style = stroke)
            drawPath(check, ink, style = stroke)
        }
    }
}

/** 登录表单行：左侧标签 + 右侧右对齐输入，对应预览稿的 row。 */
@Composable
private fun LoginFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    divider: Boolean = true,
    numeric: Boolean = false,
    password: Boolean = false,
    placeholder: String? = null
) {
    val palette = LocalAghPalette.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AghDimens.rowMinHeight)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary
            )
            BasicTextField(
                value = value,
                onValueChange = { input ->
                    onValueChange(if (numeric) input.filter { it.isDigit() }.take(5) else input)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = palette.textPrimary,
                    textAlign = TextAlign.End
                ),
                cursorBrush = SolidColor(palette.mint),
                visualTransformation = if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = when {
                        numeric -> KeyboardType.Number
                        password -> KeyboardType.Password
                        else -> KeyboardType.Text
                    }
                ),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textTertiary
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier.weight(1f)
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
