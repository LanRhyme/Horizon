package top.lanrhyme.horizon

import android.Manifest.permission.*
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.*
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission.*
import org.mozilla.geckoview.StorageController.ClearFlags
import top.reverienook.revo.ui.*

private val permissionLabels = mapOf(
    PERMISSION_GEOLOCATION to "位置信息",
    PERMISSION_PERSISTENT_STORAGE to "持久存储",
    PERMISSION_MEDIA_KEY_SYSTEM_ACCESS to "受保护的媒体",
    PERMISSION_LOCAL_NETWORK_ACCESS to "本地网络",
    PERMISSION_LOCAL_DEVICE_ACCESS to "本地设备"
)

private fun String.origin(): String? {
    val uri = toUri()
    if (uri.scheme != "https" && !(uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1"))) return null
    if (uri.host.isNullOrEmpty() || uri.userInfo != null) return null
    return "${uri.scheme}://${uri.encodedAuthority}"
}

class SitePermissions(private val b: Browser) : PermissionDelegate {
    class Request(val session: GeckoSession, val origin: String, val label: String, val resolve: (Boolean) -> Unit)
    class AndroidRequest(val session: GeckoSession, val permissions: Array<String>, val callback: Callback) {
        var launched = false
        var cancelled = false
    }

    var request by mutableStateOf<Request?>(null)
        private set
    var system by mutableStateOf<AndroidRequest?>(null)
        private set

    private fun active(session: GeckoSession) =
        session === b.tab.session && b.panel == Panel.None && b.prompts.current == null && !b.tab.error

    private fun ask(session: GeckoSession, uri: String, label: String, resolve: (Boolean) -> Unit) {
        val origin = uri.origin()
        if (origin == null || !active(session) || request != null) return resolve(false)
        request = Request(session, origin, label, resolve)
    }

    fun answer(item: Request, allow: Boolean) {
        if (request !== item) return
        request = null
        item.resolve(allow && active(item.session))
    }

    fun cancel() {
        request?.let { answer(it, false) }
        // A system result can arrive after switching tabs. Never apply it to another page.
        system?.let { if (!it.launched) finishSystem(false) else it.cancelled = true }
    }

    fun finishSystem(granted: Boolean) {
        val item = system ?: return
        system = null
        if (granted && !item.cancelled && active(item.session)) item.callback.grant() else item.callback.reject()
    }

    override fun onAndroidPermissionsRequest(session: GeckoSession, permissions: Array<out String>?, callback: Callback) {
        val needed = permissions?.toMutableSet() ?: return callback.reject()
        if (!active(session) || system != null || needed.isEmpty() ||
            needed.any { it !in setOf(CAMERA, RECORD_AUDIO, ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION) }) return callback.reject()
        val app = b.getApplication<HorizonApp>()
        if (needed.all { app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) return callback.grant()
        if (ACCESS_FINE_LOCATION in needed) needed.add(ACCESS_COARSE_LOCATION)
        system = AndroidRequest(session, needed.toTypedArray(), callback)
    }

    @androidx.annotation.OptIn(org.mozilla.geckoview.ExperimentalGeckoViewApi::class)
    override fun onContentPermissionRequest(session: GeckoSession, perm: ContentPermission): GeckoResult<Int> {
        if (perm.permission == PERMISSION_AUTOPLAY_INAUDIBLE) return GeckoResult.fromValue(VALUE_ALLOW)
        val label = permissionLabels[perm.permission] ?: return GeckoResult.fromValue(VALUE_DENY)
        val result = GeckoResult<Int>()
        val previous = request
        ask(session, perm.uri, label) { result.complete(if (it) VALUE_ALLOW else VALUE_DENY) }
        if (request !== previous) perm.notifyShown()
        return result
    }

    override fun onMediaPermissionRequest(session: GeckoSession, uri: String, video: Array<out MediaSource>?,
                                          audio: Array<out MediaSource>?, callback: MediaCallback) {
        val camera = video?.firstOrNull { it.source == MediaSource.SOURCE_CAMERA }
        val mic = audio?.firstOrNull { it.source == MediaSource.SOURCE_MICROPHONE }
        if ((!video.isNullOrEmpty() && camera == null) || (!audio.isNullOrEmpty() && mic == null) || (camera == null && mic == null))
            return callback.reject()
        val label = listOfNotNull(camera?.let { "相机" }, mic?.let { "麦克风" }).joinToString("和")
        ask(session, uri, label) { if (it) callback.grant(camera, mic) else callback.reject() }
    }
}

@Composable
fun PermissionDialogs(permissions: SitePermissions) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        permissions.finishSystem(results.isNotEmpty() && results.all { (name, allowed) ->
            allowed || (name == ACCESS_FINE_LOCATION && results[ACCESS_COARSE_LOCATION] == true)
        })
    }
    val system = permissions.system
    LaunchedEffect(system) {
        if (system != null && !system.launched) {
            system.launched = true
            launcher.launch(system.permissions)
        }
    }
    permissions.request?.let { item ->
        RevoConfirmDialog("允许使用${item.label}？", item.origin, "允许", "拒绝",
            { permissions.answer(item, true) }, { permissions.answer(item, false) })
    }
}

@Composable
fun SitePanel(b: Browser) {
    val page = b.tab
    val url = page.url.toUri()
    val host = url.host ?: return
    val origin = "${url.scheme}://${url.encodedAuthority}"
    val storage = b.runtime.storageController
    var grants by remember(origin) { mutableStateOf<List<ContentPermission>>(emptyList()) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(origin) {
        storage.getPermissions(origin, page.privateMode).accept({ grants = it.orEmpty() }, { b.message("无法读取网站权限") })
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(origin, color = RevoTheme.colors.text, modifier = Modifier.padding(8.dp))
        page.trackingPermission?.let { permission ->
            RevoSettingSwitch("跟踪保护", b.tracking && permission.value != VALUE_ALLOW, {
                storage.setPermission(permission, if (it) VALUE_DENY else VALUE_ALLOW)
                b.panel = Panel.None
                page.session?.reload()
            }, enabled = b.tracking, summary = if (b.tracking) "更改后自动刷新此网站" else "已在隐私设置中全局关闭")
        }
        Section("网站权限")
        val decisions = grants.filter { it.permission in permissionLabels && it.value != VALUE_PROMPT }
        if (decisions.isEmpty()) Text("此网站没有已保存的权限决定", color = RevoTheme.colors.subText, modifier = Modifier.padding(8.dp))
        decisions.forEach { entry ->
            RevoListItem(permissionLabels.getValue(entry.permission),
                supportingText = if (entry.value == VALUE_ALLOW) "允许" else "拒绝",
                trailingContent = {
                    RevoTextButton({
                        storage.setPermission(entry, VALUE_PROMPT)
                        grants = grants - entry
                    }) { Text("重置") }
                })
        }
        if (!page.privateMode) RevoButton({ confirm = true }, Modifier.fillMaxWidth(), primary = false) {
            Text("清除此网站的数据")
        }
    }
    if (confirm) RevoConfirmDialog("清除网站数据？", "清除 $host 的 Cookie、本地存储和权限，可能需要重新登录。",
        "清除", "取消", {
            confirm = false
            storage.clearDataFromHost(host, ClearFlags.COOKIES or ClearFlags.DOM_STORAGES or ClearFlags.PERMISSIONS)
                .accept({ b.message("已清除网站数据") }, { b.message("部分数据未能清除") })
            b.panel = Panel.None
        }, { confirm = false }, isDestructive = true)
}
