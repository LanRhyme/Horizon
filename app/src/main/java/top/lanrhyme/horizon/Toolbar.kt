package top.lanrhyme.horizon

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import dev.chrisbanes.haze.*
import top.reverienook.revo.ui.*

@Composable
private fun Control(icon: ImageVector, label: String, enabled: Boolean = true, color: Color = RevoTheme.colors.accent,
                    iconSize: Dp = 26.dp, longLabel: String? = null, longPress: (() -> Unit)? = null, click: () -> Unit) {
    if (longPress == null) {
        RevoIconButton(label, click, enabled = enabled, size = 44.dp, tint = color, iconSize = iconSize) { tint, size ->
            Icon(icon, null, Modifier.size(size), tint = tint)
        }
    } else {
        Box(Modifier.size(48.dp).clip(CircleShape)
            .combinedClickable(role = Role.Button, onLongClickLabel = longLabel, onLongClick = longPress, onClick = click)
            .semantics { contentDescription = label }, Alignment.Center) { Icon(icon, null, Modifier.size(iconSize), tint = color) }
    }
}

@Composable
internal fun Modifier.addressSurface(glass: HazeState?, fallback: Color): Modifier {
    if (glass == null) return background(fallback)
    val base = RevoTheme.colors.bg
    val dark = RevoTheme.current.dark
    val style = remember(base, dark) {
        // A white website can sit underneath the dark theme and vice versa.
        val tint = if (dark) base.copy(alpha = .69f) else Color.White.copy(alpha = .61f)
        HazeStyle(
            backgroundColor = base,
            tint = HazeTint(tint),
            blurRadius = 24.dp,
            noiseFactor = .02f,
        )
    }
    return hazeEffect(state = glass, style = style)
}

