package io.github.arboeckh.geryon.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PagingTest {
    @Test
    fun aFlickGoesOnTheWayItWasThrown() {
        assertEquals(2, pageAfter(1.1f, 900f, 400f))
        assertEquals(0, pageAfter(0.9f, -900f, 400f))
    }

    @Test
    fun aSlowReleaseFallsToTheNearerPage() {
        assertEquals(1, pageAfter(1.4f, 100f, 400f))
        assertEquals(2, pageAfter(1.6f, -100f, 400f))
    }
}
