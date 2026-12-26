package top.lanrhyme.horizon

import androidx.core.net.toUri
import android.net.Uri
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.mozilla.geckoview.*
import org.mozilla.geckoview.WebExtension.InstallException.ErrorCodes
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class AddonListing(val id: String, val title: String, val summary: String, val file: String)
data class PermissionRequest(val title: String, val permissions: List<String>, val respond: (Boolean) -> Unit)

class Addons(
    private val browser: Browser,
    private val app: HorizonApp,
    private val scope: CoroutineScope,
    private val runtime: GeckoRuntime
) : WebExtensionController.PromptDelegate, WebExtension.ActionDelegate, WebExtension.TabDelegate {
    private val controller = runtime.webExtensionController
    private val actions = mutableStateMapOf<Pair<String, GeckoSession?>, WebExtension.Action>()
    private val prompts = mutableStateListOf<PermissionRequest>()
    val prompt get() = prompts.firstOrNull()
    var installed by mutableStateOf<List<WebExtension>>(emptyList())
        private set
    var popup by mutableStateOf<GeckoSession?>(null)
        private set
    var popupTitle by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf<String?>(null)
    var results by mutableStateOf<List<AddonListing>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var section by mutableIntStateOf(0)
    private var searchJob: Job? = null
    private var disposed = false

    init {
        controller.promptDelegate = this
        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onReady(extension: WebExtension) { if (!extension.isBuiltIn) refresh() }
            override fun onOptionalPermissionsChanged(extension: WebExtension) { refresh() }
        })
        refresh()
    }

    fun refresh() {
        controller.list().accept({ list ->
            if (disposed) return@accept
            installed = list.orEmpty().filterNot { it.isBuiltIn }.sortedBy { it.metaData.name }
            val enabled = installed.filter { it.metaData.enabled }
            actions.keys.removeAll { key -> enabled.none { it.id == key.first } }
            enabled.forEach {
                it.setActionDelegate(this)
                it.setTabDelegate(this)
            }
            browser.workspace.tabs.forEach { page -> page.session?.let { attach(it) } }
        }, { status = "读取扩展失败" })
    }

    fun attach(session: GeckoSession) {
        installed.filter { it.metaData.enabled }.forEach {
            session.webExtensionController.setActionDelegate(it, this)
        }
    }

    fun detach(session: GeckoSession) {
        actions.keys.removeAll { it.second == session }
    }

    fun active(session: GeckoSession?, value: Boolean) {
        if (session != null && session.isOpen) controller.setTabActive(session, value)
    }

    fun search() {
        searchJob?.cancel()
        val text = query.trim()
        searchJob = scope.launch {
            searching = true
            status = null
            try {
                results = withContext(Dispatchers.IO) {
                    val filter = if (text.isBlank()) "sort=users" else "q=${Uri.encode(text)}"
                    val url = "https://addons.mozilla.org/api/v5/addons/search/?app=android&appversion=157.0&type=extension&lang=zh-CN&page_size=25&$filter"
                    val connection = URL(url).openConnection() as HttpsURLConnection
                    val data = try {
                        connection.connectTimeout = 12000
                        connection.readTimeout = 18000
                        connection.inputStream.bufferedReader().use { JSONObject(it.readText()).getJSONArray("results") }
                    } finally { connection.disconnect() }
                    fun JSONObject.label(field: String): String {
                        val labels = optJSONObject(field) ?: return ""
                        return labels.optString("zh-CN").ifBlank {
                            labels.optString("en-US").ifBlank { labels.keys().asSequence().firstOrNull()?.let { labels.optString(it) }.orEmpty() }
                        }
                    }
                    (0 until data.length()).mapNotNull { i ->
                        val row = data.getJSONObject(i)
                        val version = row.optJSONObject("current_version") ?: return@mapNotNull null
                        if (version.optJSONObject("compatibility")?.has("android") != true) return@mapNotNull null
                        val file = version.optJSONObject("file")?.optString("url") ?: return@mapNotNull null
                        if (!file.startsWith("https://addons.mozilla.org/")) return@mapNotNull null
                        AddonListing(row.getString("guid"), row.label("name"), row.label("summary"), file)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                results = emptyList()
                status = "无法访问 Mozilla 扩展目录，请检查网络后重试"
            } finally { if (isActive) searching = false }
        }
    }

    fun install(url: String) {
        if (busy) return
        val uri = url.trim().toUri()
        if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) {
            status = "请输入 HTTPS 格式的 XPI 下载链接"
            return
        }
        execute(controller.install(uri.toString(), WebExtensionController.INSTALLATION_METHOD_MANAGER), "已安装扩展")
    }

    fun importFile(uri: Uri) {
        if (busy || uri.scheme != "content") return
        busy = true
        status = null
        scope.launch {
            val file = try {
                withContext(Dispatchers.IO) { File.createTempFile("extension-", ".xpi", app.cacheDir) }
            } catch (_: java.io.IOException) {
                status = "无法暂存扩展，请检查可用存储空间"
                busy = false
                return@launch
            }
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(app.contentResolver.openInputStream(uri)).use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(32768)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= 64L * 1024 * 1024)
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                }
                val task = controller.install(Uri.fromFile(file).toString(), WebExtensionController.INSTALLATION_METHOD_FROM_FILE)
                execute(task, "已安装扩展", file)
            } catch (_: Exception) {
                file.delete()
                busy = false
                status = "无法读取扩展，请选择小于 64 MB 的 XPI 文件"
            }
        }
    }

    fun toggle(ext: WebExtension, enabled: Boolean) {
        val source = WebExtensionController.EnableSource.USER
        execute(if (enabled) controller.enable(ext, source) else controller.disable(ext, source),
            if (enabled) "已启用" else "已停用")
    }

    fun privateAccess(ext: WebExtension, value: Boolean) =
        execute(controller.setAllowedInPrivateBrowsing(ext, value), "隐私浏览权限已更新")

    fun remove(ext: WebExtension) = execute(controller.uninstall(ext), "已卸载扩展")
    fun update(ext: WebExtension) = execute(controller.update(ext), "已更新扩展", update = true)

    private fun <T> execute(task: GeckoResult<T>, success: String, file: File? = null, update: Boolean = false) {
        busy = true
        status = null
        task.accept({ result ->
            file?.delete()
            busy = false
            if (!disposed) {
                status = if (update && result == null) "已是最新版本" else success
                section = 0
                refresh()
            }
        }, { cause ->
            file?.delete()
            busy = false
            status = when ((cause as? WebExtension.InstallException)?.code) {
                ErrorCodes.ERROR_NETWORK_FAILURE -> "下载失败，请检查网络"
                ErrorCodes.ERROR_SIGNEDSTATE_REQUIRED -> "扩展缺少有效的 Mozilla 签名"
                ErrorCodes.ERROR_INCOMPATIBLE -> "此扩展与当前浏览器不兼容"
                ErrorCodes.ERROR_BLOCKLISTED -> "此扩展已被 Mozilla 阻止"
                ErrorCodes.ERROR_USER_CANCELED -> "已取消安装"
                ErrorCodes.ERROR_CORRUPT_FILE -> "扩展文件无效或已损坏"
                else -> "操作失败，请检查扩展和网络"
            }
        })
    }

    private fun <T> ask(ext: WebExtension, verb: String, permissions: Array<out String>, origins: Array<out String>,
                        data: Array<out String>, answer: (Boolean) -> T): GeckoResult<T> {
        val result = GeckoResult<T>()
        if (disposed || browser.sync.login != null) {
            result.complete(answer(false))
            return result
        }
        val details = permissions.map { "权限 · $it" } + origins.map { "网站 · $it" } + data.map { "数据收集 · $it" }
        val title = "$verb ${ext.metaData.name} ${ext.metaData.version}？"
        lateinit var request: PermissionRequest
        request = PermissionRequest(title, details.distinct()) { allow ->
            if (prompts.remove(request)) result.complete(answer(allow))
        }
        prompts.add(request)
        return result
    }

    override fun onInstallPromptRequest(extension: WebExtension, permissions: Array<out String>,
        origins: Array<out String>, data: Array<out String>) =
        ask(extension, "安装", permissions, origins, data) { WebExtension.PermissionPromptResponse(it, false, false) }

    override fun onUpdatePrompt(extension: WebExtension, permissions: Array<out String>,
        origins: Array<out String>, data: Array<out String>) =
        ask(extension, "更新", permissions, origins, data) { if (it) AllowOrDeny.ALLOW else AllowOrDeny.DENY }

    override fun onOptionalPrompt(extension: WebExtension, permissions: Array<out String>,
        origins: Array<out String>, data: Array<out String>) =
        ask(extension, "授予额外权限给", permissions, origins, data) { if (it) AllowOrDeny.ALLOW else AllowOrDeny.DENY }

    override fun onBrowserAction(extension: WebExtension, session: GeckoSession?, action: WebExtension.Action) {
        actions[extension.id to session] = action
    }

    fun action(ext: WebExtension): WebExtension.Action? {
        if (browser.tab.session == null || !ext.metaData.enabled || (browser.tab.privateMode && !ext.metaData.allowedInPrivateBrowsing)) return null
        val default = actions[ext.id to null]
        val tab = actions[ext.id to browser.tab.session] ?: return default
        return if (default != null && default !== tab) tab.withDefault(default) else tab
    }

    override fun onTogglePopup(extension: WebExtension, action: WebExtension.Action) =
        onOpenPopup(extension, action)

    override fun onOpenPopup(extension: WebExtension, action: WebExtension.Action): GeckoResult<GeckoSession>? {
        if (browser.sync.login != null) return null
        val view = window(extension)
        view.open(runtime)
        return GeckoResult.fromValue(view)
    }

    private fun window(ext: WebExtension): GeckoSession {
        closePopup()
        val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(browser.tab.privateMode && ext.metaData.allowedInPrivateBrowsing).build())
        session.progressDelegate = object : GeckoSession.ProgressDelegate {}
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                if (popup == session) {
                    status = "无法加载扩展页面"
                    closePopup()
                }
                return null
            }
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                if (request.uri.webUrl().isEmpty()) return GeckoResult.allow()
                if (request.hasUserGesture) {
                    closePopup()
                    browser.newTab(privateMode = browser.tab.privateMode)
                    browser.navigate(request.uri)
                }
                return GeckoResult.deny()
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) { if (session === popup) closePopup() }
        }
        popupTitle = ext.metaData.name ?: ext.id
        popup = session
        browser.panel = Panel.Extensions
        return session
    }

    override fun onNewTab(source: WebExtension, createDetails: WebExtension.CreateTabDetails): GeckoResult<GeckoSession>? {
        val url = createDetails.url ?: return null
        if (browser.sync.login != null || (browser.tab.privateMode && !source.metaData.allowedInPrivateBrowsing)) return null
        if (url.startsWith("moz-extension://")) return GeckoResult.fromValue(window(source))
        if (url.webUrl().isEmpty()) return null
        closePopup()
        return GeckoResult.fromValue(browser.newSessionTab(url, browser.tab.space, browser.tab.privateMode))
    }

    override fun onOpenOptionsPage(source: WebExtension) {
        val url = source.metaData.optionsPageUrl ?: return
        if (browser.sync.login != null) return
        window(source).apply { open(runtime); loadUri(url) }
    }

    fun closePopup() {
        popup?.close()
        popup = null
    }

    fun dispose() {
        disposed = true
        closePopup()
        prompts.toList().forEach { it.respond(false) }
        controller.promptDelegate = null
        controller.setAddonManagerDelegate(null)
        installed.forEach { it.setActionDelegate(null); it.setTabDelegate(null) }
    }
}