@Composable
internal fun AddressField(b: Browser, modifier: Modifier, raised: Boolean = false, glass: HazeState? = null) {
    val page = b.tab
    val home = page.url.isBlank()
    val c = RevoTheme.colors
    val dark = RevoTheme.current.dark
    val shape = if (raised) CircleShape else RevoTheme.corners.smoothShape(14.dp)
    val text = if (page.privateMode) Color.White else c.text
    val surface = when {
        page.privateMode -> Color(0xff353546)
        dark -> Color(0xff383941)
        else -> Color.White
    }
    Row(modifier.height(if (raised) 50.dp else 44.dp)
        .shadow(if (raised) 11.dp else 3.dp, shape, ambientColor = Color.Black.copy(.42f),
            spotColor = Color.Black.copy(.40f)).addressSurface(glass, surface).glassBorder(shape)
        .clickable(role = Role.Button) { b.panel = Panel.Search }.padding(horizontal = if (raised) 7.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Control(Tabler.Menu2, "页面菜单", color = text, iconSize = 22.dp) { b.panel = Panel.Tools }
        Row(Modifier.weight(1f), Arrangement.Center, Alignment.CenterVertically) {
            val insecure = page.url.startsWith("http://", true)
            val icon = when {
                page.privateMode -> Tabler.EyeOff
                home -> Tabler.Search
                insecure -> Tabler.AlertTriangle
                else -> Tabler.Lock
            }
            Icon(icon, contentDescription = if (insecure) "未加密连接" else null,
                modifier = Modifier.size(if (home) 17.dp else 14.dp),
                tint = if (insecure) c.warning else text.copy(if (glass != null) .82f else .62f))
            Spacer(Modifier.width(5.dp))
            Text(addressLabel(page),
                color = text.copy(if (home) .82f else 1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (home) Spacer(Modifier.width(44.dp)) else ReloadAction(b, 44.dp, text)
    }
}

@Composable
private fun addressLabel(page: Tab): String = remember(page.url, page.privateMode) {
    if (page.url.isBlank()) {
        if (page.privateMode) "隐私搜索或输入网址" else "搜索或输入网址"
    } else page.url.toUri().authority.orEmpty().substringAfterLast('@').removePrefix("www.")
}

@Composable
private fun ReloadAction(b: Browser, size: Dp, tint: Color) {
    val page = b.tab
    if (page.loading) ChromeAction(Tabler.X, "停止加载", size = size, tint = tint) {
        page.session?.stop()
        page.endLoad()
    } else ChromeAction(Tabler.Reload, "刷新", enabled = page.url.isNotBlank(), size = size, tint = tint) {
        if (page.error) b.reload() else page.session?.reload()
    }
}

@Composable
internal fun SidebarNavigation(b: Browser) {
    val page = b.tab
    ChromeAction(Tabler.ChevronLeft, "后退", page.back) { page.session?.goBack() }
    ChromeAction(Tabler.ChevronRight, "前进", page.forward) { page.session?.goForward() }
    ReloadAction(b, 40.dp, RevoTheme.colors.text)
}

@Composable
internal fun SidebarPageAction(b: Browser) {
    if (b.tab.url.isBlank()) ChromeAction(Tabler.AdjustmentsHorizontal, "自定义首页") { b.panel = Panel.Customize }
    else Share(b, iconSize = 20.dp)
}

@Composable
internal fun SidebarAddress(b: Browser) {
    val page = b.tab
    val c = RevoTheme.colors
    val home = page.url.isBlank()
    val shape = RevoTheme.corners.smoothShape(14.dp)
    Row(Modifier.fillMaxWidth().height(44.dp).shadow(2.dp, shape).background(c.panelHi)
        .glassBorder(shape).revoHover(shape = shape).clickable(role = Role.Button) { b.panel = Panel.Search },
        verticalAlignment = Alignment.CenterVertically) {
        if (home) {
            Icon(if (page.privateMode) Tabler.EyeOff else Tabler.Search, null,
                Modifier.padding(horizontal = 12.dp).size(18.dp), tint = c.icon)
        } else {
            val insecure = page.url.startsWith("http://", true)
            val icon = when {
                insecure -> Tabler.AlertTriangle
                page.privateMode -> Tabler.EyeOff
                else -> Tabler.Lock
            }
            ChromeAction(icon, if (insecure) "未加密连接 · 网站信息与权限" else "网站信息与权限",
                tint = if (insecure) c.warning else c.icon) { b.panel = Panel.Site }
        }
        Text(addressLabel(page), Modifier.weight(1f), color = if (home) c.subText else c.text,
            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        SidebarPageAction(b)
    }
}

@Composable
private fun Navigation(b: Browser) {
    val page = b.tab
    Control(Tabler.ChevronLeft, "后退", page.back, iconSize = 28.dp) { page.session?.goBack() }
    Control(Tabler.ChevronRight, "前进", page.forward, iconSize = 28.dp) { page.session?.goForward() }
}

@Composable
private fun NewTab(b: Browser) {
    Control(Tabler.Plus, "新建标签页", longLabel = "新建隐私标签页", longPress = { b.newTab(privateMode = true) }) {
        b.newTab(privateMode = b.tab.privateMode)
    }
}

@Composable
private fun Share(b: Browser, iconSize: Dp = 26.dp) {
    val context = LocalContext.current
    Control(Tabler.Share2, "分享网页", iconSize = iconSize, longLabel = "新建标签页", longPress = { b.newTab(privateMode = b.tab.privateMode) }) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, b.tab.url)
        context.startActivity(Intent.createChooser(send, null))
    }
}

private val PhoneBarHeight = 52.dp
private val FloatingAddressHeight = 74.dp

internal fun phoneBarHeight(floating: Boolean) = PhoneBarHeight + if (floating) FloatingAddressHeight else 0.dp

@Composable
internal fun PhoneBar(b: Browser, flat: Boolean, floating: Boolean, gesture: TabGesture,
                      visible: MutableTransitionState<Boolean>, bars: WindowInsets, glass: HazeState?, modifier: Modifier) {
    val motion = RevoTheme.motion
    AnimatedVisibility(visible, modifier,
        enter = slideInVertically(motion.timing(210)) { it },
        exit = slideOutVertically(motion.timing(165, leaving = true)) { it }) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (floating) AddressField(b, Modifier.windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal))
                .widthIn(max = 600.dp).fillMaxWidth().height(FloatingAddressHeight)
                .padding(horizontal = 18.dp, vertical = 12.dp).switchOnSwipe(b, gesture), raised = true, glass = glass)
            PhoneActions(b, flat, gesture, bars, glass)
        }
    }
}

