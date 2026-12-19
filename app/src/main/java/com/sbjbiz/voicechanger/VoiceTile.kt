package com.sbjbiz.voicechanger

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sbjbiz.voicechanger.engine.EngineClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A Quick Settings tile: tap to turn the voice on or off. */
class VoiceTile : TileService() {
    private var watch: Job? = null
    private var live = false

    override fun onStartListening() {
        draw()
        watch?.cancel()
        watch = VoiceControl.scope.launch {
            while (isActive) {
                val status = EngineClient.status(applicationContext)
                live = status?.live == true
                draw()
                delay(1500)
            }
        }
    }

    override fun onStopListening() {
        watch?.cancel()
        watch = null
    }

    override fun onClick() {
        val app = applicationContext
        if (!Prefs.paired(app)) {
            openApp()
            return
        }
        val turnOn = !Prefs.on(app)
        VoiceControl.scope.launch {
            VoiceControl.setOn(app, turnOn)
            draw()
        }
        draw()
    }

    private fun openApp() {
        val intent = android.content.Intent(this, MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            val pending = android.app.PendingIntent.getActivity(
                this, 0, intent, android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    private fun draw() {
        val tile = qsTile ?: return
        val app = applicationContext
        val on = Prefs.on(app) && Prefs.paired(app)
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (on) Effects.byKey(Prefs.effect(app)).name else "Voice Changer"
        tile.subtitle = when {
            !Prefs.paired(app) -> "Set up first"
            !on -> "Off"
            live -> "Live"
            else -> "Mic off"
        }
        tile.updateTile()
    }
}
