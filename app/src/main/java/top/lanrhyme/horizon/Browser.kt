package top.lanrhyme.horizon

import androidx.core.content.edit
import androidx.core.net.toUri
import android.app.Application
import android.net.Uri
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.*
import java.io.InputStream
import java.util.UUID

class Tab(val space: Space, val id: String = UUID.randomUUID().toString(), val privateMode: Boolean = false) {
    var trackingPermission by mutableStateOf<GeckoSession.PermissionDelegate.ContentPermission?>(null)
    var readerPort: WebExtension.Port? = null
    var reading by mutableStateOf(false)
    var readerAvailable by mutableStateOf(false)
    var lastUsed = System.currentTimeMillis()
    var title by mutableStateOf("")
    var url by mutableStateOf("")
    var pinned by mutableStateOf(false)
    var desktop by mutableStateOf(false)
    var back by mutableStateOf(false)
    var forward by mutableStateOf(false)
    var progress by mutableIntStateOf(100)
    var error by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var session by mutableStateOf<GeckoSession?>(null)
    val link get() = Link(title.ifBlank { url.toUri().host ?: url }, url)

    fun configure(settings: GeckoSessionSettings, tracking: Boolean) = with(settings) {
        useTrackingProtection = tracking
        userAgentMode = if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        viewportMode = if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    }
}

enum class Panel { None, Search, Tabs, Bookmarks, History, Tools, Settings, Find, Account, Extensions, Privacy, Passwords, Site, Essentials, Customize, Split }

class Browser(private val app: Application) : AndroidViewModel(app) {
    val sync = (app as HorizonApp).sync
    val workspace = sync.workspace
    val library = sync.library
    val tab get() = workspace.active
    val tabs get() = workspace.tabs.filter { it.space == tab.space }.sortedByDescending { it.pinned }
    private val prefs = workspace.prefs
    val look = BrowserLook(prefs)
    val runtime by lazy { GeckoRuntime.getDefault(app) }
    var pressedLink by mutableStateOf<Link?>(null)
    var https by mutableIntStateOf(prefs.getInt("httpsMode", 0))
        private set
    var panel by mutableStateOf(Panel.None)
    var theme by mutableIntStateOf(prefs.getInt("theme", 0))
        private set
    var engine by mutableStateOf(Engine.entries.find { it.name == prefs.getString("saved_search_engine", "") } ?: Engine.Bing)
        private set
    var tracking by mutableStateOf(prefs.getBoolean("saved_tracking_protection", true))
        private set
    var download by mutableStateOf<Pair<String, InputStream>?>(null)
        private set

    val permissions = SitePermissions(this)
    val prompts = WebPrompts(this)
    val reader = Reader(this)
    val addons = Addons(this, app as HorizonApp, viewModelScope, runtime)

    init {
        applyWebSettings()
        runtime.settings.loginAutofillEnabled = false
        runtime.autocompleteStorageDelegate = sync.passwords
        resume(tab)
    }

