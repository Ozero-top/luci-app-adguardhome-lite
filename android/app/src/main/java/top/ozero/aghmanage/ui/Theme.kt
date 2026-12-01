package top.ozero.aghmanage.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 玻璃面语义色板。Material 色板只喂标准控件，卡片/描边/三级文字这些
 * 需要精确控制透明度的取值单独走这里，避免在页面里散落魔法色值。
 */
@Immutable
data class AghPalette(
    val dark: Boolean,
    val background: Color,
    val glass: Color,
    val glassStrong: Color,
    val glassSolid: Color,
    val stroke: Color,
    val strokeStrong: Color,
    val edge: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val mint: Color,
    val mintDeep: Color,
    val mintSoft: Color,
    val mintInk: Color,
    val blue: Color,
    val amber: Color,
    val red: Color,
    val ringTrack: Color,
    /** 页面顶部的两团柔光，对应预览稿的 bg-glow。 */
    val glowMint: Color,
    val glowBlue: Color,
    /** 悬浮导航底色：比卡片更实，避免内容透上来。 */
    val bar: Color,
    val barBorder: Color
)

private val DarkPalette = AghPalette(
    dark = true,
    background = Color(0xFF0A0E14),
    glass = Color(0x14FFFFFF),
    glassStrong = Color(0x24FFFFFF),
    glassSolid = Color(0xFF232A33),
    stroke = Color(0x21FFFFFF),
    strokeStrong = Color(0x38FFFFFF),
    edge = Color(0x12FFFFFF),
    textPrimary = Color(0xFFF2F6F9),
    textSecondary = Color(0xBDF2F6F9),
    textTertiary = Color(0x7AF2F6F9),
    mint = Color(0xFF3DF0AE),
    mintDeep = Color(0xFF17C98B),
    mintSoft = Color(0x2E3DF0AE),
    mintInk = Color(0xFF04231A),
    blue = Color(0xFF7DB4FF),
    amber = Color(0xFFFFCB63),
    red = Color(0xFFFF8B8B),
    ringTrack = Color(0x1FFFFFFF),
    glowMint = Color(0x212FE3A1),
    glowBlue = Color(0x1A5A8CFF),
    bar = Color(0xC722272E),
    barBorder = Color(0x29FFFFFF)
)

private val LightPalette = AghPalette(
    dark = false,
    background = Color(0xFFECEEE9),
    glass = Color(0xB8FFFFFF),
    glassStrong = Color(0xF2FFFFFF),
    glassSolid = Color(0xFFFFFFFF),
    stroke = Color(0x1A000000),
    strokeStrong = Color(0x33000000),
    edge = Color(0xD9FFFFFF),
    textPrimary = Color(0xFF0B1015),
    textSecondary = Color(0xA30B1015),
    textTertiary = Color(0x6B0B1015),
    mint = Color(0xFF0FAE7B),
    mintDeep = Color(0xFF0A8F65),
    mintSoft = Color(0x240FAE7B),
    mintInk = Color(0xFFFFFFFF),
    blue = Color(0xFF2B6FE0),
    amber = Color(0xFFA86A00),
    red = Color(0xFFC33A34),
    ringTrack = Color(0x1A000000),
    glowMint = Color(0x290FAE7B),
    glowBlue = Color(0x1F2B6FE0),
    bar = Color(0xA8FFFFFF),
    barBorder = Color(0xE6FFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3DF0AE),
    onPrimary = Color(0xFF04231A),
    primaryContainer = Color(0x2E3DF0AE),
    onPrimaryContainer = Color(0xFF9BF7D6),
    background = Color(0xFF0A0E14),
    onBackground = Color(0xFFF2F6F9),
    surface = Color(0xFF232A33),
    onSurface = Color(0xFFF2F6F9),
    surfaceVariant = Color(0xFF2C333D),
    onSurfaceVariant = Color(0xBDF2F6F9),
    outline = Color(0x38FFFFFF),
    error = Color(0xFFFF8B8B),
    onError = Color(0xFF2B0A0A)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0FAE7B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0x240FAE7B),
    onPrimaryContainer = Color(0xFF0A8F65),
    background = Color(0xFFECEEE9),
    onBackground = Color(0xFF0B1015),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B1015),
    surfaceVariant = Color(0xFFF7F8F5),
    onSurfaceVariant = Color(0xA30B1015),
    outline = Color(0x33000000),
    error = Color(0xFFC33A34),
    onError = Color(0xFFFFFFFF)
)

/** 33sp 大标题 + 15sp 行标题，比 Material 默认更接近 HIG 的排版节奏。 */
private val AghTypography = Typography().copy(
    headlineLarge = TextStyle(
        fontSize = 33.sp,
        lineHeight = 39.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 11.5.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

/** 8dp 栅格上的少量尺寸常量，页面里直接引用避免各写一套。 */
object AghDimens {
    val cardRadius = 18.dp
    val heroRadius = 26.dp
    val rowMinHeight = 50.dp
    val gutter = 20.dp
    val groupGap = 22.dp
    // 悬浮胶囊导航占位：列表底部留白，让最后一条内容能滚出胶囊区域
    val navClearance = 96.dp
}

val LocalAghPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun AghTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(
        LocalAghPalette provides palette,
        // 玻璃面是普通 Column，没有 Surface 提供内容色，未显式指定颜色的 Text 会退回
        // Color.Black；这里统一注入，保证默认文字跟随主题
        LocalContentColor provides palette.textPrimary
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AghTypography,
            content = content
        )
    }
}
