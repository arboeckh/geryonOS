package io.github.arboeckh.geryon.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.arboeckh.geryon.R

/**
 * The look of everything above the pit: limewashed stone, charcoal and one gold, round a cross
 * pattée. The further down, the darker the stone; the pit itself keeps the engraved look of [Engraved].
 */
object Daybreak {
    val Ink = Color(0xFF2E2B27)
    /** Names under symbols: quieter than [Ink], still easy to read. */
    val Quiet = Color(0xFF5F5A52)
    val Muted = Color(0xFF8C867C)
    /** The gold, dark enough to read as words. */
    val Bronze = Color(0xFF7D6A45)
    /** The gold of the rings round the cross. */
    val Gold = Color(0xFFB49A68)
    val Page = Color(0xFFF1EDE5)
    /** A shade darker than the page, for what sits in it. */
    val Well = Color(0xFFE4DDD0)
    val Alarm = Color(0xFF9A3412)
    /** The fine line round a symbol. */
    val Hairline = Color(0x292E2B27)

    /** Ink on the darker pages, and the light on them. */
    val DuskInk = Color(0xFF2A2723)
    val DuskBronze = Color(0xFF4A443B)
    val Glow = Color(0xFFFBF8F2)

    /** Home: the page, flat. */
    val Morning: Brush = SolidColor(Page)

    /** Jost, one variable font cut at the weights the pages use. */
    val Sans: FontFamily = FontFamily(
        jost(FontWeight.Light),
        jost(FontWeight.Normal),
        jost(FontWeight.Medium),
        jost(FontWeight.SemiBold),
    )
    val Serif: FontFamily = FontFamily.Serif
}

@OptIn(ExperimentalTextApi::class)
private fun jost(weight: FontWeight) =
    Font(R.font.jost, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Colors = lightColorScheme(
    primary = Daybreak.Bronze,
    onPrimary = Daybreak.Glow,
    secondary = Daybreak.Gold,
    background = Daybreak.Page,
    onBackground = Daybreak.Ink,
    surface = Daybreak.Page,
    onSurface = Daybreak.Ink,
    surfaceVariant = Color(0xFFF7F4EE),
    onSurfaceVariant = Daybreak.Muted,
    surfaceContainer = Color.White,
    outline = Daybreak.Hairline,
    error = Daybreak.Alarm,
)

private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Daybreak.Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type = Typography(
    displayMedium = sans(44, 50, FontWeight.Light),
    headlineSmall = sans(25, 31, FontWeight.Light),
    titleLarge = sans(23, 29, FontWeight.Light),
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
