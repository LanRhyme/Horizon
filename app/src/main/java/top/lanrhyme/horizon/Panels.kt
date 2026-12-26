package top.lanrhyme.horizon

import androidx.core.net.toUri
import androidx.compose.foundation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.chrisbanes.haze.*
import top.reverienook.revo.ui.*

private val Panel?.frosted get() = this == Panel.Search || this == Panel.Tabs || this == Panel.Tools

@Composable
internal fun PanelHost(b: Browser, wide: Boolean, visible: Boolean, blurAddress: Boolean,
                       sideSearchWidth: Dp?, content: @Composable (HazeState?) -> Unit) {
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
    // The address field and panels sample only the page and wallpaper, never
    // their own controls, the scrim, or a private tab.
    val glass = if ((blurAddress || target.frosted || shown.frosted) && !b.tab.privateMode &&
        RevoTheme.current.blurEnabled && RevoTheme.supportsBlur) rememberHazeState(blurEnabled = true) else null
    content(glass)
    if (!visible && shown == null && darkness == 0f) return
    // The scrim owns the whole window. Only the panel avoids bars and the keyboard.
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
            search -> TransformOrigin(.5f, if (wide) 0f else 1f)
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
                    search -> if (wide) -8.dp.toPx() else 16.dp.toPx()
                    !wide -> 28.dp.toPx()
                    tools -> 0f
                    else -> 10.dp.toPx()
                } * remaining
                val zoom = if (tools) .04f else if (wide) .016f else 0f
                scaleX = 1f - zoom * remaining
                scaleY = scaleX
            }
        }
        Panels(b, wide, panel, transform, glass, sideSearchWidth)
        if (target != panel) Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
    }
}

private val Panel?.isLibrary get() = this == Panel.History || this == Panel.Bookmarks

