package com.rosenii.mafari

import com.rosenii.mafari.browser.StatusCollapse.drag
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusCollapseTest {
    @Test
    fun dragMovesBlockBeforePageScrolls() {
        assertEquals(30f, drag(0f, 30f, 100f, 0, true), 0f)
        assertEquals(100f, drag(90f, 30f, 100f, 0, true), 0f)
        assertEquals(70f, drag(100f, -30f, 100f, 0, true), 0f)
    }

    @Test
    fun leavesGestureToPage() {
        assertEquals(100f, drag(100f, -30f, 100f, 5, true), 0f)
        assertEquals(0f, drag(0f, 30f, 100f, 0, false), 0f)
    }
}
