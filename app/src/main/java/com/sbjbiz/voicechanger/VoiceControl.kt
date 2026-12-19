package com.sbjbiz.voicechanger

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import com.sbjbiz.voicechanger.engine.EngineClient
import com.sbjbiz.voicechanger.engine.EngineStarter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The few things the screen, the notification and the tile can all do. Each
 * saves the choice first, so the engine gets it back after a restart, then
 * tells the engine if it is running.
 */
object VoiceControl {
    /** Work that outlives a screen, a tap on the tile or a notification button. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _changed = MutableStateFlow(0)
    /** Ticks whenever a choice changes, so every view refreshes. */
    val changed: StateFlow<Int> = _changed

    fun touched(context: Context) = bump(context)

    private fun bump(context: Context) {
        _changed.value = _changed.value + 1
        VoiceNotification.refresh(context)
        runCatching {
            TileService.requestListeningState(context, ComponentName(context, VoiceTile::class.java))
        }
    }

    /** Turns the voice on or off, starting the engine first if it is not running. */
    suspend fun setOn(context: Context, on: Boolean): Result<Unit> {
        val app = context.applicationContext
        Prefs.setOn(app, on)
        bump(app)
        if (!on) {
            EngineClient.send(app, "OFF")
            return Result.success(Unit)
        }
        if (EngineClient.running(app)) {
            val reply = EngineClient.send(app, "ON", 6000) ?: "no answer"
            return if (reply.startsWith("OK")) Result.success(Unit)
            else Result.failure(IllegalStateException(reply.removePrefix("FAILED ").trim()))
        }
        // The engine starts with the voice on (VC_ON), so nothing more to send.
        return EngineStarter.start(app).also { if (it.isFailure) bump(app) }
    }

    suspend fun setEffect(context: Context, key: String) {
        val app = context.applicationContext
        Prefs.setEffect(app, key)
        bump(app)
        EngineClient.send(app, "EFFECT $key")
    }

    suspend fun nextEffect(context: Context) {
        val keys = Effects.all.map { it.key }
        val now = keys.indexOf(Prefs.effect(context)).coerceAtLeast(0)
        setEffect(context, keys[(now + 1) % keys.size])
    }

    suspend fun setHear(context: Context, on: Boolean) {
        val app = context.applicationContext
        Prefs.setHear(app, on)
        bump(app)
        EngineClient.send(app, "HEAR ${if (on) 1 else 0}")
    }

    suspend fun applyScope(context: Context) {
        val app = context.applicationContext
        bump(app)
        EngineClient.send(app, "SCOPE ${Prefs.scopeWire(app)}", 6000)
    }
}
