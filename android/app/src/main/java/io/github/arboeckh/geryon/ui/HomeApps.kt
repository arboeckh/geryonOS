package io.github.arboeckh.geryon.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import io.github.arboeckh.geryon.block.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * An app of the first two tiers, shown by its own launcher icon toned into the page's gold
 * ([toned]). [whole] is an adaptive icon drawn edge to edge, for the tile to give it its shape.
 */
class HomeApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap? = null,
    val whole: Boolean = false,
)

/** Every app on the phone that can be opened and isn't held, by name. Reads icons: slow. */
suspend fun loadHomeApps(context: Context, catalog: Catalog, iconPx: Int): List<HomeApp> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val launchers = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    val byPackage = launchers.associateBy { it.activityInfo.packageName }
    val held = catalog.targets.flatMapTo(HashSet()) { it.packages }
    goodPackages(byPackage.keys, held, context.packageName).mapNotNull { pkg ->
        val info = byPackage.getValue(pkg)
        runCatching {
            val drawable = info.loadIcon(pm)
            HomeApp(pkg, info.loadLabel(pm).toString(), toned(drawable, iconPx), whole = drawable is AdaptiveIconDrawable)
        }.getOrNull()
    }.sortedBy { it.label.lowercase() }
}

/**
 * The app's icon as it is, its colours mapped onto the page's: shadows to [Daybreak.Ink]'s
 * bronze, the middle to [Daybreak.Gold], light to the page. An adaptive icon is drawn without the
 * launcher's mask, cropped to the part a launcher shows, so every tile can share one shape.
 */
private fun toned(drawable: Drawable, px: Int): ImageBitmap {
    val bitmap = if (drawable is AdaptiveIconDrawable) {
        createBitmap(px, px).also { out ->
            // The layers are 108 units square, of which the middle 72 are seen.
            val over = px / 4
            val canvas = android.graphics.Canvas(out)
            listOfNotNull(drawable.background, drawable.foreground).forEach {
                it.setBounds(-over, -over, px + over, px + over)
                it.draw(canvas)
            }
        }
    } else {
        drawable.toBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888).copy(android.graphics.Bitmap.Config.ARGB_8888, true)
    }
    val pixels = IntArray(px * px)
    bitmap.getPixels(pixels, 0, px, 0, 0, px, px)
    for (i in pixels.indices) pixels[i] = tone(pixels[i])
    bitmap.setPixels(pixels, 0, px, 0, 0, px, px)
    return bitmap.asImageBitmap()
}

private val ToneShadow = intArrayOf(0x4A, 0x34, 0x12)
private val ToneMiddle = intArrayOf(0xB8, 0x8C, 0x34)
private val ToneLight = intArrayOf(0xFC, 0xF5, 0xE4)

/** One pixel of [toned]: its lightness, read off the three tones. Transparency is kept. */
internal fun tone(argb: Int): Int {
    val a = argb ushr 24
    if (a == 0) return 0
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val l = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    val (from, to, t) = if (l < 0.5f) Triple(ToneShadow, ToneMiddle, l * 2) else Triple(ToneMiddle, ToneLight, (l - 0.5f) * 2)
    fun mix(c: Int) = (from[c] + (to[c] - from[c]) * t).toInt().coerceIn(0, 255)
    return (a shl 24) or (mix(0) shl 16) or (mix(1) shl 8) or mix(2)
}

/** The parts a phone's apps play. */
private enum class Role(val basic: Boolean) {
    Phone(true),
    Messages(true),
    Camera(true),
    Contacts(true),
    Clock(true),
    Calendar(true),
    Maps(true),
    Photos(true),
    Calculator(true),
    Settings(true),
    Mail(false),
    Browser(false),
    Store(false),
}

private fun main(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)

private fun asks(role: Role): Intent = when (role) {
    Role.Phone -> Intent(Intent.ACTION_DIAL)
    Role.Messages -> main(Intent.CATEGORY_APP_MESSAGING)
    Role.Camera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    Role.Contacts -> main(Intent.CATEGORY_APP_CONTACTS)
    Role.Clock -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
    Role.Calendar -> main(Intent.CATEGORY_APP_CALENDAR)
    Role.Maps -> main(Intent.CATEGORY_APP_MAPS)
    Role.Photos -> main(Intent.CATEGORY_APP_GALLERY)
    Role.Calculator -> main(Intent.CATEGORY_APP_CALCULATOR)
    Role.Settings -> Intent(Settings.ACTION_SETTINGS)
    Role.Mail -> main(Intent.CATEGORY_APP_EMAIL)
    Role.Browser -> main(Intent.CATEGORY_APP_BROWSER)
    Role.Store -> main(Intent.CATEGORY_APP_MARKET)
}

/** For each role, the one app among [good] that plays it on this phone. */
private fun rolePackages(context: Context, good: Set<String>): Map<String, Role> {
    val pm = context.packageManager
    val found = LinkedHashMap<String, Role>()
    // The apps the user has already made the phone's own come first.
    val own = mapOf(
        Role.Phone to runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull(),
        Role.Messages to runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
    )
    Role.entries.forEach { role ->
        runCatching {
            val intent = asks(role)
            val chosen = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            val able = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
            (listOfNotNull(own[role], chosen) + able).firstOrNull { it in good && it !in found }?.let { found[it] = role }
        }
    }
    return found
}

/** Where the first tier starts on this phone, among [good]: see [startingFirstTier]. */
suspend fun defaultFirstTier(context: Context, good: Set<String>, kept: Set<String>?): Set<String> =
    withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val basics = rolePackages(context, good).filterValues { it.basic }.keys
        // Anything that answers as mail, a browser or a store, not only the chosen one.
        val errands = Role.entries.filterNot { it.basic }.flatMapTo(HashSet()) { role ->
            runCatching { pm.queryIntentActivities(asks(role), 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        }
        startingFirstTier(kept, basics, Messengers.filterTo(LinkedHashSet()) { it in good }, errands)
    }

/** Which apps are in the first tier. Null until the user, or [defaultFirstTier], has chosen. */
class HomePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    var firstTier: Set<String>?
        get() = prefs.getStringSet(FIRST, null)?.toSet()
        set(value) = prefs.edit { putStringSet(FIRST, value) }

    /** What the earlier home page kept, if this phone had one. */
    val kept: Set<String>? get() = prefs.getStringSet("kept", null)?.toSet()

    private companion object {
        const val FIRST = "first-tier"
    }
}

fun openApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The system's page about an app: where it is uninstalled, or stopped. */
fun openAppInfo(context: Context, packageName: String) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Whether pressing Home brings up geryon. */
fun isHomeApp(context: Context): Boolean =
    context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true

/** Asks the system to let the user choose geryon as the home app; the choice is theirs. */
fun homeRoleRequest(context: Context): Intent {
    val roles = context.getSystemService(RoleManager::class.java)
    return if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
    else Intent(Settings.ACTION_HOME_SETTINGS)
}
