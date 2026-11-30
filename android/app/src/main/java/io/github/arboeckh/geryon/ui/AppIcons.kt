package io.github.arboeckh.geryon.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import io.github.arboeckh.geryon.R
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

/** geryon's own, slightly demonic, take on each catalogue app's icon (sources in design/icons). */
private val GeryonArt = mapOf(
    "youtube" to R.drawable.app_youtube,
    "instagram" to R.drawable.app_instagram,
    "facebook" to R.drawable.app_facebook,
    "threads" to R.drawable.app_threads,
    "tiktok" to R.drawable.app_tiktok,
    "x" to R.drawable.app_x,
    "reddit" to R.drawable.app_reddit,
    "snapchat" to R.drawable.app_snapchat,
    "linkedin" to R.drawable.app_linkedin,
    "pinterest" to R.drawable.app_pinterest,
    "twitch" to R.drawable.app_twitch,
    "netflix" to R.drawable.app_netflix,
)

/** Black and white, weighted towards red so a dark red mark on black (Netflix) doesn't vanish. */
private val PrintedInInk = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.55f, 0.35f, 0.10f, 0f, 12f,
            0.55f, 0.35f, 0.10f, 0f, 12f,
            0.55f, 0.35f, 0.10f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

/**
 * geryon's drawing of the target; for targets it has none for, the installed app's launcher icon,
 * else a lettered disc. [dimmed] prints it in black and white, for things that are held.
 */
@Composable
fun TargetIcon(target: Target, size: Dp, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val art = GeryonArt[target.id]
    val bitmap: ImageBitmap? = remember(target.id, px, art) {
        if (art != null) return@remember null
        installedPackage(context, target)?.let { pkg ->
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap() }.getOrNull()
        }
    }
    val filter = if (dimmed) PrintedInInk else null

    when {
        art != null -> Image(painterResource(art), contentDescription = null, colorFilter = filter, modifier = modifier.size(size))
        bitmap != null -> Image(bitmap, contentDescription = null, colorFilter = filter, modifier = modifier.size(size))
        else -> Box(
            modifier.size(size).clip(CircleShape).background(if (dimmed) Engraved.Faded else Engraved.Red),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                target.name.take(1).uppercase(),
                color = Engraved.Bone,
                fontFamily = Engraved.SmallCaps,
                fontSize = with(LocalDensity.current) { (size * 0.52f).toSp() },
            )
        }
    }
}
