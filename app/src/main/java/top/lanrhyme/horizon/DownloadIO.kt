package top.lanrhyme.horizon

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// Strip path components, control characters and bidirectional overrides before suggesting a name to SAF.
internal fun downloadName(raw: String): String {
    val name = raw.substringAfterLast('/').substringAfterLast('\\')
        .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT || it in ":*?\"<>|" }
        .trim().trim('.').trim().ifBlank { "Horizon" }
    if (name.length <= 96) return name
    val extension = name.substringAfterLast('.', "").takeIf { it.length in 1..12 }?.let { ".$it" }.orEmpty()
    return name.take(96 - extension.length).trimEnd { it.isHighSurrogate() } + extension
}

internal fun downloadLength(headers: Map<String, String>): Long? {
    // Gecko may unpack compressed content before delivering it.
    if (headers["content-encoding"]?.equals("identity", true) == false ||
        headers.containsKey("transfer-encoding")) return null
    return headers["content-length"]?.toLongOrNull()?.takeIf { it >= 0 }
}

internal suspend fun copyDownload(
    source: InputStream,
    destination: OutputStream,
    expected: Long?,
    progress: (Long) -> Unit
): Long {
    val context = currentCoroutineContext()
    val buffer = ByteArray(64 * 1024)
    var bytes = 0L
    var lastUpdate = System.nanoTime()
    while (true) {
        context.ensureActive()
        val n = source.read(buffer)
        context.ensureActive()
        if (n < 0) break
        destination.write(buffer, 0, n)
        bytes += n
        val now = System.nanoTime()
        if (now - lastUpdate >= 200_000_000L) {
            progress(bytes)
            lastUpdate = now
        }
    }
    if (expected != null && bytes != expected) throw EOFException("Incomplete download")
    return bytes
}
