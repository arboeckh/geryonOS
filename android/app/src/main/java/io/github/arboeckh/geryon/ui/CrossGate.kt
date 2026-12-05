package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The light a finger leaves on the stone. */
private val Ink = Color(0xFFFFF0C8)

/**
 * The threshold of the second tier: the sign of the cross, drawn with a finger, a stroke down and
 * then one across from left to right through it. A stroke that counts stays in the light; one that
 * doesn't fades and the cross is begun again. When it is made the strokes slowly settle into a
 * clean cross with a light round it, and then [onSigned] opens what is below.
 *
 * It takes the finger only while [active], that is, while this is the page in view; the rest of
 * the time a swipe here turns the page as anywhere else. Above it is the room left for the cross.
 */
@Composable
fun CrossGate(active: Boolean, onSigned: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val reach = with(LocalDensity.current) { 110.dp.toPx() }
    var sign by remember { mutableStateOf<Sign>(Sign.Unbegun) }
    val drawing = remember { mutableStateListOf<Touch>() }
    var spent by remember { mutableStateOf<List<List<Touch>>>(emptyList()) }
    val fade = remember { Animatable(0f) }
    // Once the cross is made: the strokes drawn settle into a clean cross, and its light gathers round it.
    val settle = remember { Animatable(0f) }
    val aura = remember { Animatable(0f) }

    // Leaving the page puts away what was drawn on it.
    LaunchedEffect(active) {
        if (!active) {
            sign = Sign.Unbegun
            drawing.clear()
            spent = emptyList()
        }
    }
    LaunchedEffect(spent) {
        if (spent.isEmpty()) return@LaunchedEffect
        fade.snapTo(1f)
        fade.animateTo(0f, tween(650))
    }
    val signed by rememberUpdatedState(onSigned)
    LaunchedEffect(sign is Sign.Made) {
        if (sign !is Sign.Made) {
            settle.snapTo(0f)
            aura.snapTo(0f)
            return@LaunchedEffect
        }
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        // Slowly, so the moment isn't hurried past.
        coroutineScope {
            launch { settle.animateTo(1f, tween(1_800, easing = FastOutSlowInEasing)) }
            launch {
                delay(600)
                aura.animateTo(1f, tween(2_000, easing = LinearOutSlowInEasing))
            }
        }
        delay(500)
        signed()
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(LayerHeader))
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { contentDescription = "Draw a cross: a stroke down, then one across from left to right" }
                .pointerInput(active) {
                    if (!active) return@pointerInput
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        if (sign is Sign.Made) return@awaitEachGesture
                        // Every move is taken, so the pager doesn't read a stroke down as a swipe back up.
                        first.consume()
                        drawing.clear()
                        drawing += Touch(first.position.x, first.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            drawing += Touch(change.position.x, change.position.y)
                        }
                        val stroke = drawing.toList()
                        drawing.clear()
                        val before = sign
                        sign = signAfter(before, stroke, reach)
                        val kept = strokesOf(sign)
                        val lost = (strokesOf(before) + listOf(stroke)).filter { it !in kept }
                        if (lost.isNotEmpty()) spent = lost
                        if (sign is Sign.Down && before !is Sign.Down) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                },
        ) {
            when (val made = sign) {
                is Sign.Made -> hallowed(made, settle.value, aura.value)
                else -> {
                    guide(sign)
                    strokesOf(sign).forEach { light(it, 1f) }
                    spent.forEach { light(it, fade.value) }
                    light(drawing, 1f)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
            Text(
                when (sign) {
                    Sign.Unbegun -> "Sign the cross"
                    is Sign.Down -> "Now across"
                    is Sign.Made -> ""
                },
                style = MaterialTheme.typography.titleMedium,
                color = Daybreak.Glow,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun strokesOf(sign: Sign): List<List<Touch>> = when (sign) {
    Sign.Unbegun -> emptyList()
    is Sign.Down -> listOf(sign.stroke)
    is Sign.Made -> listOf(sign.down, sign.across)
}

/** The clean cross the guide shows and a drawn one settles into, in the canvas's own pixels. */
private class Form(val top: Float, val foot: Float, val left: Float, val right: Float, val x: Float, val beam: Float)

private fun DrawScope.form(): Form {
    val tall = minOf(size.height * 0.7f, 360.dp.toPx())
    val top = (size.height - tall) / 2
    val arm = tall * 0.32f
    return Form(top, top + tall, center.x - arm, center.x + arm, center.x, top + tall * 0.3f)
}

/** A faint cross to trace, the stroke still to be drawn a little clearer than the other. */
private fun DrawScope.guide(sign: Sign) {
    val f = form()
    val wide = 14.dp.toPx()
    val downNext = sign is Sign.Unbegun
    drawLine(Ink.copy(alpha = if (downNext) 0.13f else 0.06f), Offset(f.x, f.top), Offset(f.x, f.foot), wide, StrokeCap.Round)
    drawLine(Ink.copy(alpha = if (downNext) 0.06f else 0.13f), Offset(f.left, f.beam), Offset(f.right, f.beam), wide, StrokeCap.Round)
}

/** Points to a drawn stroke, so it can be laid point for point on the clean one. */
private const val Grain = 64

/** The warm gold of the light round the cross. */
private val Aureole = Color(0xFFFFE296)

/**
 * The cross that was [made], [settle] of the way from how it was drawn to the clean cross, and the
 * light behind it [aura] of the way come.
 */
private fun DrawScope.hallowed(made: Sign.Made, settle: Float, aura: Float) {
    val f = form()
    val heart = Offset(f.x, f.beam)
    if (aura > 0f) {
        // A soft light behind it, gathering from the crossing outwards.
        val reach = (f.foot - f.top) * (0.3f + 0.5f * aura)
        drawCircle(
            Brush.radialGradient(
                0f to Aureole.copy(alpha = 0.55f * aura),
                0.35f to Aureole.copy(alpha = 0.22f * aura),
                0.7f to Aureole.copy(alpha = 0.06f * aura),
                1f to Color.Transparent,
                center = heart,
                radius = reach,
            ),
            radius = reach,
            center = heart,
        )
    }
    val down = resample(made.down, Grain).mapIndexed { i, p ->
        toward(p, Touch(f.x, f.top + (f.foot - f.top) * i / (Grain - 1)), settle)
    }
    val across = resample(made.across, Grain).mapIndexed { i, p ->
        toward(p, Touch(f.left + (f.right - f.left) * i / (Grain - 1), f.beam), settle)
    }
    val core = (5f + 5f * settle).dp.toPx()
    val halo = (20f + 14f * settle + 14f * aura).dp.toPx()
    listOf(down, across).forEach { light(it, 1f, core, halo) }
}

private fun toward(from: Touch, to: Touch, f: Float) = Touch(from.x + (to.x - from.x) * f, from.y + (to.y - from.y) * f)

/** A stroke of light along [stroke], seen at [alpha], [core] wide in a halo [halo] wide. */
private fun DrawScope.light(stroke: List<Touch>, alpha: Float, core: Float = 5.dp.toPx(), halo: Float = 18.dp.toPx()) {
    if (stroke.isEmpty() || alpha <= 0f) return
    val path = Path().apply {
        moveTo(stroke.first().x, stroke.first().y)
        stroke.drop(1).forEach { lineTo(it.x, it.y) }
        if (stroke.size == 1) lineTo(stroke.first().x, stroke.first().y)
    }
    // The halo in layers, each narrower than the last, so it fades out softly rather than ending in an edge.
    for (layer in 0 until 4) {
        val wide = halo * (1f - layer * 0.22f)
        drawPath(path, Ink.copy(alpha = 0.07f * alpha), style = Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawPath(path, Ink.copy(alpha = alpha), style = Stroke(core, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
