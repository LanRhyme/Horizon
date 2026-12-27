package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class BookmarkPageTest {
    private val first = Link("B article", "https://www.alpha.org/path?key=1", "a")
    private val second = Link("A guide", "https://bravo.org/", "b")
    private val third = Link("B article", first.url, "c")
    private val saved = listOf(first, second, third)
    private val folders = mapOf("a" to "work", "b" to "work", "c" to "home")

    @Test fun folderAndQueryUseBookmarkIdentityEvenForTheSameUrl() {
        assertEquals(listOf(third), bookmarkResults(saved, folders, "home", "  ALPHA ", BookmarkSort.Recent))
        assertEquals(listOf(first), bookmarkResults(saved, folders, "work", "article", BookmarkSort.Recent))
        assertEquals(listOf(first, third), bookmarkResults(saved, folders, null, "key=1", BookmarkSort.Recent))
    }

    @Test fun changingOrderLeavesStorageOrderAlone() {
        assertEquals(listOf(second, first, third), bookmarkResults(saved, folders, null, "", BookmarkSort.Title))
        assertEquals(listOf(first, third, second), bookmarkResults(saved, folders, null, "", BookmarkSort.Domain))
        assertEquals(listOf(third, second, first), bookmarkResults(saved, folders, null, "", BookmarkSort.Oldest))
        assertEquals(listOf(first, second, third), saved)
    }

    @Test fun narrowScreensAndLargeFontsKeepCardsReadable() {
        assertEquals(1, bookmarkColumns(false, 560f, 1f))
        assertEquals(3, bookmarkColumns(true, 560f, 1f))
        assertEquals(2, bookmarkColumns(true, 284f, 1f))
        assertEquals(1, bookmarkColumns(true, 284f, 1.45f))
        assertEquals(1, bookmarkColumns(true, 212f, 1f))
    }

    @Test fun requestedHomeColumnsRespectAvailableTouchSpace() {
        assertEquals(5, shortcutColumns(364f, 1f, 3))
        assertEquals(3, shortcutColumns(364f, 1f, 1))
        assertEquals(4, shortcutColumns(296f, 1f, 3))
        assertEquals(3, shortcutColumns(296f, 1.6f, 3))
    }
}
