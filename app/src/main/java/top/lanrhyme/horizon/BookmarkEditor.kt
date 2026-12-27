package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

@Composable
internal fun CreateFolder(library: Library, dismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    RevoDialogSurface(dismiss, maxWidth = 400.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("新建文件夹", color = RevoTheme.colors.text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            RevoTextInput(name, { name = it.take(120) }, "文件夹名称")
            Text("保存在移动书签中", fontSize = 13.sp, color = RevoTheme.colors.subText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RevoButton(dismiss, Modifier.weight(1f), primary = false) { Text("取消") }
                RevoButton({ library.folder(name); dismiss() }, Modifier.weight(1f),
                    enabled = name.isNotBlank()) { Text("创建") }
            }
        }
    }
}

@Composable
fun EditBookmark(link: Link, library: Library, dismiss: () -> Unit) {
    val guid = link.guid ?: return
    val c = RevoTheme.colors
    var title by remember { mutableStateOf(link.title) }
    var url by remember { mutableStateOf(link.url) }
    var parent by remember { mutableStateOf(library.parents[guid]) }
    var choosing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val address = remember(url) { shortcutAddress(url) }
    RevoDialogSurface({ if (choosing) choosing = false else dismiss() }, maxWidth = 430.dp) {
        if (choosing) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChromeAction(Tabler.ChevronLeft, "返回编辑") { choosing = false }
                    Text("选择文件夹", color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                RevoSearchBar(query, { query = it }, "搜索文件夹", "清空", Modifier.fillMaxWidth())
                val matches = library.folders.filterValues { it.contains(query.trim(), ignoreCase = true) }
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    if (matches.isEmpty()) item { Section("没有匹配的文件夹") }
                    items(matches.entries.toList(), key = { it.key }) { (id, name) ->
                        Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape)
                            .clickable { parent = id; choosing = false }.heightIn(min = 50.dp)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Tabler.FolderSymlink, null, Modifier.size(20.dp), tint = c.accent)
                            Text(name, Modifier.weight(1f), color = c.text, fontSize = 14.sp)
                            if (parent == id) Icon(Tabler.Check, "已选择", tint = c.accent)
                        }
                    }
                }
            }
        } else Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SiteMark(address.orEmpty(), 38.dp, tile = true)
                Text("编辑书签", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            }
            RevoTextInput(title, { title = it }, "标题")
            RevoTextInput(url, { url = it }, "网址")
            if (address == null) Text("请输入可保存的网页地址", fontSize = 13.sp, color = c.error)
            Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape)
                .background(c.bg).clickable { choosing = true }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Tabler.FolderSymlink, null, tint = c.accent)
                Column(Modifier.weight(1f)) {
                    Text("文件夹", fontSize = 12.sp, color = c.subText)
                    Text(library.folders[parent] ?: "选择文件夹", fontSize = 14.sp, color = c.text, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
                Icon(Tabler.ChevronRight, "移动", Modifier.size(16.dp), tint = c.icon)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RevoButton(dismiss, Modifier.weight(1f), primary = false) { Text("取消") }
                RevoButton({
                    library.edit(guid, title, address ?: return@RevoButton, parent)
                    dismiss()
                }, Modifier.weight(1f), enabled = title.isNotBlank() && address != null) { Text("保存") }
            }
        }
    }
}
