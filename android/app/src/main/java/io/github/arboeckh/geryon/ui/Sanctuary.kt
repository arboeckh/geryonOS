package io.github.arboeckh.geryon.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The look of the unlock flow: candlelight on deep night, gold and ivory. Always dark,
 * whatever the system theme, so the three steps (pick, pray, opened) feel like one room.
 */
object Sanctuary {
    val Night = Color(0xFF0B0A10)
    val Dusk = Color(0xFF15131D)
    val Raised = Color(0xFF1F1C29)
    val Gold = Color(0xFFE2B866)
    val GoldBright = Color(0xFFFFE3A6)
    val Ember = Color(0xFFB4642A)
    val Ivory = Color(0xFFF6EEDC)
    val Muted = Color(0xFF9C95A8)
}

@Composable
fun SanctuaryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Sanctuary.Gold,
            onPrimary = Sanctuary.Night,
            secondaryContainer = Color(0xFF3A3020),
            onSecondaryContainer = Sanctuary.GoldBright,
            background = Sanctuary.Night,
            onBackground = Sanctuary.Ivory,
            surface = Sanctuary.Night,
            onSurface = Sanctuary.Ivory,
            surfaceVariant = Sanctuary.Raised,
            onSurfaceVariant = Sanctuary.Muted,
            surfaceContainer = Sanctuary.Dusk,
            surfaceContainerHigh = Sanctuary.Raised,
        ),
        typography = MaterialTheme.typography,
        content = content,
    )
}
