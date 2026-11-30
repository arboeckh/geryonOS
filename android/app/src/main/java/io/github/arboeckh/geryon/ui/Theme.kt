package io.github.arboeckh.geryon.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.arboeckh.geryon.R

/** The look of the whole app: a page of engravings. Black ink on old paper, with red rubrics. */
object Engraved {
    val Paper = Color(0xFFDDD6C6)
    /** A slightly worn patch of the page, for fields and dialogs. */
    val Worn = Color(0xFFD3CBB8)
    val Ink = Color(0xFF17130F)
    val Faded = Color(0xFF4A4238)
    val Red = Color(0xFF8C1710)
    val Bone = Color(0xFFF5EFE0)
    /** The bottom of the pit. */
    val Pitch = Color(0xFF070605)

    /** IM Fell English: type cut in the 1670s. */
    val Fell = FontFamily(
        Font(R.font.fell_regular, FontWeight.Normal),
        Font(R.font.fell_italic, FontWeight.Normal, FontStyle.Italic),
    )
    val SmallCaps = FontFamily(Font(R.font.fell_sc, FontWeight.Normal))
}

private val Colors = lightColorScheme(
    primary = Engraved.Ink,
    onPrimary = Engraved.Bone,
    primaryContainer = Engraved.Worn,
    onPrimaryContainer = Engraved.Ink,
    secondary = Engraved.Red,
    onSecondary = Engraved.Bone,
    secondaryContainer = Engraved.Ink,
    onSecondaryContainer = Engraved.Bone,
    tertiary = Engraved.Red,
    onTertiary = Engraved.Bone,
    background = Engraved.Paper,
    onBackground = Engraved.Ink,
    surface = Engraved.Paper,
    onSurface = Engraved.Ink,
    surfaceVariant = Engraved.Worn,
    onSurfaceVariant = Engraved.Faded,
    surfaceContainerLowest = Engraved.Paper,
    surfaceContainerLow = Engraved.Paper,
    surfaceContainer = Engraved.Worn,
    surfaceContainerHigh = Engraved.Worn,
    surfaceContainerHighest = Engraved.Worn,
    inverseSurface = Engraved.Ink,
    inverseOnSurface = Engraved.Bone,
    inversePrimary = Engraved.Bone,
    outline = Engraved.Ink,
    outlineVariant = Engraved.Faded,
    error = Engraved.Red,
    onError = Engraved.Bone,
    errorContainer = Engraved.Red,
    onErrorContainer = Engraved.Bone,
)

private fun fell(size: Int, line: Int = size + 6) =
    TextStyle(fontFamily = Engraved.Fell, fontSize = size.sp, lineHeight = line.sp)

// Small capitals are letterspaced, as a printer would set them.
private fun caps(size: Int, line: Int = size + 6) =
    TextStyle(fontFamily = Engraved.SmallCaps, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (size * 0.07f).sp)

// Fell runs small, so everything sits a size or two above Material's defaults.
private val Type = Typography(
    displayLarge = caps(52),
    displayMedium = caps(44),
    displaySmall = caps(38),
    headlineLarge = fell(34, 40),
    headlineMedium = fell(30, 36),
    headlineSmall = fell(26, 32),
    titleLarge = caps(26),
    titleMedium = fell(22, 28),
    titleSmall = fell(20, 26),
    bodyLarge = fell(19, 25),
    bodyMedium = fell(17, 22),
    bodySmall = fell(15, 20),
    labelLarge = caps(18, 22),
    labelMedium = caps(15, 18),
    labelSmall = caps(13, 16),
)

/** Plates have square corners. */
private val Square = RoundedCornerShape(0.dp)

@Composable
fun GeryonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = Type,
        shapes = Shapes(extraSmall = Square, small = Square, medium = Square, large = Square, extraLarge = Square),
        content = content,
    )
}
