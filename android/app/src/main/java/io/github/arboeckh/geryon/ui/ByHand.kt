package io.github.arboeckh.geryon.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/**
 * How far the second tier has been pulled up past its last app, on a device with no tag reader.
 * Pulled to [reach] and let go, it stands in for the unlock tag. The finger has to travel further
 * than the pull it makes, so that it doesn't happen by brushing past the end.
 */
internal class PullPastEnd(private val reach: Float) {
    var pulled by mutableFloatStateOf(0f)
        private set

    val progress: Float get() = (pulled / reach).coerceIn(0f, 1f)

    /** A finger going up past the end ([dy] negative) pulls; going back down gives it up first. Returns what was used. */
    fun drag(dy: Float): Float = when {
        dy < 0f -> {
            pulled = (pulled - dy * RESISTANCE).coerceAtMost(reach * OVERREACH)
            dy
        }
        dy > 0f && pulled > 0f -> {
            val back = minOf(dy, pulled / RESISTANCE)
            pulled = (pulled - back * RESISTANCE).coerceAtLeast(0f)
            back
        }
        else -> 0f
    }

    /** The finger has come off. True if it was pulled far enough. */
    fun release(): Boolean = pulled >= reach

    fun settle(to: Float) {
        pulled = to
    }

    private companion object {
        const val RESISTANCE = 0.5f
        const val OVERREACH = 1.2f
    }
}

/** Reads the leftover of a drag on the apps of the second tier into a [PullPastEnd]. */
@Composable
internal fun rememberPullPastEnd(onReached: () -> Unit): Pair<PullPastEnd, NestedScrollConnection> {
    val reach = with(LocalDensity.current) { 96.dp.toPx() }
    val reached by rememberUpdatedState(onReached)
    return remember(reach) {
        val pull = PullPastEnd(reach)
        pull to object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y > 0f && pull.pulled > 0f) Offset(0f, pull.drag(available.y))
                else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y < 0f) Offset(0f, pull.drag(available.y))
                else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull.pulled == 0f) return Velocity.Zero
                if (pull.release()) reached()
                animate(pull.pulled, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { value, _ -> pull.settle(value) }
                return available
            }
        }
    }
}

/**
 * Under the last app of the second tier, where there is no tag reader: what pulling further does.
 * It rises with the pull, and its rule fills until letting go will open the way down.
 */
@Composable
internal fun WayDownByHand(pull: PullPastEnd, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val full = pull.progress >= 1f
    LaunchedEffect(full) { if (full) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 12.dp)
            // It gives a little with the pull, never so far as to cover the last row.
            .graphicsLayer { translationY = -pull.pulled * 0.25f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OrnamentRule(
            Modifier
                .widthIn(max = 220.dp)
                .graphicsLayer { alpha = 0.35f + 0.65f * pull.progress; scaleX = 0.25f + 0.75f * pull.progress },
            color = Daybreak.DuskInk,
            mark = if (full) Daybreak.Gold else Daybreak.DuskBronze,
        )
        Text(
            if (full) "Let go to take the way down." else "This device can't read tags. Pull up past the end to take the way down.",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = Daybreak.DuskInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp).padding(top = 10.dp, start = 12.dp, end = 12.dp),
        )
    }
}
