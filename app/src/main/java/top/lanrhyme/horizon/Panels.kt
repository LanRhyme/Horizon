package top.lanrhyme.horizon

import androidx.core.net.toUri
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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

private val Panel?.isLibrary get() = this == Panel.History || this == Panel.Bookmarks || this == Panel.Reading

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
        Panel.History, Panel.Bookmarks, Panel.Reading -> "资料库"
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
        val sheet = !wide && !search && !drawer
        var pull by remember(panel, sheet) { mutableFloatStateOf(0f) }
        var dragging by remember(panel, sheet) { mutableStateOf(false) }
        val offset by animateFloatAsState(pull,
            if (dragging) androidx.compose.animation.core.snap() else RevoTheme.motion.timing<Float>(180),
            label = "sheetDrag")
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        val header = if (!sheet) Modifier else Modifier.draggable(
            rememberDraggableState { delta -> pull = (pull + delta).coerceAtLeast(0f) },
            Orientation.Vertical, onDragStarted = { dragging = true }, onDragStopped = { velocity ->
                if (pull > 82 * density || (pull > 12 * density && velocity > 780 * density)) b.dismissPanel()
                dragging = false
                // Carry a dismissed sheet down through the exit fade, never spring it back up.
                pull = if (b.panel == Panel.None) pull + 52 * density else 0f
            })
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
            .graphicsLayer { translationY = offset }
            .then(if (phoneSearch) Modifier.padding(horizontal = 6.dp) else card)
            .padding(when {
                drawer || phoneSearch -> 0.dp
                sideSearch -> 8.dp
                shortSearch -> 6.dp
                wide -> 18.dp
                else -> 12.dp
            })) {
            if (!search && !drawer) {
                Column(header.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (sheet) Box(Modifier.padding(bottom = 5.dp).size(34.dp, 4.dp)
                        .background(c.subText.copy(.32f), CircleShape))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tools) MenuHeading(b, Modifier.weight(1f).padding(start = 4.dp))
                        else RevoSettingHeader(title, Modifier.weight(1f))
                        ChromeAction(Tabler.X, "关闭", size = 44.dp, click = b::dismissPanel)
                    }
                }
                Spacer(Modifier.height(if (tools) 14.dp else 8.dp))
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
                Panel.History, Panel.Bookmarks, Panel.Reading -> LibraryPanel(b, panel)
                Panel.Settings, Panel.Customize -> BrowserSettings(b, wide, panel == Panel.Customize)
                Panel.Essentials -> EssentialsPanel(b)
                else -> Tools(b, wide)
            }
        }
    }
}

@Composable
fun LinkRow(link: Link, open: () -> Unit, source: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape).revoHover().clickable(onClick = open)
        .padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SiteMark(link.url, 24.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(link.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = RevoTheme.colors.text)
            val host = link.url.toUri().host.orEmpty().removePrefix("www.")
            Text(if (source == null) host else "$source · $host", fontSize = 12.sp,
                color = RevoTheme.colors.subText, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val openUrls = (matching.map { it.url } + b.tab.url).map { it.pageKey() }.toSet()
    val suggestions = localSuggestions(q, openUrls, privateMode,
        if (options.bookmarks) b.library.bookmarks.links else emptyList(),
        if (options.reading && !privateMode) b.readingList.items else emptyList(),
        if (options.history && !privateMode) b.library.history.links else emptyList())
    val results = if (bottom) Modifier.padding(bottom = 10.dp).then(modifier)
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
        if (q.isEmpty()) item {
            Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape).revoHover()
                .clickable { b.pasteAddress { query = it; focus.requestFocus() } }
                .heightIn(min = 46.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Tabler.Copy, null, Modifier.size(20.dp), tint = RevoTheme.colors.accent)
                Text("粘贴网址并访问", color = RevoTheme.colors.accent, fontSize = 14.sp)
            }
        }
        if (q.isNotEmpty() && (!compact || matching.isEmpty() && suggestions.isEmpty())) item {
            RevoListItem(q, Modifier.revoHover().clickable { b.navigate(q) },
                leadingContent = { Icon(Tabler.Search, null, tint = RevoTheme.colors.accent) })
        }
        items(matching) { page ->
            LinkRow(page.link, { b.select(page) }) { RevoBadge("切换标签", dense = true) }
        }
        items(suggestions, key = { it.link.url }) { (link, source) ->
            LinkRow(link, {
                if (source == SuggestionSource.Reading) b.readingList.find(link.url)?.let { b.readingList.mark(it, true) }
                b.navigate(link.url)
            }, source.label) {
                ChromeAction(Tabler.ArrowUpRight, "填入地址栏", size = 42.dp, tint = RevoTheme.colors.subText) {
                    query = link.url
                    focus.requestFocus()
                }
            }
        }
    }
    if (bottom) Field()
}

