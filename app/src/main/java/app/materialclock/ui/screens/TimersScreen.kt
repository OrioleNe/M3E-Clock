@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package app.materialclock.ui.screens

import app.materialclock.ui.pressGrow
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import app.materialclock.ui.readableWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.materialclock.core.ClockTimer
import app.materialclock.core.TimerState
import app.materialclock.ui.theme.ClockFace
import app.materialclock.ui.theme.Numerals
import java.time.Duration

/**
 * Timers: a keypad when there are none, otherwise a card for each. More are added from the dock's
 * plus button, which opens the same keypad in a sheet.
 */
/**
 * The winder is a drum of whole units, and 24 hours at one unit a minute would be 1,440 of them,
 * about thirty-six screens of swiping. So the unit grows with the time: a minute up to an hour
 * (where nearly every timer lives), five minutes up to three hours, a quarter of an hour up to a
 * day. That is 168 units, a few flicks end to end.
 */
private const val WIND_FINE_UNITS = 60
private const val WIND_MID_UNITS = 84
private const val WIND_MAX_UNITS = 168

private fun windMinutes(unit: Int): Int = when {
    unit <= WIND_FINE_UNITS -> unit
    unit <= WIND_MID_UNITS -> 60 + (unit - WIND_FINE_UNITS) * 5
    else -> 180 + (unit - WIND_MID_UNITS) * 15
}

private fun windUnit(minutes: Int): Int = when {
    minutes <= 60 -> minutes
    minutes <= 180 -> WIND_FINE_UNITS + kotlin.math.round((minutes - 60) / 5f).toInt()
    else -> (WIND_MID_UNITS + kotlin.math.round((minutes - 180) / 15f).toInt()).coerceAtMost(WIND_MAX_UNITS)
}
private const val RING_SIZE_DP = 300

@Composable
fun TimersScreen(
    timers: List<ClockTimer>,
    draft: Duration,
    nowElapsedMillis: Long,
    adding: Boolean,
    onDismissAdd: () -> Unit,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onWind: (Int) -> Unit,
    onStart: () -> Unit,
    onToggle: (Long) -> Unit,
    onAddMinute: (Long) -> Unit,
    onReset: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onRename: (Long, String) -> Unit,
    onDigitLimit: (Int) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    // In a window too narrow for hh:mm:ss at a readable size (a small pop-up) the timer is set in
    // minutes and seconds only, so the longest it can be is 59:59.
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 300
    androidx.compose.runtime.LaunchedEffect(narrow) { onDigitLimit(if (narrow) 4 else 6) }
    AnimatedContent(
        targetState = timers.isNotEmpty(),
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "timer-state",
        // No padding out here: AnimatedContent clips to its own bounds, so padding on it cut the
        // cards off short of the dock and left a dead band. The padding goes into the content.
        modifier = modifier.fillMaxSize(),
    ) { any ->
        if (any) {
            TimerGrid(timers, nowElapsedMillis, onToggle, onAddMinute, onReset, onDelete, onRename, contentPadding)
        } else {
            // On a normal phone the screen is laid out exactly as it always was. Only in a window too
            // short for it (a pop-up, a split screen) does it scroll, so the rest can be reached
            // instead of being squeezed or cut off.
            val shortWindow = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 640 ||
                app.materialclock.ui.isLandscapeLayout()
            SetTimer(
                draft, onDigit, onBackspace, onWind, onStart,
                if (shortWindow) {
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)
                } else {
                    Modifier.fillMaxSize().padding(contentPadding)
                },
            )
        }
    }

    if (adding) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        ModalBottomSheet(
            onDismissRequest = onDismissAdd,
            sheetState = sheetState,
        ) {
            SetTimer(
                draft = draft,
                onDigit = onDigit,
                onBackspace = onBackspace,
                onWind = onWind,
                onStart = {
                    if (!draft.isZero) {
                        onStart()
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissAdd() }
                    }
                },
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            )
        }
    }
}

/* ── Setting ───────────────────────────────────────────────────────────────────────────────── */

