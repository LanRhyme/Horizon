package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class TabPolicyTest {
    private val home = Space("Home")
    private val work = Space("Work")
    private val current = page()
    private val partner = page()
    private val pair = current to partner

    private fun page(space: Space = home, hidden: Boolean = false) =
        Tab(space, privateMode = hidden).apply { url = "https://example.org/" }

    @Test fun bulkClosePreservesVisiblePinnedAndUnrelatedTabs() {
        val fixed = page().apply { pinned = true }
        val hidden = page(hidden = true)
        val other = page(work)
        val normal = page()
        val list = listOf(current, partner, fixed, hidden, other, normal)
        assertEquals(listOf(normal), list.filter { it.mayCloseAlongside(current, pair) })
        assertEquals(listOf(partner, normal), list.filter { it.mayCloseAlongside(current, null) })
        assertFalse(normal.mayCloseAlongside(hidden, null))
        assertTrue(page(hidden = true).mayCloseAlongside(hidden, null))
    }

    @Test fun sleepingExcludesForegroundAndSensitivePages() {
        assertFalse(current.maySleep(current, null))
        assertFalse(partner.maySleep(current, pair))
        assertFalse(page(hidden = true).maySleep(current, null))
        val tab = page(work)
        assertTrue(tab.maySleep(current, pair))
        tab.pinned = true
        assertFalse(tab.maySleep(current, pair))
        tab.pinned = false
        tab.reading = true
        assertFalse(tab.maySleep(current, pair))
        tab.reading = false
        tab.progress = 73
        assertFalse(tab.maySleep(current, pair))
        tab.progress = 100
        tab.url = "https://accounts.firefox.com/oauth/success/test?code=secret"
        assertFalse(tab.maySleep(current, pair))
        tab.url = ""
        assertFalse(tab.maySleep(current, pair))
    }

    @Test fun snapshotsRetainOnlyOrdinaryTabsAndAreImmutable() {
        val hidden = page(hidden = true)
        val oauth = page().apply { url = "https://accounts.firefox.com/authorization?token=x" }
        val spaces = mutableListOf(home, work)
        val tabs = listOf(current, hidden, oauth, partner)
        current.lastUsed = 30
        partner.lastUsed = 20
        val saved = workspaceState(tabs, spaces, hidden)
        assertEquals(current.id, saved.activeId)
        assertEquals(listOf(current.id, partner.id), saved.pages.map { it.id })
        assertEquals(saved, workspaceState(tabs, spaces, oauth))
        assertNull(workspaceState(listOf(oauth, hidden), spaces, hidden).activeId)
        current.title = "changed"
        current.space = work
        spaces.remove(home)
        assertEquals("", saved.pages.first().title)
        assertEquals(home.id, saved.pages.first().spaceId)
        assertEquals(listOf(home, work), saved.groups)
    }

    @Test fun switchingTabsDoesNotInvalidatePageMetadata() {
        val tabs = listOf(current, partner)
        val before = workspaceState(tabs, listOf(home), current)
        partner.lastUsed++
        val after = workspaceState(tabs, listOf(home), partner)
        assertEquals(before.pages, after.pages)
        assertNotEquals(before.activeId, after.activeId)
        partner.pinned = true
        assertNotEquals(after.pages, workspaceState(tabs, listOf(home), partner).pages)
    }
}
