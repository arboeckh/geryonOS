package io.github.arboeckh.geryon.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.arboeckh.geryon.block.CatalogIndex
import io.github.arboeckh.geryon.block.Defaults
import io.github.arboeckh.geryon.enforce.AppBlocker
import io.github.arboeckh.geryon.enforce.Enforcer
import io.github.arboeckh.geryon.enforce.EnforcerStatus
import io.github.arboeckh.geryon.geryon
import kotlinx.coroutines.delay

/** How long what a tag did stays written under the pit. */
private const val NOTICE_MS = 6_000L

/**
 * The whole app: home in the light, the way down from it to what is held, the prayer said there,
 * the wards, and the scene a restore tag plays over them all.
 */
@Composable
fun GeryonRoot(model: AppModel) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val catalog by blocks.catalog.collectAsState()
    val now = rememberNow()
    val nav = model.nav

    // As the home screen there is nothing behind home to go back to.
    BackHandler(enabled = nav.stack.size > 1 || model.isHomeApp) { nav.back() }
    SystemBarIcons(dark = nav.top !is Screen.Descent, nav = nav.top)

    val outcome = model.lastOutcome
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(outcome) {
        val left = if (outcome == null) 0 else NOTICE_MS - (System.currentTimeMillis() - outcome.at)
        if (outcome != null && left > 0) {
            notice = outcome.text
            delay(left)
        }
        notice = null
    }

    AnimatedContent(
        targetState = nav.top,
        modifier = Modifier.fillMaxSize().background(Engraved.Paper),
        // The light has already covered the pit by the time the prayer comes, and the wood has
        // already closed over home by the time you are in it: cut straight across.
        transitionSpec = {
            val intoPrayer = targetState is Screen.Pray && (initialState is Screen.Pit || initialState is Screen.Descent)
            val intoWood = targetState is Screen.Descent && initialState is Screen.Home
            if (intoPrayer || intoWood) EnterTransition.None togetherWith ExitTransition.None
            else fadeIn(tween(320)) togetherWith fadeOut(tween(320))
        },
        contentKey = { it::class },
        label = "screen",
    ) { top ->
        when (top) {
            Screen.Home -> HomeRoute(model, now, notice)
            Screen.Descent -> DescentRoute(model, now)
            Screen.Pit -> PitRoute(model, now, notice)
            is Screen.Pray -> PrayerRoute(model, top)
            Screen.Wards -> WardsRoute(model)
            is Screen.WriteTag -> WriteTagScreen(
                tagName = tagNames[top.tagId] ?: "tag",
                nfcStatus = model.nfcStatus,
                written = model.written,
                error = model.writeError,
                onOpenNfcSettings = { openNfcSettings(context) },
                onBack = { nav.back() },
            )
        }
    }

    if (model.restored) {
        RestoredScreen(
            targets = remember(catalog) { CatalogIndex(catalog).grantableTargets() },
            onDone = { model.restored = false },
        )
    }
}

/** What the two tags are called on the page. */
private val tagNames = mapOf(
    Defaults.GRANT_TAG_ID to "unlock tag",
    Defaults.RESTORE_TAG_ID to "restore tag",
)

/** The page is light whatever the system theme, so the status and navigation icons are [dark]; below, it isn't. */
@Composable
private fun SystemBarIcons(dark: Boolean, nav: Screen) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = dark
        // The foot of every page is dark: the wood at home, the pit below.
        bars.isAppearanceLightNavigationBars = dark && nav !is Screen.Home
    }
}

/** Every held thing with what the policy says of it now. */
@Composable
private fun rememberTiles(now: Long): List<LockTile> {
    val blocks = LocalContext.current.geryon.blocks
    val policy by blocks.policy.collectAsState()
    val state by blocks.state.collectAsState()
    return policy.index.grantableTargets().map { target ->
        LockTile(
            target = target,
            decision = targetDecision(policy, target, now),
            grantStarted = state.grants.firstOrNull { it.targetId == target.id }?.startedAt,
        )
    }
}

