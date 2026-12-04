package io.github.arboeckh.geryon.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TiersTest {
    private val own = "io.github.arboeckh.geryon"

    @Test fun `what is held, and geryon itself, stand in neither of the first two tiers`() {
        val launchable = listOf("org.maps", "com.reddit.frontpage", own, "org.notes", "org.maps")
        assertEquals(listOf("org.maps", "org.notes"), goodPackages(launchable, held = setOf("com.reddit.frontpage"), own = own))
    }

    @Test fun `the first tier starts as the basics and the messengers, without mail, browser or store`() {
        val first = startingFirstTier(
            kept = null,
            basics = setOf("dialer", "camera", "gmail"),
            messengers = setOf("com.whatsapp"),
            errands = setOf("gmail", "browser", "store"),
        )
        assertEquals(setOf("dialer", "camera", "com.whatsapp"), first)
    }

    @Test fun `what the old home page kept comes up with it, errands excepted`() {
        val first = startingFirstTier(
            kept = setOf("notes", "browser"),
            basics = setOf("dialer"),
            messengers = emptySet(),
            errands = setOf("browser"),
        )
        assertEquals(setOf("notes"), first)
    }

    @Test fun `everything not in the first tier is in the second, in order`() {
        val (first, second) = splitTiers(listOf("a", "b", "c", "d"), first = setOf("c", "a", "gone")) { it }
        assertEquals(listOf("a", "c"), first)
        assertEquals(listOf("b", "d"), second)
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
