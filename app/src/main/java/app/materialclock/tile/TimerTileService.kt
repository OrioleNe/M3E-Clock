package app.materialclock.tile

import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.materialclock.alarm.TimerOps
import app.materialclock.core.TimerState
import app.materialclock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One tap from the notification shade: pause or resume a running timer, or start the first saved
 * preset (5 minutes when there is none). Lit while something is counting down.
 */
class TimerTileService : TileService() {

    private val scope: CoroutineScope = MainScope()

    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        val app = applicationContext
        scope.launch {
            withContext(Dispatchers.Default) {
                val timers = ClockStore(app).timersNow()
                val live = timers.firstOrNull { it.state == TimerState.RUNNING }
                    ?: timers.firstOrNull { it.state == TimerState.PAUSED }
                if (live != null) {
                    TimerOps.toggle(app, live.id)
                } else {
                    val preset = app.getSharedPreferences("presets", Context.MODE_PRIVATE).all.values
                        .mapNotNull { it as? Int }.filter { it > 0 }.minOrNull() ?: 300
                    TimerOps.start(app, preset.toLong())
                }
            }
            refresh()
        }
    }

    private fun refresh() {
        val app = applicationContext
        scope.launch {
            val running = withContext(Dispatchers.Default) {
                ClockStore(app).timersNow().any { it.state == TimerState.RUNNING }
            }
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
