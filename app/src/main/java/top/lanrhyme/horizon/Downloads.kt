package top.lanrhyme.horizon

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.URLUtil
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.core.net.toUri
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.WebResponse

private const val RECORD_LIMIT = 50
private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
// Serialize grants so that removing an entry while its URI is being retained releases it last.
private val grantDispatcher = Dispatchers.IO.limitedParallelism(1)

internal enum class DownloadState(val label: String) {
    Running("下载中"), Saved("已保存"), Failed("保存失败"), Cancelled("已取消"), Interrupted("下载中断")
}

internal class Download(
    val name: String,
    val mime: String,
    val total: Long? = null,
    val privateMode: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    state: DownloadState = DownloadState.Running,
    bytes: Long = 0,
    uri: Uri? = null,
) {
    val id = UUID.randomUUID().toString()
    var state by mutableStateOf(state)
    var bytes by mutableLongStateOf(bytes)
    var uri by mutableStateOf(uri)
    var displayName by mutableStateOf(name)
}

internal enum class FileFilter(val label: String) {
    All("全部"), Pdf("PDF"), Images("图片"), Unfinished("未完成");

    fun matches(file: Download, query: String): Boolean {
        // Never reveal a private download's real name or type through search results.
        if (file.privateMode) return this == All && "隐私下载".contains(query.trim())
        if (!file.displayName.contains(query.trim(), ignoreCase = true)) return false
        return when (this) {
            All -> true
            Pdf -> file.mime.equals("application/pdf", true) || file.displayName.endsWith(".pdf", true)
            Images -> file.mime.startsWith("image/", true)
            Unfinished -> file.state != DownloadState.Saved
        }
    }
}

internal class PendingDownload(val item: Download, val input: InputStream) {
    // Held by the ViewModel so a configuration change cannot launch a second picker.
    var launched = false
}

