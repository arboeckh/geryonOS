package io.github.arboeckh.geryon.ui

import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.max
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.arboeckh.geryon.block.Layer
import io.github.arboeckh.geryon.block.Target
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How tall the wood stands at the foot of the page, and the dark strip its name is written on. */
private val WoodHeight = 116.dp
private val WoodFloor = 62.dp

/** The icons of the good apps keep a little of their colour, like a hand-tinted print. */
private val HandTinted = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.5f) })

/**
 * Home, which is in the light: the hour, the cross in its glory, and under it the few apps that
 * are kept there. Every other app that has nothing held against it is a search, or "show all",
 * away. What is held is not here at all. At the foot of the page is the edge of the wood, and the
 * only way to the rest is to go in.
 *
 * [apps] is null until the phone's apps have been read. [risen] are the held apps a prayer has
 * let up for a time: they stand here too until it runs out.
 */
@Composable
fun HomeScreen(
    apps: List<HomeApp>?,
    /** The packages kept on the page; the rest are a search or "show all" away. */
    kept: Set<String>,
    onKeep: (HomeApp, Boolean) -> Unit,
    /** Changes whenever home is come back to: the page goes back to the few, from the top. */
    resetKey: Int,
    risen: List<LockTile>,
    now: Long,
    onOpen: (HomeApp) -> Unit,
    onAppInfo: (HomeApp) -> Unit,
    onOpenRisen: (Target) -> Unit,
    onEnterWood: () -> Unit,
    onWards: () -> Unit,
    modifier: Modifier = Modifier,
    /** Something that should be guarding the phone isn't. */
    wardsDown: Boolean = false,
    /** Pressing Home already comes here. */
    isHome: Boolean = true,
    onMakeHome: () -> Unit = {},
    /** What the last tag did, shown for a moment. */
    notice: String? = null,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val focus = LocalFocusManager.current
    val grid = rememberLazyGridState()

    var query by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    val searching = focused || query.isNotBlank()
    val all = apps.orEmpty()
    val few = remember(all, kept) { all.filter { it.packageName in kept } }
    val shown = remember(all, few, query, showAll) {
        when {
            query.isNotBlank() -> searchByName(all, query) { it.label }
            // With nothing kept there would be nothing to open.
            showAll || few.isEmpty() -> all
            else -> few
        }
    }
    val back = {
        query = ""
        showAll = false
        focus.clearFocus()
    }
    BackHandler(enabled = searching || showAll) { back() }
    LaunchedEffect(resetKey) {
        back()
        grid.scrollToItem(0)
    }
    val open = { app: HomeApp ->
        onOpen(app)
        back()
    }

    // Going in: the wood rises over the page until there is nothing else, and then you are in it.
    val sink = remember { Animatable(0f) }
    val enter = {
        if (sink.value == 0f && !sink.isRunning) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            scope.launch {
                sink.animateTo(1f, tween(1_150, easing = CubicBezierEasing(0.55f, 0f, 0.75f, 1f)))
                onEnterWood()
            }
        }
    }

    Box(
        modifier.fillMaxSize().drawBehind {
            drawPaper(HolyPaper)
            val from = Offset(size.width / 2, size.height * 0.3f)
            drawCircle(
                Brush.radialGradient(0f to Color.White.copy(alpha = 0.6f), 1f to Color.White.copy(alpha = 0f), center = from, radius = size.width),
                size.width,
                from,
            )
        },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            state = grid,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - sink.value * 1.6f },
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = insets.calculateTopPadding(),
                bottom = max(below + WoodFloor + WoodHeight * 0.75f, keyboard + 16.dp),
            ),
        ) {
            // While something is being looked for, the page is only the search and what it finds.
            if (!searching) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "light") { Light(now, notice) }
                if (!isHome) {
                    // Until it is, the Home button still leads somewhere else: say so where it will be seen.
                    item(span = { GridItemSpan(maxLineSpan) }, key = "make-home") {
                        Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
                            QuietButton("Make this the home screen", onMakeHome, color = Engraved.Red)
                        }
                    }
                }
                if (risen.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "risen") { RisenRow(risen, now, onOpenRisen) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "search") {
                SearchField(
                    query = query,
                    onQuery = { query = it },
                    searching = searching,
                    onFocus = { focused = it },
                    onGo = { shown.firstOrNull()?.let(open) },
                    onClose = back,
                    modifier = Modifier.padding(top = if (searching) 14.dp else 0.dp, bottom = 10.dp),
                )
            }
            items(shown, key = { it.packageName }) { app ->
                AppCell(
                    app = app,
                    kept = app.packageName in kept,
                    onOpen = { open(app) },
                    onKeep = { onKeep(app, it) },
                    onInfo = { onAppInfo(app) },
                )
            }
            if (query.isNotBlank() && shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "none") {
                    Text(
                        "Nothing by that name stands in the light.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontStyle = FontStyle.Italic,
                        color = Engraved.Faded,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                    )
                }
            }
            if (!searching) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "wards") {
                    Column(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (few.isNotEmpty() && few.size < all.size) {
                            QuietButton(
                                if (showAll) "Show only the few" else "Show all ${all.size} apps",
                                { showAll = !showAll },
                                color = Engraved.Ink,
                            )
                        }
                        FadingRule(Modifier.padding(top = 6.dp).widthIn(max = 220.dp))
                        if (wardsDown) {
                            Text(
                                "The wards are down: apps aren't being locked.",
                                style = MaterialTheme.typography.bodySmall,
                                fontStyle = FontStyle.Italic,
                                color = Engraved.Red,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                        QuietButton(
                            if (wardsDown) "Raise them" else "Wards & tags",
                            onWards,
                            color = if (wardsDown) Engraved.Red else Engraved.Faded,
                        )
                    }
                }
            }
        }

        // The wood, which is also the way in.
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val tall = WoodHeight.toPx()
                val trees = TreeLine(size.width, tall, 30.dp.toPx())
                val rest = size.height - below.toPx() - WoodFloor.toPx()
                onDrawBehind {
                    // The keyboard stands where the wood does: the wood goes down out of its way.
                    if (!searching) drawWood(trees, ground = rest - sink.value * (rest + tall * 1.3f), height = tall)
                }
            },
        )
        if (!searching) Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { alpha = 1f - sink.value * 3f }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = { enter() },
                )
                .padding(bottom = below)
                .height(WoodFloor + WoodHeight * 0.45f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text("Enter the dark wood", style = MaterialTheme.typography.labelLarge, color = Engraved.Bone)
            Canvas(Modifier.padding(top = 6.dp, bottom = 12.dp).size(22.dp, 9.dp)) {
                // A small arrowhead, pointing down.
                val w = 1.25.dp.toPx()
                val tone = Engraved.Bone.copy(alpha = 0.7f)
                drawLine(tone, Offset(0f, 0f), Offset(size.width / 2, size.height), w)
                drawLine(tone, Offset(size.width, 0f), Offset(size.width / 2, size.height), w)
            }
        }
    }
}

