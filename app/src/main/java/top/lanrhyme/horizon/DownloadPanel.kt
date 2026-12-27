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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
            icon = { Icon(Tabler.Download, null) })
        return
    }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(FileFilter.All) }
    val matches = items.filter { filter.matches(it, query) }
    val (running, finished) = matches.partition { it.state == DownloadState.Running }
    val motion = RevoTheme.motion
    val canClear = items.any { it.state != DownloadState.Running }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RevoSearchBar(query, { query = it }, "搜索文件名", "清空", Modifier.weight(1f))
        ChromeAction(Tabler.TrashX, "清空下载记录", enabled = canClear, size = 46.dp) { confirm = true }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FileFilter.entries.forEach { type ->
            RevoTextButton({ filter = type }, primary = type == filter) { Text(type.label) }
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        if (matches.isEmpty()) item {
            RevoEmptyState("没有匹配的下载", Modifier.fillMaxWidth().padding(vertical = 18.dp),
                description = "换个文件名或切换分类试试", icon = { Icon(Tabler.Search, null) })
        }
        if (running.isNotEmpty()) {
            item { Section("进行中 · ${running.size}") }
            items(running, key = { it.id }) { task ->
                Box(Modifier.libraryMotion(this, motion)) { DownloadRow(manager, task) }
            }
        }
        if (finished.isNotEmpty()) {
            item { Section("最近下载 · ${finished.size}") }
            items(finished, key = { it.id }) { task ->
                Box(Modifier.libraryMotion(this, motion)) { DownloadRow(manager, task) }
            }
        }
    }
    if (confirm) RevoConfirmDialog("清空下载记录？", "将移除所有分类中已结束的记录，包括筛选范围外的项目。保留文件和正在下载的任务。",
        "清空", "取消", { manager.clear(); confirm = false }, { confirm = false }, isDestructive = true)
}

@Composable
private fun DownloadRow(manager: Downloads, task: Download) {
    val context = LocalContext.current
    val c = RevoTheme.colors
    val busy = task.state == DownloadState.Running
    val saved = task.uri != null
    val icon = when {
        busy -> Tabler.Download
        !saved -> Tabler.AlertCircle
        FileFilter.Pdf.matches(task, "") -> Tabler.FileTypePdf
        FileFilter.Images.matches(task, "") -> Tabler.Photo
        else -> Tabler.File
    }
    val night = RevoTheme.current.dark
    val tint = when (icon) {
        Tabler.Photo -> greenTint
        Tabler.FileTypePdf -> if (night) Color(0xffffa799) else Color(0xffbd4034)
        Tabler.AlertCircle -> c.warning
        else -> c.accent
    }
    val fraction = task.total?.takeIf { it > 0 }?.let { (task.bytes.toFloat() / it).coerceIn(0f, 1f) }
    val size = Formatter.formatShortFileSize(context, task.bytes)
    val detail = when {
        busy && fraction != null -> "$size / ${Formatter.formatShortFileSize(context, task.total)} · ${(fraction * 100).toInt()}%"
        busy -> "下载中 · $size"
        saved -> {
            val date = if (DateUtils.isToday(task.created)) {
                "今天 " + DateUtils.formatDateTime(context, task.created, DateUtils.FORMAT_SHOW_TIME)
            } else DateUtils.formatDateTime(context, task.created, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE)
            "$size · $date"
        }
        else -> "${task.state.label} · 文件可能不完整"
    }
    Row(Modifier.fillMaxWidth().clip(RevoTheme.current.smoothCardShape).background(c.panel)
        .revoHover().clickable(enabled = saved, onClickLabel = "打开文件") { manager.open(task) }
        .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(lerp(c.panel, tint, .12f), RevoTheme.corners.smoothShape(12.dp)),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp), tint = tint)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (task.privateMode) "隐私下载" else task.displayName, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = c.subText, fontSize = 12.sp, lineHeight = 17.sp)
            if (busy) RevoLinearProgressIndicator(fraction, Modifier.height(6.dp))
        }
        if (busy) Action(Tabler.X, "取消下载") { manager.cancel(task) }
        else {
            if (saved) ChromeAction(Tabler.Share2, "分享文件", size = 44.dp) { manager.share(task) }
            Action(Tabler.Trash, "移除记录") { manager.remove(task) }
        }
    }
}
