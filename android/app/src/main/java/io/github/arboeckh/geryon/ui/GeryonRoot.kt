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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.arboeckh.geryon.block.CatalogIndex
import io.github.arboeckh.geryon.block.Defaults
import io.github.arboeckh.geryon.enforce.Enforcer
import io.github.arboeckh.geryon.enforce.EnforcerStatus
import io.github.arboeckh.geryon.geryon
import io.github.arboeckh.geryon.vigil.VigilService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long what a tag did stays written on the page. */
private const val NOTICE_MS = 6_000L

/**
 * The whole app: the home screen in the light with its tiers below, the way down a tag opens and the
 * prayer said there, the wards, and the scene a restore tag plays over them all.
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
        modifier = Modifier.fillMaxSize().background(Daybreak.Page),
        // The light has already covered the circle by the time the prayer comes: cut straight across.
        transitionSpec = {
            if (targetState is Screen.Pray && initialState is Screen.Descent) EnterTransition.None togetherWith ExitTransition.None
            else fadeIn(tween(320)) togetherWith fadeOut(tween(320))
        },
        contentKey = { it::class },
        label = "screen",
    ) { top ->
        when (top) {
            Screen.Home -> DaybreakTheme { HomeRoute(model, now, notice) }
            Screen.Descent -> DescentRoute(model, now)
            is Screen.Pray -> PrayerRoute(model, top)
            Screen.VigilRule -> DaybreakTheme { VigilRuleRoute(model) }
            Screen.Wards -> DaybreakTheme { WardsRoute(model) }
            is Screen.WriteTag -> DaybreakTheme {
                WriteTagScreen(
                    tagName = tagNames[top.tagId] ?: "tag",
                    nfcStatus = model.nfcStatus,
                    written = model.written,
                    error = model.writeError,
                    onOpenNfcSettings = { openNfcSettings(context) },
                    onBack = { nav.back() },
                )
            }
            Screen.SetKey, Screen.ReleaseKey, Screen.OpenWithKey -> DaybreakTheme {
                DisposableEffect(Unit) { onDispose { model.leftKeyScreen() } }
                HardwareKeyScreen(
                    purpose = when (top) {
                        Screen.ReleaseKey -> KeyPurpose.Release
                        Screen.OpenWithKey -> KeyPurpose.Open
                        else -> KeyPurpose.Set
                    },
                    confirming = top == Screen.SetKey && model.madeKey != null,
                    pin = model.keyPin,
                    onPin = { model.keyPin = it },
                    nfcStatus = model.nfcStatus,
                    done = model.keyDone,
                    error = model.keyError,
                    onOpenNfcSettings = { openNfcSettings(context) },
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
}

/** What the two tags are called on the page. */
private val tagNames = mapOf(
    Defaults.GRANT_TAG_ID to "unlock tag",
    Defaults.RESTORE_TAG_ID to "restore tag",
)

