package com.sbjbiz.voicechanger

import android.content.Context
import android.content.SharedPreferences
import java.security.SecureRandom

/** Everything the app remembers, in one small preferences file. */
object Prefs {
    private const val FILE = "voice"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The secret the engine asks for on every command, made once. */
    fun token(context: Context): String {
        val p = prefs(context)
        p.getString("token", null)?.let { return it }
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val token = bytes.joinToString("") { "%02x".format(it) }
        p.edit().putString("token", token).apply()
        return token
    }

    fun paired(context: Context): Boolean = prefs(context).getBoolean("paired", false)
    fun setPaired(context: Context, value: Boolean) = prefs(context).edit().putBoolean("paired", value).apply()

    /** Paired and the engine started once: the home screen from then on. */
    fun setupDone(context: Context): Boolean = prefs(context).getBoolean("setup_done", false)
    fun setSetupDone(context: Context, value: Boolean) = prefs(context).edit().putBoolean("setup_done", value).apply()

    fun effect(context: Context): String = prefs(context).getString("effect", "deep") ?: "deep"
    fun setEffect(context: Context, key: String) = prefs(context).edit().putString("effect", key).apply()

    /** Whether the voice is on: the engine listens for apps that record. */
    fun on(context: Context): Boolean = prefs(context).getBoolean("on", false)
    fun setOn(context: Context, value: Boolean) = prefs(context).edit().putBoolean("on", value).apply()

    fun hear(context: Context): Boolean = prefs(context).getBoolean("hear", false)
    fun setHear(context: Context, value: Boolean) = prefs(context).edit().putBoolean("hear", value).apply()

    /** Empty means every app; otherwise the package names chosen. */
    fun scope(context: Context): Set<String> = prefs(context).getStringSet("scope", emptySet()) ?: emptySet()
    fun setScope(context: Context, packages: Set<String>) =
        prefs(context).edit().putStringSet("scope", packages.toSet()).apply()

    fun onlyChosen(context: Context): Boolean = prefs(context).getBoolean("only_chosen", false)
    fun setOnlyChosen(context: Context, value: Boolean) = prefs(context).edit().putBoolean("only_chosen", value).apply()

    fun startAfterRestart(context: Context): Boolean = prefs(context).getBoolean("after_restart", true)
    fun setStartAfterRestart(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("after_restart", value).apply()

    /** What the engine is sent as its scope: "all", "none" or a comma list. */
    fun scopeWire(context: Context): String {
        if (!onlyChosen(context)) return "all"
        val chosen = scope(context)
        return if (chosen.isEmpty()) "none" else chosen.sorted().joinToString(",")
    }
}
