package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import mozilla.components.concept.sync.DeviceCapability
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import top.reverienook.revo.ui.*
import java.text.DateFormat
import java.util.Date

@Composable
fun EmbeddedPage(
    session: GeckoSession,
    modifier: Modifier = Modifier,
    overlay: Boolean = false,
    toolbarHeightPx: Int = 0,
    toolbarHidden: Boolean = false,
) {
    val activity = androidx.activity.compose.LocalActivity.current as? MainActivity
    // A TextureView can lose its surface while DocumentsUI or another activity covers us.
    // Rebind the live GeckoSession to a fresh view after a stop, without reloading the page.
    key(activity?.displayEpoch) {
        var viewportHeight by remember { mutableIntStateOf(0) }
        AndroidView(
            factory = { context ->
                GeckoView(context).apply {
                    if (overlay) setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                    setOnKeyListener { _, code, event ->
                        event.isCtrlPressed && activity?.onKeyShortcut(code, event) == true
                    }
                }
            },
            modifier = modifier.fillMaxSize().onSizeChanged { viewportHeight = it.height },
            onRelease = { it.releaseSession() },
            update = {
                if (it.session !== session) {
                    it.releaseSession()
                    it.setSession(session)
                }
                // Keep the full drawing surface, but tell Gecko where to anchor
                // fixed elements. A small multi-window viewport can be shorter
                // than the controls. Setting the maximum resets clipping to zero.
                val height = toolbarHeightPx.coerceAtMost((viewportHeight - 1).coerceAtLeast(0))
                it.setDynamicToolbarMaxHeight(height)
                if (toolbarHidden) it.setVerticalClipping(-height)
            }
        )
    }
}

@Composable
fun Section(label: String) {
    Text(label, Modifier.padding(start = 6.dp, top = 12.dp, bottom = 4.dp), color = RevoTheme.colors.subText,
        fontWeight = FontWeight.Medium, fontSize = 14.sp)
}

@Composable
fun AccountPanel(b: Browser) {
    val s = b.sync
    val c = RevoTheme.colors
    val login = s.login
    var confirm by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    if (login != null) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = c.accent, modifier = Modifier.size(18.dp))
            Text("accounts.firefox.com", color = c.text, modifier = Modifier.weight(1f).padding(start = 8.dp))
            RevoTextButton(s::cancelLogin) { Text("取消登录") }
        }
        val page = login.session
        if (login.loading) RevoLinearProgressIndicator(modifier = Modifier.height(3.dp))
        if (page != null) EmbeddedPage(page, overlay = true)
        return
    }
    s.error?.let { Text(it, color = c.error, modifier = Modifier.padding(8.dp)) }
    if (s.busy || s.syncing) RevoLinearProgressIndicator(modifier = Modifier.height(4.dp))
    if (!s.connected || s.needsLogin) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(12.dp))
            Icon(Icons.Rounded.Devices, null, Modifier.size(52.dp), tint = c.accent)
            Text(if (s.needsLogin) "重新连接 Firefox" else "在设备间继续浏览",
                fontSize = 23.sp, fontWeight = FontWeight.Bold, color = c.text)
            Text("登录 Mozilla 账户后，Horizon 会合并并同步本机和其他设备的书签、历史记录、登录密码及普通标签页。隐私标签不会上传。",
                color = c.subText, lineHeight = 23.sp)
            RevoButton({ s.begin(b.runtime) }, Modifier.fillMaxWidth(), enabled = !s.busy) {
                Text(if (s.busy) "正在连接…" else "登录 Firefox 账户")
            }
            if (s.connected) RevoTextButton({ confirm = true }) { Text("退出账户") }
        }
    } else {
        LaunchedEffect(Unit) { s.refreshDevices() }
        RevoListItem(s.email.ifBlank { "已连接 Firefox" },
            supportingText = when {
                s.syncing -> "正在同步…"
                s.lastSync > 0 -> "上次同步 " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(s.lastSync))
                else -> "等待首次同步"
            }, leadingContent = { Icon(Icons.Rounded.AccountCircle, null, tint = c.accent) },
            trailingContent = { Action(Icons.Rounded.Sync, "立即同步", !s.syncing) { s.syncNow() } })
        RevoTabRow(listOf("同步设置", "其他设备"), selected, { selected = it })
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (selected == 0) {
                item { Section("同步内容") }
                s.engines.forEach { (engine, title) ->
                    item {
                        RevoSettingSwitch(title, s.enabled[engine] != false, { s.toggle(engine, it) })
                    }
                }
                item {
                    Text("Firefox 会将同步选项应用到你的账户。Horizon 每小时请求一次后台同步，实际时间由系统安排。",
                        Modifier.padding(8.dp), color = c.subText, fontSize = 13.sp)
                    RevoButton({ s.syncNow() }, Modifier.fillMaxWidth(), enabled = !s.syncing) { Text("立即同步") }
                    RevoTextButton({ confirm = true }, Modifier.fillMaxWidth()) { Text("退出账户", color = c.error) }
                }
            } else {
                if (s.received.isNotEmpty()) {
                    item { Section("收到的标签页") }
                    items(s.received) { link ->
                        LinkRow(link, { s.received.remove(link); b.newTab(); b.navigate(link.url) })
                    }
                }
                if (s.devices.isEmpty() && s.remote.isEmpty()) item { Section("尚未发现其他设备") }
                s.devices.forEach { device ->
                    item {
                        RevoListItem(device.displayName, supportingText = device.deviceType.name,
                            trailingContent = {
                                if (DeviceCapability.SEND_TAB in device.capabilities && !b.tab.privateMode && !b.tab.url.isAccountFlow() && b.tab.url.webUrl().isNotBlank()) {
                                    RevoTextButton({ s.send(device, b.tab.link) }) { Text("发送当前页") }
                                }
                            })
                    }
                }
                s.remote.forEach { (id, links) ->
                    if (links.isNotEmpty()) {
                        item { Section(s.devices.find { it.id == id }?.displayName ?: "其他设备 · ${id.takeLast(4)}") }
                        items(links) { link -> LinkRow(link, { b.newTab(); b.navigate(link.url) }) }
                    }
                }
            }
        }
    }
    if (confirm) RevoConfirmDialog("退出 Firefox 账户？", "停止此设备的同步。已经同步到本机的书签、历史记录和密码仍会保留。", "退出", "取消",
        { confirm = false; s.logout() }, { confirm = false }, isDestructive = true)
}
