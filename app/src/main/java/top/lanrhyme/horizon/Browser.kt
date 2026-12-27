package top.lanrhyme.horizon

import androidx.core.content.edit
import androidx.core.net.toUri
import android.app.Application
import android.os.SystemClock
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.mozilla.geckoview.*
import java.util.UUID

class Tab(space: Space, val id: String = UUID.randomUUID().toString(), val privateMode: Boolean = false) {
    var space by mutableStateOf(space)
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
    val loading by derivedStateOf { progress < 100 && !error }
    var paintCount by mutableIntStateOf(0)
        internal set
    var awaitingPaint by mutableStateOf(false)
        internal set

    internal fun updateProgress(value: Int) {
        // Keep a single navigation monotonic. Only a document stop can finish it.
        if (progress < 100) progress = value.coerceIn(progress, 99)
    }

    internal fun endLoad() {
        awaitingPaint = false
        progress = 100
    }

    var fullscreen by mutableStateOf(false)
    var session by mutableStateOf<GeckoSession?>(null)
    internal val memory = TabMemory()
    val sleeping get() = session == null && memory.hasSnapshot
    val link get() = Link(title.ifBlank { url.toUri().host ?: url }, url)

    fun configure(settings: GeckoSessionSettings, tracking: Boolean) = with(settings) {
        useTrackingProtection = tracking
        userAgentMode = if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        viewportMode = if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    }
}

enum class Panel { None, Search, Tabs, Bookmarks, History, Reading, Tools, Settings, Find, Account, Extensions, Privacy, Passwords, Site, Essentials, Customize, Split, Downloads, TabManager, SearchSettings }

class Browser(private val app: Application) : AndroidViewModel(app) {
    val sync = (app as HorizonApp).sync
    val workspace = sync.workspace
    val library = sync.library
    val tab get() = workspace.active
    private val currentSpace by derivedStateOf(structuralEqualityPolicy()) { tab.space }
    val tabs by derivedStateOf {
        val space = currentSpace
        val (pinned, normal) = workspace.tabs.filter { it.space == space }.partition { it.pinned }
        pinned + normal
    }
    private val prefs = workspace.prefs
    val look = BrowserLook(prefs)
    internal val readingList = ReadingList.load(prefs)
    val runtime by lazy { GeckoRuntime.getDefault(app) }
    val options by lazy { BrowserOptions(prefs, runtime) }
    var sleepMinutes by mutableIntStateOf(prefs.getInt("sleepMinutes", 0))
        private set
    private var sleepTimer: Job? = null
    private var sleepTask: Job? = null
    var checkingTabs by mutableStateOf(false)
        private set
    var pressedLink by mutableStateOf<Link?>(null)
    var https by mutableIntStateOf(prefs.getInt("httpsMode", 0))
        private set
    var panel by mutableStateOf(Panel.None)
    var theme by mutableIntStateOf(prefs.getInt("theme", 0))
        private set
    var engine by mutableStateOf(Engine.entries.find { it.name == prefs.getString("saved_search_engine", "") } ?: Engine.Bing)
        private set
    var blockedRequests by mutableIntStateOf(0)
        private set
    var tracking by mutableStateOf(prefs.getBoolean("saved_tracking_protection", true))
        private set
    val downloads = Downloads(app, viewModelScope, ::message)

    val permissions = SitePermissions(this)
    val prompts = WebPrompts(this)
    val reader = Reader(this)
    val addons = Addons(this, app as HorizonApp, viewModelScope, runtime)

    init {
        applyWebSettings()
        options.apply()
        scheduleSleep()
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
        split?.let { pair ->
            (if (page == pair.first) pair.second else pair.first).memory.backgrounded()
        }
        split = null
        if (page != tab) select(page)
    }

    fun openSite(link: Link) {
        val key = link.url.pageKey()
        val existing = tabs.find { it.privateMode == tab.privateMode && it.url.pageKey() == key }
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
        if (page !in workspace.tabs) return
        split?.let { if (page != it.first && page != it.second) single() }
        panel = Panel.None
        pressedLink = null
        if (page == tab) return
        permissions.cancel()
        prompts.dismiss()
        addons.active(tab.session, false)
        tab.memory.backgrounded()
        page.lastUsed = System.currentTimeMillis()
        workspace.active = page
        resume(page)
        addons.active(page.session, true)
        workspace.save()
    }

    fun newTab(space: Space = tab.space, privateMode: Boolean = false): Tab {
        val page = Tab(space, privateMode = privateMode).apply { desktop = !privateMode && options.desktop }
        workspace.tabs.add(page)
        select(page)
        return page
    }

    fun duplicateTab() {
        val source = tab
        if (source.url.webUrl().isBlank() || source.url.isAccountFlow()) return message("此页无法复制")
        val copy = Tab(source.space, privateMode = source.privateMode).apply {
            url = source.url
            title = source.title
            desktop = source.desktop
        }
        workspace.tabs.add(workspace.tabs.indexOf(source) + 1, copy)
        select(copy)
    }

