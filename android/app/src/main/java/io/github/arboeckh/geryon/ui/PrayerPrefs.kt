package io.github.arboeckh.geryon.ui

import android.content.Context
import androidx.core.content.edit

/** What the unlock flow remembers: the chosen length. */
class PrayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("prayer", Context.MODE_PRIVATE)

    var minutes: Int
        get() = prefs.getInt("minutes", 10)
        set(value) = prefs.edit { putInt("minutes", value) }
}