@Composable
private fun HomeRoute(model: AppModel, now: Long, notice: String?) {
    val context = LocalContext.current
    val catalog by context.geryon.blocks.catalog.collectAsState()
    val iconPx = with(LocalDensity.current) { 56.dp.roundToPx() }
    // Read again on every return: something may have been installed or removed meanwhile.
    LaunchedEffect(catalog, model.resumeCount) { model.homeApps = loadHomeApps(context, catalog, iconPx) }
    val blockerOff = remember(model.resumeCount) { AppBlocker.status(context) != EnforcerStatus.Running }
    val askForHome = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.isHomeApp = isHomeApp(context)
    }

    // What is kept on the page: the user's choice, or until they make one, the phone's basics.
    val prefs = remember { HomePrefs(context) }
    var kept by remember { mutableStateOf(prefs.kept) }
    val apps = model.homeApps
    LaunchedEffect(apps == null) {
        if (apps != null && kept == null) {
            kept = basicPackages(context, apps.mapTo(HashSet()) { it.packageName }).also { prefs.kept = it }
        }
    }

    HomeScreen(
        apps = model.homeApps,
        kept = kept.orEmpty(),
        onKeep = { app, keep ->
            val next = if (keep) kept.orEmpty() + app.packageName else kept.orEmpty() - app.packageName
            kept = next
            prefs.kept = next
        },
        resetKey = model.homecomings + model.resumeCount,
        risen = risenOf(rememberTiles(now)),
        now = now,
        onOpen = { openApp(context, it.packageName) },
        onAppInfo = { openAppInfo(context, it.packageName) },
        onOpenRisen = { openTarget(context, it) },
        onEnterWood = { model.enterWood() },
        onWards = { model.nav.push(Screen.Wards) },
        wardsDown = blockerOff,
        isHome = model.isHomeApp,
        onMakeHome = { runCatching { askForHome.launch(homeRoleRequest(context)) } },
        notice = notice,
    )
}

@Composable
private fun DescentRoute(model: AppModel, now: Long) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val prefs = remember { PrayerPrefs(context) }
    var minutes by remember { mutableIntStateOf(prefs.minutes) }
    DescentScreen(
        tiles = rememberTiles(now),
        turn = model.descentTurn,
        minutes = minutes,
        now = now,
        onMinutes = {
            minutes = it
            prefs.minutes = it
        },
        onPray = { model.pray(it.id, minutes) },
        onLockAgain = { blocks.endGrant(it.id) },
        onLeave = { model.nav.back() },
    )
}

@Composable
private fun PitRoute(model: AppModel, now: Long, notice: String?) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val policy by blocks.policy.collectAsState()
    val state by blocks.state.collectAsState()
    val prefs = remember { PrayerPrefs(context) }
    var minutes by remember { mutableIntStateOf(prefs.minutes) }

    val tag = model.tagGrant
    val all = policy.index.grantableTargets()
    val offered = tag?.options?.mapTo(HashSet()) { it.id }
    val tiles = all.filter { offered == null || it.id in offered }.map { target ->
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
        onWards = { model.nav.push(Screen.Wards) },
        summons = model.summons,
        wardsDown = blockerOff,
        notice = notice,
        // Only worth saying when the tag holds some of them back.
        tagName = tag?.binding?.name?.takeIf { tiles.size < all.size },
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

@Composable
private fun WardsRoute(model: AppModel) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val state by blocks.state.collectAsState()
    val config by blocks.config.collectAsState()
    val enforcers = context.geryon.enforcers
    val wards = remember(model.resumeCount, enforcers) {
        enforcers.map { e ->
            Ward(e.id, e.label, e.description, e.status(context), e.setupIntent(context) != null, e.problems(context))
        }
    }
    WardsScreen(
        wards = wards,
        nfcStatus = model.nfcStatus,
        paused = state.basePaused,
        onSetUp = { id -> setUp(context, enforcers.firstOrNull { it.id == id }) },
        onFix = { p -> p.fix?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } },
        onOpenNfcSettings = { openNfcSettings(context) },
        onResume = { if (state.basePaused) blocks.toggleProfile(config.baseProfileId) },
        onWrite = { tagId ->
            // The tag only holds an id; make sure that id means what the page says it does.
            Defaults.presetBindings.firstOrNull { it.tagId == tagId }?.let(blocks::bindTag)
            model.startWriting(tagId)
        },
        onBack = { model.nav.back() },
    )
}

private fun openNfcSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
}

private fun setUp(context: Context, enforcer: Enforcer?) {
    val intent = enforcer?.setupIntent(context) ?: return
    runCatching { context.startActivity(intent) }
}