    fun message(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()

    private fun applyWebSettings() {
        runtime.settings.setAllowInsecureConnections(when (https) {
            1 -> GeckoRuntimeSettings.HTTPS_ONLY_PRIVATE
            2 -> GeckoRuntimeSettings.HTTPS_ONLY
            else -> GeckoRuntimeSettings.ALLOW_ALL
        })
        runtime.settings.setPreferredColorScheme(when (theme) {
            1 -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            2 -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
            else -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        })
    }

    fun httpsMode(index: Int) {
        https = index
        applyWebSettings()
        prefs.edit { putInt("httpsMode", index) }
    }

    fun appearance(index: Int) {
        theme = index
        applyWebSettings()
        prefs.edit { putInt("theme", index) }
    }

    fun searchWith(value: Engine) {
        engine = value
        prefs.edit { putString("saved_search_engine", value.name) }
    }

    fun protect(enabled: Boolean) {
        tracking = enabled
        prefs.edit { putBoolean("saved_tracking_protection", enabled) }
        workspace.tabs.forEach { it.session?.settings?.useTrackingProtection = enabled }
    }

    fun desktop() {
        tab.desktop = !tab.desktop
        tab.session?.let { tab.configure(it.settings, tracking); it.reload() }
        workspace.save()
    }

    fun dismissPanel() {
        if (sync.login != null || panel == Panel.Account) sync.cancelLogin()
        if (addons.popup != null) addons.closePopup() else panel = Panel.None
    }

    var compact by mutableStateOf(false)
    var split by mutableStateOf<Pair<Tab, Tab>?>(null)
        private set

    fun canPair(other: Tab) = other != tab && other.space == tab.space &&
        other.privateMode == tab.privateMode && other.url.isNotEmpty() && tab.url.isNotEmpty()

    fun pairWith(other: Tab) {
        if (!canPair(other) || other !in workspace.tabs) return
        panel = Panel.None
        split = tab to other
        resume(other)
    }

    fun single(page: Tab = tab) {
        split = null
        if (page != tab) select(page)
    }

    fun openSite(link: Link) {
        val existing = tabs.find { it.url.trimEnd('/') == link.url.trimEnd('/') && it.privateMode == tab.privateMode }
        if (existing != null) select(existing)
        else {
            if (tab.url.isNotEmpty() || tab.pinned) newTab(privateMode = tab.privateMode)
            navigate(link.url)
        }
    }

    fun switchSpace(space: Space) {
        val target = workspace.tabs.filter { it.space == space }.maxByOrNull { it.lastUsed }
        if (target == null) newTab(space) else select(target)
    }

    fun pin(page: Tab) {
        page.pinned = !page.pinned
        workspace.save()
    }

    fun move(group: List<Tab>, from: Int, to: Int) {
        workspace.tabs.moveWithin(group, from, to)
        workspace.save()
    }

    fun select(page: Tab) {
        split?.let { if (page != it.first && page != it.second) split = null }
        panel = Panel.None
        pressedLink = null
        permissions.cancel()
        prompts.dismiss()
        addons.active(tab.session, false)
        page.lastUsed = System.currentTimeMillis()
        workspace.active = page
        resume(page)
        addons.active(page.session, true)
        workspace.save()
    }

    fun newTab(space: Space = tab.space, privateMode: Boolean = false): Tab {
        val page = Tab(space, privateMode = privateMode)
        workspace.tabs.add(page)
        select(page)
        return page
    }

    val closed = mutableStateListOf<Pair<Link, Space>>()

    fun undoClose() {
        if (closed.isEmpty()) return
        val (link, space) = closed.removeAt(0)
        newTab(space)
        navigate(link.url)
    }

    fun close(page: Tab) {
        val before = tabs
        val neighbor = before.indexOf(page)
        if (!workspace.tabs.remove(page)) return
        val partner = split?.let {
            when (page) {
                it.first -> it.second
                it.second -> it.first
                else -> null
            }
        }
        if (partner != null) split = null
        if (!page.privateMode && !page.url.isAccountFlow() && page.url.webUrl().isNotEmpty()) {
            closed.add(0, page.link to page.space)
            if (closed.size > 10) closed.removeAt(closed.lastIndex)
        }
        page.session?.let(addons::detach)
        page.session?.close()
        if (page == tab) {
            val next = partner ?: tabs.getOrNull(neighbor) ?: tabs.lastOrNull()
            if (next != null) select(next) else newTab(page.space)
        }
        workspace.save()
    }

    fun navigate(input: String) {
        val url = engine.resolve(input) ?: return message("请输入有效的网页地址或搜索词")
        panel = Panel.None
        tab.title = ""
        tab.url = url
        reload()
    }

    fun reload() {
        tab.error = false
        tab.progress = 0
        tab.session?.loadUri(tab.url) ?: resume(tab)
    }

    private fun resume(page: Tab) {
        if (page.url.isNotEmpty() && page.session == null) {
            createSession(page).apply { open(runtime); loadUri(page.url) }
        }
    }

    // Gecko opens sessions returned to the engine itself.
    fun newSessionTab(url: String, space: Space, privateMode: Boolean): GeckoSession {
        val child = newTab(space, privateMode)
        child.url = url
        return createSession(child)
    }

    private fun createSession(page: Tab): GeckoSession {
        val browser = this
        val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(page.privateMode).build())
        page.configure(session.settings, tracking)
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) { page.back = canGoBack }
            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) { page.forward = canGoForward }

            override fun onLocationChange(session: GeckoSession, url: String?,
                permissions: List<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
                if (url != null && URLUtil.isNetworkUrl(url)) {
                    if (page.url.substringBefore('#') != url.substringBefore('#')) page.title = ""
                    page.url = url
                    page.trackingPermission = permissions.find { it.permission == GeckoSession.PermissionDelegate.PERMISSION_TRACKING }
                    workspace.save()
                }
            }

            override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                page.error = true
                page.progress = 100
                return null
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (!URLUtil.isNetworkUrl(uri)) return null
                return GeckoResult.fromValue(newSessionTab(uri, page.space, page.privateMode))
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (page == tab) {
                    permissions.cancel()
                    addons.active(session, true)
                }
                page.progress = 0
                page.error = false
            }
            override fun onProgressChange(session: GeckoSession, progress: Int) { page.progress = progress }
            override fun onPageStop(session: GeckoSession, success: Boolean) {
                page.progress = 100
                if (success && !page.reading && !page.privateMode && !page.error && page.url.webUrl().isNotBlank()) library.history.update(page.link)
                workspace.save()
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement) {
                if (page != tab || panel != Panel.None) return
                val url = (element.linkUri ?: element.srcUri)?.webUrl()?.takeIf { it.isNotEmpty() } ?: return
                pressedLink = Link(element.linkText ?: element.title ?: url, url)
            }
            override fun onTitleChange(session: GeckoSession, title: String?) {
                page.title = title.orEmpty()
            }
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (fullScreen && page != tab) {
                    session.exitFullScreen()
                    return
                }
                page.fullscreen = fullScreen
            }
            override fun onCloseRequest(session: GeckoSession) { if (page in workspace.tabs) close(page) }
            override fun onCrash(session: GeckoSession) {
                page.session = null
                page.fullscreen = false
                page.error = true
            }
            override fun onKill(session: GeckoSession) = onCrash(session)
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val body = response.body ?: return
                if (download != null) {
                    body.close()
                    return message("请先选择上一个文件的保存位置")
                }
                val name = URLUtil.guessFileName(response.uri, response.headers["content-disposition"], response.headers["content-type"])
                browser.download = name to body
            }
        }
        session.permissionDelegate = permissions
        session.promptDelegate = prompts
        reader.attach(session)
        addons.attach(session)
        page.session = session
        return session
    }

    private var exporting = false

    fun exportPdf() {
        val session = tab.session ?: return
        if (exporting || download != null) return message("请先完成上一个文件的保存")
        val name = tab.link.title.map { if (it in "/\\:*?\"<>|" || it.isISOControl()) '_' else it }
            .joinToString("").take(80).ifBlank { "Horizon" }
        exporting = true
        session.saveAsPdf().accept({ stream ->
            exporting = false
            if (stream == null) message("无法生成 PDF")
            else if (download != null || !session.isOpen) stream.close()
            else download = "$name.pdf" to stream
        }, { exporting = false; message("无法生成 PDF") })
    }

    fun saveDownload(uri: Uri?) {
        val input = download?.second ?: return
        download = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    input.use { source ->
                        if (uri != null) checkNotNull(app.contentResolver.openOutputStream(uri)).use { source.copyTo(it) }
                    }
                }
            }
            if (uri != null) message(if (result.isSuccess) "文件已保存" else "下载失败")
        }
    }

    override fun onCleared() {
        sync.cancelLogin()
        permissions.cancel()
        prompts.dismiss()
        reader.dispose()
        addons.dispose()
        download?.second?.close()
        workspace.tabs.forEach {
            it.session?.close()
            it.session = null
            it.back = false
            it.forward = false
            it.fullscreen = false
        }
        workspace.tabs.removeAll { it.privateMode }
        if (workspace.tabs.isEmpty()) workspace.tabs.add(Tab(workspace.spaces.first()))
        if (tab.privateMode) workspace.active = workspace.tabs.first()
    }
}
