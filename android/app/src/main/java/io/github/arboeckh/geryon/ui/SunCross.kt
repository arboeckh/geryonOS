package io.github.arboeckh.geryon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos

/** The colours of the light: full on the bright pages, spent a little on the darker ones. */
class Light(
    internal val aura: Color,
    internal val auraAlpha: Float,
    internal val ray: Color,
    internal val rayAlpha: Float,
    internal val ring: Color,
    /** The circle, from its middle out: how far along, and what colour. */
    internal val disc: List<Pair<Float, Color>>,
    internal val cross: Color,
    internal val edge: Color,
) {
    companion object {
        val Day = Light(
            aura = Color(0xFFDEAA46), auraAlpha = 0.42f,
            ray = Color(0xFFCD962D), rayAlpha = 0.22f,
            ring = Color(0xFFB08024),
            disc = listOf(
                0f to Color(0xFFFFE9AC), 0.30f to Color(0xFFEDBE5A), 0.56f to Color(0xFFDDA640),
                0.78f to Color(0xFFEFC769), 1f to Color(0x00EFC769),
            ),
            cross = Color.White, edge = Color(0x99784B05),
        )
        val Dusk = Light(
            aura = Color(0xFFFFE096), auraAlpha = 0.34f,
            ray = Color(0xFFFFE8AF), rayAlpha = 0.19f,
            ring = Color(0xFFFFE8B4),
            disc = listOf(
                0f to Color(0xFFEBCB84), 0.34f to Color(0xFFC99E4E), 0.58f to Color(0xFFAD8238),
                0.78f to Color(0xFFC6A15C), 1f to Color(0x00C6A15C),
            ),
            cross = Color(0xFFFFF8E6), edge = Color(0xCC462A00),
        )

        /** Part way from [a] to [b]. */
        fun between(a: Light, b: Light, f: Float) = when {
            f <= 0f -> a
            f >= 1f -> b
            else -> Light(
                lerp(a.aura, b.aura, f), mix(a.auraAlpha, b.auraAlpha, f),
                lerp(a.ray, b.ray, f), mix(a.rayAlpha, b.rayAlpha, f),
                lerp(a.ring, b.ring, f),
                a.disc.zip(b.disc) { x, y -> mix(x.first, y.first, f) to lerp(x.second, y.second, f) },
                lerp(a.cross, b.cross, f), lerp(a.edge, b.edge, f),
            )
        }
    }
}

/** The cross, cut in a square 100 on a side, its arms flaring a little at their ends. */
internal fun crossPath() = Path().apply {
    moveTo(45.4f, 16f); lineTo(54.6f, 16f); lineTo(53f, 34.6f); lineTo(70f, 32.8f); lineTo(70f, 42.2f)
    lineTo(53f, 40.4f); lineTo(55f, 85f); lineTo(45f, 85f); lineTo(47f, 40.4f); lineTo(30f, 42.2f)
    lineTo(30f, 32.8f); lineTo(47f, 34.6f); close()
}

/** 0 → 1 → 0, smoothly, once every [period] milliseconds. */
private fun breath(t: Float, period: Float): Float = 0.5f - 0.5f * cos(t / period * 2f * PI.toFloat())

/**
 * The cross in its circle of light, centred on [at]; the circle is [disc] across. [t] is time in
 * milliseconds: the aura and the circle breathe, rings go out from it and the rays turn, all slowly.
 * It draws well beyond the circle, to about three times its width.
 */
fun DrawScope.drawSunCross(at: Offset, disc: Float, light: Light, t: Float, cross: Path) {
    // The aura.
    val slow = breath(t, 9_000f)
    val reach = disc * 1.5f * (0.94f + 0.12f * slow)
    val strength = light.auraAlpha * (0.82f + 0.18f * slow)
    drawCircle(
        Brush.radialGradient(
            0f to light.aura.copy(alpha = strength),
            0.44f to light.aura.copy(alpha = strength * 0.4f),
            0.76f to light.aura.copy(alpha = 0.04f),
            1f to light.aura.copy(alpha = 0f),
            center = at, radius = reach,
        ),
        reach, at,
    )

    // The rays: two dozen fine wedges, one turn in four minutes.
    val long = disc * 1.2f
    val fade = Brush.radialGradient(
        0.3f to light.ray.copy(alpha = light.rayAlpha),
        0.6f to light.ray.copy(alpha = light.rayAlpha * 0.5f),
        1f to light.ray.copy(alpha = 0f),
        center = at, radius = long,
    )
    val half = 1.7f * PI.toFloat() / 180f
    val ray = Path().apply {
        moveTo(at.x, at.y)
        lineTo(at.x - long * half, at.y - long)
        lineTo(at.x + long * half, at.y - long)
        close()
    }
    rotate(t * 0.0015f, at) {
        repeat(24) { i -> rotate(i * 15f, at) { drawPath(ray, fade) } }
    }

    // Rings going out, one after the other.
    repeat(2) { i ->
        val p = (t / 11_000f + i * 0.5f) % 1f
        val seen = if (p < 0.15f) p / 0.15f else 1f - (p - 0.15f) / 0.85f
        drawCircle(light.ring.copy(alpha = 0.36f * seen), disc * 0.875f * (0.45f + 0.9f * p), at, style = Stroke(1.dp.toPx()))
    }
    drawCircle(light.ring.copy(alpha = 0.38f), disc * 0.6f, at, style = Stroke(1.dp.toPx()))

    // The circle itself.
    val pulse = breath(t, 6_000f)
    scale(0.95f + 0.1f * pulse, at) {
        val halo = disc * 0.78f
        drawCircle(
            Brush.radialGradient(0.5f to light.aura.copy(alpha = 0.4f), 1f to light.aura.copy(alpha = 0f), center = at, radius = halo),
            halo, at,
        )
        drawCircle(Brush.radialGradient(*light.disc.toTypedArray(), center = at - Offset(0f, disc * 0.08f), radius = disc * 0.56f), disc / 2, at)
    }

    // The cross, which holds still: its glow, a dark edge to cut it out of the gold, and its face.
    val unit = disc / 100f
    translate(at.x - disc / 2, at.y - disc / 2) {
        scale(unit, Offset.Zero) {
            // Many faint strokes, each narrower than the last, so that the glow has no steps in it.
            for (w in 16 downTo 4 step 2) {
                drawPath(cross, Color.White.copy(alpha = 0.045f + 0.015f * pulse), style = Stroke(w.toFloat(), join = StrokeJoin.Round))
            }
            drawPath(cross, light.edge, style = Stroke(2.2f, join = StrokeJoin.Round))
            drawPath(cross, light.cross)
            drawPath(cross, light.cross, style = Stroke(1.2f, join = StrokeJoin.Round))
        }
    }
}

/**
 * The light, in whatever room [modifier] gives it, centred there. [disc] is the width of the
 * circle; its aura spills well past the bounds.
 */
@Composable
fun SunCross(disc: Dp, modifier: Modifier = Modifier, light: Light = Light.Day) {
    val elapsed by rememberElapsed()
    val cross = remember { crossPath() }
    Canvas(modifier.semantics { contentDescription = "Cross" }) {
        drawSunCross(center, disc.toPx(), light, elapsed, cross)
    }
}
