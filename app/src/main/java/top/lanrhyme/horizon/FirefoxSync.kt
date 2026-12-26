package top.lanrhyme.horizon

import android.os.Build
import androidx.compose.runtime.*
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mozilla.appservices.fxaclient.FxaConfig
import mozilla.appservices.fxaclient.FxaServer
import mozilla.components.browser.storage.sync.RemoteTabsStorage
import mozilla.components.browser.storage.sync.Tab as SyncTab
import mozilla.components.browser.storage.sync.TabEntry
import mozilla.components.concept.sync.*
import mozilla.components.service.fxa.FxaAuthData
import mozilla.components.service.fxa.manager.FxaAccountManager
import mozilla.components.service.fxa.manager.SyncEnginesStorage
import mozilla.components.service.fxa.sync.*
import mozilla.components.service.fxa.toAuthType
import org.mozilla.geckoview.GeckoRuntime

private const val CLIENT_ID = BuildConfig.FXA_CLIENT_ID
internal const val CALLBACK = "https://accounts.firefox.com/oauth/success/$CLIENT_ID"

class FirefoxSync(private val app: HorizonApp) : AccountObserver, SyncStatusObserver, AccountEventsObserver {
    private val scope = MainScope()
    val library = Library(app, scope)
    val passwords = Passwords(app, scope)
    private val tabs = RemoteTabsStorage(app, LocalErrors)
    private val publishing = Mutex()
    private var latestWrite: Job? = null
    private var published: List<SyncTab>? = null
    val engines = mapOf(SyncEngine.Bookmarks to "书签", SyncEngine.History to "历史记录", SyncEngine.Tabs to "打开的标签页",
        SyncEngine.Passwords to "登录信息和密码")
    private val startup: Job
    private val manager: FxaAccountManager
    private val statuses = SyncEnginesStorage(app)
    var enabled by mutableStateOf(statuses.getStatus())
        private set
    private var ready = false
    var busy by mutableStateOf(false)
        private set
    var connected by mutableStateOf(false)
        private set
    var needsLogin by mutableStateOf(false)
        private set
    var email by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var syncing by mutableStateOf(false)
        private set
    var lastSync by mutableLongStateOf(0)
        private set
    var devices by mutableStateOf<List<Device>>(emptyList())
        private set
    var remote by mutableStateOf<Map<String, List<Link>>>(emptyMap())
        private set
    val received = mutableStateListOf<Link>()
    var login by mutableStateOf<LoginSession?>(null)
        private set
    private var attempt = 0
    private var loginTask: Job? = null

    val workspace = Workspace(app, this, scope)

    init {
        GlobalSyncableStoreProvider.configureStore(SyncEngine.Bookmarks to lazy { library.saved })
        GlobalSyncableStoreProvider.configureStore(SyncEngine.History to lazy { library.visits })
        GlobalSyncableStoreProvider.configureStore(SyncEngine.Tabs to lazy { tabs })
        GlobalSyncableStoreProvider.configureStore(SyncEngine.Passwords to lazy { passwords.database })
        val type = if (app.resources.configuration.smallestScreenWidthDp >= 600) DeviceType.TABLET else DeviceType.MOBILE
        manager = FxaAccountManager(
            app, FxaConfig(FxaServer.Release, CLIENT_ID, CALLBACK, null),
            DeviceConfig("Horizon · ${Build.MODEL}", type, setOf(DeviceCapability.SEND_TAB), secureStateAtRest = true),
            SyncConfig(engines.keys, PeriodicSyncConfig(periodMinutes = 60)),
            crashReporter = LocalErrors
        )
        manager.register(this)
        manager.registerForSyncEvents(this, ProcessLifecycleOwner.get(), false)
        manager.registerForAccountEvents(this, ProcessLifecycleOwner.get(), false)
        publish(workspace.tabs)
        val migration = library.migrate()
        startup = run("账户初始化失败") {
            migration.join()
            latestWrite?.join()
            manager.start()
            ready = true
            accountChanged()
        }
    }

    private fun run(failure: String, task: suspend () -> Unit) = scope.launch {
        try {
            task()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LocalErrors.submitCaughtException(e)
            error = failure
        }
    }

