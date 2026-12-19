package com.sbjbiz.voicechanger

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sbjbiz.voicechanger.engine.EngineClient
import com.sbjbiz.voicechanger.engine.EngineStatus
import com.sbjbiz.voicechanger.ui.HomeScreen
import com.sbjbiz.voicechanger.ui.HomeState
import com.sbjbiz.voicechanger.ui.Ink
import com.sbjbiz.voicechanger.ui.SettingsScreen
import com.sbjbiz.voicechanger.ui.SettingsState
import com.sbjbiz.voicechanger.ui.SetupScreen
import com.sbjbiz.voicechanger.ui.VoiceTheme
import com.sbjbiz.voicechanger.ui.appLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            VoiceTheme {
                Surface(color = Ink.Page, contentColor = Ink.Text) { App(this) }
            }
        }
    }

    fun openDeveloperOptions(wireless: Boolean) {
        val intent = if (wireless) {
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
        } else {
            Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    fun addTile() {
        val bar = getSystemService(StatusBarManager::class.java)
        bar.requestAddTileService(
            ComponentName(this, VoiceTile::class.java),
            "Voice Changer",
            Icon.createWithResource(this, R.drawable.ic_bars),
            mainExecutor,
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                Toast.makeText(this, "The tile is already in Quick Settings", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private enum class Screen { HOME, SETTINGS }

@Composable
private fun App(activity: MainActivity) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val tick by VoiceControl.changed.collectAsState()
    val pairState by Pairing.state.collectAsState()
    var screen by remember { mutableStateOf(Screen.HOME) }
    var status by remember { mutableStateOf<EngineStatus?>(null) }
    var starting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var devOn by remember { mutableStateOf(developerOptionsOn(activity)) }

    // Asks the engine how it is, once a second, only while the app is open.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                status = EngineClient.status(context)
                devOn = developerOptionsOn(activity)
                delay(1000)
            }
        }
    }

    // Read on every change, so the screen follows the tile and notification.
    @Suppress("UNUSED_VARIABLE") val seen = tick
    val paired = Prefs.paired(context)

    if (!Prefs.setupDone(context)) {
        SetupScreen(
            developerOptionsOn = devOn,
            paired = paired,
            state = pairState,
            onOpenDeveloperOptions = { activity.openDeveloperOptions(wireless = false) },
            onOpenWirelessDebugging = {
                Pairing.reset()
                PairingService.open(activity)
                activity.openDeveloperOptions(wireless = true)
            },
            onPair = { code -> VoiceControl.scope.launch { Pairing.pairAndStart(context, code) } },
            onStart = { VoiceControl.scope.launch { Pairing.startEngine(context) } },
        )
        return
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            state = HomeState(
                on = Prefs.on(context),
                effect = Prefs.effect(context),
                status = status,
                starting = starting,
                error = error,
            ),
            appName = { appLabel(context, it) },
            onToggle = { on ->
                error = null
                starting = on && status == null
                scope.launch {
                    val result = VoiceControl.setOn(context, on)
                    starting = false
                    error = result.exceptionOrNull()?.message
                    status = EngineClient.status(context)
                }
            },
            onPick = { key -> scope.launch { VoiceControl.setEffect(context, key) } },
            onStartEngine = {
                error = null
                starting = true
                scope.launch {
                    val result = VoiceControl.setOn(context, true)
                    starting = false
                    error = result.exceptionOrNull()?.message
                    status = EngineClient.status(context)
                }
            },
            onSettings = { screen = Screen.SETTINGS },
        )
        Screen.SETTINGS -> {
            BackHandler { screen = Screen.HOME }
            val installed = remember {
                KnownApps.list.filter { (pkg, _) ->
                    runCatching { context.packageManager.getApplicationInfo(pkg, 0) }.isSuccess
                }
            }
            SettingsScreen(
                state = SettingsState(
                    onlyChosen = Prefs.onlyChosen(context),
                    apps = installed,
                    chosen = Prefs.scope(context),
                    hear = Prefs.hear(context),
                    engineRunning = status != null,
                    afterRestart = Prefs.startAfterRestart(context),
                    version = BuildConfigVersion.name(context),
                ),
                onBack = { screen = Screen.HOME },
                onOnlyChosen = { only ->
                    Prefs.setOnlyChosen(context, only)
                    scope.launch { VoiceControl.applyScope(context) }
                },
                onChoose = { pkg, on ->
                    val now = Prefs.scope(context).toMutableSet()
                    if (on) now.add(pkg) else now.remove(pkg)
                    Prefs.setScope(context, now)
                    scope.launch { VoiceControl.applyScope(context) }
                },
                onHear = { on -> scope.launch { VoiceControl.setHear(context, on) } },
                onAddTile = { activity.addTile() },
                onEngine = {
                    scope.launch {
                        val result = com.sbjbiz.voicechanger.engine.EngineStarter.start(context)
                        error = result.exceptionOrNull()?.message
                        status = EngineClient.status(context)
                        screen = Screen.HOME
                    }
                },
                onAfterRestart = { on ->
                    Prefs.setStartAfterRestart(context, on)
                    VoiceControl.touched(context)
                },
            )
        }
    }
}

private fun developerOptionsOn(activity: MainActivity): Boolean = runCatching {
    Settings.Global.getInt(activity.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
}.getOrDefault(false)

private object BuildConfigVersion {
    fun name(context: android.content.Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "1.0"
}