/** The head of the page: the hour, and the cross. */
@Composable
private fun Light(now: Long, notice: String?) {
    val context = LocalContext.current
    val type = MaterialTheme.typography
    val elapsed = rememberElapsed()
    val zoned = remember(now / 1_000) { Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()) }
    val hour = remember(context) {
        DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.getDefault())
    }
    val day = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(14.dp))
        Text(hour.format(zoned), style = type.displayLarge)
        Text(day.format(zoned), style = type.bodyLarge, fontStyle = FontStyle.Italic, color = Engraved.Faded)
        Canvas(Modifier.fillMaxWidth().height(218.dp).semantics { contentDescription = "The cross" }) {
            // One turn in four minutes: enough to be alive, too slow to watch.
            drawHolyCross(center, 28.dp.toPx(), turn = elapsed.value * 0.0015f)
        }
        if (notice != null) {
            Text(
                notice,
                style = type.titleMedium,
                fontStyle = FontStyle.Italic,
                color = Engraved.Red,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp),
            )
        }
        OrnamentRule(Modifier.padding(bottom = 12.dp).widthIn(max = 260.dp))
    }
}

/** What a prayer has let up: here for its time, and opened from here. */
@Composable
private fun RisenRow(risen: List<LockTile>, now: Long, onOpen: (Target) -> Unit) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Let up for a time", style = type.labelMedium, color = Engraved.Red)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            risen.forEach { tile ->
                val until = tile.decision.until ?: now
                val total = (until - (tile.grantStarted ?: now)).coerceAtLeast(1)
                Column(
                    Modifier
                        .semantics { contentDescription = "Open ${tile.target.name}, ${formatRemaining(until - now)} left" }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { onOpen(tile.target) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Medallion(
                        blood = 1f,
                        timeLeft = ((until - now).toFloat() / total).coerceIn(0f, 1f),
                        modifier = Modifier.padding(5.dp).size(58.dp),
                    ) { size -> TargetIcon(tile.target, size * 0.68f) }
                    Text(formatRemaining(until - now), style = type.bodySmall, color = Engraved.Red)
                }
            }
        }
        FadingRule(Modifier.padding(top = 12.dp).widthIn(max = 220.dp))
    }
}

