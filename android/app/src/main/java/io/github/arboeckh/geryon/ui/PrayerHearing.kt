package io.github.arboeckh.geryon.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.arboeckh.geryon.prayer.PrayerFollower
import io.github.arboeckh.geryon.prayer.listenForPrayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch

/** How the listening for one prayer stands. */
class PrayerHearing(
    /** Words of the prayer heard so far. */
    val progress: Int,
    /** How loud it is just now, 0..1. */
    val level: Float,
    val listening: Boolean,
    val granted: Boolean,
    /** The microphone was asked for and not given. */
    val refused: Boolean,
    val error: String?,
    val retry: () -> Unit,
)

/**
 * Follows the prayer about [key] on the microphone while [active] and the app is in front, asking
 * for the microphone if need be. The screen is kept on meanwhile.
 */
@Composable
fun rememberPrayerHearing(key: Any, active: Boolean): PrayerHearing {
    val context = LocalContext.current
    val view = LocalView.current
    val follower = remember(key) { PrayerFollower() }
    var progress by remember(key) { mutableIntStateOf(0) }
    var level by remember { mutableFloatStateOf(0f) }
    var listening by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    fun micGranted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(micGranted()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        refused = !it
    }
    LaunchedEffect(active) { if (active && !micGranted()) ask.launch(Manifest.permission.RECORD_AUDIO) }

    DisposableEffect(active) {
        if (active) view.keepScreenOn = true
        onDispose { if (active) view.keepScreenOn = false }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, key, granted, active, attempt) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // The permission may have been given in system settings while we were away.
            if (!micGranted()) return@repeatOnLifecycle
            granted = true
            error = null
            try {
                listenForPrayer(context, follower)
                    .catch {
                        if (it is CancellationException) throw it
                        Log.e("PrayerHearing", "Listening failed", it)
                        error = it.message ?: "Couldn't listen"
                    }
                    .collect {
                        listening = true
                        level = it.level
                        if (it.progress > progress) {
                            progress = it.progress
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
            } finally {
                listening = false
                level = 0f
            }
        }
    }

    return PrayerHearing(progress, level, listening, granted, refused, error) { attempt++ }
}
