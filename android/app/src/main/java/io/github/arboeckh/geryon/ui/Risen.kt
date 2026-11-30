package io.github.arboeckh.geryon.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.arboeckh.geryon.block.Target

/**
 * After the prayer: what was asked for comes up out of the pit. Deliberately plain, with nothing
 * to collect or celebrate; it says what is open and for how long.
 */
@Composable
fun RisenScreen(
    target: Target,
    minutes: Int,
    error: String?,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    Column(
        modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .graphicsLayer {
                    alpha = rise.value
                    translationY = (1f - rise.value) * 180f
                }
                .size(168.dp)
                .clip(CircleShape)
                .background(if (error == null) Engraved.Red else Engraved.Paper)
                .border(3.dp, Engraved.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            TargetIcon(target, 112.dp, dimmed = error != null)
        }
        Spacer(Modifier.height(28.dp))
        Text(
            error ?: "${target.name} is risen",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        if (error == null) {
            Text(
                "for ${formatMinutes(minutes)}",
                style = MaterialTheme.typography.titleMedium,
                fontStyle = FontStyle.Italic,
                color = Engraved.Red,
            )
        }
        Spacer(Modifier.weight(1f))
        if (error == null) InkButton("Open ${target.name}", onOpen, Modifier.fillMaxWidth())
        TextButton(onClick = onDone) { Text("Done") }
    }
}

@Preview(heightDp = 760)
@Composable
private fun RisenPreview() {
    GeryonTheme { RisenScreen(SampleData.catalog.targets[0], 10, null, {}, {}) }
}
