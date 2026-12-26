package top.lanrhyme.horizon

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.ui.draw.clipToBounds
import org.mozilla.geckoview.GeckoSession
import android.view.KeyEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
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
            val fullscreen = page.fullscreen || (browser.compact && look.immersive)
            val protect = (look.hidePrivate && page.privateMode) || browser.sync.login != null || browser.panel == Panel.Passwords
            val scene = page.url.isEmpty() && look.wallpaper
            LaunchedEffect(fullscreen, dark, scene) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark && !fullscreen
                controller.isAppearanceLightNavigationBars = !dark && !scene && !fullscreen
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (fullscreen) controller.hide(WindowInsetsCompat.Type.systemBars())
                else controller.show(WindowInsetsCompat.Type.systemBars())
            }
            DisposableEffect(protect) {
                if (protect) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { if (protect) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            }
            DownloadPicker(browser.downloads)
            RevoTheme(RevoStyle(dark = dark, accent = look.scene.seed, blurEnabled = look.glass,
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

    // The background stays at window size. Only the interactive surface tracks system bars and IME.
    RevoGlassHost(Modifier.fillMaxSize().background(bg), background = {
        if (backdrop) Landscape(look.scene, Modifier.fillMaxSize())
    }) {
        val safe = when {
            t.fullscreen -> WindowInsets.ime
            overlay -> WindowInsets.systemBars.union(WindowInsets.displayCutout)
            else -> WindowInsets.safeDrawing
        }
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(safe)) {
            val wide = maxWidth >= 700.dp
            LaunchedEffect(wide) { if (!wide) b.single() }
            val rail = look.collapsed
            val chrome = !b.compact && !t.fullscreen
            val sidebar = wide && chrome
            val side = if (rail) 62.dp else minOf(look.width.dp, maxWidth * .35f)
            val gutter = if (sidebar) 9.dp else 0.dp
            val sideWidth by animateDpAsState(
                if (sidebar) side + gutter else 0.dp,
                // A live GeckoView should only reflow once when switching layouts.
                animationSpec = if (home) style.motion.popupSpring() else snap(), label = "sidebarWidth")
            val bottom = !wide && look.bottomAddress
            val address = chrome && !home && (!wide || rail)
            Row(Modifier.fillMaxSize()) {
                if (!look.right && sideWidth > 0.dp) SidebarSlot(b, sideWidth, side, rail, base, backdrop)
                Column(Modifier.weight(1f).fillMaxHeight().padding(
                    start = gutter, end = gutter,
                    top = gutter, bottom = gutter)) {
                    if (address && !bottom) AddressBar(b, wide)
                    if (t.reading && !t.fullscreen) ReaderControls(b.reader)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (home) Home(b, wide) else Pages(b, wide, sidebar)
                        if (b.compact && !t.fullscreen) {
                            RevoGlassCard(Modifier.align(if (look.right) Alignment.CenterEnd else Alignment.CenterStart)
                                .padding(horizontal = 4.dp), maxOffset = 0.dp) {
                                ChromeAction(if (look.right) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                                    "退出专注模式", size = 36.dp) { b.compact = false }
                            }
                        }
                    }
                    if (b.panel == Panel.Find) FindBar(b)
                    else if (!wide && chrome) {
                        if (address && bottom) AddressBar(b, false)
                        if (backdrop) {
                            RevoGlassCard(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                .widthIn(max = 420.dp).align(Alignment.CenterHorizontally),
                                shape = CircleShape, maxOffset = 0.dp) { PhoneBar(b, true) }
                        } else PhoneBar(b, home)
                    }
                }
                if (look.right && sideWidth > 0.dp) SidebarSlot(b, sideWidth, side, rail, base, backdrop)
            }
            PanelHost(b, wide, overlay)
        }
        WebDialog(b)
        PermissionDialogs(b.permissions)
        b.pressedLink?.let { LinkActions(b, it) }
        b.addons.prompt?.let { AddonPermissions(it) }
    }
}

@Composable
private fun SidebarSlot(b: Browser, width: Dp, target: Dp, rail: Boolean, base: Color, backdrop: Boolean) {
    val shape = RevoTheme.corners.smoothShape(22.dp)
    val right = b.look.right
    // Clip a full-size sidebar while it slides in so icon hit areas and tab text never get squeezed.
    Box(Modifier.width(width).fillMaxHeight().clipToBounds()
        .wrapContentWidth(if (right) Alignment.Start else Alignment.End, unbounded = true)
        .padding(start = if (right) 0.dp else 9.dp, end = if (right) 9.dp else 0.dp, top = 9.dp, bottom = 9.dp)
        .width(target).clip(shape)
        .background(base.copy(alpha = if (backdrop) .90f else .38f)).glassBorder(shape)) {
        Sidebar(b, rail)
    }
}

@Composable
private fun AddressBar(b: Browser, wide: Boolean) {
    val t = b.tab
    Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (wide) {
            ChromeAction(Icons.AutoMirrored.Rounded.ArrowBack, "后退", t.back) { t.session?.goBack() }
            ChromeAction(Icons.AutoMirrored.Rounded.ArrowForward, "前进", t.forward) { t.session?.goForward() }
        }
        Location(b, Modifier.weight(1f))
        ReloadAction(b)
        if (wide) ChromeAction(Icons.Rounded.Close, "关闭标签") { b.close(t) }
    }
}

@Composable
private fun PhoneBar(b: Browser, home: Boolean) {
    val t = b.tab
    val c = RevoTheme.colors
    Row(Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(58.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        RevoIconButton("标签侧栏", { b.panel = Panel.Tabs }, size = 48.dp) { color, _ ->
            Box(Modifier.size(22.dp).border(1.8.dp, color, RevoSmoothCornerShape(6.dp)), Alignment.Center) {
                Text(if (b.tabs.size > 99) "∞" else b.tabs.size.toString(), color = color, fontSize = 12.sp, lineHeight = 14.sp)
            }
        }
        if (home) Action(Icons.Rounded.BookmarkBorder, "书签") { b.panel = Panel.Bookmarks }
        else Action(Icons.AutoMirrored.Rounded.ArrowBack, "后退", t.back) { t.session?.goBack() }
        RevoIconButton("新建标签页", { b.newTab() }, Modifier.background(c.accent, CircleShape), size = 42.dp) { _, size ->
            Icon(Icons.Rounded.Add, null, Modifier.size(size), tint = c.onAccent)
        }
        if (home) Action(Icons.Rounded.History, "历史") { b.panel = Panel.History }
        else Action(Icons.AutoMirrored.Rounded.ArrowForward, "前进", t.forward) { t.session?.goForward() }
        Action(Icons.Rounded.MoreHoriz, "菜单") { b.panel = Panel.Tools }
    }
}
