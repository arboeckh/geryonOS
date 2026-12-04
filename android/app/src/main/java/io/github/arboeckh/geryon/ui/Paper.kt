package io.github.arboeckh.geryon.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------------------
// The page itself: rag paper with grain, darkening towards its edges.
// ---------------------------------------------------------------------------

/** Specks of [dark] and [light] scattered over a transparent tile. Seeded, so it never shimmers. */
private fun grain(dark: Color, light: Color, strength: Int): ShaderBrush {
    val side = 192
    val random = Random(1320)
    val pixels = IntArray(side * side) {
        val speck = random.nextInt(strength)
        val tone = if (random.nextBoolean()) dark else light
        tone.copy(alpha = speck / 255f).toArgb()
    }
    val tile = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    return ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

private val PaperGrain by lazy { grain(Engraved.Ink, Engraved.Bone, strength = 34) }

/** Draws the page: [tone], its grain, and the shadow old paper gathers at the edges. */
fun DrawScope.drawPaper(tone: Color = Engraved.Paper) {
    drawRect(tone)
    drawRect(PaperGrain)
    drawRect(
        Brush.radialGradient(
            0.55f to Color.Transparent,
            1f to Engraved.Ink.copy(alpha = 0.17f),
            center = center,
            radius = hypot(size.width, size.height) / 2,
        ),
    )
}

fun Modifier.paper(tone: Color = Engraved.Paper): Modifier = drawBehind { drawPaper(tone) }

// ---------------------------------------------------------------------------
// Ornaments
// ---------------------------------------------------------------------------

/** A rule that thins out to nothing at both ends, with a red lozenge at its middle. */
@Composable
fun OrnamentRule(modifier: Modifier = Modifier, color: Color = Engraved.Ink, mark: Color = Engraved.Red) {
    Canvas(modifier.fillMaxWidth().height(9.dp)) {
        val y = size.height / 2
        val gap = 9.dp.toPx()
        val line = Brush.horizontalGradient(0f to Color.Transparent, 0.3f to color, 0.7f to color, 1f to Color.Transparent)
        drawLine(line, Offset(0f, y), Offset(center.x - gap, y), 1.dp.toPx())
        drawLine(line, Offset(center.x + gap, y), Offset(size.width, y), 1.dp.toPx())
        drawLozenge(center, 3.5.dp.toPx(), mark)
        drawLozenge(Offset(center.x - gap - 5.dp.toPx(), y), 1.5.dp.toPx(), color)
        drawLozenge(Offset(center.x + gap + 5.dp.toPx(), y), 1.5.dp.toPx(), color)
    }
}

/** A hairline that fades at both ends, between rows. */
@Composable
fun FadingRule(modifier: Modifier = Modifier, color: Color = Engraved.Ink.copy(alpha = 0.45f)) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            Brush.horizontalGradient(0f to Color.Transparent, 0.15f to color, 0.85f to color, 1f to Color.Transparent),
            Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2),
            size.height,
        )
    }
}

fun DrawScope.drawLozenge(at: Offset, half: Float, color: Color) {
    val path = Path().apply {
        moveTo(at.x, at.y - half)
        lineTo(at.x + half, at.y)
        lineTo(at.x, at.y + half)
        lineTo(at.x - half, at.y)
        close()
    }
    drawPath(path, color)
}

/**
 * Engraved light: fine rays from [origin], every other one shorter, fading as they go.
 * [reach] (0..1) is how far they have grown; [turn] is in degrees.
 */
fun DrawScope.drawRays(
    origin: Offset,
    inner: Float,
    outer: Float,
    color: Color,
    count: Int = 96,
    turn: Float = 0f,
    reach: Float = 1f,
    stroke: Float = 1.dp.toPx(),
) {
    if (reach <= 0f || outer <= inner) return
    val fade = Brush.radialGradient(
        0f to color,
        (inner / outer).coerceIn(0f, 0.98f) to color,
        1f to Color.Transparent,
        center = origin,
        radius = outer,
    )
    val start = turn * (PI / 180).toFloat()
    repeat(count) { i ->
        val a = start + i * 2 * PI.toFloat() / count
        val dir = Offset(cos(a), sin(a))
        val length = (outer - inner) * reach * when (i % 4) {
            0 -> 1f
            2 -> 0.72f
            else -> 0.46f
        }
        drawLine(fade, origin + dir * inner, origin + dir * (inner + length), if (i % 4 == 0) stroke * 1.4f else stroke)
    }
}

