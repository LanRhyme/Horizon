package top.lanrhyme.horizon

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

private val sleepDelays = listOf(0, 15, 30, 60, 120)
private val sleepLabels = listOf("关闭", "15 分钟", "30 分钟", "1 小时", "2 小时")

@Composable
fun MemorySettings(b: Browser) {
    var confirm by remember { mutableStateOf(false) }
    val count = b.sleepCount
    val canSleep = count > 0 && !b.checkingTabs
    val summary = when {
        b.checkingTabs -> "正在检查媒体和表单状态…"
        b.downloads.busy -> "文件保存完成后可用"
        count == 0 -> "暂无可休眠的后台标签"
        else -> "有 $count 个候选网页，跳过正在播放媒体或有表单输入的页面"
    }
    RevoSettingGroup("后台标签 · 所有空间") {
        item {
            RevoSettingDropdown("自动休眠", sleepLabels, sleepDelays.indexOf(b.sleepMinutes),
                { b.setSleepDelay(sleepDelays[it]) }, summary = "闲置后释放内存，保留固定、隐私和分屏标签",
                icon = { Icon(Icons.Rounded.Bedtime, null) })
        }
        item {
            RevoSettingItem("释放内存", summary = summary,
                icon = { Icon(Icons.Rounded.Memory, null) },
                trailing = { RevoTextButton({ confirm = true }, enabled = canSleep) { Text("立即休眠") } })
        }
    }
    if (confirm) RevoConfirmDialog("休眠后台标签？",
        "将检查所有空间中的 $count 个候选网页。下次打开时会尝试恢复浏览位置，网页的临时内容可能丢失。",
        "休眠", "取消", { confirm = false; b.sleepBackground() }, { confirm = false }, confirmEnabled = canSleep)
}

@Composable
fun TabManagerPanel(b: Browser) {
    val page = b.tab
    val others = b.closeOthersCount
    val privateCount = b.workspace.tabs.count { it.privateMode }
    var clearPrivate by remember { mutableStateOf(false) }
    var confirm by remember(page) { mutableStateOf(false) }
    val c = RevoTheme.colors
    RevoSettingsScrollContainer(backgroundColor = c.bg, horizontalAlignment = Alignment.Start,
        contentPadding = PaddingValues(bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth().background(c.accent.copy(alpha = .10f), RevoTheme.current.smoothCardShape)
            .padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            TabCounter("全部标签", b.workspace.tabs.size)
            TabCounter("运行中", b.awakeCount)
            TabCounter("已休眠", b.workspace.tabs.count { it.sleeping })
        }
        RevoSettingGroup("当前空间 · ${page.space.name}") {
            if (page.url.webUrl().isNotBlank() && !page.url.isAccountFlow()) item {
                RevoSettingNavigation("复制当前标签页", b::duplicateTab,
                    icon = { Icon(Icons.Rounded.ContentCopy, null) })
            }
            item {
                RevoSettingNavigation("关闭其他标签页", { confirm = true }, enabled = others > 0,
                    summary = if (page.privateMode) "仅关闭未固定的隐私标签" else "仅关闭未固定的普通标签",
                    badge = others.toString(), icon = { Icon(Icons.Rounded.LayersClear, null) })
            }
        }
        if (privateCount > 0) RevoSettingGroup("隐私浏览 · 所有空间") {
            item {
                RevoSettingNavigation("关闭全部隐私标签", { clearPrivate = true }, badge = privateCount.toString(),
                    icon = { Icon(Icons.Rounded.VisibilityOff, null) })
            }
        }
        MemorySettings(b)
        if (!page.privateMode) RecentlyClosed(b)
    }
    if (clearPrivate) RevoConfirmDialog("关闭全部隐私标签？",
        "这会关闭所有空间中的 $privateCount 个隐私标签，包括已固定的隐私标签，关闭后无法恢复。",
        "全部关闭", "取消", { clearPrivate = false; b.closePrivateTabs() },
        { clearPrivate = false }, isDestructive = true)
    if (confirm) {
        val detail = if (page.privateMode) "关闭的隐私标签无法恢复。"
            else "最近关闭最多保留 10 个网址，未提交的编辑内容会丢失。"
        RevoConfirmDialog("关闭其他 $others 个标签页？",
            "将保留当前页、分屏中的网页和固定标签。$detail",
            "关闭标签", "取消", { confirm = false; b.closeOthers() }, { confirm = false },
            isDestructive = true, confirmEnabled = others > 0)
    }
}

@Composable
private fun TabCounter(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RevoAnimatedNumber(count, color = RevoTheme.colors.accent,
            style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, fontFeatureSettings = "tnum"))
        Text(label, fontSize = 12.sp, color = RevoTheme.colors.subText)
    }
}

@Composable
private fun RecentlyClosed(b: Browser) {
    val entries = b.closed.toList()
    RevoSettingGroup("最近关闭") {
        if (entries.isEmpty()) item {
            RevoSettingItem("暂无关闭的普通网页", summary = "本次浏览中关闭的网页会显示在这里",
                icon = { Icon(Icons.Rounded.History, null) })
        }
        entries.forEachIndexed { index, entry ->
            val (link, space) = entry
            item(index) {
                LinkRow(link, { b.restoreClosed(entry) }) {
                    if (space != b.tab.space) RevoBadge(space.name, Modifier.widthIn(max = 86.dp), dense = true)
                    ChromeAction(Icons.Rounded.Restore, "恢复此标签") { b.restoreClosed(entry) }
                }
            }
        }
    }
}
