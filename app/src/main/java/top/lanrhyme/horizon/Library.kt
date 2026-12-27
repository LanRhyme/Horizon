package top.lanrhyme.horizon

import androidx.core.content.edit
import android.content.Context
import android.net.Uri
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

    // Preserve folder components, including literal slashes inside folder names.
    private data class FolderPath(val mobile: Boolean, val names: List<String>)
    private var paths = emptyMap<String, FolderPath>()
    internal var pendingBookmarks by mutableStateOf<List<FileBookmark>?>(null)
        private set
    var transferring by mutableStateOf(false)
        private set

    private fun transfer(task: suspend () -> Unit) {
        if (transferring) return
        transferring = true
        scope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.message("书签操作失败，请检查文件和存储权限")
            } finally {
                transferring = false
            }
        }
    }

    fun prepareImport(uri: Uri) = transfer {
        val parsed = try {
            withContext(Dispatchers.IO) {
                requireNotNull(app.contentResolver.openInputStream(uri)).use(BookmarkFile::read)
            }
        } catch (e: BookmarkFile.Limit) {
            app.message(e.reason)
            return@transfer
        }
        val existing = bookmarks.links.mapTo(hashSetOf()) { it.url.pageKey() }
        val fresh = parsed.filterNot { it.link.url.pageKey() in existing }
        when {
            parsed.isEmpty() -> app.message("文件中没有可导入的网页书签")
            fresh.isEmpty() -> app.message("这些书签已在资料库中")
            else -> pendingBookmarks = fresh
        }
    }

    fun cancelImport() { pendingBookmarks = null }

    fun importBookmarks() {
        val entries = pendingBookmarks ?: return
        pendingBookmarks = null
        transfer {
            var count = 0
            writes.withLock {
                bookmarks.read()
                val seen = bookmarks.links.mapTo(hashSetOf()) { it.url.pageKey() }
                val mobile = BookmarkRoot.Mobile.id
                val folders = mutableMapOf<List<String>, String>(emptyList<String>() to mobile)
                paths.forEach { (id, path) ->
                    if (path.mobile) folders[path.names] = id
                }
                try {
                    for ((link, path) in entries) {
                        if (!seen.add(link.url.pageKey())) continue
                        var parent = mobile
                        path.forEachIndexed { index, name ->
                            val key = path.take(index + 1)
                            parent = folders[key] ?: saved.addFolder(parent, name).getOrThrow().also { folders[key] = it }
                        }
                        saved.addItem(parent, link.url, link.title, null).getOrThrow()
                        count++
                    }
                } finally {
                    // A provider or storage failure can happen after a partial import.
                    bookmarks.read()
                }
            }
            app.message("已导入 $count 条书签")
        }
    }

    fun exportBookmarks(uri: Uri) = transfer {
        val entries = bookmarks.links.filter { it.url.canSavePage() }.map { link ->
            FileBookmark(link, paths[parents[link.guid]]?.names.orEmpty())
        }
        withContext(Dispatchers.IO) {
            requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
                BookmarkFile.write(it, entries)
            }
        }
        app.message("已导出 ${entries.size} 条书签")
    }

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
        val components = mutableMapOf<String, FolderPath>()
        fun visit(node: BookmarkNode, path: List<String>, mobile: Boolean) {
            when (node.type) {
                BookmarkNodeType.FOLDER -> {
                    val name = when (node.guid) {
                        BookmarkRoot.Mobile.id -> "移动书签"
                        BookmarkRoot.Toolbar.id -> "书签工具栏"
                        BookmarkRoot.Menu.id -> "书签菜单"
                        BookmarkRoot.Unfiled.id -> "其他书签"
                        else -> node.title.orEmpty()
                    }
                    val parts = path + name
                    components[node.guid] = FolderPath(mobile, if (mobile) parts.drop(1) else parts)
                    groups[node.guid] = parts.joinToString(" / ")
                    node.children.orEmpty().forEach { visit(it, parts, mobile) }
                }
                BookmarkNodeType.ITEM -> if (!node.url?.webUrl().isNullOrBlank()) items.add(node)
                else -> Unit
            }
        }
        root.children.orEmpty().forEach { visit(it, emptyList(), it.guid == BookmarkRoot.Mobile.id) }
        paths = components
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