    fun publish(pages: List<Tab>) {
        val snapshot = pages.filter { !it.privateMode && !it.url.isAccountFlow() && it.url.webUrl().isNotBlank() }.map {
            SyncTab(listOf(TabEntry(it.link.title, it.url, null)), 0, it.lastUsed, false)
        }
        if (published == snapshot) return
        published = snapshot
        latestWrite = run("无法更新本机标签") {
            publishing.withLock {
                if (published !== snapshot) return@withLock
                try {
                    tabs.store(snapshot)
                } catch (error: Exception) {
                    if (published === snapshot) published = null
                    throw error
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun accountChanged() {
        connected = manager.authenticatedAccount() != null
        needsLogin = manager.accountNeedsReauth()
        email = manager.accountProfile()?.email.orEmpty()
        enabled = statuses.getStatus()
        lastSync = if (connected) getLastSynced(app) else 0L
        if (!connected) {
            devices = emptyList()
            remote = emptyMap()
            received.clear()
            syncing = false
        }
    }

    fun begin(runtime: GeckoRuntime) {
        if (busy || login != null) return
        val token = ++attempt
        busy = true
        error = null
        loginTask = run("无法启动登录，请检查网络或稍后重试") {
            try {
                startup.join()
                if (!ready) {
                    manager.start()
                    ready = true
                }
                if (manager.connectedAccount() != null) return@run
                val url = checkNotNull(manager.beginAuthentication(entrypoint = object : FxAEntryPoint {
                    override val entryName = "settings"
                }))
                if (token != attempt) return@run
                login = LoginSession(runtime, url, manager.accountProfile(), engines.keys,
                    onLogin = { payload ->
                        if (token == attempt) run("无法保存账户会话") { manager.handleWebChannelLogin(payload) }
                    },
                    onSuccess = { action, code, state, declined ->
                        if (token == attempt) finish(FxaAuthData(action.toAuthType(), code, state, declined))
                    },
                    onFailure = { if (token == attempt) { cancelLogin(); error = it } }
                ).also { it.start() }
            } finally {
                if (attempt == token) busy = false
            }
        }
    }

    fun cancelLogin() {
        if (login == null && loginTask?.isActive != true) return
        attempt++
        loginTask?.cancel()
        loginTask = null
        login?.close()
        login = null
        busy = false
    }

    private fun finish(data: FxaAuthData) {
        cancelLogin()
        busy = true
        run("登录未完成，请重新登录") {
            try {
                workspace.flush()
                if (published == null) publish(workspace.tabs)
                latestWrite?.join()
                manager.finishAuthentication(data)
                accountChanged()
                if (!connected || needsLogin) error = "账户授权未完成，请重新登录"
            } finally { busy = false }
        }
    }

    fun logout() = run("退出失败，请重试") {
        manager.logout()
        // Signing out can wipe the local sync store even when the visible tabs haven't changed.
        published = null
        accountChanged()
        error = null
    }

    fun syncNow() = run("无法启动同步，请检查网络") {
        error = null
        workspace.flush()
        if (published == null) publish(workspace.tabs)
        latestWrite?.join()
        manager.syncNow(SyncReason.User)
        refreshDevices()
    }

    fun toggle(engine: SyncEngine, value: Boolean) = run("无法修改同步设置") {
        manager.setEngineEnabled(engine, value)
        enabled = statuses.getStatus()
        if (engine == SyncEngine.Tabs && !value) remote = emptyMap()
    }

    fun refreshDevices() = run("读取远程设备失败") {
        val account = manager.connectedAccount() ?: return@run
        val constellation = account.deviceConstellation()
        constellation.refreshDevices()
        constellation.pollForCommands()
        val others = constellation.state()?.otherDevices.orEmpty()
        val synced = if (enabled[SyncEngine.Tabs] != false) tabs.getAll() else emptyMap()
        if (account !== manager.connectedAccount()) return@run
        devices = others
        remote = synced.mapValues { (_, pages) ->
            pages.mapNotNull { page ->
                val entry = page.history.getOrNull(page.active) ?: return@mapNotNull null
                if (entry.url.webUrl().isBlank()) null else Link(entry.title.ifBlank { entry.url }, entry.url)
            }
        }.mapKeys { it.key.id }
    }

    fun send(device: Device, link: Link) = run("发送标签页失败") {
        val command = DeviceCommandOutgoing.SendTab(link.title, link.url, TabPrivacy.Normal)
        val result = manager.connectedAccount()?.deviceConstellation()?.sendCommandToDevice(device.id, command)
        app.message(if (result == true) "已发送至 ${device.displayName}" else "发送失败，请重试")
    }

    override fun onEvents(events: List<AccountEvent>) {
        scope.launch {
            events.filterIsInstance<AccountEvent.DeviceCommandIncoming>().forEach { event ->
                (event.command as? DeviceCommandIncoming.TabReceived)?.entries?.forEach {
                    if (it.url.webUrl().isNotBlank()) received.add(0, Link(it.title, it.url))
                }
            }
        }
    }

    override fun onAuthenticated(account: OAuthAccount, authType: AuthType) {
        scope.launch { accountChanged(); error = null; refreshDevices() }
    }
    override fun onLoggedOut() { scope.launch { accountChanged() } }
    override fun onProfileUpdated(profile: Profile) { scope.launch { email = profile.email.orEmpty() } }
    override fun onAuthenticationProblems() { scope.launch { accountChanged(); needsLogin = true } }
    override fun onFlowError(error: AuthFlowError) { scope.launch { this@FirefoxSync.error = "授权失败，请重新登录" } }
    override fun onStarted() { scope.launch { syncing = true; error = null } }
    override fun onIdle() {
        scope.launch {
            syncing = false
            accountChanged()
            library.reload()
            refreshDevices()
        }
    }
    override fun onError(error: Exception?) {
        scope.launch { syncing = false; this@FirefoxSync.error = "同步失败，请检查账户和网络后重试" }
    }
}