    fun openInBackground(link: Link) {
        pressedLink = null
        panel = Panel.None
        if (link.url.webUrl().isBlank() || link.url.isAccountFlow() ||
            options.resolve(link.url, engine, tab.privateMode) != link.url) return message("不支持此链接")
        val page = Tab(tab.space, privateMode = tab.privateMode).apply {
            url = link.url
            title = link.title
            desktop = tab.desktop
            lastUsed = 0L
        }
        workspace.tabs.add(workspace.tabs.indexOf(tab) + 1, page)
        resume(page)
        page.session?.setActive(false)
        workspace.save()
        message("已在后台打开")
    }

    val closed = mutableStateListOf<Pair<Link, Space>>()

    val closeOthersCount get() = tabs.count { it.mayCloseAlongside(tab, split) }

    fun closeOthers() {
        val others = tabs.filter { it.mayCloseAlongside(tab, split) }
        workspace.tabs.removeAll(others.toSet())
        others.forEach { rememberClosed(it); release(it) }
        workspace.save()
        message("已关闭 ${others.size} 个标签")
    }

    var checkingDuplicates by mutableStateOf(false)
        private set

    fun closeDuplicates(candidates: List<Pair<Tab, String>>) {
        if (checkingDuplicates || downloads.busy || candidates.isEmpty()) return
        val owner = tab
        checkingDuplicates = true
        viewModelScope.launch {
            var count = 0
            try {
                for ((page, url) in candidates) {
                    if (tab !== owner || downloads.busy) break
                    val session = page.session
                    val since = page.memory.backgroundSince
                    if (session != null && (!session.isOpen || !session.hasNoFormData())) continue
                    // Never close a new or navigated page on a stale confirmation.
                    if (tab !== owner || downloads.busy || page.url != url || page.session !== session ||
                        page.memory.backgroundSince != since || page !in duplicateTabs(tabs, owner, split)) continue
                    close(page)
                    count++
                }
                message(if (count == 0) "没有可安全关闭的重复标签" else "已关闭 $count 个重复标签")
            } finally {
                checkingDuplicates = false
            }
        }
    }

    fun closePrivateTabs() {
        val pages = workspace.tabs.filter { it.privateMode }
        if (pages.isEmpty()) return
        panel = Panel.None
        if (tab.privateMode) {
            val ordinary = tabs.filterNot { it.privateMode }.maxByOrNull { it.lastUsed }
            if (ordinary == null) newTab() else select(ordinary)
        }
        workspace.tabs.removeAll(pages.toSet())
        pages.forEach(::release)
        workspace.save()
    }

    fun undoClose() {
        closed.firstOrNull()?.let(::restoreClosed)
    }

    fun restoreClosed(entry: Pair<Link, Space>) {
        val index = closed.indexOfFirst { it === entry }
        if (index < 0) return
        val (link, space) = closed.removeAt(index)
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
        rememberClosed(page)
        release(page)
        if (page == tab) {
            val next = partner ?: tabs.getOrNull(neighbor) ?: tabs.lastOrNull()
            if (next != null) select(next) else newTab(page.space)
        }
        workspace.save()
    }

    private fun rememberClosed(page: Tab) {
        if (!page.privateMode && !page.url.isAccountFlow() && page.url.webUrl().isNotEmpty()) {
            closed.add(0, page.link to page.space)
            if (closed.size > 10) closed.removeAt(closed.lastIndex)
        }
    }

    val awakeCount get() = workspace.tabs.count { it.session != null }
    val sleepCount get() = workspace.tabs.count { eligible(it) }

    fun setSleepDelay(minutes: Int) {
        sleepMinutes = minutes.coerceIn(0, 1440)
        prefs.edit { putInt("sleepMinutes", sleepMinutes) }
        scheduleSleep()
    }

    private fun scheduleSleep() {
        sleepTimer?.cancel()
        if (sleepMinutes <= 0) return
        sleepTimer = viewModelScope.launch {
            while (isActive) {
                delay(60_000)
                sleepTabs(manual = false)
            }
        }
    }

    fun sleepBackground() = sleepTabs(manual = true)

    private fun eligible(page: Tab) = !downloads.busy &&
        page.session != null && page.memory.hasSnapshot && page.maySleep(tab, split)

    private fun sleepTabs(manual: Boolean) {
        if (sleepTask?.isActive == true) {
            if (manual) message("正在检查后台标签")
            return
        }
        fun idle(page: Tab) = manual || sleepMinutes > 0 &&
            SystemClock.elapsedRealtime() - page.memory.backgroundSince >= sleepMinutes * 60_000L
        checkingTabs = true
        sleepTask = viewModelScope.launch {
            var count = 0
            for (page in workspace.tabs.filter { eligible(it) && idle(it) }) {
                val session = page.session ?: continue
                if (!session.isOpen || !eligible(page)) continue
                val original = page.url
                val since = page.memory.backgroundSince
                if (!session.hasNoFormData()) continue
                // Checking forms is asynchronous. The user may have switched, edited or closed this page.
                if (page.session !== session || !session.isOpen || !eligible(page) ||
                    original != page.url || since != page.memory.backgroundSince || !idle(page)) continue
                val saved = page.memory.snapshot(original) ?: continue
                release(page)
                page.memory.state = saved
                count++
            }
            if (manual) message(if (count > 0) "已休眠 $count 个后台标签" else "没有可休眠的后台标签")
        }
        sleepTask?.invokeOnCompletion { checkingTabs = false }
    }

