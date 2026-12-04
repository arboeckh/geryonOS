package io.github.arboeckh.geryon.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The look of everything above the pit: daylight round a cross. The further down, the dimmer the
 * page; the pit itself keeps the engraved look of [Engraved].
 */
object Daybreak {
    val Ink = Color(0xFF2A1F0E)
    val Muted = Color(0xFF6E5F42)
    /** The gold-brown the symbols are cut in. */
    val Bronze = Color(0xFF664A14)
    val Gold = Color(0xFFB0842A)
    val Page = Color(0xFFFBF6EA)
    val Alarm = Color(0xFF9A3412)

    /** Ink on the darker pages, and the light on them. */
    val DuskInk = Color(0xFF241908)
    val DuskBronze = Color(0xFF43300C)
    val Glow = Color(0xFFFFFDF6)

    /** Home: the brightest page. */
    val Morning = Brush.verticalGradient(listOf(Color(0xFFFDFBF6), Color(0xFFF8F0DE)))
    /** Where the prayer is said, between the first tier and the second. */
    val Threshold = Brush.verticalGradient(0f to Color(0xFFBDA578), 0.45f to Color(0xFF937B52), 1f to Color(0xFF6E5B3D))
    /** The second tier. */
    val Evening = Brush.verticalGradient(0f to Color(0xFFD2BF99), 0.55f to Color(0xFFBCA57B), 1f to Color(0xFFAA936A))

    // The phone's own faces. Bundled ones would be swapped in here.
    val Sans: FontFamily = FontFamily.SansSerif
    val Serif: FontFamily = FontFamily.Serif
}

private val Colors = lightColorScheme(
    primary = Daybreak.Bronze,
    onPrimary = Daybreak.Glow,
    secondary = Daybreak.Gold,
    background = Daybreak.Page,
    onBackground = Daybreak.Ink,
    surface = Daybreak.Page,
    onSurface = Daybreak.Ink,
    surfaceVariant = Color.White,
    onSurfaceVariant = Daybreak.Muted,
    surfaceContainer = Color.White,
    outline = Daybreak.Gold,
    error = Daybreak.Alarm,
)

private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Daybreak.Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type = Typography(
    displayMedium = sans(44, 50, FontWeight.Light),
    headlineSmall = TextStyle(fontFamily = Daybreak.Serif, fontSize = 26.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = Daybreak.Serif, fontSize = 24.sp, lineHeight = 30.sp),
    titleMedium = sans(17, 23, FontWeight.Medium),
    bodyLarge = sans(16, 22),
    bodyMedium = sans(14, 20),
    bodySmall = sans(13, 17),
    labelLarge = sans(15, 20, FontWeight.Medium),
    labelMedium = sans(13, 17, FontWeight.Medium),
    labelSmall = sans(12, 15),
)

@Composable
fun DaybreakTheme(content: @Composable () -> Unit) {
    val soft = RoundedCornerShape(22.dp)
    MaterialTheme(
        colorScheme = Colors,
        typography = Type,
        shapes = Shapes(extraSmall = RoundedCornerShape(14.dp), small = soft, medium = soft, large = soft, extraLarge = soft),
        content = content,
    )
}
