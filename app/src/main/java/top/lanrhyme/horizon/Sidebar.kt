package top.lanrhyme.horizon

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

@Composable
fun ChromeAction(icon: ImageVector, label: String, enabled: Boolean = true, size: Dp = 40.dp,
                 tint: Color = RevoTheme.colors.text, click: () -> Unit) {
    RevoTooltip(label, placement = RevoTooltipPlacement.Below) {
        RevoIconButton(label, click, enabled = enabled, size = size, tint = tint,
            iconSize = if (size < 38.dp) 17.dp else 20.dp) { color, dim ->
            Icon(icon, null, Modifier.size(dim), tint = color)
        }
    }
}

internal val Tab.caption get() = when {
    url.isNotEmpty() -> link.title
    privateMode -> "隐私浏览"
    else -> "新标签页"
}

@Composable
fun Sidebar(b: Browser, rail: Boolean, drawer: Boolean = false) {
    val c = RevoTheme.colors
    val look = b.look
    val page = b.tab
    val tabs = b.tabs
    val groups by remember(b) { derivedStateOf { b.tabs.partition { it.pinned } } }
    val (pinned, normal) = groups
    val shape = RevoTheme.corners.smoothShape(13.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val short = maxHeight < 560.dp
        val tiny = maxHeight < 385.dp
        val dense = look.dense || short
        val showFooter = look.showFooter && maxHeight >= (if (dense) 590.dp else 655.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = if (rail) 8.dp else 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (rail) {
                ChromeAction(Icons.Rounded.VerticalSplit, "展开侧栏") { look.collapsed = false }
                if (!tiny) ChromeAction(Icons.Rounded.Search, "搜索或输入网址") { b.panel = Panel.Search }
                if (!tiny) SpacePicker(b, true)
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    ChromeAction(Icons.AutoMirrored.Rounded.ArrowBack, "后退", page.back) { page.session?.goBack() }
                    ChromeAction(Icons.AutoMirrored.Rounded.ArrowForward, "前进", page.forward) { page.session?.goForward() }
                    ReloadAction(b)
                    Spacer(Modifier.weight(1f))
                    if (!drawer && this@BoxWithConstraints.maxWidth >= 264.dp && page.url.isNotEmpty()) {
                        val paired = b.split != null
                        ChromeAction(Icons.Outlined.ViewWeek, if (paired) "退出分屏" else "并排浏览",
                            tint = if (paired) c.accent else c.text) {
                            if (paired) b.single() else b.panel = Panel.Split
                        }
                    }
                    ChromeAction(if (drawer) Icons.Rounded.Close else Icons.Rounded.VerticalSplit,
                        if (drawer) "关闭侧栏" else "折叠侧栏") {
                        if (drawer) b.panel = Panel.None else look.collapsed = true
                    }
                    ChromeAction(Icons.Rounded.MoreHoriz, "浏览工具") { b.panel = Panel.Tools }
                }
                if (!tiny) {
                    Spacer(Modifier.height(8.dp))
                    Location(b)
                }
                if (!short && look.essentials && b.workspace.essentials.isNotEmpty()) {
                    Spacer(Modifier.height(if (dense) 6.dp else 12.dp))
                    val sites = b.workspace.essentials
                    RevoReorderable(sites, { it.url }, { from, to ->
                        b.workspace.updateEssentials(sites.toMutableList().apply { add(to, removeAt(from)) })
                    }, columns = 4) { link, dragging ->
                        Box(Modifier.height(if (dense) 39.dp else 46.dp).fillMaxWidth().siteAction(shape) { b.openSite(link) }
                            .background(if (dragging) c.accent.copy(.3f) else c.panelHi.copy(.62f))
                            .glassBorder(shape)
                            .semantics { contentDescription = link.title }, Alignment.Center) {
                            val scale by animateFloatAsState(if (dragging) 1.12f else 1f, RevoTheme.motion.springSoft,
                                label = "essentialDrag")
                            Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                                SiteMark(link.url, if (dense) 20.dp else 23.dp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(if (dense) 4.dp else 12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SpacePicker(b, false) }
                    if (!page.privateMode && b.closed.isNotEmpty()) ChromeAction(Icons.Rounded.Restore, "重新打开关闭的标签页", size = 36.dp) { b.undoClose() }
                    TabCount(tabs.size) { b.panel = Panel.TabManager }
                }
            }
            if (pinned.isNotEmpty()) {
                TabGroup(b, pinned, rail, Modifier.heightIn(max = (this@BoxWithConstraints.maxHeight * .21f).coerceAtLeast(48.dp)))
            }
            HorizontalDivider(Modifier.padding(horizontal = 6.dp, vertical = if (dense) 3.dp else 8.dp), color = c.hairline)
            if (rail) {
                ChromeAction(Icons.Rounded.Add, "新建标签页", tint = c.accent) { b.newTab() }
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).height(if (dense) 38.dp else 44.dp).clip(shape).revoHover(shape = shape)
                    .clickable { b.newTab() }.padding(start = 11.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(21.dp), tint = c.icon)
                    Text("新建标签页", color = c.text.copy(.78f), fontSize = 14.sp)
                }
                ChromeAction(Icons.Outlined.VisibilityOff, "新建隐私标签", tint = c.icon) { b.newTab(privateMode = true) }
            }
            Box(Modifier.weight(1f)) { TabGroup(b, normal, rail, Modifier.fillMaxSize()) }
            if (rail) {
                if (showFooter) {
                    ChromeAction(Icons.Rounded.BookmarkBorder, "书签") { b.panel = Panel.Bookmarks }
                    ChromeAction(Icons.Outlined.Extension, "扩展") { b.panel = Panel.Extensions }
                }
                ChromeAction(Icons.Rounded.MoreHoriz, "浏览工具") { b.panel = Panel.Tools }
            } else {
                if (showFooter) {
                    FooterItem("书签", Icons.Rounded.BookmarkBorder, dense) { b.panel = Panel.Bookmarks }
                    FooterItem("历史记录", Icons.Rounded.History, dense) { b.panel = Panel.History }
                    FooterItem("扩展管理", Icons.Outlined.Extension, dense) { b.panel = Panel.Extensions }
                }
                if (!tiny) {
                    HorizontalDivider(Modifier.padding(6.dp), color = c.hairline)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clip(shape).revoHover(shape = shape).clickable { b.panel = Panel.Account }
                            .padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (b.sync.email.isBlank()) HorizonMark(30.dp) else RevoAvatar(b.sync.email.take(1).uppercase(), size = 30.dp)
                            Text(b.sync.email.ifBlank { "Horizon" }, fontSize = if (b.sync.email.isBlank()) 17.sp else 13.sp,
                                fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!drawer) ChromeAction(Icons.Rounded.Fullscreen, "专注模式") { b.compact = true }
                        ChromeAction(Icons.Outlined.Settings, "设置") { b.panel = Panel.Settings }
                    }
                }
            }
        }
    }
}

