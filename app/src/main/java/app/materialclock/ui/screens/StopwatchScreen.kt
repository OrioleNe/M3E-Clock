package app.materialclock.ui.screens

import app.materialclock.ui.pressGrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.materialclock.ui.readableWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.remember
import app.materialclock.ui.theme.ClockFace
import app.materialclock.ui.theme.Numerals
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Share
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import androidx.compose.ui.unit.dp
import app.materialclock.core.Lap
import app.materialclock.core.Stopwatch
import app.materialclock.core.stopwatchParts

/**
 * The stopwatch.
 *
 * Extrapolated: the concept set contains no stopwatch at all, so this reuses the timer's own
 * vocabulary (the stacked hollow digits, the wide pills) rather than importing a different look.
 * The bottom pair of digits is hundredths, which is why the whole screen is driven off a
 * frame-paced ticker instead of a one-second one.
 *
 * The fastest and slowest laps are marked in tertiary and error. That is not in the renders; it is
 * the one addition, on the grounds that a lap list nobody can compare is just a receipt.
 */
@Composable
fun StopwatchScreen(
    stopwatch: Stopwatch,
    nowElapsedMillis: Long,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val elapsed = stopwatch.elapsed(nowElapsedMillis)
    val (a, b, c) = elapsed.stopwatchParts()
    val fastest = stopwatch.fastest
    val slowest = stopwatch.slowest

    // Laps are prepended, and a keyed LazyColumn holds its scroll against the item it was already
    // showing. Without this, every new lap is added *above* the viewport and the list silently
    // keeps displaying the oldest three. Ride it back to the top instead.
    val listState = rememberLazyListState()
    LaunchedEffect(stopwatch.laps.size) {
        // Index 0 is the first item of the screen (the readout side), so a new lap leaves the view
        // where it is when the list is already at the top.
        if (stopwatch.laps.isNotEmpty() && listState.firstVisibleItemIndex > 5) listState.animateScrollToItem(5)
    }

    if (app.materialclock.ui.isLandscapeLayout()) {
        StopwatchWide(stopwatch, elapsed, a, b, c, onToggle, onLap, onReset, contentPadding, modifier)
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val shareLabel = stringResource(app.materialclock.R.string.stopwatch_share)
    val average = if (stopwatch.laps.size >= 2) stopwatch.laps.map { it.split.toMillis() }.average().toLong() else null

    // The whole screen is one list, so in a window too short for the readout and the buttons it
    // scrolls and nothing is cut off. On a tall screen it looks exactly as before: the readout and
    // the controls are the first items and stay where they are, and the laps follow underneath.
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().readableWidth(600.dp),
        contentPadding = contentPadding,
    ) {
        item { Spacer(Modifier.height(12.dp)) }
        item {
            // One line, mm:ss.cc, as large as the width allows.
            val spoken = stringResource(
                    app.materialclock.R.string.stopwatch_duration_accessibility,
                    a,
                    b,
                    c,
                    stringResource(if (stopwatch.running) app.materialclock.R.string.running else app.materialclock.R.string.stopped),
                )
            androidx.compose.foundation.layout.BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .clearAndSetSemantics { contentDescription = spoken },
                contentAlignment = Alignment.Center,
            ) {
                Numerals(
                    text = if (elapsed.toHours() > 0) "$a:$b:$c" else "$a:$b.$c",
                    capHeight = minOf(104.dp, maxWidth / 5.6f),
                    color = MaterialTheme.colorScheme.primary,
                    width = ClockFace.TIMER_WIDTH,
                    weight = ClockFace.TIMER_WEIGHT,
                )
            }
        }
        // The same 35 dp that separates mm from ss inside the readout, so the button sits on the
        // stack's own rhythm.
        item { Spacer(Modifier.height(STACK_GAP)) }
        // The control row is one height, always, so nothing below the readout moves because of
        // what is above it.
        item {
            StopwatchControls(
                idle = !stopwatch.running && elapsed.isZero,
                running = stopwatch.running,
                onToggle = onToggle,
                onLap = onLap,
                onReset = onReset,
            )
        }
        // Its height is always reserved, so a first lap cannot make the list jump.
        item {
            Box(
                Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                androidx.compose.animation.AnimatedVisibility(visible = stopwatch.laps.isNotEmpty()) {
                    androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { shareLaps(context, stopwatch.laps, shareLabel) }) {
                        androidx.compose.material3.Icon(
                            Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(shareLabel)
                    }
                }
            }
        }
        items(stopwatch.laps, key = { it.index }) { lap ->
            Box(Modifier.animateItem().padding(start = 20.dp, end = 20.dp, bottom = LAP_GAP)) {
                LapRow(lap, fastest == lap.index, slowest == lap.index, average?.let { lap.split.toMillis() - it })
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

/**
 * On its side, as in Google's clock: the time on one line on the left, and the three buttons
 * stacked on the right. The laps sit under the buttons, in the same scrolling column.
 */
@Composable
private fun StopwatchWide(
    stopwatch: Stopwatch,
    elapsed: java.time.Duration,
    a: String,
    b: String,
    c: String,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val idle = !stopwatch.running && elapsed.isZero
    val text = if (elapsed.toHours() > 0) "$a:$b:$c" else "$a:$b.$c"
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    androidx.compose.foundation.layout.Row(
        modifier
            .fillMaxSize()
            .padding(
                start = 24.dp + contentPadding.calculateLeftPadding(direction),
                end = 24.dp + contentPadding.calculateRightPadding(direction),
            ),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            // At the top, not centred: the time is what you look at, and the buttons are on the right.
            Modifier.weight(1.2f).fillMaxHeight().padding(top = contentPadding.calculateTopPadding() + 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            // About six cap-heights wide for "00:00.00"; size it to the room, within a ceiling.
            val cap = minOf(72.dp, maxWidth / 5.6f)
            Numerals(
                text = text,
                capHeight = cap,
                color = colors.primary,
                width = ClockFace.TIMER_WIDTH,
                weight = ClockFace.TIMER_WEIGHT,
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding(),
                bottom = 8.dp + contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                WideButton(
                    text = stringResource(if (stopwatch.running) app.materialclock.R.string.stopwatch_stop else app.materialclock.R.string.stopwatch_start),
                    icon = if (stopwatch.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    container = if (stopwatch.running) colors.errorContainer else colors.primaryContainer,
                    content = if (stopwatch.running) colors.onErrorContainer else colors.onPrimaryContainer,
                    onClick = onToggle,
                )
            }
            if (!idle) {
                item(key = "reset") {
                    Box(Modifier.animateItem()) {
                        WideButton(
                            text = stringResource(app.materialclock.R.string.stopwatch_reset),
                            icon = Icons.Rounded.Refresh,
                            container = colors.surfaceContainerHigh,
                            content = colors.onSurface,
                            onClick = onReset,
                        )
                    }
                }
                if (stopwatch.running) {
                    item(key = "lap") {
                        Box(Modifier.animateItem()) {
                            WideButton(
                                text = stringResource(app.materialclock.R.string.stopwatch_lap),
                                icon = Icons.Rounded.Flag,
                                container = colors.surfaceContainerHigh,
                                content = colors.onSurface,
                                onClick = onLap,
                            )
                        }
                    }
                }
            }
            val average = if (stopwatch.laps.size >= 2) stopwatch.laps.map { it.split.toMillis() }.average().toLong() else null
            items(stopwatch.laps, key = { it.index }) { lap ->
                Box(Modifier.animateItem()) {
                    LapRow(lap, stopwatch.fastest == lap.index, stopwatch.slowest == lap.index, average?.let { lap.split.toMillis() - it })
                }
            }
        }
    }
}

@Composable
private fun WideButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = app.materialclock.ui.pressMorphShape(press, rest = 28.dp, pressed = 12.dp),
        interactionSource = press,
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            IconLabel(icon, text, MaterialTheme.typography.titleMedium, iconSize = 22.dp, gap = 8.dp)
        }
    }
}

/**
 * The controls: **one row, one height, two states, and a morph between them.**
 *
 * Untouched, the screen offers only Start. Lap and Reset have nothing to act on yet, and a live
 * control that does nothing is worse than an absent one. It is sized to its own label, because a
 * lone button that spans the screen claims an importance the row does not have once it splits.
 *
 * Pressing it runs two phases, in order, and the order is the effect:
 *
 *  1. **Expand.** The pill grows from its content width to the full row on the expressive spatial
 *     spring. Its shape is already fully round, so growing the width *is* the morph; a small pill
 *     becomes a wide one with no corner interpolation to get wrong.
 *  2. **Split.** Only once it has arrived does the three-button row cross-fade in, with its 6 dp
 *     gaps opening from nothing. So the wide pill is seen to divide rather than to be replaced.
 *
 * The delay on phase 2 is what sequences them; running both on one curve reads as a dissolve.
 *
 * Both states are exactly [ROW_HEIGHT], and that is the whole point. An earlier version graded the
 * button heights down as laps accumulated to buy list space, which worked and looked wrong: the
 * controls twitched under the thumb on every lap press, and the band left for laps changed four
 * times. Fixing the height instead means nothing below the readout ever moves, and it makes the lap
 * band a constant, the same on a fresh screen as on a full one.
 */
@Composable
private fun StopwatchControls(
    idle: Boolean,
    running: Boolean,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
) {
    val expanded = !idle
    // The *effects* spring, not the spatial one, and not by accident. Material's fast spatial
    // spring is under-damped (0.6/800), which means it takes about 240 ms and rings past its
    // target. Both properties are wrong here: the split is timed to land the moment the pill
    // arrives, so the pill has to actually arrive rather than wobble around full width.
    // `fastEffectsSpec` is critically damped and settles in well under half the time.
    val expand by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "expand",
    )
    // The label goes almost at once. A word sliding along inside a container that is still growing
    // reads as a glitch, so it is gone before the eye can follow it. The container it leaves
    // behind is what the three buttons then divide.
    val label by animateFloatAsState(
        targetValue = if (expanded) 0f else 1f,
        animationSpec = tween(durationMillis = LABEL_FADE_MS),
        label = "label",
    )
    // Deliberately not a spring: this one has to *wait*, and a delay is a tween's parameter. It
    // only waits on the way out, since collapsing back to Start should not stall on an empty row.
    val split by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = SPLIT_MS,
            delayMillis = if (expanded) EXPAND_LEAD_MS else 0,
        ),
        label = "split",
    )
    // The spring overshoots past 1 on the way in, which is wanted for the width but would push the
    // interpolation out of range.
    val e = expand.coerceIn(0f, 1f)

    val stopPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val startStop: @Composable (Boolean) -> Unit = { compact ->
        WidePill(
            interaction = stopPress,
            text = stringResource(if (running) app.materialclock.R.string.stopwatch_stop else app.materialclock.R.string.stopwatch_start),
            icon = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            onClick = {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onToggle()
            },
            container = if (running) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            content = if (running) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            height = ROW_HEIGHT,
            compact = compact,
            iconOnly = true,
        )
    }

    SubcomposeLayout(
        Modifier.fillMaxWidth().height(ROW_HEIGHT).padding(horizontal = 20.dp),
    ) { constraints ->
        val full = constraints.maxWidth
        val h = ROW_HEIGHT.roundToPx()

        // The resting width is **one readout row**: the `: ss` line directly above it, colon cell
        // and both digits. Measured off the real composable rather than added up from the cell
        // constant and a guess at the digit advance, so the two stay locked together if the cap
        // height or the width axis ever changes.
        val inset = ROW_INK_INSET.roundToPx()
        val rowWidth = subcompose("rowProbe") {
            DigitRow(
                part = "00",
                capHeight = READOUT_CAP,
                color = MaterialTheme.colorScheme.primary,
                separator = true,
            )
        }.first().measure(Constraints()).width

        // …but never narrower than the label needs. The two figures are within a few dp of each
        // other today; if a translation ever made "Bắt đầu" the longer of the two, clipping the word
        // would be the worse failure.
        val natural = subcompose("probe") {
            WidePill(
                text = stringResource(app.materialclock.R.string.stopwatch_start),
                icon = Icons.Rounded.PlayArrow,
                onClick = {},
                height = ROW_HEIGHT,
                compact = true,
                fillWidth = false,
                contentPaddingH = IDLE_PADDING_H,
            )
        }.first().measure(Constraints(minHeight = h, maxHeight = h)).width

        // A row's box begins `ROW_INK_INSET` left of its colon, so matching the box makes the
        // button look off-centre: right edge flush with the digits, left edge hanging past the
        // dots. Drop the inset and anchor the **right** edge to the row instead. That is the edge
        // the eye actually checks, and it stays correct if the label clamp below widens the button
        // leftwards.
        val collapsedW = maxOf(rowWidth - inset, natural).coerceAtMost(full)
        val collapsedX = ((full - collapsedW) / 2).coerceAtLeast(0)

        val w = lerp(collapsedW, full, e)
        val x = lerp(collapsedX, 0, e)

        val single = if (split < 1f) {
            subcompose("single") {
                Box(Modifier.graphicsLayer { alpha = 1f - split }) {
                    // Always the *idle* button, never "Dừng". `running` has already flipped by the
                    // time this frame draws, and relabelling the pill at the instant of the tap
                    // makes the thing that grows a different button from the one that was pressed.
                    // The new labels belong to the split, which is what the split is for.
                    WidePill(
                        text = stringResource(app.materialclock.R.string.stopwatch_start),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onToggle,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                        height = ROW_HEIGHT,
                        compact = true,
                        contentPaddingH = IDLE_PADDING_H,
                        contentAlpha = label,
                    )
                }
            }.first().measure(Constraints.fixed(w, h))
        } else {
            null
        }

        val trio = if (split > 0f) {
            subcompose("trio") {
                Box(Modifier.graphicsLayer { alpha = split }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(GAP * split)) {
                        val lapPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val resetPress = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        Box(Modifier.weight(pressGrow(lapPress))) {
                            WidePill(text = stringResource(app.materialclock.R.string.stopwatch_lap), icon = Icons.Rounded.Flag, onClick = onLap, height = ROW_HEIGHT, compact = true, interaction = lapPress)
                        }
                        Box(Modifier.weight(pressGrow(resetPress))) {
                            WidePill(
                                interaction = resetPress,
                                text = stringResource(app.materialclock.R.string.stopwatch_reset),
                                icon = Icons.Rounded.Refresh,
                                onClick = onReset,
                                outlined = true,
                                content = MaterialTheme.colorScheme.onSurface,
                                height = ROW_HEIGHT,
                                compact = true,
                            )
                        }
                        Box(Modifier.weight(pressGrow(stopPress))) { startStop(true) }
                    }
                }
            }.first().measure(Constraints.fixed(full, h))
        } else {
            null
        }

        layout(full, h) {
            single?.place(x, 0)
            trio?.place(0, 0)
        }
    }
}

