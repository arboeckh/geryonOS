package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import io.github.arboeckh.geryon.R
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// When things happen, in milliseconds from the tag being tapped.
private const val FIRST_FALL = 350f
private const val FALL_GAP = 90f
private const val FALL = 850f
private const val LIGHT = 1_750f
private const val WHITE = 2_750f
private const val CLEAR = 4_000f

/** Where Christ stands in Doré's plate, as a share of its width and height. */
private val Figure = Offset(0.515f, 0.16f)

/** How much taller than wide the arch the plate is shown in is. */
private const val ARCH_ASPECT = 0.64f

/**
 * After a restore tag. The circle spins up and the apps are cast down into it, one after
 * another; then light breaks out of the well and takes the whole page. As the eye recovers,
 * Christ transfigured (Doré) stands in an arch, the light still coming off him.
 * Tap anywhere, or go back, to leave.
 */
@Composable
fun RestoredScreen(targets: List<Target>, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val elapsed by rememberElapsed()
    val plate = ImageBitmap.imageResource(R.drawable.dore_transfiguration)
    val shown = remember(targets) { targets.take(PitRim) }
    BackHandler(onBack = onDone)

    // Each fall is felt, and so is the light.
    LaunchedEffect(shown.size) {
        delay(FIRST_FALL.toLong())
        repeat(shown.size) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            delay(FALL_GAP.toLong())
        }
    }
    LaunchedEffect(Unit) {
        delay(LIGHT.toLong())
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = phase(elapsed, 0f, 220f) }
            .paper()
            // Swallows touches meant for the screen underneath.
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close") { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        val archHeight = min(maxHeight * 0.56f, maxWidth * 0.82f / ARCH_ASPECT)
        // The arch and the words under it sit in the middle of the page.
        val archTop = max((maxHeight - archHeight - 150.dp) / 2, 56.dp)
        val side = min(maxWidth, maxHeight) * 0.9f
        val icon = min(56.dp, side * (2f * PI.toFloat() * PitShape.Rim / 2 / shown.size.coerceAtLeast(1) * 0.8f))

        // The plate, under everything until the light has passed.
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = "Christ transfigured in light, engraved by Gustave Doré" },
        ) {
            if (elapsed < WHITE) return@Canvas
            val h = archHeight.toPx()
            val w = h * ARCH_ASPECT
            val arch = Rect(Offset((size.width - w) / 2, archTop.toPx()), Size(w, h))
            drawPlate(plate, arch, elapsed)
        }

        // The circle, turning faster and faster.
        val turning by remember { derivedStateOf { elapsed < WHITE } }
        if (turning) {
            Box(
                Modifier.size(side).graphicsLayer {
                    val s = 1f + 0.55f * easeIn(phase(elapsed, 1_400f, WHITE), 2f)
                    scaleX = s
                    scaleY = s
                },
                contentAlignment = Alignment.Center,
            ) {
                PitCanvas(Modifier.fillMaxSize()) { paths ->
                    val angle = spin(elapsed)
                    rotate(angle) {
                        drawPit(
                            paths,
                            limbTurn = -1.5f * angle,
                            ink = 1f - phase(elapsed, 2_150f, 2_650f),
                            ledgeTurn = { k -> 0.15f * k * angle },
                        )
                    }
                }
                shown.forEachIndexed { i, target ->
                    Medallion(
                        blood = 0f,
                        modifier = Modifier.size(icon).graphicsLayer {
                            // Round with the circle, then in and down the well.
                            val fall = easeIn(phase(elapsed, FIRST_FALL + i * FALL_GAP, FIRST_FALL + i * FALL_GAP + FALL), 2.2f)
                            val a = (i * 2 * PI / shown.size - PI / 2).toFloat() + (spin(elapsed) + 110f * fall) * PI.toFloat() / 180f
                            val r = side.toPx() * PitShape.Rim / 2 * (1f - fall)
                            translationX = r * cos(a)
                            translationY = r * sin(a)
                            val s = 1f - 0.85f * fall
                            scaleX = s
                            scaleY = s
                            alpha = 1f - phase(fall, 0.72f, 1f)
                        },
                    ) { size -> TargetIcon(target, size * 0.68f, dimmed = true) }
                }
            }
        }

        // The light: out of the well until it is everything, then slowly bearable.
        Canvas(Modifier.fillMaxSize()) {
            if (elapsed < LIGHT || elapsed > CLEAR) return@Canvas
            val reach = hypot(size.width, size.height) * 0.75f
            if (elapsed < WHITE) {
                val p = phase(elapsed, LIGHT, WHITE)
                val r = reach * easeIn(p, 2.2f)
                drawRays(center, r * 0.5f, r * 1.9f, Engraved.Bone.copy(alpha = 0.9f), count = 72, turn = elapsed * 0.02f, stroke = 2.dp.toPx())
                drawCircle(
                    Brush.radialGradient(0f to Engraved.Bone, 0.62f to Engraved.Bone, 1f to Engraved.Bone.copy(alpha = 0f), center = center, radius = r.coerceAtLeast(1f)),
                    r,
                )
                // By the end there is nothing else.
                drawRect(Engraved.Bone.copy(alpha = easeIn(phase(p, 0.6f, 1f), 2f)))
            } else {
                drawRect(Engraved.Bone.copy(alpha = 1f - easeInOut(phase(elapsed, WHITE, CLEAR))))
            }
        }

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = archTop + archHeight + 26.dp)
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    val p = easeOut(phase(elapsed, 4_700f, 5_600f), 3f)
                    alpha = p
                    translationY = (1f - p) * 16.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("The circle is broken", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            OrnamentRule(Modifier.padding(vertical = 10.dp).widthIn(max = 220.dp))
            Text(
                "All is cast down, and locked again.",
                style = MaterialTheme.typography.titleMedium,
                fontStyle = FontStyle.Italic,
                color = Engraved.Red,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Tap to go on",
                style = MaterialTheme.typography.labelSmall,
                color = Engraved.Faded,
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = phase(elapsed, 6_400f, 7_200f) },
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** How far round the circle has turned, in degrees: slowly at first, then it keeps its speed. */
private fun spin(t: Float): Float = 200f * easeIn(phase(t, 0f, 2_200f), 2f) + 0.18f * (t - 2_200f).coerceAtLeast(0f)

/** A canvas that builds the pit's strokes for its size once and hands them to [draw]. */
@Composable
private fun PitCanvas(modifier: Modifier = Modifier, draw: DrawScope.(PitPaths) -> Unit) {
    val cache = remember { arrayOfNulls<PitPaths>(1) }
    Canvas(modifier) {
        val radius = size.minDimension / 2
        val paths = cache[0]?.takeIf { it.radius == radius } ?: PitPaths(radius).also { cache[0] = it }
        draw(paths)
    }
}

/**
 * Doré's plate, printed onto the page inside [arch]. It starts close on the figure and blown out
 * by the light (only the darkest masses show), then the tones come back as it draws away.
 */
private fun DrawScope.drawPlate(plate: ImageBitmap, arch: Rect, elapsed: Float) {
    val since = elapsed - WHITE
    val window = archPath(arch)
    val frame = phase(since, 500f, 1_500f)

    // Drawing back from the figure, and after that only breathing.
    val zoom = mix(1.75f, 1f, easeOut(phase(since, 0f, 5_600f), 3f)) + 0.012f * sin(since / 4_200f)
    val height = arch.height * zoom
    val width = height * plate.width / plate.height
    // The figure stays where it is in the arch; the plate's top never comes below the arch's.
    val figureY = arch.top + (Figure.y * height).coerceAtMost(arch.height * 0.3f)
    val figure = Offset(arch.center.x, figureY)
    val left = figure.x - Figure.x * width
    val top = figure.y - Figure.y * height

    // Light coming off him across the whole page, behind the arch.
    drawRays(
        origin = figure,
        inner = arch.width * 0.3f,
        // A glory round the head of the arch: gone before it reaches the words under it.
        outer = arch.width * 1.3f,
        color = Engraved.Ink.copy(alpha = 0.55f),
        count = 144,
        turn = since / 1_000f * 0.9f,
        reach = easeOut(phase(since, 300f, 2_600f), 3f),
    )

    drawPath(window, Engraved.Paper)
    clipPath(window) {
        // Exposure: at first everything but the deepest black is burnt out to white.
        val gain = 1f / mix(0.1f, 1f, easeOut(phase(since, 0f, 2_400f), 2f))
        val exposure = ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    gain, 0f, 0f, 0f, 0f,
                    0f, gain, 0f, 0f, 0f,
                    0f, 0f, gain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        withTransform({
            translate(left, top)
            scale(width / plate.width, height / plate.height, Offset.Zero)
        }) {
            drawImage(
                plate,
                dstSize = IntSize(plate.width, plate.height),
                colorFilter = exposure,
                blendMode = BlendMode.Multiply,
                filterQuality = FilterQuality.High,
            )
        }

        // He is still the brightest thing in it: a glow that breathes, and rays that turn.
        val breath = 0.5f + 0.5f * sin(since / 1_500f)
        val glow = arch.width * 0.42f
        drawCircle(
            Brush.radialGradient(
                0f to Engraved.Bone.copy(alpha = 0.2f + 0.12f * breath),
                1f to Engraved.Bone.copy(alpha = 0f),
                center = figure,
                radius = glow,
            ),
            glow,
            figure,
            blendMode = BlendMode.Screen,
        )
        drawRays(
            origin = figure,
            inner = arch.width * 0.07f,
            outer = arch.width * 0.62f,
            color = Engraved.Bone.copy(alpha = 0.16f + 0.08f * breath),
            count = 60,
            turn = -since / 1_000f * 1.6f,
            stroke = 0.75.dp.toPx(),
        )
    }

    // The frame: a heavy line, a fine one outside it, and a lozenge at the crown.
    if (frame > 0f) {
        val line = Engraved.Ink.copy(alpha = frame)
        drawPath(window, line, style = Stroke(2.5.dp.toPx()))
        val out = 6.dp.toPx()
        drawPath(archPath(Rect(arch.left - out, arch.top - out, arch.right + out, arch.bottom + out)), line, style = Stroke(1.dp.toPx()))
        drawLozenge(Offset(arch.center.x, arch.top - out - 9.dp.toPx()), 4.dp.toPx(), Engraved.Red.copy(alpha = frame))
    }
}

@Preview(heightDp = 860)
@Composable
private fun RestoredPreview() {
    GeryonTheme { RestoredScreen(SampleData.catalog.targets, {}) }
}
