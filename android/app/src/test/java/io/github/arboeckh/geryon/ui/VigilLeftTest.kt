package io.github.arboeckh.geryon.ui

import io.github.arboeckh.geryon.vigil.Stage
import io.github.arboeckh.geryon.vigil.Vigil
import org.junit.Assert.assertEquals
import org.junit.Test

class VigilLeftTest {
    @Test fun `the ring is whole until the silence, goes away with it, and is gone after`() {
        assertEquals(1f, vigilLeft(Vigil(Stage.Opening, null), 0), 0f)
        val silence = Vigil(Stage.Silence, null, startedAt = 1_000, endsAt = 5_000)
        assertEquals(1f, vigilLeft(silence, 1_000), 0f)
        assertEquals(0.25f, vigilLeft(silence, 4_000), 0f)
        assertEquals(0f, vigilLeft(silence, 9_000), 0f)
        assertEquals(0f, vigilLeft(Vigil(Stage.Closing, null), 0), 0f)
    }
}
