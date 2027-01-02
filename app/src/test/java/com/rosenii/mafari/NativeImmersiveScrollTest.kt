package com.rosenii.mafari

import com.rosenii.mafari.browser.NativeImmersiveScroll
import com.rosenii.mafari.browser.PageThemeColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NativeImmersiveScrollTest {
    private var now = 1000L
    private val scroll = NativeImmersiveScroll { now }

    @Test
    fun collapsesOnScrollDownAndRestores() {
        assertEquals(false, scroll.onScroll(60, false))
        assertEquals(true, scroll.onScroll(200, false))
        now += 400
        assertEquals(true, scroll.onScroll(150, true))
        assertEquals(false, scroll.onScroll(60, true))
    }

    @Test
    fun ignoresScrollWhileSettlingThenRestoresAtTop() {
        scroll.onScroll(200, false)
        assertEquals(true, scroll.onScroll(0, true))
        now += 400
        assertEquals(false, scroll.onScroll(0, true))
    }

    @Test
    fun parsesThemeColor() {
        assertEquals(0xFF0A141E.toInt(), PageThemeColor.parse("\"rgb(10, 20, 30)\""))
        assertNull(PageThemeColor.parse("\"\""))
    }
}
