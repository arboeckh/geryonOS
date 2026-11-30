package io.github.arboeckh.geryon.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.arboeckh.geryon.block.Target
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A prayer rope of this many knots; the traditional short one. */
private const val KNOTS = 33

/** How long the whole sequence takes. */
private const val DURATION_MS = 4_200

private class Ember(val x: Float, val offset: Float, val radius: Float, val drift: Float)

/**
 * After the prayer: light bursts, the cross is drawn, a prayer rope ties itself around it knot
 * by knot (one lit knot per prayer said), and the cross gives way to what has been opened.
 */
@Composable
fun UnlockedCelebration(
    target: Target,
    minutes: Int,
    rope: Int,
    error: String?,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(DURATION_MS, easing = LinearEasing)) }
    val t = time.value

    val loop = rememberInfiniteTransition(label = "loop")
    val rise by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(7_000, easing = LinearEasing)), label = "rise")
    val turn by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(90_000, easing = LinearEasing)), label = "turn")
    val embers = remember {
        val r = Random(7)
        List(38) { Ember(r.nextFloat(), r.nextFloat(), 1f + r.nextFloat() * 2.2f, r.nextFloat() - 0.5f) }
    }

    val lit = (rope - 1).mod(KNOTS) + 1
    val burst = phase(t, 0f, 0.35f)
    val cross = ease(phase(t, 0.05f, 0.34f))
    val knots = ease(phase(t, 0.2f, 0.62f))
    val flare = phase(t, 0.6f, 0.78f)
    val reveal = ease(phase(t, 0.66f, 0.82f))
    val words = ease(phase(t, 0.76f, 0.95f))

    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            embers.forEach { e ->
                val p = (rise + e.offset).mod(1f)
                val x = e.x * size.width + sin(p * 6f + e.offset * 20f) * 14.dp.toPx() * e.drift * 2
                val y = size.height * (1.02f - p)
                drawCircle(
                    Sanctuary.GoldBright.copy(alpha = 0.55f * sin(p * PI.toFloat()) * phase(t, 0.1f, 0.4f)),
                    e.radius.dp.toPx(),
                    Offset(x, y),
                )
            }
        }

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(320.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawLight(burst)
                    drawRays(turn, ease(phase(t, 0.04f, 0.4f)))
                    drawRope(knots, lit, flare)
                    drawCross(cross, 1f - reveal)
                }
                Box(
                    Modifier.graphicsLayer {
                        alpha = reveal
                        val s = 0.6f + 0.4f * overshoot(phase(t, 0.66f, 0.88f))
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    TargetIcon(target, 108.dp)
                }
            }
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier.graphicsLayer {
                    alpha = words
                    translationY = (1f - words) * 36f
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    error ?: "${target.name} is open",
                    color = Sanctuary.Ivory,
                    fontFamily = FontFamily.Serif,
                    fontSize = 30.sp,
                    textAlign = TextAlign.Center,
                )
                if (error == null) {
                    Text("for ${formatMinutes(minutes)}", color = Sanctuary.Gold, fontSize = 16.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (rope == 1) "Your first prayer on the rope" else "$rope prayers on your rope",
                    color = Sanctuary.Muted,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            // Usable as soon as they show; nobody has to sit through the whole animation.
            Column(Modifier.graphicsLayer { alpha = words }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (error == null) {
                    Button(
                        onClick = onOpen,
                        enabled = words > 0.5f,
                        colors = ButtonDefaults.buttonColors(containerColor = Sanctuary.Gold, contentColor = Sanctuary.Night),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) { Text("Open ${target.name}", fontSize = 16.sp) }
                }
                TextButton(onClick = onDone) { Text("Done", color = Sanctuary.Muted) }
            }
        }
    }
}

private fun phase(t: Float, start: Float, end: Float): Float = ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun ease(x: Float): Float = x * x * (3f - 2f * x)

private fun overshoot(x: Float): Float {
    val u = x - 1f
    return 1f + u * u * (2.7f * u + 1.7f)
}

