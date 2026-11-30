package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.delay

/**
 * After the prayer: what was asked for is let up out of the pit, but only as far as the foot of
 * the cross, which has let its shaft down to meet it. There it stays for its time, the orb under
 * the cross. The cross itself is drawn by the prayer page, which this lies over; [top] is where
 * its shaft ends. With [error] nothing is let up; the page gives the reason.
 */
@Composable
fun RisenScreen(
    target: Target,
    minutes: Int,
    error: String?,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    top: Dp = 328.dp,
    medal: Dp = 150.dp,
) {
    val view = LocalView.current
    val elapsed by rememberElapsed()
    LaunchedEffect(Unit) {
        if (error != null) return@LaunchedEffect
        // Felt at the moment it comes up against the cross.
        delay(1_350)
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    val type = MaterialTheme.typography

    Column(
        modifier.fillMaxSize().padding(horizontal = 28.dp).padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(top))
        Medallion(
            blood = if (error == null) 1f else 0f,
            timeLeft = if (error == null) 1f else 0f,
            modifier = Modifier
                .size(medal)
                .graphicsLayer {
                    // Up from below, slowing, until the foot of the cross stops it.
                    val rise = easeOut(phase(elapsed, 450f, 1_450f), 3f)
                    translationY = (1f - rise) * 260.dp.toPx()
                    alpha = phase(elapsed, 450f, 800f)
                },
        ) { size -> TargetIcon(target, size * 0.64f, dimmed = error != null) }
        Spacer(Modifier.height(24.dp))
        Column(
            Modifier.graphicsLayer {
                val p = easeOut(phase(elapsed, 1_400f, 2_100f), 3f)
                alpha = p
                translationY = (1f - p) * 14.dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                error ?: "${target.name} is risen",
                style = type.headlineMedium,
                textAlign = TextAlign.Center,
            )
            if (error == null) {
                OrnamentRule(Modifier.padding(vertical = 10.dp).widthIn(max = 200.dp))
                Text(
                    "for ${formatMinutes(minutes)}, and no longer",
                    style = type.titleMedium,
                    fontStyle = FontStyle.Italic,
                    color = Engraved.Red,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column(
            Modifier.graphicsLayer { alpha = phase(elapsed, 1_900f, 2_500f) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (error == null) InkButton("Open ${target.name}", onOpen, Modifier.fillMaxWidth())
            QuietButton("Done", onDone)
        }
    }
}

@Preview(heightDp = 760)
@Composable
private fun RisenPreview() {
    GeryonTheme {
        Box(
            Modifier.paper(Engraved.Bone).drawBehind {
                drawCross(Offset(center.x, 150.dp.toPx()), glory = 1f, staff = (178.dp - CrossFoot - 5.5.dp).toPx())
            },
        ) { RisenScreen(SampleData.catalog.targets[0], 10, null, {}, {}) }
    }
}
