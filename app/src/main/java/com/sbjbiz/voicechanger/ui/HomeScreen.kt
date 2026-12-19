package com.sbjbiz.voicechanger.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sbjbiz.voicechanger.Effect
import com.sbjbiz.voicechanger.Effects
import com.sbjbiz.voicechanger.engine.EngineStatus

/** What the home screen needs to draw itself. */
data class HomeState(
    val on: Boolean,
    val effect: String,
    /** Null while the engine is not answering. */
    val status: EngineStatus?,
    val starting: Boolean,
    val error: String?,
)

@Composable
fun HomeScreen(
    state: HomeState,
    appName: (String) -> String,
    onToggle: (Boolean) -> Unit,
    onPick: (String) -> Unit,
    onStartEngine: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.Page)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Voice Changer", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onSettings() }
                    .semantics { contentDescription = "Settings" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(com.sbjbiz.voicechanger.R.drawable.ic_settings), contentDescription = null, tint = Ink.Second, modifier = Modifier.size(22.dp))
            }
        }
        StatusCard(state, appName, onToggle, onStartEngine)
        val chosen = Effects.byKey(state.effect).key
        for (group in Effects.groups) {
            SectionTitle(group.title)
            group.effects.chunked(3).forEachIndexed { index, line ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (effect in line) {
                        EffectTile(effect, effect.key == chosen, Modifier.weight(1f)) { onPick(effect.key) }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Text(
            "Works in games, app calls and voice recorders. Normal phone calls can't be changed. " +
                "Wear headphones in calls so your new voice doesn't echo back.",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = Ink.Muted,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 28.dp),
        )
    }
}

@Composable
private fun StatusCard(
    state: HomeState,
    appName: (String) -> String,
    onToggle: (Boolean) -> Unit,
    onStartEngine: () -> Unit,
) {
    val name = Effects.byKey(state.effect).name
    val engineUp = state.status != null
    val live = state.on && state.status?.live == true
    val where = state.status?.apps?.firstOrNull()?.let(appName)
    val title: String
    val line: String
    when {
        state.starting -> {
            title = "Starting"
            line = "Opening Wireless debugging and starting the voice engine. A few seconds."
        }
        state.error != null -> {
            title = "Not running"
            line = state.error
        }
        !state.on -> {
            title = "Off"
            line = "Turn it on, then pick a voice."
        }
        !engineUp -> {
            title = "Engine stopped"
            line = "It ends when the phone restarts or Wireless debugging goes off."
        }
        live -> {
            title = if (where != null) "Live in $where" else "Live"
            line = "Mic on while ${where ?: "the app"} is listening. It closes when it stops."
        }
        else -> {
            title = "Ready · $name"
            line = "Mic is off. It opens only while a game or app is recording."
        }
    }
    Card {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (live) Ink.Text else Color.Transparent)
                        .border(2.dp, if (state.on && engineUp) Ink.Text else Ink.Dim, CircleShape),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    // Selectable, so an error can be copied and sent.
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(line, fontSize = 13.sp, lineHeight = 18.sp, color = Ink.Second)
                    }
                }
                Spacer(Modifier.width(12.dp))
                VoiceSwitch(
                    on = state.on,
                    label = if (state.on) "Turn voice changer off" else "Turn voice changer on",
                    enabled = !state.starting,
                    onChange = onToggle,
                )
            }
            if (state.on && !state.starting && (!engineUp || state.error != null)) {
                Spacer(Modifier.height(16.dp))
                GhostButton("Start engine") { onStartEngine() }
            }
            if (live) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Meter(Modifier.weight(1f).height(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(name, fontSize = 13.sp, color = Ink.Second)
                }
            }
        }
    }
}

@Composable
private fun Meter(modifier: Modifier) {
    val levels = Effects.meter(28)
    Canvas(modifier) {
        val bar = 4.dp.toPx()
        val gap = 3.dp.toPx()
        levels.forEachIndexed { i, v ->
            val h = (6 + v * 22) * density
            val x = i * (bar + gap) + bar / 2
            if (x > size.width) return@forEachIndexed
            drawLine(
                color = if (i < 19) Ink.Text else Ink.Off,
                start = Offset(x, size.height / 2 - h / 2),
                end = Offset(x, size.height / 2 + h / 2),
                strokeWidth = bar,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun EffectTile(effect: Effect, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val ink = if (isSelected) Ink.Page else Color(0xFFBDBDBD)
    val points = Effects.wave(effect.key)
    Column(
        modifier
            .height(96.dp)
            .clip(shape)
            .background(if (isSelected) Ink.Text else Ink.Tile)
            .border(1.dp, if (isSelected) Ink.Text else Ink.Edge, shape)
            .clickable(role = Role.RadioButton) { onClick() }
            .semantics { selected = isSelected }
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Canvas(Modifier.size(width = 80.dp, height = 28.dp)) {
            val sx = size.width / 80f
            val sy = size.height / 28f
            val path = Path()
            points.forEachIndexed { i, y ->
                if (i == 0) path.moveTo(0f, y * sy) else path.lineTo(i * sx, y * sy)
            }
            drawPath(path, ink, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Column {
            Text(effect.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (isSelected) Ink.Page else Ink.Text, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(effect.meta, fontSize = 12.sp, color = if (isSelected) Color(0xFF3A3A3A) else Ink.Muted, maxLines = 1)
        }
    }
}

fun appLabel(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg.substringAfterLast('.'))