@Composable
fun ReloadAction(b: Browser) {
    val page = b.tab
    if (page.loading) ChromeAction(Icons.Rounded.Close, "停止加载") { page.session?.stop(); page.endLoad() }
    else ChromeAction(Icons.Rounded.Refresh, "刷新", page.url.isNotEmpty()) {
        if (page.error) b.reload() else page.session?.reload()
    }
}

@Composable
fun Location(b: Browser, modifier: Modifier = Modifier) {
    val page = b.tab
    val c = RevoTheme.colors
    val shape = RevoTheme.corners.smoothShape(14.dp)
    val home = page.url.isEmpty()
    val bookmarks = b.library.bookmarks.links
    val saved = remember(bookmarks, page.url) { !home && bookmarks.any { it.url == page.url } }
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(c.panelHi.copy(.77f))
        .glassBorder(shape).revoHover(shape = shape).clickable { b.panel = Panel.Search },
        verticalAlignment = Alignment.CenterVertically) {
        if (home) Icon(Icons.Rounded.Search, null, Modifier.padding(horizontal = 12.dp).size(18.dp), tint = c.icon)
        else {
            val insecure = page.url.startsWith("http://", true)
            val icon = when {
                insecure -> Icons.Outlined.WarningAmber
                page.privateMode -> Icons.Outlined.VisibilityOff
                else -> Icons.Outlined.Shield
            }
            ChromeAction(icon, if (insecure) "未加密连接 · 网站信息与权限" else "网站信息与权限",
                tint = if (insecure) c.warning else c.accent) { b.panel = Panel.Site }
        }
        Text(if (home) "搜索或输入网址" else page.url.toUri().authority.orEmpty().substringAfterLast('@').removePrefix("www."),
            Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (home) c.text.copy(.63f) else c.text)
        if (page.readerAvailable) ChromeAction(if (page.reading) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.MenuBook,
            if (page.reading) "退出阅读模式" else "阅读模式", size = 34.dp, click = b.reader::toggle)
        if (!home) ChromeAction(if (saved) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            if (saved) "取消收藏" else "收藏", tint = if (saved) c.accent else c.icon) { b.library.bookmarks.update(page.link, saved) }
    }
}

