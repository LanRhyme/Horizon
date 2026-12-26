package top.lanrhyme.horizon

import androidx.core.net.toUri
import androidx.compose.runtime.*
import mozilla.components.concept.sync.Profile
import mozilla.components.concept.sync.SyncEngine
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.*
import java.util.UUID

/** Ephemeral login window. No normal tab, history entry or persisted OAuth URL. */
class LoginSession(
    private val runtime: GeckoRuntime,
    private val url: String,
    private val profile: Profile?,
    private val engines: Set<SyncEngine>,
    private val onLogin: (String) -> Unit,
    private val onSuccess: (String?, String, String, Set<SyncEngine>?) -> Unit,
    private val onFailure: (String) -> Unit
) : WebExtension.MessageDelegate, WebExtension.PortDelegate, GeckoSession.NavigationDelegate {
    private val expected = requireNotNull(url.toUri().getQueryParameter("state")).also { require(it.isNotBlank()) }
    private val context = UUID.randomUUID().toString()
    private var closed = false
    var loading by mutableStateOf(true)
        private set
    var session by mutableStateOf<GeckoSession?>(null)
        private set

    fun start() {
        require(AccountOrigin.trusted(url))
        runtime.webExtensionController.ensureBuiltIn("resource://android/assets/fxa/", "accounts@horizon.local").accept({ bridge ->
            if (closed) return@accept
            if (bridge == null) return@accept onFailure("无法加载账户组件")
            val window = GeckoSession(GeckoSessionSettings.Builder().contextId(context).build())
            window.navigationDelegate = this
            window.progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) { loading = true }
                override fun onPageStop(session: GeckoSession, success: Boolean) { loading = false }
            }
            window.webExtensionController.setMessageDelegate(bridge, this, "horizonAccounts")
            window.open(runtime)
            session = window
            window.loadUri(url)
        }, { if (!closed) onFailure("无法启动账户组件") })
    }

    fun close() {
        closed = true
        session?.close()
        session = null
        runtime.storageController.clearDataForSessionContext(context)
    }

    override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
        val target = request.uri
        if (!AccountOrigin.trusted(target)) {
            if (request.hasUserGesture) onFailure("此登录窗口仅支持 Mozilla 账户，请使用邮箱登录")
            return GeckoResult.deny()
        }
        return if (redirect(target)) GeckoResult.deny() else GeckoResult.allow()
    }

    override fun onLocationChange(session: GeckoSession, url: String?,
        permissions: List<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
        if (url != null) redirect(url)
    }

    private fun redirect(url: String): Boolean {
        if (closed || url.substringBefore('?') != CALLBACK) return false
        val uri = url.toUri()
        complete(uri.getQueryParameter("action"), uri.getQueryParameter("code"), uri.getQueryParameter("state"), null)
        return true
    }

    override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
        if (!closed) onFailure("无法连接 Mozilla 账户服务器，请检查网络")
        return null
    }

    private fun trusted(sender: WebExtension.MessageSender) = !closed && sender.session === session &&
        sender.isTopLevel && sender.webExtension.isBuiltIn && sender.webExtension.id == "accounts@horizon.local" &&
        AccountOrigin.trusted(sender.url)

    override fun onConnect(port: WebExtension.Port) {
        if (trusted(port.sender)) port.setDelegate(this) else port.disconnect()
    }

    override fun onPortMessage(message: Any, port: WebExtension.Port) {
        if (!trusted(port.sender) || message !is JSONObject) return
        val command = message.optString("command")
        val data = message.optJSONObject("data")
        val response = when (command) {
            "fxaccounts:fxa_status" -> JSONObject()
                .put("signedInUser", JSONObject.NULL)
                .put("capabilities", JSONObject().put("engines", JSONArray(engines.map { it.nativeName }))
                    .put("choose_what_to_sync", true).put("can_link_account_uid", true))
            "fxaccounts:can_link_account" -> {
                val uid = data?.optString("uid")
                val matches = profile == null || if (uid.isNullOrEmpty()) profile.email == data?.optString("email") else profile.uid == uid
                JSONObject().put("ok", matches)
            }
            "fxaccounts:login" -> {
                if (data != null) onLogin(data.toString())
                return
            }
            "fxaccounts:oauth_login" -> {
                if (data == null) return
                val declined = data.optJSONArray("declinedSyncEngines")?.let { array ->
                    val names = (0 until array.length()).map { array.optString(it) }
                    engines.filterTo(mutableSetOf()) { it.nativeName in names }
                }
                return complete(data.optString("action"), data.optString("code"), data.optString("state"), declined)
            }
            else -> return
        }
        port.postMessage(JSONObject().put("messageId", message.opt("messageId")).put("command", command).put("data", response))
    }

    private fun complete(action: String?, code: String?, state: String?, declined: Set<SyncEngine>?) {
        if (closed) return
        if (code.isNullOrBlank() || state != expected) return onFailure("授权会话已失效，请重新登录")
        onSuccess(action, code, state, declined)
    }
}
