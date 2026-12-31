package app.materialclock.alarm

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.materialclock.data.ClockStore
import app.materialclock.ui.rememberWallTicker
import app.materialclock.ui.screens.WidePill
import app.materialclock.ui.theme.ClockTheme
import app.materialclock.ui.theme.Numerals
import app.materialclock.data.ClockSettings
import app.materialclock.data.DismissMode
import app.materialclock.data.VolumeButtonAction
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * The screen a ringing alarm puts in front of you.
 *
 * ## Getting onto a locked phone
 *
 * `setShowWhenLocked` and `setTurnScreenOn` are the modern replacements for the deprecated window
 * flags, and they are the reason this appears over the keyguard with the display off. They are set
 * before `setContent` because the window attributes have to be right before the first frame, and
 * `requestDismissKeyguard` is what lets an insecure lock screen fall away so the buttons are
 * reachable without unlocking. A secure lock screen correctly stays up, because dismissing an
 * alarm is allowed and walking into someone's phone is not.
 *
 * ## No back button
 *
 * Backing out of a ringing alarm would leave it ringing with no way to reach the controls except
 * the shade. The only exits are Snooze and Dismiss, which is the same contract every alarm clock
 * has had since they had a bell on top.
 */
class AlarmRingActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(app.materialclock.AppLanguage.wrap(newBase))
    }

    private var volumeButtonAction = VolumeButtonAction.CONTROL_VOLUME
    private var mathRequired = false
    private var shakeRequired = false
    private var sunrise: android.animation.ValueAnimator? = null
    private var sensorManager: android.hardware.SensorManager? = null
    private var shakeHits = 0
    private var shakeWindowStart = 0L
    private var lastJolt = 0L
    private var finishedByShake = false

    /** Three brisk shakes inside two seconds. One bump in a pocket will not do it. */
    private val shakeListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            val g = kotlin.math.sqrt(
                e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2],
            ) / android.hardware.SensorManager.GRAVITY_EARTH
            if (g < 1.8f) return
            val t = android.os.SystemClock.elapsedRealtime()
            if (t - lastJolt < 120) return
            lastJolt = t
            if (t - shakeWindowStart > 2000) {
                shakeWindowStart = t
                shakeHits = 0
            }
            shakeHits++
            if (shakeHits >= 3 && !finishedByShake) {
                finishedByShake = true
                sendBroadcast(action(ClockActionReceiver.ACTION_DISMISS, intent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L)))
                finish()
            }
        }

        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
    }

    override fun onDestroy() {
        sunrise?.cancel()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (shakeRequired) {
            val sm = getSystemService<android.hardware.SensorManager>()
            sensorManager = sm
            sm?.registerListener(
                shakeListener,
                sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER),
                android.hardware.SensorManager.SENSOR_DELAY_GAME,
            )
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(shakeListener)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setVolumeControlStream(AudioManager.STREAM_ALARM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        getSystemService<KeyguardManager>()?.requestDismissKeyguard(this, null)

        val id = intent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L)
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val store = ClockStore(applicationContext)
        // Read before the first frame, so there is no instant in which the plain button can be tapped.
        val alarmSettings = if (id >= 0) kotlinx.coroutines.runBlocking { store.settingsNow().alarms } else null
        val math = alarmSettings?.mathToDismiss == true
        // Without an accelerometer there is no way to shake, so fall back to the plain button.
        val hasAccelerometer = getSystemService<android.hardware.SensorManager>()
            ?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) != null
        val shake = alarmSettings?.shakeToDismiss == true && hasAccelerometer
        shakeRequired = shake
        if (alarmSettings?.sunriseScreen == true) {
            val rampMs = maxOf(alarmSettings?.volumeRampSeconds ?: 0, 30) * 1000L
            sunrise = android.animation.ValueAnimator.ofFloat(0.03f, 1f).apply {
                duration = rampMs
                addUpdateListener {
                    val p = window.attributes
                    p.screenBrightness = it.animatedValue as Float
                    window.attributes = p
                }
                start()
            }
        }
        mathRequired = math || shake

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        setContent {
            val settings by store.settings
                .map { it }
                .collectAsStateWithLifecycle(initialValue = ClockSettings())
            SideEffect { volumeButtonAction = settings.alarms.volumeButtonAction }
            ClockTheme(settings.theme) {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    Ringing(
                        label = label,
                        snoozeMinutes = settings.alarms.snoozeMinutes,
                        dismissMode = settings.alarms.dismissMode,
                        math = math,
                        shake = shake,
                        onSnooze = {
                            sendBroadcast(action(ClockActionReceiver.ACTION_SNOOZE, id))
                            finish()
                        },
                        onDismiss = {
                            sendBroadcast(action(ClockActionReceiver.ACTION_DISMISS, id))
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.onKeyDown(keyCode, event)
        }
        when (volumeButtonAction) {
            VolumeButtonAction.CONTROL_VOLUME -> return super.onKeyDown(keyCode, event)
            VolumeButtonAction.NOTHING -> return true
            VolumeButtonAction.SNOOZE -> {
                if (event.repeatCount == 0) {
                    sendBroadcast(action(ClockActionReceiver.ACTION_SNOOZE, intent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L)))
                    finish()
                }
            }
            VolumeButtonAction.DISMISS -> {
                if (event.repeatCount == 0 && !mathRequired) {
                    sendBroadcast(action(ClockActionReceiver.ACTION_DISMISS, intent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L)))
                    finish()
                }
            }
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            volumeButtonAction != VolumeButtonAction.CONTROL_VOLUME
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun action(name: String, id: Long) =
        Intent(this, ClockActionReceiver::class.java)
            .setPackage(packageName)
            .setAction(name)
            .putExtra(AlarmReceiver.EXTRA_ID, id)

    companion object {
        const val EXTRA_LABEL = "label"

        fun intent(context: Context, id: Long, label: String): PendingIntent =
            PendingIntent.getActivity(
                context,
                id.toInt(),
                Intent(context, AlarmRingActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra(AlarmReceiver.EXTRA_ID, id)
                    .putExtra(EXTRA_LABEL, label),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

@androidx.compose.runtime.Composable
private fun Ringing(
    label: String,
    snoozeMinutes: Int,
    dismissMode: DismissMode,
    math: Boolean,
    shake: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val now by rememberWallTicker()
    val time = LocalTime.now()
    // A split screen, a pop-up or a phone on its side: everything has to stay reachable.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val room = maxHeight
    val short = room < 560.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // At least the window's height, so it stays centred whenever it all fits.
                .heightIn(min = room)
                .padding(horizontal = 24.dp, vertical = if (short) 12.dp else 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                label.ifBlank { stringResource(app.materialclock.R.string.alarm_title) },
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(if (short) 8.dp else 28.dp))
            // The same ultra-condensed face the grid uses, at the size a room-across glance needs.
            Numerals(
                text = "%02d:%02d".format(time.hour, time.minute),
                // Smaller in a short window, so the buttons are on screen without scrolling.
                capHeight = if (short) 64.dp else 132.dp,
                color = MaterialTheme.colorScheme.primary,
                width = app.materialclock.ui.theme.ClockFace.CONDENSED,
                weight = app.materialclock.ui.theme.ClockFace.WEIGHT_ON,
                tracking = app.materialclock.ui.theme.ClockFace.CONDENSED_TRACKING,
            )
            Spacer(Modifier.height(if (math || short) 16.dp else 56.dp))
            if (math) {
                MathDismiss(onSolved = onDismiss)
                Spacer(Modifier.height(12.dp))
                WidePill(
                    text = stringResource(app.materialclock.R.string.snooze_minutes, snoozeMinutes),
                    onClick = onSnooze,
                    outlined = true,
                    content = MaterialTheme.colorScheme.onSurface,
                    height = 56.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (shake) {
                Text(
                    stringResource(app.materialclock.R.string.alarm_shake_prompt),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                WidePill(
                    text = stringResource(app.materialclock.R.string.snooze_minutes, snoozeMinutes),
                    onClick = onSnooze,
                    outlined = true,
                    content = MaterialTheme.colorScheme.onSurface,
                    height = 56.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (dismissMode == DismissMode.SWIPE) {
                SwipeAlarmControl(onSnooze = onSnooze, onDismiss = onDismiss)
            } else {
                WidePill(
                    text = stringResource(app.materialclock.R.string.dismiss),
                    onClick = onDismiss,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                    height = if (short) 64.dp else 96.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                WidePill(
                    text = stringResource(app.materialclock.R.string.snooze_minutes, snoozeMinutes),
                    onClick = onSnooze,
                    outlined = true,
                    content = MaterialTheme.colorScheme.onSurface,
                    height = 56.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SwipeAlarmControl(
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val trackColor = MaterialTheme.colorScheme.secondaryContainer
    val labelColor = MaterialTheme.colorScheme.onSecondaryContainer
    val thumbColor = MaterialTheme.colorScheme.primary

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(80.dp),
        contentAlignment = Alignment.Center,
    ) {
        val travel = with(density) { (maxWidth - 96.dp).toPx() / 2f - 8.dp.toPx() }
            .coerceAtLeast(0f)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(trackColor)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f).fillMaxSize()
                    .clickable(onClick = onSnooze)
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(context.getString(app.materialclock.R.string.snooze)) { onSnooze(); true }
                        )
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    stringResource(app.materialclock.R.string.snooze),
                    color = labelColor,
                    fontSize = 16.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(96.dp))
            Box(
                modifier = Modifier.weight(1f).fillMaxSize()
                    .clickable(onClick = onDismiss)
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(context.getString(app.materialclock.R.string.dismiss)) { onDismiss(); true }
                        )
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(stringResource(app.materialclock.R.string.dismiss), color = labelColor, fontSize = 16.sp, maxLines = 1)
            }
        }

        val flick = remember { androidx.compose.ui.input.pointer.util.VelocityTracker() }
        Surface(
            color = thumbColor,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(40.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .size(width = 88.dp, height = 64.dp)
                .pointerInput(travel) {
                    var travelled = 0f
                    detectDragGestures(
                        onDragStart = { travelled = 0f; flick.resetTracking() },
                        onDrag = { change, dragAmount ->
                            travelled += dragAmount.x
                            flick.addPosition(change.uptimeMillis, androidx.compose.ui.geometry.Offset(travelled, 0f))
                            change.consume()
                            scope.launch {
                                offset.snapTo((offset.value + dragAmount.x).coerceIn(-travel, travel))
                            }
                        },
                        onDragEnd = {
                            // A quick flick counts even if it stops short of the usual threshold, and
                            // when it falls back it carries the flick's speed into the spring.
                            val speed = flick.calculateVelocity().x
                            scope.launch {
                                when {
                                    offset.value <= -travel * 0.65f || (speed < -1500f && offset.value < -travel * 0.25f) -> onSnooze()
                                    offset.value >= travel * 0.65f || (speed > 1500f && offset.value > travel * 0.25f) -> onDismiss()
                                    else -> offset.animateTo(0f, spring(), initialVelocity = speed)
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { offset.animateTo(0f, spring()) }
                        },
                    )
                }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(context.getString(app.materialclock.R.string.snooze)) { onSnooze(); true },
                        CustomAccessibilityAction(context.getString(app.materialclock.R.string.dismiss)) { onDismiss(); true },
                    )
                },
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Alarm,
                    contentDescription = stringResource(app.materialclock.R.string.drag_alarm),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

/** A sum and a keypad of its own: the system keyboard is unreliable over a lock screen. */
@androidx.compose.runtime.Composable
private fun MathDismiss(onSolved: () -> Unit) {
    var round by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val first = remember(round) { (12..49).random() }
    val second = remember(round) { (13..39).random() }
    var typed by remember(round) { androidx.compose.runtime.mutableStateOf("") }
    val answer = (first + second).toString()

    Text(
        "$first + $second = ${typed.ifEmpty { "?" }}",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(12.dp))
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { keys ->
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            keys.forEach { key ->
                if (key.isEmpty()) {
                    Spacer(Modifier.weight(1f))
                } else {
                    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Surface(
                        interactionSource = interaction,
                        onClick = {
                            if (key == "⌫") {
                                typed = typed.dropLast(1)
                            } else {
                                val next = typed + key
                                if (next == answer) {
                                    onSolved()
                                } else if (next.length >= answer.length) {
                                    round++
                                } else {
                                    typed = next
                                }
                            }
                        },
                        shape = app.materialclock.ui.pressMorphShape(interaction, rest = 26.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Text(key, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
}
