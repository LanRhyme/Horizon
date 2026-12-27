package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter

class BookmarkFileTest {
    @Test fun htmlRoundTripKeepsNestedFoldersTitlesAndQueryStrings() {
        val saved = listOf(
            FileBookmark(Link("A & B <文章>", "https://example.org/article?a=1&b=2"), listOf("工作 / 研究", "开发")),
            FileBookmark(Link("Home", "https://example.org/"))
        )
        val out = StringWriter()
        BookmarkFile.write(out, saved)
        assertFalse(out.toString().contains("<文章>"))
        assertEquals(saved, BookmarkFile.read(out.toString().byteInputStream()))
    }

    @Test fun onlyImportsUniqueWebLinksAndNeverFollowsRelativeLinks() {
        val html = """<DL><p>
            <DT><A HREF="https://news.example"> News &amp; Weather </A>
            <DT><A HREF="https://NEWS.example/">Other</A>
            <DT><A HREF="javascript:alert(1)">Invalid</A>
            <DT><A HREF="file:///local">Local</A>
            <DT><A HREF="/relative">Relative</A>
            <DT><A HREF="https://accounts.firefox.com/oauth/success/a?code=1">Login</A>
            </DL>"""
        assertEquals(listOf(FileBookmark(Link("News & Weather", "https://news.example"))),
            BookmarkFile.read(html.byteInputStream()))
    }

    @Test fun importsChromiumStyleFolderAttributesAndEntityEncodedNames() {
        val html = """<!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
            <DT><H3 ADD_DATE="1" PERSONAL_TOOLBAR_FOLDER="true">Work &amp; Study</H3>
            <DL><p>
            <DT><A HREF="https://example.com/a?q=1&amp;lang=zh" ICON="data:image/png;base64,AA">A &lt; B</A>
            </DL><p>
            <DT><A HREF="https://example.com/">Home</A>
            </DL>"""
        assertEquals(listOf(FileBookmark(Link("A < B", "https://example.com/a?q=1&lang=zh"), listOf("Work & Study")),
            FileBookmark(Link("Home", "https://example.com/"))), BookmarkFile.read(html.byteInputStream()))
    }

    @Test(expected = BookmarkFile.Limit::class)
    fun refusesExcessivelyNestedFolders() {
        val html = "<DT><H3>Folder</H3><DL><p>".repeat(17) +
            """<DT><A HREF="https://example.com/">Link</A>""" + "</DL>".repeat(17)
        BookmarkFile.read(html.byteInputStream())
    }

    @Test(expected = BookmarkFile.Limit::class)
    fun oversizedFileIsRefusedBeforeParsing() {
        BookmarkFile.read(ByteArray(5 * 1024 * 1024 + 1).inputStream())
    }
}
