package top.lanrhyme.horizon

import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

internal data class ReadingItem(val link: Link, val read: Boolean = false)

internal enum class ReadingFilter(val label: String) {
    All("全部"), Unread("未读"), Read("已读")
}

internal class ReadingList(initial: List<ReadingItem>, private val persist: (List<ReadingItem>) -> Unit) {
    var items by mutableStateOf(initial.filter { it.link.url.canSavePage() }.distinctBy { it.link.url.pageKey() })
        private set
    val unread get() = items.count { !it.read }

    fun find(url: String): ReadingItem? {
        val key = url.pageKey()
        return items.find { it.link.url.pageKey() == key }
    }

    fun filtered(filter: ReadingFilter, query: String): List<ReadingItem> {
        val q = query.trim()
        return items.filter { (filter == ReadingFilter.All || it.read == (filter == ReadingFilter.Read)) &&
            it.link.matches(q) }
    }

    fun add(link: Link, privateMode: Boolean): Boolean {
        if (privateMode || !link.url.canSavePage() || find(link.url) != null || items.size >= LIMIT) return false
        val title = link.title.trim().take(256).ifBlank { link.url }
        update(listOf(ReadingItem(Link(title, link.url))) + items)
        return true
    }

    fun mark(item: ReadingItem, read: Boolean) =
        update(items.map { if (it == item) it.copy(read = read) else it })

    fun remove(item: ReadingItem) = update(items - item)
    fun clearRead() = update(items.filterNot { it.read })

    private fun update(next: List<ReadingItem>) {
        if (next == items) return
        items = next
        persist(next)
    }

    companion object {
        const val LIMIT = 300

        fun load(prefs: SharedPreferences): ReadingList {
            val key = "reading_list"
            val entries = prefs.rows(key).map {
                val url = it.optString("url")
                ReadingItem(Link(it.optString("title").ifBlank { url }, url), it.optBoolean("read"))
            }
            return ReadingList(entries) { items ->
                val rows = JSONArray()
                items.forEach { (link, read) ->
                    rows.put(JSONObject().put("title", link.title).put("url", link.url).put("read", read))
                }
                prefs.edit { putString(key, rows.toString()) }
            }
        }
    }
}

internal fun Browser.saveForLater(link: Link) {
    if (tab.privateMode || !link.url.canSavePage()) return message("此页面无法加入稍后读")
    when {
        readingList.find(link.url) != null -> panel = Panel.Reading
        readingList.add(link, tab.privateMode) -> {
            if (panel == Panel.Tools) panel = Panel.None
            message("已加入稍后读")
        }
        else -> message("稍后读已满，请先移除一些网页")
    }
}
