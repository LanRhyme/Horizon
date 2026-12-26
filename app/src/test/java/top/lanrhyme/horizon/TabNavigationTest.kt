package top.lanrhyme.horizon

import org.junit.Assert.*
import org.junit.Test

class TabNavigationTest {
    @Test fun swipesRespectOrderingAndPrivacy() {
        val personal = Space("Personal")
        val pinned = Tab(personal).apply { pinned = true }
        val hidden = Tab(personal, privateMode = true)
        val other = Tab(Space("Work"))
        val regular = Tab(personal)
        val secondPrivate = Tab(personal, privateMode = true)
        val tabs = listOf(pinned, hidden, other, regular, secondPrivate)
        assertSame(regular, adjacentTab(tabs, pinned, 1))
        assertSame(pinned, adjacentTab(tabs, regular, -1))
        assertSame(secondPrivate, adjacentTab(tabs, hidden, 1))
        assertNull(adjacentTab(tabs, regular, 1))
        assertNull(adjacentTab(tabs, pinned, -1))
        assertNull(adjacentTab(tabs, Tab(personal), 1))
        assertNull(adjacentTab(tabs, hidden, 0))
    }

    @Test fun shortDragsDoNotSwitchTabs() {
        assertEquals(0, swipeStep(-51f, 52f))
        assertEquals(0, swipeStep(0f, 52f))
        assertEquals(1, swipeStep(-52f, 52f))
        assertEquals(-1, swipeStep(80f, 52f))
    }

    @Test fun landscapePhonesKeepPhoneControls() {
        assertFalse(useSidebar(873f, 393f))
        assertFalse(useSidebar(699f, 915f))
        assertTrue(useSidebar(700f, 500f))
        assertTrue(useSidebar(914f, 1293f))
    }

    @Test fun addressMovesIntoTheSidebarOnlyOnLandscapeTablets() {
        assertTrue(useSidebarAddress(1292f, 914f))
        assertTrue(useSidebarAddress(700f, 500f))
        assertFalse(useSidebarAddress(914f, 1292f))
        assertFalse(useSidebarAddress(800f, 800f))
        assertFalse(useSidebarAddress(873f, 393f))
        assertFalse(useSidebarAddress(699f, 560f))
    }

    @Test fun verticalPageSwipesExposeThePageAndRestoreControls() {
        assertEquals(true, hidePhoneControls(4f, -36f, 36f))
        assertEquals(false, hidePhoneControls(-4f, 36f, 36f))
        assertNull(hidePhoneControls(0f, -35f, 36f))
        assertNull(hidePhoneControls(74f, 40f, 36f))
        assertNull(hidePhoneControls(-40f, -40f, 36f))
    }

    @Test fun endingLoadReleasesFirstPaintMask() {
        val tab = Tab(Space("Personal"))
        tab.awaitingPaint = true
        tab.progress = 40
        assertTrue(tab.loading)
        tab.endLoad()
        assertFalse(tab.awaitingPaint)
        assertFalse(tab.loading)
        assertEquals(100, tab.progress)
    }

    @Test fun progressDoesNotReverseOrRestartAfterStop() {
        val tab = Tab(Space("Personal"))
        tab.progress = 0
        tab.updateProgress(55)
        tab.updateProgress(15)
        assertEquals(55, tab.progress)
        tab.updateProgress(100)
        assertTrue(tab.loading)
        tab.endLoad()
        tab.updateProgress(45)
        assertFalse(tab.loading)
        assertEquals(100, tab.progress)
    }
}
