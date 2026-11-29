package com.example.furyai.ui.screens

import android.app.Activity
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.furyai.data.FuryPhase
import com.example.furyai.data.FuryStateHolder
import com.example.furyai.data.FuryUiState
import com.example.furyai.ui.theme.FuryColors

@Composable
fun FuryCoreScreen(
    uiState: FuryUiState,
    hasMicPermission: Boolean,
    hasAccessibility: Boolean,
    hasCapture: Boolean,
    hasWakeModel: Boolean,
    hasKeys: Boolean,
    onToggleArm: () -> Unit,
    onManualWake: () -> Unit,
    onSendTextCommand: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var quickCommand by remember { mutableStateOf("") }
    var dictationMessage by remember { mutableStateOf<String?>(null) }

    // Voice dictation only fills the command field; sending stays a manual tap.
    val dictationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                quickCommand = spoken
                dictationMessage = null
            } else {
                dictationMessage = "No words were recognized. Try dictating again."
            }
        } else {
            dictationMessage = "Dictation was cancelled or no speech was recognized."
        }
    }

    fun startDictation() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            dictationMessage = "No speech recognition service is available on this device."
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a command for Fury")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            dictationLauncher.launch(intent)
            dictationMessage = null
        } catch (e: ActivityNotFoundException) {
            dictationMessage = "No speech recognition app can handle dictation on this device."
        } catch (e: SecurityException) {
            dictationMessage = "Microphone permission is needed to dictate a command."
        }
    }

    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startDictation()
        } else {
            dictationMessage = "Microphone permission was denied. You can still type a command."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FuryColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "furyAi",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = FuryColors.TextPrimary
                )
                Text(
                    text = "Voice Autopilot • Wake word \"Fury\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = FuryColors.TextMuted
                )
            }
            PhaseBadge(phase = uiState.phase)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReadinessChip("Mic", hasMicPermission, Modifier.weight(1f), onOpenSettings)
            ReadinessChip("Control", hasAccessibility, Modifier.weight(1f), onOpenSettings)
            ReadinessChip("Capture", hasCapture, Modifier.weight(1f), onOpenSettings)
            ReadinessChip("Fury model", hasWakeModel, Modifier.weight(1f), onOpenSettings)
            ReadinessChip("Keys", hasKeys, Modifier.weight(1f), onOpenSettings)
        }

        Box(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .size(210.dp),
            contentAlignment = Alignment.Center
        ) {
            FuryCoreOrb(phase = uiState.phase)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = when (uiState.phase) {
                        FuryPhase.EXECUTING -> Icons.Rounded.Bolt
                        FuryPhase.AWAKE, FuryPhase.LISTENING_WAKE -> Icons.Rounded.GraphicEq
                        FuryPhase.CONFIRMING -> Icons.Rounded.VerifiedUser
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (uiState.isArmed) "FURY" else "OFFLINE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = FuryColors.Surface,
            border = BorderStroke(1.dp, FuryColors.Border)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.currentGoal.isNotBlank()) {
                    Text(
                        text = "ACTIVE GOAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = FuryColors.Amber
                    )
                    Text(
                        text = uiState.currentGoal,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FuryColors.TextPrimary
                    )
                    HorizontalDivider(color = FuryColors.Border)
                }
                Text(
                    text = "FURY SAYS",
                    style = MaterialTheme.typography.labelSmall,
                    color = FuryColors.Crimson
                )
                Text(
                    text = "\"${uiState.lastSpoken}\"",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = FuryColors.TextPrimary
                )
            }
        }

        uiState.pendingConfirmation?.let { confirmation ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = FuryColors.SurfaceElevated,
                border = BorderStroke(1.dp, FuryColors.Amber)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "CONFIRMATION NEEDED",
                        style = MaterialTheme.typography.labelSmall,
                        color = FuryColors.Amber
                    )
                    Text(
                        text = confirmation.prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FuryColors.TextPrimary
                    )
                    if (confirmation.recipient.isNotBlank()) {
                        Text(
                            text = "To: ${confirmation.recipient}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FuryColors.TextPrimary
                        )
                    }
                    if (confirmation.draftText.isNotBlank()) {
                        Text(
                            text = "Message: ${confirmation.draftText}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FuryColors.TextPrimary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { FuryStateHolder.answerConfirmation(true) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FuryColors.Emerald
                            )
                        ) {
                            Text("Allow", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { FuryStateHolder.answerConfirmation(false) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FuryColors.Border)
                        ) {
                            Text("Deny", color = FuryColors.TextPrimary)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onToggleArm,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.isArmed) FuryColors.SurfaceElevated else FuryColors.Crimson
                )
            ) {
                Icon(
                    imageVector = if (uiState.isArmed) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(if (uiState.isArmed) "Disarm" else "Arm furyAi", fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = onManualWake,
                enabled = uiState.isArmed,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (uiState.isArmed) FuryColors.Amber else FuryColors.Border
                )
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = FuryColors.Amber)
                Spacer(Modifier.width(8.dp))
                Text("Wake Fury", color = FuryColors.TextPrimary)
            }
        }

        OutlinedButton(
            onClick = { FuryStateHolder.requestTakeControl() },
            enabled = uiState.isArmed,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (uiState.isArmed) FuryColors.Amber else FuryColors.Border
            )
        ) {
            Icon(Icons.Rounded.PanTool, contentDescription = null, tint = FuryColors.Amber)
            Spacer(Modifier.width(8.dp))
            Text("Take control", color = FuryColors.TextPrimary)
        }

        OutlinedTextField(
            value = quickCommand,
            onValueChange = { quickCommand = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Instruct Fury or say \"Thanks\"...", color = FuryColors.TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            dictationMessage = null
                            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                                dictationMessage = "No speech recognition service is available on this device."
                                return@IconButton
                            }
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPermission) {
                                startDictation()
                            } else {
                                microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = "Dictate command",
                            tint = FuryColors.TextMuted
                        )
                    }
                    IconButton(
                        enabled = quickCommand.isNotBlank() && uiState.isArmed,
                        onClick = {
                            onSendTextCommand(quickCommand.trim())
                            quickCommand = ""
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command",
                            tint = if (quickCommand.isNotBlank() && uiState.isArmed) {
                                FuryColors.Crimson
                            } else {
                                FuryColors.TextMuted
                            }
                        )
                    }
                }
            }
        )
        dictationMessage?.let { message ->
            Text(
                text = message,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = FuryColors.Amber
            )
        }
    }
}

