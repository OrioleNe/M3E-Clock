package app.materialclock.ui.sheets

import androidx.compose.material3.SwitchDefaults
import app.materialclock.ui.pressGrow
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.outlined.Event
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePickerSelectionMode
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.materialclock.core.Alarm
import app.materialclock.data.WeekStart
import app.materialclock.data.order
import app.materialclock.ui.theme.Numerals
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * The alarm editor. Only Save writes the alarm; every other way out discards the changes.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditSheet(
    initial: Alarm,
    weekStart: WeekStart,
    onDismiss: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: ((Long) -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var label by rememberSaveable(initial.id) { mutableStateOf(initial.label) }
    var days by remember(initial.id) { mutableStateOf(initial.days) }
    var vibrate by rememberSaveable(initial.id) { mutableStateOf(initial.vibrate) }
    var soundUri by rememberSaveable(initial.id) { mutableStateOf(initial.soundUri) }
    var discard by remember(initial.id) { mutableStateOf(false) }
    var resumeDay by rememberSaveable(initial.id) { mutableStateOf(initial.resumeOnEpochDay) }
    var pickingDate by remember { mutableStateOf(false) }
    var onDate by rememberSaveable(initial.id) { mutableStateOf(initial.onDateEpochDay) }
    var pickingOnDate by remember { mutableStateOf(false) }

    val timeState = rememberTimePickerState(
        initialHour = initial.time.hour,
        initialMinute = initial.time.minute,
        // The system's own 12/24 preference, not the app's world-clock one: that setting belongs to
        // another tab, and a picker disagreeing with every other picker on the phone is a bug.
        is24Hour = true,
    )

    // Taking the sheet out of the screen makes it vanish; slide it down first, then act.
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    fun slideShut(then: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }

    /** Save runs this. */
    fun commitAndClose() {
        slideShut {
        if (!discard) {
            onSave(
                initial.copy(
                    time = LocalTime.of(timeState.hour, timeState.minute),
                    label = label.trim(),
                    days = days,
                    enabled = true,
                    vibrate = vibrate,
                    soundUri = soundUri,
                    resumeOnEpochDay = resumeDay,
                    onDateEpochDay = onDate,
                )
            )
        }
        onDismiss()
        }
    }

    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            // A null pick is "Im lặng", which is a legitimate choice and must be distinguishable
            // from "unset". Storing the literal string keeps that difference in one nullable field.
            soundUri = picked?.toString() ?: SILENT
        }
    }

    // Two columns are for a tablet or a computer. A phone keeps one column, on its side too.
    val twoColumns = app.materialclock.ui.isLandscapeLayout() &&
        androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600

    // Only Save saves. Tapping outside, swiping the sheet down and Back all leave the alarm as it was.
    ModalBottomSheet(
        onDismissRequest = { discard = true; onDismiss() },
        sheetState = sheetState,
        // Two columns need the width: the usual cap left margins either side and squeezed both.
        sheetMaxWidth = if (twoColumns) {
            960.dp
        } else {
            androidx.compose.material3.BottomSheetDefaults.SheetMaxWidth
        },
    ) {
        // Scrollable, so that on a short screen the sheet's own drag and the content's scroll can
        // hand a gesture back and forth. With a fixed-height column taller than the window, a drag
        // down that was let go half way left the sheet with nothing to settle against and it froze.
        Column(
            Modifier
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(bottom = 20.dp),
        ) {

            // Summary first, like the clock apps people already know: the time as plain text with an
            // Edit button, and the dial only inside a dialog. The old sheet held the dial inline and
            // grew taller than a short screen, which is what made it freeze when dragged.
            var editingTime by remember { mutableStateOf(false) }
            var textField by remember { mutableStateOf(0) } // 1 = name
            var draft by remember { mutableStateOf("") }
            // On a big screen on its side the time and the days go left and the settings go right.
            SplitLayout(
                split = twoColumns,
                left = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = EDGE),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A heading, not the dial's wide numerals: those are made for the picker and crowded
                // the Edit button into two lines.
                Text(
                    text = "%02d:%02d".format(timeState.hour, timeState.minute),
                    style = MaterialTheme.typography.headlineLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                val editPress = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = { editingTime = true },
                    shape = app.materialclock.ui.pressMorphShape(editPress, rest = 20.dp),
                    interactionSource = editPress,
                ) {
                    Text(
                        stringResource(app.materialclock.R.string.edit_time),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            DayToggles(
                order = weekStart.order(systemFirstDay()),
                selected = days,
                onToggle = { d ->
                    // Choosing a weekday means a repeating alarm: the single date no longer applies.
                    onDate = null
                    days = if (d in days) days - d else days + d
                },
            )

                },
                right = {
            val dateLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            val dateFormat = remember(dateLocale) {
                java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(dateLocale)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = EDGE),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SettingRow(
                    index = 0,
                    icon = Icons.Outlined.EventBusy,
                    title = stringResource(app.materialclock.R.string.alarm_pause_until),
                    value = resumeDay?.let { java.time.LocalDate.ofEpochDay(it).format(dateFormat) },
                    onClick = { pickingDate = true },
                ) {
                    AnimatedContent(
                        targetState = resumeDay == null,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.4f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.4f) + fadeOut())
                        },
                        label = "pause trailing",
                    ) { empty ->
                        if (empty) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                        } else {
                            androidx.compose.material3.IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = { resumeDay = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(app.materialclock.R.string.delete))
                            }
                        }
                    }
                }
                SettingRow(
                    index = 1,
                    icon = Icons.Outlined.Event,
                    title = stringResource(app.materialclock.R.string.alarm_on_date),
                    value = onDate?.let { java.time.LocalDate.ofEpochDay(it).format(dateFormat) },
                    onClick = { pickingOnDate = true },
                ) {
                    AnimatedContent(
                        targetState = onDate == null,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.4f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.4f) + fadeOut())
                        },
                        label = "date trailing",
                    ) { empty ->
                        if (empty) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                        } else {
                            androidx.compose.material3.IconButton(shapes = androidx.compose.material3.IconButtonDefaults.shapes(), onClick = { onDate = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(app.materialclock.R.string.delete))
                            }
                        }
                    }
                }
                SettingRow(
                    index = 1,
                    icon = Icons.Outlined.Edit,
                    title = stringResource(app.materialclock.R.string.alarm_label),
                    value = label.ifBlank { null },
                    onClick = { draft = label; textField = 1 },
                )
                SettingRow(
                    index = 2,
                    icon = Icons.Outlined.MusicNote,
                    title = stringResource(app.materialclock.R.string.alarm_sound),
                    value = ringtoneName(soundUri),
                    onClick = {
                        ringtonePicker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(app.materialclock.R.string.alarm_sound))
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                .putExtra(
                                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                    soundUri?.takeIf { it != SILENT }?.let(Uri::parse),
                                )
                        )
                    },
                )
                SettingRow(
                    index = 3,
                    icon = Icons.Outlined.Vibration,
                    title = stringResource(app.materialclock.R.string.alarm_vibrate),
                    value = null,
                    onClick = { vibrate = !vibrate },
                ) {
                    androidx.compose.material3.Switch(
                        checked = vibrate,
                        onCheckedChange = { vibrate = it },
                        thumbContent = if (vibrate) {
                            {
                                androidx.compose.material3.Icon(
                                    androidx.compose.material.icons.Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }

                },
            )

            if (editingTime) {
                val landscape = app.materialclock.ui.isLandscapeLayout()
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { editingTime = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    var appear by remember { mutableStateOf(false) }
                    androidx.compose.runtime.LaunchedEffect(Unit) { appear = true }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = appear,
                        enter = scaleIn(initialScale = 0.85f, animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                    ) {
                    androidx.compose.material3.Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        // Not surfaceContainerHigh: that is the dial pill's own colour, and on it the pill
                        // vanished and the numbers floated with no frame around them.
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.padding(12.dp).widthIn(max = if (landscape) 720.dp else 460.dp),
                    ) {
                        Column(
                            Modifier
                                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(vertical = 20.dp),
                        ) {
                            // The field and the dial are composed separately, so the pills can be
                            // sized by the numerals and there is no gap to remove. The dial is the
                            // library's own, driven by the same TimePickerState.
                            val toMinutes = { timeState.selection = TimePickerSelectionMode.Minute }
                            if (landscape) {
                                // Dial on the left; the time and OK on the right, with OK down in the
                                // bottom-right corner of the dialog instead of floating beside the
                                // readout. The row is as tall as the dial, and the right column
                                // stretches to that height.
                                Row(
                                    Modifier
                                        .padding(horizontal = 16.dp)
                                        .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    PillDial(state = timeState, modifier = Modifier.weight(1f), onHourPicked = toMinutes)
                                    Column(Modifier.weight(1f).fillMaxHeight()) {
                                        Spacer(Modifier.weight(1f))
                                        WideTimeField(state = timeState)
                                        Spacer(Modifier.weight(1f))
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { editingTime = false }) {
                                                Text(stringResource(android.R.string.ok))
                                            }
                                        }
                                    }
                                }
                            } else {
                                WideTimeField(state = timeState)
                                Spacer(Modifier.height(8.dp))
                                PillDial(
                                    state = timeState,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    // Picking an hour moves on to minutes, because nobody sets an alarm
                                    // for exactly o'clock and then stops.
                                    onHourPicked = toMinutes,
                                )
                                Row(Modifier.fillMaxWidth().padding(end = 16.dp), horizontalArrangement = Arrangement.End) {
                                    androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { editingTime = false }) {
                                        Text(stringResource(android.R.string.ok))
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }

            if (textField != 0) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { textField = 0 },
                    title = { Text(stringResource(app.materialclock.R.string.alarm_label)) },
                    text = {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it.take(60) },
                            singleLine = true,
                        )
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                            label = draft
                            textField = 0
                        }) { Text(stringResource(app.materialclock.R.string.save)) }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { textField = 0 }) {
                            Text(stringResource(app.materialclock.R.string.cancel))
                        }
                    },
                )
            }

            if (pickingDate) {
                val tomorrowUtc = java.time.LocalDate.now().plusDays(1)
                    .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                val pickerState = androidx.compose.material3.rememberDatePickerState(
                    initialSelectedDateMillis = resumeDay?.let { java.time.LocalDate.ofEpochDay(it).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
                        ?.coerceAtLeast(tomorrowUtc) ?: tomorrowUtc,
                    selectableDates = object : androidx.compose.material3.SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= tomorrowUtc
                    },
                )
                androidx.compose.material3.DatePickerDialog(
                    onDismissRequest = { pickingDate = false },
                    confirmButton = {
                        androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                            pickerState.selectedDateMillis?.let {
                                resumeDay = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toEpochDay()
                            }
                            pickingDate = false
                        }) { Text(stringResource(app.materialclock.R.string.save)) }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { pickingDate = false }) {
                            Text(stringResource(app.materialclock.R.string.cancel))
                        }
                    },
                ) { androidx.compose.material3.DatePicker(state = pickerState) }
            }
            if (pickingOnDate) {
                val todayUtc = java.time.LocalDate.now()
                    .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                val onDateState = androidx.compose.material3.rememberDatePickerState(
                    initialSelectedDateMillis = onDate?.let {
                        java.time.LocalDate.ofEpochDay(it).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                    }?.coerceAtLeast(todayUtc) ?: todayUtc,
                    selectableDates = object : androidx.compose.material3.SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc
                    },
                )
                androidx.compose.material3.DatePickerDialog(
                    onDismissRequest = { pickingOnDate = false },
                    confirmButton = {
                        androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                            onDateState.selectedDateMillis?.let {
                                onDate = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toEpochDay()
                                // A dated alarm does not repeat, so the weekdays are cleared with it.
                                days = emptySet()
                                resumeDay = null
                            }
                            pickingOnDate = false
                        }) { Text(stringResource(app.materialclock.R.string.save)) }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { pickingOnDate = false }) {
                            Text(stringResource(app.materialclock.R.string.cancel))
                        }
                    },
                ) { androidx.compose.material3.DatePicker(state = onDateState) }
            }

            Spacer(Modifier.height(18.dp))
            // Same shape, different colour and width, which is the spec's "do" for a group of
            // buttons, but the colour now says what each one *does*. An earlier version used
            // `ButtonGroup`'s `clickableItem`, which renders every item identically and offers no
            // colour parameter, so Delete and Save looked like the same decision.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = EDGE),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onDelete != null) {
                    val delPress = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        shape = app.materialclock.ui.pressMorphShape(delPress, rest = ROW_H / 2),
                        interactionSource = delPress,
                        onClick = { slideShut { onDelete(initial.id); onDismiss() } },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.weight(pressGrow(delPress, 1f, by = 0.6f)).height(ROW_H),
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, Modifier.size(20.dp))
                    }
                }
                // Outlined, because discarding is a retreat and should not compete for the eye.
                val cancelPress = remember { MutableInteractionSource() }
                OutlinedButton(
                    shape = app.materialclock.ui.pressMorphShape(cancelPress, rest = ROW_H / 2),
                    interactionSource = cancelPress,
                    onClick = { discard = true; slideShut(onDismiss) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(pressGrow(cancelPress, 1.2f)).height(ROW_H),
                ) {
                    Text(stringResource(app.materialclock.R.string.cancel), style = MaterialTheme.typography.labelLargeEmphasized)
                }
                val savePress = remember { MutableInteractionSource() }
                Button(
                    shape = app.materialclock.ui.pressMorphShape(savePress, rest = ROW_H / 2),
                    interactionSource = savePress,
                    onClick = { commitAndClose() },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(pressGrow(savePress, if (onDelete != null) 1.8f else 2.4f)).height(ROW_H),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(app.materialclock.R.string.save), style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }
}

