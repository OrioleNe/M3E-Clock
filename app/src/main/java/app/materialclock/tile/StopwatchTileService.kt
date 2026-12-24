package app.materialclock.tile

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.materialclock.alarm.ClockActionReceiver
import app.materialclock.alarm.Notifications
import app.materialclock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Starts and stops the stopwatch from the notification shade. Lit while it runs. */
class StopwatchTileService : TileService() {

    private val scope: CoroutineScope = MainScope()

    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        Notifications.broadcast(applicationContext, ClockActionReceiver.ACTION_SW_TOGGLE, 65).send()
        scope.launch {
            // The receiver does the work on its own thread; give it a moment before reading back.
            delay(400)
            refresh()
        }
    }

    private fun refresh() {
        val app = applicationContext
        scope.launch {
            val running = withContext(Dispatchers.Default) { ClockStore(app).stopwatch.first().running }
            qsTile?.apply {
                state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                updateTile()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
