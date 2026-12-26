package top.lanrhyme.horizon

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val dark = when (browser.theme) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*"), browser::saveDownload)
            val pending = browser.download
            LaunchedEffect(pending) { pending?.let { save.launch(it.first) } }
            RevoTheme(RevoStyle(dark = dark, accent = browser.look.scene.seed, blurEnabled = browser.look.glass)) {
                BrowserScreen(browser)
            }
        }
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
        if (intent.action != Intent.ACTION_VIEW || intent.scheme !in listOf("http", "https")) return
        browser.sync.cancelLogin()
        browser.addons.closePopup()
        if (browser.tab.privateMode || browser.tab.url.isNotBlank()) browser.newTab()
        browser.navigate(intent.dataString ?: return)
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
    val bg = Brush.verticalGradient(listOf(
        lerp(c.bg, look.scene.seed, if (RevoTheme.current.dark) .19f else .25f),
        lerp(c.bg, c.accent, .052f), lerp(c.bg, look.scene.seed, .13f)))
    BoxWithConstraints(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth >= 700.dp
        LaunchedEffect(wide) { if (!wide) b.single() }
        val rail = look.collapsed
        val chrome = !b.compact && !t.fullscreen
        val sidebar = wide && chrome
        val sidebarWidth = if (rail) 62.dp else minOf(look.width.dp, maxWidth * .35f)
        val outer = if (sidebar) 9.dp else 0.dp
        Row(Modifier.fillMaxSize()) {
            if (sidebar && !look.right) Box(Modifier.width(sidebarWidth)) { Sidebar(b, rail) }
            Column(Modifier.weight(1f).fillMaxHeight()
                .padding(start = if (look.right) outer else 0.dp, end = if (look.right) 0.dp else outer,
                    top = outer, bottom = outer)) {
                if (chrome && !home && (!wide || rail)) {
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
                if (t.reading && !t.fullscreen) ReaderControls(b.reader)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Pages(b, wide, sidebar)
                    if (b.compact && !t.fullscreen) {
                        RevoGlassCard(Modifier.align(if (look.right) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 4.dp), maxOffset = 0.dp) {
                            ChromeAction(if (look.right) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                                "退出专注模式", size = 32.dp) { b.compact = false }
                        }
                    }
                }
                if (b.panel == Panel.Find) FindBar(b)
                else if (!wide && chrome) PhoneBar(b, home)
            }
            if (sidebar && look.right) Box(Modifier.width(sidebarWidth)) { Sidebar(b, rail) }
        }
        if (overlay) Panels(b, wide)
        WebDialog(b)
        PermissionDialogs(b.permissions)
        b.pressedLink?.let { LinkActions(b, it) }
        b.addons.prompt?.let { AddonPermissions(it) }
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
