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
    background = Color(0xFF0F1713),
    glass = Color(0x14C6D4CC),
    glassStrong = Color(0x24C6D4CC),
    glassSolid = Color(0xFF151F1A),
    stroke = Color(0x212A3A32),
    strokeStrong = Color(0x383A4D45),
    edge = Color(0x122A3A32),
    textPrimary = Color(0xFFE8F1EC),
    textSecondary = Color(0xFFC6D4CC),
    textTertiary = Color(0xFF8C9D94),
    mint = Color(0xFF5CC98A),
    mintDeep = Color(0xFF7AD9A1),
    mintSoft = Color(0x2E5CC98A),
    mintInk = Color(0xFF062114),
    blue = Color(0xFFA9BBB1),
    amber = Color(0xFFE3B263),
    red = Color(0xFFF07A5E),
    ringTrack = Color(0x1F2A3A32),
    glowMint = Color(0x215CC98A),
    glowBlue = Color(0x1AC6D4CC),
    bar = Color(0xC7151F1A),
    barBorder = Color(0x293A4D45)
)

private val LightPalette = AghPalette(
    dark = false,
    background = Color(0xFFF8FAF9),
    glass = Color(0xB8FFFFFF),
    glassStrong = Color(0xF2FFFFFF),
    glassSolid = Color(0xFFFFFFFF),
    stroke = Color(0x1ADFE6E1),
    strokeStrong = Color(0x33CBD6CF),
    edge = Color(0xD9FFFFFF),
    textPrimary = Color(0xFF18231D),
    textSecondary = Color(0xFF3D4C44),
    textTertiary = Color(0xFF6B7A72),
    mint = Color(0xFF2F8F57),
    mintDeep = Color(0xFF267C4A),
    mintSoft = Color(0xFFE2F2E8),
    mintInk = Color(0xFFFFFFFF),
    blue = Color(0xFF4B5B52),
    amber = Color(0xFFA56508),
    red = Color(0xFFC0432C),
    ringTrack = Color(0x1ADFE6E1),
    glowMint = Color(0x242F8F57),
    glowBlue = Color(0x1F2F8F57),
    bar = Color(0xA8FFFFFF),
    barBorder = Color(0xE6FFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5CC98A),
    onPrimary = Color(0xFF062114),
    primaryContainer = Color(0xFF223129),
    onPrimaryContainer = Color(0xFF7AD9A1),
    background = Color(0xFF0F1713),
    onBackground = Color(0xFFE8F1EC),
    surface = Color(0xFF151F1A),
    onSurface = Color(0xFFE8F1EC),
    surfaceVariant = Color(0xFF1A2620),
    onSurfaceVariant = Color(0xFFA9BBB1),
    outline = Color(0xFF3A4D45),
    error = Color(0xFFF07A5E),
    onError = Color(0xFF2B0A0A)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F8F57),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE2F2E8),
    onPrimaryContainer = Color(0xFF18231D),
    background = Color(0xFFF8FAF9),
    onBackground = Color(0xFF18231D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18231D),
    surfaceVariant = Color(0xFFF3F7F5),
    onSurfaceVariant = Color(0xFF4B5B52),
    outline = Color(0xFFCBD6CF),
    error = Color(0xFFC0432C),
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