@Composable
private fun TabCount(count: Int, onClick: () -> Unit) {
    val c = RevoTheme.colors
    RevoTooltip("管理标签页", placement = RevoTooltipPlacement.Below) {
        Box(Modifier.sizeIn(minWidth = 38.dp, minHeight = 38.dp).clip(CircleShape).revoHover(shape = CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = "管理标签页" }, Alignment.Center) {
            RevoAnimatedNumber(count, Modifier.background(c.accent.copy(.12f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp), color = c.accent,
                style = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp, fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun FooterItem(title: String, icon: ImageVector, dense: Boolean, onClick: () -> Unit) {
    val c = RevoTheme.colors
    val shape = RevoTheme.corners.smoothShape(12.dp)
    Row(Modifier.fillMaxWidth().height(if (dense) 37.dp else 43.dp).clip(shape).revoHover(shape = shape).clickable(onClick = onClick)
        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Icon(icon, null, Modifier.size(19.dp), tint = c.text.copy(.75f))
        Text(title, color = c.text.copy(.9f), fontSize = 14.sp)
    }
}

@Composable
internal fun TabGroup(b: Browser, pages: List<Tab>, rail: Boolean, modifier: Modifier,
    mobile: Boolean = false, filtering: Boolean = false) {
    val state = rememberLazyGridState()
    val active = pages.indexOf(b.tab)
    val motion = RevoTheme.motion
    val dense = b.look.dense
    val space = b.tab.space.id
    LaunchedEffect(b.tab.id, active, state, dense, rail) {
        if (active >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == active &&
                it.offset.y >= 0 && it.offset.y + it.size.height <= state.layoutInfo.viewportEndOffset }) {
            if (motion != RevoMotion.Off && state.layoutInfo.visibleItemsInfo.isNotEmpty() &&
                kotlin.math.abs(active - state.firstVisibleItemIndex) < 12) state.animateScrollToItem(active)
            else state.scrollToItem(active)
        }
    }
    var opened by remember(space, rail, b.tab.id) { mutableStateOf<Pair<String, RevoSwipeSide>?>(null) }
    Box(modifier) {
        RevoReorderable(pages, { it.id }, { from, to -> b.move(pages, from, to) },
            if (pages.firstOrNull()?.pinned == true) Modifier else Modifier.fillMaxHeight(),
            state = state, enabled = !filtering) { page, held ->
            val c = RevoTheme.colors
            val current = page === b.tab
            val caption = if (page.privateMode && !b.tab.privateMode && b.look.hidePrivate) "隐私浏览" else page.caption
            val shape = RevoTheme.corners.smoothShape(13.dp)
            val fill by animateColorAsState(when {
                held -> lerp(c.panelHi, c.accent, .32f)
                !current && (b.split?.first == page || b.split?.second == page) -> c.accent.copy(.1f)
                current -> if (RevoTheme.current.dark) lerp(c.panelHi, c.accent, .17f) else Color.White.copy(.88f)
                else -> Color.Transparent
            }, motion.colorSpec(), label = "tab")
            val highlight by animateFloatAsState(if (current) 1f else 0f, motion.timing(180), label = "selected")
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val scale by animateFloatAsState(if (pressed && !held) .978f else 1f, motion.timing(if (pressed) 80 else 140), label = "tabPress")
            val pinLabel = if (page.pinned) "取消固定" else "固定"
            val side = opened?.takeIf { it.first == page.id }?.second ?: RevoSwipeSide.Closed
            RevoSwipeAction(side, { opened = if (it == RevoSwipeSide.Closed) null else page.id to it },
                enabled = !rail, modifier = Modifier.padding(vertical = if (dense) 1.dp else 2.dp),
                start = RevoSwipeOption(pinLabel) { b.pin(page) },
                end = RevoSwipeOption("关闭", destructive = true) { b.close(page) }) {
                Row(Modifier.fillMaxWidth().height(if (mobile) { if (dense) 48.dp else 62.dp } else if (dense) 38.dp else 46.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape)
                    .drawBehind {
                        drawRect(fill)
                        val half = 8.dp.toPx() * highlight
                        if (half > 0f) {
                            val x = 2.dp.toPx()
                            drawLine(c.accent, Offset(x, center.y - half), Offset(x, center.y + half),
                                3.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    .then(if (current) Modifier.glassBorder(shape) else Modifier)
                    .revoHover(shape = shape).clickable(source, LocalIndication.current) { b.select(page) }
                    .semantics { selected = current; contentDescription = caption },
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(44.dp).fillMaxHeight(), Alignment.Center) {
                        if (page.sleeping) {
                            Icon(Icons.Outlined.Bedtime, "休眠中", Modifier.size(18.dp), tint = c.icon)
                        } else if (page.loading) RevoCircularProgressIndicator(modifier = Modifier.size(17.dp))
                        else SiteMark(page.url, if (dense) 18.dp else 21.dp, privateMode = page.privateMode)
                    }
                    if (!rail) {
                        Column(Modifier.weight(1f)) {
                            Text(caption, color = if (current) c.text else c.text.copy(.84f),
                                fontSize = if (mobile) 15.sp else 14.sp, fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (mobile && !dense && page.url.isNotEmpty()) {
                                val secondary = if (page.privateMode) "隐私标签"
                                    else page.url.toUri().host.orEmpty().removePrefix("www.")
                                Text(secondary, fontSize = 12.sp, color = c.subText,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (page.pinned || (current && page.url.isNotEmpty())) ChromeAction(
                            if (page.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, pinLabel,
                            size = if (mobile) 44.dp else 34.dp, tint = if (page.pinned) c.accent else c.icon) { b.pin(page) }
                        if (!page.pinned) ChromeAction(Icons.Rounded.Close, "关闭标签", size = if (mobile) 44.dp else 34.dp, tint = c.icon) { b.close(page) }
                        Spacer(Modifier.width(4.dp))
                    }
                }
            }
        }
        RevoTopRightScrollIndicator(state, endPadding = 0.dp)
    }
}