    private fun release(page: Tab) {
        val session = page.session
        page.session = null
        page.memory.clear()
        page.endLoad()
        page.back = false
        page.forward = false
        page.fullscreen = false
        page.reading = false
        page.readerPort = null
        page.readerAvailable = false
        page.trackingPermission = null
        if (session == null) return
        addons.detach(session)
        session.mediaDelegate = null
        session.mediaSessionDelegate = null
        session.progressDelegate = null
        session.navigationDelegate = null
        session.contentDelegate = null
        session.contentBlockingDelegate = null
        if (session.isOpen) session.close()
    }

    fun navigate(input: String) {
        val url = options.resolve(input, engine, tab.privateMode) ?: return message("请输入有效的网页地址或搜索词")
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
            val saved = page.memory.state
            page.memory.state = null
            page.memory.backgrounded()
            page.error = false
            createSession(page).apply {
                open(runtime)
                if (saved != null) restoreState(saved) else loadUri(page.url)
            }
        }
    }

    // Gecko opens sessions returned to the engine itself.
    fun newSessionTab(url: String, space: Space, privateMode: Boolean): GeckoSession {
        val child = newTab(space, privateMode)
        child.url = url
        return createSession(child)
    }

    private fun createSession(page: Tab): GeckoSession {
        page.awaitingPaint = true
        page.progress = 0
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
                page.endLoad()
                return null
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (!URLUtil.isNetworkUrl(uri)) return null
                return GeckoResult.fromValue(newSessionTab(uri, page.space, page.privateMode))
            }
        }
        // Gecko opens a blank document before the requested URL. Its stop must
        // neither uncover the blank surface nor insert a phantom history entry.
        var initialBlank = false
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onSessionStateChange(session: GeckoSession, state: GeckoSession.SessionState) {
                if (page.session === session && !page.privateMode) page.memory.state = state
            }

            override fun onPageStart(session: GeckoSession, url: String) {
                if (session !== page.session) return
                initialBlank = page.awaitingPaint && !URLUtil.isNetworkUrl(url) && URLUtil.isNetworkUrl(page.url)
                if (initialBlank) return
                page.memory.backgrounded()
                if (page == tab) {
                    permissions.cancel()
                    addons.active(session, true)
                }
                // Progress on a new session may arrive before onPageStart.
                if (!page.awaitingPaint) page.progress = 0
                page.error = false
            }
            override fun onProgressChange(session: GeckoSession, progress: Int) {
                if (page.session === session && !initialBlank) page.updateProgress(progress)
            }
            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (session !== page.session) return
                if (initialBlank) {
                    initialBlank = false
                    return
                }
                page.endLoad()
                if (success && !page.reading && !page.privateMode && !page.error && page.url.webUrl().isNotBlank()) library.history.update(page.link)
                workspace.save()
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onFirstContentfulPaint(session: GeckoSession) {
                if (session === page.session && !initialBlank) {
                    page.paintCount++
                    page.awaitingPaint = false
                }
            }

            override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement) {
                if (page != tab || panel != Panel.None) return
                val url = (element.linkUri ?: element.srcUri)?.webUrl()?.takeIf { it.isNotEmpty() } ?: return
                pressedLink = Link(element.linkText ?: element.title ?: url, url)
            }
            override fun onTitleChange(session: GeckoSession, title: String?) {
                page.title = title.orEmpty()
                if (!page.privateMode) workspace.save()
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
                if (session !== page.session) return
                if (page == tab) {
                    permissions.cancel()
                    prompts.dismiss()
                    pressedLink = null
                }
                release(page)
                page.error = true
            }
            override fun onKill(session: GeckoSession) = onCrash(session)
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                downloads.receive(response, page)
            }
        }
        // The start page needs only a session total. Never retain blocked URLs.
        if (!page.privateMode) session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                if (session === page.session && event.antiTrackingCategory != ContentBlocking.AntiTracking.NONE) {
                    blockedRequests++
                }
            }
        }
        session.permissionDelegate = permissions
        session.promptDelegate = prompts
        page.memory.observe(session)
        reader.attach(session)
        addons.attach(session)
        page.session = session
        return session
    }

    fun exportPdf() = downloads.exportPdf(tab)

    override fun onCleared() {
        sleepTask?.cancel()
        sleepTimer?.cancel()
        sync.cancelLogin()
        permissions.cancel()
        prompts.dismiss()
        reader.dispose()
        addons.dispose()
        downloads.dispose()
        workspace.tabs.forEach { release(it) }
        workspace.tabs.removeAll { it.privateMode }
        if (workspace.tabs.isEmpty()) workspace.tabs.add(Tab(workspace.spaces.first()))
        if (tab.privateMode) workspace.active = workspace.tabs.first()
        workspace.flush()
    }
}