/** The line the page is searched by: a name, written on a rule. */
@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    searching: Boolean,
    onFocus: (Boolean) -> Unit,
    onGo: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = MaterialTheme.typography
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .drawBehind {
                    val y = size.height - 6.dp.toPx()
                    val tone = Engraved.Ink.copy(alpha = if (searching) 0.9f else 0.45f)
                    drawLine(
                        Brush.horizontalGradient(0f to Color.Transparent, 0.12f to tone, 0.88f to tone, 1f to Color.Transparent),
                        Offset(0f, y),
                        Offset(size.width, y),
                        1.dp.toPx(),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Balances the cross on the right, so the words stay in the middle.
            Spacer(Modifier.size(48.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = type.titleMedium.copy(color = Engraved.Ink, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Engraved.Red),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { onFocus(it.isFocused) }
                    .semantics { contentDescription = "Search apps by name" },
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.Center) {
                        if (query.isEmpty()) {
                            Text(
                                "Search by name",
                                style = type.titleMedium,
                                fontStyle = FontStyle.Italic,
                                color = Engraved.Faded.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center,
                            )
                        }
                        field()
                    }
                },
            )
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = searching,
                        role = Role.Button,
                        onClick = onClose,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (searching) Icon(GeryonIcons.Close, contentDescription = "Stop searching", tint = Engraved.Faded, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * One good app: its icon struck as a medallion, its name under it. Held down, it offers to be
 * kept on the home page (or taken off it), and its page in Settings.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppCell(app: HomeApp, kept: Boolean, onOpen: () -> Unit, onKeep: (Boolean) -> Unit, onInfo: () -> Unit) {
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press")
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
            )
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(60.dp)
                .graphicsLayer {
                    scaleX = press
                    scaleY = press
                }
                .drawBehind {
                    val r = size.minDimension / 2
                    drawCircle(Engraved.Bone, r)
                    drawCircle(Engraved.Ink, r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(app.icon, contentDescription = null, colorFilter = HandTinted, modifier = Modifier.size(51.dp).clip(CircleShape))
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Engraved.Bone) {
                DropdownMenuItem(
                    text = { Text(if (kept) "Take off the home page" else "Keep on the home page", style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        menu = false
                        onKeep(!kept)
                    },
                )
                DropdownMenuItem(
                    text = { Text("App info", style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        menu = false
                        onInfo()
                    },
                )
            }
        }
        Text(
            app.label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 5.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/** The risen ones among [tiles], soonest to fall first. */
fun risenOf(tiles: List<LockTile>): List<LockTile> =
    tiles.filter { it.decision.layer == Layer.Grant }.sortedBy { it.decision.until }