/**
 * Hour and minute as two pills that **hug their digits**.
 *
 * The library's selector is a fixed 96 x 80 dp box, which is portrait, and portrait is the wrong
 * proportion for numerals that are half again as wide as they are tall. These are built from
 * [Numerals], whose box *is* its ink, so the pill is exactly the digits plus a constant padding:
 * short because the cap height is 30 dp, wide because `wdth` 151 makes each digit 1.55 x that.
 * Nothing is guessed and nothing is left over.
 *
 * Tapping a pill sets `TimePickerState.selection`, which is the same public property the library's
 * own display writes, so the dial follows without any wiring between them.
 */
@Composable
private fun WideTimeField(state: TimePickerState) {
    val hour = if (state.is24hour) state.hour else ((state.hour % 12).takeIf { it != 0 } ?: 12)
    val onHour = state.selection == TimePickerSelectionMode.Hour

    // Typing the time. The first tap on a pill only points the dial at it, so you can still sweep a
    // value; tapping the pill that is already selected opens the number keyboard.
    var editing by remember { mutableStateOf<TimePickerSelectionMode?>(null) }
    var typed by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun finishEditing() {
        editing = null
        typed = ""
        keyboard?.hide()
        focusManager.clearFocus()
    }

    fun moveToMinutes() {
        state.selection = TimePickerSelectionMode.Minute
        editing = TimePickerSelectionMode.Minute
        typed = ""
    }

    fun onTyped(raw: String) {
        val mode = editing ?: return
        var digits = raw.filter { it.isDigit() }.take(2)
        if (mode == TimePickerSelectionMode.Hour) {
            val max = if (state.is24hour) 23 else 12
            var done = false
            // A first digit that cannot start a valid two-digit hour is the whole hour: 7 is 07.
            if (digits.length == 1) done = digits[0].digitToInt() > max / 10
            if (digits.length == 2) {
                val v = digits.toInt()
                if (if (state.is24hour) v <= 23 else v in 1..12) done = true else digits = digits.take(1)
            }
            typed = digits
            // The dial follows each digit as it is typed.
            if (digits.isNotEmpty()) {
                val v = digits.toInt()
                state.hour = if (state.is24hour) v else (v % 12) + if (state.hour >= 12) 12 else 0
            }
            if (done) moveToMinutes()
        } else {
            val done = digits.length == 2 || (digits.length == 1 && digits[0].digitToInt() > 5)
            typed = digits
            if (digits.isNotEmpty()) state.minute = digits.toInt()
            if (done) finishEditing()
        }
    }

    // Picking on the dial while typing hands the field back to the dial.
    LaunchedEffect(state.selection) {
        if (editing != null && editing != state.selection) finishEditing()
    }

    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = EDGE),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FieldPill(
                text = if (editing == TimePickerSelectionMode.Hour && typed.isNotEmpty()) typed.padStart(2, '0') else "%02d".format(hour),
                selected = onHour,
                editing = editing == TimePickerSelectionMode.Hour,
                onClick = {
                    if (onHour) {
                        if (editing == null) { typed = ""; editing = TimePickerSelectionMode.Hour }
                    } else {
                        state.selection = TimePickerSelectionMode.Hour
                        if (editing != null) { editing = TimePickerSelectionMode.Hour; typed = "" }
                    }
                },
            )
            Text(
                ":",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            FieldPill(
                text = if (editing == TimePickerSelectionMode.Minute && typed.isNotEmpty()) typed.padStart(2, '0') else "%02d".format(state.minute),
                selected = !onHour,
                editing = editing == TimePickerSelectionMode.Minute,
                onClick = {
                    if (!onHour) {
                        if (editing == null) { typed = ""; editing = TimePickerSelectionMode.Minute }
                    } else {
                        state.selection = TimePickerSelectionMode.Minute
                        if (editing != null) { editing = TimePickerSelectionMode.Minute; typed = "" }
                    }
                },
            )
            if (!state.is24hour) {
                Spacer(Modifier.width(10.dp))
                // AM over PM has to come to exactly the pill's height, gap included, because the two
                // columns sit side by side and any surplus reads as the meridiem being misaligned
                // rather than as a generous gap. Both chip heights are therefore derived from the pill
                // rather than set: whatever the digits' cap height becomes, this follows it.
                Column(verticalArrangement = Arrangement.spacedBy(MERIDIEM_GAP)) {
                    MeridiemChip("AM", state.hour < 12) { if (state.hour >= 12) state.hour -= 12 }
                    MeridiemChip("PM", state.hour >= 12) { if (state.hour < 12) state.hour += 12 }
                }
            }
        }
        if (editing != null) {
            // The keyboard's receiver. It draws nothing; the pill shows what has been typed.
            var hadFocus by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
            BasicTextField(
                value = typed,
                onValueChange = { onTyped(it) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(1.dp)
                    .alpha(0f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focus ->
                        if (focus.isFocused) hadFocus = true else if (hadFocus) finishEditing()
                    },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = if (editing == TimePickerSelectionMode.Hour) ImeAction.Next else ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { finishEditing() }, onNext = { moveToMinutes() }),
            )
        }
    }
}

