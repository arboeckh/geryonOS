package io.github.arboeckh.geryon.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import io.github.arboeckh.geryon.block.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * An app of the first two tiers. It is shown as one symbol cut in gold: geryon's own [glyph] for
 * what the phone is for, else the app's one-colour icon ([mono]) where it has one, else its
 * ordinary [icon].
 */
class HomeApp(
    val packageName: String,
    val label: String,
    val glyph: ImageVector? = null,
    val mono: ImageBitmap? = null,
    val icon: ImageBitmap? = null,
)

/** Every app on the phone that can be opened and isn't held, by name. Reads icons: slow. */
suspend fun loadHomeApps(context: Context, catalog: Catalog, iconPx: Int): List<HomeApp> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val launchers = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    val byPackage = launchers.associateBy { it.activityInfo.packageName }
    val held = catalog.targets.flatMapTo(HashSet()) { it.packages }
    val good = goodPackages(byPackage.keys, held, context.packageName)
    val roles = rolePackages(context, good.toSet())
    good.mapNotNull { pkg ->
        val info = byPackage.getValue(pkg)
        runCatching {
            val label = info.loadLabel(pm).toString()
            val glyph = roles[pkg]?.glyph
            if (glyph != null) return@runCatching HomeApp(pkg, label, glyph = glyph)
            val drawable = info.loadIcon(pm)
            val mono = monochrome(drawable, iconPx)
            if (mono != null) HomeApp(pkg, label, mono = mono)
            else HomeApp(pkg, label, icon = drawable.toBitmap(iconPx, iconPx).asImageBitmap())
        }.getOrNull()
    }.sortedBy { it.label.lowercase() }
}

/** The one-colour layer an adaptive icon may carry, cropped to the part a launcher shows. */
private fun monochrome(drawable: Drawable, px: Int): ImageBitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val layer = (drawable as? AdaptiveIconDrawable)?.monochrome ?: return null
    val bitmap = createBitmap(px, px)
    // The layer is 108 units square, of which the middle 72 are seen.
    val over = px / 4
    layer.setBounds(-over, -over, px + over, px + over)
    layer.draw(android.graphics.Canvas(bitmap))
    return bitmap.asImageBitmap()
}

/** The parts a phone's apps play, each with geryon's symbol for it. */
private enum class Role(val glyph: ImageVector, val basic: Boolean) {
    Phone(Glyphs.Phone, true),
    Messages(Glyphs.Messages, true),
    Camera(Glyphs.Camera, true),
    Contacts(Glyphs.Contacts, true),
    Clock(Glyphs.Clock, true),
    Calendar(Glyphs.Calendar, true),
    Maps(Glyphs.Maps, true),
    Photos(Glyphs.Photos, true),
    Calculator(Glyphs.Calculator, true),
    Settings(Glyphs.Settings, true),
    Mail(Glyphs.Mail, false),
    Browser(Glyphs.Browser, false),
    Store(Glyphs.Store, false),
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