/** The pages are light whatever the system theme, so the status and navigation icons are [dark]; below, it isn't. */
@Composable
private fun SystemBarIcons(dark: Boolean, nav: Screen) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = dark
        bars.isAppearanceLightNavigationBars = dark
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
    val iconPx = with(LocalDensity.current) { 60.dp.roundToPx() }
    // Read again on every return: something may have been installed or removed meanwhile.
    LaunchedEffect(catalog, model.resumeCount) { model.homeApps = loadHomeApps(context, catalog, iconPx) }

    // The first tier: the user's choice, or until they make one, the phone's basics.
    val prefs = remember { HomePrefs(context) }
    var chosen by remember { mutableStateOf(prefs.firstTier) }
    val apps = model.homeApps
    LaunchedEffect(apps == null) {
        if (apps != null && chosen == null) {
            chosen = defaultFirstTier(context, apps.mapTo(HashSet()) { it.packageName }, prefs.kept).also { prefs.firstTier = it }
        }
    }
    // Until the choice is known nothing is shown: an app of the second tier mustn't appear in the first.
    val tiers = chosen?.let { first -> apps?.let { all -> splitTiers(all, first) { it.packageName } } }

    val vigil by VigilService.vigil.collectAsState()
    val view = LocalView.current
    val hold = vigil?.holdScreen == true
    DisposableEffect(view, hold) {
        view.keepScreenOn = hold
        onDispose { view.keepScreenOn = false }
    }
    val trouble by VigilService.trouble.collectAsState()
    LaunchedEffect(trouble) { VigilService.takeTrouble()?.let(model::report) }

    HomeScreen(
        first = tiers?.first,
        second = tiers?.second.orEmpty(),
        layer = model.layer,
        onLayer = model::restAt,
        resets = model.homecomings,
        secondOpen = model.secondOpen,
        onSigned = model::openSecondTier,
        risen = risenOf(rememberTiles(now)),
        now = now,
        onOpen = { openApp(context, it.packageName) },
        onAppInfo = { openAppInfo(context, it.packageName) },
        onMove = { app, up ->
            val next = if (up) chosen.orEmpty() + app.packageName else chosen.orEmpty() - app.packageName
            chosen = next
            prefs.firstTier = next
        },
        onOpenRisen = { openTarget(context, it) },
        onWards = { model.nav.push(Screen.Wards) },
        onPrayer = { beginVigil(context, model) },
        vigil = vigil,
        onSkipSong = VigilService::skipSong,
        onEndPrayer = { VigilService.stop(context) },
        wardsAttention = !model.isHomeApp,
        notice = notice,
    )
}

@Composable
private fun DescentRoute(model: AppModel, now: Long) {
    val context = LocalContext.current
    val blocks = context.geryon.blocks
    val prefs = remember { PrayerPrefs(context) }
    var minutes by remember { mutableIntStateOf(prefs.minutes) }

    // The tag says what it offers, and for how long to begin with.
    val tag = model.tagGrant
    val offered = tag?.options?.mapTo(HashSet()) { it.id }
    val tiles = rememberTiles(now).filter { offered == null || it.target.id in offered }
    val chosen = tag?.minutes ?: minutes
    DescentScreen(
        tiles = tiles,
        turn = model.descentTurn,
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
        onLeave = { model.nav.back() },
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
    val key by context.geryon.hardwareKey.key.collectAsState()
    val enforcers = context.geryon.enforcers
    val askForHome = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.isHomeApp = isHomeApp(context)
    }
    val scope = rememberCoroutineScope()
    var lockScreenSet by remember(model.resumeCount) { mutableStateOf(StoneWallpaper.isSet(context)) }
    val wards = remember(model.resumeCount, enforcers) {
        enforcers.map { e ->
            Ward(e.id, e.label, e.description, e.status(context), e.setupIntent(context) != null, e.problems(context))
        }
    }
    WardsScreen(
        wards = wards,
        nfcStatus = model.nfcStatus,
        paused = state.basePaused,
        isHome = model.isHomeApp,
        onMakeHome = { runCatching { askForHome.launch(homeRoleRequest(context)) } },
        lockScreenSet = lockScreenSet,
        onSetLockScreen = { scope.launch { lockScreenSet = StoneWallpaper.set(context) } },
        onSetUp = { id -> setUp(context, enforcers.firstOrNull { it.id == id }) },
        onFix = { p -> p.fix?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } },
        onOpenNfcSettings = { openNfcSettings(context) },
        onResume = { if (state.basePaused) blocks.toggleProfile(config.baseProfileId) },
        onWrite = { tagId ->
            // The tag only holds an id; make sure that id means what the page says it does.
            Defaults.presetBindings.firstOrNull { it.tagId == tagId }?.let(blocks::bindTag)
            model.startWriting(tagId)
        },
        keySet = key != null,
        onSetKey = model::startSettingKey,
        onReleaseKey = model::startReleasingKey,
        onPrayer = model::openVigilRule,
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
