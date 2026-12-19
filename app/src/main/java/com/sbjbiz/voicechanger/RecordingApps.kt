package com.sbjbiz.voicechanger

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Installed apps that ask for the microphone: the ones a voice can go to. */
object RecordingApps {
    suspend fun list(context: Context): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName && asksForMic(pm, it) }
            .map { it to label(pm, it) }
            .sortedBy { it.second.lowercase() }
    }

    private fun asksForMic(pm: PackageManager, pkg: String): Boolean = runCatching {
        pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions
            ?.contains(Manifest.permission.RECORD_AUDIO) == true
    }.getOrDefault(false)

    private fun label(pm: PackageManager, pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}
