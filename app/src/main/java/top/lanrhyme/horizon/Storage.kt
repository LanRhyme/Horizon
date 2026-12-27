package top.lanrhyme.horizon

import androidx.core.content.edit
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Link(val title: String, val url: String, val guid: String? = null) {
    fun matches(q: String) = title.contains(q, true) || url.contains(q, true)

    // Remember a stable ID for suppressed suggestions without keeping a deleted URL in preferences.
    internal fun siteId() = UUID.nameUUIDFromBytes(url.pageKey().toByteArray()).toString()
}
data class Space(val name: String, val id: String = UUID.randomUUID().toString())

internal fun SharedPreferences.rows(key: String): List<JSONObject> {
    val data = runCatching { JSONArray(getString(key, "[]")) }.getOrNull() ?: return emptyList()
    return (0 until data.length()).mapNotNull { data.optJSONObject(it) }
}

internal fun String.webUrl() = takeIf { startsWith("https://", true) || startsWith("http://", true) }.orEmpty()

internal data class StoredTab(
    val id: String, val spaceId: String, val title: String, val url: String, val desktop: Boolean, val pinned: Boolean
)

internal data class WorkspaceState(val pages: List<StoredTab>, val groups: List<Space>, val activeId: String?) {
    fun write(prefs: SharedPreferences, previous: WorkspaceState?) {
        if (previous == this) return
        prefs.edit {
            if (pages != previous?.pages) {
                val rows = JSONArray()
                pages.forEach {
                    rows.put(JSONObject().put("id", it.id).put("spaceId", it.spaceId)
                        .put("title", it.title).put("url", it.url)
                        .put("isDesktopMode", it.desktop).put("isPinned", it.pinned))
                }
                putString("saved_tabs", rows.toString())
            }
            if (groups != previous?.groups) {
                val rows = JSONArray()
                groups.forEach { rows.put(JSONObject().put("name", it.name).put("id", it.id)) }
                putString("saved_spaces", rows.toString())
            }
            putString("saved_active_tab_id", activeId)
        }
    }
}

internal fun workspaceState(tabs: List<Tab>, groups: List<Space>, active: Tab): WorkspaceState {
    val regular = tabs.filterNot { it.privateMode || it.url.isAccountFlow() }
    val selected = active.takeIf { it in regular } ?: regular.maxByOrNull { it.lastUsed }
    val pages = regular.map { StoredTab(it.id, it.space.id, it.title, it.url, it.desktop, it.pinned) }
    return WorkspaceState(pages, groups.toList(), selected?.id)
}

class Workspace(context: Context, private val sync: FirefoxSync, private val scope: CoroutineScope) {
    val prefs = context.getSharedPreferences("horizon_tabs_spaces", Context.MODE_PRIVATE)
    var essentials by mutableStateOf(if (prefs.contains("essentials")) prefs.rows("essentials").map {
        Link(it.optString("title"), it.optString("url"))
    } else defaultSites.take(4))
        private set

    var hiddenSites by mutableStateOf(prefs.getStringSet("hidden_sites", emptySet()).orEmpty().toSet())
        private set

    fun restoreSites() {
        hiddenSites = emptySet()
        prefs.edit { remove("hidden_sites") }
    }

    // Exclude removed tiles from automatic suggestions, including the built-in sites.
    fun removeSite(link: Link) {
        val key = link.url.pageKey()
        updateEssentials(essentials.filterNot { it.url.pageKey() == key }, removed = link)
    }

    fun updateEssentials(links: List<Link>, removed: Link? = null) {
        essentials = links.filter { it.url.webUrl().isNotBlank() && !it.url.isAccountFlow() }
            .distinctBy { it.url.pageKey() }.take(8)
        val blocked = if (removed == null) hiddenSites else hiddenSites + removed.siteId()
        hiddenSites = blocked - essentials.map { it.siteId() }.toSet()
        val rows = JSONArray()
        essentials.forEach { rows.put(JSONObject().put("title", it.title).put("url", it.url)) }
        prefs.edit {
            putString("essentials", rows.toString())
            putStringSet("hidden_sites", hiddenSites)
        }
    }

    val spaces = mutableStateListOf<Space>().apply {
        prefs.rows("saved_spaces").forEach { add(Space(it.optString("name"), it.optString("id"))) }
        if (isEmpty()) add(Space("个人空间"))
    }
    val tabs = mutableStateListOf<Tab>().apply {
        val ids = hashSetOf<String>()
        val spaceById = spaces.associateBy { it.id }
        prefs.rows("saved_tabs").forEach { row ->
            if (row.optString("url").isAccountFlow()) return@forEach
            val space = spaceById[row.optString("spaceId")] ?: spaces.first()
            val key = row.optString("id").takeIf { it.isNotBlank() && ids.add(it) }
                ?: UUID.randomUUID().toString().also { ids.add(it) }
            add(Tab(space, key).apply {
                url = row.optString("url").webUrl()
                title = if (url.isEmpty()) "" else row.optString("title")
                desktop = row.optBoolean("isDesktopMode")
                pinned = row.optBoolean("isPinned")
            })
        }
        if (isEmpty()) add(Tab(spaces.first()))
    }
    var active by mutableStateOf(prefs.getString("saved_active_tab_id", null).let { id ->
        tabs.find { it.id == id } ?: tabs.first()
    })

    // Only immutable snapshots leave the UI thread. Serialize writes so an old redirect
    // can never overwrite a newer navigation, even if encoding a large workspace takes time.
    private val writes = Channel<WorkspaceState>(Channel.CONFLATED)
    private var pending: Job? = null

    init {
        scope.launch(Dispatchers.IO) {
            var previous: WorkspaceState? = null
            for (state in writes) {
                state.write(prefs, previous)
                previous = state
            }
        }
    }

    fun save() {
        if (pending != null) return
        pending = scope.launch {
            delay(200)
            pending = null
            capture()
        }
    }

    fun flush() {
        val job = pending ?: return
        job.cancel()
        pending = null
        capture()
    }

    private fun capture() {
        writes.trySend(workspaceState(tabs, spaces, active))
        sync.publish(tabs)
    }
}
