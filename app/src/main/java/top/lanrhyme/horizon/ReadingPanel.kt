package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

@Composable
internal fun ReadingAction(b: Browser, link: Link, close: () -> Unit = {}) {
    val saved = b.readingList.find(link.url) != null
    Tool(Tabler.Book, if (saved) "已加入 · 查看稍后读" else "加入稍后读") {
        close()
        b.saveForLater(link)
    }
}

@Composable
internal fun ReadingPanel(b: Browser) {
    val list = b.readingList
    val c = RevoTheme.colors
    var filter by remember { mutableStateOf(ReadingFilter.All) }
    var query by remember { mutableStateOf("") }
    var oldest by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<ReadingItem?>(null) }
    val unread = list.unread
    val read = list.items.size - unread
    val matches = remember(list.items, query, filter, oldest) {
        val results = list.filtered(filter, query)
        if (oldest) results.asReversed() else results
    }
    val canAdd = b.tab.url.canSavePage() && list.find(b.tab.url) == null
    if (list.items.isNotEmpty()) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RevoSearchBar(query, { query = it }, "搜索稍后读", "清空", Modifier.weight(1f))
            if (canAdd) ChromeAction(Tabler.Plus, "将当前页加入稍后读", size = 44.dp) { b.saveForLater(b.tab.link) }
            Box {
                ChromeAction(Tabler.Dots, "排序与清理", size = 44.dp) { menu = true }
                RevoDropdownMenu(menu, { menu = false }) {
                    RevoDropdownMenuItem("最近添加优先", { menu = false; oldest = false }, selected = !oldest)
                    RevoDropdownMenuItem("最早添加优先", { menu = false; oldest = true }, selected = oldest)
                    if (read > 0) RevoDropdownMenuItem("清除全部已读（$read）",
                        { menu = false; clear = true }, isDestructive = true)
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReadingFilter.entries.forEach { type ->
                val count = when (type) {
                    ReadingFilter.All -> list.items.size
                    ReadingFilter.Unread -> unread
                    ReadingFilter.Read -> read
                }
                RevoTextButton({ filter = type }, primary = type == filter) { Text("${type.label} $count") }
            }
        }
    }
    val motion = RevoTheme.motion
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        if (list.items.isEmpty()) item {
            RevoEmptyState("还没有待阅读的网页", Modifier.fillMaxWidth().padding(vertical = 24.dp),
                description = "在页面菜单中选择「加入稍后读」，也可以长按网页链接保存。列表仅保存在本机，阅读需要联网。",
                icon = { Icon(Tabler.Book, null) })
            if (canAdd) RevoButton({ b.saveForLater(b.tab.link) }, Modifier.fillMaxWidth()) { Text("加入当前网页") }
        } else if (matches.isEmpty()) item {
            RevoEmptyState(when {
                query.isNotBlank() -> "没有匹配的网页"
                filter == ReadingFilter.Unread -> "全部读完了"
                else -> "还没有已读网页"
            }, Modifier.fillMaxWidth().padding(vertical = 20.dp), icon = { Icon(Tabler.Book, null) })
        }
        items(matches, key = { it.link.url }) { entry ->
            Box(Modifier.libraryMotion(this, motion)) { ReadingRow(b, entry) { removing = entry } }
        }
        if (matches.isNotEmpty()) item {
            Text("仅保存在本机 · 阅读需要联网", color = c.subText, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
    removing?.let { entry ->
        RevoConfirmDialog("从稍后读移除？", entry.link.title.take(100), "移除", "取消",
            { list.remove(entry); removing = null }, { removing = null }, isDestructive = true)
    }
    if (clear) RevoConfirmDialog("清除全部已读网页？", "将移除稍后读中的全部 $read 个已读网页，包括筛选范围以外的网页。书签和历史记录不受影响。",
        "清除已读", "取消", { list.clearRead(); clear = false }, { clear = false }, isDestructive = true)
}

@Composable
private fun ReadingRow(b: Browser, entry: ReadingItem, remove: () -> Unit) {
    val (link, read) = entry
    val c = RevoTheme.colors
    val shape = RevoTheme.current.smoothCardShape
    Row(Modifier.fillMaxWidth().clip(shape).background(c.panel).revoHover()
        .clickable(onClickLabel = "打开网页") {
            b.readingList.mark(entry, true)
            b.openSite(link)
        }.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            SiteMark(link.url, 38.dp, tile = true)
            if (!read) Box(Modifier.align(Alignment.TopEnd).size(11.dp)
                .background(c.accent, CircleShape).border(2.dp, c.panel, CircleShape))
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)
            .semantics { stateDescription = if (read) "已读" else "未读" }) {
            Text(link.title, color = if (read) c.subText else c.text, fontSize = 15.sp,
                fontWeight = if (read) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(link.url.toUri().host.orEmpty().removePrefix("www."), color = c.subText, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ChromeAction(if (read) Tabler.Restore else Tabler.Check, if (read) "标为未读" else "标为已读",
            size = 44.dp, tint = if (read) c.subText else c.accent) { b.readingList.mark(entry, !read) }
        LibraryMenu(b, link, "从稍后读移除", remove = remove)
    }
}
