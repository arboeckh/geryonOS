package io.github.arboeckh.geryon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossSignTest {
    private val reach = 100f

    /** A stroke from ([x0], [y0]) to ([x1], [y1]) in [steps] even steps. */
    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 20) =
        (0..steps).map { Touch(x0 + (x1 - x0) * it / steps, y0 + (y1 - y0) * it / steps) }

    private val down = line(200f, 100f, 205f, 500f)
    private val across = line(50f, 230f, 350f, 240f)

    private fun draw(vararg strokes: List<Touch>): Sign =
        strokes.fold<List<Touch>, Sign>(Sign.Unbegun) { sign, stroke -> signAfter(sign, stroke, reach) }

    @Test
    fun downThenAcrossMakesTheCross() {
        assertTrue(draw(down, across) is Sign.Made)
    }

    @Test
    fun aStrokeDownBeginsIt() {
        assertEquals(Sign.Down(down), draw(down))
    }

    @Test
    fun acrossFirstDoesNotCount() {
        assertEquals(Sign.Unbegun, draw(across))
        assertFalse(draw(across, down) is Sign.Made)
    }

    @Test
    fun upwardsIsNotDown() {
        assertFalse(isDownStroke(down.reversed(), reach))
    }

    @Test
    fun rightToLeftIsNotAcross() {
        assertEquals(Sign.Unbegun, draw(down, across.reversed()))
    }

    @Test
    fun tooShortDoesNotCount() {
        assertFalse(isDownStroke(line(200f, 100f, 200f, 160f), reach))
        assertFalse(isAcrossStroke(line(170f, 230f, 230f, 230f), reach))
    }

    @Test
    fun aSlantIsNeitherDownNorAcross() {
        val slant = line(100f, 100f, 300f, 300f)
        assertFalse(isDownStroke(slant, reach))
        assertFalse(isAcrossStroke(slant, reach))
    }

    @Test
    fun aStrokeThatDoublesBackDoesNotCount() {
        val wander = line(200f, 100f, 200f, 400f) + line(200f, 400f, 200f, 200f) + line(200f, 200f, 200f, 450f)
        assertFalse(isDownStroke(wander, reach))
    }

    @Test
    fun theStrokeAcrossMustPassThroughTheOneDown() {
        // Wholly to the right of it.
        assertEquals(Sign.Unbegun, draw(down, line(250f, 230f, 450f, 230f)))
        // Below its foot.
        assertEquals(Sign.Unbegun, draw(down, line(50f, 600f, 350f, 600f)))
    }

    @Test
    fun aFreshStrokeDownBeginsAgain() {
        val again = line(150f, 120f, 150f, 520f)
        assertEquals(Sign.Down(again), draw(down, again))
        assertTrue(draw(down, again, line(20f, 300f, 300f, 300f)) is Sign.Made)
    }

    @Test
    fun aMadeCrossStaysMade() {
        val made = draw(down, across)
        assertEquals(made, signAfter(made, line(0f, 0f, 1f, 1f), reach))
    }

    @Test
    fun resamplingSpacesPointsEvenlyAlongTheStroke() {
        // Drawn fast at first, then slowly: few points, then many.
        val uneven = listOf(Touch(0f, 0f), Touch(0f, 90f)) + (91..100).map { Touch(0f, it.toFloat()) }
        val even = resample(uneven, 5)
        listOf(0f, 25f, 50f, 75f, 100f).zip(even).forEach { (want, got) -> assertEquals(want, got.y, 0.001f) }
    }

    @Test
    fun resamplingFollowsCorners() {
        val corner = listOf(Touch(0f, 0f), Touch(10f, 0f), Touch(10f, 10f))
        assertEquals(listOf(Touch(0f, 0f), Touch(10f, 0f), Touch(10f, 10f)), resample(corner, 3))
    }
}
