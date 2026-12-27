package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class BrowsingActionsTest {
    private val space = Space("Home")
    private val other = Space("Work")
    private val url = "https://example.org/"
    private fun page(used: Long, privateMode: Boolean = false) = Tab(space, privateMode = privateMode).apply {
        url = this@BrowsingActionsTest.url
        lastUsed = used
    }

    @Test fun cleanupPrefersCurrentPinnedAndSplitAndOnlyUsesTheCurrentSpaceAndMode() {
        val current = page(1)
        val pinned = page(2).apply { pinned = true }
        val partner = page(3)
        val privatePage = page(4, true)
        val unrelated = page(5).apply { space = other }
        val copy = page(6)
        val pages = listOf(current, pinned, partner, privatePage, unrelated, copy)
        assertEquals(listOf(copy), duplicateTabs(pages, current, current to partner))
        assertTrue(duplicateTabs(pages, privatePage, null).isEmpty())
    }

    @Test fun cleanupSkipsLoadingReaderDesktopAndDifferentFragments() {
        val current = page(5).apply { url = "" }
        val old = page(1)
        val recent = page(4)
        val loading = page(2).apply { progress = 50 }
        val article = page(8).apply { reading = true }
        val desktop = page(9).apply { desktop = true }
        val anchor = page(3).apply { url += "#chapter2" }
        val pages = listOf(old, current, loading, article, recent, desktop, anchor)
        assertEquals(listOf(old), duplicateTabs(pages, current, null))
        assertTrue(duplicateTabs(pages - recent, current, null).isEmpty())
    }

    @Test fun cleanCopyPreservesEscapingFragmentAndFunctionalQueryItems() {
        val original = "https://example.org/watch?UTM_Source=x&v=abc%26d&list=a+b&fbclid=1#t=13"
        assertEquals("https://example.org/watch?v=abc%26d&list=a+b#t=13", cleanLink(original))
        assertEquals("https://example.org/#ref", cleanLink("https://example.org/?gclid=1#ref"))
        assertNull(cleanLink("https://example.org/?utm_medium=article&X-Amz-Signature=abc"))
        assertNull(cleanLink("https://example.org/?source=normal#utm_source=ok"))
        assertNull(cleanLink("https://accounts.firefox.com/authorization?utm_medium=a"))
    }

    @Test fun suggestionsArePrivateAwareAndPrioritizeSavedLinksOverHistory() {
        val home = Link("Home", url)
        val saved = Link("Saved", url + "guide")
        val news = Link("News", url + "news")
        val history = listOf(home, saved, news)
        val later = listOf(ReadingItem(saved))
        val open = setOf(url.pageKey())
        assertEquals(listOf(Suggestion(saved, SuggestionSource.Reading), Suggestion(news, SuggestionSource.History)),
            localSuggestions("example", open, false, emptyList(), later, history))
        assertEquals(listOf(Suggestion(saved, SuggestionSource.Bookmark)),
            localSuggestions("example", open, true, listOf(saved), later, history))
        assertTrue(localSuggestions("", open, false, emptyList(), later, emptyList()).isEmpty())
        assertTrue(localSuggestions("example", open, false, emptyList(), emptyList(),
            listOf(home, home.copy(url = "https://EXAMPLE.org"))).isEmpty())
    }
}
