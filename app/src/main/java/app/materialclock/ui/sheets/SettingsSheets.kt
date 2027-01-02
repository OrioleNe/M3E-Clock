package app.materialclock.ui.sheets

import app.materialclock.ui.mouseScrollable
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.materialclock.data.ClockSettings
import app.materialclock.data.DarkMode
import app.materialclock.data.DismissMode
import app.materialclock.data.HourFormat
import app.materialclock.data.VolumeButtonAction
import app.materialclock.data.WeekStart
import app.materialclock.core.CityNames
import app.materialclock.ui.theme.Palette
import app.materialclock.widget.ClockWidgetProvider
import app.materialclock.widget.WidgetEntryPoints
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One app-wide settings sheet, grouped by feature and opened from the app menu or title.
 *
 * Preferences stay out of the main screens; their shared sheet is only a tap away when needed.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlarmSettingsSection(
    settings: ClockSettings,
    onChange: ((ClockSettings) -> ClockSettings) -> Unit,
) {
        Column(Modifier.padding(bottom = 16.dp)) {
            SheetTitle(stringResource(app.materialclock.R.string.section_alarm_settings), compact = true)

            ChoiceRow(
                title = stringResource(app.materialclock.R.string.dismiss_mode),
                value = settings.alarms.dismissMode,
                options = DismissMode.entries,
                label = { stringResource(it.labelRes) },
                onSelect = { v -> onChange { it.copy(alarms = it.alarms.copy(dismissMode = v)) } },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.alarm_pre_notice),
                subtitle = stringResource(app.materialclock.R.string.alarm_pre_notice_hint),
                checked = settings.alarms.preNotice,
                onChange = { v -> onChange { it.copy(alarms = it.alarms.copy(preNotice = v)) } },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.alarm_math),
                subtitle = stringResource(app.materialclock.R.string.alarm_math_hint),
                checked = settings.alarms.mathToDismiss,
                onChange = { v ->
                    onChange {
                        it.copy(alarms = it.alarms.copy(mathToDismiss = v, shakeToDismiss = it.alarms.shakeToDismiss && !v))
                    }
                },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.alarm_shake),
                subtitle = stringResource(app.materialclock.R.string.alarm_shake_hint),
                checked = settings.alarms.shakeToDismiss,
                onChange = { v ->
                    onChange {
                        it.copy(alarms = it.alarms.copy(shakeToDismiss = v, mathToDismiss = it.alarms.mathToDismiss && !v))
                    }
                },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.alarm_escalate),
                subtitle = stringResource(app.materialclock.R.string.alarm_escalate_hint),
                checked = settings.alarms.escalateOnSnooze,
                onChange = { v -> onChange { it.copy(alarms = it.alarms.copy(escalateOnSnooze = v)) } },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.alarm_speak_time),
                subtitle = stringResource(app.materialclock.R.string.alarm_speak_time_hint),
                checked = settings.alarms.speakTime,
                onChange = { v -> onChange { it.copy(alarms = it.alarms.copy(speakTime = v)) } },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.alarm_sunrise),
                subtitle = stringResource(app.materialclock.R.string.alarm_sunrise_hint),
                checked = settings.alarms.sunriseScreen,
                onChange = { v -> onChange { it.copy(alarms = it.alarms.copy(sunriseScreen = v)) } },
            )
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.silence_after),
                value = settings.alarms.silenceAfterMinutes,
                // 0 is "Không bao giờ" (it rings until it is dismissed). Worth offering and worth putting
                // last rather than first: it is the answer for someone the default fails, not the
                // one to fall into by scrolling.
                options = listOf(1, 5, 10, 15, 20, 25, 0),
                label = { minutesLabel(it) },
                onSelect = { v -> onChange { it.copy(alarms = it.alarms.copy(silenceAfterMinutes = v)) } },
            )
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.snooze_duration),
                value = settings.alarms.snoozeMinutes,
                options = (1..30).toList(),
                label = { minutesLabel(it) },
                onSelect = { v -> onChange { it.copy(alarms = it.alarms.copy(snoozeMinutes = v)) } },
            )
            AlarmVolumeRow()
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.volume_ramp),
                value = settings.alarms.volumeRampSeconds,
                options = rampOptions(),
                label = { secondsLabel(it) },
                onSelect = { v ->
                    onChange { it.copy(alarms = it.alarms.copy(volumeRampSeconds = v)) }
                },
            )
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.alarm_volume_buttons),
                value = settings.alarms.volumeButtonAction,
                options = VolumeButtonAction.entries,
                label = { stringResource(it.labelRes) },
                onSelect = { v ->
                    onChange { it.copy(alarms = it.alarms.copy(volumeButtonAction = v)) }
                },
                forceDialog = true,
            )
            FullScreenIntentRow()
            RingPopupRow()
            TestAlarmRow()
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.week_starts),
                // "System" is no longer offered: the person picks a day. A setting still stored as
                // System shows the day the system would have used.
                value = settings.alarms.weekStart.let { saved ->
                    if (saved == WeekStart.SYSTEM) {
                        WeekStart.entries.firstOrNull { it.day == systemFirstDay() } ?: WeekStart.MONDAY
                    } else {
                        saved
                    }
                },
                options = WeekStart.entries.filter { it != WeekStart.SYSTEM },
                label = { weekStartLabel(it) },
                onSelect = { v -> onChange { it.copy(alarms = it.alarms.copy(weekStart = v)) } },
            )

        }
    
}

