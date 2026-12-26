package top.lanrhyme.horizon

import androidx.core.net.toUri
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

@Composable
fun PanelHost(b: Browser, wide: Boolean, visible: Boolean) {
    val target = b.panel.takeIf { visible }
    val motion = RevoTheme.motion
    val scrim = RevoTheme.colors.scrim
    var shown by remember { mutableStateOf<Panel?>(null) }
    val progress = remember { Animatable(0f) }
    val darkness by animateFloatAsState(
        when (target) {
            null -> 0f
            Panel.Tools -> .26f
            else -> .40f
        }, motion.timing(if (visible) 180 else 135, leaving = !visible), label = "backdrop")

    // Keep just one panel alive. A tool opening settings must not flash the page
    // between surfaces, or mount an embedded GeckoSession in two places at once.
    LaunchedEffect(target, motion) {
        val before = shown
        val sameLibrary = before.isLibrary && target.isLibrary
        if (before != null && before != target && !sameLibrary) {
            progress.animateTo(0f, motion.timing(if (visible) 75 else 135, leaving = true))
        }
        shown = target
        if (target != null) {
            val duration = when {
                before != null -> 155
                target == Panel.Tabs -> 245
                else -> 205
            }
            progress.animateTo(1f, motion.timing(duration))
        }
    }
    if (!visible && shown == null && darkness == 0f) return
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().drawBehind { drawRect(scrim.copy(alpha = darkness)) }
            .clickable(interactionSource = null, indication = null) { if (visible) b.dismissPanel() })
        val panel = shown ?: return@Box
        val right = b.look.right
        val drawer = panel == Panel.Tabs
        val search = panel == Panel.Search
        val tools = wide && panel == Panel.Tools
        val pivot = when {
            tools -> TransformOrigin(if (right) 1f else 0f, 0f)
            search -> TransformOrigin(.5f, 0f)
            else -> TransformOrigin.Center
        }
        val transform = Modifier.graphicsLayer {
            val amount = progress.value
            val remaining = 1f - amount
            transformOrigin = pivot
            if (drawer) {
                translationX = (size.width + 8.dp.toPx()) * remaining * (if (right) 1 else -1)
            } else {
                alpha = amount
                translationY = when {
                    search -> -8.dp.toPx()
                    !wide -> 28.dp.toPx()
                    tools -> 0f
                    else -> 10.dp.toPx()
                } * remaining
                val zoom = if (tools) .04f else if (wide) .016f else 0f
                scaleX = 1f - zoom * remaining
                scaleY = scaleX
            }
        }
        Panels(b, wide, panel, transform)
        if (target != panel) Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
    }
}

private val Panel?.isLibrary get() = this == Panel.History || this == Panel.Bookmarks

