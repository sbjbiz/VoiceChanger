package com.sbjbiz.voicechanger

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tanh

data class Effect(val key: String, val name: String, val meta: String)

data class EffectGroup(val title: String, val effects: List<Effect>)

/** The 23 voices, grouped as on the home screen. Keys match the engine's. */
object Effects {
    val groups = listOf(
        EffectGroup("Pitch", listOf(
            Effect("deep", "Deep", "Lower"),
            Effect("high", "High", "Higher"),
            Effect("chipmunk", "Chipmunk", "Squeaky"),
            Effect("giant", "Giant", "Octave down"),
            Effect("kid", "Kid", "Small, bright"),
        )),
        EffectGroup("Characters", listOf(
            Effect("monster", "Monster", "Low growl"),
            Effect("robot", "Robot", "Metallic"),
            Effect("alien", "Alien", "High, warbly"),
            Effect("ghost", "Ghost", "Airy, trembling"),
            Effect("demon", "Demon", "Distorted"),
        )),
        EffectGroup("Places", listOf(
            Effect("echo", "Echo", "Words repeat"),
            Effect("cave", "Cave", "Dark echo"),
            Effect("hall", "Hall", "Big room"),
            Effect("underwater", "Underwater", "Muffled"),
        )),
        EffectGroup("Devices", listOf(
            Effect("radio", "Radio", "Walkie-talkie"),
            Effect("telephone", "Telephone", "Old phone line"),
            Effect("megaphone", "Megaphone", "Loud, crunchy"),
            Effect("bit8", "8-bit", "Game console"),
        )),
        EffectGroup("Fun", listOf(
            Effect("wobble", "Wobble", "Swaying pitch"),
            Effect("choir", "Choir", "Three of you"),
            Effect("autotune", "Autotune", "Heavier"),
        )),
        EffectGroup("Natural", listOf(
            Effect("female", "Female", "Heavier"),
            Effect("male", "Male", "Heavier"),
        )),
    )

    val all: List<Effect> = groups.flatMap { it.effects }

    fun byKey(key: String): Effect = all.firstOrNull { it.key == key } ?: all.first()

    /**
     * The small waveform on each tile: 81 points across a 80 x 28 box, a
     * picture of what the voice does to a wave.
     */
    fun wave(key: String): FloatArray {
        val out = FloatArray(81)
        for (i in 0..80) {
            val t = i / 80.0
            fun env(c: Double, w: Double, a: Double) = a * exp(-((t - c) * (t - c)) / w)
            var y = when (key) {
                "deep" -> sin(t * PI * 4) * 10
                "high" -> sin(t * PI * 10) * 8
                "chipmunk" -> sin(t * PI * 18) * 6
                "giant" -> sin(t * PI * 2) * 12
                "kid" -> sin(t * PI * 8) * 7 + sin(t * PI * 16) * 2
                "monster" -> tanh(sin(t * PI * 3) * 3) * 11
                "robot" -> (if (sin(t * PI * 8) >= 0) 1.0 else -1.0) * 9
                "alien" -> sin(t * PI * (5 + 9 * t)) * 9
                "ghost" -> sin(t * PI * 6) * 11 * sin(t * PI)
                "demon" -> tanh(sin(t * PI * 3) * 4) * 9 + sin(i * 1.7) * 2.5
                "echo" -> sin(i * 1.3) * (env(0.14, 0.004, 12.0) + env(0.46, 0.004, 7.0) + env(0.78, 0.004, 4.0))
                "cave" -> sin(i * 1.1) * 12 * exp(-t * 2.4)
                "hall" -> sin(i * 0.9) * (if (t < 0.25) 12.0 else 12 * exp(-(t - 0.25) * 1.6))
                "underwater" -> sin(t * PI * 3) * 6 + sin(t * PI * 11) * 1.5
                "radio" -> max(-6.0, min(6.0, sin(t * PI * 9) * 10))
                "telephone" -> max(-4.0, min(4.0, sin(t * PI * 12) * 8))
                "megaphone" -> max(-10.0, min(10.0, sin(t * PI * 7) * 16))
                "bit8" -> round(sin(t * PI * 6) * 3) * 3.5
                "wobble" -> sin(t * PI * 8 + sin(t * PI * 3) * 3) * 9
                "choir" -> (sin(t * PI * 6) + sin(t * PI * 7.5) + sin(t * PI * 9)) * 3.6
                "autotune" -> {
                    val f = listOf(6, 10, 8, 12, 7)[min(4, (t * 5).toInt())]
                    sin(i * f * 0.08) * 8
                }
                "female" -> sin(t * PI * 10) * 7 + sin(t * PI * 30) * 1.5
                "male" -> sin(t * PI * 5) * 9 + sin(t * PI * 15) * 2
                else -> 0.0
            }
            y = max(-13.0, min(13.0, y))
            out[i] = (14 - y).toFloat()
        }
        return out
    }

    /** A steady little level picture for the live meter. */
    fun meter(count: Int): FloatArray = FloatArray(count) { i ->
        (0.25 + 0.75 * abs(sin(i * 0.9) * kotlin.math.cos(i * 0.37 + 1))).toFloat()
    }
}

/** Apps people pick most for "only apps I choose"; shown when installed. */
object KnownApps {
    val list = listOf(
        "com.dts.freefireth" to "Free Fire",
        "com.dts.freefiremax" to "Free Fire MAX",
        "com.tencent.ig" to "PUBG Mobile",
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.facebook.orca" to "Messenger",
        "com.imo.android.imoim" to "imo",
        "com.discord" to "Discord",
        "org.telegram.messenger" to "Telegram",
    )

    fun label(pkg: String): String = list.firstOrNull { it.first == pkg }?.second ?: pkg.substringAfterLast('.')
}
