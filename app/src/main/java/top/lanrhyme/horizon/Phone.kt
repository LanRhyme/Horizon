package top.lanrhyme.horizon

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

@Composable
internal fun PhoneSearch(b: Browser, modifier: Modifier = Modifier) {
    val c = RevoTheme.colors
    val privateMode = b.tab.privateMode
    val shape = RevoTheme.corners.smoothShape(18.dp)
    val tint = if (RevoTheme.current.dark) Color.White.copy(.105f) else Color.White.copy(.76f)
    Row(modifier.height(48.dp).clip(shape).background(tint).glassBorder(shape)
        .clickable(role = Role.Button) { b.panel = Panel.Search }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(if (privateMode) Icons.Outlined.VisibilityOff else Icons.Rounded.Search,
            null, Modifier.size(21.dp), tint = c.accent)
        Text(if (privateMode) "隐私搜索或输入网址" else "搜索或输入网址", Modifier.weight(1f),
            fontSize = 15.sp, color = c.text.copy(.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.Rounded.ArrowOutward, null, Modifier.size(18.dp), tint = c.icon)
    }
}

@Composable
internal fun PhoneBar(b: Browser, home: Boolean, flat: Boolean, gesture: TabGesture) {
    val page = b.tab
    val c = RevoTheme.colors
    val count = b.tabs.size
    val tint = if (page.privateMode) c.accent else c.text
    val click = remember { MutableInteractionSource() }
    val pressed by click.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .87f else 1f, RevoTheme.motion.timing(130), label = "newTab")
    Row(Modifier.fillMaxWidth().height(if (flat) 50.dp else 58.dp)
        .switchOnSwipe(b, gesture).padding(horizontal = 6.dp),
        if (flat) Arrangement.Start else Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape)
            .combinedClickable(role = Role.Button, onClickLabel = "标签侧栏", onClick = { b.panel = Panel.Tabs },
                onLongClickLabel = "标签管理", onLongClick = { b.panel = Panel.TabManager })
            .semantics { contentDescription = "标签侧栏，$count 个标签" }, Alignment.Center) {
            Box(Modifier.size(24.dp).border(1.7.dp, tint, RevoSmoothCornerShape(7.dp)), Alignment.Center) {
                if (count > 99) Text("∞", color = tint, fontSize = 14.sp)
                else RevoAnimatedNumber(count, color = tint, style = LocalTextStyle.current.copy(
                    fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
            }
        }
        if (home) Action(Icons.Rounded.BookmarkBorder, "书签") { b.panel = Panel.Bookmarks }
        else Action(Icons.AutoMirrored.Rounded.ArrowBack, "后退", page.back) { page.session?.goBack() }
        if (flat && home) PhoneSearch(b, Modifier.weight(1f).padding(horizontal = 6.dp).heightIn(max = 42.dp))
        if (flat && !home) {
            Action(Icons.AutoMirrored.Rounded.ArrowForward, "前进", page.forward) { page.session?.goForward() }
            Location(b, Modifier.weight(1f))
            ReloadAction(b)
        }
        Box(Modifier.size(48.dp).clip(CircleShape)
            .combinedClickable(click, null, role = Role.Button, onClickLabel = "新建标签页",
                onClick = { b.newTab(privateMode = page.privateMode) }, onLongClickLabel = "新建隐私标签页",
                onLongClick = { b.newTab(privateMode = true) }), Alignment.Center) {
            Box(Modifier.size(if (flat) 37.dp else 42.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                .background(c.accent, CircleShape), Alignment.Center) {
                Icon(Icons.Rounded.Add, "新建标签页", tint = c.onAccent, modifier = Modifier.size(24.dp))
            }
        }
        if (home) Action(Icons.Rounded.History, "历史") { b.panel = Panel.History }
        else if (!flat) Action(Icons.AutoMirrored.Rounded.ArrowForward, "前进", page.forward) { page.session?.goForward() }
        Action(Icons.Rounded.MoreHoriz, "菜单") { b.panel = Panel.Tools }
    }
}

// Keep the same vertical ordering and gestures as a tablet, with the main
// actions fixed at the bottom and the remaining height reserved for tabs.
@Composable
internal fun PhoneTabs(b: Browser) {
    var finding by remember { mutableStateOf(false) }
    var filter by remember(b.tab.space.id) { mutableStateOf("") }
    val query = filter.trim()
    val visible = if (query.isEmpty()) b.tabs else b.tabs.filter { page ->
        if (page.privateMode && !b.tab.privateMode && b.look.hidePrivate) "隐私浏览".contains(query)
        else page.caption.contains(query, true) || page.url.toUri().host.orEmpty().contains(query, true)
    }
    val (pinned, other) = visible.partition { it.pinned }
    val c = RevoTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val short = maxHeight < 400.dp
        val cramped = maxHeight < 212.dp
        val pinnedHeight = (maxHeight * .28f).coerceAtLeast(66.dp)
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (finding) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    RevoSearchBar(filter, { filter = it }, "筛选标签页", "清空", Modifier.weight(1f).focusRequester(focus),
                        onSearch = { visible.singleOrNull()?.let(b::select) })
                    ChromeAction(Icons.Rounded.Close, "结束筛选", size = 44.dp) { filter = ""; finding = false }
                } else {
                    Box(Modifier.weight(1f)) { SpacePicker(b, false) }
                    ChromeAction(Icons.Rounded.Search, "筛选标签页", size = 44.dp) { finding = true }
                    ChromeAction(Icons.Rounded.Close, "关闭侧栏", size = 44.dp, click = b::dismissPanel)
                }
            }
            if (!short) {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (query.isBlank()) "标签页" else "搜索结果", fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.width(8.dp))
                    RevoBadge(visible.size.toString(), dense = true)
                    Spacer(Modifier.weight(1f))
                    if (!b.tab.privateMode && b.closed.isNotEmpty()) {
                        ChromeAction(Icons.Rounded.Restore, "恢复关闭的标签页", size = 44.dp, click = b::undoClose)
                    }
                    ChromeAction(Icons.Outlined.Layers, "标签管理", size = 44.dp) { b.panel = Panel.TabManager }
                }
            }
            when {
                visible.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    Text("没有匹配的标签页", color = c.subText)
                }
                finding || cramped -> TabGroup(b, visible, false, Modifier.weight(1f), mobile = true, filtering = true)
                else -> {
                    if (pinned.isNotEmpty()) {
                        TabGroup(b, pinned, false, if (other.isEmpty()) Modifier.weight(1f)
                            else Modifier.heightIn(max = pinnedHeight), mobile = true)
                    }
                    if (pinned.isNotEmpty() && other.isNotEmpty())
                        HorizontalDivider(Modifier.padding(6.dp), color = c.hairline)
                    if (other.isNotEmpty()) TabGroup(b, other, false, Modifier.weight(1f), mobile = true)
                }
            }
            if (cramped) return@Column
            HorizontalDivider(color = c.hairline)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                RevoButton({ b.newTab() }, Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新建标签页", maxLines = 1)
                }
                ChromeAction(Icons.Outlined.VisibilityOff, "新建隐私标签页", size = 46.dp) { b.newTab(privateMode = true) }
                ChromeAction(Icons.Rounded.MoreHoriz, "浏览工具", size = 46.dp) { b.panel = Panel.Tools }
            }
        }
    }
}
