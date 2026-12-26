package top.lanrhyme.horizon

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.updateTransition
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.core.snap
import androidx.compose.ui.draw.clipToBounds
import org.mozilla.geckoview.GeckoSession
import android.view.KeyEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.*
import dev.chrisbanes.haze.hazeSource
import top.reverienook.revo.ui.*

class MainActivity : ComponentActivity() {
    private val browser by viewModels<Browser>()

    internal var displayEpoch by mutableIntStateOf(0)
        private set

    override fun onRestart() {
        super.onRestart()
        displayEpoch++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) handle(intent)
        setContent {
            val dark = when (browser.theme) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            val look = browser.look
            val page = browser.tab
            val protect = (look.hidePrivate && page.privateMode) || browser.sync.login != null || browser.panel == Panel.Passwords
            DisposableEffect(protect) {
                if (protect) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { if (protect) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            }
            DownloadPicker(browser.downloads)
            val primary = when {
                look.followAccent || look.scene != Scene.Tide -> Color.Unspecified
                dark -> Color(0xff78bbff)
                else -> Color(0xff0760ce)
            }
            RevoTheme(RevoStyle(dark = dark, accent = look.scene.seed, primary = primary, blurEnabled = look.glass,
                radius = look.radius.dp, followWallpaper = look.followAccent,
                palette = RevoPalette.entries[look.palette], contrast = RevoContrast.entries[look.contrast],
                motion = RevoMotion.entries[look.motionStyle])) {
                BrowserScreen(browser)
            }
        }
    }

    override fun onStop() {
        browser.workspace.flush()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        if (event.isCtrlPressed && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            browser.panel == Panel.None && !browser.tab.fullscreen && browser.prompts.current == null) {
            val b = browser
            when (keyCode) {
                KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_K -> b.panel = Panel.Search
                KeyEvent.KEYCODE_T -> if (event.isShiftPressed) b.undoClose() else b.newTab()
                KeyEvent.KEYCODE_N -> b.newTab(privateMode = event.isShiftPressed)
                KeyEvent.KEYCODE_J -> b.panel = Panel.Downloads
                KeyEvent.KEYCODE_H -> b.panel = Panel.History
                KeyEvent.KEYCODE_B -> b.panel = Panel.Bookmarks
                KeyEvent.KEYCODE_D -> if (!b.tab.url.isAccountFlow() && b.tab.url.isNotBlank()) {
                    if (b.library.bookmarks.links.none { it.url == b.tab.url }) b.library.bookmarks.update(b.tab.link)
                    else b.panel = Panel.Bookmarks
                } else return false
                KeyEvent.KEYCODE_R -> if (b.tab.error) b.reload() else b.tab.session?.reload(
                    if (event.isShiftPressed) GeckoSession.LOAD_FLAGS_BYPASS_CACHE else GeckoSession.LOAD_FLAGS_NONE)
                KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4,
                KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8 ->
                    b.tabs.getOrNull(keyCode - KeyEvent.KEYCODE_1)?.let(b::select)
                KeyEvent.KEYCODE_9 -> b.select(b.tabs.last())
                KeyEvent.KEYCODE_W -> b.close(b.tab)
                KeyEvent.KEYCODE_S -> b.compact = !b.compact
                KeyEvent.KEYCODE_F -> if (b.tab.session != null) b.panel = Panel.Find else return false
                KeyEvent.KEYCODE_TAB -> {
                    val pages = b.tabs
                    val delta = if (event.isShiftPressed) -1 else 1
                    b.select(pages[(pages.indexOf(b.tab) + pages.size + delta) % pages.size])
                }
                else -> return super.onKeyShortcut(keyCode, event)
            }
            return true
        }
        return super.onKeyShortcut(keyCode, event)
    }

    private fun handle(intent: Intent) {
        if (intent.action == "top.lanrhyme.horizon.NEW_TAB" || intent.action == "top.lanrhyme.horizon.PRIVATE_TAB") {
            browser.sync.cancelLogin()
            browser.addons.closePopup()
            browser.newTab(privateMode = intent.action == "top.lanrhyme.horizon.PRIVATE_TAB")
            browser.panel = Panel.Search
            return
        }
        if (intent.action != Intent.ACTION_VIEW || intent.scheme !in listOf("http", "https")) return
        browser.sync.cancelLogin()
        browser.addons.closePopup()
        if (browser.tab.privateMode || browser.tab.url.isNotBlank()) browser.newTab()
        val url = intent.dataString ?: return
        if (url.webUrl().isNotEmpty()) browser.navigate(url)
    }
}

@Composable
fun Action(icon: ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) {
    RevoIconButton(label, click, enabled = enabled, size = 48.dp, iconSize = 23.dp) { color, size ->
        Icon(icon, null, Modifier.size(size), tint = color)
    }
}

