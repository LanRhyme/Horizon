package top.lanrhyme.horizon

import androidx.core.content.edit
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.mozilla.geckoview.*
import top.reverienook.revo.ui.RevoSegmentedBar
import java.util.UUID

/** Message protocol implemented by Mozilla's feature-readerview assets. */
class Reader(private val browser: Browser) : WebExtension.MessageDelegate, WebExtension.PortDelegate {
    private val prefs = browser.workspace.prefs
    private var extension: WebExtension? = null
    private var disposed = false
    var scheme by mutableIntStateOf(prefs.getInt("paper", 0))
        private set
    var size by mutableIntStateOf(prefs.getInt("readerFont", 4))
        private set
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
            val style = JSONObject().put("fontSize", size).put("fontType", "serif").put("colorScheme", paper)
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
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Action(Icons.Rounded.TextDecrease, "缩小文字", reader.size > 1) { reader.changeSize(-1) }
        RevoSegmentedBar(listOf("白纸", "暖色", "夜间"), reader.scheme, reader::color, Modifier.weight(1f))
        Action(Icons.Rounded.TextIncrease, "放大文字", reader.size < 9) { reader.changeSize(1) }
    }
}
