package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import top.reverienook.revo.ui.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val defaultSites = listOf(
    Link("GitHub", "https://github.com"),
    Link("哔哩哔哩", "https://www.bilibili.com"),
    Link("知乎", "https://www.zhihu.com"),
    Link("维基百科", "https://zh.wikipedia.org"),
    Link("YouTube", "https://www.youtube.com"),
    Link("Reddit", "https://www.reddit.com"),
    Link("微博", "https://m.weibo.cn"),
    Link("豆瓣", "https://www.douban.com")
)

// Keep the start page local to this space. In particular, don't show account
// redirects, private tabs, or a list of the user's browsing history.
internal fun recentPages(tabs: List<Tab>, current: Tab): List<Tab> {
    if (current.privateMode) return emptyList()
    return tabs.asSequence().filter { it != current && it.space == current.space && !it.privateMode &&
        it.url.webUrl().isNotBlank() && !it.url.isAccountFlow() }
        .sortedByDescending { it.lastUsed }.distinctBy { it.url.pageKey() }.take(2).toList()
}

// On narrow windows keep a comfortable touch target, even with larger text.
internal fun shortcutColumns(widthDp: Float, fontScale: Float, preference: Int = 0): Int {
    if (preference in 1..3) {
        val fit = (widthDp / (62f * fontScale.coerceIn(1f, 1.45f))).toInt().coerceAtLeast(2)
        return minOf(2 + preference, fit)
    }
    val cell = 72f * fontScale.coerceIn(1f, 1.35f)
    return when {
        widthDp >= 8 * cell -> 8
        widthDp >= 4 * cell || widthDp >= 266f && fontScale <= 1.15f -> 4
        widthDp >= 180f -> 3
        else -> 2
    }
}

@Composable
fun Home(b: Browser, wide: Boolean, bottomInset: Dp) {
    val look = b.look
    val c = RevoTheme.colors
    val privateMode = b.tab.privateMode
    val ink = if (!look.wallpaper) c.text else if (RevoTheme.current.dark) Color(0xfff4f7ff) else Color(0xff1b2c45)
    val recent by remember(b) {
        derivedStateOf { if (look.showRecent) recentPages(b.tabs, b.tab) else emptyList() }
    }
    RevoGlassHost(Modifier.fillMaxSize().background(c.bg), background = {
        if (look.wallpaper) Landscape(look.scene, Modifier.fillMaxSize())
    }) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = bottomInset)) {
            // Dense portrait layout keeps the quick actions above the floating bar at large text sizes.
            val short = maxHeight < 410.dp
            val compact = short || maxHeight < 540.dp && LocalDensity.current.fontScale > 1.15f
            val spacing = when {
                compact -> 14.dp
                maxHeight < 600.dp -> 20.dp
                wide -> 34.dp
                else -> 28.dp
            }
            val gutter = if (maxWidth < 375.dp) 12.dp else if (wide) 26.dp else 18.dp
            val width = (maxWidth - gutter * 2).coerceIn(1.dp, 692.dp)
            val columns = shortcutColumns(if (look.siteColumns == 0) width.value else minOf(width.value, 384f),
                LocalDensity.current.fontScale, look.siteColumns)
            val contentWidth = if (columns == 8) width else minOf(width, 384.dp)
            val footerHeight = if (compact) 50.dp else if (wide) 72.dp else 54.dp
            val bodyHeight = (maxHeight - footerHeight).coerceAtLeast(0.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.width(contentWidth).heightIn(min = bodyHeight).padding(vertical = if (compact) 10.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically)) {
                    when {
                        privateMode -> PrivateIntro(ink)
                        look.clock -> Column(Modifier.homeEntrance(0), horizontalAlignment = Alignment.CenterHorizontally) {
                            HomeClock(look, ink, contentWidth)
                        }
                        look.wordmark && (!short || !look.shortcuts) -> Wordmark(ink, wide)
                    }
                    if (b.compact) {
                        RevoGlassCard(Modifier.widthIn(max = 490.dp).fillMaxWidth(), shape = CircleShape,
                            glass = RevoGlass.Bar, maxOffset = 0.dp) {
                            Row(Modifier.fillMaxWidth().height(50.dp).clickable { b.panel = Panel.Search }
                                .padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Tabler.Search, null, tint = c.icon)
                                Text("搜索或输入网址", color = c.text)
                            }
                        }
                    }
                    if (!privateMode && look.shortcuts) {
                        val maximum = (contentWidth / columns - 8.dp).coerceAtLeast(32.dp)
                        val base = (contentWidth / columns - 20.dp).coerceIn(42.dp, if (compact) 44.dp else 54.dp)
                        val size = minOf(maximum, base + ((look.iconSize - 1) * 8).dp)
                        Shortcuts(b, ink, columns, size)
                    }
                    if (!privateMode && look.showQuickTools) QuickTools(b)
                    if (recent.isNotEmpty()) RecentLinks(b, recent, contentWidth, ink)
                }
                StartPageFooter(b, ink, footerHeight)
            }
        }
    }
}