@Composable
private fun Panels(b: Browser, wide: Boolean, panel: Panel, modifier: Modifier, glass: HazeState?, sideSearchWidth: Dp?) {
    val c = RevoTheme.colors
    val search = panel == Panel.Search
    val sideSearch = search && sideSearchWidth != null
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
        else -> if (b.tab.url.isEmpty()) "浏览工具" else "页面菜单"
    }
    val width = when {
        settings -> 960.dp
        search && sideSearchWidth != null -> sideSearchWidth - 8.dp
        search -> 650.dp
        drawer -> if (wide) 310.dp else 384.dp
        tools || panel == Panel.Site -> 376.dp
        panel == Panel.Extensions -> 720.dp
        else -> 590.dp
    }
    val align = when {
        drawer -> if (b.look.right) Alignment.CenterEnd else Alignment.CenterStart
        sideSearch -> if (b.look.right) Alignment.TopEnd else Alignment.TopStart
        search && wide -> Alignment.TopCenter
        tools && wide -> if (b.look.right) Alignment.TopEnd else Alignment.TopStart
        wide -> Alignment.Center
        else -> Alignment.BottomCenter
    }
    val shape = RevoSmoothCornerShape(RevoTheme.corners.dialog)
    val color = if (drawer) androidx.compose.ui.graphics.lerp(c.bg, b.look.scene.seed, .12f) else c.bg
    val phoneSearch = search && !wide
    val fill = if (glass != null && panel.frosted && !phoneSearch) {
        val alpha = if (b.tab.url.isNotEmpty()) .95f else .92f
        val style = remember(color, c.bg, alpha) {
            HazeStyle(backgroundColor = c.bg, tint = HazeTint(color.copy(alpha = alpha)),
                blurRadius = 30.dp, noiseFactor = .025f)
        }
        Modifier.hazeEffect(state = glass, style = style)
    } else Modifier.background(color)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), align) {
        val gap = if (sideSearch) 4.dp else if (wide) 18.dp else 6.dp
        val shortSearch = search && maxHeight < 214.dp
        val surface = when {
            search -> Modifier.heightIn(max = 475.dp)
            tools -> Modifier.heightIn(max = 650.dp)
            panel == Panel.Site || panel == Panel.Split -> Modifier.heightIn(max = 540.dp)
            drawer -> Modifier.fillMaxHeight()
            else -> Modifier.heightIn(max = if (settings) 790.dp else 760.dp).fillMaxHeight(if (wide) .9f else .98f)
        }
        // Keep the search field anchored while the keyboard animates, including
        // when the remaining height crosses the desktop/phone layout threshold.
        val top = when {
            // Align the editor with the address field below the navigation buttons.
            sideSearch -> (maxHeight - 140.dp).coerceIn(0.dp, 42.dp)
            search && wide -> (maxHeight - 240.dp).coerceIn(0.dp, 44.dp)
            else -> 0.dp
        }
        // On phones only the suggestions get a panel. The field and the two
        // actions each have their own surface above the keyboard.
        val card = Modifier.shadow(18.dp, shape, clip = false).clip(shape).then(fill).glassBorder(shape)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
        Column(Modifier.padding(top = top).padding(if (drawer) 4.dp else gap).then(modifier)
            .semantics { paneTitle = if (search) "搜索" else if (drawer) "标签侧栏" else title }
            .then(if (drawer && !wide) Modifier.width(minOf(width, maxWidth * .91f))
                else Modifier.widthIn(max = width).fillMaxWidth()).then(surface)
            .then(if (phoneSearch) Modifier.padding(horizontal = 6.dp) else card)
            .padding(when {
                drawer || phoneSearch -> 0.dp
                sideSearch -> 8.dp
                shortSearch -> 6.dp
                wide -> 18.dp
                else -> 12.dp
            })) {
            if (!search && !drawer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RevoSettingHeader(title, Modifier.weight(1f))
                    ChromeAction(Tabler.X, "关闭", click = b::dismissPanel)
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
                Panel.Search -> Search(b, shortSearch, phoneSearch, sideSearch, glass, modifier = card)
                Panel.Tabs -> if (wide) Sidebar(b, rail = false, drawer = true) else PhoneTabs(b)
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

// RevoSearchBar paints a solid fill. Use the address surface under the editor
// so the blur never fades the caret, text or clear button.
@Composable
private fun PhoneSearchField(
    query: String,
    onChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    glass: HazeState?,
    modifier: Modifier = Modifier,
) {
    val colors = RevoTheme.colors
    val focus = LocalFocusManager.current
    val hint = "搜索或输入网址"
    BasicTextField(
        value = query, onValueChange = onChange, singleLine = true,
        textStyle = LocalTextStyle.current.copy(color = colors.text, fontSize = 15.sp),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            focus.clearFocus()
            onSearch(query)
        }),
        modifier = modifier.heightIn(min = 44.dp).shadow(6.dp, CircleShape)
            .addressSurface(glass, colors.panelHi).glassBorder(CircleShape)
            .border(1.dp, colors.accent.copy(alpha = .68f), CircleShape)
            .semantics { contentDescription = hint }
            .onPreviewKeyEvent {
                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown && query.isNotEmpty()) {
                    onChange("")
                    true
                } else false
            }.padding(start = 14.dp, end = 5.dp),
    ) { editor ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Tabler.Search, null, Modifier.size(19.dp), tint = colors.text)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(hint, color = colors.text.copy(alpha = .82f), fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                editor()
            }
            if (query.isNotEmpty()) ChromeAction(Tabler.CircleX, "清空", size = 36.dp) { onChange("") }
        }
    }
}

