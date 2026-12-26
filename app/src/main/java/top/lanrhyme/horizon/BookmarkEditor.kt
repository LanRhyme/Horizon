package top.lanrhyme.horizon

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.reverienook.revo.ui.*

@Composable
fun FolderChips(library: Library, selected: String?, includeAll: Boolean, choose: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (includeAll) RevoTextButton({ choose(null) }, primary = selected == null) { Text("全部") }
        library.folders.forEach { (guid, name) ->
            RevoTextButton({ choose(guid) }, primary = selected == guid) { Text(name) }
        }
    }
}

@Composable
fun EditBookmark(link: Link, library: Library, dismiss: () -> Unit) {
    val guid = link.guid ?: return
    var title by remember { mutableStateOf(link.title) }
    var url by remember { mutableStateOf(link.url) }
    var parent by remember { mutableStateOf(library.parents[guid]) }
    RevoDialogSurface(dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("编辑书签", color = RevoTheme.colors.text, fontWeight = FontWeight.Bold)
            RevoTextInput(title, { title = it }, "标题")
            RevoTextInput(url, { url = it }, "网址")
            Section("文件夹")
            FolderChips(library, parent, false) { parent = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RevoButton(dismiss, Modifier.weight(1f), primary = false) { Text("取消") }
                RevoButton({
                    library.edit(guid, title, url.trim(), parent)
                    dismiss()
                }, Modifier.weight(1f), enabled = title.isNotBlank() && url.trim().webUrl().isNotBlank() &&
                    Engine.Bing.resolve(url) != null) { Text("保存") }
            }
        }
    }
}
