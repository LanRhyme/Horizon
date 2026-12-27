package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class ReadingListTest {
    private val news = Link("新闻", "https://example.org")
    private val docs = Link("Compose Guide", "https://developer.example.org/ui")
    private var stored = emptyList<ReadingItem>()
    private val list = ReadingList(emptyList()) { stored = it }

    @Test fun openingAnEntryKeepsOrderAndPersistsReadState() {
        assertTrue(list.add(news, false))
        assertTrue(list.add(docs, false))
        list.mark(list.items.first(), true)
        assertEquals(1, list.unread)
        assertEquals(listOf(ReadingItem(docs, true), ReadingItem(news)), stored)
        val restored = ReadingList(stored) { stored = it }
        restored.mark(restored.items.first(), false)
        assertEquals(2, restored.unread)
        assertEquals(restored.items, stored)
    }

    @Test fun filtersByReadStatusAndMatchesTitleOrUrl() {
        list.add(news, false)
        list.add(docs, false)
        list.mark(list.items.first(), true)
        assertEquals(listOf(ReadingItem(docs, true)), list.filtered(ReadingFilter.Read, "  GUIDE "))
        assertTrue(list.filtered(ReadingFilter.Unread, "developer").isEmpty())
        assertEquals(2, list.filtered(ReadingFilter.All, "EXAMPLE.ORG").size)
        assertEquals(listOf(ReadingItem(news)), list.filtered(ReadingFilter.Unread, "新闻"))
    }

    @Test fun refusesPrivatePagesCredentialsAndAccountRedirects() {
        assertFalse(list.add(news, true))
        val rejected = listOf("about:blank", "data:text/plain,test", "https://user@example.com/",
            "https://accounts.firefox.com/authorization?state=test",
            "https://accounts.firefox.com:443/oauth/success/abc?code=123", "http://", "https:///path")
        rejected.forEach { assertFalse(it, list.add(Link("test", it), false)) }
        assertTrue(stored.isEmpty())
        assertTrue(ReadingList(rejected.map { ReadingItem(Link("test", it)) }) {}.items.isEmpty())
    }

    @Test fun deduplicationKeepsDistinctPathsAndQueryValues() {
        assertTrue(list.add(news, false))
        assertFalse(list.add(Link("renamed", "https://EXAMPLE.org/"), false))
        listOf("/doc", "/doc/", "/doc#part", "/?next=abc/", "/?next=abc").forEach {
            assertTrue(it, list.add(Link("test", news.url + it), false))
        }
        assertEquals(news, list.find("HTTPS://EXAMPLE.ORG/")?.link)
        assertEquals(6, list.items.size)
    }

    @Test fun clearingReadItemsLeavesUnreadAndRemovingLastPersistsEmptyList() {
        list.add(news, false)
        list.add(docs, false)
        list.mark(list.items.last(), true)
        list.clearRead()
        assertEquals(listOf(ReadingItem(docs)), stored)
        list.remove(list.items.single())
        assertTrue(stored.isEmpty())
    }

    @Test fun hittingLimitNeverDropsEarlierPages() {
        val full = List(ReadingList.LIMIT) { ReadingItem(Link("page", "https://example.org/$it")) }
        val queue = ReadingList(full) { fail("unexpected write") }
        assertFalse(queue.add(news, false))
        assertEquals(full, queue.items)
    }
}
