package com.rosenii.mafari

import com.rosenii.mafari.browser.TopBarLatch
import com.rosenii.mafari.browser.TopBarLatch.Event
import com.rosenii.mafari.browser.TopBarLatch.State
import org.junit.Assert.assertEquals
import org.junit.Test

class TopBarLatchTest {
    private fun run(vararg events: Event, from: State = State()) = events.fold(from, TopBarLatch::next)

    @Test
    fun newPageKeepsLatchOnlyWhenAsked() {
        val old = State(latched = true, checked = true)
        assertEquals(State(latched = true), run(Event.NewPage(true), from = old))
        assertEquals(State(), run(Event.NewPage(false), from = old))
    }

    @Test
    fun firstMissIsNotConclusive() {
        assertEquals(State(), run(Event.CheckRound(false, 0)))
        assertEquals(State(checked = true), run(Event.CheckRound(false, 0), Event.CheckRound(false, 1)))
        assertEquals(State(latched = true, checked = true), run(Event.CheckRound(true, 0)))
    }

    @Test
    fun linkProbe() {
        val latched = State(latched = true)
        assertEquals(State(cleared = true), run(Event.LinkProbeStarted, Event.LinkCleared(false), from = latched))
        assertEquals(State(latched = true, cleared = true), run(Event.LinkCleared(true), from = latched))
        assertEquals(State(), run(Event.LinkCleared(true)))
    }

    @Test
    fun goneReleasesLatch() {
        assertEquals(State(), run(Event.BarFound, Event.BarGone))
    }
}
