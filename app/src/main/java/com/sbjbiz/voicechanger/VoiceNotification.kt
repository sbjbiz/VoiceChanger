package com.sbjbiz.voicechanger

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import kotlinx.coroutines.launch

/**
 * The quiet notification shown while the voice is on: which voice, and two
 * buttons. Gone when the voice is off.
 */
object VoiceNotification {
    private const val CHANNEL = "voice"
    private const val ID = 1
    const val ACTION_NEXT = "com.sbjbiz.voicechanger.NEXT"
    const val ACTION_OFF = "com.sbjbiz.voicechanger.OFF"

    fun refresh(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!Prefs.on(context) || !Prefs.paired(context)) {
            manager.cancel(ID)
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Voice on", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        val name = Effects.byKey(Prefs.effect(context)).name
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_bars)
            .setContentTitle(name)
            .setContentText("Mic opens only while an app records")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .addAction(action(context, ACTION_NEXT, "Next voice", 1))
            .addAction(action(context, ACTION_OFF, "Turn off", 2))
            .build()
        runCatching { manager.notify(ID, notification) }
    }

    private fun action(context: Context, what: String, label: String, code: Int): Notification.Action {
        val intent = Intent(context, ActionReceiver::class.java).setAction(what)
        val pending = PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_bars), label, pending).build()
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        VoiceControl.scope.launch {
            try {
                when (intent.action) {
                    VoiceNotification.ACTION_NEXT -> VoiceControl.nextEffect(app)
                    VoiceNotification.ACTION_OFF -> VoiceControl.setOn(app, false)
                }
            } finally {
                done.finish()
            }
        }
    }
}
