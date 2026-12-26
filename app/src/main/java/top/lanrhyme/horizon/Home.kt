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

@Composable
fun Home(b: Browser, wide: Boolean) {
    val look = b.look
    val dark = RevoTheme.current.dark
    val ink = if (!look.wallpaper) RevoTheme.colors.text else if (dark) Color(0xfff3f4ff) else Color(0xff213857)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val small = maxWidth < 530.dp
        val shallow = maxHeight < 510.dp
        val privateMode = b.tab.privateMode
        val inset = if (small) 20.dp else 34.dp
        val clockWidth = maxWidth - inset * 2
        val sidebarSites = wide && !look.collapsed && look.essentials && !b.compact && maxHeight >= 560.dp
        val showSites = look.shortcuts && !shallow && !privateMode
        val showTime = look.clock && !shallow
        val id = b.tab.id
        Column(Modifier.align(Alignment.Center).offset(y = if (shallow) 0.dp else -(maxHeight * .14f))
            .padding(horizontal = inset).widthIn(max = 584.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (privateMode) {
                Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(if (shallow) 28.dp else 45.dp), tint = ink)
                Text("隐私浏览", Modifier.padding(top = 6.dp, bottom = 18.dp), color = ink, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            } else if (showTime) {
                HomeClock(look, ink, clockWidth)
                Spacer(Modifier.height(if (small) 24.dp else 32.dp))
            }
            RevoGlassCard(Modifier.fillMaxWidth().revoEdgeEntrance({ true }, replayKey = id,
                distance = 8.dp, initialScale = .987f), glass = RevoGlass.Dock, shape = CircleShape,
                maxOffset = if (look.motion) 2.dp else 0.dp) {
                Row(Modifier.fillMaxWidth().height(if (small) 53.dp else 58.dp)
                    .revoHover(shape = CircleShape).clickable { b.panel = Panel.Search }
                    .padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val c = RevoTheme.colors
                    Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = c.text.copy(.75f))
                    Text("搜索或输入网址", Modifier.weight(1f).padding(start = 13.dp), color = c.text.copy(.8f),
                        fontSize = 16.sp, maxLines = 1)
                    if (!small) RevoKeycap(listOf("Ctrl", "L"))
                    else Icon(Icons.Rounded.ArrowOutward, null, Modifier.padding(end = 6.dp).size(19.dp), tint = c.text)
                }
            }
            if (showSites) {
                Shortcuts(b, if (sidebarSites) b.workspace.essentials else emptyList(), ink, small)
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(if (small) 12.dp else 20.dp)) {
            ChromeAction(Icons.Outlined.Tune, "自定义首页", tint = if (look.wallpaper) Color.White else ink) {
                b.panel = Panel.Customize
            }
        }
    }
}

@Composable
private fun Shortcuts(b: Browser, essential: List<Link>, ink: Color, small: Boolean) {
    val bookmarks = b.library.bookmarks.links
    val sites = remember(bookmarks, essential, small) {
        val shown = essential.map { it.url.trimEnd('/') }.toSet()
        (bookmarks.asSequence() + defaultSites.asSequence())
            .filterNot { it.url.trimEnd('/') in shown }
            .distinctBy { it.url.trimEnd('/') }.take(if (small) 4 else 6).toList()
    }
    if (sites.isEmpty()) return
    val dark = RevoTheme.current.dark
    val textStyle = TextStyle(shadow = Shadow(
        if (dark) Color.Black.copy(.5f) else Color.White.copy(.6f), blurRadius = 7f),
        fontSize = 12.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(18.dp))
    Row(Modifier.widthIn(max = (sites.size * 83).dp).fillMaxWidth()
        .revoEdgeEntrance({ true }, delayMillis = 45, replayKey = b.tab.id, distance = 12.dp, initialScale = .98f),
        Arrangement.Center) {
        val shape = RevoTheme.corners.smoothShape(16.dp)
        sites.forEach { item ->
            key(item.url) {
                Column(Modifier.weight(1f).siteAction(shape) { b.openSite(item) }.padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    SiteMark(item.url, if (small) 42.dp else 46.dp, tile = true)
                    Text(item.title, Modifier.padding(top = 7.dp, start = 2.dp, end = 2.dp), color = ink,
                        style = textStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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