@Composable
private fun Panels(b: Browser, wide: Boolean, panel: Panel, modifier: Modifier) {
    val c = RevoTheme.colors
    val search = panel == Panel.Search
    val drawer = panel == Panel.Tabs
    val tools = panel == Panel.Tools
    val settings = panel == Panel.Settings || panel == Panel.Customize
    val title = when (panel) {
        Panel.Extensions -> b.addons.popup?.let { b.addons.popupTitle } ?: "扩展管理"
        Panel.Downloads -> "下载"
        Panel.TabManager -> "标签管理"
        Panel.SearchSettings -> "搜索"
        Panel.Split -> "选择并排浏览的标签"
        Panel.Site -> "网站信息"
        Panel.Privacy -> "隐私与安全"
        Panel.Passwords -> "登录信息和密码"
        Panel.Account -> "Firefox 账户"
        Panel.Essentials -> "常用网站"
        Panel.History, Panel.Bookmarks -> "资料库"
        Panel.Settings, Panel.Customize -> "设置"
        else -> "浏览工具"
    }
    val width = when {
        settings -> 960.dp
        search -> 650.dp
        drawer -> 310.dp
        tools || panel == Panel.Site -> 376.dp
        panel == Panel.Extensions -> 720.dp
        else -> 590.dp
    }
    val align = when {
        drawer -> if (b.look.right) Alignment.CenterEnd else Alignment.CenterStart
        search -> Alignment.TopCenter
        tools && wide -> if (b.look.right) Alignment.TopEnd else Alignment.TopStart
        wide -> Alignment.Center
        else -> Alignment.BottomCenter
    }
    val shape = RevoSmoothCornerShape(RevoTheme.corners.dialog)
    val color = if (drawer) androidx.compose.ui.graphics.lerp(c.bg, b.look.scene.seed, .12f) else c.bg
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), align) {
        val gap = if (wide) 18.dp else 6.dp
        val surface = when {
            search -> Modifier.heightIn(max = 475.dp)
            tools -> Modifier.heightIn(max = 650.dp)
            panel == Panel.Site || panel == Panel.Split -> Modifier.heightIn(max = 540.dp)
            drawer -> Modifier.fillMaxHeight()
            else -> Modifier.heightIn(max = if (settings) 790.dp else 760.dp).fillMaxHeight(if (wide) .9f else .98f)
        }
        // Keep the search field anchored while the keyboard animates, including
        // when the remaining height crosses the desktop/phone layout threshold.
        val top = if (search) (maxHeight - 240.dp).coerceIn(0.dp, if (wide) 44.dp else 12.dp) else 0.dp
        Column(Modifier.padding(top = top).padding(if (drawer) 4.dp else gap).then(modifier)
            .semantics { paneTitle = if (search) "搜索" else if (drawer) "标签侧栏" else title }
            .widthIn(max = width).fillMaxWidth().then(surface)
            // revoDialogSurface includes an entrance animation. Use its shape and
            // border here so the host alone owns the transform, including on reversal.
            .shadow(18.dp, shape, clip = false).clip(shape).background(color).glassBorder(shape)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .padding(if (drawer) 0.dp else if (wide) 18.dp else 12.dp)) {
            if (!search && !drawer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RevoSettingHeader(title, Modifier.weight(1f))
                    ChromeAction(Icons.Rounded.Close, "关闭", click = b::dismissPanel)
                }
                Spacer(Modifier.height(8.dp))
            }
            when (panel) {
                Panel.Extensions -> ExtensionPanel(b)
                Panel.Downloads -> DownloadsPanel(b)
                Panel.TabManager -> TabManagerPanel(b)
                Panel.SearchSettings -> RevoSettingsScrollContainer { SearchSettings(b) }
                Panel.Split -> SplitPicker(b)
                Panel.Site -> SitePanel(b)
                Panel.Privacy -> PrivacyPanel(b)
                Panel.Passwords -> PasswordPanel(b.sync.passwords)
                Panel.Account -> AccountPanel(b)
                Panel.Search -> Search(b)
                Panel.Tabs -> Sidebar(b, rail = false, drawer = true)
                Panel.History, Panel.Bookmarks -> LibraryPanel(b, panel == Panel.History)
                Panel.Settings, Panel.Customize -> BrowserSettings(b, wide, panel == Panel.Customize)
                Panel.Essentials -> EssentialsPanel(b)
                else -> Tools(b, wide)
            }
        }
    }
}

@Composable
fun LinkRow(link: Link, open: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape).revoHover().clickable(onClick = open)
        .padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SiteMark(link.url, 24.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(link.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = RevoTheme.colors.text)
            Text(link.url.toUri().host.orEmpty(), fontSize = 13.sp, color = RevoTheme.colors.subText, maxLines = 1)
        }
        trailing()
    }
}