/**
 * Add a clock widget, and edit any already placed.
 *
 * This exists because `widgetFeatures="reconfigurable"` is explicitly only a *hint* to the host.
 * Several launchers have never offered a reconfigure affordance, and on those a placed widget would
 * otherwise be uneditable forever. Listing the live ids from `AppWidgetManager` means the app can
 * always get back to one.
 */
@Composable
private fun WidgetRows() {
    val context = LocalContext.current
    if (WidgetEntryPoints.canPin(context)) {
        NavigateRow(
            title = stringResource(app.materialclock.R.string.add_clock_widget),
            subtitle = stringResource(app.materialclock.R.string.widget_long_press_hint),
            onClick = { WidgetEntryPoints.requestPin(context) },
        )
    } else {
        NavigateRow(
            title = stringResource(app.materialclock.R.string.clock_widget),
            subtitle = stringResource(app.materialclock.R.string.widget_add_from_launcher_hint),
            onClick = {},
        )
    }
}

/**
 * Offers the full-screen-intent grant, and only when it is missing.
 *
 * From Android 14 `USE_FULL_SCREEN_INTENT` is no longer install-granted to anything but calling
 * apps; for everyone else the declared permission is downgraded to a heads-up banner, which is
 * how a ringing alarm ends up as a notification you have to find rather than a screen you cannot
 * miss. `canUseFullScreenIntent()` is the documented way to ask, and
 * `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT` the documented way to send the user to grant it.
 *
 * It is a row rather than a launch-time dialog on purpose: the app is perfectly usable without it,
 * and prompting for a special permission before the user has set a single alarm is how permission
 * prompts get dismissed reflexively.
 */
@Composable
private fun FullScreenIntentRow() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    val context = LocalContext.current
    val nm = context.getSystemService(android.app.NotificationManager::class.java)
    // Re-read on every recomposition rather than remembering: the user grants this in Settings and
    // comes back, and a cached value would still say "not allowed" on their return.
    if (nm?.canUseFullScreenIntent() != false) return
    NavigateRow(
        title = stringResource(app.materialclock.R.string.full_screen_alarm),
        subtitle = stringResource(app.materialclock.R.string.full_screen_alarm_hint),
        onClick = {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(android.net.Uri.parse("package:${context.packageName}"))
                )
            }
        },
    )
}

/** Offers the floating card until "display over other apps" has been allowed. */
@Composable
private fun RingPopupRow() {
    val context = LocalContext.current
    if (android.provider.Settings.canDrawOverlays(context)) return
    NavigateRow(
        title = stringResource(app.materialclock.R.string.ring_popup),
        subtitle = stringResource(app.materialclock.R.string.ring_popup_hint),
        onClick = {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        .setData(android.net.Uri.parse("package:${context.packageName}"))
                )
            }
        },
    )
}

/**
 * The palette picker: a swatch per scheme, showing the three accents it actually produces.
 *
 * A single dot would be a lie here: the Expressive variant's whole point is that secondary and
 * tertiary rotate away from the seed, so two palettes with similar primaries can be completely
 * different to use. The swatch is a three-stop gradient of primary, tertiary and secondary for
 * that reason.
 */
@Composable
private fun PaletteRow(
    dynamic: Boolean,
    selected: Palette,
    onDynamic: () -> Unit,
    onSelect: (Palette) -> Unit,
) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val context = LocalContext.current
    val wallpaper = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) {
            androidx.compose.material3.dynamicDarkColorScheme(context)
        } else {
            androidx.compose.material3.dynamicLightColorScheme(context)
        }
    } else {
        null
    }

    val swatchRow = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyRow(
        state = swatchRow,
        modifier = Modifier.mouseScrollable(swatchRow),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (wallpaper != null) {
            item(key = "wallpaper") {
                Swatch(stringResource(app.materialclock.R.string.wallpaper), wallpaper, dynamic, onDynamic)
            }
        }
        items(Palette.entries, key = { it.name }) { palette ->
            Swatch(
                name = palette.displayName,
                scheme = if (dark) palette.dark else palette.light,
                selected = !dynamic && palette == selected,
                onClick = { onSelect(palette) },
            )
        }
    }
}