private fun DrawScope.drawLight(burst: Float) {
    val half = size.minDimension / 2
    // A standing glow, and a ring of light that rushes outwards once.
    val glow = half * (0.4f + 0.6f * ease(burst))
    drawCircle(
        Brush.radialGradient(listOf(Sanctuary.Gold.copy(alpha = 0.34f * burst), Color.Transparent), center, glow),
        glow,
    )
    if (burst > 0f && burst < 1f) {
        drawCircle(
            Sanctuary.GoldBright.copy(alpha = (1f - burst) * 0.8f),
            radius = half * 2.2f * ease(burst),
            style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()),
        )
    }
}

private fun DrawScope.drawRays(turn: Float, strength: Float) {
    val half = size.minDimension / 2
    val count = 36
    repeat(count) { i ->
        val a = (turn + i * 360f / count) * PI.toFloat() / 180f
        val long = i % 2 == 0
        val inner = half * 0.88f
        val outer = inner + half * (if (long) 0.24f else 0.12f) * strength
        val dir = Offset(cos(a), sin(a))
        drawLine(
            Sanctuary.Gold.copy(alpha = (if (long) 0.45f else 0.22f) * strength),
            center + dir * inner,
            center + dir * outer,
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Knots appear one by one from the bottom, clockwise. The first [lit] are gold; the newest of
 * them (this prayer) flares. A small tassel closes the rope.
 */
private fun DrawScope.drawRope(drawn: Float, lit: Int, flare: Float) {
    val radius = size.minDimension / 2 * 0.75f
    val knot = 5.2.dp.toPx()
    val shown = drawn * KNOTS
    repeat(KNOTS) { i ->
        val grow = (shown - i).coerceIn(0f, 1f)
        if (grow == 0f) return@repeat
        // Leave a gap at the bottom for the tassel.
        val a = (90f + (i + 1) * 360f / (KNOTS + 1)) * PI.toFloat() / 180f
        val at = center + Offset(cos(a), sin(a)) * radius
        val gold = i < lit
        val newest = i == lit - 1
        if (newest && flare > 0f) {
            val r = knot * (2f + 3.5f * ease(flare))
            drawCircle(
                Brush.radialGradient(listOf(Sanctuary.GoldBright.copy(alpha = 0.9f * (1f - 0.55f * flare)), Color.Transparent), at, r),
                r,
                at,
            )
        }
        drawCircle(
            if (gold) lerp(Sanctuary.Gold, Sanctuary.GoldBright, if (newest) flare else 0f) else Color(0xFF75634E),
            knot * grow * if (newest) 1f + 0.45f * flare else 1f,
            at,
        )
    }
    if (drawn >= 1f) {
        val top = center + Offset(0f, radius)
        repeat(5) { i ->
            val x = (i - 2) * 3.dp.toPx()
            drawLine(
                Sanctuary.Ember,
                top + Offset(0f, 2.dp.toPx()),
                top + Offset(x, 22.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(Sanctuary.Gold, knot * 1.25f, top)
    }
}

/** The three-bar cross, drawn stroke by stroke. */
private fun DrawScope.drawCross(drawn: Float, alpha: Float) {
    if (drawn == 0f || alpha == 0f) return
    val u = size.minDimension / 320f
    fun at(x: Float, y: Float) = center + Offset(x, y) * u
    val strokes = listOf(
        at(0f, -76f) to at(0f, 80f), // upright
        at(-22f, -54f) to at(22f, -54f), // title bar
        at(-48f, -24f) to at(48f, -24f), // crossbar
        at(-28f, 28f) to at(28f, 50f), // footrest, slanted
    )
    strokes.forEachIndexed { i, (from, to) ->
        val part = (drawn * strokes.size - i).coerceIn(0f, 1f)
        if (part == 0f) return@forEachIndexed
        val end = from + (to - from) * part
        drawLine(Sanctuary.Gold.copy(alpha = 0.25f * alpha), from, end, strokeWidth = 18f * u, cap = StrokeCap.Round)
        drawLine(Sanctuary.GoldBright.copy(alpha = alpha), from, end, strokeWidth = 7f * u, cap = StrokeCap.Round)
    }
}

@Preview(heightDp = 760)
@Composable
private fun UnlockedPreview() {
    SanctuaryTheme {
        UnlockedCelebration(SampleData.catalog.targets[0], 10, 7, null, {}, {})
    }
}
