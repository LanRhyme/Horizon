package top.lanrhyme.horizon

import androidx.core.content.edit
import android.content.Context
import org.json.JSONArray
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mozilla.appservices.places.BookmarkRoot
import mozilla.components.browser.storage.sync.PlacesBookmarksStorage
import mozilla.components.browser.storage.sync.PlacesHistoryStorage
import mozilla.components.concept.storage.PageObservation
import mozilla.components.concept.storage.BookmarkInfo
import mozilla.components.concept.storage.BookmarkNode
import mozilla.components.concept.storage.BookmarkNodeType
import mozilla.components.concept.storage.PageVisit
import mozilla.components.concept.storage.VisitType

// Both the UI and Mozilla's sync worker use the same Places database. The two
// shelves are read-only snapshots, never a second source for merging sync data.
class Library(private val app: HorizonApp, private val scope: CoroutineScope) {
    val saved = PlacesBookmarksStorage(app)
    val visits = PlacesHistoryStorage(app, LocalErrors)
    val bookmarks = Shelf(true)
    val history = Shelf(false)
    private val writes = Mutex()
    var folders by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var parents by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    fun folder(title: String) = enqueue {
        saved.addFolder(BookmarkRoot.Mobile.id, title.trim()).getOrThrow()
        bookmarks.read()
    }

    fun edit(guid: String, title: String, url: String, parent: String?) = enqueue {
        val move = parent?.takeUnless { parents[guid] == it }
        saved.updateNode(guid, BookmarkInfo(move, null, title.trim(), url)).getOrThrow()
        bookmarks.read()
    }

    private suspend fun bookmarkTree(): List<Link> {
        val root = saved.getTree(BookmarkRoot.Root.id, recursive = true).getOrThrow() ?: return emptyList()
        val groups = linkedMapOf<String, String>()
        val items = mutableListOf<BookmarkNode>()
        fun visit(node: BookmarkNode, path: String) {
            when (node.type) {
                BookmarkNodeType.FOLDER -> {
                    val name = when (node.guid) {
                        BookmarkRoot.Mobile.id -> "移动书签"
                        BookmarkRoot.Toolbar.id -> "书签工具栏"
                        BookmarkRoot.Menu.id -> "书签菜单"
                        BookmarkRoot.Unfiled.id -> "其他书签"
                        else -> node.title.orEmpty()
                    }
                    val label = if (path.isEmpty()) name else "$path / $name"
                    groups[node.guid] = label
                    node.children.orEmpty().forEach { visit(it, label) }
                }
                BookmarkNodeType.ITEM -> if (!node.url?.webUrl().isNullOrBlank()) items.add(node)
                else -> Unit
            }
        }
        root.children.orEmpty().forEach { visit(it, "") }
        folders = groups
        parents = items.associate { it.guid to it.parentGuid.orEmpty() }
        return items.sortedByDescending { it.dateAdded }.map {
            val url = requireNotNull(it.url)
            Link(it.title?.takeIf(String::isNotBlank) ?: url, url, it.guid)
        }
    }

    inner class Shelf(private val isBookmark: Boolean) {
        var links by mutableStateOf<List<Link>>(emptyList())
            private set

        internal suspend fun read() {
            links = if (isBookmark) {
                bookmarkTree()
            } else {
                visits.getVisitsPaginated(0, 1000).filter { it.url.webUrl().isNotEmpty() }
                    .distinctBy { it.url }.map { Link(it.title?.takeIf(String::isNotBlank) ?: it.url, it.url) }
            }
        }

        fun update(link: Link? = null, remove: Boolean = false) = enqueue {
            when {
                link == null -> if (!isBookmark) visits.deleteEverything()
                isBookmark && remove -> {
                    val guid = link.guid ?: links.firstOrNull { it.url == link.url }?.guid
                    if (guid != null) saved.deleteNode(guid).getOrThrow()
                }
                isBookmark -> addBookmark(link)
                remove -> visits.deleteVisitsFor(link.url)
                else -> record(link)
            }
            read()
        }
    }

    private suspend fun addBookmark(link: Link) {
        if (saved.getBookmarksWithUrl(link.url).getOrThrow().isEmpty()) {
            saved.addItem(BookmarkRoot.Mobile.id, link.url, link.title, null).getOrThrow()
        }
    }

    private suspend fun record(link: Link) {
        if (link.url.isAccountFlow()) return
        visits.recordVisit(link.url, PageVisit(VisitType.LINK))
        visits.recordObservation(link.url, PageObservation(title = link.title))
    }

    private fun enqueue(task: suspend () -> Unit) = scope.launch {
        try {
            writes.withLock { task() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LocalErrors.submitCaughtException(e)
            app.message("无法更新资料库，请检查可用存储空间")
        }
    }

    fun reload() = enqueue {
        bookmarks.read()
        history.read()
    }

    fun migrate() = enqueue {
        val old = app.getSharedPreferences("horizon_browser_data", Context.MODE_PRIVATE)
        if (!old.getBoolean("places_imported", false)) {
            // Parse both arrays before writing. If a record is malformed, the
            // original preferences must survive this migration attempt.
            fun legacy(key: String): List<Link> {
                val rows = JSONArray(old.getString(key, "[]"))
                return (rows.length() - 1 downTo 0).mapNotNull { index ->
                    val row = rows.getJSONObject(index)
                    val url = row.getString("url").webUrl()
                    if (url.isEmpty() || url.isAccountFlow()) null else Link(row.optString("title", url), url)
                }
            }
            val favorites = legacy("saved_bookmarks")
            val past = legacy("saved_history")
            favorites.forEach { addBookmark(it) }
            if (past.isNotEmpty()) {
                val seen = visits.getVisited(past.map { it.url })
                past.forEachIndexed { i, link -> if (seen.getOrNull(i) == false) record(link) }
            }
            // Keep a legacy data set intact if the storage API suppressed a write error.
            val verified = past.isEmpty() || visits.getVisited(past.map { it.url }).let { results ->
                results.size == past.size && results.all { it }
            }
            if (verified) old.edit {
                putBoolean("places_imported", true)
                remove("saved_bookmarks")
                remove("saved_history")
            }
        }
        bookmarks.read()
        history.read()
    }
}