@Composable
private fun FieldPill(text: String, selected: Boolean, editing: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "pill container",
    )
    val ink by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        label = "pill ink",
    )
    // Selected is a squarer shape than unselected, and a press tightens it further.
    val interaction = remember { MutableInteractionSource() }
    Surface(
        color = container,
        shape = app.materialclock.ui.pressMorphShape(interaction, rest = if (selected) 18.dp else FIELD_PILL_H / 2),
        interactionSource = interaction,
        border = if (editing) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        onClick = onClick,
    ) {
        // The vertical padding lives inside the animated content, so the clip that AnimatedContent
        // applies is the whole pill. With the digits' own height as the clip, a value that was still
        // rolling while the dial was dragged showed only half of itself.
        Box(Modifier.padding(horizontal = 22.dp)) {
            // The digits change in place. They used to roll up and down, which was tiring to watch
            // while the dial was being dragged, so the swap is now instant.
            AnimatedContent(
                targetState = text,
                transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                label = "pill digits",
            ) { shown ->
                Box(Modifier.padding(vertical = FIELD_PAD_V)) {
                    Numerals(
                        text = shown,
                        capHeight = FIELD_CAP,
                        color = ink,
                        width = 151f,
                        weight = 460,
                    )
                }
            }
        }
    }
}