@Composable
private fun LibraryPanel(b: Browser, panel: Panel) {
    val sections = if (b.tab.privateMode) listOf(Panel.Bookmarks, Panel.History)
        else listOf(Panel.Bookmarks, Panel.History, Panel.Reading)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tight = maxWidth.value < 334 * androidx.compose.ui.platform.LocalDensity.current.fontScale
        val labels = listOf("书签", if (tight) "历史" else "历史记录", "稍后读")
        RevoSegmentedBar(labels.take(sections.size), sections.indexOf(panel).coerceAtLeast(0),
            { b.panel = sections[it] }, Modifier.fillMaxWidth())
    }
    key(b.tab.privateMode) {
        SwapContent(panel, Modifier.fillMaxWidth(), Alignment.TopStart) { section ->
            Column {
                when {
                    section == Panel.Reading && !b.tab.privateMode -> ReadingPanel(b)
                    section == Panel.History -> HistoryPage(b)
                    else -> BookmarkPage(b)
                }
            }
        }
    }
}

@Composable
private fun HistoryPage(b: Browser) {
    val shelf = b.library.history
    var query by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Link?>(null) }
    val c = RevoTheme.colors
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RevoSearchBar(query, { query = it }, "搜索浏览历史", "清空", Modifier.weight(1f))
        ChromeAction(Tabler.TrashX, "清空记录", shelf.links.isNotEmpty(), size = 44.dp) { confirm = true }
    }
    val matches = shelf.links.filter { it.matches(query.trim()) }
    val motion = RevoTheme.motion
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        if (matches.isEmpty()) item {
            RevoEmptyState(if (query.isNotBlank()) "没有匹配的网页" else "访问过的网页会显示在这里",
                Modifier.fillMaxWidth().padding(vertical = 24.dp), icon = { Icon(Tabler.History, null) })
        }
        items(matches, key = { it.url }) { link ->
            Box(Modifier.libraryMotion(this, motion).background(c.panel, RevoTheme.current.smoothCardShape)) {
                LinkRow(link, { b.navigate(link.url) }) {
                    LibraryMenu(b, link, "移除历史记录") { removing = link }
                }
            }
        }
    }
    removing?.let { link ->
        RevoConfirmDialog("移除此网址的访问记录？", link.title.take(100), "移除", "取消",
            { shelf.update(link, true); removing = null }, { removing = null }, isDestructive = true)
    }
    if (confirm) RevoConfirmDialog("清空历史记录？", "将删除此设备上的全部浏览记录。", "清空", "取消",
        { b.closed.clear(); shelf.update(); confirm = false }, { confirm = false }, isDestructive = true)
}

@Composable
internal fun LibraryMenu(b: Browser, link: Link, removeLabel: String, edit: (() -> Unit)? = null, remove: () -> Unit) {
    var menu by remember(link) { mutableStateOf(false) }
    Box {
        ChromeAction(Tabler.Dots, "更多操作", size = 44.dp) { menu = true }
        RevoDropdownMenu(menu, { menu = false }) {
            if (edit != null) RevoDropdownMenuItem("编辑或移动", { menu = false; edit() },
                leadingIcon = { Icon(Tabler.Pencil, null) })
            if (link.url.canSavePage()) {
                RevoDropdownMenuItem("在新标签页打开", {
                    menu = false
                    b.newTab(privateMode = b.tab.privateMode)
                    b.navigate(link.url)
                }, leadingIcon = { Icon(Tabler.Plus, null) })
                if (!b.tab.privateMode) RevoDropdownMenuItem("在隐私标签中打开", {
                    menu = false
                    b.newTab(privateMode = true)
                    b.navigate(link.url)
                }, leadingIcon = { Icon(Tabler.EyeOff, null) })
                if (edit != null && !b.tab.privateMode && b.workspace.essentials.size < 8 &&
                    b.workspace.essentials.none { it.url.pageKey() == link.url.pageKey() }) {
                    RevoDropdownMenuItem("添加到常用网站", {
                        menu = false
                        b.workspace.updateEssentials(b.workspace.essentials + link)
                        b.message("已添加到常用网站")
                    }, leadingIcon = { Icon(Tabler.LayoutGrid, null) })
                }
                if (!b.tab.privateMode && b.readingList.find(link.url) == null) {
                    RevoDropdownMenuItem("加入稍后读", { menu = false; b.saveForLater(link) },
                        leadingIcon = { Icon(Tabler.Book, null) })
                }
                RevoDropdownMenuItem("在后台打开", { menu = false; b.openInBackground(link) },
                    leadingIcon = { Icon(Tabler.Stack2, null) })
            }
            RevoDropdownMenuItem("复制链接", { menu = false; b.copyLink(link.url) },
                leadingIcon = { Icon(Tabler.Copy, null) })
            RevoDropdownMenuItem(removeLabel, { menu = false; remove() },
                leadingIcon = { Icon(Tabler.Trash, null) }, isDestructive = true)
        }
    }
}

@Composable
fun Tool(icon: ImageVector, name: String, action: () -> Unit) {
    RevoListItem(name, Modifier.clip(RevoTheme.current.smoothCardShape).revoHover().clickable(onClick = action),
        leadingContent = { Icon(icon, null, tint = RevoTheme.colors.accent) },
        trailingContent = { Icon(Tabler.ChevronRight, null, tint = RevoTheme.colors.subText) })
}
