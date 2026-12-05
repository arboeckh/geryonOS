package io.github.arboeckh.geryon.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The stone and the cross as the phone's own wallpaper, so the lock screen looks like home. It is
 * set behind home too, which geryon covers but recent apps show. The system can't draw its own
 * colours from it (the stone is too grey, the gold too thin, so it falls back to blue); the README
 * says how to give it the gold.
 */
object StoneWallpaper {
    private const val PREFS = "wallpaper"
    private const val KEY_ID = "id"
    private const val KEY_DRAWING = "drawing"

    /** Raise it whenever [draw] changes, so the wards page offers the new one. */
    private const val DRAWING = 2

    /** Whether the lock screen still shows the stone geryon set. */
    fun isSet(context: Context): Boolean {
        val prefs = prefs(context)
        val ours = prefs.getInt(KEY_ID, -1)
        if (ours < 0 || prefs.getInt(KEY_DRAWING, 0) != DRAWING) return false
        return runCatching {
            val wallpapers = WallpaperManager.getInstance(context)
            val lock = wallpapers.getWallpaperId(WallpaperManager.FLAG_LOCK)
            // A lock screen without its own wallpaper shows the one behind home.
            lock == ours || (lock < 0 && wallpapers.getWallpaperId(WallpaperManager.FLAG_SYSTEM) == ours)
        }.getOrDefault(false)
    }

    /** Sets the stone on the lock screen and behind home; true if it took. */
    suspend fun set(context: Context): Boolean = withContext(Dispatchers.Default) {
        runCatching {
            val which = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            val id = WallpaperManager.getInstance(context).setBitmap(draw(context), null, true, which)
            if (id > 0) prefs(context).edit { putInt(KEY_ID, id).putInt(KEY_DRAWING, DRAWING) }
            id > 0
        }.getOrDefault(false)
    }

    /** The stone the size of the whole screen, with the cross in the middle. */
    fun draw(context: Context): Bitmap {
        val (width, height) = screenSize(context)
        val density = Density(context)
        val image = ImageBitmap(width, height)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(width.toFloat(), height.toFloat())) {
            drawRect(Daybreak.Page)
            // Between the lock screen's clock and the place for a finger below it.
            val disc = minOf(width * 0.5f, with(density) { 210.dp.toPx() })
            drawCross(Offset(width / 2f, height * 0.49f), disc, Light.Day, crossPath())
        }
        return image.asAndroidBitmap()
    }

    private fun screenSize(context: Context): Pair<Int, Int> {
        val windows = context.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windows.maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windows.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