class Downloads(
    private val app: Application,
    private val scope: CoroutineScope,
    private val message: (String) -> Unit
) {
    private val prefs by lazy { app.getSharedPreferences("downloads", Context.MODE_PRIVATE) }
    private val resolver get() = app.contentResolver
    private class Transfer(val job: Job, val source: InputStream)
    private val running = mutableStateMapOf<Download, Transfer>()
    val activeCount get() = running.size
    private var exporting = false
    val busy get() = exporting || pending != null || activeCount > 0
    internal var pending by mutableStateOf<PendingDownload?>(null)
        private set

    // A Gecko response stream cannot be resumed after process death.
    private val records by lazy {
        prefs.rows("records").map { row ->
            val saved = DownloadState.entries.find { it.name == row.optString("state") }
            val state = saved?.takeUnless { it == DownloadState.Running } ?: DownloadState.Interrupted
            Download(downloadName(row.optString("name")), row.optString("mime", "*/*"),
                created = row.optLong("created"), state = state, bytes = row.optLong("bytes"),
                uri = row.optString("uri").toUri().takeIf { state == DownloadState.Saved && it.scheme == "content" })
        }.toMutableStateList().also {
            if (it.size > RECORD_LIMIT) {
                val excess = it.drop(RECORD_LIMIT)
                it.removeAll(excess.toSet())
                releaseUnused(excess, it)
            }
        }
    }
    internal val entries: List<Download> get() = records

    fun receive(response: WebResponse, page: Tab) {
        val stream = response.body ?: return
        val headers = response.headers.mapKeys { it.key.lowercase() }
        val mime = headers["content-type"]?.substringBefore(';')?.trim()
            ?.takeIf { '/' in it && it.none(Char::isWhitespace) } ?: "application/octet-stream"
        val sensitive = page.privateMode || AccountOrigin.trusted(page.url) || AccountOrigin.trusted(response.uri)
        val url = response.uri.substringBefore('?').substringBefore('#')
        val name = runCatching { URLUtil.guessFileName(url, headers["content-disposition"], mime) }.getOrNull()
        response.setReadTimeoutMillis(60_000L)
        offer(Download(downloadName(name.orEmpty()), mime, downloadLength(headers), sensitive), stream)
    }

    fun exportPdf(page: Tab) {
        val session = page.session ?: return
        if (exporting || pending != null) return message("请先完成上一个文件的保存")
        val sensitive = page.privateMode || AccountOrigin.trusted(page.url)
        val name = downloadName(page.link.title.take(80).replace('/', '_').replace('\\', '_')) + ".pdf"
        exporting = true
        session.saveAsPdf().accept({ stream ->
            exporting = false
            if (stream == null) message("无法生成 PDF")
            else if (!session.isOpen) runCatching { stream.close() }
            else offer(Download(name, "application/pdf", privateMode = sensitive), stream)
        }, { exporting = false; message("无法生成 PDF") })
    }

    private fun offer(item: Download, stream: InputStream) {
        if (!scope.isActive || pending != null) {
            runCatching { stream.close() }
            if (scope.isActive) message("请先选择上一个文件的保存位置")
            return
        }
        pending = PendingDownload(item, stream)
    }

    internal fun save(uri: Uri?) {
        val request = pending ?: return
        pending = null
        val item = request.item
        if (uri?.scheme != "content") {
            runCatching { request.input.close() }
            if (uri != null) message("无法写入此位置")
            return
        }
        records.add(0, item)
        if (!item.privateMode) persist()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    request.input.use { input ->
                        checkNotNull(resolver.openOutputStream(uri)).use { output ->
                            copyDownload(input, output, item.total) { item.bytes = it }
                        }
                    }
                }
                item.bytes = bytes
                item.state = DownloadState.Saved
                if (!item.privateMode) {
                    item.uri = uri
                    scope.launch(grantDispatcher) { runCatching { resolver.takePersistableUriPermission(uri, READ) } }
                    updateName(item, uri)
                }
                message("文件已保存")
            } catch (e: CancellationException) {
                item.state = DownloadState.Cancelled
                throw e
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                item.state = DownloadState.Failed
                message("保存失败，请检查网络和存储空间")
            } finally {
                running.remove(item)
                if (item.privateMode) records.remove(item) else persist()
            }
        }
        running[item] = Transfer(job, request.input)
        job.start()
        message("开始保存，可在下载中心查看进度")
    }

    private fun updateName(item: Download, uri: Uri) {
        scope.launch {
            val name = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                }.getOrNull()
            }
            if (item in records && !name.isNullOrBlank() && name != item.name) {
                item.displayName = downloadName(name)
                persist()
            }
        }
    }

    internal fun cancel(item: Download) {
        val transfer = running.remove(item) ?: return
        transfer.job.cancel()
        runCatching { transfer.source.close() }
        item.state = DownloadState.Cancelled
        if (item.privateMode) records.remove(item) else persist()
    }

    internal fun open(item: Download) {
        val uri = item.uri ?: return
        runCatching {
            app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, item.mime)
                .addFlags(READ or Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { message("文件不可用，或未找到可以打开它的应用") }
    }

    internal fun share(item: Download) {
        val uri = item.uri ?: return
        if (item.privateMode || item.state != DownloadState.Saved || uri.scheme != "content") return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = item.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newRawUri(item.displayName, uri)
            addFlags(READ)
        }
        runCatching {
            app.startActivity(Intent.createChooser(send, "分享文件").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { message("无法分享此文件") }
    }

    fun clear() {
        discard(records.filter { it.state != DownloadState.Running })
        persist()
    }

    internal fun remove(item: Download) {
        if (item.state != DownloadState.Running) {
            discard(listOf(item))
            persist()
        }
    }

    private fun discard(items: List<Download>) {
        if (items.isEmpty()) return
        records.removeAll(items.toSet())
        releaseUnused(items, records)
    }

    private fun releaseUnused(removed: List<Download>, kept: List<Download>) {
        val uris = removed.mapNotNull { it.uri }.toSet() - kept.mapNotNull { it.uri }.toSet()
        if (uris.isNotEmpty()) scope.launch(grantDispatcher) {
            uris.forEach { uri -> runCatching { resolver.releasePersistableUriPermission(uri, READ) } }
        }
    }

    private fun persist() {
        val excess = records.filter { !it.privateMode && it.state != DownloadState.Running }.drop(RECORD_LIMIT)
        discard(excess)
        val rows = JSONArray()
        records.filterNot { it.privateMode }.forEach {
            rows.put(JSONObject().put("name", it.displayName).put("mime", it.mime).put("created", it.created)
                .put("bytes", it.bytes).put("state", it.state.name).put("uri", it.uri?.toString()))
        }
        prefs.edit { putString("records", rows.toString()) }
    }

    fun dispose() {
        pending?.let { runCatching { it.input.close() } }
        pending = null
        running.keys.toList().forEach(::cancel)
    }
}
