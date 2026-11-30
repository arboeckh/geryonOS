package io.github.arboeckh.geryon.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.arboeckh.geryon.enforce.AppBlocker
import io.github.arboeckh.geryon.enforce.EnforcerStatus
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.arboeckh.geryon.block.CatalogIndex
import io.github.arboeckh.geryon.enforce.Enforcer
import io.github.arboeckh.geryon.geryon

private val Tabs = listOf<Pair<Screen, String>>(
    Screen.Unlock to "Unlock",
    Screen.Home to "Home",
    Screen.Tags to "Tags",
    Screen.Profiles to "Profiles",
    Screen.Catalog to "Catalogue",
)

/** The whole app: bottom tabs, pushed screens, and the dialogs a scanned tag can open. */
@Composable
fun GeryonRoot(model: AppModel) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val config by blocks.config.collectAsState()
    val state by blocks.state.collectAsState()
    val catalog by blocks.catalog.collectAsState()
    val now = rememberNow()
    val nav = model.nav
    val top = nav.top
    val openNfcSettings = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }

    BackHandler(enabled = nav.stack.size > 1 || top != Screen.Unlock) { nav.back() }

    // Scan results show up on Home already; elsewhere, flash them.
    val snackbar = remember { SnackbarHostState() }
    val outcome = model.lastOutcome
    LaunchedEffect(outcome) {
        if (outcome != null && nav.top != Screen.Home) snackbar.showSnackbar(outcome.text)
    }

    SystemBarIcons()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (top in TabScreens) {
                EngravedTabs(Tabs, top, onSelect = {
                    model.tagGrant = null
                    nav.selectTab(it)
                })
            }
        },
        // Each screen has its own Scaffold and top bar; only reserve room for the bottom bar here.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val screenModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        Box(screenModifier) {
            when (top) {
                Screen.Unlock -> UnlockTab(model, now)
                is Screen.Pray -> PrayerRoute(model, top)
                Screen.Home -> {
                    val enforcers = context.geryon.enforcers
                    val rows = remember(model.resumeCount, enforcers) {
                        enforcers.map { e ->
                            EnforcerRow(e.id, e.label, e.description, e.status(context), e.setupIntent(context) != null, e.problems(context))
                        }
                    }
                    HomeScreen(
                        config = config,
                        state = state,
                        catalog = catalog,
                        enforcers = rows,
                        nfcStatus = model.nfcStatus,
                        lastOutcome = model.lastOutcome,
                        now = now,
                        onToggleBase = { blocks.toggleProfile(config.baseProfileId) },
                        onEndProfile = blocks::endProfile,
                        onEndGrant = blocks::endGrant,
                        onSetUpEnforcer = { id -> setUp(context, enforcers.firstOrNull { it.id == id }) },
                        onOpenNfcSettings = openNfcSettings,
                        onFixProblem = { p ->
                            p.fix?.let { runCatching { context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                        },
                    )
                }
                Screen.Tags -> TagsScreen(
                    config = config,
                    catalog = catalog,
                    onOpen = { nav.push(Screen.TagEditor(it, isNew = false)) },
                    onAdd = { model.startScan(ScanPurpose.NewBinding) },
                )
                Screen.Profiles -> ProfilesScreen(
                    config = config,
                    state = state,
                    catalog = catalog,
                    now = now,
                    onOpen = { nav.push(Screen.ProfileEditor(it)) },
                    onAdd = { nav.push(Screen.ProfileEditor(null)) },
                )
                Screen.Catalog -> CatalogScreen(catalog)
                is Screen.TagEditor -> TagEditorScreen(
                    tagId = top.tagId,
                    isNew = top.isNew,
                    config = config,
                    catalog = catalog,
                    grantable = remember(catalog) { CatalogIndex(catalog).grantableTargets() },
                    onSave = {
                        blocks.bindTag(it)
                        nav.back()
                    },
                    onDelete = {
                        blocks.unbindTag(top.tagId)
                        nav.back()
                    },
                    onMove = { model.startScan(ScanPurpose.Rebind(top.tagId)) },
                    onBack = { nav.back() },
                )
                is Screen.ProfileEditor -> ProfileEditorScreen(
                    profileId = top.profileId,
                    config = config,
                    catalog = catalog,
                    onSave = {
                        blocks.upsertProfile(it)
                        nav.back()
                    },
                    onDelete = {
                        blocks.deleteProfile(it)
                        nav.back()
                    },
                    onBack = { nav.back() },
                )
                is Screen.ScanTag -> ScanTagScreen(
                    purpose = top.purpose,
                    bindingName = (top.purpose as? ScanPurpose.Rebind)?.let { config.binding(it.fromTagId)?.name },
                    nfcStatus = model.nfcStatus,
                    message = model.scanMessage,
                    lastScan = model.lastScan,
                    onOpenNfcSettings = openNfcSettings,
                    onBack = { nav.back() },
                )
            }
        }
    }

    if (model.restored) {
        RestoredScreen(
            targets = remember(catalog) { CatalogIndex(catalog).grantableTargets() },
            onDone = { model.restored = false },
        )
    }

    model.pendingSetup?.let { tagId ->
        AlertDialog(
            onDismissRequest = { model.pendingSetup = null },
            title = { Text("New tag") },
            text = { Text("This tag ($tagId) doesn't do anything yet.") },
            confirmButton = { TextButton(onClick = model::setUpPendingTag) { Text("Set up this tag") } },
            dismissButton = { TextButton(onClick = { model.pendingSetup = null }) { Text("Not now") } },
        )
    }
}