@Composable
private fun Swatch(
    name: String,
    scheme: androidx.compose.material3.ColorScheme,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        0f to scheme.primary,
                        0.5f to scheme.tertiary,
                        1f to scheme.secondary,
                    )
                )
                .border(
                    width = if (selected) 3.dp else 0.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        androidx.compose.ui.graphics.Color.Transparent
                    },
                    shape = CircleShape,
                )
                .clickable(role = Role.RadioButton, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/**
 * Appearance and widgets, on the Stopwatch tab.
 *
 * They are app-wide rather than stopwatch-specific, and they used to hang off the alarm sheet
 * purely because that was the first sheet to exist. That made the longest settings screen in the
 * app the one for the feature with the most settings of its own. Stopwatch had none at all, so the
 * two shared concerns live here and each sheet is now about one thing.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsSection(
    settings: ClockSettings,
    onChange: ((ClockSettings) -> ClockSettings) -> Unit,
    onBackupExportRequested: () -> Unit,
    onBackupRestoreRequested: () -> Unit,
) {
        Column(Modifier.padding(bottom = 16.dp)) {
            SheetTitle(stringResource(app.materialclock.R.string.section_appearance), compact = true)
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.theme_mode),
                value = settings.theme.darkMode,
                options = DarkMode.entries,
                label = { stringResource(it.labelRes) },
                onSelect = { v -> onChange { it.copy(theme = it.theme.copy(darkMode = v)) } },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.amoled_black),
                subtitle = stringResource(app.materialclock.R.string.amoled_black_hint),
                checked = settings.theme.amoledBlack,
                onChange = { v -> onChange { it.copy(theme = it.theme.copy(amoledBlack = v)) } },
            )
            val panelContext = LocalContext.current
            var panel by remember { mutableStateOf(app.materialclock.data.PanelType.preference(panelContext)) }
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.panel_type),
                value = panel,
                options = app.materialclock.data.PanelPref.entries,
                label = { stringResource(it.labelRes) },
                onSelect = { v ->
                    panel = v
                    app.materialclock.data.PanelType.set(panelContext, v)
                },
            )

            // Always on show, with the wallpaper as the first swatch rather than as a switch
            // somewhere above them. Hiding the palettes behind "wallpaper colours: off" meant that
            // on a fresh install, where wallpaper colour is the default, the theme picker looked
            // like it did not exist.
            PaletteRow(
                dynamic = settings.theme.dynamicColor,
                selected = settings.theme.palette,
                onDynamic = { onChange { it.copy(theme = it.theme.copy(dynamicColor = true)) } },
                onSelect = { v ->
                    onChange { it.copy(theme = it.theme.copy(palette = v, dynamicColor = false)) }
                },
            )

            SectionLabel(stringResource(app.materialclock.R.string.section_widgets))
            WidgetRows()
            BackupRows(onBackupExportRequested, onBackupRestoreRequested)

        }
    
}

@Composable
private fun BackupRows(
    onExportRequested: () -> Unit,
    onRestoreRequested: () -> Unit,
) {
    var confirmRestore by remember { mutableStateOf(false) }
    NavigateRow(
        title = stringResource(app.materialclock.R.string.backup_data),
        subtitle = stringResource(app.materialclock.R.string.backup_data_hint),
        onClick = onExportRequested,
    )
    NavigateRow(
        title = stringResource(app.materialclock.R.string.restore_data),
        subtitle = stringResource(app.materialclock.R.string.restore_data_hint),
        onClick = { confirmRestore = true },
    )
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(app.materialclock.R.string.restore_confirm_title)) },
            text = { Text(stringResource(app.materialclock.R.string.restore_confirm_message)) },
            confirmButton = {
                TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = {
                    confirmRestore = false
                    onRestoreRequested()
                }) { Text(stringResource(app.materialclock.R.string.choose_file)) }
            },
            dismissButton = {
                TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { confirmRestore = false }) { Text(stringResource(app.materialclock.R.string.cancel)) }
            },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WorldSettingsSection(
    settings: ClockSettings,
    onChange: ((ClockSettings) -> ClockSettings) -> Unit,
) {
        val context = LocalContext.current
        Column(Modifier.padding(bottom = 16.dp)) {
            SheetTitle(stringResource(app.materialclock.R.string.section_world_settings), compact = true)
            SwitchRow(
                title = stringResource(app.materialclock.R.string.show_seconds),
                checked = settings.world.showSeconds,
                onChange = { v -> onChange { it.copy(world = it.world.copy(showSeconds = v)) } },
            )
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.time_format),
                value = settings.world.hourFormat.let { saved ->
                    if (saved == HourFormat.SYSTEM) {
                        if (android.text.format.DateFormat.is24HourFormat(LocalContext.current)) HourFormat.H24 else HourFormat.H12
                    } else {
                        saved
                    }
                },
                options = listOf(HourFormat.H12, HourFormat.H24),
                label = { stringResource(it.labelRes) },
                onSelect = { v -> onChange { it.copy(world = it.world.copy(hourFormat = v)) } },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.auto_home_clock),
                subtitle = stringResource(app.materialclock.R.string.auto_home_clock_hint),
                checked = settings.world.autoHomeClock,
                onChange = { v ->
                    onChange {
                        it.copy(
                            world = it.world.copy(
                                autoHomeClock = v,
                                homeTimeZoneId = it.world.homeTimeZoneId ?: ZoneId.systemDefault().id,
                            )
                        )
                    }
                },
            )
            HomeTimeZoneRow(settings, onChange)
            NavigateRow(
                title = stringResource(app.materialclock.R.string.change_date_time),
                subtitle = null,
                onClick = {
                    try {
                        context.startActivity(Intent(AndroidSettings.ACTION_DATE_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, context.getString(app.materialclock.R.string.date_settings_error), Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimerSettingsSection(
    settings: ClockSettings,
    onChange: ((ClockSettings) -> ClockSettings) -> Unit,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onChange { it.copy(timers = it.timers.copy(soundUri = picked?.toString() ?: SILENT)) }
        }
    }

        Column(Modifier.padding(bottom = 16.dp)) {
            SheetTitle(stringResource(app.materialclock.R.string.section_timer_settings), compact = true)
            NavigateRow(
                title = stringResource(app.materialclock.R.string.timer_sound),
                subtitle = when (val u = settings.timers.soundUri) {
                    null -> stringResource(app.materialclock.R.string.default_alarm_sound)
                    SILENT -> stringResource(app.materialclock.R.string.silent)
                    else -> runCatching {
                        RingtoneManager.getRingtone(context, Uri.parse(u))?.getTitle(context)
                    }.getOrNull() ?: stringResource(app.materialclock.R.string.default_alarm_sound)
                },
                onClick = {
                    picker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(app.materialclock.R.string.timer_sound))
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    )
                },
            )
            ChoiceRow(
                title = stringResource(app.materialclock.R.string.volume_ramp),
                value = settings.timers.volumeRampSeconds,
                options = rampOptions(),
                label = { secondsLabel(it) },
                onSelect = { v ->
                    onChange { it.copy(timers = it.timers.copy(volumeRampSeconds = v)) }
                },
            )
            SwitchRow(
                title = stringResource(app.materialclock.R.string.timer_vibrate),
                checked = settings.timers.vibrate,
                onChange = { v -> onChange { it.copy(timers = it.timers.copy(vibrate = v)) } },
            )
        }
    
}

/** 0 is never, 1 is singular. Both of these read wrong the moment they are not special-cased. */
@Composable
private fun minutesLabel(minutes: Int): String = when (minutes) {
    0 -> stringResource(app.materialclock.R.string.never)
    else -> app.materialclock.core.LocaleText.minutes(minutes)
}

private fun rampOptions() = listOf(0) + (5..60 step 5).toList()

@Composable
private fun secondsLabel(seconds: Int): String =
    if (seconds == 0) stringResource(app.materialclock.R.string.never)
    else app.materialclock.core.LocaleText.seconds(seconds)

@Composable
private fun AlarmVolumeRow() {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) } ?: return
    var maxVolume by remember(audio) {
        mutableFloatStateOf(
            audio.getStreamMaxVolume(AudioManager.STREAM_ALARM).toFloat().coerceAtLeast(1f)
        )
    }
    var volume by remember(audio) {
        mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_ALARM).toFloat())
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(audio, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                maxVolume =
                    audio.getStreamMaxVolume(AudioManager.STREAM_ALARM).toFloat().coerceAtLeast(1f)
                volume = audio.getStreamVolume(AudioManager.STREAM_ALARM).toFloat()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(stringResource(app.materialclock.R.string.alarm_volume), style = MaterialTheme.typography.titleMedium)
        Slider(
            value = volume.coerceIn(0f, maxVolume),
            onValueChange = { selected ->
                val next = selected.roundToInt().coerceIn(0, maxVolume.roundToInt())
                audio.setStreamVolume(AudioManager.STREAM_ALARM, next, 0)
                volume = next.toFloat()
            },
            valueRange = 0f..maxVolume,
            steps = (maxVolume.roundToInt() - 1).coerceAtLeast(0),
        )
    }
}

