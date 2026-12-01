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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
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
            // 胶囊只保留描边，内部完全透明，页面背景直接透出来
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
    var index by remember { mutableStateOf(0) }

    // 背景铺满整屏（含底部导航区域），否则底部栏下方会露出窗口底色形成一条黑边
    Box(Modifier.fillMaxSize().aghBackground()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                Box(Modifier.navigationBarsPadding()) { GlassTabBar(index) { index = it } }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (index) {
                    0 -> OverviewScreen(client, onLogout)
                    1 -> LogsScreen(client)
                    2 -> RulesScreen(client)
                    3 -> SettingsScreen(client)
                    else -> MoreScreen(client, onLogout)
                }
            }
        }
    }
}