@Composable
private fun MeridiemChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val chipColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "meridiem container",
    )
    val chipInk by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "meridiem ink",
    )
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier.height(MERIDIEM_CHIP_H),
        color = chipColor,
        contentColor = chipInk,
        shape = app.materialclock.ui.pressMorphShape(interaction, rest = MERIDIEM_CHIP_H / 2, pressed = 8.dp),
        interactionSource = interaction,
        onClick = onClick,
    ) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

/** One inset for every row in the sheet, so nothing is a pixel out of line with anything else. */
private val EDGE = 24.dp
private val ROW_H = 56.dp
private val FIELD_CAP = 30.dp
private val FIELD_PAD_V = 14.dp
/** The digits' ink plus its padding: [FieldPill]'s height, and the one the meridiem must match. */
private val FIELD_PILL_H = FIELD_CAP + FIELD_PAD_V * 2
private val MERIDIEM_GAP = 4.dp
private val MERIDIEM_CHIP_H = (FIELD_PILL_H - MERIDIEM_GAP) / 2


/**
 * Digits wider than they are tall.
 *
 * `wdth` 151 is the top of Google Sans Flex's width axis. Paired with a cap height well under the
 * advance it produces numerals that read as *set into* a wide pill rather than dropped into one.
 * That is the opposite of the ultra-condensed 25 the alarm grid uses, and deliberately so: the
 * grid is a wall of numerals and this is one field.
 */


