package com.sbjbiz.voicechanger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sbjbiz.voicechanger.engine.EngineClient
import com.sbjbiz.voicechanger.engine.EngineStarter
import java.util.concurrent.TimeUnit

/**
 * A restart ends the engine and turns Wireless debugging off. When the voice
 * was on, this starts it again once the phone is on Wi-Fi.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        VoiceNotification.refresh(context)
        if (Prefs.paired(context) && Prefs.on(context) && Prefs.startAfterRestart(context)) {
            ReviveWorker.schedule(context)
        }
    }
}

class ReviveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        if (!Prefs.on(app) || !Prefs.paired(app)) return Result.success()
        if (EngineClient.running(app)) return Result.success()
        return if (EngineStarter.start(app).isSuccess) {
            VoiceNotification.refresh(app)
            Result.success()
        } else if (runAttemptCount < 12) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    companion object {
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<ReviveWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .setInitialDelay(20, TimeUnit.SECONDS)
                .setBackoffCriteria(androidx.work.BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("revive", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