@Composable
private fun SystemBars(dark: Boolean, fullscreen: Boolean, wallpaperBehindNavigation: Boolean) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(window, fullscreen, dark, wallpaperBehindNavigation) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark && !fullscreen
        controller.isAppearanceLightNavigationBars = !dark && !wallpaperBehindNavigation && !fullscreen
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) controller.hide(WindowInsetsCompat.Type.systemBars())
        else controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun BrowserScreen(b: Browser) {
    val t = b.tab
    val c = RevoTheme.colors
    val home = t.url.isBlank()
    val overlay = b.panel != Panel.None && b.panel != Panel.Find
    val look = b.look
    BackHandler(b.panel != Panel.None || t.fullscreen || b.compact || t.back || !home) {
        when {
            b.addons.popup != null -> b.addons.closePopup()
            b.sync.login != null -> b.sync.cancelLogin()
            b.panel != Panel.None -> b.dismissPanel()
            t.fullscreen -> t.session?.exitFullScreen()
            b.compact -> b.compact = false
            b.split != null -> b.single()
            t.back -> t.session?.goBack()
            b.tabs.size > 1 -> b.close(t)
            else -> b.newTab()
        }
    }
    val style = RevoTheme.current
    val backdrop = home && look.wallpaper
    val base = lerp(c.bg, look.scene.seed, if (style.dark) .18f else .23f)
    val bg = remember(c, base) { Brush.verticalGradient(listOf(base, lerp(c.bg, c.accent, .052f), base)) }
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.waterfall)
    val horizontal = bars.only(WindowInsetsSides.Horizontal)
    val padding = horizontal.asPaddingValues()
    val direction = LocalLayoutDirection.current

    BoxWithConstraints(Modifier.fillMaxSize().background(bg)) {
        val left = padding.calculateLeftPadding(direction)
        val right = padding.calculateRightPadding(direction)
        // Use the window size before IME insets. Opening a keyboard should not
        // change layout mode or tear down a tablet split.
        val usable = maxWidth - left - right
        val wide = useSidebar(usable.value, maxHeight.value)
        val flat = !wide && usable >= 530.dp && maxHeight < 500.dp
        val gesture = remember(t.id) { TabGesture() }
        SystemBars(style.dark, t.fullscreen || (b.compact && look.immersive),
            backdrop && (wide || b.compact))
        LaunchedEffect(wide) { if (!wide) b.single() }
        val chrome = !b.compact && !t.fullscreen
        val sidebar = wide && chrome
        val sideAddress = chrome && useSidebarAddress(usable.value, maxHeight.value)
        val rail = look.collapsed
        val expanded = minOf(look.width.dp, (maxWidth - left - right) * .35f)
        val sideInset = if (look.right == (direction == LayoutDirection.Ltr)) right else left
        val target = if (!sidebar) 0.dp else sideInset + if (rail) 62.dp else expanded
        val transition = updateTransition(target, label = "sidebar")
        val instant = !wide || t.fullscreen
        val width = transition.animateDp(
            transitionSpec = { if (instant) snap() else style.motion.timing(235) },
            label = "width"
        ) { it }
        val viewport = maxWidth - minOf(transition.currentState, target)
        val bottom = !wide && (look.bottomAddress || flat)
        val phone = !wide && chrome && b.panel != Panel.Find
        val density = LocalDensity.current
        val controls = phone && (home || overlay || WindowInsets.ime.getBottom(density) <= bars.getBottom(density))
        val hidden = remember(t.id, t.url, controls, flat) { mutableStateOf(false) }
        val floating = controls && !flat && (bottom || home)
        // With three-button navigation the last link would land beneath a system
        // button after the browser controls slide away. Gesture navigation can
        // keep the same full-height surface for both states.
        val drawBehind = controls && !(hidden.value && WindowInsets.tappableElement.getBottom(density) > 0)
        val bottomInset = if (drawBehind) phoneBarHeight(floating) + bars.asPaddingValues().calculateBottomPadding()
            else 0.dp
        val safe = when {
            t.fullscreen -> WindowInsets.ime
            home || overlay -> bars
            else -> WindowInsets.safeDrawing
        }
        val outer = if (sidebar) 9.dp else 0.dp
        val contentSides = if (look.right) WindowInsetsSides.Start else WindowInsetsSides.End
        val contentInsets = if (sidebar) safe.only(contentSides + WindowInsetsSides.Vertical) else safe
        val sideEdge = if (look.right) WindowInsetsSides.End else WindowInsetsSides.Start

        val showBar = controls && !hidden.value && b.panel != Panel.Search
        val bar = remember(controls) { MutableTransitionState(showBar) }
        bar.targetState = showBar
        // Keep the glass alive until the field has slid completely offscreen.
        val blurAddress = controls && (floating || flat) && (bar.currentState || bar.targetState)
        PanelHost(b, wide, overlay, blurAddress, expanded.takeIf { sideAddress }) { glass ->
            val layer = if (glass == null) Modifier else Modifier.hazeSource(glass)
            RevoGlassHost(layer.fillMaxSize(), background = {
                if (backdrop) Landscape(look.scene, Modifier.fillMaxSize())
            }) {
                Row(Modifier.fillMaxSize()) {
                    @Composable
                    fun Dock() {
                        if (sidebar || (!instant && transition.currentState > 0.dp)) {
                            SidebarSlot(b, width, expanded, bars.only(sideEdge + WindowInsetsSides.Vertical), bg, sideAddress)
                        }
                    }
                    if (!look.right) Dock()
                    // Clip the wider of the old and new web viewports during the slide. Only
                    // resize Gecko once, rather than forcing a web layout on every frame.
                    val anchor = if (look.right) Alignment.Start else Alignment.End
                    val pageWidth = if (home || instant) Modifier.fillMaxWidth()
                        else Modifier.wrapContentWidth(anchor, unbounded = true).width(viewport)
                    Box(Modifier.weight(1f).fillMaxHeight().clipToBounds().then(pageWidth)) {
                        val contentSafe = if (drawBehind) {
                            contentInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        } else contentInsets
                        Column(Modifier.fillMaxSize().windowInsetsPadding(contentSafe).padding(
                            start = if (look.right) outer else 0.dp, end = if (look.right) 0.dp else outer,
                            top = outer, bottom = outer)) {
                            if (sidebar && !sideAddress) TabletBar(b)
                            if (phone && !home && !bottom) AddressField(b, Modifier.fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 9.dp).switchOnSwipe(b, gesture), raised = true)
                            if (t.reading && !t.fullscreen) ReaderControls(b.reader)
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                // Keep the live page behind the floating address field.
                                val swipe = if (controls && !home) Modifier.observePageSwipe(hidden) else Modifier
                                Box(Modifier.matchParentSize().tabMotion(b, gesture, wide).then(swipe)) {
                                    if (home) Home(b, wide, bottomInset)
                                    else Pages(b, wide, sidebar, with(density) { bottomInset.roundToPx() }, hidden.value)
                                }
                                if (b.compact && !t.fullscreen) {
                                    RevoGlassCard(Modifier.align(if (look.right) Alignment.CenterEnd else Alignment.CenterStart)
                                        .padding(horizontal = 4.dp), glass = RevoGlass.Bar, maxOffset = 0.dp) {
                                        ChromeAction(if (look.right) Tabler.ChevronLeft else Tabler.ChevronRight,
                                            "退出专注模式", size = 36.dp) { b.compact = false }
                                    }
                                }
                            }
                            if (b.panel == Panel.Find) FindBar(b)
                        }
                    }
                    if (look.right) Dock()
                }
            }
            if (controls) {
                PhoneBar(b, flat, floating, gesture, bar, bars, glass, Modifier.align(Alignment.BottomCenter))
            }
        }
        WebDialog(b)
        PermissionDialogs(b.permissions)
        b.pressedLink?.let { LinkActions(b, it) }
        b.addons.prompt?.let { AddonPermissions(it) }
    }
}

