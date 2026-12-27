package app.materialclock.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * True for a window that is wider than it is tall and short enough that the portrait layouts would
 * stack too much to fit: a phone on its side, or a wide pop-up. Decided from the window's size and
 * not from the device's rotation, so a pop-up and a split screen count too.
 */
@Composable
fun isLandscapeLayout(): Boolean {
    val c = LocalConfiguration.current
    return c.screenWidthDp > c.screenHeightDp && c.screenHeightDp < 520
}
