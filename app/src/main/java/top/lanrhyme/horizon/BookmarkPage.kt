package top.lanrhyme.horizon

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*
import java.text.Collator
import java.util.Locale

internal enum class BookmarkSort(val label: String) {
    Recent("最近添加"), Oldest("最早添加"), Title("按标题"), Domain("按网站")
}

internal fun bookmarkResults(
    links: List<Link>, parents: Map<String, String>, folder: String?, query: String, order: BookmarkSort,
): List<Link> {
    val term = query.trim()
    val matches = links.filter { (folder == null || parents[it.guid] == folder) && it.matches(term) }
    // Places supplies newest first. All view choices leave the stored order untouched.
    return when (order) {
        BookmarkSort.Recent -> matches
        BookmarkSort.Oldest -> matches.asReversed()
        BookmarkSort.Title -> {
            val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.SECONDARY }
            matches.sortedWith { a, b -> collator.compare(a.title, b.title) }
        }
        BookmarkSort.Domain -> matches.sortedBy { it.url.substringAfter("://")
            .substringBefore('/').substringBefore('?').substringBefore('#').lowercase().removePrefix("www.") }
    }
}

internal fun bookmarkColumns(grid: Boolean, width: Float, scale: Float): Int {
    if (!grid) return 1
    val cell = 134f * scale.coerceAtLeast(1f)
    return ((width + 10f) / (cell + 10f)).toInt().coerceIn(1, 3)
}

@Composable
internal fun BookmarkPage(b: Browser) {
    val library = b.library
    val look = b.look
    val links = library.bookmarks.links
    val parents = library.parents
    val folders = library.folders
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Link?>(null) }
    var removing by remember { mutableStateOf<Link?>(null) }
    val folder = picked?.takeIf { it in folders }
    val order = BookmarkSort.entries[look.bookmarkOrder]
    val matches = remember(links, parents, folder, query, order) {
        bookmarkResults(links, parents, folder, query, order)
    }
    val counts = remember(parents) { parents.values.groupingBy { it }.eachCount() }
    val c = RevoTheme.colors
    val motion = RevoTheme.motion
    val grid = look.bookmarkGrid
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RevoSearchBar(query, { query = it }, "搜索书签", "清空", Modifier.weight(1f))
        ChromeAction(if (grid) Tabler.Menu2 else Tabler.LayoutGrid, if (grid) "列表视图" else "网格视图",
            size = 44.dp, tint = c.accent) { look.bookmarkGrid = !grid }
        BookmarkMenu(b) { creating = true }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val columns = bookmarkColumns(grid, maxWidth.value, scale)
        val available = maxWidth
        val tiles = columns > 1
        val compact = maxHeight < 285.dp || (available < 320.dp && scale > 1.25f)
        val state = rememberLazyGridState()
        LaunchedEffect(folder, query, order) { state.scrollToItem(0) }
        LazyVerticalGrid(GridCells.Fixed(columns), state = state,
            verticalArrangement = Arrangement.spacedBy(if (tiles) 10.dp else 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    if (folders.isNotEmpty()) FolderStrip(folders, counts, links.size, folder,
                        available, compact || look.compactFolders) { picked = it }
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val heading = when {
                            query.isNotBlank() -> "搜索结果"
                            folder != null -> folders[folder].orEmpty()
                            else -> "全部书签"
                        }
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text(heading, Modifier.weight(1f, fill = false), color = c.text, fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("  ${matches.size}", color = c.subText, fontSize = 13.sp)
                        }
                        BookmarkOrdering(look, order)
                    }
                }
            }
            if (matches.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                val empty = query.isBlank() && folder == null
                RevoEmptyState(when {
                    query.isNotBlank() -> "没有匹配的书签"
                    folder != null -> "文件夹为空"
                    else -> "把喜欢的网页收在这里"
                }, Modifier.fillMaxWidth().padding(vertical = 20.dp), description = when {
                    empty -> "在页面菜单中点「收藏」，或从右上角导入 HTML 书签。"
                    folder != null -> "可以切换文件夹，或在编辑书签时移动网页。"
                    else -> "试试网站名称或网址中的关键词。"
                }, icon = { Icon(Tabler.Bookmark, null) })
                if (empty && !b.tab.privateMode && b.tab.url.canSavePage()) {
                    RevoButton({ library.bookmarks.update(b.tab.link) }, Modifier.fillMaxWidth()) { Text("收藏当前网页") }
                }
            }
            items(matches, key = { it.guid ?: it.url }) { link ->
                val modifier = if (motion == RevoMotion.Off) Modifier else Modifier.animateItem(
                    fadeInSpec = motion.timing(150), placementSpec = motion.timing(240),
                    fadeOutSpec = motion.timing(110, leaving = true))
                Box(modifier) {
                    BookmarkCard(b, link, tiles, { editing = link }, { removing = link })
                }
            }
        }
    }
    if (creating) CreateFolder(library) { creating = false }
    editing?.let { link -> EditBookmark(link, library) { editing = null } }
    removing?.let { link ->
        RevoConfirmDialog("移除这条书签？", link.title.take(100), "移除", "取消",
            { library.bookmarks.update(link, true); removing = null }, { removing = null }, isDestructive = true)
    }
}

