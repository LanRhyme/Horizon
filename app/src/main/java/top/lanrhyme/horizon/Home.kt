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
import androidx.compose.ui.draw.clip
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
    val ink = if (dark) Color(0xfff3f4ff) else Color(0xff213857)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val small = maxWidth < 530.dp
        val shallow = maxHeight < 510.dp
        val inset = if (small) 20.dp else 34.dp
        val showSites = look.shortcuts && !shallow
        val showTime = look.clock && !shallow
        val bookmarked = b.library.bookmarks.links
        val essential = b.workspace.essentials.takeIf { wide && !look.collapsed && look.essentials && !b.compact }.orEmpty()
        val limit = if (small) 4 else 6
        val sites = (bookmarked + defaultSites.filter { item -> essential.none { it.url == item.url } })
            .distinctBy { it.url.trimEnd('/') }.take(limit)
        RevoGlassHost(Modifier.fillMaxSize(), background = {
            Landscape(look.scene, Modifier.fillMaxSize())
        }) {
            Column(Modifier.align(Alignment.Center).offset(y = if (shallow) 0.dp else -(this@BoxWithConstraints.maxHeight * .14f))
                .padding(horizontal = inset).widthIn(max = 584.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (b.tab.privateMode) {
                    Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(if (shallow) 28.dp else 45.dp), tint = ink)
                    Text("隐私浏览", Modifier.padding(top = 6.dp, bottom = 18.dp), color = ink, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                } else if (showTime) {
                    HomeClock(ink, small)
                    Spacer(Modifier.height(if (small) 24.dp else 32.dp))
                }
                RevoGlassCard(Modifier.fillMaxWidth(), glass = RevoGlass.Dock, shape = CircleShape, maxOffset = 2.dp) {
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
                if (showSites && !b.tab.privateMode && sites.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.widthIn(max = (sites.size * 83).dp).fillMaxWidth(), Arrangement.Center) {
                        sites.forEach { item ->
                            val shape = RevoTheme.corners.smoothShape(16.dp)
                            Column(Modifier.weight(1f).clip(shape).revoHover(shape = shape)
                                .clickable { b.navigate(item.url) }.padding(vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                SiteMark(item.url, if (small) 42.dp else 46.dp, tile = true)
                                Text(item.title, Modifier.padding(top = 7.dp, start = 2.dp, end = 2.dp), color = ink,
                                    style = LocalTextStyle.current.copy(shadow = Shadow(
                                        if (dark) Color.Black.copy(.5f) else Color.White.copy(.6f), blurRadius = 7f)),
                                    fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(if (small) 12.dp else 20.dp)) {
                ChromeAction(Icons.Outlined.Tune, "自定义首页", tint = Color.White) { b.panel = Panel.Customize }
            }
            if (!wide && !b.compact) Box(Modifier.align(Alignment.TopStart).padding(12.dp)) {
                ChromeAction(Icons.Rounded.VerticalSplit, "标签侧栏", tint = ink) { b.panel = Panel.Tabs }
            }
        }
    }
}

@Composable
private fun HomeClock(ink: Color, small: Boolean) {
    val time = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val date = remember { DateTimeFormatter.ofPattern("M 月 d 日    EEEE", Locale.CHINA) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = LocalDateTime.now()
        }
    }
    Text(now.format(time), color = ink, fontWeight = FontWeight.Light, letterSpacing = (-3).sp,
        fontSize = if (small) 68.sp else 86.sp, lineHeight = if (small) 74.sp else 94.sp)
    Text(now.format(date), color = ink.copy(.9f), fontSize = 15.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.Medium)
}