/**
 * The cross, in the light that comes off it. [glory] (0..1) is how far its rays have spread and
 * [turn] their slow turning, in degrees.
 */
fun DrawScope.drawCross(at: Offset, glory: Float, turn: Float = 0f) {
    val glow = 170.dp.toPx()
    drawCircle(
        Brush.radialGradient(0f to Color.White.copy(alpha = 0.85f), 1f to Color.White.copy(alpha = 0f), center = at, radius = glow),
        glow,
        at,
    )
    drawRays(
        origin = at,
        inner = 31.dp.toPx(),
        outer = 128.dp.toPx(),
        color = Engraved.Ink.copy(alpha = 0.5f),
        count = 96,
        turn = turn,
        reach = glory,
    )
    drawLine(Engraved.Ink, at + Offset(0f, -15.dp.toPx()), at + Offset(0f, 19.dp.toPx()), 2.dp.toPx())
    drawLine(Engraved.Ink, at + Offset(-10.dp.toPx(), -5.dp.toPx()), at + Offset(10.dp.toPx(), -5.dp.toPx()), 2.dp.toPx())
}

/** An arch-topped window: straight sides, a half-circle above. */
fun archPath(bounds: Rect): Path = Path().apply {
    val r = bounds.width / 2
    moveTo(bounds.left, bounds.bottom)
    lineTo(bounds.left, bounds.top + r)
    arcTo(Rect(bounds.left, bounds.top, bounds.right, bounds.top + bounds.width), 180f, 180f, false)
    lineTo(bounds.right, bounds.bottom)
    close()
}

// ---------------------------------------------------------------------------
// Time
// ---------------------------------------------------------------------------

/** Wall-clock time that ticks every [periodMs], for countdowns. */
@Composable
fun rememberNow(periodMs: Long = 1_000): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(periodMs - System.currentTimeMillis() % periodMs)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** Milliseconds since this entered the composition, updated every frame: the clock of a scene. */
@Composable
fun rememberElapsed(): androidx.compose.runtime.State<Float> = produceState(0f) {
    val start = withFrameMillis { it }
    while (true) withFrameMillis { value = (it - start).toFloat() }
}

/** How far [t] is through [start]..[end], held at 0 before and 1 after. */
fun phase(t: Float, start: Float, end: Float): Float = ((t - start) / (end - start)).coerceIn(0f, 1f)

fun easeInOut(x: Float): Float = x * x * (3f - 2f * x)

/** Arrives fast and settles slowly, like something heavy coming to rest. */
fun easeOut(x: Float, power: Float = 4f): Float = 1f - (1f - x).pow(power)

fun easeIn(x: Float, power: Float = 3f): Float = x.pow(power)

/** Runs a little past the end and comes back. */
fun overshoot(x: Float, tension: Float = 1.6f): Float {
    val t = x - 1f
    return t * t * ((tension + 1f) * t + tension) + 1f
}

fun mix(from: Float, to: Float, amount: Float): Float = from + (to - from) * amount

/**
 * The light of a prayer coming down from over the top of the page. [d] runs 0 → 1; by the end
 * there is nothing else.
 */
fun DrawScope.drawFallingLight(d: Float) {
    if (d <= 0f) return
    val from = Offset(size.width / 2, -size.height * 0.12f)
    val reach = hypot(size.width / 2, size.height * 1.12f) * 1.3f * d
    drawRays(from, reach * 0.5f, reach * 1.6f, Engraved.Bone, count = 96, turn = 3f * d, stroke = 2.dp.toPx())
    drawCircle(
        Brush.radialGradient(0f to Engraved.Bone, 0.66f to Engraved.Bone, 1f to Engraved.Bone.copy(alpha = 0f), center = from, radius = reach),
        reach,
        from,
    )
    drawRect(Engraved.Bone.copy(alpha = easeIn(phase(d, 0.7f, 1f), 2f)))
}
