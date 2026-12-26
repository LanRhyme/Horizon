package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

// Keep the same vertical ordering and gestures as a tablet, with the main
// actions fixed at the bottom and the remaining height reserved for tabs.
@Composable
internal fun PhoneTabs(b: Browser) {
    var finding by remember { mutableStateOf(false) }
    var filter by remember(b.tab.space.id) { mutableStateOf("") }
    val query = filter.trim()
    val visible = if (query.isEmpty()) b.tabs else b.tabs.filter { page ->
        if (page.privateMode && !b.tab.privateMode && b.look.hidePrivate) "隐私浏览".contains(query)
        else page.caption.contains(query, true) || page.url.toUri().host.orEmpty().contains(query, true)
    }
    val (pinned, other) = visible.partition { it.pinned }
    val c = RevoTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val short = maxHeight < 400.dp
        val cramped = maxHeight < 212.dp
        val pinnedHeight = (maxHeight * .28f).coerceAtLeast(66.dp)
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (finding) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    RevoSearchBar(filter, { filter = it }, "筛选标签页", "清空", Modifier.weight(1f).focusRequester(focus),
                        onSearch = { visible.singleOrNull()?.let(b::select) })
                    ChromeAction(Icons.Rounded.Close, "结束筛选", size = 44.dp) { filter = ""; finding = false }
                } else {
                    Box(Modifier.weight(1f)) { SpacePicker(b, false) }
                    ChromeAction(Icons.Rounded.Search, "筛选标签页", size = 44.dp) { finding = true }
                    ChromeAction(Icons.Rounded.Close, "关闭侧栏", size = 44.dp, click = b::dismissPanel)
                }
            }
            if (!short) {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (query.isBlank()) "标签页" else "搜索结果", fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.width(8.dp))
                    RevoBadge(visible.size.toString(), dense = true)
                    Spacer(Modifier.weight(1f))
                    if (!b.tab.privateMode && b.closed.isNotEmpty()) {
                        ChromeAction(Icons.Rounded.Restore, "恢复关闭的标签页", size = 44.dp, click = b::undoClose)
                    }
                    ChromeAction(Icons.Outlined.Layers, "标签管理", size = 44.dp) { b.panel = Panel.TabManager }
                }
            }
            when {
                visible.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    Text("没有匹配的标签页", color = c.subText)
                }
                finding || cramped -> TabGroup(b, visible, false, Modifier.weight(1f), mobile = true, filtering = true)
                else -> {
                    if (pinned.isNotEmpty()) {
                        TabGroup(b, pinned, false, if (other.isEmpty()) Modifier.weight(1f)
                            else Modifier.heightIn(max = pinnedHeight), mobile = true)
                    }
                    if (pinned.isNotEmpty() && other.isNotEmpty())
                        HorizontalDivider(Modifier.padding(6.dp), color = c.hairline)
                    if (other.isNotEmpty()) TabGroup(b, other, false, Modifier.weight(1f), mobile = true)
                }
            }
            if (cramped) return@Column
            HorizontalDivider(color = c.hairline)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                RevoButton({ b.newTab() }, Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新建标签页", maxLines = 1)
                }
                ChromeAction(Icons.Outlined.VisibilityOff, "新建隐私标签页", size = 46.dp) { b.newTab(privateMode = true) }
                ChromeAction(Icons.Rounded.MoreHoriz, "浏览工具", size = 46.dp) { b.panel = Panel.Tools }
            }
        }
    }
}
