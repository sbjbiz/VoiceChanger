package com.sbjbiz.voicechanger.engine

import android.content.Context
import com.sbjbiz.voicechanger.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** What the engine says about itself. */
data class EngineStatus(
    val on: Boolean,
    val effect: String,
    val live: Boolean,
    /** Package names of the apps the mic is open for, when live. */
    val apps: List<String>,
)

/**
 * Talks to the voice engine over 127.0.0.1, one line out and one line back,
 * each command carrying the app's token so no other app can drive it.
 */
object EngineClient {
    const val PORT = 41587

    /** The engine this app ships (Main.VERSION); an older one is replaced. */
    const val VERSION = "2"

    suspend fun send(context: Context, command: String, readMs: Int = 4000): String? = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", PORT), 400)
                socket.soTimeout = readMs
                val out = socket.getOutputStream()
                out.write("${Prefs.token(context)} $command\n".toByteArray(Charsets.UTF_8))
                out.flush()
                socket.getInputStream().bufferedReader(Charsets.UTF_8).readLine()
            }
        }.getOrNull()
    }

    /** Any engine answering, current or left over from an older app version. */
    suspend fun running(context: Context): Boolean = send(context, "PING", 1500)?.startsWith("PONG") == true

    suspend fun current(context: Context): Boolean = send(context, "PING", 1500) == "PONG $VERSION"

    suspend fun status(context: Context): EngineStatus? {
        val line = send(context, "STATUS", 1500) ?: return null
        val parts = line.split(" ")
        if (parts.size < 5 || parts[0] != "STATUS") return null
        return EngineStatus(
            on = parts[1] == "on",
            effect = parts[2],
            live = parts[3] == "live",
            apps = parts[4].takeIf { it != "-" }?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
        )
    }
}