@Composable
private fun PhoneActions(b: Browser, flat: Boolean, gesture: TabGesture, bars: WindowInsets, glass: HazeState?) {
    val c = RevoTheme.colors
    // Paint beneath the navigation inset as well. Only the buttons avoid it.
    Box(Modifier.fillMaxWidth().background(c.bg.copy(alpha = 1f))
        // Gaps between opaque buttons must not pass taps to the page below.
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        HorizontalDivider(color = c.hairline, thickness = Dp.Hairline)
        Row(Modifier.fillMaxWidth().windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .height(PhoneBarHeight).switchOnSwipe(b, gesture).padding(horizontal = if (flat) 6.dp else 12.dp),
            if (flat) Arrangement.Start else Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Navigation(b)
            if (flat) AddressField(b, Modifier.weight(1f).padding(horizontal = 8.dp), glass = glass)
            if (b.tab.url.isBlank()) NewTab(b) else Share(b)
            when (b.look.phoneShortcut) {
                1 -> Control(Tabler.History, "历史记录", longLabel = "书签", longPress = { b.panel = Panel.Bookmarks }) {
                    b.panel = Panel.History
                }
                2 -> if (!b.tab.privateMode) Control(Tabler.Book, "稍后读", longLabel = "书签",
                    longPress = { b.panel = Panel.Bookmarks }) { b.panel = Panel.Reading }
                else LibraryButton(b)
                3 -> Control(Tabler.Download, "下载", longLabel = "书签", longPress = { b.panel = Panel.Bookmarks }) {
                    b.panel = Panel.Downloads
                }
                else -> LibraryButton(b)
            }
            PhoneTabCounter(b)
        }
    }
}

@Composable
private fun LibraryButton(b: Browser) {
    Control(Tabler.Book, "书签", longLabel = "历史记录", longPress = { b.panel = Panel.History }) {
        b.panel = Panel.Bookmarks
    }
}

@Composable
private fun PhoneTabCounter(b: Browser) {
    val count = b.tabs.size
    val tint = RevoTheme.colors.accent
    Box(Modifier.size(48.dp).clip(CircleShape)
        .combinedClickable(role = Role.Button, onLongClickLabel = "标签管理",
            onLongClick = { b.panel = Panel.TabManager }, onClick = { b.panel = Panel.Tabs })
        .semantics { contentDescription = "标签侧栏，$count 个标签" }, Alignment.Center) {
        Icon(Tabler.BoxMultiple, null, Modifier.size(28.dp), tint = tint)
        // Centre the glyph in the front square. Announce the full count on the button.
        SwapContent(count, Modifier.offset(2.33.dp, (-2.33).dp).clearAndSetSemantics { }) { value ->
            val size = with(LocalDensity.current) { (if (value in 10..99) 9.dp else 11.dp).toSp() }
            Text(if (value > 99) "∞" else value.toString(), color = tint, fontSize = size, lineHeight = size,
                fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
internal fun TabletBar(b: Browser) {
    val page = b.tab
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp, start = 5.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Navigation(b)
        Box(Modifier.weight(1f).padding(horizontal = 10.dp), Alignment.Center) {
            AddressField(b, Modifier.widthIn(max = 650.dp).fillMaxWidth(), raised = true)
        }
        if (page.url.isNotEmpty()) Share(b) else ChromeAction(Tabler.AdjustmentsHorizontal, "自定义首页",
            size = 44.dp, tint = RevoTheme.colors.accent) { b.panel = Panel.Customize }
        NewTab(b)
    }
}
