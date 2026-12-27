package top.lanrhyme.horizon

import android.content.SharedPreferences
import top.reverienook.revo.ui.*
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit

internal val violetTint: Color
    @Composable get() = if (RevoTheme.current.dark) Color(0xffbca7ff) else Color(0xff6847bb)

internal val greenTint: Color
    @Composable get() = if (RevoTheme.current.dark) Color(0xff7bd7c4) else Color(0xff157766)

enum class Scene(val label: String, val seed: Color) {
    Tide("潮汐", Color(0xff3877e8)),
    Dusk("暮蓝", Color(0xff7896dd)),
    Pine("青松", Color(0xff4bada1)),
    Ember("晚霞", Color(0xffcf7991))
}

class BrowserLook(private val prefs: SharedPreferences) {
    var dense by flag("dense", false)
    var showFooter by flag("showFooter", true)
    var showSeconds by flag("showSeconds", false)
    var hour24 by flag("hour24", true)
    var showDate by flag("showDate", true)
    var wallpaper by flag("wallpaper", true)
    var immersive by flag("immersive", false)
    var swipeTabs by flag("swipeTabs", true)
    var bottomAddress by flag("bottomAddress", true)
    var hidePrivate by flag("securePrivate", true)
    var followAccent by flag("followAccent", false)
    var radius by number("radius", 18, 0..28)
    var motionStyle by number("motion", 0, RevoMotion.entries.indices)
    val motion get() = RevoMotion.entries[motionStyle] != RevoMotion.Off
    var contrast by number("contrast", 1, RevoContrast.entries.indices)
    var palette by number("palette", 0, RevoPalette.entries.indices)
    var collapsed by flag("collapsed", false)
    var right by flag("sidebarRight", false)
    var essentials by flag("showEssentials", true)
    var clock by flag("clock", false)
    var showRecent by flag("showRecent", true)
    var showQuickTools by flag("showQuickTools", true)
    var fillShortcuts by flag("fillShortcuts", true)
    var phoneShortcut by number("phoneShortcut", 0, 0..3)
    var bookmarkGrid by flag("bookmarkGrid", false)
    var bookmarkOrder by number("bookmarkOrder", 0, BookmarkSort.entries.indices)
    var compactFolders by flag("compactFolders", false)
    var compactBookmarks by flag("compactBookmarks", false)
    var iconSize by number("siteIconSize", 1, 0..2)
    var iconShape by number("siteIconShape", 0, 0..2)
    var siteColumns by number("siteColumns", 0, 0..3)
    var siteLabels by flag("siteLabels", true)
    var wordmark by flag("wordmark", true)
    var showReport by flag("showReport", true)
    var shortcuts by flag("showSites", true)
    var glass by flag("glass", true)
    var width by mutableIntStateOf(prefs.getInt("sidebarWidth", 264).coerceIn(232, 340))
        private set
    var scene by mutableStateOf(Scene.entries.find { it.name == prefs.getString("scene", null) } ?: Scene.Tide)
        private set

    private fun number(key: String, initial: Int, range: IntRange) = object : ReadWriteProperty<Any?, Int> {
        private var current by mutableIntStateOf(prefs.getInt(key, initial).coerceIn(range))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = current
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            current = value.coerceIn(range)
            prefs.edit { putInt(key, current) }
        }
    }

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
