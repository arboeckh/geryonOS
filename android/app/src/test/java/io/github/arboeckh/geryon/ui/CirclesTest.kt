package io.github.arboeckh.geryon.ui

import io.github.arboeckh.geryon.block.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CirclesTest {
    private fun target(id: String) = Target(id, id)

    @Test fun `the worse an app is the further down it is held`() {
        assertEquals(Circle.Limbo, circleOf(target("linkedin")))
        assertEquals(Circle.Gluttony, circleOf(target("youtube")))
        assertEquals(Circle.Fraud, circleOf(target("tiktok")))
        assertTrue(circleOf(target("linkedin")) < circleOf(target("reddit")))
        assertTrue(circleOf(target("reddit")) < circleOf(target("instagram")))
    }

    @Test fun `nothing is held in the wood, and what has no place yet is held deep`() {
        assertEquals(Unplaced, circleOf(target("something-new")))
        assertTrue(Unplaced.ordinal >= Circle.Fraud.ordinal)
        listOf("youtube", "instagram", "facebook", "threads", "tiktok", "x", "reddit", "snapchat", "linkedin", "pinterest", "twitch", "netflix")
            .forEach { assertTrue(it, circleOf(target(it)) != Circle.Wood) }
    }

    @Test fun `the wheel starts in the wood and stops on the ice`() {
        assertEquals(0f, Descent.depth(-40f), 0f)
        assertEquals(1f, Descent.depth(Descent.TurnPerCircle), 0f)
        assertEquals(9f, Descent.depth(100_000f), 0f)
        assertEquals(Circle.Wood, Descent.nearest(0f))
        assertEquals(Circle.Treachery, Descent.nearest(Descent.MaxTurn))
    }

    @Test fun `let go, the wheel comes to rest on the nearest circle`() {
        val one = Descent.TurnPerCircle
        assertEquals(Circle.Wood, Descent.nearest(one * 0.49f))
        assertEquals(Circle.Limbo, Descent.nearest(one * 0.51f))
        assertEquals(one * 3, Descent.restingTurn(one * 3.2f), 0f)
        assertEquals(one * 4, Descent.restingTurn(one * 3.6f), 0f)
    }

    @Test fun `the circle you stand on fills the plate and those below are smaller`() {
        assertEquals(1f, Descent.scale(4, 4f), 1e-6f)
        assertEquals(Descent.Shrink, Descent.scale(5, 4f), 1e-6f)
        assertTrue(Descent.scale(3, 4f) > 1f)
    }

    @Test fun `only the circle you have come to is within reach`() {
        assertTrue(Descent.withinReach(3, 3f))
        assertTrue(Descent.withinReach(3, 3.1f))
        assertFalse(Descent.withinReach(3, 2.5f))
        assertFalse(Descent.withinReach(4, 3f))
        assertFalse(Descent.withinReach(0, 0f))
    }

    @Test fun `home holds what can be opened and is not held below`() {
        val launchable = listOf("org.maps", "com.reddit.frontpage", "io.github.arboeckh.geryon", "org.notes", "org.maps")
        assertEquals(
            listOf("org.maps", "org.notes"),
            goodPackages(launchable, held = setOf("com.reddit.frontpage"), own = "io.github.arboeckh.geryon"),
        )
    }

    @Test fun `search finds by name, best matches first`() {
        val names = listOf("Calculator", "Camera", "Google Calendar", "Maps", "Webcam viewer")
        fun search(q: String) = searchByName(names, q) { it }
        assertEquals(names, search("  "))
        // Begins with it, then a word that begins with it, then merely contains it.
        assertEquals(listOf("Calculator", "Camera", "Google Calendar", "Webcam viewer"), search("ca"))
        assertEquals(listOf("Camera", "Webcam viewer"), search("CAM"))
        assertEquals(listOf("Maps"), search("maps "))
        assertEquals(emptyList<String>(), search("zzz"))
    }
}