@Composable
private fun Search(b: Browser) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RevoSearchBar(query, { query = it }, "搜索或输入网址", "清空", Modifier.weight(1f).focusRequester(focus),
            onSearch = { if (it.isNotBlank()) b.navigate(it) })
        if (query.isBlank()) ChromeAction(Icons.Rounded.Close, "关闭", click = b::dismissPanel)
        else ChromeAction(Icons.Rounded.ArrowOutward, "访问", tint = RevoTheme.colors.accent) { b.navigate(query) }
    }
    Spacer(Modifier.height(10.dp))
    val options = b.options
    val privateMode = b.tab.privateMode
    val engines = options.engines
    val selected = options.effective(b.engine, privateMode)
    Row(verticalAlignment = Alignment.CenterVertically) {
        RevoSegmentedBar(engines.map { if (it == Engine.DuckDuckGo) "Duck" else it.label },
            engines.indexOf(selected), { index ->
                val engine = engines[index]
                if (privateMode) options.choosePrivate(engine) else b.searchWith(engine)
            }, Modifier.weight(1f))
        ChromeAction(Icons.Outlined.Tune, "搜索设置", size = 38.dp) { b.panel = Panel.SearchSettings }
    }
    val q = query.trim()
    val matching = if (!options.tabs) emptyList() else b.tabs.asSequence()
        .filter { it.privateMode == privateMode && it != b.tab && it.url.isNotBlank() &&
            !it.url.isAccountFlow() && it.link.matches(q) }.take(3).toList()
    val history = if (privateMode || !options.history) emptyList() else b.library.history.links
    val bookmarks = if (options.bookmarks) b.library.bookmarks.links else emptyList()
    val openUrls = (matching.map { it.url } + b.tab.url).map { it.trimEnd('/') }.toSet()
    val suggestions = (bookmarks.asSequence() + history.asSequence())
        .filter { it.url.trimEnd('/') !in openUrls && !it.url.isAccountFlow() && it.matches(q) }
        .distinctBy { it.url.trimEnd('/') }.take(12).toList()
    LazyColumn {
        if (q.isBlank() && b.tab.url.isNotBlank()) {
            item {
                LinkRow(b.tab.link, { query = b.tab.url }) {
                    ChromeAction(Icons.Outlined.ContentCopy, "复制网址") { b.copyLink(b.tab.url) }
                    ChromeAction(Icons.Rounded.Edit, "编辑网址") { query = b.tab.url }
                }
                Text(b.tab.url, Modifier.padding(horizontal = 10.dp), color = RevoTheme.colors.subText, fontSize = 12.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (q.isNotEmpty()) item {
            RevoListItem(q, Modifier.revoHover().clickable { b.navigate(q) },
                leadingContent = { Icon(Icons.Rounded.Search, null, tint = RevoTheme.colors.accent) })
        }
        items(matching) { page ->
            LinkRow(page.link, { b.select(page) }) { RevoBadge("切换标签", dense = true) }
        }
        items(suggestions) { link -> LinkRow(link, { b.navigate(link.url) }) }
    }
}

private fun Link.matches(q: String) = title.contains(q, true) || url.contains(q, true)

@Composable
private fun LibraryPanel(b: Browser, history: Boolean) {
    val shelf = if (history) b.library.history else b.library.bookmarks
    var query by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Link?>(null) }
    var folder by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    RevoSegmentedBar(listOf("书签", "历史记录"), if (history) 1 else 0, {
        b.panel = if (it == 1) Panel.History else Panel.Bookmarks
    })
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RevoSearchBar(query, { query = it }, "按标题或网址筛选", "清空", Modifier.weight(1f))
        if (history) Action(Icons.Rounded.DeleteSweep, "清空记录", shelf.links.isNotEmpty()) { confirm = true }
        else Action(Icons.Rounded.CreateNewFolder, "新建书签文件夹") { adding = !adding }
    }
    if (!history) {
        if (adding) Row(verticalAlignment = Alignment.CenterVertically) {
            RevoTextInput(name, { name = it }, "在移动书签中新建文件夹", Modifier.weight(1f))
            Action(Icons.Rounded.Check, "创建", name.isNotBlank()) {
                b.library.folder(name)
                name = ""
                adding = false
            }
        }
        FolderChips(b.library, folder, true) { folder = it }
    }
    val matches = shelf.links.filter { it.matches(query) && (history || folder == null || b.library.parents[it.guid] == folder) }
    if (matches.isEmpty()) RevoEmptyState(when {
        query.isNotEmpty() -> "没有匹配的网页"
        history -> "访问过的网页会显示在这里"
        else -> "点击地址栏的书签图标收藏网页"
    }, Modifier.fillMaxWidth().padding(vertical = 24.dp), icon = {
        Icon(if (history) Icons.Rounded.History else Icons.Rounded.BookmarkBorder, null)
    })
    LazyColumn {
        items(matches) { link ->
            LinkRow(link, { b.navigate(link.url) }) {
                if (!history) Action(Icons.Rounded.Edit, "编辑书签") { editing = link }
                Action(Icons.Rounded.DeleteOutline, "移除") { shelf.update(link, true) }
            }
        }
    }
    editing?.let { link ->
        EditBookmark(link, b.library) { editing = null }
    }
    if (confirm) RevoConfirmDialog("清空历史记录？", "将删除此设备上的全部浏览记录。", "清空", "取消",
        { b.closed.clear(); shelf.update(); confirm = false }, { confirm = false }, isDestructive = true)
}

