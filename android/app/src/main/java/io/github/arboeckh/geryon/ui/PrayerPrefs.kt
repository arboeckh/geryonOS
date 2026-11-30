package io.github.arboeckh.geryon.ui

import android.content.Context
import androidx.core.content.edit

/** What the unlock flow remembers: the chosen length, and how many prayers have been said. */
class PrayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("prayer", Context.MODE_PRIVATE)

    var minutes: Int
        get() = prefs.getInt("minutes", 10)
        set(value) = prefs.edit { putInt("minutes", value) }

    /** Adds one prayer to the rope and returns the new total. */
    fun countPrayer(): Int {
        val total = prefs.getInt("prayers", 0) + 1
        prefs.edit { putInt("prayers", total) }
        return total
    }
}
