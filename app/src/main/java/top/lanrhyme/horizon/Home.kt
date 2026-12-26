package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.core.net.toUri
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

// Fade only the end of a scrolling start page, leaving the wallpaper and
// toolbar untouched. Clip input at the top of the floating address field.
private fun Modifier.aboveAddress(inset: Dp, scroll: ScrollState): Modifier {
    if (inset == 0.dp) return this
    val viewport = padding(bottom = inset - 12.dp)
    if (scroll.maxValue == 0) return viewport
    return viewport.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithCache {
        val fade = Brush.verticalGradient(listOf(Color.Black, Color.Transparent),
            startY = size.height - 24.dp.toPx(), endY = size.height)
        onDrawWithContent {
            drawContent()
            drawRect(fade, blendMode = BlendMode.DstIn)
        }
    }
}

@Composable
fun Home(b: Browser, wide: Boolean, bottomInset: Dp) {
    val look = b.look
    val c = RevoTheme.colors
    val privateMode = b.tab.privateMode
    val ink = if (!look.wallpaper) c.text else if (RevoTheme.current.dark) Color.White else Color(0xff122039)
    val recent by remember(b) {
        derivedStateOf { if (look.showRecent) recentPages(b.tabs, b.tab) else emptyList() }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val available = maxHeight - bottomInset
        val compact = available < 430.dp
        val gutter = if (maxWidth < 375.dp) 18.dp else if (wide) 40.dp else 24.dp
        val width = (maxWidth - gutter * 2).coerceIn(1.dp, 744.dp)
        val columns = when {
            width >= 652.dp -> 8
            width < 256.dp || LocalDensity.current.fontScale > 1.4f -> 3
            else -> 4
        }
        val gap = if (compact) 20.dp else 26.dp
        val top = if (compact) 12.dp else (available * .068f).coerceIn(22.dp, 68.dp)
        val editInHeader = !wide && !privateMode && look.shortcuts
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxHeight().aboveAddress(bottomInset, scroll).verticalScroll(scroll)
            .padding(horizontal = gutter).width(width).padding(top = top, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
            if (privateMode) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 380.dp)) {
                    Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(42.dp), tint = ink)
                    Text("隐私浏览", Modifier.padding(vertical = 12.dp), color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("隐私标签不会写入历史记录，也不会同步到其他设备。", color = ink.copy(.80f),
                        textAlign = TextAlign.Center, fontSize = 15.sp, lineHeight = 22.sp)
                }
            } else if (look.clock) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { HomeClock(look, ink, width) }
            }
            if (b.compact) {
                RevoGlassCard(Modifier.widthIn(max = 490.dp).fillMaxWidth(), shape = CircleShape, glass = RevoGlass.Bar, maxOffset = 0.dp) {
                    Row(Modifier.fillMaxWidth().height(50.dp).clickable { b.panel = Panel.Search }.padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = c.icon)
                        Text("搜索或输入网址", color = c.text)
                    }
                }
            }
            if (!privateMode && look.shortcuts) {
                Column {
                    Box(Modifier.fillMaxWidth()) {
                        SectionTitle("常用网站", ink)
                        if (editInHeader) {
                            Box(Modifier.align(Alignment.TopEnd).heightIn(min = 44.dp)
                                .clip(RevoTheme.current.smoothCardShape).clickable { b.panel = Panel.Customize }
                                .padding(top = 4.dp, start = 8.dp, bottom = 10.dp)) {
                                Text("编辑起始页", fontSize = 14.sp, color = c.accent, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Shortcuts(b, ink, columns, (width / columns - 18.dp).coerceIn(44.dp, 64.dp))
                }
            }
            if (recent.isNotEmpty()) {
                Column {
                    SectionTitle("继续浏览", ink)
                    RevoGlassCard(Modifier.fillMaxWidth(), shape = RevoTheme.corners.smoothShape(17.dp), glass = RevoGlass.Bar, maxOffset = 0.dp) {
                        Column {
                            val pages = if (compact) recent.take(1) else recent
                            pages.forEachIndexed { index, page ->
                                if (index > 0) HorizontalDivider(Modifier.padding(start = 62.dp), color = c.hairline)
                                Row(Modifier.fillMaxWidth().clickable { b.select(page) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    SiteMark(page.url, 36.dp, tile = true, favorite = true)
                                    Column(Modifier.weight(1f)) {
                                        Text(page.caption, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(page.url.toUri().host.orEmpty().removePrefix("www."), color = c.subText,
                                            fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.Rounded.ArrowOutward, "切换标签页", Modifier.size(18.dp), tint = c.icon)
                                }
                            }
                        }
                    }
                }
            }
            if (!privateMode && look.showReport) {
                Column {
                    SectionTitle("隐私报告", ink)
                    PrivacySummary(b)
                }
            }
            if (!editInHeader) RevoGlassCard(shape = CircleShape, glass = RevoGlass.Bar, maxOffset = 0.dp) {
                Text("编辑起始页", Modifier.clickable { b.panel = Panel.Customize }.padding(horizontal = 23.dp, vertical = 11.dp),
                    fontSize = 15.sp, color = c.text, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, ink: Color) {
    Text(title, Modifier.fillMaxWidth().padding(bottom = 14.dp), color = ink, fontSize = 23.sp,
        fontWeight = FontWeight.Bold, lineHeight = 29.sp)
}

@Composable
private fun PrivacySummary(b: Browser) {
    val c = RevoTheme.colors
    val count = b.blockedRequests
    RevoGlassCard(Modifier.fillMaxWidth(), shape = RevoTheme.corners.smoothShape(17.dp), glass = RevoGlass.Bar, maxOffset = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable { b.panel = Panel.Privacy }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Shield, null, Modifier.size(26.dp), tint = c.text)
            if (b.tracking) RevoAnimatedNumber(count, color = c.text,
                style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 25.sp, fontFeatureSettings = "tnum"))
            Text(if (b.tracking) "本次拦截的跟踪请求" else "跟踪保护已关闭，轻点可更改设置",
                Modifier.weight(1f), color = c.text, fontSize = 14.sp, lineHeight = 20.sp)
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(19.dp), tint = c.icon)
        }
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
    val shape = RevoSmoothCornerShape(size * .245f)
    Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
        sites.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                row.forEach { link ->
                    key(link.url) {
                        Column(Modifier.width(size + 8.dp).siteAction(shape) { b.openSite(link) },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.shadow(3.dp, shape, ambientColor = Color.Black.copy(.15f),
                                spotColor = Color.Black.copy(.18f))) {
                                SiteMark(link.url, size, tile = true, favorite = true)
                            }
                            Text(link.title, Modifier.padding(top = 7.dp), color = ink, fontSize = 12.sp, lineHeight = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.width(size + 8.dp)) }
            }
        }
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
