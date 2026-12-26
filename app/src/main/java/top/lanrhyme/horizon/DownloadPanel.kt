package top.lanrhyme.horizon

import android.app.Activity
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.reverienook.revo.ui.*

@Composable
fun DownloadPicker(downloads: Downloads) {
    val save = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        downloads.save(if (it.resultCode == Activity.RESULT_OK) it.data?.data else null)
    }
    val request = downloads.pending
    LaunchedEffect(request) {
        if (request != null && !request.launched) {
            request.launched = true
            val create = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(request.item.mime).putExtra(Intent.EXTRA_TITLE, request.item.name)
            runCatching { save.launch(create) }.onFailure { downloads.save(null) }
        }
    }
}

@Composable
fun DownloadsPanel(b: Browser) {
    val manager = b.downloads
    val items = manager.entries
    var confirm by remember { mutableStateOf(false) }
    if (items.isEmpty()) {
        RevoEmptyState("还没有下载", Modifier.fillMaxWidth().padding(vertical = 28.dp),
            description = "网页下载和导出的 PDF 会显示在这里。隐私下载结束后不保留记录。",
            icon = { Icon(Icons.Rounded.Download, null) })
        return
    }
    val finished = items.filter { it.state != DownloadState.Running }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (manager.activeCount > 0) {
            item { Section("进行中 · ${manager.activeCount}") }
            items(items.filter { it.state == DownloadState.Running }, key = { it.id }) { task ->
                DownloadRow(manager, task)
            }
        }
        if (finished.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Section("最近下载 · ${finished.size}")
                    Action(Icons.Rounded.DeleteSweep, "清空下载记录") { confirm = true }
                }
            }
            items(finished, key = { it.id }) { task -> DownloadRow(manager, task) }
        }
    }
    if (confirm) RevoConfirmDialog("清空下载记录？", "将清空已结束的下载记录，设备里的文件会保留。",
        "清空", "取消", { manager.clear(); confirm = false }, { confirm = false }, isDestructive = true)
}

@Composable
private fun DownloadRow(manager: Downloads, task: Download) {
    val context = LocalContext.current
    val c = RevoTheme.colors
    val busy = task.state == DownloadState.Running
    val saved = task.uri != null
    val icon = when {
        busy -> Icons.Rounded.Download
        !saved -> Icons.Rounded.ErrorOutline
        task.mime == "application/pdf" -> Icons.Rounded.PictureAsPdf
        task.mime.startsWith("image/") -> Icons.Rounded.Image
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
    val fraction = task.total?.takeIf { it > 0 }?.let { (task.bytes.toFloat() / it).coerceIn(0f, 1f) }
    val size = Formatter.formatShortFileSize(context, task.bytes)
    val detail = when {
        busy && fraction != null -> "$size / ${Formatter.formatShortFileSize(context, task.total)} · ${(fraction * 100).toInt()}%"
        busy -> "下载中 · $size"
        saved -> "$size · " + DateUtils.formatDateTime(context, task.created, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
        else -> "${task.state.label} · 文件可能不完整"
    }
    Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape).background(c.panel)
        .revoHover().clickable(enabled = saved, onClickLabel = "打开文件") { manager.open(task) }
        .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (busy || saved) c.accent else c.subText)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (task.privateMode) "隐私下载" else task.displayName, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = c.text, fontSize = 15.sp)
            Text(detail, color = c.subText, fontSize = 12.sp)
            if (busy) RevoLinearProgressIndicator(fraction, Modifier.height(6.dp))
        }
        if (busy) Action(Icons.Rounded.Close, "取消下载") { manager.cancel(task) }
        else {
            if (saved) Action(Icons.AutoMirrored.Rounded.OpenInNew, "打开文件") { manager.open(task) }
            Action(Icons.Rounded.DeleteOutline, "移除记录") { manager.remove(task) }
        }
    }
}
