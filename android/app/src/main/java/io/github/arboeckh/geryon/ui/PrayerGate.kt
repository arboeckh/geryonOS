package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.arboeckh.geryon.prayer.JesusPrayer
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * The threshold of the second tier: the Jesus Prayer under the cross. Each word comes into the
 * light as it is said, and when the last has been heard [onPrayed] opens what is below. Words
 * are only shown for what can't be seen otherwise: a microphone that is missing or won't open.
 *
 * It listens only while [active], that is, while this is the page in view. [header] is the room
 * left at the top for the cross.
 */
@Composable
fun PrayerGate(active: Boolean, onPrayed: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val hearing = rememberPrayerHearing(Unit, active)
    val done = hearing.progress >= JesusPrayer.spoken.size
    val prayed by rememberUpdatedState(onPrayed)
    LaunchedEffect(done, active) {
        if (!done || !active) return@LaunchedEffect
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        // Let the last word come fully into the light.
        delay(1_100)
        prayed()
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(LayerHeader))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            PrayerWords(hearing.progress)
        }
        Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
            when {
                !hearing.granted -> Mend(
                    if (hearing.refused) "Allow the microphone" else "",
                    onClick = { openAppInfo(context, context.packageName) },
                )
                hearing.error != null -> Mend(hearing.error, onClick = hearing.retry)
                else -> Voice(hearing.level, hearing.listening)
            }
        }
    }
}

/** What stands in the voice's place when there is no listening: a microphone to tap. */
@Composable
private fun Mend(words: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(Glyphs.Microphone, "Microphone", onClick, tint = Daybreak.Glow)
        if (words.isNotEmpty()) {
            Text(words, style = MaterialTheme.typography.bodyMedium, color = Daybreak.Glow, textAlign = TextAlign.Center)
        }
    }
}

private val WordStyle = TextStyle(
    fontFamily = Daybreak.Serif,
    fontSize = 38.sp,
    lineHeight = 54.sp,
    shadow = Shadow(Color(0x73785008), Offset(0f, 2f), 8f),
)

@Composable
private fun PrayerWords(progress: Int) {
    Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "Lord Jesus Christ, Son of God, have mercy on me, a sinner." },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var index = 0
        JesusPrayer.lines.forEach { line ->
            Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.forEach { word ->
                    val said = index++ < progress
                    val light by animateFloatAsState(if (said) 1f else 0f, tween(600), label = "word")
                    Text(
                        word,
                        style = WordStyle.copy(
                            shadow = if (said) Shadow(Color(0xFFFFE296), Offset.Zero, 30f * light) else WordStyle.shadow,
                        ),
                        color = lerp(Daybreak.Glow.copy(alpha = 0.46f), Daybreak.Glow, light),
                    )
                }
            }
        }
    }
}

/** Seven strokes of light that stir with the voice, so it's clear the phone is listening. */
@Composable
private fun Voice(level: Float, listening: Boolean) {
    val elapsed by rememberElapsed()
    val voice by animateFloatAsState(level, tween(140), label = "voice")
    val heights = remember { floatArrayOf(10f, 18f, 28f, 36f, 26f, 16f, 9f) }
    Canvas(Modifier.size(80.dp, 56.dp).semantics { contentDescription = if (listening) "Listening" else "Preparing to listen" }) {
        val wide = 3.dp.toPx()
        val gap = 6.dp.toPx()
        var x = (size.width - heights.size * wide - (heights.size - 1) * gap) / 2
        heights.forEachIndexed { i, full ->
            // At rest they only stir; the voice draws them out.
            val stir = abs(sin(elapsed / 420f + i * 0.9f))
            val tall = full.dp.toPx() * if (listening) 0.25f + 0.15f * stir + 0.9f * voice else 0.2f
            drawRoundRect(
                Color(0xFFFFF0C8).copy(alpha = if (listening) 1f else 0.5f),
                topLeft = Offset(x, center.y - tall / 2),
                size = Size(wide, tall),
                cornerRadius = CornerRadius(wide / 2),
            )
            x += wide + gap
        }
    }
}
