package com.sbjbiz.voicechanger.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.android.AdbMdns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private class Manager(context: Context) : AbsAdbConnectionManager() {
    private val identity = AdbIdentity.get(context)

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(10, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
    }

    override fun getPrivateKey(): PrivateKey = identity.privateKey
    override fun getCertificate(): Certificate = identity.certificate
    override fun getDeviceName(): String = "Voice Changer"
}

/** Android no longer trusts this app's key: setup has to pair again. */
class PairingLost : Exception("Wireless debugging forgot this app. Pair it again.")

/**
 * This phone's own Wireless debugging, reached over 127.0.0.1. It is only a
 * way in: it pairs once, then starts the voice engine as the shell user, and
 * is closed again. Nothing here leaves the phone.
 */
object Adb {
    private const val HOST = "127.0.0.1"
    private val lock = Mutex()

    /** Finds the port an adb service announces on this phone, or null. */
    suspend fun findPort(context: Context, type: String, timeoutMs: Long): Int? = withContext(Dispatchers.IO) {
        val port = AtomicInteger(-1)
        val found = CountDownLatch(1)
        val mdns = AdbMdns(context.applicationContext, type) { _: InetAddress?, p: Int ->
            if (p > 0 && port.compareAndSet(-1, p)) found.countDown()
        }
        mdns.start()
        try {
            found.await(timeoutMs, TimeUnit.MILLISECONDS)
        } finally {
            mdns.stop()
        }
        port.get().takeIf { it > 0 }
    }

    /** Pairs with the code shown in Settings. */
    suspend fun pair(context: Context, code: String): Result<Unit> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val port = findPort(context, AdbMdns.SERVICE_TYPE_TLS_PAIRING, 15_000)
                    ?: error("The pairing dialog was not found. Keep it open in Settings and try again.")
                val ok = Manager(context).use { it.pair(HOST, port, code) }
                check(ok) { "Pairing was refused. Check the code and try again." }
            }
        }
    }

    /**
     * Connects, runs one shell command, returns what it printed, and
     * disconnects. One stream per connection: libadb never answers adbd's
     * close of a stream, and adbd stops opening new ones after a few.
     */
    suspend fun run(context: Context, command: String): Result<String> = lock.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val port = findPort(context, AdbMdns.SERVICE_TYPE_TLS_CONNECT, 8_000)
                    ?: error("Wireless debugging is off, or this phone is not on Wi-Fi.")
                val manager = Manager(context)
                // A command that never ends would hold the lock forever.
                val watchdog = java.util.Timer(true).apply {
                    schedule(object : java.util.TimerTask() {
                        override fun run() {
                            runCatching { manager.disconnect() }
                        }
                    }, 30_000)
                }
                try {
                    val connected = try {
                        manager.connect(HOST, port)
                    } catch (e: io.github.muntashirakon.adb.AdbPairingRequiredException) {
                        throw PairingLost()
                    } catch (e: io.github.muntashirakon.adb.AdbAuthenticationFailedException) {
                        throw PairingLost()
                    }
                    check(connected) { "Wireless debugging did not accept the connection." }
                    manager.openStream("exec:$command").use { stream ->
                        val input = stream.openInputStream()
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        while (true) {
                            // A stream adbd has closed can answer -1 or throw.
                            val n = try {
                                input.read(buf, 0, buf.size)
                            } catch (e: java.io.IOException) {
                                -1
                            }
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                } finally {
                    watchdog.cancel()
                    runCatching { manager.disconnect() }
                }
            }
        }
    }
}