@Composable
private fun BookmarkOrdering(look: BrowserLook, order: BookmarkSort) {
    var expanded by remember { mutableStateOf(false) }
    val c = RevoTheme.colors
    Box {
        Row(Modifier.heightIn(min = 44.dp).clip(RevoTheme.current.smoothCardShape)
            .clickable(onClickLabel = "书签排序") { expanded = true }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(order.label, fontSize = 13.sp, color = c.accent)
            Icon(Tabler.ChevronDown, null, Modifier.size(15.dp), tint = c.accent)
        }
        RevoDropdownMenu(expanded, { expanded = false }) {
            BookmarkSort.entries.forEach { option ->
                RevoDropdownMenuItem(option.label, {
                    look.bookmarkOrder = option.ordinal
                    expanded = false
                }, selected = option == order)
            }
        }
    }
}

@Composable
private fun FolderStrip(folders: Map<String, String>, counts: Map<String, Int>, total: Int,
                        selected: String?, width: Dp, compact: Boolean, choose: (String?) -> Unit) {
    val c = RevoTheme.colors
    val motion = RevoTheme.motion
    val shape = RevoTheme.corners.smoothShape(16.dp)
    val choices = remember(folders, counts) {
        listOf(null) + folders.keys.sortedByDescending { it in counts }
    }
    // Show complete cards with a small hint of the next one when the row scrolls.
    val visible = (width.value / (110 * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)))
        .toInt().coerceIn(2, 5)
    val hint = if (choices.size > visible) 20.dp else 0.dp
    val cardWidth = ((width - hint - 8.dp * (visible - 1)) / visible).coerceAtLeast(88.dp)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(choices, key = { it ?: "all" }) { id ->
            val active = id == selected
            val label = folders[id] ?: "全部"
            val count = if (id == null) total else counts[id] ?: 0
            val tint by animateColorAsState(if (active) c.accent else c.panel,
                motion.timing(190), label = "folderSurface")
            val ink = if (active) c.onAccent else c.text
            Column(Modifier.width(cardWidth).heightIn(min = 44.dp).clip(shape).background(tint)
                .semantics { this.selected = active; contentDescription = "$label，$count 条书签" }
                .clickable { choose(id) }.padding(horizontal = 12.dp, vertical = if (compact) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
                if (!compact) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (id == null) Tabler.BookmarkFilled else Tabler.FolderSymlink, null, Modifier.size(20.dp),
                        tint = if (active) ink else c.accent)
                    Spacer(Modifier.weight(1f))
                    Text(count.toString(), color = if (active) ink else c.subText, fontSize = 13.sp,
                        fontWeight = FontWeight.Medium)
                }
                Text(label, color = ink, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 1,
                    overflow = TextOverflow.StartEllipsis, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun BookmarkCard(b: Browser, link: Link, tile: Boolean, edit: () -> Unit, remove: () -> Unit) {
    val c = RevoTheme.colors
    val shape = RevoTheme.current.smoothCardShape
    val compact = !tile && b.look.compactBookmarks
    val multiline = tile || (!compact && LocalDensity.current.fontScale > 1.2f)
    val card = Modifier.fillMaxWidth().clip(shape).background(c.panel).revoHover()
        .combinedClickable(onClick = { b.navigate(link.url) }, onLongClickLabel = "编辑书签", onLongClick = edit)
    @Composable fun Title(modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(link.title, color = c.text, fontSize = if (tile) 14.sp else 15.sp,
                lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                maxLines = if (multiline) 2 else 1, minLines = if (tile) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (!compact) Text(link.url.toUri().host.orEmpty().removePrefix("www."), color = c.subText,
                fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    @Composable fun More() = LibraryMenu(b, link, "移除书签", edit = edit, remove = remove)
    if (tile) {
        Column(card.padding(start = 12.dp, top = 6.dp, end = 4.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SiteMark(link.url, 36.dp, tile = true)
                Spacer(Modifier.weight(1f))
                More()
            }
            Title(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp))
        }
    } else {
        Row(card.padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            SiteMark(link.url, if (compact) 28.dp else 38.dp, tile = true)
            Title(Modifier.weight(1f).padding(horizontal = 12.dp))
            More()
        }
    }
}
