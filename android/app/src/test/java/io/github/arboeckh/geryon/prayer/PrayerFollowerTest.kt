package io.github.arboeckh.geryon.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerFollowerTest {
    private val all = "lord jesus christ son of god have mercy on me a sinner"

    @Test
    fun wholePrayerInOneBreath() {
        val f = PrayerFollower()
        assertEquals(12, f.onFinal(all))
        assertTrue(f.complete)
    }

    @Test
    fun followsAGrowingPartial() {
        val f = PrayerFollower()
        assertEquals(1, f.onPartial("lord"))
        assertEquals(3, f.onPartial("lord jesus christ"))
        // The recogniser may revise a partial; written words stay written.
        assertEquals(3, f.onPartial("lord jesus"))
        assertEquals(3, f.onFinal("lord jesus christ"))
    }

    @Test
    fun carriesOnAcrossPauses() {
        val f = PrayerFollower()
        f.onFinal("lord jesus christ")
        f.onFinal("the son of god")
        f.onFinal("have mercy on me")
        assertFalse(f.complete)
        f.onFinal("a sinner")
        assertTrue(f.complete)
    }

    @Test
    fun partialIsNotCountedTwice() {
        val f = PrayerFollower()
        f.onPartial("lord jesus")
        f.onPartial("lord jesus")
        assertEquals(2, f.onFinal("lord jesus"))
    }

    @Test
    fun swallowedSmallWordsAreForgiven() {
        val f = PrayerFollower()
        f.onFinal("lord jesus christ son god have mercy sinner")
        assertTrue(f.complete)
    }

    @Test
    fun otherWordsHaveToBeSaid() {
        val f = PrayerFollower()
        assertEquals(2, f.onFinal("lord jesus son of god have mercy on me a sinner"))
    }

    @Test
    fun orderMatters() {
        val f = PrayerFollower()
        assertEquals(0, f.onFinal("sinner mercy god son christ jesus"))
        assertEquals(0, f.onFinal("[unk] a me on"))
        assertFalse(f.complete)
    }

    @Test
    fun theLastWordCannotBeSkipped() {
        val f = PrayerFollower()
        f.onFinal("lord jesus christ son of god have mercy on me a")
        assertFalse(f.complete)
    }
}