@Composable
private fun SetTimer(
    draft: Duration,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onWind: (Int) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = draft.seconds
    val hh = "%02d".format(total / 3600)
    val mm = "%02d".format((total % 3600) / 60)
    val ss = "%02d".format(total % 60)
    val armed = total > 0

    if (app.materialclock.ui.isLandscapeLayout()) {
        SetTimerWide(draft, hh, mm, ss, armed, total, onDigit, onBackspace, onWind, onStart, modifier)
        return
    }

    Column(
        modifier = modifier.readableWidth(520.dp).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(4.dp))
        DraftReadout(hh, mm, ss)
        val model = androidx.lifecycle.viewmodel.compose.viewModel<app.materialclock.ui.ClockViewModel>()
        app.materialclock.ui.TimerPresets(total.toInt(), model::setTimerSeconds)
        Spacer(Modifier.height(22.dp))
        Keypad(onDigit = onDigit, onBackspace = onBackspace)
        Spacer(Modifier.height(10.dp))
        // Below the keypad and above Start: you type an exact value or wind to a rough one, and
        // the winder sits next to the button it feeds.
        Winder(
            value = windUnit((total / 60).toInt()),
            range = 0..WIND_MAX_UNITS,
            onValueChange = { onWind(windMinutes(it)) },
            // Whole hours are the long marks beyond the first hour, so you can tell where you are.
            isMajor = { unit ->
                if (unit <= WIND_FINE_UNITS) unit % 5 == 0 else windMinutes(unit) % 60 == 0
            },
        )
        Spacer(Modifier.height(10.dp))
        WidePill(
            text = stringResource(app.materialclock.R.string.timer_start),
            icon = Icons.Rounded.PlayArrow,
            onClick = onStart,
            height = 76.dp,
            container = if (armed) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            content = if (armed) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * The same screen on its side, laid out the way Google's clock does it: the readout, the presets
 * and Start on the left, the keypad on the right. The winder is left out; there is no height for
 * it, and the keypad and the presets do the same job.
 */
@Composable
private fun SetTimerWide(
    draft: Duration,
    hh: String,
    mm: String,
    ss: String,
    armed: Boolean,
    total: Long,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onWind: (Int) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.readableWidth(960.dp).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            DraftReadout(hh, mm, ss)
            // Where Google puts its row of 1 / 5 / 10 / 15 minute chips, this app has the winder: drag
            // along it to set minutes. The same control as in portrait, so it works the same way.
            Spacer(Modifier.height(8.dp))
            Winder(
                value = windUnit((total / 60).toInt()),
                range = 0..WIND_MAX_UNITS,
                onValueChange = { onWind(windMinutes(it)) },
                isMajor = { unit ->
                    if (unit <= WIND_FINE_UNITS) unit % 5 == 0 else windMinutes(unit) % 60 == 0
                },
            )
            Spacer(Modifier.height(12.dp))
            WidePill(
                text = stringResource(app.materialclock.R.string.timer_start),
                icon = Icons.Rounded.PlayArrow,
                onClick = onStart,
                height = 64.dp,
                container = if (armed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                content = if (armed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f)) {
            Keypad(onDigit = onDigit, onBackspace = onBackspace)
        }
    }
}

/**
 * `00:25:00` on one line, with the digits not yet reached dimmed.
 *
 * Two runs rather than a per-character colour, because each numeral run is one ink-tight box.
 * Dimming the lead-in is what makes the keypad feel like it is filling from the right rather than
 * replacing a whole field.
 */
@Composable
private fun DraftReadout(hh: String, mm: String, ss: String) {
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 300
    val text = if (narrow) "$mm:$ss" else "$hh:$mm:$ss"
    val firstReal = text.indexOfFirst { it in '1'..'9' }.let { if (it < 0) text.length - 1 else it }
    val cap = 56.dp
    val durationDescription = stringResource(
        app.materialclock.R.string.time_duration_accessibility,
        hh,
        mm,
        ss,
    )
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = durationDescription
        },
    ) {
        if (firstReal > 0) {
            Numerals(
                text = text.take(firstReal),
                capHeight = cap,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                width = ClockFace.TIMER_WIDTH,
                weight = ClockFace.TIMER_WEIGHT,
                slashedZero = false,
            )
        }
        Numerals(
            text = text.drop(firstReal),
            capHeight = cap,
            color = MaterialTheme.colorScheme.onSurface,
            width = ClockFace.TIMER_WIDTH,
            weight = ClockFace.TIMER_WEIGHT,
            slashedZero = false,
        )
    }
}

