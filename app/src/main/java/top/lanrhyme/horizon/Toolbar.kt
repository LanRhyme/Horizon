package top.lanrhyme.horizon

import android.content.Intent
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

private enum class Symbol { Back, Forward, Share, Add, Book, Tabs, Page }

@Composable
private fun Glyph(symbol: Symbol, tint: Color) {
    Canvas(Modifier.size(if (symbol == Symbol.Page) 21.dp else 25.dp)) {
        val pen = Stroke(if (symbol == Symbol.Back || symbol == Symbol.Forward) 2.25f else 1.75f,
            cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 26f, pivot = Offset.Zero) {
            fun line(vararg coords: Float) {
                val path = Path().apply {
                    moveTo(coords[0], coords[1])
                    for (index in 2 until coords.size step 2) lineTo(coords[index], coords[index + 1])
                }
                drawPath(path, tint, style = pen)
            }
            when (symbol) {
                Symbol.Back, Symbol.Forward -> {
                    if ((symbol == Symbol.Back) == (layoutDirection == LayoutDirection.Ltr))
                        line(16.5f, 4f, 7.5f, 13f, 16.5f, 22f)
                    else line(9.5f, 4f, 18.5f, 13f, 9.5f, 22f)
                }
                Symbol.Add -> {
                    line(3f, 13f, 23f, 13f)
                    line(13f, 3f, 13f, 23f)
                }
                Symbol.Share -> {
                    line(8.5f, 6f, 13f, 1.5f, 17.5f, 6f)
                    line(13f, 2f, 13f, 16f)
                    drawPath(Path().apply {
                        moveTo(8.5f, 10f)
                        lineTo(6f, 10f)
                        quadraticTo(4f, 10f, 4f, 12f)
                        lineTo(4f, 22f)
                        quadraticTo(4f, 24f, 6f, 24f)
                        lineTo(20f, 24f)
                        quadraticTo(22f, 24f, 22f, 22f)
                        lineTo(22f, 12f)
                        quadraticTo(22f, 10f, 20f, 10f)
                        lineTo(17.5f, 10f)
                    }, tint, style = pen)
                }
                Symbol.Book -> {
                    drawPath(Path().apply {
                        moveTo(2f, 5.5f)
                        quadraticTo(7.5f, 3.3f, 13f, 6.4f)
                        quadraticTo(18.5f, 3.3f, 24f, 5.5f)
                        lineTo(24f, 20.5f)
                        quadraticTo(18.5f, 18.5f, 13f, 21.6f)
                        quadraticTo(7.5f, 18.5f, 2f, 20.5f)
                        close()
                    }, tint, style = pen)
                    line(13f, 6.4f, 13f, 21f)
                }
                Symbol.Tabs -> {
                    drawRoundRect(tint, Offset(7f, 2f), Size(17f, 17f), CornerRadius(3.5f), pen)
                    drawPath(Path().apply {
                        moveTo(7f, 7f)
                        lineTo(5.5f, 7f)
                        quadraticTo(2f, 7f, 2f, 10.5f)
                        lineTo(2f, 20.5f)
                        quadraticTo(2f, 24f, 5.5f, 24f)
                        lineTo(15.5f, 24f)
                        quadraticTo(19f, 24f, 19f, 20.5f)
                        lineTo(19f, 19f)
                    }, tint, style = pen)
                }
                Symbol.Page -> {
                    drawRoundRect(tint, Offset(2f, 3f), Size(22f, 10f), CornerRadius(2.5f), pen)
                    line(3f, 18f, 23f, 18f)
                    line(3f, 22.5f, 23f, 22.5f)
                }
            }
        }
    }
}

@Composable
private fun Control(symbol: Symbol, label: String, enabled: Boolean = true, color: Color = RevoTheme.colors.accent,
                    longLabel: String? = null, longPress: (() -> Unit)? = null, click: () -> Unit) {
    if (longPress == null) {
        RevoIconButton(label, click, enabled = enabled, size = 44.dp, tint = color) { tint, _ -> Glyph(symbol, tint) }
    } else {
        Box(Modifier.size(48.dp).clip(CircleShape)
            .combinedClickable(role = Role.Button, onLongClickLabel = longLabel, onLongClick = longPress, onClick = click)
            .semantics { contentDescription = label }, Alignment.Center) { Glyph(symbol, color) }
    }
}

