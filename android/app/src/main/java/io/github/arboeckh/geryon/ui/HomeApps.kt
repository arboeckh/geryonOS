package io.github.arboeckh.geryon.ui

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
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