/** Ten digits and a backspace on a 3 × 4 grid. */
@Composable
private fun Keypad(onDigit: (Char) -> Unit, onBackspace: () -> Unit) {
    val rows = listOf("123", "456", "789")
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c -> DigitKey(c, onDigit, Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            DigitKey('0', onDigit, Modifier.weight(1f))
            KeyBox(
                modifier = Modifier.weight(1f),
                onClick = onBackspace,
                container = Color.Transparent,
                label = stringResource(app.materialclock.R.string.delete),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun DigitKey(digit: Char, onDigit: (Char) -> Unit, modifier: Modifier = Modifier) {
    KeyBox(modifier = modifier, onClick = { onDigit(digit) }, label = digit.toString()) {
        Text(
            digit.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = ClockFace.family(opticalSize = 28f, width = 100f, weight = 500),
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun KeyBox(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    label: String,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        color = container,
        shape = app.materialclock.ui.pressMorphShape(interaction, rest = 29.dp),
        interactionSource = interaction,
        modifier = modifier
            .height(58.dp)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/* ── The list ──────────────────────────────────────────────────────────────────────────────── */

/** One timer fills the width; two or more sit side by side. */
@Composable
private fun TimerGrid(
    timers: List<ClockTimer>,
    nowElapsedMillis: Long,
    onToggle: (Long) -> Unit,
    onAddMinute: (Long) -> Unit,
    onReset: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onRename: (Long, String) -> Unit,
    contentPadding: PaddingValues,
) {
    val landscape = app.materialclock.ui.isLandscapeLayout()
    // A lone card fills the width only in portrait; on its side the ring would be taller than the screen.
    val single = timers.size == 1 && !landscape
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    var renaming by remember { mutableStateOf<ClockTimer?>(null) }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            // On its side a card is wide (dial left, buttons right), so two fit a phone.
            columns = GridCells.Fixed(
                if (single) 1 else if (landscape && LocalConfiguration.current.screenWidthDp >= 960) 3 else 2,
            ),
            modifier = Modifier.fillMaxSize(),
            // The bar and dock room is the grid's own padding, so cards scroll right to the dock;
            // the extra at the bottom keeps the last card clear of the + button.
            contentPadding = PaddingValues(
                start = 16.dp + contentPadding.calculateLeftPadding(direction),
                end = 16.dp + contentPadding.calculateRightPadding(direction),
                top = 8.dp + contentPadding.calculateTopPadding(),
                bottom = (if (landscape) 8.dp else 88.dp) + contentPadding.calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Newest first, so the one just started is in view.
            items(timers.asReversed(), key = { it.id }) { t ->
                TimerCard(
                    timer = t,
                    nowElapsedMillis = nowElapsedMillis,
                    large = single,
                    sideBySide = landscape,
                    onToggle = { onToggle(t.id) },
                    onAddMinute = { onAddMinute(t.id) },
                    onReset = { onReset(t.id) },
                    onDelete = { onDelete(t.id) },
                    onRename = { renaming = t },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
    renaming?.let { t ->
        RenameDialog(t, onDismiss = { renaming = null }, onRename = { onRename(t.id, it) })
    }
}

/** Name the timer, or keep its length as a preset for the keypad screen and the widget. */
@Composable
private fun RenameDialog(timer: ClockTimer, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember(timer.id) { mutableStateOf(timer.label) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(app.materialclock.R.string.timer_rename_title)) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                    val secs = timer.base.seconds.toInt()
                    val key = name.trim().ifBlank { clockText(secs.toLong()) }
                    context.getSharedPreferences("presets", android.content.Context.MODE_PRIVATE)
                        .edit().putInt(key, secs).apply()
                    app.materialclock.widget.QuickTimerWidget.refresh(context)
                    android.widget.Toast.makeText(
                        context,
                        context.getString(app.materialclock.R.string.timer_preset_saved),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    onDismiss()
                }) { Text(stringResource(app.materialclock.R.string.timer_save_preset)) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { onRename(name.trim()); onDismiss() }) {
                Text(stringResource(app.materialclock.R.string.save))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = onDismiss) {
                Text(stringResource(app.materialclock.R.string.cancel))
            }
        },
    )
}

@Composable
private fun TimerCard(
    timer: ClockTimer,
    nowElapsedMillis: Long,
    large: Boolean,
    sideBySide: Boolean,
    onToggle: () -> Unit,
    onAddMinute: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val running = timer.state == TimerState.RUNNING
    val finished = timer.state == TimerState.FINISHED
    val idle = timer.state == TimerState.IDLE
    val onCard = if (finished) colors.onPrimaryContainer else colors.onSurface

    // Round up while counting down, so 00:00 is the moment it rings and not a second before.
    val secs = if (finished) {
        timer.overdue(nowElapsedMillis).seconds
    } else {
        (timer.remaining(nowElapsedMillis).toMillis() + 999) / 1000
    }
    val text = (if (finished && secs > 0) "-" else "") + clockText(secs)

    val locale = LocalConfiguration.current.locales[0]
    val duration = remember(timer.base, locale) { spokenDuration(timer.base, locale) }
    val kind = stringResource(
        if (timer.step % 2 == 0) app.materialclock.R.string.routine_focus else app.materialclock.R.string.routine_break,
    )
    val title = if (timer.steps.isNotEmpty()) {
        listOfNotNull(timer.label.takeIf { it.isNotBlank() }, kind, "${timer.step / 2 + 1}/${(timer.steps.size + 1) / 2}")
            .joinToString(" · ")
    } else {
        timer.label.ifBlank { stringResource(app.materialclock.R.string.timer_title) } + " · " + duration
    }
    val action = stringResource(
        when {
            finished -> app.materialclock.R.string.stopwatch_stop
            running -> app.materialclock.R.string.timer_pause
            else -> app.materialclock.R.string.timer_resume
        },
    )

    val renameLabel = stringResource(app.materialclock.R.string.timer_rename_title)
    Surface(
        color = androidx.compose.animation.animateColorAsState(
            targetValue = if (finished) colors.primaryContainer else colors.surfaceContainer,
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "card colour",
        ).value,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    color = onCard,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !finished, onClickLabel = renameLabel, onClick = onRename)
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                )
                IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = onDelete) {
                    Icon(Icons.Rounded.Close, stringResource(app.materialclock.R.string.delete), tint = onCard)
                }
            }

            // The whole dial is the pause / resume / stop button.
            val dial: @Composable (Dp) -> Unit = { maxRing ->
                BoxWithConstraints(
                    Modifier
                        .widthIn(max = maxRing)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
                        .background(if (finished) colors.primary else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    val side = maxWidth
                    if (!finished) {
                        val stroke = Stroke(
                            width = with(LocalDensity.current) { (if (large) 14.dp else 8.dp).toPx() },
                            cap = StrokeCap.Round,
                        )
                        CircularWavyProgressIndicator(
                            progress = { timer.fractionLeft(nowElapsedMillis) },
                            modifier = Modifier.size(side),
                            color = colors.primary,
                            trackColor = colors.surfaceContainerHighest,
                            stroke = stroke,
                            trackStroke = stroke,
                            gapSize = if (large) 10.dp else 6.dp,
                            wavelength = if (large) 76.dp else 40.dp,
                            amplitude = { if (running) 1f else 0f },
                            waveSpeed = if (running) 28.dp else 0.dp,
                        )
                    }
                    val ink = if (finished) colors.onPrimary else colors.onSurface
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FittedTime(text, maxWidth = side * 0.66f, maxCap = if (large) 62.dp else 34.dp, color = ink)
                        Spacer(Modifier.height(if (large) 16.dp else 8.dp))
                        Icon(
                            when {
                                finished -> Icons.Rounded.Stop
                                running -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(if (large) 32.dp else 22.dp),
                        )
                    }
                }
            }

            if (sideBySide) {
                // On its side: the dial on the left, +1:00 and reset stacked to its right.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1.3f), contentAlignment = Alignment.Center) { dial(140.dp) }
                    Column(
                        Modifier.weight(1f).padding(start = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!idle) {
                            CardButton(onClick = onAddMinute, height = 44.dp, modifier = Modifier.widthIn(max = 96.dp).fillMaxWidth()) {
                                Text("+1:00", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            }
                            if (!finished) {
                                CardButton(onClick = onReset, height = 44.dp, modifier = Modifier.width(44.dp)) {
                                    Icon(Icons.Rounded.Refresh, stringResource(app.materialclock.R.string.stopwatch_reset))
                                }
                            }
                        }
                    }
                }
            } else {
                dial(RING_SIZE_DP.dp)

                Spacer(Modifier.height(12.dp))
                // A reset timer has no buttons, but keeps their room so cards in a row stay level.
                val buttonHeight = if (large) 64.dp else 40.dp
                Row(
                    Modifier.fillMaxWidth().height(buttonHeight),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    if (!idle) {
                        val addPress = remember { MutableInteractionSource() }
                        val resetPress = remember { MutableInteractionSource() }
                        CardButton(onClick = onAddMinute, height = buttonHeight, modifier = Modifier.weight(1f, fill = false).width(140.dp * pressGrow(addPress, by = 0.2f)), interaction = addPress) {
                            Text("+1:00", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        if (!finished) {
                            CardButton(onClick = onReset, height = buttonHeight, modifier = Modifier.width(buttonHeight * pressGrow(resetPress)), interaction = resetPress) {
                                Icon(Icons.Rounded.Refresh, stringResource(app.materialclock.R.string.stopwatch_reset))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardButton(
    onClick: () -> Unit,
    height: Dp,
    modifier: Modifier,
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = app.materialclock.ui.pressMorphShape(interaction, rest = height / 2),
        interactionSource = interaction,
        modifier = modifier.height(height),
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** Full size when it fits inside the ring, scaled down when it does not (hours). */
@Composable
private fun FittedTime(text: String, maxWidth: Dp, maxCap: Dp, color: Color) {
    val measurer = rememberTextMeasurer()
    val capHeight = with(LocalDensity.current) {
        val style = ClockFace.numerals(
            capHeight = maxCap,
            width = ClockFace.TIMER_WIDTH,
            weight = ClockFace.TIMER_WEIGHT,
            slashedZero = false,
        )
        val measured = measurer.measure(text, style).size.width.toDp()
        if (measured <= maxWidth) maxCap else maxCap * (maxWidth / measured)
    }
    Numerals(
        text = text,
        capHeight = capHeight,
        color = color,
        width = ClockFace.TIMER_WIDTH,
        weight = ClockFace.TIMER_WEIGHT,
        slashedZero = false,
    )
}

private fun clockText(secs: Long): String = if (secs >= 3600) {
    "%d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60)
} else {
    "%02d:%02d".format(secs / 60, secs % 60)
}

/** "1 minute, 23 seconds" in the app's language, from the platform's own unit names. */
private fun spokenDuration(d: Duration, locale: Locale): String {
    val s = d.seconds
    val parts = listOfNotNull(
        (s / 3600).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.HOUR) },
        (s % 3600 / 60).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.MINUTE) },
        (s % 60).takeIf { it > 0 }?.let { Measure(it, MeasureUnit.SECOND) },
    )
    return MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).formatMeasures(*parts.toTypedArray())
}