/** How long the pill has to finish growing before the row is allowed to divide. */
private const val EXPAND_LEAD_MS = 95
private const val SPLIT_MS = 150
private const val LABEL_FADE_MS = 70

/** Roomier than the three-abreast pills: this one is not fighting two neighbours for width. */
private val IDLE_PADDING_H = 28.dp

/** `StackedDigits` sets its rows 35 dp apart; the button sits on the same rhythm. */
private val STACK_GAP = 35.dp

/** Shared so the Start button can be measured against a row drawn at the same size. */
private val READOUT_CAP = 66.dp

private val GAP = 6.dp
private val ROW_HEIGHT = 56.dp

/**
 * Lap rows are deliberately shorter than a list item usually is. Every dp here buys list, and the
 * row carries three short strings (an index badge, a split and a total), none of which needs the
 * height a two-line item would. At [LAP_ROW_HEIGHT] plus [LAP_GAP] a lap costs 52 dp, so the
 * four-lap control layout shows three of them where the old 124 dp cap showed one.
 */
private val LAP_ROW_HEIGHT = 48.dp
private val LAP_GAP = 4.dp

@Composable
private fun LapRow(lap: Lap, isFastest: Boolean, isSlowest: Boolean, deltaMs: Long?) {
    val badge = when {
        isFastest -> MaterialTheme.colorScheme.tertiaryContainer
        isSlowest -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val onBadge = when {
        isFastest -> MaterialTheme.colorScheme.onTertiaryContainer
        isSlowest -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val (m, s, cs) = lap.split.stopwatchParts()
    val (tm, ts, tcs) = lap.total.stopwatchParts()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(percent = 50),
        modifier = Modifier.fillMaxWidth().height(LAP_ROW_HEIGHT),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(color = badge, shape = CircleShape, modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        lap.index.toString(),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = onBadge,
                    )
                }
            }
            Text(
                "$m:$s.$cs",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            // How far this lap was from the average one: quicker in the good colour, slower in the bad.
            if (deltaMs != null) {
                val a = kotlin.math.abs(deltaMs)
                Text(
                    (if (deltaMs > 0) "+" else "\u2212") + "${a / 1000}.${"%02d".format(a % 1000 / 10)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (deltaMs > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                "$tm:$ts.$tcs",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The laps as CSV text, oldest first, handed to the system share sheet. */
private fun shareLaps(context: android.content.Context, laps: List<Lap>, title: String) {
    fun fmt(d: java.time.Duration): String {
        val ms = d.toMillis().coerceAtLeast(0)
        return String.format(java.util.Locale.US, "%d:%02d:%02d.%02d", ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000 / 10)
    }
    val csv = buildString {
        append("lap,split,total\n")
        laps.sortedBy { it.index }.forEach { append("${it.index},${fmt(it.split)},${fmt(it.total)}\n") }
    }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_SUBJECT, "stopwatch-laps.csv")
        .putExtra(android.content.Intent.EXTRA_TEXT, csv)
    context.startActivity(android.content.Intent.createChooser(send, title))
}
