package top.lanrhyme.horizon

import androidx.core.content.edit
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Link(val title: String, val url: String, val guid: String? = null)
data class Space(val name: String, val id: String = UUID.randomUUID().toString())

internal fun SharedPreferences.rows(key: String): List<JSONObject> {
    val data = runCatching { JSONArray(getString(key, "[]")) }.getOrNull() ?: return emptyList()
    return (0 until data.length()).mapNotNull { data.optJSONObject(it) }
}

internal fun String.webUrl() = takeIf { startsWith("https://", true) || startsWith("http://", true) }.orEmpty()

class Workspace(context: Context, private val sync: FirefoxSync) {
    val prefs = context.getSharedPreferences("horizon_tabs_spaces", Context.MODE_PRIVATE)
    var essentials by mutableStateOf(if (prefs.contains("essentials")) prefs.rows("essentials").map {
        Link(it.optString("title"), it.optString("url"))
    } else defaultSites.take(4))
        private set

    fun updateEssentials(links: List<Link>) {
        essentials = links.filter { it.url.webUrl().isNotBlank() && !it.url.isAccountFlow() }
            .distinctBy { it.url.trimEnd('/') }.take(8)
        val rows = JSONArray()
        essentials.forEach { rows.put(JSONObject().put("title", it.title).put("url", it.url)) }
        prefs.edit { putString("essentials", rows.toString()) }
    }

    val spaces = mutableStateListOf<Space>().apply {
        prefs.rows("saved_spaces").forEach { add(Space(it.optString("name"), it.optString("id"))) }
        if (isEmpty()) add(Space("个人空间"))
    }
    val tabs = mutableStateListOf<Tab>().apply {
        prefs.rows("saved_tabs").forEach { row ->
            if (row.optString("url").isAccountFlow()) return@forEach
            val space = spaces.find { it.id == row.optString("spaceId") } ?: spaces.first()
            val key = row.optString("id").takeIf { id -> id.isNotBlank() && none { it.id == id } }
                ?: UUID.randomUUID().toString()
            add(Tab(space, key).apply {
                url = row.optString("url").webUrl()
                title = if (url.isEmpty()) "" else row.optString("title")
                desktop = row.optBoolean("isDesktopMode")
                pinned = row.optBoolean("isPinned")
            })
        }
        if (isEmpty()) add(Tab(spaces.first()))
    }
    var active by mutableStateOf(tabs.find { it.id == prefs.getString("saved_active_tab_id", null) } ?: tabs.first())

    fun save() {
        val pages = JSONArray()
        val regular = tabs.filterNot { it.privateMode || it.url.isAccountFlow() }
        sync.publish(regular)
        regular.forEach {
            pages.put(JSONObject().put("id", it.id).put("spaceId", it.space.id)
                .put("title", it.title).put("url", it.url)
                .put("isDesktopMode", it.desktop).put("isPinned", it.pinned))
        }
        val groups = JSONArray()
        spaces.forEach { groups.put(JSONObject().put("name", it.name).put("id", it.id)) }
        prefs.edit {
            putString("saved_tabs", pages.toString())
            putString("saved_spaces", groups.toString())
            putString("saved_active_tab_id", if (active.privateMode) regular.lastOrNull()?.id else active.id)
        }
    }
}
