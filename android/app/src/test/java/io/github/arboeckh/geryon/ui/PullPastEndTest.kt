package io.github.arboeckh.geryon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullPastEndTest {
    @Test
    fun theFingerTravelsTwiceThePull() {
        val pull = PullPastEnd(reach = 100f)
        assertEquals(-120f, pull.drag(-120f))
        assertEquals(60f, pull.pulled)
        assertFalse(pull.release())
        pull.drag(-80f)
        assertTrue(pull.release())
    }

    @Test
    fun itStopsALittlePastItsReach() {
        val pull = PullPastEnd(reach = 100f)
        pull.drag(-1_000f)
        assertEquals(120f, pull.pulled, 0.01f)
        assertEquals(1f, pull.progress)
    }

    @Test
    fun goingBackDownGivesUpThePullFirst() {
        val pull = PullPastEnd(reach = 100f)
        pull.drag(-100f)
        assertEquals(40f, pull.drag(40f))
        assertEquals(30f, pull.pulled)
        // Only what is left of the pull is taken; the rest scrolls the apps.
        assertEquals(60f, pull.drag(500f))
        assertEquals(0f, pull.pulled)
        assertEquals(0f, pull.drag(10f))
    }
}
