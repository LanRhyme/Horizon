package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class AddressTest {
    @Test fun normalizesHostAndKeepsPath() {
        assertEquals("https://example.org/a?x=2#top", Engine.Bing.resolve(" example.org/a?x=2#top "))
        assertEquals("https://例子.中国", Engine.Google.resolve("例子.中国"))
    }

    @Test fun allowsLocalDevelopmentUrls() {
        assertEquals("http://localhost:8080/", Engine.Baidu.resolve("http://localhost:8080/"))
        assertEquals("https://127.0.0.1:8443", Engine.Bing.resolve("127.0.0.1:8443"))
        assertEquals("https://[::1]", Engine.Google.resolve("[::1]"))
    }

    @Test fun encodesSearchTerms() {
        assertEquals("https://duckduckgo.com/?q=C%2B%2B+%26+Kotlin", Engine.DuckDuckGo.resolve("C++ & Kotlin"))
        assertEquals("https://www.baidu.com/s?wd=%E5%B1%B1", Engine.Baidu.resolve("山"))
    }

    @Test fun rejectsInvalidAndNonWebAddresses() {
        listOf(" ", "https://", "file:///etc/hosts", "javascript:alert(1)", "intent://test", "https://a@b.org")
            .forEach { assertNull(it, Engine.Bing.resolve(it)) }
    }
}