@Composable
private fun Wordmark(ink: Color, wide: Boolean) {
    Row(Modifier.homeEntrance(0), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizonSymbol(if (wide) 46.dp else 38.dp, ink)
        Text("Horizon", fontSize = if (wide) 39.sp else 33.sp, color = ink, fontWeight = FontWeight.Medium,
            letterSpacing = (-1.4).sp, maxLines = 1)
    }
}

@Composable
private fun PrivateIntro(ink: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 380.dp).homeEntrance(0)) {
        Icon(Tabler.EyeOff, null, Modifier.size(42.dp), tint = ink)
        Text("隐私浏览", Modifier.padding(vertical = 12.dp), color = ink, fontSize = 26.sp, fontWeight = FontWeight.Medium)
        Text("隐私标签不会写入历史记录，也不会同步到其他设备。", color = ink.copy(.80f),
            textAlign = TextAlign.Center, fontSize = 15.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun Shortcuts(b: Browser, ink: Color, columns: Int, size: Dp) {
    val bookmarks = b.library.bookmarks.links
    val essential = b.workspace.essentials
    val fill = b.look.fillShortcuts
    val hidden = b.workspace.hiddenSites
    val sites = remember(bookmarks, essential, fill, hidden) {
        shortcutSites(essential, bookmarks, fill, hidden)
    }
    var selected by remember { mutableStateOf<Link?>(null) }
    var adding by remember { mutableStateOf(false) }
    val tiles = if (sites.size < 8) sites + listOf(null) else sites
    val shape = when (b.look.iconShape) {
        1 -> RevoSmoothCornerShape(size * .16f)
        2 -> CircleShape
        else -> RevoSmoothCornerShape(size * .34f)
    }
    val showLabels = b.look.siteLabels
    val tile = if (RevoTheme.current.dark) Color(0xff2b364d) else Color.White
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        tiles.chunked(columns).forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth(row.size.toFloat() / columns).homeEntrance(35 + index * 20), horizontalArrangement = Arrangement.Center) {
                row.forEach { link ->
                    key(link?.url) {
                        val longClick = link?.let { site -> { selected = site } }
                        val name = link?.title ?: "添加网站"
                        val label = if (showLabels) Modifier else Modifier.semantics { contentDescription = name }
                        Column(Modifier.weight(1f).heightIn(min = 48.dp).then(label).siteAction(shape, longClick) {
                            if (link == null) adding = true else b.openSite(link)
                        },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.padding(top = 5.dp).size(size).shadow(4.dp, shape,
                                ambientColor = Color.Black.copy(.17f), spotColor = Color.Black.copy(.19f))
                                .background(tile.copy(.93f)).glassBorder(shape), Alignment.Center) {
                                if (link == null) Icon(Tabler.Plus, null, Modifier.size(size * .5f), tint = ink)
                                else SiteMark(link.url, size * .55f)
                            }
                            if (showLabels) Text(name, Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp), color = ink,
                                fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    selected?.let { link -> ShortcutActions(b, link) { selected = null } }
    if (adding) SiteEditor(b.workspace, null) { adding = false }
}

@Composable
private fun QuickTools(b: Browser) {
    val c = RevoTheme.colors
    val shape = RevoTheme.corners.smoothShape(20.dp)
    val fontScale = LocalDensity.current.fontScale
    RevoGlassCard(Modifier.widthIn(max = 414.dp).fillMaxWidth().homeEntrance(90), shape = shape,
        glass = RevoGlass.Bar, maxOffset = 0.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val vertical = maxWidth.value < 310 * fontScale
            @Composable fun RowScope.Shortcut(icon: ImageVector, title: String, panel: Panel, count: Int = 0) {
                val label = if (count == 0) title else if (panel == Panel.Reading) "稍后读，$count 个未读" else "下载，$count 个进行中"
                val target = Modifier.weight(1f).clip(shape).revoHover(shape = shape)
                    .clickable(onClickLabel = label) { b.panel = panel }
                    .heightIn(min = 50.dp).padding(vertical = 6.dp)
                @Composable fun Symbol() {
                    Box {
                        Icon(icon, null, Modifier.size(19.dp), tint = c.accent)
                        if (count > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)
                            .size(7.dp).background(c.accent, CircleShape).border(1.dp, c.bg, CircleShape))
                    }
                }
                @Composable fun Label() {
                    Text(title, fontWeight = FontWeight.Medium, color = c.text, fontSize = 13.sp,
                        lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (vertical) Column(target, horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                    Symbol()
                    Label()
                } else Row(target, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
                    Symbol()
                    Label()
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Shortcut(Tabler.Book, "稍后读", Panel.Reading, b.readingList.unread)
                VerticalDivider(Modifier.height(18.dp), color = c.hairline)
                Shortcut(Tabler.History, "历史", Panel.History)
                VerticalDivider(Modifier.height(18.dp), color = c.hairline)
                Shortcut(Tabler.Download, "下载", Panel.Downloads, b.downloads.activeCount)
            }
        }
    }
}

// Drop repeated site branding only when the shorter labels still identify
// distinct pages. Accessibility keeps the original titles.
internal fun recentLabels(titles: List<String>): List<String> {
    val short = titles.map { it.substringBefore(" · ").substringBefore(" - ").trim().ifBlank { it } }
    return if (short.distinct().size == titles.size) short else titles
}

@Composable
private fun RecentLinks(b: Browser, pages: List<Tab>, available: Dp, ink: Color) {
    val c = RevoTheme.colors
    val stacked = available < 336.dp || LocalDensity.current.fontScale > 1.25f
    val labels = recentLabels(pages.map { it.caption })
    val shape = RevoTheme.corners.smoothShape(18.dp)
    @Composable fun Page(index: Int, page: Tab, modifier: Modifier) {
        RevoGlassCard(modifier, shape = shape, glass = RevoGlass.Bar, maxOffset = 0.dp) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClickLabel = "继续浏览") { b.select(page) }
                .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                SiteMark(page.url, 26.dp)
                Column(Modifier.weight(1f)) {
                    Text(labels[index], Modifier.clearAndSetSemantics { contentDescription = page.caption },
                        color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(page.url.toUri().host.orEmpty().removePrefix("www."), color = c.subText,
                        fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (stacked || pages.size == 1 || available >= 430.dp) {
                    Icon(Tabler.ArrowUpRight, null, Modifier.size(16.dp), tint = c.icon)
                }
            }
        }
    }
    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().homeEntrance(125)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).revoHover(shape = shape)
            .clickable { b.panel = Panel.Tabs }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("继续浏览", Modifier.weight(1f), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("全部标签", color = ink.copy(.8f), fontSize = 12.sp)
            Icon(Tabler.ChevronRight, null, Modifier.size(15.dp), tint = ink.copy(.8f))
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.forEachIndexed { i, page -> Page(i, page, Modifier.fillMaxWidth()) }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pages.forEachIndexed { i, page -> Page(i, page, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun StartPageFooter(b: Browser, ink: Color, height: Dp) {
    val foreground = if (b.look.wallpaper && b.look.scene != Scene.Tide) Color.White else ink
    Row(Modifier.fillMaxWidth().height(height).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (!b.tab.privateMode && b.look.showReport) {
            Row(Modifier.weight(1f, fill = false).heightIn(min = 44.dp).clip(CircleShape)
                .revoHover(shape = CircleShape).clickable(onClickLabel = "隐私报告") { b.panel = Panel.Privacy }
                .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Tabler.Shield, null, Modifier.size(17.dp), tint = foreground.copy(.86f))
                val status = when {
                    !b.tracking -> "跟踪保护已关闭"
                    b.blockedRequests == 0 -> "跟踪保护已开启"
                    else -> "本次已拦截 ${b.blockedRequests} 个跟踪请求"
                }
                Text(status, color = foreground.copy(.86f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else Spacer(Modifier.weight(1f))
        ChromeAction(Tabler.Pencil, "编辑起始页", size = 44.dp, tint = foreground) { b.panel = Panel.Customize }
    }
}

@Composable
private fun HomeClock(look: BrowserLook, ink: Color, width: Dp) {
    val seconds = look.showSeconds
    val hour24 = look.hour24
    val time = remember(hour24, seconds) {
        DateTimeFormatter.ofPattern((if (hour24) "HH:mm" else "h:mm") + (if (seconds) ":ss" else ""))
    }
    val date = remember { DateTimeFormatter.ofPattern("M 月 d 日    EEEE", Locale.CHINA) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val owner = LocalView.current.findViewTreeLifecycleOwner()
    LaunchedEffect(owner, seconds) {
        val tick = if (seconds) 1000L else 60_000L
        owner?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = LocalDateTime.now()
                delay(tick - System.currentTimeMillis() % tick)
            }
        }
    }
    val desired = if (width < 460.dp) 68f else 86f
    val span = (if (seconds) 4.2f else 2.8f) + (if (hour24) 0f else 1f)
    val size = minOf(desired, width.value / (span * LocalDensity.current.fontScale))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(now.format(time), color = ink, fontWeight = FontWeight.Light, letterSpacing = (-size * .035f).sp,
            style = TextStyle(fontFeatureSettings = "tnum"), fontSize = size.sp, lineHeight = (size * 1.12f).sp, maxLines = 1)
        if (!hour24) Text(if (now.hour < 12) "上午" else "下午", color = ink.copy(.86f),
            fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
    if (look.showDate) Text(now.format(date), color = ink.copy(.9f), fontSize = 15.sp,
        letterSpacing = 1.1.sp, fontWeight = FontWeight.Medium)
}
