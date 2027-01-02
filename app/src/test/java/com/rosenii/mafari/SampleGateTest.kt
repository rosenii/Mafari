package com.rosenii.mafari

import com.rosenii.mafari.ui.SampleGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SampleGateTest {
    @Test
    fun mergesRequestsWhileInFlight() {
        val gate = SampleGate()
        var retries = 0
        gate.acquire {}!!
        assertNull(gate.acquire { retries++ })
        assertNull(gate.acquire { retries++ })
        gate.release()
        assertEquals(1, retries)
    }

    @Test
    fun invalidateDropsResultAndPending() {
        val gate = SampleGate()
        var retries = 0
        val token = gate.acquire {}!!
        gate.acquire { retries++ }
        gate.invalidate()
        assertFalse(gate.isCurrent(token))
        gate.release()
        assertEquals(0, retries)
    }
}
