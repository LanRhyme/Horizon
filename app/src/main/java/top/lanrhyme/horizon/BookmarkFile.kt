package top.lanrhyme.horizon

import org.jsoup.Jsoup
import org.jsoup.nodes.Entities
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.Writer

internal data class FileBookmark(val link: Link, val folders: List<String> = emptyList())

// Netscape bookmark HTML as used by Firefox and Chromium. Parse a bounded local
// file without a base URL. No referenced resources or relative links are fetched.
internal object BookmarkFile {
    class Limit(val reason: String) : IllegalArgumentException(reason)

    private const val MAX_BYTES = 5 * 1024 * 1024
    private const val MAX_ITEMS = 5000
    private const val MAX_DEPTH = 16

    fun read(input: InputStream): List<FileBookmark> {
        val data = ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (data.size() + count > MAX_BYTES) throw Limit("书签文件不能超过 5 MiB")
            data.write(buffer, 0, count)
        }
        val doc = Jsoup.parse(data.toByteArray().inputStream(), null, "")
        val seen = hashSetOf<String>()
        val result = mutableListOf<FileBookmark>()
        for (anchor in doc.select("a[href]")) {
            val url = anchor.attr("href").trim()
            if (!url.canSavePage() || !seen.add(url.pageKey())) continue
            if (result.size >= MAX_ITEMS) throw Limit("每次最多导入 5000 条书签")
            val folders = mutableListOf<String>()
            var node = anchor.parent()
            while (node != null) {
                if (node.normalName() == "dl") {
                    val heading = node.previousElementSibling()
                    if (heading?.normalName() == "h3") {
                        val name = heading.text().trim().take(120)
                        if (name.isNotEmpty()) folders.add(name)
                        if (folders.size > MAX_DEPTH) throw Limit("书签文件夹层级超过 16 层")
                    }
                }
                node = node.parent()
            }
            result.add(FileBookmark(Link(anchor.text().take(512).ifBlank { url }, url), folders.reversed()))
        }
        return result
    }

    fun write(out: Writer, entries: List<FileBookmark>) {
        out.write("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        out.write("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        out.write("<TITLE>Horizon 书签</TITLE>\n<H1>Horizon 书签</H1>\n<DL><p>\n")
        fun escape(text: String) = Entities.escape(text).replace("\"", "&quot;")
        fun folder(items: List<FileBookmark>, depth: Int) {
            for ((name, group) in items.groupBy { it.folders.getOrNull(depth) }) {
                if (name == null) {
                    group.forEach { (link) ->
                        out.write("<DT><A HREF=\"${escape(link.url)}\">${escape(link.title)}</A>\n")
                    }
                } else {
                    out.write("<DT><H3>${escape(name)}</H3>\n<DL><p>\n")
                    folder(group, depth + 1)
                    out.write("</DL><p>\n")
                }
            }
        }
        folder(entries.filter { it.link.url.canSavePage() }, 0)
        out.write("</DL><p>\n")
    }
}
