package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class StartPageTest {
    private val space = Space("Home")
    private val home = Tab(space)

    private fun page(address: String, used: Long, privateMode: Boolean = false) =
        Tab(space, privateMode = privateMode).apply { url = address; lastUsed = used }

    @Test fun recentPagesExcludePrivateAndAccountTabs() {
        val current = page("https://example.org", 3)
        val secret = page("https://example.net", 4, true)
        val login = page("https://accounts.firefox.com/authorization?foo=bar", 5)
        val work = page("https://example.com", 6).apply { space = Space("Work") }
        val tabs = listOf(current, secret, login, work, home)
        assertEquals(listOf(current), recentPages(tabs, home))
        assertTrue(recentPages(tabs, secret).isEmpty())
        assertTrue(recentPages(tabs, current).isEmpty())
    }

    @Test fun showTwoMostRecentDistinctOpenUrls() {
        val older = page("https://one.example", 1)
        val latest = page("https://one.example/", 5)
        val next = page("https://two.example", 4)
        val last = page("https://three.example", 2)
        assertEquals(listOf(latest, next), recentPages(listOf(older, last, next, latest), home))
    }
}
