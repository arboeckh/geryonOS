package io.github.arboeckh.geryon.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Malebolge seen from above, as an engraver would cut it: a graduated limb round the outside,
 * a bare rim where the apps stand, and inside it ledge after ledge of slanted strokes that
 * crowd together until the well at the bottom is solid black.
 *
 * Every radius is a share of the pit's half-width.
 */
object PitShape {
    /** Where the apps stand. */
    const val Rim = 0.775f
    /** The lip of the funnel. */
    const val Mouth = 0.56f
    const val Ledges = 7
    /** Strokes in each ledge. The pattern repeats every [Step] degrees. */
    const val Strokes = 96
    const val Step = 360f / Strokes

    /** Each ledge is narrower than the one above it, as a funnel looks from over its mouth. */
    val edges = FloatArray(Ledges + 1).also { e ->
        e[0] = Mouth
        for (k in 1..Ledges) e[k] = e[k - 1] * 0.84f
    }
    val Well = edges[Ledges]

    /** How many strokes each ledge moves on while the outermost moves one: deeper turns faster. */
    val drift = intArrayOf(1, 2, 2, 3, 3, 4, 5)
}

/** The pit's strokes for one size, built once and then only turned. All centred on (0, 0). */
class PitPaths(val radius: Float) {
    val ledges: List<Path> = List(PitShape.Ledges) { k ->
        val outer = PitShape.edges[k] * radius
        val inner = PitShape.edges[k + 1] * radius
        // Slanted about 40° off the radius, so the ledges read as one spiral going down.
        val lean = tan(40f * PI.toFloat() / 180f) * (outer - inner) / ((outer + inner) / 2)
        Path().apply {
            repeat(PitShape.Strokes) { i ->
                val a = i * 2 * PI.toFloat() / PitShape.Strokes + k * 0.37f
                moveTo(outer * cos(a), outer * sin(a))
                lineTo(inner * cos(a + lean), inner * sin(a + lean))
            }
        }
    }

    val ledgeWidths = FloatArray(PitShape.Ledges) { k -> radius * (0.0045f + 0.0009f * k) }

    private fun ticks(pick: (Int) -> Boolean, to: Float) = Path().apply {
        repeat(180) { i ->
            if (!pick(i)) return@repeat
            val a = i * 2 * PI.toFloat() / 180
            moveTo(radius * 0.952f * cos(a), radius * 0.952f * sin(a))
            lineTo(radius * to * cos(a), radius * to * sin(a))
        }
    }

    val fineTicks = ticks({ it % 5 != 0 }, 0.972f)
    val midTicks = ticks({ it % 5 == 0 && it % 15 != 0 }, 0.982f)
    val longTicks = ticks({ it % 15 == 0 }, 0.994f)
}

/**
 * Draws the pit at [at]. [limbTurn] and [ledgeTurn] are in degrees; [ink] scales how strongly
 * it is printed, so it can fade without a layer.
 */
fun DrawScope.drawPit(
    paths: PitPaths,
    at: Offset = center,
    limbTurn: Float = 0f,
    ink: Float = 1f,
    line: Color = Engraved.Ink,
    ledgeTurn: (Int) -> Float = { 0f },
) {
    if (ink <= 0f) return
    val r = paths.radius
    val tone = line.copy(alpha = line.alpha * ink)

    translate(at.x, at.y) {
        // The limb: two circles and the divisions between them.
        drawCircle(tone, r - r * 0.006f, Offset.Zero, style = Stroke(r * 0.012f))
        drawCircle(tone, r * 0.952f, Offset.Zero, style = Stroke(r * 0.004f))
        rotate(limbTurn, Offset.Zero) {
            drawPath(paths.fineTicks, tone, style = Stroke(r * 0.003f))
            drawPath(paths.midTicks, tone, style = Stroke(r * 0.004f))
            drawPath(paths.longTicks, tone, style = Stroke(r * 0.007f))
        }

        // The lip.
        drawCircle(tone, r * 0.60f, Offset.Zero, style = Stroke(r * 0.004f))
        drawCircle(tone.copy(alpha = tone.alpha * 0.6f), r * 0.585f, Offset.Zero, style = Stroke(r * 0.002f))

        // The ledges, each turned on its own.
        for (k in 0 until PitShape.Ledges) {
            rotate(ledgeTurn(k), Offset.Zero) {
                drawPath(paths.ledges[k], tone, style = Stroke(paths.ledgeWidths[k]))
            }
            drawCircle(tone, PitShape.edges[k] * r, Offset.Zero, style = Stroke(r * if (k == 0) 0.008f else 0.005f))
        }

        // Light falls from the upper left: that wall is in shadow, the far one catches it.
        val mouth = PitShape.Mouth * r
        val d = mouth * 0.7071f
        drawCircle(
            Brush.linearGradient(
                0.2f to Engraved.Ink.copy(alpha = 0.35f * ink),
                0.5f to Engraved.Ink.copy(alpha = 0f),
                0.5f to Engraved.Paper.copy(alpha = 0f),
                0.85f to Engraved.Paper.copy(alpha = 0.45f * ink),
                start = Offset(-d, -d),
                end = Offset(d, d),
            ),
            mouth,
            Offset.Zero,
        )
        // And it gets darker all the way down.
        drawCircle(
            Brush.radialGradient(
                0.28f to Engraved.Ink.copy(alpha = 0.85f * ink),
                0.6f to Engraved.Ink.copy(alpha = 0.25f * ink),
                1f to Engraved.Ink.copy(alpha = 0f),
                center = Offset.Zero,
                radius = mouth,
            ),
            mouth,
            Offset.Zero,
        )

        // The well.
        val well = PitShape.Well * r
        drawCircle(Engraved.Pitch.copy(alpha = ink), well, Offset.Zero)
        drawCircle(tone, well, Offset.Zero, style = Stroke(r * 0.006f))
        drawCircle(Engraved.Bone.copy(alpha = 0.3f * ink), well * 0.72f, Offset.Zero, style = Stroke(r * 0.003f))
    }
}

/**
 * The slow turning of the pit while nothing else is happening. The value runs through one
 * stroke's width and starts again, which cannot be seen: every ledge has moved on by a whole
 * number of strokes.
 */
@Composable
fun rememberPitDrift(): State<Float> =
    rememberInfiniteTransition(label = "pit").animateFloat(
        initialValue = 0f,
        targetValue = PitShape.Step,
        animationSpec = infiniteRepeatable(tween(5_000, easing = LinearEasing)),
        label = "drift",
    )

/** The turn of ledge [k] for a [drift] from [rememberPitDrift]. */
fun driftTurn(k: Int, drift: Float): Float = drift * PitShape.drift[k]
