package com.sbjbiz.voicechanger.engine

import android.content.Context
import android.provider.Settings
import com.sbjbiz.voicechanger.Prefs
import com.sbjbiz.voicechanger.adb.Adb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Starts the voice engine as the shell user: copies its jar out of the APK,
 * then runs it detached with app_process over this phone's own Wireless
 * debugging. After that the engine runs on its own until the phone restarts.
 */
object EngineStarter {
    private const val ASSET = "voicechanger-engine.jar"
    private const val DEVICE_JAR = "/data/local/tmp/voicechanger-engine.jar"
    private const val LOG = "/data/local/tmp/voicechanger-engine.log"
    private const val PACKAGE_PART = "com.sbjbiz.voicechanger"

    suspend fun start(context: Context): Result<Unit> {
        val app = context.applicationContext
        if (EngineClient.current(app)) return Result.success(Unit)
        wirelessDebuggingOn(app)
        val (staged, hash) = runCatching { stage(app) }.getOrElse { return Result.failure(it) }
        val pkg = app.packageName
        val command = buildString {
            append("pkill -f '[c]om.sbjbiz.voicechanger.engine.Main'; ")
            // Lets the app switch Wireless debugging on after a restart.
            append("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>/dev/null; ")
            // Checked after the copy: the staged file sits in shared storage.
            append("cp '$staged' $DEVICE_JAR && chmod 644 $DEVICE_JAR || { echo copy-failed; exit 0; }; ")
            append("[ \"\$(sha256sum $DEVICE_JAR | cut -d' ' -f1)\" = $hash ] || { echo hash-failed; exit 0; }; ")
            // The class name goes in a variable: written out in full, the
            // pkill above would match this very command line and kill it.
            append("P=$PACKAGE_PART; ")
            append("VC_TOKEN=${Prefs.token(app)} ")
            append("VC_EFFECT=${Prefs.effect(app)} ")
            append("VC_SCOPE=${Prefs.scopeWire(app)} ")
            append("VC_HEAR=${if (Prefs.hear(app)) 1 else 0} ")
            append("VC_ON=${if (Prefs.on(app)) 1 else 0} ")
            append("CLASSPATH=$DEVICE_JAR setsid nohup app_process / \${P}.engine.Main ${EngineClient.PORT} ")
            append("< /dev/null > $LOG 2>&1 & echo launched; ")
            // Stays connected while the engine comes up, then reports what
            // happened, so a failed start says why.
            append("sleep 2; ")
            append("echo \"engine process: \$(pgrep -f 'voicechanger[.]engine' >/dev/null && echo running || echo gone)\"; ")
            append("echo '-- engine log:'; tail -n 8 $LOG; ")
            append("echo '-- system log:'; logcat -d -t 600 2>/dev/null | grep -iE 'voicechanger|scrcpy|AndroidRuntime|app_process' | tail -n 10")
        }
        val out = Adb.run(app, command).getOrElse { error ->
            if (error is com.sbjbiz.voicechanger.adb.PairingLost) com.sbjbiz.voicechanger.Pairing.lost(app)
            return Result.failure(error)
        }
        if (!out.contains("launched")) {
            val why = when {
                out.contains("copy-failed") -> "The shell could not copy the engine."
                out.contains("hash-failed") -> "The engine file was changed before it could run. Try again."
                else -> "The shell gave no answer${if (out.isBlank()) "" else ": ${out.trim()}"}."
            }
            return Result.failure(IllegalStateException(why))
        }
        repeat(52) {
            delay(250)
            if (EngineClient.current(app)) return Result.success(Unit)
        }
        val report = out.substringAfter("launched").trim()
        return Result.failure(IllegalStateException("The engine did not start.\n$report"))
    }

    /** Stops the engine; the mic and the voice are released with it. */
    suspend fun stop(context: Context) {
        EngineClient.send(context.applicationContext, "QUIT")
    }

    /**
     * Turns Wireless debugging on where the app may (the shell grants it
     * WRITE_SECURE_SETTINGS at the first start), for starts after a restart.
     */
    suspend fun wirelessDebuggingOn(context: Context): Boolean = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val on = runCatching { Settings.Global.getInt(resolver, "adb_wifi_enabled", 0) == 1 }.getOrDefault(false)
        if (on) return@withContext true
        val written = runCatching { Settings.Global.putInt(resolver, "adb_wifi_enabled", 1) }.getOrDefault(false)
        if (written) delay(2500)
        written
    }

    /** Copies the jar where the shell can read it; returns its path and SHA-256. */
    private suspend fun stage(context: Context): Pair<String, String> = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(null) ?: error("No storage the shell can read the engine from.")
        val bytes = context.assets.open(ASSET).use { it.readBytes() }
        val out = File(dir, ASSET)
        out.writeBytes(bytes)
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        out.absolutePath to hash
    }
}
