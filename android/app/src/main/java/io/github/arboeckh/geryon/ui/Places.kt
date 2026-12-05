package io.github.arboeckh.geryon.ui

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.net.toUri

/**
 * One of the three places at home. It opens the first of its Catholic [apps] that is on the
 * phone, best first, else its [site] in the browser.
 */
class Place(val name: String, val glyph: ImageVector, val apps: List<String>, val site: String) {
    /** The app this place opens, given what is on the phone; null means the site. */
    fun chosen(installed: (String) -> Boolean): String? = apps.firstOrNull(installed)
}

object Places {
    val DailyPrayer = Place(
        "Daily Prayer",
        Glyphs.Candle,
        listOf(
            "com.universalis.android.universalis", // Universalis: the Liturgy of the Hours, offline
            "com.netguru.ibreviary", // iBreviary
            "com.surgeworks.divineoffice", // Divine Office
            "com.aycka.apps.MassReadings", // Laudate
            "app.hallow.android", // Hallow
        ),
        "https://universalis.com/",
    )

    val ChurchFathers = Place(
        "Church Fathers",
        Glyphs.Father,
        listOf(
            "com.catena", // Catena: the Fathers on every verse
            "com.magisterium.app", // Magisterium AI
            "com.logos.androidverbum", // Verbum
        ),
        "https://www.newadvent.org/fathers/",
    )

    val Bible = Place(
        "Bible",
        Glyphs.Bible,
        listOf(
            "revised.standard.version.catholic.edition", // RSV-CE
            "com.logos.androidverbum", // Verbum
            "com.sirma.mobile.bible.android", // YouVersion
        ),
        "https://bible.usccb.org/",
    )

    val All = listOf(DailyPrayer, ChurchFathers, Bible)
}

/** Opens the place's app, or its site. */
fun openPlace(context: Context, place: Place) {
    val pm = context.packageManager
    val intent = place.chosen { pm.getLaunchIntentForPackage(it) != null }?.let { pm.getLaunchIntentForPackage(it) }
        ?: Intent(Intent.ACTION_VIEW, place.site.toUri())
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
