package io.github.arboeckh.geryon.ui

import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.arboeckh.geryon.block.Decision
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Target
import io.github.arboeckh.geryon.vigil.Stage
import io.github.arboeckh.geryon.vigil.Vigil
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The three heights of the home screen, from the light downwards. */
const val AtLight = 0
const val FirstTier = 1
const val SecondTier = 2
private const val Layers = 3

/** The room at the top of the pages below the light, where the cross stays. */
internal val LayerHeader = 196.dp

/** The risen ones among [tiles], soonest to fall first. */
fun risenOf(tiles: List<LockTile>): List<LockTile> =
    tiles.filter { it.decision.layer == Layer.Grant }.sortedBy { it.decision.until }

/**
 * The phone's home screen, read from top to bottom. At the top, the cross in its light, the hour
 * and the three that belong there. A swipe down brings the first tier: what a phone is for.
 * Another brings the threshold, where the sign of the cross, drawn down and then across, opens the second: mail, the store and
 * whatever else is reached for out of boredom. The cross stays over all of it, and the page grows
 * dimmer the further down. What is held is not here at all, except while a prayer has it up.
 *
 * [first] is null until the phone's apps have been read. [resets] goes up each time home is come
 * back to afresh, which puts the page at [layer] with nothing else remembered.
 */