@Composable
private fun FuryCoreOrb(phase: FuryPhase) {
    val coreColor = when (phase) {
        FuryPhase.DISARMED -> FuryColors.TextMuted
        FuryPhase.LISTENING_WAKE -> FuryColors.Crimson
        FuryPhase.AWAKE -> FuryColors.Amber
        FuryPhase.SPEAKING -> FuryColors.Cyan
        FuryPhase.EXECUTING -> FuryColors.Emerald
        FuryPhase.CONFIRMING -> FuryColors.Amber
        FuryPhase.ERROR -> FuryColors.Crimson
    }

    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (phase == FuryPhase.AWAKE || phase == FuryPhase.EXECUTING) 700 else 1800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val maxR = size.minDimension / 2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = 0.35f), Color.Transparent)
            ),
            radius = maxR * pulse
        )
        drawCircle(
            color = coreColor.copy(alpha = 0.22f),
            radius = maxR * 0.68f
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor, coreColor.copy(alpha = 0.65f))
            ),
            radius = maxR * 0.50f
        )
    }
}

@Composable
private fun PhaseBadge(phase: FuryPhase) {
    val dotColor = when (phase) {
        FuryPhase.DISARMED -> FuryColors.TextMuted
        FuryPhase.LISTENING_WAKE -> FuryColors.Emerald
        FuryPhase.AWAKE, FuryPhase.CONFIRMING -> FuryColors.Amber
        FuryPhase.EXECUTING, FuryPhase.SPEAKING -> FuryColors.Cyan
        FuryPhase.ERROR -> FuryColors.Crimson
    }

    Surface(
        shape = CircleShape,
        color = FuryColors.SurfaceElevated,
        border = BorderStroke(1.dp, FuryColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = phase.label,
                style = MaterialTheme.typography.labelSmall,
                color = FuryColors.TextPrimary
            )
        }
    }
}

@Composable
private fun ReadinessChip(
    label: String,
    ready: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (ready) FuryColors.Emerald.copy(alpha = 0.12f) else FuryColors.Surface,
        border = BorderStroke(
            1.dp,
            if (ready) FuryColors.Emerald.copy(alpha = 0.5f) else FuryColors.Border
        )
    ) {
        Text(
            text = if (ready) "$label ✓" else label,
            modifier = Modifier.padding(vertical = 8.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = if (ready) FuryColors.Emerald else FuryColors.TextMuted
        )
    }
}