/** The literal stored for a deliberately silent alarm, as distinct from "never chose one". */
const val SILENT = "silent"

/**
 * How much of the screen a sheet may take.
 *
 * The remainder is what makes it legible as a sheet rather than a screen: you can see what you came
 * from, and dragging down is obviously the way back.
 */
const val SHEET_MAX_FRACTION = 0.88f

@Composable
private fun ringtoneName(uri: String?): String {
    val context = LocalContext.current
    val defaultSound = context.getString(app.materialclock.R.string.default_alarm_sound)
    val silent = context.getString(app.materialclock.R.string.silent)
    return remember(uri) {
        when {
            uri == null -> defaultSound
            uri == SILENT -> silent
            else -> runCatching {
                RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
            }.getOrNull() ?: defaultSound
        }
    }
}

/**
 * Seven day toggles.
 *
 * [ToggleButton] is the M3 Expressive control for exactly this case, a persistent on/off whose
 * *shape* changes with state, not only its fill. Its default shape set is the round-to-squircle
 * pair, which is the tactic that makes a selected day readable without relying on colour alone.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayToggles(order: List<DayOfWeek>, selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EDGE - 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        order.forEach { day ->
            ToggleButton(
                checked = day in selected,
                onCheckedChange = { onToggle(day) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(1f).height(52.dp),
            ) {
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The locale's own first day, used when the setting says "system default". */
fun systemFirstDay(): DayOfWeek =
    java.time.temporal.WeekFields.of(Locale.getDefault()).firstDayOfWeek