@Composable
fun HomeScreen(
    first: List<HomeApp>?,
    second: List<HomeApp>,
    layer: Int,
    onLayer: (Int) -> Unit,
    resets: Int,
    secondOpen: Boolean,
    onSigned: () -> Unit,
    risen: List<LockTile>,
    now: Long,
    onOpen: (HomeApp) -> Unit,
    onAppInfo: (HomeApp) -> Unit,
    /** Moves an app up into the first tier, or down out of it. */
    onMove: (HomeApp, up: Boolean) -> Unit,
    onOpenRisen: (Target) -> Unit,
    onWards: () -> Unit,
    onPrayer: () -> Unit,
    modifier: Modifier = Modifier,
    /** The prayer being kept, if any. */
    vigil: Vigil? = null,
    onSkipSong: () -> Unit = {},
    onEndPrayer: () -> Unit = {},
    /** Something in the wards wants looking at. */
    wardsAttention: Boolean = false,
    /** What the last tag did, shown for a moment. */
    notice: String? = null,
) {
    val scope = rememberCoroutineScope()
    val pager = remember(resets) { PagerState(currentPage = layer) { Layers } }
    val report by rememberUpdatedState(onLayer)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { report(it) } }
    val goTo = { page: Int -> scope.launch { pager.animateScrollToPage(page) }; Unit }
    BackHandler(enabled = pager.currentPage > AtLight) { goTo(pager.currentPage - 1) }

    var query by remember(resets) { mutableStateOf("") }
    var focused by remember(resets) { mutableStateOf(false) }
    val searching = secondOpen && pager.currentPage == SecondTier && (focused || query.isNotEmpty())
    val opened by animateFloatAsState(if (secondOpen) 1f else 0f, tween(900), label = "opened")
    val crossSeen by animateFloatAsState(if (searching) 0f else 1f, tween(200), label = "cross")

    Box(modifier.fillMaxSize()) {
        // One sky and one cross behind every page: they change as the page is drawn down.
        Descending(pager, { opened }, { crossSeen }, vigil?.let { vigilLeft(it, now) })

        VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), pageNestedScrollConnection = carrySwipes(pager)) { page ->
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // A page fades as it leaves, so that it doesn't drag its apps across the cross.
                        val away = kotlin.math.abs(pager.currentPage - page + pager.currentPageOffsetFraction)
                        alpha = (1f - away * 1.5f).coerceIn(0f, 1f)
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // While one is kept the cross in the light only shows it; what can be done stands under it.
                if (page == FirstTier || (page == AtLight && vigil == null)) HeartOfCross(page, onPrayer)
                when (page) {
                    AtLight -> LightPage(now, notice, wardsAttention, onWards, onDown = { goTo(FirstTier) }, vigil, onSkipSong, onEndPrayer)
                    FirstTier -> FirstPage(first, risen, now, onOpen, onAppInfo, onMove, onOpenRisen, onDown = { goTo(SecondTier) })
                    else -> Crossfade(secondOpen, animationSpec = tween(700), label = "second") { open ->
                        if (open) {
                            SecondPage(second, query, { query = it }, searching, { focused = it }, onOpen, onAppInfo, onMove)
                        } else {
                            Box(Modifier.fillMaxSize()) {
                                CrossGate(active = !secondOpen && pager.settledPage == SecondTier, onSigned = onSigned)
                                RoundButton(Glyphs.Close, "Back up", { goTo(FirstTier) }, tint = Daybreak.DuskInk, modifier = Modifier.padding(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lets a swipe that starts on a page's apps turn the page as one on the bare page does. Once the
 * apps can scroll no further, the drag already carries the pager along, but the pager's own nested
 * scrolling drops the flick at its end and leaves the page to spring back. So the flick is read
 * here, and the pager sent on.
 */
@Composable
private fun carrySwipes(pager: PagerState): NestedScrollConnection {
    val usual = PagerDefaults.pageNestedScrollConnection(pager, Orientation.Vertical)
    val flick = with(LocalDensity.current) { 400.dp.toPx() }
    return remember(pager, usual, flick) {
        object : NestedScrollConnection by usual {
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pager.currentPageOffsetFraction == 0f) return Velocity.Zero
                // A finger going up is a negative velocity, and goes further down the layers.
                val to = pageAfter(pager.currentPage + pager.currentPageOffsetFraction, -available.y, flick)
                pager.animateScrollToPage(to.coerceIn(AtLight, SecondTier))
                return available
            }
        }
    }
}

/**
 * Where a pager let go between pages, [at], comes to rest: on to the next page the way it was
 * flicked, if [velocity] (forwards positive) reaches [flick]; else whichever page is nearer.
 */
internal fun pageAfter(at: Float, velocity: Float, flick: Float): Int = when {
    velocity >= flick -> ceil(at).toInt()
    velocity <= -flick -> floor(at).toInt()
    else -> at.roundToInt()
}

private class Sky(val top: Color, val middle: Color, val foot: Color)

// Stone, darkening the further down: flat at the top, the threshold darkest of all.
private val MorningSky = Sky(Daybreak.Page, Daybreak.Page, Daybreak.Page)
private val DaySky = Sky(Daybreak.Page, Daybreak.Page, Color(0xFFEDE8DF))
private val ThresholdSky = Sky(Color(0xFFA39D91), Color(0xFF8A857B), Color(0xFF6F6A62))
private val EveningSky = Sky(Color(0xFFD9D3C7), Color(0xFFCDC6B9), Color(0xFFC1BAAC))

private fun between(a: Sky, b: Sky, f: Float) = Sky(lerp(a.top, b.top, f), lerp(a.middle, b.middle, f), lerp(a.foot, b.foot, f))

/** Where the cross stands: its middle, below the status bar, and the width of its circle. */
private class Stand(val y: Float, val disc: Float, val light: Light)

private fun between(a: Stand, b: Stand, f: Float) = Stand(mix(a.y, b.y, f), mix(a.disc, b.disc, f), Light.between(a.light, b.light, f))

/** Where the cross stands in the light, in a page [room] high and [width] wide, a dp being [dp]: between the hour and the three places. */
private fun homeStand(room: Float, width: Float, dp: Float): Stand {
    val free = room - 112 * dp - 184 * dp
    return Stand(112 * dp + free * 0.46f, minOf(240 * dp, free * 0.62f, width * 0.6f), Light.Day)
}

/** Where it stands over the first tier. */
private fun firstStand(dp: Float) = Stand(100 * dp, 140 * dp, Light.Day)

/** The page itself and the cross on it, ringed by how much of a prayer is [left] while one is kept, wherever between the layers the pager has got to. */
@Composable
private fun Descending(pager: PagerState, opened: () -> Float, crossSeen: () -> Float, left: Float?) {
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cross = remember { crossPath() }

    fun place() = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 2f)

    Canvas(Modifier.fillMaxSize()) {
        val at = place()
        val sky = if (at <= 1f) between(MorningSky, DaySky, at)
        else between(DaySky, between(ThresholdSky, EveningSky, opened()), at - 1f)
        drawRect(Brush.verticalGradient(0f to sky.top, 0.5f to sky.middle, 1f to sky.foot))
    }
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = crossSeen() }
            .semantics { contentDescription = "Cross" },
    ) {
        val at = place()
        val room = size.height - top.toPx() - foot.toPx()
        val home = homeStand(room, size.width, density)
        val first = firstStand(density)
        val gate = Stand(108.dp.toPx(), 136.dp.toPx(), Light.Dusk)
        val second = Stand(100.dp.toPx(), 124.dp.toPx(), Light.Evening)
        val stand = if (at <= 1f) between(home, first, at) else between(first, between(gate, second, opened()), at - 1f)
        drawCross(Offset(center.x, top.toPx() + stand.y), stand.disc, stand.light, cross, left)
    }
}

private val PlacesHeight = 104.dp

/** Under the cross while a prayer is kept: the song that is sung, and what can be done. No time is told but by the ring. */
@Composable
private fun Keeping(vigil: Vigil, onSkipSong: () -> Unit, onEnd: () -> Unit) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        val song = vigil.song.takeIf { vigil.stage != Stage.Silence }
        if (song != null) {
            Text(song.title, style = type.titleMedium, color = Daybreak.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (vigil.holdScreen) "Leave the screen on until it is over" else song.by,
                style = type.bodySmall, color = Daybreak.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row {
            if (song != null && vigil.stage == Stage.Opening) {
                TextButton(onClick = onSkipSong, modifier = Modifier.height(52.dp)) { Text("Begin the silence", style = type.labelLarge) }
            }
            TextButton(onClick = onEnd, modifier = Modifier.height(52.dp)) { Text("End", style = type.labelLarge) }
        }
    }
}

/** The light: the hour above the cross; below it the three places, or the prayer while one is kept. */
@Composable
private fun LightPage(
    now: Long,
    notice: String?,
    wardsAttention: Boolean,
    onWards: () -> Unit,
    onDown: () -> Unit,
    vigil: Vigil?,
    onSkipSong: () -> Unit,
    onEndPrayer: () -> Unit,
) {
    val context = LocalContext.current
    val type = MaterialTheme.typography
    val zoned = remember(now / 1_000) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()) }
    val hour = remember(context) {
        DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.getDefault())
    }
    val day = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(18.dp))
            Text(hour.format(zoned), style = type.displayMedium, color = Daybreak.Ink)
            Text(day.format(zoned), style = type.bodyMedium, color = Daybreak.Muted)
            Spacer(Modifier.weight(1f))
            if (notice != null) {
                Text(
                    notice,
                    style = type.bodyMedium,
                    color = Daybreak.Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF8F5EF))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
            // As high as the places are, so that nothing moves when a prayer begins or ends.
            Crossfade(vigil, Modifier.fillMaxWidth().height(PlacesHeight), tween(500), label = "prayer") { kept ->
                if (kept != null) {
                    Keeping(kept, onSkipSong, onEndPrayer)
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Places.All.forEach { Sacred(it) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            RoundButton(Glyphs.Down, "Go down", onDown, tint = Daybreak.Muted)
            Spacer(Modifier.height(6.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
            RoundButton(Glyphs.Wards, if (wardsAttention) "Wards and tags, needs attention" else "Wards and tags", onWards, tint = Daybreak.Muted.copy(alpha = 0.75f))
            if (wardsAttention) {
                Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(8.dp).background(Daybreak.Alarm, CircleShape))
            }
        }
    }
}

/** The middle of the cross, on the light and on the first tier: a tap there begins the centering prayer. */
@Composable
private fun HeartOfCross(page: Int, onPrayer: () -> Unit) {
    val view = LocalView.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stand = if (page == AtLight) homeStand(maxHeight.value, maxWidth.value, 1f) else firstStand(1f)
        val reach = maxOf(64f, stand.disc * 0.4f)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (stand.y - reach / 2).dp)
                .size(reach.dp)
                .clip(CircleShape)
                .semantics { contentDescription = "Centering Prayer" }
                .clickable(role = Role.Button, onClickLabel = "Begin") {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onPrayer()
                },
        )
    }
}

