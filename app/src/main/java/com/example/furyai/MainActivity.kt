package com.example.furyai

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.furyai.accessibility.AutopilotAccessibilityService
import com.example.furyai.voice.WakeWordService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                FuryAiSetupScreen()
            }
        }
    }
}

@Composable
fun FuryAiSetupScreen() {
    val context = LocalContext.current
    var porcupineKey by remember { mutableStateOf("") }
    var geminiKey by remember { mutableStateOf("") }
    var isArmed by remember { mutableStateOf(false) }

    val hasFuryModel = remember {
        try {
            context.assets.open(WakeWordService.FURY_PPN_ASSET).use { true }
        } catch (_: Exception) {
            false
        }
    }

    val perms = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = WakeWordService.ACTION_START
                putExtra(WakeWordService.EXTRA_PORCUPINE_KEY, porcupineKey.trim())
                putExtra(WakeWordService.EXTRA_GEMINI_KEY, geminiKey.trim())
            }
            context.startForegroundService(intent)
            isArmed = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("furyAi", style = MaterialTheme.typography.headlineMedium)

        Text(
            text = if (hasFuryModel) {
                "Wake model 'fury_android.ppn' detected ✓"
            } else {
                "Add 'fury_android.ppn' to app/src/main/assets/ for hands-free \"Fury\" wake."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasFuryModel) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            }
        )

        OutlinedTextField(
            value = porcupineKey,
            onValueChange = { porcupineKey = it },
            label = { Text("Picovoice AccessKey") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = geminiKey,
            onValueChange = { geminiKey = it },
            label = { Text("Gemini API Key") },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            val connected = AutopilotAccessibilityService.instance != null
            Text(if (connected) "Accessibility Enabled ✓" else "1. Enable furyAi Accessibility")
        }

        Button(
            onClick = {
                if (!isArmed) {
                    permissionLauncher.launch(perms)
                } else {
                    context.stopService(Intent(context, WakeWordService::class.java))
                    isArmed = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isArmed) "Disarm furyAi" else "2. Arm furyAi")
        }

        if (isArmed) {
            OutlinedButton(
                onClick = {
                    val wakeIntent = Intent(context, WakeWordService::class.java).apply {
                        action = WakeWordService.ACTION_MANUAL_WAKE
                    }
                    context.startService(wakeIntent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Wake Fury Now (Test Voice)")
            }
        }
    }
}
