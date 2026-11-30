package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.arboeckh.geryon.R
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DURATION_MS = 4_600

/**
 * After a restore tag: the circle holding the apps turns, breaks and flies apart. Only once it is
 * gone does Christ appear (Doré's Transfiguration). Tap anywhere, or go back, to leave.
 */
@Composable
fun RestoredScreen(targets: List<Target>, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(DURATION_MS, easing = LinearEasing)) }
    LaunchedEffect(Unit) {
        delay((DURATION_MS * 0.5f).toLong())
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    BackHandler(onBack = onDone)

    val t = time.value
    val turn = phase(t, 0f, 0.28f)
    val burst = phase(t, 0.24f, 0.48f)
    val appear = ease(phase(t, 0.48f, 0.76f))
    val words = ease(phase(t, 0.72f, 0.9f))

    Box(
        modifier
            .fillMaxSize()
            .background(Engraved.Paper)
            // Swallows touches meant for the screen underneath.
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close") { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        if (burst < 1f) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = 70f * ease(turn) + 90f * ease(burst)
                        val s = 1f - 0.08f * ease(turn) + 1.5f * burst * burst
                        scaleX = s
                        scaleY = s
                        alpha = 1f - burst
                    },
                contentAlignment = Alignment.Center,
            ) {
                val side = min(maxWidth, maxHeight) * 0.88f
                Canvas(Modifier.size(side)) {
                    val r = size.minDimension / 2
                    drawCircle(Engraved.Ink, r, style = Stroke(3.dp.toPx()))
                    drawCircle(Engraved.Ink, r * 0.93f, style = Stroke(1.dp.toPx()))
                    drawCircle(Engraved.Red, r * 0.56f, style = Stroke(1.5.dp.toPx()))
                    // A seven-pointed star, drawn in one line.
                    val points = List(7) {
                        val a = (it * 2 * PI / 7 - PI / 2).toFloat()
                        center + Offset(cos(a), sin(a)) * (r * 0.56f)
                    }
                    repeat(7) { drawLine(Engraved.Red, points[it], points[(it + 3) % 7], 1.dp.toPx()) }
                }
                val shown = targets.take(PitRim)
                shown.forEachIndexed { i, target ->
                    val a = (i * 2 * PI / shown.size - PI / 2).toFloat()
                    // The icons are thrown further than the lines of the circle.
                    val out = side * (0.375f + 0.35f * burst)
                    TargetIcon(target, 44.dp, Modifier.offset(out * cos(a), out * sin(a)), dimmed = true)
                }
            }
        }

        if (appear > 0f) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Light first: fine rays spreading from where he will stand.
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val reach = size.maxDimension * 0.75f * appear
                        repeat(72) {
                            val a = (it * 2 * PI / 72).toFloat()
                            val dir = Offset(cos(a), sin(a))
                            val inner = size.minDimension * 0.2f
                            drawLine(
                                Engraved.Ink.copy(alpha = if (it % 2 == 0) 0.3f else 0.14f),
                                center + dir * inner,
                                center + dir * (inner + reach),
                                1.dp.toPx(),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .graphicsLayer { alpha = appear }
                            .border(2.dp, Engraved.Ink)
                            .background(Engraved.Paper)
                            .padding(5.dp)
                            .border(1.dp, Engraved.Ink),
                    ) {
                        // The upper part of the plate, where he stands; it draws back as he appears.
                        Box(Modifier.aspectRatio(0.88f).clipToBounds()) {
                            Image(
                                painterResource(R.drawable.dore_transfiguration),
                                contentDescription = "Christ transfigured in light, engraved by Gustave Doré",
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    transformOrigin = TransformOrigin(0.5f, 0.14f)
                                    val s = 1.45f - 0.45f * ease(phase(t, 0.5f, 1f))
                                    scaleX = s
                                    scaleY = s
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.graphicsLayer { alpha = words }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("The circle is broken", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(
                        "And your blocks are back.",
                        style = MaterialTheme.typography.titleMedium,
                        fontStyle = FontStyle.Italic,
                        color = Engraved.Red,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Tap to go on", style = MaterialTheme.typography.bodySmall, color = Engraved.Faded)
                }
            }
        }
    }
}

private fun phase(t: Float, start: Float, end: Float): Float = ((t - start) / (end - start)).coerceIn(0f, 1f)

private fun ease(x: Float): Float = x * x * (3f - 2f * x)

@Preview(heightDp = 800)
@Composable
private fun RestoredPreview() {
    GeryonTheme { RestoredScreen(SampleData.catalog.targets, {}) }
}
