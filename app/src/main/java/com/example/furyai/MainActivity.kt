package com.example.furyai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.furyai.accessibility.AutopilotAccessibilityService
import com.example.furyai.data.FuryPrefs
import com.example.furyai.data.FuryStateHolder
import com.example.furyai.ui.screens.ActivityLogScreen
import com.example.furyai.ui.screens.FuryCoreScreen
import com.example.furyai.ui.screens.SettingsScreen
import com.example.furyai.ui.theme.FuryColors
import com.example.furyai.ui.theme.FuryTheme
import com.example.furyai.voice.WakeWordService

private enum class FuryTab(val label: String) {
    CORE("Fury Core"),
    ACTIVITY("Activity"),
    SETTINGS("Setup")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FuryTheme {
                FuryAiApp()
            }
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
fun FuryAiApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { FuryPrefs(context) }
    val uiState by FuryStateHolder.state.collectAsState()

    var currentTab by remember { mutableStateOf(FuryTab.CORE) }
    var porcupineKey by remember { mutableStateOf(prefs.porcupineKey) }
    var geminiKey by remember { mutableStateOf(prefs.geminiKey) }
    var speechRate by remember { mutableFloatStateOf(prefs.speechRate) }
    var followUpEnabled by remember { mutableStateOf(prefs.followUpGratitudeWindow) }
    var safetyConfirmEnabled by remember { mutableStateOf(prefs.requireSafetyConfirm) }

    var hasMic by remember { mutableStateOf(false) }
    var hasAccessibility by remember { mutableStateOf(false) }
    var isBatteryUnrestricted by remember { mutableStateOf(false) }

    val hasWakeModel = remember {
        runCatching { context.assets.open(WakeWordService.FURY_PPN_ASSET).use { true } }
            .getOrDefault(false)
    }

    fun refreshSystemChecks() {
        hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasAccessibility = AutopilotAccessibilityService.instance != null
        val pm = context.getSystemService(PowerManager::class.java)
        isBatteryUnrestricted = pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    DisposableEffect(lifecycleOwner) {
        refreshSystemChecks()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshSystemChecks()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val perms = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    // The service reads keys from FuryPrefs, so save before starting it.
    fun startFuryService() {
        prefs.porcupineKey = porcupineKey
        prefs.geminiKey = geminiKey
        context.startForegroundService(
            Intent(context, WakeWordService::class.java).apply {
                action = WakeWordService.ACTION_START
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshSystemChecks()
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            startFuryService()
        }
    }

    Scaffold(
        containerColor = FuryColors.Background,
        bottomBar = {
            NavigationBar(containerColor = FuryColors.Surface) {
                NavigationBarItem(
                    selected = currentTab == FuryTab.CORE,
                    onClick = { currentTab = FuryTab.CORE },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    label = { Text(FuryTab.CORE.label) }
                )
                NavigationBarItem(
                    selected = currentTab == FuryTab.ACTIVITY,
                    onClick = { currentTab = FuryTab.ACTIVITY },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                    label = { Text(FuryTab.ACTIVITY.label) }
                )
                NavigationBarItem(
                    selected = currentTab == FuryTab.SETTINGS,
                    onClick = { currentTab = FuryTab.SETTINGS },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                    label = { Text(FuryTab.SETTINGS.label) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (currentTab) {
                FuryTab.CORE -> FuryCoreScreen(
                    uiState = uiState,
                    hasMicPermission = hasMic,
                    hasAccessibility = hasAccessibility,
                    hasWakeModel = hasWakeModel,
                    hasKeys = geminiKey.isNotBlank(),
                    onToggleArm = {
                        if (!uiState.isArmed) {
                            permissionLauncher.launch(perms)
                        } else {
                            context.stopService(Intent(context, WakeWordService::class.java))
                        }
                    },
                    onManualWake = {
                        context.startService(
                            Intent(context, WakeWordService::class.java).apply {
                                action = WakeWordService.ACTION_MANUAL_WAKE
                            }
                        )
                    },
                    onSendTextCommand = { cmd ->
                        context.startService(
                            Intent(context, WakeWordService::class.java).apply {
                                action = WakeWordService.ACTION_TEXT_COMMAND
                                putExtra(WakeWordService.EXTRA_COMMAND_TEXT, cmd)
                            }
                        )
                    },
                    onOpenSettings = { currentTab = FuryTab.SETTINGS }
                )

                FuryTab.ACTIVITY -> ActivityLogScreen(
                    logs = uiState.logs,
                    onClearLogs = { FuryStateHolder.clearLogs() }
                )

                FuryTab.SETTINGS -> SettingsScreen(
                    porcupineKey = porcupineKey,
                    geminiKey = geminiKey,
                    speechRate = speechRate,
                    followUpEnabled = followUpEnabled,
                    safetyConfirmEnabled = safetyConfirmEnabled,
                    hasMicPermission = hasMic,
                    hasAccessibility = hasAccessibility,
                    hasWakeModel = hasWakeModel,
                    isBatteryUnrestricted = isBatteryUnrestricted,
                    onSaveKeys = { p, g ->
                        porcupineKey = p.trim()
                        geminiKey = g.trim()
                        prefs.porcupineKey = porcupineKey
                        prefs.geminiKey = geminiKey
                    },
                    onSpeechRateChange = {
                        speechRate = it
                        prefs.speechRate = it
                    },
                    onFollowUpToggle = {
                        followUpEnabled = it
                        prefs.followUpGratitudeWindow = it
                    },
                    onSafetyConfirmToggle = {
                        safetyConfirmEnabled = it
                        prefs.requireSafetyConfirm = it
                    },
                    onRequestMic = { permissionLauncher.launch(perms) },
                    onOpenAccessibility = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onRequestBatteryExemption = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                )
            }
        }
    }
}
