package com.sbjbiz.voicechanger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SettingsState(
    val onlyChosen: Boolean,
    /** Installed apps that use the mic, package to name; null while loading. */
    val apps: List<Pair<String, String>>?,
    val chosen: Set<String>,
    val hear: Boolean,
    val engineRunning: Boolean,
    val afterRestart: Boolean,
    val version: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    onBack: () -> Unit,
    onOnlyChosen: (Boolean) -> Unit,
    onChoose: (String, Boolean) -> Unit,
    onHear: (Boolean) -> Unit,
    onAddTile: () -> Unit,
    onEngine: () -> Unit,
    onAfterRestart: (Boolean) -> Unit,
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
        Row(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onBack() }
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(com.sbjbiz.voicechanger.R.drawable.ic_back), contentDescription = null, tint = Ink.Text, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text("Settings", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
        }

        SectionTitle("Which apps hear the new voice")
        Card {
            Choice("Every app", "Games, messengers and recorders", !state.onlyChosen) { onOnlyChosen(false) }
            Hairline()
            Choice("Only apps I choose", "Everything else hears your real voice", state.onlyChosen) { onOnlyChosen(true) }
            if (state.onlyChosen) {
                if (state.apps.isNullOrEmpty()) {
                    Text(
                        if (state.apps == null) "Finding apps that use the mic…" else "No installed app uses the mic.",
                        fontSize = 13.sp, color = Ink.Second,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                    )
                } else {
                    FlowRow(
                        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Chosen apps first, so they stay in view in a long list.
                        for ((pkg, name) in state.apps.sortedByDescending { it.first in state.chosen }) {
                            Chip(name, pkg in state.chosen) { onChoose(pkg, it) }
                        }
                    }
                }
            }
        }

        SectionTitle("While you play")
        Card {
            SettingRow("Hear yourself", "Plays the new voice in your headphones") {
                VoiceSwitch(state.hear, "Hear yourself", onChange = onHear)
            }
            Hairline()
            SettingRow("Quick Settings tile", "Switch voices without leaving the game") {
                GhostButton("Add") { onAddTile() }
            }
        }

        SectionTitle("Connection")
        Card {
            SettingRow(
                "Voice engine",
                if (state.engineRunning) "Running" else "Stopped. Tap to start it",
                onClick = if (state.engineRunning) null else onEngine,
            )
            Hairline()
            SettingRow("After a restart", "Starts again on its own once you're on Wi-Fi") {
                VoiceSwitch(state.afterRestart, "Start after a restart", onChange = onAfterRestart)
            }
        }

        Text(
            "Voice Changer ${state.version} · by sbjbiz, with Claude",
            fontSize = 13.sp,
            color = Ink.Muted,
            modifier = Modifier.padding(start = 4.dp, top = 28.dp),
        )
        Text(
            "Nothing you say leaves the phone.",
            fontSize = 13.sp,
            color = Ink.Muted,
            modifier = Modifier.padding(start = 4.dp, top = 6.dp),
        )
    }
}

@Composable
private fun Choice(title: String, sub: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.RadioButton) { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(sub, fontSize = 13.sp, color = Ink.Second)
        }
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(2.dp, if (chosen) Ink.Text else Ink.Dim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (chosen) Box(Modifier.size(10.dp).clip(CircleShape).background(Ink.Text))
        }
    }
}

@Composable
private fun Chip(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(if (on) Ink.Text else Color.Transparent)
            .border(1.dp, if (on) Ink.Text else Ink.Edge2, shape)
            .clickable(role = Role.Checkbox) { onChange(!on) }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, fontSize = 14.sp, color = if (on) Ink.Page else Color(0xFFD4D4D4))
    }
}