@Composable
private fun ColumnScope.Search(b: Browser, compact: Boolean, bottom: Boolean, side: Boolean,
                               glass: HazeState?, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val options = b.options
    val privateMode = b.tab.privateMode
    val engines = options.engines
    val selected = options.effective(b.engine, privateMode)
    fun choose(engine: Engine) {
        if (privateMode) options.choosePrivate(engine) else b.searchWith(engine)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    @Composable fun EngineMenu() {
        var menu by remember { mutableStateOf(false) }
        if (side) {
            RevoTextButton({ menu = true }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(selected.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Tabler.ChevronDown, null, Modifier.size(15.dp))
                }
            }
        } else ChromeAction(Tabler.AdjustmentsHorizontal, "搜索引擎 · ${selected.label}", size = 44.dp) { menu = true }
        RevoDropdownMenu(menu, { menu = false }) {
            engines.forEach { engine ->
                RevoDropdownMenuItem(engine.label, { menu = false; choose(engine) }, selected = engine == selected)
            }
            RevoDropdownMenuItem("搜索设置", { menu = false; b.panel = Panel.SearchSettings })
        }
    }
    @Composable fun SubmitOrClose() {
        if (query.isBlank()) ChromeAction(Tabler.X, "关闭", click = b::dismissPanel)
        else ChromeAction(Tabler.ArrowUpRight, "访问", tint = RevoTheme.colors.accent) { b.navigate(query) }
    }
    @Composable fun Field() {
        val button = if (bottom) Modifier.size(44.dp).shadow(5.dp, CircleShape)
            .background(RevoTheme.colors.bg) else Modifier
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val input = Modifier.weight(1f).focusRequester(focus)
            val submit: (String) -> Unit = { if (it.isNotBlank()) b.navigate(it) }
            if (bottom) PhoneSearchField(query, { query = it }, submit, glass, input)
            else RevoSearchBar(query, { query = it }, "搜索或输入网址", "清空", input, onSearch = submit)
            if (!side && (compact || bottom)) Box(button, Alignment.Center) { EngineMenu() }
            if (bottom) {
                Box(button, Alignment.Center) {
                    ChromeAction(Tabler.X, "取消", size = 44.dp, click = b::dismissPanel)
                }
            } else if (!side) SubmitOrClose()
        }
    }
    if (!bottom) {
        Field()
        if (side) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { EngineMenu() }
                SubmitOrClose()
            }
        } else if (!compact) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RevoSegmentedBar(engines.map { if (it == Engine.DuckDuckGo) "Duck" else it.label },
                    engines.indexOf(selected), { choose(engines[it]) }, Modifier.weight(1f))
                ChromeAction(Tabler.AdjustmentsHorizontal, "搜索设置", size = 38.dp) { b.panel = Panel.SearchSettings }
            }
        }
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
    val hasResults = q.isNotEmpty() || b.tab.url.isNotBlank() || matching.isNotEmpty() || suggestions.isNotEmpty()
    val results = if (bottom && hasResults) Modifier.padding(bottom = 10.dp).then(modifier)
        .padding(if (compact) 6.dp else 12.dp) else Modifier
    LazyColumn(Modifier.weight(1f, fill = false).then(results), reverseLayout = bottom) {
        if (q.isBlank() && b.tab.url.isNotBlank()) {
            item {
                LinkRow(b.tab.link, { query = b.tab.url }) {
                    ChromeAction(Tabler.Copy, "复制网址") { b.copyLink(b.tab.url) }
                    ChromeAction(Tabler.Pencil, "编辑网址") { query = b.tab.url }
                }
                Text(b.tab.url, Modifier.padding(horizontal = 10.dp), color = RevoTheme.colors.subText, fontSize = 12.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (q.isNotEmpty() && (!compact || matching.isEmpty() && suggestions.isEmpty())) item {
            RevoListItem(q, Modifier.revoHover().clickable { b.navigate(q) },
                leadingContent = { Icon(Tabler.Search, null, tint = RevoTheme.colors.accent) })
        }
        items(matching) { page ->
            LinkRow(page.link, { b.select(page) }) { RevoBadge("切换标签", dense = true) }
        }
        items(suggestions) { link -> LinkRow(link, { b.navigate(link.url) }) }
    }
    if (bottom) Field()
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
        if (history) Action(Tabler.TrashX, "清空记录", shelf.links.isNotEmpty()) { confirm = true }
        else Action(Tabler.FolderPlus, "新建书签文件夹") { adding = !adding }
    }
    if (!history) {
        if (adding) Row(verticalAlignment = Alignment.CenterVertically) {
            RevoTextInput(name, { name = it }, "在移动书签中新建文件夹", Modifier.weight(1f))
            Action(Tabler.Check, "创建", name.isNotBlank()) {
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
        Icon(if (history) Tabler.History else Tabler.Bookmark, null)
    })
    LazyColumn {
        items(matches) { link ->
            LinkRow(link, { b.navigate(link.url) }) {
                if (!history) Action(Tabler.Pencil, "编辑书签") { editing = link }
                Action(Tabler.Trash, "移除") { shelf.update(link, true) }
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
    val c = RevoTheme.colors
    val scroll = rememberScrollState()
    Box {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val page = b.tab
            val web = page.url.isNotEmpty()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (web) {
                    val saved = b.library.bookmarks.links.any { it.url == page.url }
                    RevoMenuItem(if (saved) "已收藏" else "收藏", {
                        b.library.bookmarks.update(page.link, saved)
                        b.panel = Panel.None
                    }, Modifier.weight(1f), iconColor = c.accent) {
                        Icon(if (saved) Tabler.BookmarkFilled else Tabler.Bookmark, null)
                    }
                    RevoMenuItem("查找", { b.panel = Panel.Find }, Modifier.weight(1f), iconColor = c.accent) {
                        Icon(Tabler.Search, null)
                    }
                } else {
                    RevoMenuItem("书签", { b.panel = Panel.Bookmarks }, Modifier.weight(1f), iconColor = c.accent) {
                        Icon(Tabler.Bookmark, null)
                    }
                    RevoMenuItem("历史", { b.panel = Panel.History }, Modifier.weight(1f), iconColor = c.accent) {
                        Icon(Tabler.History, null)
                    }
                }
                RevoMenuItem("扩展", { b.panel = Panel.Extensions }, Modifier.weight(1f), iconColor = c.accent) {
                    Icon(Tabler.Puzzle, null)
                }
                RevoMenuItem("设置", { b.panel = Panel.Settings }, Modifier.weight(1f), iconColor = c.accent) {
                    Icon(Tabler.Settings, null)
                }
            }
            if (web) RevoSettingGroup {
                if (page.readerAvailable || page.reading) item {
                    Tool(Tabler.Article, if (page.reading) "退出阅读模式" else "阅读模式") {
                        b.panel = Panel.None
                        b.reader.toggle()
                    }
                }
                item { Tool(Tabler.Shield, "网站信息与权限") { b.panel = Panel.Site } }
                item { RevoSettingSwitch("桌面版网站", page.desktop, { b.desktop(); b.panel = Panel.None },
                    icon = { Icon(Tabler.DeviceDesktop, null, tint = c.accent) }) }
                item { Tool(Tabler.Copy, "复制网址") { b.copyLink(page.url); b.panel = Panel.None } }
                if (!page.error && !page.loading) item {
                    Tool(Tabler.FileTypePdf, "另存为 PDF") { b.panel = Panel.None; b.exportPdf() }
                }
            }
            RevoSettingGroup {
                item { Tool(Tabler.Download, if (b.downloads.activeCount == 0) "下载" else "下载 · ${b.downloads.activeCount} 项进行中") { b.panel = Panel.Downloads } }
                item { Tool(Tabler.Plus, "新建标签页") { b.newTab(privateMode = page.privateMode) } }
                if (web) item { Tool(if (page.pinned) Tabler.PinFilled else Tabler.Pin, if (page.pinned) "取消固定" else "固定标签页") {
                    b.pin(page)
                    b.panel = Panel.None
                } }
                item { Tool(Tabler.Stack2, "标签管理") { b.panel = Panel.TabManager } }
                if (wide && b.tab.url.isNotEmpty()) item {
                    Tool(Tabler.LayoutColumns, if (b.split == null) "并排浏览" else "退出分屏") {
                        if (b.split == null) b.panel = Panel.Split else { b.single(); b.panel = Panel.None }
                    }
                }
                if (wide) item {
                    Tool(Tabler.Maximize, if (b.compact) "退出专注模式" else "专注模式") {
                        b.compact = !b.compact
                        b.panel = Panel.None
                    }
                }
                item { Tool(Tabler.EyeOff, "新建隐私标签页") { b.newTab(privateMode = true) } }
                if (!b.tab.privateMode && b.closed.isNotEmpty()) item { Tool(Tabler.Restore, "重新打开关闭的标签页") { b.undoClose() } }
            }
            RevoSettingGroup {
                item { Tool(Tabler.LayoutGrid, "管理常用网站") { b.panel = Panel.Essentials } }
                item { Tool(Tabler.Refresh, "Firefox 同步") { b.panel = Panel.Account } }
            }
        }
        RevoTopRightScrollIndicator(scroll, endPadding = 0.dp)
    }
}

@Composable
fun Tool(icon: ImageVector, name: String, action: () -> Unit) {
    RevoListItem(name, Modifier.clip(RevoTheme.current.smoothCardShape).revoHover().clickable(onClick = action),
        leadingContent = { Icon(icon, null, tint = RevoTheme.colors.accent) },
        trailingContent = { Icon(Tabler.ChevronRight, null, tint = RevoTheme.colors.subText) })
}
