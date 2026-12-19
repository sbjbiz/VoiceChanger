package com.sbjbiz.voicechanger

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import com.sbjbiz.voicechanger.adb.Adb
import com.sbjbiz.voicechanger.engine.EngineStarter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Where setup is, for the setup screen and the pairing notification. */
sealed interface PairState {
    data object Idle : PairState
    data object Pairing : PairState
    data object Starting : PairState
    data object Done : PairState
    data class Failed(val message: String) : PairState
}

object Pairing {
    private val _state = MutableStateFlow<PairState>(PairState.Idle)
    val state: StateFlow<PairState> = _state

    /** Pairs with the code, then starts the engine. Safe to call from anywhere. */
    suspend fun pairAndStart(context: Context, code: String) {
        val app = context.applicationContext
        if (_state.value == PairState.Pairing || _state.value == PairState.Starting) return
        _state.value = PairState.Pairing
        val paired = Adb.pair(app, code)
        if (paired.isFailure) {
            _state.value = PairState.Failed(paired.exceptionOrNull()?.message ?: "Pairing failed.")
            return
        }
        Prefs.setPaired(app, true)
        startEngine(app)
    }

    /** Starts the engine on an existing pairing, as setup's last step. */
    suspend fun startEngine(context: Context) {
        val app = context.applicationContext
        _state.value = PairState.Starting
        // Setup ends with the voice on and the mic still closed.
        if (!Prefs.setupDone(app)) Prefs.setOn(app, true)
        val started = EngineStarter.start(app)
        if (started.isSuccess) {
            Prefs.setSetupDone(app, true)
            app.stopService(android.content.Intent(app, PairingService::class.java))
        }
        _state.value = if (started.isSuccess) PairState.Done
        else PairState.Failed(started.exceptionOrNull()?.message ?: "The engine did not start.")
        VoiceControl.touched(app)
    }

    /** Android forgot the pairing: back to setup. */
    fun lost(context: Context) {
        Prefs.setPaired(context, false)
        Prefs.setSetupDone(context, false)
        _state.value = PairState.Idle
        VoiceControl.touched(context)
    }

    fun reset() {
        if (_state.value is PairState.Failed) _state.value = PairState.Idle
    }

    fun digits(text: CharSequence?): String? =
        text?.filter { it.isDigit() }?.toString()?.takeIf { it.length == 6 }
}

/**
 * Shows a notification you can type the pairing code into, so the pairing
 * dialog in Settings stays open: it closes as soon as you leave it.
 */
class PairingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val typed = intent?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(KEY)
        val code = Pairing.digits(typed)
        when {
            typed == null -> show("Open \"Pair device with pairing code\" in Settings, then type the 6 digits here.", true)
            code == null -> show("That was not 6 digits. Type the code shown in Settings.", true)
            else -> {
                show("Pairing…", false)
                VoiceControl.scope.launch {
                    Pairing.pairAndStart(applicationContext, code)
                    when (val s = Pairing.state.value) {
                        PairState.Done -> {
                            show("Paired. Voice Changer is ready.", false)
                            stopSelfLater()
                        }
                        is PairState.Failed -> show(s.message, true)
                        else -> Unit
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun stopSelfLater() {
        VoiceControl.scope.launch {
            kotlinx.coroutines.delay(3000)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @Deprecated("Android 15 calls the two-argument form")
    override fun onTimeout(startId: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun show(text: String, withReply: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Pairing", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                setShowBadge(false)
            },
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_bars)
            .setContentTitle("Pair Voice Changer")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (withReply) {
            val input = RemoteInput.Builder(KEY).setLabel("6-digit code").build()
            val pending = PendingIntent.getForegroundService(
                this, 0, Intent(this, PairingService::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(
                Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_bars), "Enter code", pending)
                    .addRemoteInput(input)
                    .build(),
            )
        }
        val notification = builder.build()
        runCatching {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        }.onFailure {
            runCatching { manager.notify(ID, notification) }
        }
    }

    companion object {
        private const val CHANNEL = "pairing"
        private const val ID = 2
        private const val KEY = "code"

        fun open(context: Context) {
            context.startForegroundService(Intent(context, PairingService::class.java))
        }
    }
}
