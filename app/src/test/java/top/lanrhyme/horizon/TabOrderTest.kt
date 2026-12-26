package top.lanrhyme.horizon

import org.junit.Assert.assertEquals
import org.junit.Test

class TabOrderTest {
    @Test fun movesOnlyVisibleSlots() {
        val all = mutableListOf("pinned", "A", "other", "B", "C")
        all.moveWithin(listOf("A", "B", "C"), 0, 2)
        assertEquals(listOf("pinned", "B", "other", "C", "A"), all)
        all.moveWithin(listOf("B", "C", "A"), 2, 0)
        assertEquals(listOf("pinned", "A", "other", "B", "C"), all)
    }

    @Test fun staleGesturesNeverBringBackClosedTabs() {
        val all = mutableListOf("A", "C")
        all.moveWithin(listOf("A", "B", "C"), 0, 2)
        all.moveWithin(listOf("C", "A"), 0, 1)
        all.moveWithin(listOf("A", "C"), -1, 0)
        assertEquals(listOf("A", "C"), all)
    }
}