@Composable
private fun Tools(b: Browser, wide: Boolean) {
    val context = LocalContext.current
    val c = RevoTheme.colors
    val scroll = rememberScrollState()
    Box {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RevoMenuItem("书签", { b.panel = Panel.Bookmarks }, Modifier.weight(1f), iconColor = c.accent) {
                    Icon(Icons.Outlined.BookmarkBorder, null)
                }
                RevoMenuItem("历史", { b.panel = Panel.History }, Modifier.weight(1f), iconColor = c.accent) {
                    Icon(Icons.Rounded.History, null)
                }
                RevoMenuItem("扩展", { b.panel = Panel.Extensions }, Modifier.weight(1f), iconColor = c.accent) {
                    Icon(Icons.Outlined.Extension, null)
                }
                RevoMenuItem("设置", { b.panel = Panel.Settings }, Modifier.weight(1f), iconColor = c.accent) {
                    Icon(Icons.Outlined.Settings, null)
                }
            }
            if (b.tab.url.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RevoMenuItem(if (b.tab.pinned) "取消固定" else "固定",
                        { b.pin(b.tab); b.panel = Panel.None }, Modifier.weight(1f)) { Icon(Icons.Outlined.PushPin, null) }
                    RevoMenuItem("查找", { b.panel = Panel.Find }, Modifier.weight(1f)) { Icon(Icons.Rounded.Search, null) }
                    RevoMenuItem("分享", {
                        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, b.tab.url)
                        context.startActivity(Intent.createChooser(share, null))
                        b.panel = Panel.None
                    }, Modifier.weight(1f)) { Icon(Icons.Outlined.Share, null) }
                    if (!b.tab.error && b.tab.progress == 100) {
                        RevoMenuItem("存 PDF", { b.panel = Panel.None; b.exportPdf() }, Modifier.weight(1f)) {
                            Icon(Icons.Outlined.PictureAsPdf, null)
                        }
                    }
                }
            }
            RevoSettingGroup {
                item { Tool(Icons.Outlined.Download, if (b.downloads.activeCount == 0) "下载" else "下载 · ${b.downloads.activeCount} 项进行中") { b.panel = Panel.Downloads } }
                item { Tool(Icons.Outlined.Layers, "标签管理") { b.panel = Panel.TabManager } }
                if (wide && b.tab.url.isNotEmpty()) item {
                    Tool(Icons.Outlined.ViewWeek, if (b.split == null) "并排浏览" else "退出分屏") {
                        if (b.split == null) b.panel = Panel.Split else { b.single(); b.panel = Panel.None }
                    }
                }
                if (wide) item {
                    Tool(Icons.Rounded.Fullscreen, if (b.compact) "退出专注模式" else "专注模式") {
                        b.compact = !b.compact
                        b.panel = Panel.None
                    }
                }
                item { Tool(Icons.Outlined.VisibilityOff, "新建隐私标签页") { b.newTab(privateMode = true) } }
                if (!b.tab.privateMode && b.closed.isNotEmpty()) item { Tool(Icons.Rounded.Restore, "重新打开关闭的标签页") { b.undoClose() } }
                if (b.tab.url.isNotEmpty()) {
                    item { Tool(Icons.Outlined.ContentCopy, "复制网址") { b.copyLink(b.tab.url); b.panel = Panel.None } }
                    item { Tool(Icons.Outlined.Shield, "网站信息与权限") { b.panel = Panel.Site } }
                    item { RevoSettingSwitch("桌面版网站", b.tab.desktop, { b.desktop(); b.panel = Panel.None },
                        icon = { Icon(Icons.Outlined.DesktopWindows, null, tint = c.accent) }) }
                }
            }
            RevoSettingGroup {
                item { Tool(Icons.Outlined.GridView, "管理常用网站") { b.panel = Panel.Essentials } }
                item { Tool(Icons.Rounded.Sync, "Firefox 同步") { b.panel = Panel.Account } }
            }
        }
        RevoTopRightScrollIndicator(scroll, endPadding = 0.dp)
    }
}

@Composable
fun Tool(icon: ImageVector, name: String, action: () -> Unit) {
    RevoListItem(name, Modifier.clip(RevoTheme.current.smoothCardShape).revoHover().clickable(onClick = action),
        leadingContent = { Icon(icon, null, tint = RevoTheme.colors.accent) },
        trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = RevoTheme.colors.subText) })
}
