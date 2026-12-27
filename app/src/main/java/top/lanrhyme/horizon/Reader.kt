package top.lanrhyme.horizon

import androidx.core.content.edit
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.mozilla.geckoview.*
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import top.reverienook.revo.ui.*
import java.util.UUID

/** Message protocol implemented by Mozilla's feature-readerview assets. */
class Reader(private val browser: Browser) : WebExtension.MessageDelegate, WebExtension.PortDelegate {
    private val prefs = browser.workspace.prefs
    private var extension: WebExtension? = null
    private var disposed = false
    var scheme by mutableIntStateOf(prefs.getInt("paper", 0).coerceIn(0, 2))
        private set
    var size by mutableIntStateOf(prefs.getInt("readerFont", 4).coerceIn(1, 9))
        private set
    var serif by mutableStateOf(prefs.getBoolean("readerSerif", true))
        private set
    private val font get() = if (serif) "serif" else "sans-serif"
    private val paper get() = listOf("light", "sepia", "dark")[scheme]

    init {
        browser.runtime.webExtensionController.ensureBuiltIn(
            "resource://android/assets/extensions/readerview/", "readerview@mozac.org"
        ).accept({ installed ->
            if (disposed) return@accept
            extension = installed
            browser.workspace.tabs.forEach { tab -> tab.session?.let { attach(it) } }
        }, { browser.message("无法初始化阅读模式") })
    }

    fun attach(session: GeckoSession) {
        val reader = extension ?: return
        if (session.settings.usePrivateMode) return
        session.webExtensionController.setMessageDelegate(reader, this, "mozacReaderview")
        session.webExtensionController.setMessageDelegate(reader, this, "mozacReaderviewActive")
    }

    private fun owner(port: WebExtension.Port) =
        browser.workspace.tabs.find { it.session === port.sender.session }

    override fun onConnect(port: WebExtension.Port) {
        val tab = owner(port) ?: return
        if (disposed || !port.sender.isTopLevel) return
        port.setDelegate(this)
        tab.readerPort = port
        port.postMessage(JSONObject().put("action", "checkReaderState"))
    }

    override fun onPortMessage(message: Any, port: WebExtension.Port) {
        val tab = owner(port) ?: return
        if (message !is JSONObject || tab.readerPort !== port) return
        tab.readerAvailable = message.optBoolean("readerable")
        tab.reading = port.name == "mozacReaderviewActive"
        if (tab.reading) {
            val style = JSONObject().put("fontSize", size).put("fontType", font).put("colorScheme", paper)
            port.postMessage(JSONObject().put("action", "show").put("value", style))
        }
    }

    override fun onDisconnect(port: WebExtension.Port) {
        val tab = owner(port) ?: return
        if (tab.readerPort === port) {
            tab.readerPort = null
            tab.readerAvailable = false
            tab.reading = false
        }
    }

    fun toggle() {
        val tab = browser.tab
        val port = tab.readerPort ?: return
        if (tab.reading) {
            if (tab.back) tab.session?.goBack() else browser.reload()
            return
        }
        val base = extension?.metaData?.baseUrl ?: return
        val id = UUID.randomUUID().toString()
        port.postMessage(JSONObject().put("action", "cachePage").put("id", id))
        tab.session?.loadUri("${base}readerview.html?url=${Uri.encode(tab.url)}&id=$id&colorScheme=$paper")
    }

    fun changeSize(delta: Int) {
        size = (size + delta).coerceIn(1, 9)
        prefs.edit { putInt("readerFont", size) }
        post("changeFontSize", delta)
    }

    fun typeface(useSerif: Boolean) {
        serif = useSerif
        prefs.edit { putBoolean("readerSerif", serif) }
        post("setFontType", font)
    }

    fun color(index: Int) {
        scheme = index
        prefs.edit { putInt("paper", index) }
        post("setColorScheme", paper)
    }

    private fun post(action: String, value: Any) {
        browser.workspace.tabs.filter { it.reading }.forEach {
            it.readerPort?.postMessage(JSONObject().put("action", action).put("value", value))
        }
    }

    fun dispose() {
        disposed = true
        browser.workspace.tabs.forEach { it.readerPort = null; it.reading = false; it.readerAvailable = false }
    }
}

@Composable
fun ReaderControls(reader: Reader) {
    val c = RevoTheme.colors
    val papers = listOf("白纸", "暖色", "夜间")
    val shape = RevoTheme.corners.smoothShape(16.dp)
    var menu by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
        .clip(shape).background(c.panel).glassBorder(shape)) {
        val compact = maxWidth < 390.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChromeAction(Tabler.TextDecrease, "缩小文字", reader.size > 1, size = 44.dp) { reader.changeSize(-1) }
            Box(if (compact) Modifier.weight(1f) else Modifier, contentAlignment = Alignment.Center) {
                Row(Modifier.heightIn(min = 44.dp).clip(shape).clickable { menu = true }
                    .padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Aa  ${10 + reader.size * 2}", color = c.accent, fontWeight = FontWeight.SemiBold,
                        fontFamily = if (reader.serif) FontFamily.Serif else FontFamily.SansSerif, fontSize = 15.sp)
                    Icon(Tabler.ChevronDown, "阅读外观", Modifier.size(15.dp), tint = c.icon)
                }
                RevoDropdownMenu(menu, { menu = false }) {
                    listOf("衬线体", "无衬线体").forEachIndexed { index, label ->
                        RevoDropdownMenuItem(label, { reader.typeface(index == 0); menu = false },
                            selected = reader.serif == (index == 0))
                    }
                    if (compact) papers.forEachIndexed { index, label ->
                        RevoDropdownMenuItem(label, { reader.color(index); menu = false }, selected = reader.scheme == index)
                    }
                    RevoDropdownMenuItem("恢复默认外观", {
                        reader.changeSize(4 - reader.size)
                        reader.color(0)
                        reader.typeface(true)
                        menu = false
                    }, leadingIcon = { Icon(Tabler.Restore, null) })
                }
            }
            ChromeAction(Tabler.TextIncrease, "放大文字", reader.size < 9, size = 44.dp) { reader.changeSize(1) }
            if (!compact) RevoSegmentedBar(papers, reader.scheme, reader::color, Modifier.weight(1f))
            ChromeAction(Tabler.X, "退出阅读模式", size = 44.dp, click = reader::toggle)
        }
    }
}