@Composable
private fun SidebarSlot(b: Browser, width: State<Dp>, expanded: Dp, insets: WindowInsets, background: Brush,
                        sideAddress: Boolean) {
    val right = b.look.right
    val anchor = if (right) Alignment.End else Alignment.Start
    Box(Modifier.fillMaxHeight().clipToBounds().layout { measurable, constraints ->
        val pixels = width.value.roundToPx().coerceIn(0, constraints.maxWidth)
        val child = measurable.measure(constraints.copy(minWidth = pixels, maxWidth = pixels))
        layout(pixels, child.height) { child.placeRelative(0, 0) }
    }) {
        if (b.tab.url.isBlank() && b.look.wallpaper && RevoTheme.current.blurEnabled && RevoTheme.supportsBlur) {
            RevoGlassCard(Modifier.matchParentSize(), shape = RectangleShape, glass = RevoGlass.Bar, maxOffset = 0.dp) {}
        } else Spacer(Modifier.matchParentSize().background(background))
        SwapContent(b.look.collapsed, Modifier.fillMaxSize().windowInsetsPadding(insets)) { rail ->
            Box(Modifier.fillMaxSize().wrapContentWidth(anchor, unbounded = true)
                .width(if (rail) 62.dp else expanded)) {
                Sidebar(b, rail, sideAddress = sideAddress)
            }
        }
    }
}
