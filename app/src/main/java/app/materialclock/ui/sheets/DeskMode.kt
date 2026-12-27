package app.materialclock.ui.sheets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.content.Context
import android.os.BatteryManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.materialclock.ui.theme.ClockFace
import app.materialclock.ui.theme.Numerals
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The clock on its own, full screen, for a phone propped on a desk: the screen stays on, the system
 * bars are hidden, and while the phone is charging it is dimmed so it can sit there all night.
 * A tap anywhere, or Back, leaves.
 */
@Composable
fun DeskMode(onExit: () -> Unit) {
    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val context = LocalContext.current
        val window = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.let { w ->
                w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.setDecorFitsSystemWindows(w, false)
                WindowInsetsControllerCompat(w, view).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
                val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                if (battery?.isCharging == true) {
                    val p = w.attributes
                    p.screenBrightness = 0.15f
                    w.attributes = p
                }
            }
            onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }

        // An LCD backlight is lit whatever is on screen, so there it only runs for a minute.
        LaunchedEffect(Unit) {
            if (app.materialclock.data.PanelType.isLcd(context)) {
                delay(app.materialclock.data.PanelType.LCD_LIMIT_MS)
                onExit()
            }
        }
        var now by remember { mutableStateOf(ZonedDateTime.now()) }
        LaunchedEffect(Unit) {
            while (true) {
                now = ZonedDateTime.now()
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
        val locale = LocalConfiguration.current.locales[0]
        val date = remember(now.toLocalDate(), locale) {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(now)
        }
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onExit),
            contentAlignment = Alignment.Center,
        ) {
            // Sized so that "00:00" fills nine tenths of the width, but never more than half the height.
            val probe = 100.dp
            val probeWidth = measurer.measure(
                "00:00",
                ClockFace.numerals(capHeight = probe, width = ClockFace.TIMER_WIDTH, weight = ClockFace.TIMER_WEIGHT),
            ).size.width
            val cap = minOf(
                probe * (with(density) { (maxWidth * 0.9f).toPx() } / probeWidth),
                maxHeight * 0.5f,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // The minute rolls over instead of flipping, one gentle slide a minute.
                AnimatedContent(
                    targetState = "%02d:%02d".format(now.hour, now.minute),
                    transitionSpec = {
                        (slideInVertically { it / 4 } + fadeIn()) togetherWith (slideOutVertically { -it / 4 } + fadeOut())
                    },
                    label = "desk time",
                ) { shown ->
                    Numerals(
                        text = shown,
                        capHeight = cap,
                        color = Color(0xFFD9E2F5),
                        width = ClockFace.TIMER_WIDTH,
                        weight = ClockFace.TIMER_WEIGHT,
                        slashedZero = false,
                    )
                }
                Spacer(Modifier.height(cap * 0.2f))
                Text(
                    date,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color(0xFF8FA0BC),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
