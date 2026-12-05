package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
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
import kotlinx.coroutines.delay

/** The light a finger leaves on the stone. */
private val Ink = Color(0xFFFFF0C8)

/**
 * The threshold of the second tier: the sign of the cross, drawn with a finger, a stroke down and
 * then one across from left to right through it. A stroke that counts stays in the light; one that
 * doesn't fades and the cross is begun again. When it is made [onSigned] opens what is below.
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
    val made by animateFloatAsState(if (sign is Sign.Made) 1f else 0f, tween(700), label = "made")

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
        if (sign !is Sign.Made) return@LaunchedEffect
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        // Let the cross come fully into the light.
        delay(900)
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
            guide(sign)
            strokesOf(sign).forEach { light(it, 1f, 1f + made) }
            spent.forEach { light(it, fade.value, 1f) }
            light(drawing, 1f, 1f)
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

/** A faint cross to trace, the stroke still to be drawn a little clearer, with its direction. */
private fun DrawScope.guide(sign: Sign) {
    if (sign is Sign.Made) return
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 10.dp.toPx()))
    val wide = 2.dp.toPx()
    val tall = minOf(size.height * 0.7f, 360.dp.toPx())
    val top = (size.height - tall) / 2
    val arm = tall * 0.32f
    val beam = top + tall * 0.3f
    val downNext = sign is Sign.Unbegun
    val downEnd = Offset(center.x, top + tall)
    val acrossEnd = Offset(center.x + arm, beam)
    drawLine(Ink.copy(alpha = if (downNext) 0.4f else 0.15f), Offset(center.x, top), downEnd, wide, pathEffect = dash)
    drawLine(Ink.copy(alpha = if (downNext) 0.15f else 0.4f), Offset(center.x - arm, beam), acrossEnd, wide, pathEffect = dash)

    // A chevron at the end of the stroke to draw next, pointing the way.
    val head = 12.dp.toPx()
    val chevron = Path().apply {
        if (downNext) {
            moveTo(downEnd.x - head, downEnd.y - head)
            lineTo(downEnd.x, downEnd.y)
            lineTo(downEnd.x + head, downEnd.y - head)
        } else {
            moveTo(acrossEnd.x - head, acrossEnd.y - head)
            lineTo(acrossEnd.x, acrossEnd.y)
            lineTo(acrossEnd.x - head, acrossEnd.y + head)
        }
    }
    drawPath(chevron, Ink.copy(alpha = 0.45f), style = Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A stroke of light along [stroke], seen at [alpha], its halo [glow] times its usual width. */
private fun DrawScope.light(stroke: List<Touch>, alpha: Float, glow: Float) {
    if (stroke.isEmpty() || alpha <= 0f) return
    val path = Path().apply {
        moveTo(stroke.first().x, stroke.first().y)
        stroke.drop(1).forEach { lineTo(it.x, it.y) }
        if (stroke.size == 1) lineTo(stroke.first().x, stroke.first().y)
    }
    drawPath(path, Ink.copy(alpha = 0.22f * alpha), style = Stroke(18.dp.toPx() * glow, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Ink.copy(alpha = alpha), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
