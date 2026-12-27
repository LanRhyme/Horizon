package top.lanrhyme.horizon

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import top.reverienook.revo.ui.*

@Composable
internal fun BookmarkMenu(b: Browser, folder: () -> Unit) {
    val library = b.library
    var menu by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) library.prepareImport(uri)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        if (uri != null) library.exportBookmarks(uri)
    }
    Box {
        if (library.transferring) RevoLoadingDots(animate = b.look.motion)
        else ChromeAction(Tabler.Dots, "书签管理", size = 46.dp) { menu = true }
        RevoDropdownMenu(menu, { menu = false }) {
            if (!b.tab.privateMode && b.tab.url.canSavePage() && library.bookmarks.links.none { it.url == b.tab.url }) {
                RevoDropdownMenuItem("收藏当前网页", {
                    menu = false
                    library.bookmarks.update(b.tab.link)
                }, leadingIcon = { Icon(Tabler.Bookmark, null) })
            }
            RevoDropdownMenuItem("新建文件夹", { menu = false; folder() },
                leadingIcon = { Icon(Tabler.FolderPlus, null) })
            RevoDropdownMenuItem("导入 HTML 书签", {
                menu = false
                runCatching { pick.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain")) }
                    .onFailure { b.message("无法打开文件选择器") }
            }, leadingIcon = { Icon(Tabler.FolderSymlink, null) })
            if (library.bookmarks.links.isNotEmpty()) RevoDropdownMenuItem("导出全部书签", {
                menu = false
                runCatching { save.launch("Horizon-bookmarks.html") }
                    .onFailure { b.message("无法打开文件选择器") }
            }, leadingIcon = { Icon(Tabler.Download, null) })
        }
    }
    library.pendingBookmarks?.let { entries ->
        RevoConfirmDialog("导入 ${entries.size} 条书签？",
            "将添加到移动书签，保留文件夹并跳过重复网址。如果开启了书签同步，新书签也会同步到其他设备。",
            "导入", "取消", library::importBookmarks, library::cancelImport)
    }
}
