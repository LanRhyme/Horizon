package top.lanrhyme.horizon

import android.content.SharedPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit

enum class Scene(val label: String, val seed: Color) {
    Dusk("暮蓝", Color(0xff7896dd)),
    Pine("青松", Color(0xff4bada1)),
    Ember("晚霞", Color(0xffcf7991))
}

class BrowserLook(private val prefs: SharedPreferences) {
    var collapsed by flag("collapsed", false)
    var right by flag("sidebarRight", false)
    var essentials by flag("showEssentials", true)
    var clock by flag("clock", true)
    var shortcuts by flag("showSites", true)
    var glass by flag("glass", true)
    var width by mutableIntStateOf(prefs.getInt("sidebarWidth", 264).coerceIn(232, 340))
        private set
    var scene by mutableStateOf(Scene.entries.find { it.name == prefs.getString("scene", null) } ?: Scene.Dusk)
        private set

    private fun flag(key: String, initial: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        private var current by mutableStateOf(prefs.getBoolean(key, initial))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = current
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            current = value
            prefs.edit { putBoolean(key, value) }
        }
    }

    fun resize(dp: Int) {
        width = dp.coerceIn(232, 340)
        prefs.edit { putInt("sidebarWidth", width) }
    }

    fun wallpaper(value: Scene) {
        scene = value
        prefs.edit { putString("scene", value.name) }
    }
}
