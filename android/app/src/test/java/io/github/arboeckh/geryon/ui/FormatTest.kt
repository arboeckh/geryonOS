package io.github.arboeckh.geryon.ui

import io.github.arboeckh.geryon.block.BlockState
import io.github.arboeckh.geryon.block.CatalogIndex
import io.github.arboeckh.geryon.block.Grant
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Policy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatTest {
    private val catalog = SampleData.catalog
    private val config = SampleData.config
    private val now = SampleData.NOW
    private fun target(id: String) = catalog.targets.first { it.id == id }
    private fun policy(state: BlockState = BlockState()) = Policy(CatalogIndex(catalog), config, state)

    @Test fun `remaining time formats minutes and hours`() {
        assertEquals("0:00", formatRemaining(-5_000))
        assertEquals("4:05", formatRemaining(245_000))
        assertEquals("1h 05m", formatRemaining(3_900_000))
        assertEquals("10 min", formatMinutes(10))
        assertEquals("1 h 30 min", formatMinutes(90))
        assertEquals("2 h", formatMinutes(120))
    }

    @Test fun `target decision reflects base, grants and hard categories`() {
        val blocked = targetDecision(policy(), target("youtube"), now)
        assertTrue(blocked.blocked)
        assertEquals(Layer.Base, blocked.layer)

        val granted = targetDecision(policy(BlockState(grants = listOf(Grant("youtube", now, now + 60_000)))), target("youtube"), now)
        assertFalse(granted.blocked)
        assertEquals(Layer.Grant, granted.layer)

        // Domain-only target in a hard category.
        val hard = targetDecision(policy(BlockState(basePaused = true)), target("pornhub"), now)
        assertTrue(hard.blocked)
        assertEquals(Layer.Hard, hard.layer)

        assertFalse(targetDecision(policy(BlockState(basePaused = true)), target("reddit"), now).blocked)
    }

    @Test fun `navigator goes back through pushed screens to home`() {
        val nav = Navigator()
        nav.push(Screen.Wards)
        nav.push(Screen.WriteTag("restore"))
        assertEquals(listOf(Screen.Home, Screen.Wards, Screen.WriteTag("restore")), nav.stack.toList())
        assertTrue(nav.back())
        assertEquals(Screen.Wards, nav.top)
        nav.push(Screen.Pray("youtube", 10))
        nav.home()
        assertEquals(Screen.Home, nav.top)
        assertFalse(nav.back())
    }

    @Test fun `leaving takes down the descent and its prayer, and nothing else`() {
        val nav = Navigator()
        nav.push(Screen.Descent)
        nav.push(Screen.Pray("youtube", 10))
        nav.closeDescent()
        assertEquals(listOf(Screen.Home), nav.stack.toList())
        nav.push(Screen.Descent)
        nav.push(Screen.Wards)
        nav.closeDescent()
        assertEquals(listOf(Screen.Home, Screen.Wards), nav.stack.toList())
    }

    @Test fun `the pit puts the first twelve on the rim and the rest deeper`() {
        assertEquals(0, pitSlots(0).size)
        val slots = pitSlots(15)
        assertEquals(15, slots.size)
        assertEquals(12, slots.count { it.radius == slots.first().radius })
        assertTrue(slots.drop(12).all { it.radius < slots.first().radius })
        // The first stands at the top of the circle.
        assertEquals(-Math.PI.toFloat() / 2, slots.first().angle, 0.001f)
    }
}
