package app.materialclock.ui.screens

import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.materialclock.core.Alarm
import app.materialclock.data.WeekStart
import app.materialclock.data.order
import app.materialclock.ui.sheets.systemFirstDay
import app.materialclock.ui.theme.CapText
import app.materialclock.ui.theme.ClockFace
import app.materialclock.ui.theme.Numerals
import app.materialclock.ui.theme.inkBounds
import app.materialclock.ui.theme.rememberInkBounds
import app.materialclock.ui.theme.StretchedCaps
import java.time.DayOfWeek

@Composable
fun AlarmsScreen(
    alarms: List<Alarm>,
    weekStart: WeekStart,
    onToggle: (Long) -> Unit,
    onEdit: (Alarm) -> Unit,
    onSkip: (Long) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** A strip above everything else, spanning the width. */
    header: (@Composable () -> Unit)? = null,
) {
    // The setting reaches all the way into the tile, not only into the editor. An app that starts
    // the week on Monday in the picker and on Sunday in the grid is worse than one with no setting.
    val order = remember(weekStart) { weekStart.order(systemFirstDay()) }
    if (alarms.isEmpty()) {
        androidx.compose.foundation.layout.Box(
            modifier.fillMaxSize().padding(contentPadding),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            androidx.compose.material3.Text(
                stringResource(app.materialclock.R.string.alarm_empty),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            if (header != null) {
                androidx.compose.foundation.layout.Box(
                    Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(horizontal = 16.dp),
                ) { header() }
            }
        }
        return
    }
    // Each card goes into whichever column is shorter, so a tall one leaves no hole beside it.
    LazyVerticalStaggeredGrid(
        // Cards side by side wherever one would be stretched: a phone on its side, a tablet.
        columns = StaggeredGridCells.Fixed(
            when {
                androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 1200 -> 3
                app.materialclock.ui.isLandscapeLayout() ||
                    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600 -> 2
                else -> 1
            },
        ),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
    ) {
        if (header != null) {
            item(key = "header", span = StaggeredGridItemSpan.FullLine) {
                androidx.compose.foundation.layout.Box(Modifier.animateItem(placementSpec = null)) { header() }
            }
        }
        items(alarms, key = { it.id }) { alarm ->
            // Added and removed cards fade. No sliding into place: it ran a beat behind a card that
            // was shrinking, so the ones below overlapped it and then jumped.
            androidx.compose.foundation.layout.Box(Modifier.animateItem(placementSpec = null)) {
                AlarmTile(alarm, order, onToggle = { onToggle(alarm.id) }, onEdit = { onEdit(alarm) }, onSkip = { onSkip(alarm.id) })
            }
        }
    }
}

/**
 * Thẻ báo thức kiểu đồng hồ Google: dòng trên ghi lịch ("Hôm nay", "Hằng ngày", "T.2 T.3 …"),
 * giờ lớn có dấu hai chấm ở dưới bên trái, công tắc bên phải. Đang bật thì tô màu chủ đạo của
 * hình nền (primaryContainer), đang tắt thì dùng nền trung tính.
 */
@Composable
private fun AlarmTile(
    alarm: Alarm,
    order: List<DayOfWeek>,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onSkip: () -> Unit,
) {
    val armed = alarm.enabled
    val container =
        if (armed) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer
    val ink =
        if (armed) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current

    val schedule = remember(alarm.days, alarm.isOneShot, alarm.time, alarm.onDateEpochDay, armed, order) {
        when {
            !armed -> context.getString(app.materialclock.R.string.alarm_not_scheduled)
            alarm.onDateEpochDay != null ->
                java.time.LocalDate.ofEpochDay(alarm.onDateEpochDay)
                    .format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))
            alarm.isOneShot ->
                if (alarm.time.isAfter(java.time.LocalTime.now())) {
                    app.materialclock.core.LocaleText.relativeDay(context, tomorrow = false)
                } else {
                    app.materialclock.core.LocaleText.relativeDay(context, tomorrow = true)
                }
            alarm.days.size == 7 -> context.getString(app.materialclock.R.string.daily)
            alarm.days == Alarm.WEEKDAYS -> context.getString(app.materialclock.R.string.weekdays)
            alarm.days == Alarm.WEEKENDS -> context.getString(app.materialclock.R.string.weekends)
            else -> daysSummary(context, order, alarm.days)
        }
    }
    val header = if (alarm.label.isBlank()) schedule else "${alarm.label} · $schedule"
    val timeText = "%02d:%02d".format(alarm.time.hour, alarm.time.minute)

    Surface(
        color = container,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .clearAndSetSemantics {
                contentDescription = context.getString(
                    app.materialclock.R.string.alarm_card_accessibility,
                    timeText,
                    header,
                    context.getString(if (armed) app.materialclock.R.string.alarm_active else app.materialclock.R.string.alarm_inactive),
                    context.getString(app.materialclock.R.string.alarm_edit_accessibility),
                )
            },
    ) {
        val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
        Column(Modifier.padding(horizontal = 24.dp, vertical = 24.dp)) {
            Text(header, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1)
            androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    timeText,
                    // Off: lighter and with square corners. On: the heavy, fully round Heading 1.
                    style = (if (armed) MaterialTheme.typography.displayLarge else app.materialclock.ui.theme.alarmTimeOffStyle)
                        .copy(fontSize = 56.sp, lineHeight = 64.sp),
                    color = ink,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Switch(
                    checked = armed,
                    onCheckedChange = { on ->
                        // The tick of a switch that took.
                        haptics.performHapticFeedback(
                            if (on) androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn
                            else androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff,
                        )
                        onToggle()
                    },
                    thumbContent = if (armed) {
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
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = container,
                        checkedTrackColor = ink,
                        checkedBorderColor = Color.Transparent,
                        uncheckedThumbColor = ink,
                        uncheckedTrackColor = Color.Transparent,
                        uncheckedBorderColor = ink,
                    ),
                )
            }
            androidx.compose.animation.AnimatedVisibility(visible = armed && !alarm.isOneShot) {
                val skipped = alarm.skipAtMillis != null && alarm.skipAtMillis > System.currentTimeMillis()
                androidx.compose.material3.FilledTonalButton(
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                    onClick = onSkip,
                    // Inside what collapses, so the space goes with the button.
                    modifier = Modifier.padding(top = 20.dp),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = ink.copy(alpha = .14f),
                        contentColor = ink,
                    ),
                ) {
                    Text(
                        stringResource(if (skipped) app.materialclock.R.string.alarm_skip_undo else app.materialclock.R.string.alarm_skip_next),
                        color = ink,
                    )
                }
            }
        }

    }
}

/**
 * The repeat days as short names. Three or more days in a row are written as a range, "T.2-T.6",
 * and anything else is listed one by one.
 */
private fun daysSummary(
    context: android.content.Context,
    order: List<java.time.DayOfWeek>,
    days: Set<java.time.DayOfWeek>,
): String {
    fun name(d: java.time.DayOfWeek) = app.materialclock.core.LocaleText.shortWeekday(context, d)
    return app.materialclock.core.dayRuns(order, days).joinToString(" ") { run ->
        if (run.size >= 3) "${name(run.first())}-${name(run.last())}" else run.joinToString(" ") { name(it) }
    }
}
