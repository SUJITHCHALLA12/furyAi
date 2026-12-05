package com.example.furyai

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.coroutines.resume
import com.example.furyai.accessibility.AutopilotAccessibilityService
import com.example.furyai.accessibility.CaptureService
import com.example.furyai.accessibility.ScreenCapture
import com.example.furyai.data.FuryPrefs
import com.example.furyai.data.FurySchedule
import com.example.furyai.data.FuryStateHolder
import com.example.furyai.data.ScheduledTaskStore
import com.example.furyai.ui.screens.ActivityLogScreen
import com.example.furyai.ui.screens.ChatHistoryScreen
import com.example.furyai.ui.screens.FuryCoreScreen
import com.example.furyai.ui.screens.SettingsScreen
import com.example.furyai.ui.theme.FuryColors
import com.example.furyai.ui.theme.FuryTheme
import com.example.furyai.voice.WakeWordService

private enum class FuryTab(val label: String) {
    CORE("Fury Core"),
    HISTORY("History"),
    ACTIVITY("Activity"),
    SETTINGS("Setup")
}

/**
 * True when the owner has enabled Fury's accessibility service in system
 * settings — the setting is the source of truth. The Setup screen used to
 * read only the live service instance, so after Android or MIUI killed the
 * process the row showed the service as off even though the grant was
 * still there, which looked like the permission had reset itself.
 */
