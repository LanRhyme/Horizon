package top.lanrhyme.horizon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import org.mozilla.geckoview.StorageController.ClearFlags
import top.reverienook.revo.ui.*

@Composable
fun PrivacyPanel(b: Browser) {
    var confirm by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var downloads by remember { mutableStateOf(false) }
    var sites by remember { mutableStateOf(false) }
    var caches by remember { mutableStateOf(true) }
    var settings by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RevoSettingSwitch("跟踪保护", b.tracking, b::protect, summary = "拦截已知跟踪器")
        RevoSettingSwitch("全球隐私控制", b.options.globalPrivacy, { b.options.globalPrivacy = it },
            summary = "向网站发送不出售或共享个人数据的请求")
        RevoSettingSwitch("保护隐私标签画面", b.look.hidePrivate, { b.look.hidePrivate = it },
            summary = "浏览隐私标签时阻止截屏和最近任务预览")
        Section("仅 HTTPS 模式")
        RevoSegmentedBar(listOf("关闭", "仅隐私标签", "全部网页"), b.https, b::httpsMode)
        Section("清除浏览数据")
        RevoSettingSwitch("浏览历史", history, { history = it }, summary = "包括已同步到本机的访问记录")
        RevoSettingSwitch("Cookie 与网站数据", sites, { sites = it }, summary = "可能需要重新登录网站")
        RevoSettingSwitch("下载记录", downloads, { downloads = it }, summary = "保留已保存的文件")
        RevoSettingSwitch("缓存的图片与文件", caches, { caches = it })
        RevoSettingSwitch("网站权限", settings, { settings = it })
        RevoButton({ confirm = true }, Modifier.fillMaxWidth(), enabled = downloads || history || sites || caches || settings) {
            Text("清除所选数据")
        }
    }
    if (confirm) RevoConfirmDialog("清除浏览数据？", "所选数据将从本机删除，此操作无法撤销。", "清除", "取消", {
        if (downloads) b.downloads.clear()
        var flags = 0L
        if (caches) flags = flags or ClearFlags.ALL_CACHES
        if (sites) flags = flags or ClearFlags.COOKIES or ClearFlags.DOM_STORAGES or ClearFlags.AUTH_SESSIONS
        if (settings) flags = flags or ClearFlags.PERMISSIONS
        if (history) { b.closed.clear(); b.library.history.update() }
        if (flags != 0L) b.runtime.storageController.clearData(flags).accept(
            { b.message("网站数据已清除") }, { b.message("部分数据未能清除") })
        confirm = false
    }, { confirm = false }, isDestructive = true)
}

@Composable
fun LinkActions(b: Browser, link: Link) {
    val context = LocalContext.current
    val close = { b.pressedLink = null }
    RevoDialogSurface(close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(link.url, Modifier.padding(10.dp), maxLines = 3, overflow = TextOverflow.Ellipsis,
                color = RevoTheme.colors.subText)
            Tool(Tabler.Plus, "在新标签页打开") {
                close()
                b.newTab(privateMode = b.tab.privateMode)
                b.navigate(link.url)
            }
            Tool(Tabler.Stack2, "在后台标签中打开") {
                close()
                b.openInBackground(link)
            }
            Tool(Tabler.EyeOff, "在隐私标签中打开") {
                close()
                b.newTab(privateMode = true)
                b.navigate(link.url)
            }
            if (!b.tab.privateMode && link.url.canSavePage()) ReadingAction(b, link, close)
            Tool(Tabler.Bookmark, "添加书签") { close(); b.library.bookmarks.update(link) }
            Tool(Tabler.Copy, "复制链接") {
                b.copyLink(link.url)
                close()
            }
            cleanLink(link.url)?.let { clean ->
                Tool(Tabler.Shield, "复制去除跟踪参数的链接") { b.copyLink(clean); close() }
            }
            Tool(Tabler.Share2, "分享链接") {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, link.url), null))
                close()
            }
        }
    }
}

internal fun Browser.copyLink(url: String) {
    val app = getApplication<HorizonApp>()
    val clip = ClipData.newPlainText("Horizon", url)
    if (tab.privateMode && android.os.Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    app.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    if (android.os.Build.VERSION.SDK_INT < 33) message("链接已复制")
}