/** A symbol that can be tapped, with room for a thumb round it. */
@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Daybreak.Ink) {
    Box(
        modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
    }
}

/** Gives a little under the thumb. */
@Composable
private fun pressed(interaction: MutableInteractionSource): Float {
    val down by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.9f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press")
    return scale
}

@Composable
private fun Sacred(place: Place) {
    val view = LocalView.current
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val press = pressed(interaction)
    Column(
        Modifier
            .width(108.dp)
            .clickable(interaction, indication = null, role = Role.Button) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                openPlace(context, place)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .graphicsLayer { scaleX = press; scaleY = press }
                .size(72.dp)
                .border(1.dp, Daybreak.Hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(place.glyph, contentDescription = null, tint = Daybreak.Ink, modifier = Modifier.size(36.dp))
        }
        Label(place.name, Daybreak.Quiet)
    }
}

@Composable
private fun Label(name: String, color: Color) {
    Text(
        name,
        fontSize = 13.5.sp,
        lineHeight = 17.sp,
        fontFamily = Daybreak.Sans,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
    )
}

/** What an app's tile is made of on one of the two tiers. */
private class Face(val fill: Color, val edge: Color, val symbol: Color, val label: Color, val dark: Color, val light: Color)

private val DayFace = Face(Color.Transparent, Daybreak.Hairline, Daybreak.Ink, Daybreak.Quiet, Daybreak.Ink, Color(0xFFEDE8DE))
private val EveningFace = Face(Color(0x4DFFFCF5), Color(0x33FFFCF5), Daybreak.DuskInk, Daybreak.DuskInk, Daybreak.DuskInk, Color(0xFFE2DCD0))

