package app.materialclock.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue

/**
 * The connected-group squeeze: a pressed button's share swells, and the others in its row give up
 * the room because their shares are weighed against it. Use as a weight or a width factor.
 */
@Composable
fun pressGrow(interaction: InteractionSource, base: Float = 1f, by: Float = 0.4f): Float {
    val pressed by interaction.collectIsPressedAsState()
    val value by animateFloatAsState(
        targetValue = if (pressed) base * (1f + by) else base,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 800f),
        label = "press grow",
    )
    return value
}
