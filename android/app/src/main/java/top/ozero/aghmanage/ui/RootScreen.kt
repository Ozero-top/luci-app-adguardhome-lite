package top.ozero.aghmanage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.ozero.aghmanage.data.AghClient

private class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("概览", Icons.Filled.Home),
    Tab("日志", Icons.AutoMirrored.Filled.List),
    Tab("规则", Icons.Filled.CheckCircle),
    Tab("设置", Icons.Filled.Settings),
    Tab("更多", Icons.Filled.MoreVert)
)

/** 悬浮玻璃胶囊导航，脱离内容流，让页面底部内容可以从胶囊下方穿过。 */
@Composable
private fun GlassTabBar(index: Int, onSelect: (Int) -> Unit) {
    val palette = LocalAghPalette.current
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(shape)
            // 磨砂半透明底：半透明深色压住穿过来的内容，再叠一层从顶到底变淡的高光，
            // 既有玻璃质感，又能保证图标和文字在内容滚动时清晰可见
            .background(palette.background.copy(alpha = 0.78f), shape)
            .background(Brush.verticalGradient(listOf(palette.glassStrong, palette.glass)), shape)
            .border(1.dp, palette.barBorder, shape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { i, tab ->
            val active = i == index
            val itemShape = RoundedCornerShape(26.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(itemShape)
                    .then(if (active) Modifier.background(palette.mintSoft, itemShape) else Modifier)
                    .clickable { onSelect(i) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    modifier = Modifier.size(20.dp),
                    tint = if (active) palette.mint else palette.textSecondary
                )
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) palette.mint else palette.textSecondary
                )
            }
        }
    }
}

@Composable
fun RootScreen(client: AghClient, onLogout: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()

    // 背景铺满整屏（含底部导航区域）；胶囊悬浮在最上层，内容直接从胶囊下方穿过，
    // 底部不再由 Scaffold 预留一条空的底色带
    Box(Modifier.fillMaxSize().aghBackground()) {
        // 用 Pager 承载页面，左右滑动即可切换导航，点击胶囊则平滑滚动到对应页
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> OverviewScreen(client, onLogout)
                1 -> LogsScreen(client)
                2 -> RulesScreen(client)
                3 -> SettingsScreen(client)
                else -> MoreScreen(client, onLogout)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            GlassTabBar(pagerState.currentPage) { i ->
                scope.launch { pagerState.animateScrollToPage(i) }
            }
        }
    }
}
