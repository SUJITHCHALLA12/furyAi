package com.example.furyai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.furyai.ui.theme.FuryColors

@Composable
fun SettingsScreen(
    porcupineKey: String,
    geminiKey: String,
    speechRate: Float,
    followUpEnabled: Boolean,
    hasMicPermission: Boolean,
    hasAccessibility: Boolean,
    hasScreenCapture: Boolean,
    requiresProjectionCapture: Boolean,
    hasWakeModel: Boolean,
    isBatteryUnrestricted: Boolean,
    onSaveKeys: (String, String) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onFollowUpToggle: (Boolean) -> Unit,
    onRequestMic: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onStopScreenCapture: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    var picovoiceInput by remember(porcupineKey) { mutableStateOf(porcupineKey) }
    var geminiInput by remember(geminiKey) { mutableStateOf(geminiKey) }
    var showKeys by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FuryColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Setup & Keys",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = FuryColors.TextPrimary
        )

        SettingsCard(title = "AI & Wake Engine Keys") {
            OutlinedTextField(
                value = picovoiceInput,
                onValueChange = { picovoiceInput = it; savedBanner = false },
                label = { Text("Picovoice AccessKey") },
                visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    IconButton(onClick = { showKeys = !showKeys }) {
                        Icon(
                            if (showKeys) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                }
            )

            OutlinedTextField(
                value = geminiInput,
                onValueChange = { geminiInput = it; savedBanner = false },
                label = { Text("Gemini API Key") },
                visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onSaveKeys(picovoiceInput, geminiInput)
                    savedBanner = true
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = FuryColors.Crimson)
            ) {
                Text(if (savedBanner) "Saved ✓" else "Save Keys")
            }
        }

        SettingsCard(title = "Device Permissions") {
            PermissionRow(
                title = "Microphone Access",
                subtitle = "Required for \"Fury\" wake detection & voice commands",
                granted = hasMicPermission,
                buttonLabel = "Grant",
                onAction = onRequestMic
            )
            HorizontalDivider(color = FuryColors.Border)
            PermissionRow(
                title = "furyAi Accessibility Service",
                subtitle = "Allows Fury to read screens & perform taps/typing",
                granted = hasAccessibility,
                buttonLabel = "Settings",
                onAction = onOpenAccessibility
            )
            HorizontalDivider(color = FuryColors.Border)
            if (requiresProjectionCapture) {
                PermissionRow(
                    title = "Screen capture",
                    subtitle = "Android 10 requires consent for each capture session.",
                    granted = hasScreenCapture,
                    buttonLabel = "Allow",
                    onAction = onRequestScreenCapture,
                    grantedActionLabel = "Stop",
                    onGrantedAction = onStopScreenCapture
                )
                HorizontalDivider(color = FuryColors.Border)
            } else {
                Text(
                    text = "Screen capture uses Android Accessibility on this version; no separate capture grant is needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FuryColors.Emerald
                )
            }
            PermissionRow(
                title = "Unrestricted Battery",
                subtitle = "Prevents Doze from pausing wake-word listening",
                granted = isBatteryUnrestricted,
                buttonLabel = "Allow",
                onAction = onRequestBatteryExemption
            )
            HorizontalDivider(color = FuryColors.Border)
            Text(
                text = if (hasWakeModel) {
                    "Wake model 'assets/fury_android.ppn' loaded ✓"
                } else {
                    "Missing 'app/src/main/assets/fury_android.ppn' — train \"Fury\" in Picovoice Console for hands-free wake."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasWakeModel) FuryColors.Emerald else FuryColors.Amber
            )
        }

        SettingsCard(title = "Keep Fury available on MIUI") {
            Text(
                text = "MIUI may pause background services. In Fury's app settings, enable Autostart, set Battery saver to No restrictions, and allow background pop-up windows. Lock Fury in Recents. Labels vary by MIUI version.",
                style = MaterialTheme.typography.bodySmall,
                color = FuryColors.TextMuted
            )
            OutlinedButton(onClick = onOpenAppDetails, modifier = Modifier.fillMaxWidth()) {
                Text("Open Fury app settings")
            }
        }

        SettingsCard(title = "Fury Behavior") {
            Text(
                text = "Voice Speed (${String.format("%.2f", speechRate)}x)",
                style = MaterialTheme.typography.bodyMedium,
                color = FuryColors.TextPrimary
            )
            Slider(
                value = speechRate,
                onValueChange = onSpeechRateChange,
                valueRange = 0.8f..1.35f
            )

            SwitchRow(
                title = "Post-task \"Thanks\" window",
                subtitle = "Stays listening briefly so \"Thanks\" replies \"Anytime for you, sir\"",
                checked = followUpEnabled,
                onCheckedChange = onFollowUpToggle
            )

            Text(
                text = "Safety checks are always on. Sensitive screens hand control back to you, and sensitive actions require approval.",
                style = MaterialTheme.typography.bodySmall,
                color = FuryColors.TextMuted
            )
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FuryColors.Surface,
        border = BorderStroke(1.dp, FuryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = FuryColors.Crimson
            )
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonLabel: String,
    onAction: () -> Unit,
    grantedActionLabel: String? = null,
    onGrantedAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = FuryColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FuryColors.TextMuted)
        }
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ready ✓", style = MaterialTheme.typography.labelMedium, color = FuryColors.Emerald)
                if (grantedActionLabel != null) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = onGrantedAction) { Text(grantedActionLabel) }
                }
            }
        } else {
            OutlinedButton(onClick = onAction) { Text(buttonLabel) }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = FuryColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FuryColors.TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
