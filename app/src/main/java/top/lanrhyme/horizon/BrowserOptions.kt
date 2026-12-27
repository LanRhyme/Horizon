package top.lanrhyme.horizon

import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.core.content.edit
import org.mozilla.geckoview.GeckoRuntime
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

class BrowserOptions(private val prefs: SharedPreferences, private val runtime: GeckoRuntime) {
    var desktop by flag("desktopDefault", false)
    var reading by flag("readingSuggestions", true)
    var history by flag("historySuggestions", true)
    var bookmarks by flag("bookmarkSuggestions", true)
    var tabs by flag("tabSuggestions", true)
    var webFonts by flag("webFonts", true) { runtime.settings.setWebFontsEnabled(it) }
    var zoom by flag("forceZoom", false) { runtime.settings.setForceUserScalableEnabled(it) }
    var autoZoom by flag("autoZoom", true) { runtime.settings.setInputAutoZoomEnabled(it) }
    var globalPrivacy by flag("globalPrivacy", false) { runtime.settings.setGlobalPrivacyControl(it) }
    var systemText by flag("systemText", true) { updateText() }
    var font by mutableIntStateOf(prefs.getInt("webFontSize", 100).coerceIn(75, 200))
        private set

    var template by mutableStateOf(prefs.getString("searchTemplate", "").orEmpty().takeIf(::validSearchTemplate).orEmpty())
        private set
    val engines get() = if (template.isBlank()) Engine.entries.dropLast(1) else Engine.entries
    var privateEngine by mutableStateOf(engines.find { it.name == prefs.getString("privateEngine", "") })
        private set

    fun effective(engine: Engine, privateMode: Boolean) =
        (if (privateMode) privateEngine ?: engine else engine).takeIf { it in engines } ?: Engine.Bing

    fun resolve(input: String, engine: Engine, privateMode: Boolean) =
        effective(engine, privateMode).resolve(input, template)

    fun choosePrivate(engine: Engine?) {
        privateEngine = engine
        prefs.edit { putString("privateEngine", engine?.name) }
    }

    fun customize(value: String) {
        val normalized = value.trim()
        if (normalized.isNotEmpty() && !validSearchTemplate(normalized)) return
        template = normalized
        if (template.isBlank() && privateEngine == Engine.Custom) choosePrivate(null)
        prefs.edit { putString("searchTemplate", template) }
    }

    fun apply() {
        with(runtime.settings) {
            setWebFontsEnabled(webFonts)
            setForceUserScalableEnabled(zoom)
            setInputAutoZoomEnabled(autoZoom)
            setGlobalPrivacyControl(globalPrivacy)
        }
        updateText()
    }

    fun resize(value: Int) {
        font = value.coerceIn(75, 200)
        prefs.edit { putInt("webFontSize", font) }
        updateText()
    }

    private fun updateText() {
        runtime.settings.setAutomaticFontSizeAdjustment(systemText)
        if (!systemText) runtime.settings.setFontSizeFactor(font / 100f)
    }

    private fun flag(key: String, initial: Boolean, update: (Boolean) -> Unit = {}) =
        object : ReadWriteProperty<Any?, Boolean> {
            private var current by mutableStateOf(prefs.getBoolean(key, initial))
            override fun getValue(thisRef: Any?, property: KProperty<*>) = current
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
                current = value
                prefs.edit { putBoolean(key, value) }
                update(value)
            }
        }
}