/**
 * One line of the alarm sheet: icon, title, the current value, and whatever sits at the end.
 * Expressive touches: it rises into place with a spring, staggered by [index]; its corners tighten
 * while pressed; and a value that changes grows or shrinks the row smoothly instead of jumping.
 */
@Composable
private fun SettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String?,
    onClick: () -> Unit,
    index: Int = 0,
    trailing: (@Composable () -> Unit)? = null,
) {
    val press = remember { MutableInteractionSource() }
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(60L + index * 45L)
        shown = true
    }
    val rise by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "row rise",
    )
    val lift = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = app.materialclock.ui.pressMorphShape(press, rest = 20.dp, pressed = 8.dp),
        interactionSource = press,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = rise.coerceIn(0f, 1f)
                translationY = (1f - rise) * lift
            },
    ) {
        Row(
            Modifier
                .padding(start = 16.dp, end = if (trailing != null) 8.dp else 16.dp)
                .defaultMinSize(minHeight = 56.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            // The value sits under its name, not beside it: side by side, a long ringtone name took
            // the width and left the name one syllable to a line.
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                AnimatedContent(
                    targetState = value,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "row value",
                ) { shownValue ->
                    if (shownValue != null) {
                        Text(
                            shownValue,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

/** Two columns when [split], otherwise the two parts one after the other as a single column. */
@Composable
private fun SplitLayout(split: Boolean, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    if (split) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { left() }
            Column(Modifier.weight(1f)) { right() }
        }
    } else {
        left()
        right()
    }
}
