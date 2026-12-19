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
    private const val MAIN = "com.sbjbiz.voicechanger.engine.Main"

    suspend fun start(context: Context): Result<Unit> {
        val app = context.applicationContext
        if (EngineClient.running(app)) return Result.success(Unit)
        wirelessDebuggingOn(app)
        val staged = runCatching { stage(app) }.getOrElse { return Result.failure(it) }
        val pkg = app.packageName
        val command = buildString {
            append("pkill -f '[c]om.sbjbiz.voicechanger.engine.Main'; ")
            // Lets the app switch Wireless debugging on after a restart.
            append("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>/dev/null; ")
            append("cp '$staged' $DEVICE_JAR && chmod 644 $DEVICE_JAR && ")
            append("VC_TOKEN=${Prefs.token(app)} ")
            append("VC_EFFECT=${Prefs.effect(app)} ")
            append("VC_SCOPE=${Prefs.scopeWire(app)} ")
            append("VC_HEAR=${if (Prefs.hear(app)) 1 else 0} ")
            append("VC_ON=${if (Prefs.on(app)) 1 else 0} ")
            append("CLASSPATH=$DEVICE_JAR setsid nohup app_process / $MAIN ${EngineClient.PORT} ")
            append("< /dev/null > $LOG 2>&1 & echo launched")
        }
        val out = Adb.run(app, command).getOrElse { return Result.failure(it) }
        if (!out.contains("launched")) return Result.failure(IllegalStateException("The engine could not be copied: ${out.trim()}"))
        repeat(32) {
            delay(250)
            if (EngineClient.running(app)) return Result.success(Unit)
        }
        val log = Adb.run(app, "tail -n 20 $LOG").getOrDefault("")
        return Result.failure(IllegalStateException("The engine did not start.\n${log.trim()}"))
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

    private suspend fun stage(context: Context): String = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(null) ?: error("No storage the shell can read the engine from.")
        val out = File(dir, ASSET)
        context.assets.open(ASSET).use { input -> out.outputStream().use { input.copyTo(it) } }
        out.absolutePath
    }
}