/**
 * An app's own colourful icon reprinted in two tones: its darks in [dark], its lights in [light],
 * and everything between, by how bright it is, between the two.
 */
internal fun duotone(dark: Color, light: Color): ColorFilter {
    fun row(d: Float, l: Float) = (l - d).let { k -> floatArrayOf(0.2126f * k, 0.7152f * k, 0.0722f * k, 0f, d * 255f) }
    return ColorFilter.colorMatrix(
        ColorMatrix(
            row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f),
        ),
    )
}

private val DayTones = duotone(DayFace.dark, DayFace.light)
private val EveningTones = duotone(EveningFace.dark, EveningFace.light)

/** One app: its symbol on a tile, its name under it. Held down, it can be moved a tier. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: HomeApp, face: Face, move: String, onOpen: () -> Unit, onMove: () -> Unit, onInfo: () -> Unit) {
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val press = pressed(interaction)
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClickLabel = "More",
                onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    menu = true
                },
                onClick = onOpen,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .graphicsLayer { scaleX = press; scaleY = press }
                .size(64.dp)
                .then(if (app.icon == null) Modifier.background(face.fill, CircleShape).border(1.dp, face.edge, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            when {
                app.icon == null -> Text(app.label.take(1).uppercase(), color = face.symbol, fontSize = 24.sp, fontFamily = Daybreak.Sans)
                else -> Image(
                    app.icon,
                    contentDescription = null,
                    colorFilter = if (face === DayFace) DayTones else EveningTones,
                    modifier = Modifier.size(60.dp).clip(CircleShape),
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(move) }, onClick = { menu = false; onMove() })
                DropdownMenuItem(text = { Text("App info") }, onClick = { menu = false; onInfo() })
            }
        }
        Label(app.label, face.label)
    }
}

private val GridPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp)

/** The first tier, simply there. What a prayer has let up out of the pit stands here for its time. */
@Composable
private fun FirstPage(
    apps: List<HomeApp>?,
    risen: List<LockTile>,
    now: Long,
    onOpen: (HomeApp) -> Unit,
    onAppInfo: (HomeApp) -> Unit,
    onMove: (HomeApp, Boolean) -> Unit,
    onOpenRisen: (Target) -> Unit,
    onDown: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(LayerHeader))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = GridPadding,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(apps.orEmpty(), key = { it.packageName }) { app ->
                AppTile(app, DayFace, "Move further down", { onOpen(app) }, { onMove(app, false) }, { onAppInfo(app) })
            }
            items(risen, key = { "risen-" + it.target.id }, span = { GridItemSpan(1) }) { tile ->
                Risen(tile, now) { onOpenRisen(tile.target) }
            }
        }
        RoundButton(Glyphs.Down, "Go further down", onDown, tint = Daybreak.Muted)
        Spacer(Modifier.height(6.dp))
    }
}