@Composable
internal fun AddressField(b: Browser, modifier: Modifier, raised: Boolean = false) {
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
            spotColor = Color.Black.copy(.40f)).background(surface).glassBorder(shape)
        .clickable(role = Role.Button) { b.panel = Panel.Search }.padding(horizontal = if (raised) 7.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Control(Symbol.Page, "页面菜单", color = text) { b.panel = Panel.Tools }
        Row(Modifier.weight(1f), Arrangement.Center, Alignment.CenterVertically) {
            val insecure = page.url.startsWith("http://", true)
            val icon = when {
                page.privateMode -> Icons.Outlined.VisibilityOff
                home -> Icons.Rounded.Search
                insecure -> Icons.Outlined.WarningAmber
                else -> Icons.Outlined.Lock
            }
            Icon(icon, contentDescription = if (insecure) "未加密连接" else null,
                modifier = Modifier.size(if (home) 17.dp else 14.dp),
                tint = if (insecure) c.warning else text.copy(.62f))
            Spacer(Modifier.width(5.dp))
            val host = remember(page.url) { page.url.toUri().authority.orEmpty().substringAfterLast('@').removePrefix("www.") }
            Text(if (!home) host else if (page.privateMode) "隐私搜索或输入网址" else "搜索或输入网址",
                color = text.copy(if (home) .68f else 1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            home -> Spacer(Modifier.width(44.dp))
            page.loading -> ChromeAction(Icons.Rounded.Close, "停止加载", size = 44.dp, tint = text) {
                page.session?.stop()
                page.endLoad()
            }
            else -> ChromeAction(Icons.Rounded.Refresh, "刷新", size = 44.dp, tint = text) {
                if (page.error) b.reload() else page.session?.reload()
            }
        }
    }
}

@Composable
private fun Navigation(b: Browser) {
    val page = b.tab
    Control(Symbol.Back, "后退", page.back) { page.session?.goBack() }
    Control(Symbol.Forward, "前进", page.forward) { page.session?.goForward() }
}

@Composable
private fun NewTab(b: Browser) {
    Control(Symbol.Add, "新建标签页", longLabel = "新建隐私标签页", longPress = { b.newTab(privateMode = true) }) {
        b.newTab(privateMode = b.tab.privateMode)
    }
}

@Composable
private fun Share(b: Browser) {
    val context = LocalContext.current
    Control(Symbol.Share, "分享网页", longLabel = "新建标签页", longPress = { b.newTab(privateMode = b.tab.privateMode) }) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, b.tab.url)
        context.startActivity(Intent.createChooser(send, null))
    }
}

internal val FloatingAddressHeight = 74.dp

@Composable
internal fun FloatingAddress(b: Browser, gesture: TabGesture, modifier: Modifier) {
    AddressField(b, modifier.widthIn(max = 600.dp).fillMaxWidth().height(FloatingAddressHeight)
        .padding(horizontal = 18.dp, vertical = 12.dp).switchOnSwipe(b, gesture), raised = true)
}

@Composable
internal fun PhoneBar(b: Browser, flat: Boolean, insets: WindowInsets, gesture: TabGesture) {
    val home = b.tab.url.isBlank()
    val c = RevoTheme.colors
    val background = if (home) Modifier else Modifier.background(c.bg)
    Box(Modifier.fillMaxWidth().then(background)) {
        if (home) RevoGlassCard(Modifier.matchParentSize(), glass = RevoGlass.Bar,
            shape = RectangleShape, maxOffset = 0.dp) {}
        Column(Modifier.fillMaxWidth().windowInsetsPadding(insets).switchOnSwipe(b, gesture)) {
            HorizontalDivider(color = c.hairline, thickness = Dp.Hairline)
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = if (flat) 6.dp else 12.dp),
                if (flat) Arrangement.Start else Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Navigation(b)
                if (flat) AddressField(b, Modifier.weight(1f).padding(horizontal = 8.dp))
                if (home) NewTab(b) else Share(b)
                Control(Symbol.Book, "书签", longLabel = "历史记录", longPress = { b.panel = Panel.History }) {
                    b.panel = Panel.Bookmarks
                }
                Control(Symbol.Tabs, "标签侧栏，${b.tabs.size} 个标签", longLabel = "标签管理",
                    longPress = { b.panel = Panel.TabManager }) { b.panel = Panel.Tabs }
            }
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
        if (page.url.isNotEmpty()) Share(b) else ChromeAction(Icons.Outlined.Tune, "自定义首页",
            size = 44.dp, tint = RevoTheme.colors.accent) { b.panel = Panel.Customize }
        NewTab(b)
    }
}
