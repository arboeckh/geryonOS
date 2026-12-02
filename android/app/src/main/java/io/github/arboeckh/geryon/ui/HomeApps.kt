package io.github.arboeckh.geryon.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import io.github.arboeckh.geryon.block.Catalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app that stands in the light: one the catalogue has nothing against. */
class HomeApp(val packageName: String, val label: String, val icon: ImageBitmap)

/** Every app on the phone that can be opened and isn't held below, by name. Reads icons: slow. */
suspend fun loadHomeApps(context: Context, catalog: Catalog, iconPx: Int): List<HomeApp> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val launchers = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    val byPackage = launchers.associateBy { it.activityInfo.packageName }
    val held = catalog.targets.flatMapTo(HashSet()) { it.packages }
    goodPackages(byPackage.keys, held, context.packageName)
        .mapNotNull { pkg ->
            val info = byPackage.getValue(pkg)
            runCatching {
                HomeApp(pkg, info.loadLabel(pm).toString(), info.loadIcon(pm).toBitmap(iconPx, iconPx).asImageBitmap())
            }.getOrNull()
        }
        .sortedBy { it.label.lowercase() }
}

/**
 * The apps a phone is for, as this phone has them: whatever answers for the telephone, messages,
 * the camera and so on, among [good]. What stands on the home page until the user chooses otherwise.
 */
suspend fun basicPackages(context: Context, good: Set<String>): Set<String> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    fun main(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)
    val asked = listOf(
        Intent(Intent.ACTION_DIAL),
        main(Intent.CATEGORY_APP_MESSAGING),
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        main(Intent.CATEGORY_APP_CONTACTS),
        Intent(AlarmClock.ACTION_SHOW_ALARMS),
        main(Intent.CATEGORY_APP_CALENDAR),
        main(Intent.CATEGORY_APP_MAPS),
        main(Intent.CATEGORY_APP_GALLERY),
        main(Intent.CATEGORY_APP_CALCULATOR),
        main(Intent.CATEGORY_APP_EMAIL),
        main(Intent.CATEGORY_APP_BROWSER),
        Intent(Settings.ACTION_SETTINGS),
    )
    val found = LinkedHashSet<String>()
    // The apps the user has already made the phone's own come first.
    runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()?.let(found::add)
    runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let(found::add)
    asked.forEach { intent ->
        runCatching {
            val chosen = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            val able = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
            (listOfNotNull(chosen) + able).firstOrNull { it in good }?.let(found::add)
        }
    }
    found.filterTo(LinkedHashSet()) { it in good }
}

/** Which apps the user keeps on the home page. Null until they, or [basicPackages], have chosen. */
class HomePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    var kept: Set<String>?
        get() = prefs.getStringSet(KEPT, null)?.toSet()
        set(value) = prefs.edit().putStringSet(KEPT, value).apply()

    private companion object {
        const val KEPT = "kept"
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
