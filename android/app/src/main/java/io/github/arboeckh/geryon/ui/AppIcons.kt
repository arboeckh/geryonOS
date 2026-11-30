package io.github.arboeckh.geryon.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import io.github.arboeckh.geryon.block.Target

/** The first of the target's apps that is installed and can be opened, if any. */
fun installedPackage(context: Context, target: Target): String? =
    target.packages.firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }

/** Opens the target's app, or its website when there's no app on the phone. */
fun openTarget(context: Context, target: Target) {
    val intent = installedPackage(context, target)?.let { context.packageManager.getLaunchIntentForPackage(it) }
        ?: target.domains.firstOrNull()?.let { Intent(Intent.ACTION_VIEW, "https://$it".toUri()) }
        ?: return
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Tile colours for targets without an installed app to take an icon from. */
private val TileColors = mapOf(
    "youtube" to Color(0xFFE0201B),
    "instagram" to Color(0xFFC13584),
    "facebook" to Color(0xFF1877F2),
    "threads" to Color(0xFF2A2A2E),
    "tiktok" to Color(0xFF16A7AF),
    "x" to Color(0xFF2A2A2E),
    "reddit" to Color(0xFFFF4500),
    "snapchat" to Color(0xFFE8C800),
    "linkedin" to Color(0xFF0A66C2),
    "pinterest" to Color(0xFFC8001F),
    "twitch" to Color(0xFF8A44F0),
    "netflix" to Color(0xFFB20710),
)

/**
 * The target's real launcher icon when its app is installed, otherwise a lettered tile.
 * [dimmed] drains the colour, for things that are locked.
 */
@Composable
fun TargetIcon(target: Target, size: Dp, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap: ImageBitmap? = remember(target.id, px) {
        installedPackage(context, target)?.let { pkg ->
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap() }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(size * 0.28f)

    if (bitmap != null) {
        val filter = if (dimmed) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.75f) }) else null
        Image(
            bitmap = bitmap,
            contentDescription = null,
            colorFilter = filter,
            alpha = if (dimmed) 0.85f else 1f,
            modifier = modifier.size(size),
        )
    } else {
        val base = TileColors[target.id] ?: Color(0xFF4B4660)
        val color = if (dimmed) lerp(base, Sanctuary.Raised, 0.22f) else base
        Box(
            modifier
                .size(size)
                .clip(shape)
                .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.14f), lerp(color, Color.Black, 0.28f)))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                target.name.take(1).uppercase(),
                color = Color.White.copy(alpha = if (dimmed) 0.85f else 0.96f),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = with(LocalDensity.current) { (size * 0.46f).toSp() },
            )
        }
    }
}
