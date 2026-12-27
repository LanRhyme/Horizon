package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class ShortcutTest {
    private val favorite = Link("My Site", "https://example.org")
    private val bookmark = Link("Bookmark", "https://example.com")
    private val duplicate = Link("Other", "https://EXAMPLE.org/")

    @Test fun editingAcceptsWebAddressesWithoutTurningSearchTermsIntoUrls() {
        assertEquals("https://example.org/news", shortcutAddress("  example.org/news "))
        assertEquals("https://例子.中国", shortcutAddress("例子.中国"))
        assertEquals("http://localhost:8000", shortcutAddress("http://localhost:8000"))
        assertEquals("https://[::1]", shortcutAddress("[::1]"))
        listOf("", "coffee", "hello world", "mailto:me@example.com", "file:///tmp/document",
            "https://a:b@sample.org", "javascript:alert(1)", "localhost:notaport", "https://example.org:65536",
            "accounts.firefox.com/oauth/success/abc?code=test").forEach { assertNull(it, shortcutAddress(it)) }
    }

    @Test fun explicitSitesComeFirstAndSuggestionsNeverRepeatOrIncludeAccountRedirects() {
        val other = Link("login", "https://accounts.firefox.com/authorization?state=123")
        val tiles = shortcutSites(listOf(favorite), listOf(duplicate, other, bookmark), true, emptySet())
        assertEquals(8, tiles.size)
        assertEquals(listOf(favorite, bookmark, defaultSites.first()), tiles.take(3))
        assertFalse(duplicate in tiles)
        assertFalse(other in tiles)
    }

    @Test fun disablingFillAllowsEmptyHomeAndHidingAppliesToBothSuggestionSources() {
        assertTrue(shortcutSites(emptyList(), listOf(bookmark), false, emptySet()).isEmpty())
        assertEquals(listOf(favorite), shortcutSites(listOf(favorite), listOf(bookmark), false, emptySet()))
        val hidden = setOf(favorite.siteId(), defaultSites.first().siteId())
        val tiles = shortcutSites(emptyList(), listOf(duplicate, bookmark), true, hidden)
        assertFalse(duplicate in tiles)
        assertFalse(defaultSites.first() in tiles)
        assertEquals(bookmark, tiles.first())
        assertEquals(favorite, shortcutSites(listOf(favorite), emptyList(), true, hidden).first())
    }
}