/** A held app that is up: its tile, ringed by the time it has left. */
@Composable
private fun Risen(tile: LockTile, now: Long, onOpen: () -> Unit) {
    val until = tile.decision.until ?: now
    val total = (until - (tile.grantStarted ?: now)).coerceAtLeast(1)
    val left = ((until - now).toFloat() / total).coerceIn(0f, 1f)
    Column(
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Open ${tile.target.name}, ${formatRemaining(until - now)} left" }
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onOpen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .drawBehind {
                    val wide = 2.dp.toPx()
                    drawCircle(Daybreak.Well, size.minDimension / 2 - wide)
                    drawArc(
                        Daybreak.Gold, -90f, 360f * left, useCenter = false,
                        topLeft = Offset(wide / 2, wide / 2),
                        size = Size(size.width - wide, size.height - wide),
                        style = Stroke(wide, cap = StrokeCap.Round),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            TargetIcon(tile.target, 40.dp)
        }
        Label(formatRemaining(until - now), Daybreak.Bronze)
    }
}

/** The second tier, once the cross is signed: everything else, with a line to find it by. */
@Composable
private fun SecondPage(
    apps: List<HomeApp>,
    query: String,
    onQuery: (String) -> Unit,
    searching: Boolean,
    onFocus: (Boolean) -> Unit,
    onOpen: (HomeApp) -> Unit,
    onAppInfo: (HomeApp) -> Unit,
    onMove: (HomeApp, Boolean) -> Unit,
) {
    val focus = LocalFocusManager.current
    val shown = remember(apps, query) { searchByName(apps, query) { it.label } }
    val header by animateDpAsState(if (searching) 12.dp else LayerHeader, label = "header")
    BackHandler(enabled = searching) {
        onQuery("")
        focus.clearFocus()
    }
    Column(
        Modifier.fillMaxSize().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(header))
        Search(query, onQuery, onFocus, onGo = { shown.firstOrNull()?.let(onOpen) })
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
            contentPadding = GridPadding,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(shown, key = { it.packageName }) { app ->
                AppTile(app, EveningFace, "Move up", { onOpen(app) }, { onMove(app, true) }, { onAppInfo(app) })
            }
        }
    }
}

@Composable
private fun Search(query: String, onQuery: (String) -> Unit, onFocus: (Boolean) -> Unit, onGo: () -> Unit) {
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = style.copy(color = Daybreak.DuskInk),
        cursorBrush = SolidColor(Daybreak.DuskInk),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = Modifier
            .padding(horizontal = 36.dp)
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .onFocusChanged { onFocus(it.isFocused) }
            .semantics { contentDescription = "Search apps by name" },
        decorationBox = { field ->
            Row(
                Modifier
                    .background(EveningFace.fill, CircleShape)
                    .border(1.dp, EveningFace.edge, CircleShape)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Glyphs.Search, contentDescription = null, tint = Daybreak.DuskBronze, modifier = Modifier.size(22.dp))
                Box(Modifier.weight(1f).padding(start = 12.dp)) { field() }
            }
        },
    )
}

@Preview(heightDp = 844, widthDp = 390)
@Composable
private fun HomePreview() {
    DaybreakTheme {
        HomeScreen(
            first = listOf(HomeApp("a", "Phone"), HomeApp("b", "Messages")),
            second = emptyList(),
            layer = AtLight, onLayer = {}, resets = 0, secondOpen = false, onSigned = {},
            risen = listOf(
                LockTile(SampleData.catalog.targets[0], Decision(false, Layer.Grant, "youtube", "YouTube", SampleData.NOW + 300_000), SampleData.NOW - 300_000),
            ),
            now = SampleData.NOW,
            onOpen = {}, onAppInfo = {}, onMove = { _, _ -> }, onOpenRisen = {}, onWards = {}, onPrayer = {},
        )
    }
}
