package com.sbjbiz.voicechanger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sbjbiz.voicechanger.PairState

@Composable
fun SetupScreen(
    developerOptionsOn: Boolean,
    paired: Boolean,
    state: PairState,
    onOpenDeveloperOptions: () -> Unit,
    onOpenWirelessDebugging: () -> Unit,
    onPair: (String) -> Unit,
    onStart: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    val busy = state == PairState.Pairing || state == PairState.Starting
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.Page)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            "Set up once, then change your voice in any game",
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Android only lets apps with debugging access feed sound into another app's mic. " +
                "This takes about a minute, and nothing leaves your phone.",
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = Ink.Second,
        )
        Spacer(Modifier.height(28.dp))

        Step(1, done = developerOptionsOn, title = "Developer options are on") {
            if (developerOptionsOn) {
                Text("Found on this phone", fontSize = 13.sp, color = Ink.Second)
            } else {
                Text(
                    "Settings › About phone › Software information, then tap Build number 7 times.",
                    fontSize = 13.sp, lineHeight = 18.sp, color = Ink.Second,
                )
                Spacer(Modifier.height(12.dp))
                GhostButton("Open About phone") { onOpenDeveloperOptions() }
            }
        }
        Spacer(Modifier.height(12.dp))

        Step(2, done = paired, title = "Pair Wireless debugging") {
            if (paired) {
                Text("Paired", fontSize = 13.sp, color = Ink.Second)
            } else {
                Text(
                    "Turn on Wireless debugging, tap Pair device with pairing code, and type the 6 digits " +
                        "in the notification that appears. The dialog closes if you leave it, so use the notification.",
                    fontSize = 13.sp, lineHeight = 18.sp, color = Ink.Second,
                )
                Spacer(Modifier.height(12.dp))
                GhostButton("Open Wireless debugging") { onOpenWirelessDebugging() }
                Spacer(Modifier.height(16.dp))
                Text("Or type it here, with the dialog open in split screen", fontSize = 13.sp, color = Ink.Muted)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = code,
                        onValueChange = { v -> code = v.filter { it.isDigit() }.take(6) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        textStyle = TextStyle(fontFamily = Inter, fontSize = 20.sp, color = Ink.Text, letterSpacing = 4.sp),
                        cursorBrush = SolidColor(Ink.Text),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Ink.Tile)
                            .border(1.dp, Ink.Edge2, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        decorationBox = { inner ->
                            if (code.isEmpty()) Text("Pairing code", fontSize = 16.sp, color = Ink.Dim)
                            inner()
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    MainButton("Pair", enabled = code.length == 6 && !busy) { onPair(code) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Step(3, done = state == PairState.Done, title = "Start the voice engine") {
            Text(
                "Runs quietly in the background. The mic stays off until a game or app records. " +
                    "After a restart it starts again by itself once you're on Wi-Fi.",
                fontSize = 13.sp, lineHeight = 18.sp, color = Ink.Second,
            )
            if (paired && state != PairState.Done) {
                Spacer(Modifier.height(12.dp))
                MainButton(if (state == PairState.Starting) "Starting…" else "Start", enabled = !busy) { onStart() }
            }
        }

        val message = when (state) {
            PairState.Pairing -> "Pairing…"
            PairState.Starting -> "Starting the voice engine…"
            is PairState.Failed -> state.message
            else -> null
        }
        if (message != null) {
            Spacer(Modifier.height(20.dp))
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(message, fontSize = 14.sp, lineHeight = 20.sp, color = if (state is PairState.Failed) Ink.Text else Ink.Second)
            }
        }
    }
}

@Composable
private fun Step(number: Int, done: Boolean, title: String, body: @Composable () -> Unit) {
    Card {
        Row(Modifier.padding(20.dp)) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (done) Ink.Text else Ink.Page)
                    .border(if (done) 0.dp else 1.dp, Ink.Edge2, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (done) "✓" else number.toString(), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (done) Ink.Page else Ink.Text)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 3.dp))
                Spacer(Modifier.height(6.dp))
                body()
            }
        }
    }
}
