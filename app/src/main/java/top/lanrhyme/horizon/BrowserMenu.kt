package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import top.reverienook.revo.ui.*

@Composable
internal fun MenuHeading(b: Browser, modifier: Modifier) {
    val page = b.tab
    val c = RevoTheme.colors
    val web = page.url.isNotBlank()
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SiteMark(page.url, 40.dp, tile = true, privateMode = page.privateMode)
        Column(Modifier.weight(1f)) {
            Text(if (web) page.caption else "Horizon", fontSize = if (web) 16.sp else 20.sp, color = c.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            val detail = when {
                web -> page.url.toUri().host.orEmpty()
                page.privateMode -> "隐私浏览"
                else -> page.space.name
            }
            Text(detail, fontSize = 12.sp, lineHeight = 17.sp, color = c.subText,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (web) ChromeAction(Tabler.Copy, "复制网址", size = 44.dp) { b.copyLink(page.url); b.dismissPanel() }
    }
}

private class MenuAction(val title: String, val icon: ImageVector, val tint: Color, val run: () -> Unit)

@Composable
private fun MenuActions(b: Browser) {
    val c = RevoTheme.colors
    val page = b.tab
    val night = RevoTheme.current.dark
    val gold = if (night) Color(0xffffc16c) else Color(0xff996012)
    val violet = violetTint
    val green = greenTint
    val actions = buildList {
        if (page.url.isNotBlank()) {
            if (!page.url.isAccountFlow()) {
                val saved = b.library.bookmarks.links.any { it.url == page.url }
                add(MenuAction(if (saved) "已收藏" else "收藏", if (saved) Tabler.BookmarkFilled else Tabler.Bookmark, gold) {
                    b.library.bookmarks.update(page.link, saved)
                    b.panel = Panel.None
                })
            }
            add(MenuAction("查找", Tabler.Search, c.accent) { b.panel = Panel.Find })
        } else {
            add(MenuAction("书签", Tabler.Bookmark, gold) { b.panel = Panel.Bookmarks })
            add(MenuAction("历史", Tabler.History, c.accent) { b.panel = Panel.History })
        }
        add(MenuAction("扩展", Tabler.Puzzle, violet) { b.panel = Panel.Extensions })
        add(MenuAction("设置", Tabler.Settings, green) { b.panel = Panel.Settings })
    }
    val shape = RevoTheme.corners.smoothShape(15.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth.value < 246 * LocalDensity.current.fontScale) 2 else actions.size
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            actions.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { action ->
                        Column(Modifier.weight(1f).siteAction(shape, onClick = action.run)
                            .background(lerp(c.panel, action.tint, if (night) .115f else .068f))
                            .glassBorder(shape).padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(action.icon, null, Modifier.size(22.dp), tint = action.tint)
                            Text(action.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Tools(b: Browser, wide: Boolean) {
    val c = RevoTheme.colors
    val page = b.tab
    val web = page.url.isNotEmpty()
    val scroll = rememberScrollState()
    Box {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MenuActions(b)
            if (web) RevoSettingGroup("当前网页") {
                if (!page.privateMode && page.url.canSavePage()) item { ReadingAction(b, page.link) }
                if (page.readerAvailable || page.reading) item {
                    Tool(Tabler.Article, if (page.reading) "退出阅读模式" else "阅读模式") {
                        b.panel = Panel.None
                        b.reader.toggle()
                    }
                }
                item { Tool(Tabler.Shield, "网站信息与权限") { b.panel = Panel.Site } }
                item { RevoSettingSwitch("桌面版网站", page.desktop, { b.desktop(); b.panel = Panel.None },
                    icon = { Icon(Tabler.DeviceDesktop, null, tint = c.accent) }) }
                val cleaned = cleanLink(page.url)
                if (cleaned != null) item {
                    Tool(Tabler.Copy, "复制去除跟踪参数的网址") { b.copyLink(cleaned); b.dismissPanel() }
                }
                if (!page.error && !page.loading) item {
                    Tool(Tabler.FileTypePdf, "另存为 PDF") { b.panel = Panel.None; b.exportPdf() }
                }
            }
            RevoSettingGroup("标签页") {
                item { Tool(Tabler.Plus, "新建普通标签页") { b.newTab() } }
                item { Tool(Tabler.EyeOff, "新建隐私标签页") { b.newTab(privateMode = true) } }
                if (web) item { Tool(if (page.pinned) Tabler.PinFilled else Tabler.Pin,
                    if (page.pinned) "取消固定" else "固定标签页") { b.pin(page); b.panel = Panel.None } }
                if (wide && web) item {
                    Tool(Tabler.LayoutColumns, if (b.split == null) "并排浏览" else "退出分屏") {
                        if (b.split == null) b.panel = Panel.Split else { b.single(); b.panel = Panel.None }
                    }
                }
                if (!page.privateMode && b.closed.isNotEmpty()) item { Tool(Tabler.Restore, "恢复关闭的标签页") { b.undoClose() } }
                item { RevoSettingNavigation("标签管理", { b.panel = Panel.TabManager },
                    badge = b.tabs.size.toString(), icon = { Icon(Tabler.Stack2, null, tint = c.accent) }) }
            }
            RevoSettingGroup("资料与工具") {
                if (!page.privateMode) item {
                    RevoSettingNavigation("稍后读", { b.panel = Panel.Reading },
                        badge = b.readingList.unread.takeIf { it > 0 }?.toString(),
                        icon = { Icon(Tabler.Book, null, tint = c.accent) })
                }
                item { Tool(Tabler.Download, if (b.downloads.activeCount == 0) "下载" else "下载 · ${b.downloads.activeCount} 项进行中") { b.panel = Panel.Downloads } }
                if (wide) item { Tool(Tabler.Maximize, if (b.compact) "退出专注模式" else "专注模式") {
                    b.compact = !b.compact
                    b.panel = Panel.None
                } }
                item { Tool(Tabler.LayoutGrid, "管理常用网站") { b.panel = Panel.Essentials } }
                item { Tool(Tabler.Refresh, "Firefox 同步") { b.panel = Panel.Account } }
            }
        }
        RevoTopRightScrollIndicator(scroll, endPadding = 0.dp)
    }
}