@Composable
private fun HomeTimeZoneRow(
    settings: ClockSettings,
    onChange: ((ClockSettings) -> ClockSettings) -> Unit,
) {
    val currentZone = settings.world.homeTimeZoneId
        ?.let { runCatching { ZoneId.of(it) }.getOrNull() }
        ?: ZoneId.systemDefault()
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val zones = remember {
        ZoneId.getAvailableZoneIds()
            .filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .map(ZoneId::of)
            .sortedWith(
                compareBy<ZoneId> { it.rules.getOffset(Instant.now()).totalSeconds }
                    .thenBy { it.id }
            )
    }
    val filteredZones = remember(query, zones) {
        val needle = CityNames.fold(query.trim())
        if (needle.isEmpty()) zones else zones.filter { zone ->
            val name = CityNames.lookup(zone.id).first
            CityNames.fold("${zone.id} $name").contains(needle)
        }
    }
    NavigateRow(
        title = stringResource(app.materialclock.R.string.home_timezone),
        subtitle = homeZoneLabel(currentZone),
        onClick = { query = ""; open = true },
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(app.materialclock.R.string.home_timezone)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(app.materialclock.R.string.find_timezone)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (filteredZones.isEmpty()) {
                        Text(
                            stringResource(app.materialclock.R.string.timezone_not_found),
                            modifier = Modifier.padding(vertical = 20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(Modifier.heightIn(max = 440.dp)) {
                            items(filteredZones, key = { it.id }) { zone ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            onChange {
                                                it.copy(world = it.world.copy(homeTimeZoneId = zone.id))
                                            }
                                            open = false
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = zone == currentZone, onClick = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        homeZoneLabel(zone),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { open = false }) { Text(stringResource(app.materialclock.R.string.cancel)) }
            },
        )
    }
}

private fun homeZoneLabel(zone: ZoneId): String {
    val total = zone.rules.getOffset(Instant.now()).totalSeconds
    val sign = if (total < 0) "−" else "+"
    val hours = abs(total) / 3600
    val minutes = abs(total) % 3600 / 60
    return "(GMT$sign%02d:%02d) %s".format(hours, minutes, CityNames.lookup(zone.id).first)
}

/** Một bảng cài đặt chung cho cả bốn tab. */
@Composable
fun AllSettingsSheet(
    settings: ClockSettings,
    onChange: ((ClockSettings) -> ClockSettings) -> Unit,
    onBackupExportRequested: () -> Unit,
    onBackupRestoreRequested: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetTitle(stringResource(app.materialclock.R.string.settings))
            AppearanceSettingsSection(
                settings = settings,
                onChange = onChange,
                onBackupExportRequested = onBackupExportRequested,
                onBackupRestoreRequested = onBackupRestoreRequested,
            )
            AlarmSettingsSection(settings, onChange)
            WorldSettingsSection(settings, onChange)
            TimerSettingsSection(settings, onChange)
            AboutRows()   // Giới thiệu và dòng phiên bản nằm cuối cùng
        }
    }
}

/** "System" or the weekday's short name, from the platform's own data (see LocaleText). */
@Composable
private fun weekStartLabel(start: WeekStart): String {
    val day = start.day ?: return stringResource(app.materialclock.R.string.system)
    return app.materialclock.core.LocaleText.shortWeekday(LocalContext.current, day)
}

/** Rings now, through the real ringer, to check sound, the floating card and shaking. */
@Composable
private fun TestAlarmRow() {
    val context = LocalContext.current
    NavigateRow(
        title = stringResource(app.materialclock.R.string.test_alarm),
        subtitle = stringResource(app.materialclock.R.string.test_alarm_hint),
        onClick = {
            // No stored alarm has this id, so nothing is changed by snoozing or stopping it.
            androidx.core.content.ContextCompat.startForegroundService(
                context,
                Intent(context, app.materialclock.alarm.AlarmService::class.java)
                    .setAction(app.materialclock.alarm.AlarmService.ACTION_START)
                    .putExtra(app.materialclock.alarm.AlarmReceiver.EXTRA_ID, -1L),
            )
        },
    )
}
