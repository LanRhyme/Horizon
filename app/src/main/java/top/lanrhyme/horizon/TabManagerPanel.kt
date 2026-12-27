package top.lanrhyme.horizon

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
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
                icon = { Icon(Tabler.Moon, null) })
        }
        item {
            RevoSettingItem("释放内存", summary = summary,
                icon = { Icon(Tabler.Cpu, null) },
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
    val duplicates = duplicateTabs(b.tabs, page, b.split)
    var pending by remember(page) { mutableStateOf<List<Pair<Tab, String>>>(emptyList()) }
    val privateCount = b.workspace.tabs.count { it.privateMode }
    var clearPrivate by remember { mutableStateOf(false) }
    var confirm by remember(page) { mutableStateOf(false) }
    val c = RevoTheme.colors
    RevoSettingsScrollContainer(backgroundColor = c.bg, horizontalAlignment = Alignment.Start,
        contentPadding = PaddingValues(bottom = 14.dp)) {
        TabOverview(b)
        RevoSettingGroup("当前空间 · ${page.space.name}") {
            if (page.url.webUrl().isNotBlank() && !page.url.isAccountFlow()) item {
                RevoSettingNavigation("复制当前标签页", b::duplicateTab,
                    icon = { Icon(Tabler.Copy, null) })
            }
            item {
                RevoSettingNavigation("整理重复标签", { pending = duplicates.map { it to it.url } },
                    enabled = duplicates.isNotEmpty() && !b.checkingDuplicates && !b.downloads.busy,
                    summary = when {
                        b.checkingDuplicates -> "正在检查表单状态…"
                        b.downloads.busy -> "文件保存完成后可用"
                        duplicates.isEmpty() -> "没有可合并的重复标签"
                        else -> "保留正在浏览、固定或最近使用的标签"
                    }, badge = duplicates.size.toString(), icon = { Icon(Tabler.BoxMultiple, null) })
            }
            item {
                RevoSettingNavigation("关闭其他标签页", { confirm = true }, enabled = others > 0,
                    summary = if (page.privateMode) "仅关闭未固定的隐私标签" else "仅关闭未固定的普通标签",
                    badge = others.toString(), icon = { Icon(Tabler.StackX, null) })
            }
        }
        if (privateCount > 0) RevoSettingGroup("隐私浏览 · 所有空间") {
            item {
                RevoSettingNavigation("关闭全部隐私标签", { clearPrivate = true }, badge = privateCount.toString(),
                    icon = { Icon(Tabler.EyeOff, null) })
            }
        }
        MemorySettings(b)
        if (!page.privateMode) RecentlyClosed(b)
    }
    if (pending.isNotEmpty()) {
        val privacy = if (page.privateMode) "关闭的隐私标签无法恢复。" else "最近关闭最多保留 10 个网址。"
        RevoConfirmDialog("整理 ${pending.size} 个重复标签？",
            "只整理当前空间内相同模式和网址的标签，跳过分屏、固定、休眠、媒体和有表单输入的网页。$privacy",
            "整理", "取消", { b.closeDuplicates(pending); pending = emptyList() },
            { pending = emptyList() }, confirmEnabled = !b.downloads.busy)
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
private fun TabOverview(b: Browser) {
    val c = RevoTheme.colors
    val total = b.workspace.tabs.size
    val awake = b.awakeCount
    val asleep = b.workspace.tabs.count { it.sleeping }
    val fraction by animateFloatAsState(awake.toFloat() / total.coerceAtLeast(1),
        RevoTheme.motion.timing(320), label = "runningTabs")
    val shape = RevoTheme.current.smoothCardShape
    Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(
        listOf(lerp(c.panel, c.accent, .14f), lerp(c.panel, b.look.scene.seed, .045f))))
        .glassBorder(shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Tabler.Stack2, null, Modifier.size(18.dp), tint = c.accent)
            Text("所有空间", Modifier.weight(1f), color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("运行中  ${(awake * 100 / total.coerceAtLeast(1))}%", color = c.subText, fontSize = 12.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.accent.copy(.13f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(c.accent, CircleShape))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            TabCounter("全部标签", total)
            TabCounter("运行中", awake)
            TabCounter("已休眠", asleep)
        }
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
                icon = { Icon(Tabler.History, null) })
        }
        entries.forEachIndexed { index, entry ->
            val (link, space) = entry
            item(index) {
                LinkRow(link, { b.restoreClosed(entry) }) {
                    if (space != b.tab.space) RevoBadge(space.name, Modifier.widthIn(max = 86.dp), dense = true)
                    ChromeAction(Tabler.Restore, "恢复此标签") { b.restoreClosed(entry) }
                }
            }
        }
    }
}
