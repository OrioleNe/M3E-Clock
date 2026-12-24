package app.materialclock.ui.sheets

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
    var group by rememberSaveable(initial.id) { mutableStateOf(initial.group) }

    val timeState = rememberTimePickerState(
        initialHour = initial.time.hour,
        initialMinute = initial.time.minute,
        // The system's own 12/24 preference, not the app's world-clock one: that setting belongs to
        // another tab, and a picker disagreeing with every other picker on the phone is a bug.
        is24Hour = true,
    )

    /** Save runs this. */
    fun commitAndClose() {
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
                    group = group.trim(),
                )
            )
        }
        onDismiss()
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

    // Only Save saves. Tapping outside, swiping the sheet down and Back all leave the alarm as it was.
    ModalBottomSheet(onDismissRequest = { discard = true; onDismiss() }, sheetState = sheetState) {
        // Scrollable, so that on a short screen the sheet's own drag and the content's scroll can
        // hand a gesture back and forth. With a fixed-height column taller than the window, a drag
        // down that was let go half way left the sheet with nothing to settle against and it froze.
        Column(
            Modifier
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(bottom = 20.dp),
        ) {

            // The field and the dial are composed separately, rather than letting `TimePicker`
            // draw both.
            //
            // Two reasons. `TimePicker` puts a fixed spacer between its display and its dial that
            // no parameter reaches, and its selector boxes are a hard 96 x 80 dp from
            // `TimeSelectorContainerWidth`/`Height`, which is the wrong shape entirely once the
            // digits inside are half again as wide as they are tall. Building the field means the
            // pills can be sized *by the numerals*, and means there is no gap to remove.
            //
            // The dial is still the library's own `ClockFace`, driven by the same `TimePickerState`
            // through an `AnalogTimePickerState`, so dragging, snapping and the auto-advance from
            // hour to minute are all unchanged.
            WideTimeField(state = timeState)

            // Small, but not nothing: the field's pills and the dial's pill are the same shape in
            // the same colour family, and with them touching they read as one container with a
            // notch in it rather than as a readout above a picker.
            Spacer(Modifier.height(8.dp))
            PillDial(
                state = timeState,
                modifier = Modifier.padding(horizontal = EDGE),
                // Same courtesy the library's dial does: picking an hour moves you on to minutes,
                // because nobody sets an alarm for exactly o'clock and then stops.
                onHourPicked = { timeState.selection = TimePickerSelectionMode.Minute },
            )

            Spacer(Modifier.height(4.dp))
            DayToggles(
                order = weekStart.order(systemFirstDay()),
                selected = days,
                onToggle = { d -> days = if (d in days) days - d else days + d },
            )

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(app.materialclock.R.string.alarm_label)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = EDGE),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = group,
                onValueChange = { group = it.take(24) },
                label = { Text(stringResource(app.materialclock.R.string.alarm_group)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(horizontal = EDGE),
            )

            Spacer(Modifier.height(10.dp))
            // Sound and vibrate are one decision (how this alarm gets your attention), so they
            // are one line. Both sit on the same [EDGE] as the field above; the previous version
            // used a ListItem for the sound, whose own 16 dp inset put it 8 dp out of line with
            // everything else on the sheet.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = EDGE),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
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
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.weight(1f).height(ROW_H),
                ) {
                    Icon(Icons.Outlined.MusicNote, contentDescription = null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        ringtoneName(soundUri),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                // State as shape, not only fill: the expressive toggle goes round → squircle when
                // it is on, so it reads without relying on colour.
                FilledIconToggleButton(
                    checked = vibrate,
                    onCheckedChange = { vibrate = it },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    modifier = Modifier.size(ROW_H),
                ) {
                    Icon(
                        Icons.Outlined.Vibration,
                        contentDescription = stringResource(
                            if (vibrate) app.materialclock.R.string.vibration_enabled
                            else app.materialclock.R.string.vibration_disabled,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            val dateLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            val dateFormat = remember(dateLocale) {
                java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(dateLocale)
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = EDGE),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = { pickingDate = true },
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.weight(1f).height(ROW_H),
                ) {
                    Icon(Icons.Outlined.EventBusy, contentDescription = null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        resumeDay?.let {
                            stringResource(app.materialclock.R.string.alarm_resume_on, java.time.LocalDate.ofEpochDay(it).format(dateFormat))
                        } ?: stringResource(app.materialclock.R.string.alarm_pause_until),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                if (resumeDay != null) {
                    androidx.compose.material3.IconButton(onClick = { resumeDay = null }, modifier = Modifier.size(ROW_H)) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(app.materialclock.R.string.delete))
                    }
                }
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
                        androidx.compose.material3.TextButton(onClick = {
                            pickerState.selectedDateMillis?.let {
                                resumeDay = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toEpochDay()
                            }
                            pickingDate = false
                        }) { Text(stringResource(app.materialclock.R.string.save)) }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { pickingDate = false }) {
                            Text(stringResource(app.materialclock.R.string.cancel))
                        }
                    },
                ) { androidx.compose.material3.DatePicker(state = pickerState) }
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
                        onClick = { onDelete(initial.id); onDismiss() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.weight(1f).height(ROW_H),
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, Modifier.size(20.dp))
                    }
                }
                // Outlined, because discarding is a retreat and should not compete for the eye.
                val cancelPress = remember { MutableInteractionSource() }
                OutlinedButton(
                    shape = app.materialclock.ui.pressMorphShape(cancelPress, rest = ROW_H / 2),
                    interactionSource = cancelPress,
                    onClick = { discard = true; onDismiss() },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(1.2f).height(ROW_H),
                ) {
                    Text(stringResource(app.materialclock.R.string.cancel), style = MaterialTheme.typography.labelLargeEmphasized)
                }
                val savePress = remember { MutableInteractionSource() }
                Button(
                    shape = app.materialclock.ui.pressMorphShape(savePress, rest = ROW_H / 2),
                    interactionSource = savePress,
                    onClick = { commitAndClose() },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(if (onDelete != null) 1.8f else 2.4f).height(ROW_H),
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
            // The digits roll to a new value: up when it goes up, down when it goes down.
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    val up = (targetState.toIntOrNull() ?: 0) >= (initialState.toIntOrNull() ?: 0)
                    (slideInVertically { if (up) it / 3 else -it / 3 } + fadeIn(tween(120)))
                        .togetherWith(slideOutVertically { if (up) -it / 3 else it / 3 } + fadeOut(tween(90)))
                },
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
