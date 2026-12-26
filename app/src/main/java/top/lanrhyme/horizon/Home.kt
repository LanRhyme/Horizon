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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
        .sortedByDescending { it.lastUsed }.distinctBy { it.url.trimEnd('/') }.take(2).toList()
}

// On narrow windows keep a comfortable touch target, even with larger text.
internal fun shortcutColumns(widthDp: Float, fontScale: Float): Int {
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
            val compact = maxHeight < 410.dp
            val gutter = if (maxWidth < 375.dp) 12.dp else if (wide) 26.dp else 18.dp
            val width = (maxWidth - gutter * 2).coerceIn(1.dp, 692.dp)
            val columns = shortcutColumns(width.value, LocalDensity.current.fontScale)
            val contentWidth = if (columns == 8) width else minOf(width, 384.dp)
            val footerHeight = if (compact) 50.dp else if (wide) 72.dp else 54.dp
            val bodyHeight = (maxHeight - footerHeight).coerceAtLeast(0.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.width(contentWidth).heightIn(min = bodyHeight).padding(vertical = if (compact) 10.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 34.dp, Alignment.CenterVertically)) {
                    when {
                        privateMode -> PrivateIntro(ink)
                        look.clock -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            HomeClock(look, ink, contentWidth)
                        }
                        !compact || !look.shortcuts -> Wordmark(ink, wide)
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
                        val size = (contentWidth / columns - 20.dp).coerceIn(42.dp, if (compact) 44.dp else 54.dp)
                        Shortcuts(b, ink, columns, size)
                    }
                    if (recent.isNotEmpty()) RecentLinks(b, recent, contentWidth)
                }
                StartPageFooter(b, ink, footerHeight)
            }
        }
    }
}

@Composable
private fun Wordmark(ink: Color, wide: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizonSymbol(if (wide) 46.dp else 38.dp, ink)
        Text("Horizon", fontSize = if (wide) 39.sp else 33.sp, color = ink, fontWeight = FontWeight.Medium,
            letterSpacing = (-1.4).sp, maxLines = 1)
    }
}

@Composable
private fun PrivateIntro(ink: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 380.dp)) {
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
    val sites = remember(bookmarks, essential) {
        (essential.asSequence() + bookmarks.asSequence() + defaultSites.asSequence())
            .filterNot { it.url.isAccountFlow() }
            .distinctBy { it.url.trimEnd('/') }.take(8).toList()
    }
    val shape = RevoSmoothCornerShape(size * .34f)
    val tile = if (RevoTheme.current.dark) Color(0xff2b364d) else Color.White
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        sites.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(row.size.toFloat() / columns), horizontalArrangement = Arrangement.Center) {
                row.forEach { link ->
                    key(link.url) {
                        Column(Modifier.weight(1f).siteAction(shape) { b.openSite(link) },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.padding(top = 5.dp).size(size).shadow(4.dp, shape,
                                ambientColor = Color.Black.copy(.17f), spotColor = Color.Black.copy(.19f))
                                .background(tile.copy(.93f)).glassBorder(shape), Alignment.Center) {
                                SiteMark(link.url, size * .55f)
                            }
                            Text(link.title, Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp), color = ink,
                                fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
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
private fun RecentLinks(b: Browser, pages: List<Tab>, available: Dp) {
    val c = RevoTheme.colors
    val stacked = available < 310.dp || LocalDensity.current.fontScale > 1.4f
    val width = minOf(214.dp, if (stacked) available else (available - 12.dp) / 2)
    val labels = recentLabels(pages.map { it.caption })
    @Composable fun LinkButton(index: Int, page: Tab) {
        RevoGlassCard(Modifier.width(width), shape = RevoTheme.corners.smoothShape(16.dp),
            glass = RevoGlass.Bar, maxOffset = 0.dp) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "继续浏览") { b.select(page) }
                .padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SiteMark(page.url, 20.dp)
                Text(labels[index], Modifier.weight(1f).clearAndSetSemantics { contentDescription = page.caption },
                    color = c.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Tabler.ArrowUpRight, null, Modifier.size(16.dp), tint = c.icon)
            }
        }
    }
    if (stacked) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        pages.forEachIndexed { index, page -> LinkButton(index, page) }
    } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        pages.forEachIndexed { index, page -> LinkButton(index, page) }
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
