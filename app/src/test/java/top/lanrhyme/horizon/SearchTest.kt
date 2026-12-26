package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    @Test fun supportsQueryAndPathTemplates() {
        assertEquals("https://example.org/search?q=C%2B%2B+%26+%E5%B1%B1&lang=zh",
            Engine.Custom.resolve("C++ & 山", "https://example.org/search?q=%s&lang=zh"))
        assertEquals("https://example.org/find/one%2Ftwo",
            Engine.Custom.resolve("one/two", "https://example.org/find/%s"))
        assertEquals("https://example.org", Engine.Custom.resolve("example.org", "https://search.example/?q=%s"))
    }

    @Test fun rejectsMalformedOrUnsafeTemplates() {
        listOf("", "https://localhost/", "http://localhost/?q=%s", "https://%s.example.org/",
            "https://u:p@search.org/%s", "https://example.org?q=%s&q=%s", "https://example.org/#%s",
            "javascript:search(%s)", "https://foo:65536/%s", "https://foo/bar%").forEach {
            assertFalse(it, validSearchTemplate(it))
            assertNull(Engine.Custom.resolve("a search", it))
        }
    }
}
