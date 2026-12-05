package io.github.arboeckh.geryon.ui

// The sign of the cross drawn with a finger, read stroke by stroke. Kept free of Compose and
// Android so it can be unit tested.

import kotlin.math.abs

/** A point a finger passed through, in pixels from the top left. */
data class Touch(val x: Float, val y: Float)

/** How far a stroke may lean off its line: sideways travel over travel along it. */
private const val Lean = 0.45f

/** How far a stroke may double back on itself, as a share of its length. */
private const val Backtrack = 0.2f

/**
 * Whether [stroke] goes down: at least [reach] from its first point to its last, more down than
 * sideways, and not wandering back up on the way.
 */
fun isDownStroke(stroke: List<Touch>, reach: Float): Boolean {
    if (stroke.size < 2) return false
    val dy = stroke.last().y - stroke.first().y
    val dx = stroke.last().x - stroke.first().x
    return dy >= reach && abs(dx) <= dy * Lean && backtrack(stroke.map { it.y }) <= dy * Backtrack
}

/**
 * Whether [stroke] goes across from left to right: at least [reach] from its first point to its
 * last, more across than up or down, and not wandering back to the left on the way.
 */
fun isAcrossStroke(stroke: List<Touch>, reach: Float): Boolean {
    if (stroke.size < 2) return false
    val dx = stroke.last().x - stroke.first().x
    val dy = stroke.last().y - stroke.first().y
    return dx >= reach && abs(dy) <= dx * Lean && backtrack(stroke.map { it.x }) <= dx * Backtrack
}

/** How far [along] ever falls back from the furthest it had got. */
private fun backtrack(along: List<Float>): Float {
    var furthest = along.first()
    var most = 0f
    for (v in along) {
        if (v > furthest) furthest = v
        if (furthest - v > most) most = furthest - v
    }
    return most
}

/** Whether [across] passes through [down]: it spans the down stroke, and meets it along its length. */
fun crosses(down: List<Touch>, across: List<Touch>): Boolean {
    val x = down.map { it.x }.average().toFloat()
    val y = across.map { it.y }.average().toFloat()
    return across.minOf { it.x } < x && across.maxOf { it.x } > x &&
        down.minOf { it.y } < y && down.maxOf { it.y } > y
}

/** Where the drawing of a cross has got to. */
sealed interface Sign {
    /** Nothing drawn yet that counts. */
    data object Unbegun : Sign

    /** The stroke down has been drawn; the one across is still to come. */
    data class Down(val stroke: List<Touch>) : Sign

    /** Down, then across through it: the cross is made. */
    data class Made(val down: List<Touch>, val across: List<Touch>) : Sign
}

/**
 * What [sign] becomes once [stroke] is drawn, each stroke at least [reach] long. The first must go
 * down; the second must go across, left to right, through it. Anything else starts again, though a
 * stroke down is always taken as a fresh beginning.
 */
fun signAfter(sign: Sign, stroke: List<Touch>, reach: Float): Sign = when (sign) {
    is Sign.Down -> when {
        isAcrossStroke(stroke, reach) && crosses(sign.stroke, stroke) -> Sign.Made(sign.stroke, stroke)
        isDownStroke(stroke, reach) -> Sign.Down(stroke)
        else -> Sign.Unbegun
    }
    is Sign.Made -> sign
    Sign.Unbegun -> if (isDownStroke(stroke, reach)) Sign.Down(stroke) else Sign.Unbegun
}

/**
 * [stroke] as [count] points spaced evenly along its length, first and last kept, so that two
 * strokes drawn at different speeds can be laid point for point on one another.
 */
fun resample(stroke: List<Touch>, count: Int): List<Touch> {
    require(count >= 2)
    if (stroke.isEmpty()) return emptyList()
    if (stroke.size == 1) return List(count) { stroke.first() }
    val lengths = FloatArray(stroke.size)
    for (i in 1 until stroke.size) {
        val dx = stroke[i].x - stroke[i - 1].x
        val dy = stroke[i].y - stroke[i - 1].y
        lengths[i] = lengths[i - 1] + kotlin.math.sqrt(dx * dx + dy * dy)
    }
    val total = lengths.last()
    if (total == 0f) return List(count) { stroke.first() }
    var at = 1
    return List(count) { i ->
        val want = total * i / (count - 1)
        while (at < stroke.size - 1 && lengths[at] < want) at++
        val span = lengths[at] - lengths[at - 1]
        val f = if (span == 0f) 0f else ((want - lengths[at - 1]) / span).coerceIn(0f, 1f)
        Touch(stroke[at - 1].x + (stroke[at].x - stroke[at - 1].x) * f, stroke[at - 1].y + (stroke[at].y - stroke[at - 1].y) * f)
    }
}
