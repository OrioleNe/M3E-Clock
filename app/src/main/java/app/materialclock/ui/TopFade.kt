package app.materialclock.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Gives a transparent top bar something to sit on.
 *
 * The bar is transparent so the page shows through it, which means a list scrolled up under it
 * runs text straight into the title. This paints the page colour behind the bar (status bar
 * included) and fades it out across [fade]. Only half of that fade hangs below the bar ([fade] / 2
 * is [lift]); the other half sits behind the bar and the title, so a card resting just under the
 * bar is barely touched while rows that have scrolled up under it still dissolve into the title's
 * background. The fade is an eased curve rather than a straight ramp, which spreads the colour
 * softly instead of leaving a visible band. It only draws and takes no touches. The colour is the
 * Scaffold's own, so light, dark and AMOLED each fade into their own background.
 */
@Composable
fun TopFade(
    modifier: Modifier = Modifier,
    fade: Dp = 44.dp,
    lift: Dp = fade / 2,
    content: @Composable () -> Unit,
) {
    val scrim = MaterialTheme.colorScheme.surface
    Box(
        modifier.drawBehind {
            val fadePx = fade.toPx()
            val solidEnd = (size.height - lift.toPx()).coerceAtLeast(0f)
            val total = solidEnd + fadePx
            // Alpha at fractions of the fade: an S-curve, quick to leave full colour and slow to reach none.
            val stops = floatArrayOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f)
            val alphas = floatArrayOf(1f, 0.92f, 0.7f, 0.4f, 0.14f, 0f)
            val colorStops = ArrayList<Pair<Float, Color>>()
            colorStops += 0f to scrim
            for (k in stops.indices) {
                colorStops += ((solidEnd + stops[k] * fadePx) / total) to scrim.copy(alpha = alphas[k])
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = colorStops.toTypedArray(),
                    startY = 0f,
                    endY = total,
                ),
                size = Size(size.width, total),
            )
        },
    ) { content() }
}
