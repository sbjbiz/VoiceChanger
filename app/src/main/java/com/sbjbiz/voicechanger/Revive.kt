package com.sbjbiz.voicechanger

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.sbjbiz.voicechanger.engine.EngineStarter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A restart ends the engine and turns Wireless debugging off. When the voice
 * was on, this starts it again once the phone is on Wi-Fi.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        VoiceNotification.refresh(context)
        if (Prefs.setupDone(context) && Prefs.on(context) && Prefs.startAfterRestart(context)) {
            ReviveJob.schedule(context)
        }
    }
}

/** Android's own job runner: waits for Wi-Fi, retries with back-off on failure. */
class ReviveJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        work = VoiceControl.scope.launch {
            val ok = !Prefs.on(app) || EngineStarter.start(app).isSuccess
            if (ok) VoiceNotification.refresh(app)
            jobFinished(params, !ok)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 1

        fun schedule(context: Context) {
            val job = JobInfo.Builder(ID, ComponentName(context, ReviveJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setMinimumLatency(20_000)
                .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }
    }
}
