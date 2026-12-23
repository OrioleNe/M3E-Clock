@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.materialclock.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Material 3 Expressive press: a button's corners tighten while a finger is on it and spring
 * back on release. It uses the theme's *fast spatial* spring, the one meant for small components,
 * so it bounces slightly in the expressive scheme.
 *
 * [rest] is the corner at rest; half the height (or more) reads as a full pill. [pressed] is the
 * corner while held.
 */
@Composable
fun pressMorphShape(interaction: InteractionSource, rest: Dp, pressed: Dp = 12.dp): Shape {
    val held by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (held) pressed else rest,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "press corner",
    )
    // The spring overshoots, and a negative corner is not a shape.
    return RoundedCornerShape(corner.coerceAtLeast(0.dp))
}
