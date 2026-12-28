package app.materialclock.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Things the activity asks the screen to do once it is up, for app shortcuts. */
object LaunchRequest {
    /** Open the alarm editor on a blank alarm. */
    var newAlarm by mutableStateOf(false)
}