/** The page is light whatever the system theme, so the status and navigation icons are dark. */
@Composable
private fun SystemBarIcons() {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = true
        bars.isAppearanceLightNavigationBars = true
    }
}

@Composable
private fun UnlockTab(model: AppModel, now: Long) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val policy by blocks.policy.collectAsState()
    val state by blocks.state.collectAsState()
    val prefs = remember { PrayerPrefs(context) }
    var minutes by remember { mutableIntStateOf(prefs.minutes) }

    val tag = model.tagGrant
    val offered = tag?.options?.mapTo(HashSet()) { it.id }
    val tiles = policy.index.grantableTargets().filter { offered == null || it.id in offered }.map { target ->
        LockTile(
            target = target,
            decision = targetDecision(policy, target, now),
            grantStarted = state.grants.firstOrNull { it.targetId == target.id }?.startedAt,
        )
    }
    // Without the app blocker the locks are only drawn on: say so.
    val blockerOff = remember(model.resumeCount) { AppBlocker.status(context) != EnforcerStatus.Running }

    val chosen = tag?.minutes ?: minutes
    UnlockScreen(
        tiles = tiles,
        minutes = chosen,
        now = now,
        onMinutes = {
            if (tag != null) {
                model.tagGrant = tag.copy(minutes = it)
            } else {
                minutes = it
                prefs.minutes = it
            }
        },
        onPray = { model.pray(it.id, chosen) },
        onLockAgain = { blocks.endGrant(it.id) },
        warning = if (blockerOff) "Apps aren't being locked yet. Tap to turn on the app blocker." else null,
        onWarning = { setUp(context, AppBlocker) },
        tagName = tag?.binding?.name,
        onShowAll = { model.tagGrant = null },
    )
}

@Composable
private fun PrayerRoute(model: AppModel, request: Screen.Pray) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val catalog by blocks.catalog.collectAsState()
    val target = catalog.targets.firstOrNull { it.id == request.targetId }
    if (target == null) {
        LaunchedEffect(request) { model.nav.back() }
        return
    }
    key(request) {
        PrayerScreen(
            target = target,
            minutes = request.minutes,
            onPrayed = {
                model.tagGrant = null
                blocks.grant(target.id, request.minutes).fold(
                    onSuccess = { Unlocked() },
                    onFailure = { Unlocked(it.message ?: "Couldn't unlock ${target.name}") },
                )
            },
            onOpenTarget = {
                model.nav.back()
                openTarget(context, target)
            },
            onClose = { model.nav.back() },
        )
    }
}

private fun setUp(context: Context, enforcer: Enforcer?) {
    val intent = enforcer?.setupIntent(context) ?: return
    runCatching { context.startActivity(intent) }
}
