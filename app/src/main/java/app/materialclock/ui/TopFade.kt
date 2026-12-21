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
 * included) and then fades it out over [fade] below the bar, so rows dissolve into the title's
 * background instead of being cut by an edge. It only draws; it takes no touches, so whatever is
 * under the fade stays tappable. The colour is the Scaffold's own, so light, dark and AMOLED each
 * fade into their own background rather than into a hard-coded black.
 */
@Composable
fun TopFade(modifier: Modifier = Modifier, fade: Dp = 24.dp, content: @Composable () -> Unit) {
    val scrim = MaterialTheme.colorScheme.surface
    Box(
        modifier.drawBehind {
            val fadePx = fade.toPx()
            val total = size.height + fadePx
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(0f to scrim, (size.height / total) to scrim, 1f to Color.Transparent),
                    startY = 0f,
                    endY = total,
                ),
                size = Size(size.width, total),
            )
        },
    ) { content() }
}
