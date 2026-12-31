package app.materialclock.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * True for a window that wants its content side by side: one wider than it is tall that is either
 * short (a phone on its side, a wide pop-up) or very wide (a tablet or a laptop, where the upright
 * layouts only stretch and push their buttons off the bottom). Decided from the window's size and
 * not from the device's rotation, so a pop-up and a split screen count too.
 */
@Composable
fun isLandscapeLayout(): Boolean {
    val c = LocalConfiguration.current
    return c.screenWidthDp > c.screenHeightDp && (c.screenHeightDp < 520 || c.screenWidthDp >= 840)
}

/** Keeps a column of controls a comfortable width, centred, instead of as wide as a tablet. */
fun Modifier.readableWidth(max: Dp): Modifier =
    fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max)