private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val expected = "${context.packageName}/" +
        "com.example.furyai.accessibility.AutopilotAccessibilityService"
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ).orEmpty()
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FuryStateHolder.initializeChatHistory(applicationContext)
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
    var geminiKey by remember { mutableStateOf(prefs.geminiKey) }
    var modelProvider by remember { mutableStateOf(prefs.modelProvider) }
    var geminiModel by remember { mutableStateOf(prefs.geminiModel) }
    var customEndpoint by remember { mutableStateOf(prefs.customEndpoint) }
    var customModel by remember { mutableStateOf(prefs.customModel) }
    var customKey by remember { mutableStateOf(prefs.customKey) }
    var schedules by remember { mutableStateOf(ScheduledTaskStore.load(context)) }
    var savedSkills by remember {
        mutableStateOf(com.example.furyai.data.SavedSkillStore.load(context))
    }
    var speechRate by remember { mutableFloatStateOf(prefs.speechRate) }
    var ttsPitch by remember { mutableFloatStateOf(prefs.ttsPitch) }
    var ttsVoiceName by remember { mutableStateOf(prefs.ttsVoiceName) }
    var voiceNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var followUpEnabled by remember { mutableStateOf(prefs.followUpGratitudeWindow) }
    var failoverEnabled by remember { mutableStateOf(prefs.failoverEnabled) }

    // Voice changing: list the TTS voices installed on this phone once, for
    // the Settings voice picker. A throwaway engine instance is used and shut
    // down immediately; Fury's own engine applies the saved choice when it
    // speaks.
    LaunchedEffect(Unit) {
        voiceNames = try {
            kotlin.coroutines.suspendCoroutine { cont ->
                var probe: android.speech.tts.TextToSpeech? = null
                probe = android.speech.tts.TextToSpeech(context.applicationContext) { status ->
                    val names = if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                        try {
                            probe?.voices?.map { it.name }?.sorted() ?: emptyList()
                        } catch (e: Exception) {
                            emptyList()
                        }
                    } else {
                        emptyList()
                    }
                    probe?.shutdown()
                    cont.resume(names)
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    var hasMic by remember { mutableStateOf(false) }
    var hasAccessibility by remember { mutableStateOf(false) }
    var hasScreenCapture by remember { mutableStateOf(false) }
    var isBatteryUnrestricted by remember { mutableStateOf(false) }

    // True once the owner adds a trained custom wake model; the bundled
    // openWakeWord stand-in works either way (see docs/WAKE-WORD.md).
    val hasWakeModel = remember {
        runCatching {
            context.assets.open(com.example.furyai.voice.OpenWakeWordDetector.CUSTOM_MODEL_ASSET).use { true }
        }.getOrDefault(false)
    }

    fun refreshSystemChecks() {
        hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasAccessibility = AutopilotAccessibilityService.instance != null ||
            isAccessibilityServiceEnabled(context)
        // Android 11+ captures through AccessibilityService.takeScreenshot.
        // MediaProjection is required only on Android 10 (API 29).
        hasScreenCapture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || ScreenCapture.isRunning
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

    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            val captureIntent = Intent(context, CaptureService::class.java).apply {
                action = CaptureService.ACTION_START
                putExtra(CaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(CaptureService.EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, captureIntent)
            Handler(Looper.getMainLooper()).postDelayed({ refreshSystemChecks() }, 700)
        }
        refreshSystemChecks()
    }

    // If the owner left wake listening on, reopening the app brings it back:
    // the armed state used to live only in memory, so once MIUI or Android
    // killed the service process, Fury stayed off until it was re-armed by
    // hand — the "permissions reset" the owner kept hitting. The persisted
    // intent (FuryPrefs.wakeEnabled) plus this resume fixes that; a revoked
    // mic permission still routes through the normal Arm flow instead.
    LaunchedEffect(Unit) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (prefs.wakeEnabled && micGranted) {
            startFuryService()
        }
    }

    // Cinematic opening: rings unlock like a vault, the eye flames up,
    // then the app fades in. Shows once per cold start; tap skips it.
    var showSplash by remember { mutableStateOf(true) }
    if (showSplash) {
        com.example.furyai.ui.screens.FurySplashScreen(onFinished = { showSplash = false })
        return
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
                    selected = currentTab == FuryTab.HISTORY,
                    onClick = { currentTab = FuryTab.HISTORY },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                    label = { Text(FuryTab.HISTORY.label) }
                )
                NavigationBarItem(
                    selected = currentTab == FuryTab.ACTIVITY,
                    onClick = { currentTab = FuryTab.ACTIVITY },
                    icon = { Icon(Icons.Rounded.List, contentDescription = null) },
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
                    hasCapture = hasScreenCapture,
                    hasWakeModel = hasWakeModel,
                    hasKeys = if (modelProvider == FuryPrefs.PROVIDER_OPENAI) {
                        customKey.isNotBlank()
                    } else {
                        geminiKey.isNotBlank()
                    },
                    onToggleArm = {
                        if (!uiState.isArmed) {
                            permissionLauncher.launch(perms)
                        } else {
                            // Explicit disarm: clear the persisted intent too,
                            // or the boot/task-removed restarts would undo it.
                            prefs.wakeEnabled = false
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
                        FuryStateHolder.addChatMessage(fromUser = true, text = cmd)
                        context.startService(
                            Intent(context, WakeWordService::class.java).apply {
                                action = WakeWordService.ACTION_TEXT_COMMAND
                                putExtra(WakeWordService.EXTRA_COMMAND_TEXT, cmd)
                                putExtra(WakeWordService.EXTRA_CHAT_MESSAGE_ADDED, true)
                            }
                        )
                    },
                    onOpenSettings = { currentTab = FuryTab.SETTINGS }
                )

                FuryTab.HISTORY -> ChatHistoryScreen(
                    conversations = uiState.chatHistory,
                    historyError = uiState.chatHistoryError,
                    onNewChat = {
                        FuryStateHolder.startNewChat()
                        currentTab = FuryTab.CORE
                    }
                )

                FuryTab.ACTIVITY -> ActivityLogScreen(
                    logs = uiState.logs,
                    lastRunTrace = uiState.lastRunTrace,
                    savedSkills = savedSkills,
                    onSaveTraceAsSkill = { trace, reviewedGoal ->
                        if (com.example.furyai.data.SavedSkillStore.isGoalSafe(reviewedGoal)) {
                            val skill = com.example.furyai.data.FurySkill(
                                goal = reviewedGoal.trim(),
                                steps = trace.steps
                            )
                            savedSkills = savedSkills + skill
                            com.example.furyai.data.SavedSkillStore.save(context, savedSkills)
                        }
                    },
                    onRunSkill = { skill ->
                        context.startService(
                            Intent(context, WakeWordService::class.java).apply {
                                action = WakeWordService.ACTION_TEXT_COMMAND
                                putExtra(WakeWordService.EXTRA_COMMAND_TEXT, skill.goal)
                            }
                        )
                    },
                    onEditSkill = { skill, reviewedGoal ->
                        if (com.example.furyai.data.SavedSkillStore.isGoalSafe(reviewedGoal)) {
                            savedSkills = savedSkills.map {
                                if (it.id == skill.id) it.copy(goal = reviewedGoal.trim()) else it
                            }
                            com.example.furyai.data.SavedSkillStore.save(context, savedSkills)
                        }
                    },
                    onDeleteSkill = { skill ->
                        savedSkills = savedSkills.filterNot { it.id == skill.id }
                        com.example.furyai.data.SavedSkillStore.save(context, savedSkills)
                    },
                    onClearLogs = { FuryStateHolder.clearLogs() }
                )

                FuryTab.SETTINGS -> SettingsScreen(
                    geminiKey = geminiKey,
                    speechRate = speechRate,
                    followUpEnabled = followUpEnabled,
                    hasMicPermission = hasMic,
                    hasAccessibility = hasAccessibility,
                    hasScreenCapture = hasScreenCapture,
                    requiresProjectionCapture = Build.VERSION.SDK_INT < Build.VERSION_CODES.R,
                    hasWakeModel = hasWakeModel,
                    isBatteryUnrestricted = isBatteryUnrestricted,
                    onSaveKeys = { g ->
                        geminiKey = g.trim()
                        prefs.geminiKey = geminiKey
                    },
                    modelProvider = modelProvider,
                    geminiModel = geminiModel,
                    customEndpoint = customEndpoint,
                    customModel = customModel,
                    customKey = customKey,
                    failoverEnabled = failoverEnabled,
                    onSaveModelConfig = { provider, gModel, endpoint, cModel, cKey ->
                        modelProvider = provider
                        geminiModel = gModel.trim().ifBlank { FuryPrefs.DEFAULT_GEMINI_MODEL }
                        customEndpoint = endpoint.trim()
                        customModel = cModel.trim()
                        customKey = cKey.trim()
                        prefs.modelProvider = modelProvider
                        prefs.geminiModel = geminiModel
                        prefs.customEndpoint = customEndpoint
                        prefs.customModel = customModel
                        prefs.customKey = customKey
                    },
                    schedules = schedules,
                    onAddSchedule = { hour, minute, task ->
                        val schedule = FurySchedule(hour = hour, minute = minute, task = task)
                        schedules = schedules + schedule
                        ScheduledTaskStore.save(context, schedules)
                        ScheduledTaskStore.arm(context, schedule)
                    },
                    onToggleSchedule = { schedule, enabled ->
                        val updated = schedule.copy(enabled = enabled)
                        schedules = schedules.map { if (it.id == schedule.id) updated else it }
                        ScheduledTaskStore.save(context, schedules)
                        ScheduledTaskStore.arm(context, updated)
                    },
                    onRemoveSchedule = { schedule ->
                        schedules = schedules.filterNot { it.id == schedule.id }
                        ScheduledTaskStore.save(context, schedules)
                        ScheduledTaskStore.disarm(context, schedule.id)
                    },
                    onSpeechRateChange = {
                        speechRate = it
                        prefs.speechRate = it
                    },
                    ttsPitch = ttsPitch,
                    ttsVoiceName = ttsVoiceName,
                    voiceNames = voiceNames,
                    onTtsPitchChange = {
                        ttsPitch = it
                        prefs.ttsPitch = it
                    },
                    onTtsVoiceChange = {
                        ttsVoiceName = it
                        prefs.ttsVoiceName = it
                    },
                    onFollowUpToggle = {
                        followUpEnabled = it
                        prefs.followUpGratitudeWindow = it
                    },
                    onFailoverToggle = {
                        failoverEnabled = it
                        prefs.failoverEnabled = it
                    },
                    onRequestMic = { permissionLauncher.launch(perms) },
                    onOpenAccessibility = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenAppDetails = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    },
                    onOpenAutostart = {
                        // MIUI's own Autostart switch — the setting that decides
                        // whether Fury may restart itself after a reboot or a
                        // swipe-away. Falls back to Fury's app-details page on
                        // devices without MIUI's security centre.
                        val autostartIntent = Intent().setComponent(
                            ComponentName(
                                "com.miui.securitycenter",
                                "com.miui.permcenter.autostart.AutoStartManagementActivity"
                            )
                        )
                        val opened = runCatching {
                            context.startActivity(autostartIntent)
                            true
                        }.getOrDefault(false)
                        if (!opened) {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                            )
                        }
                    },
                    onRequestScreenCapture = {
                        val manager = context.getSystemService(MediaProjectionManager::class.java)
                        captureLauncher.launch(manager.createScreenCaptureIntent())
                    },
                    onStopScreenCapture = {
                        context.stopService(Intent(context, CaptureService::class.java))
                        hasScreenCapture = false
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
