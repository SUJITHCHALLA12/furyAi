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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

@Composable
fun SettingsScreen(
    geminiKey: String,
    speechRate: Float,
    followUpEnabled: Boolean,
    hasMicPermission: Boolean,
    hasAccessibility: Boolean,
    hasScreenCapture: Boolean,
    requiresProjectionCapture: Boolean,
    hasWakeModel: Boolean,
    isBatteryUnrestricted: Boolean,
    onSaveKeys: (String) -> Unit,
    modelProvider: String,
    geminiModel: String,
    customEndpoint: String,
    customModel: String,
    customKey: String,
    failoverEnabled: Boolean,
    onSaveModelConfig: (String, String, String, String, String) -> Unit,
    schedules: List<com.example.furyai.data.FurySchedule>,
    onAddSchedule: (Int, Int, String) -> Unit,
    onToggleSchedule: (com.example.furyai.data.FurySchedule, Boolean) -> Unit,
    onRemoveSchedule: (com.example.furyai.data.FurySchedule) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    ttsPitch: Float,
    ttsVoiceName: String,
    voiceNames: List<String>,
    onTtsPitchChange: (Float) -> Unit,
    onTtsVoiceChange: (String) -> Unit,
    onFollowUpToggle: (Boolean) -> Unit,
    onFailoverToggle: (Boolean) -> Unit,
    onRequestMic: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onOpenAutostart: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onStopScreenCapture: () -> Unit,
    onRequestBatteryExemption: () -> Unit
) {
    var geminiInput by remember(geminiKey) { mutableStateOf(geminiKey) }
    var showKeys by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var testInFlight by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testSucceeded by remember { mutableStateOf(false) }
    var providerInput by remember(modelProvider) { mutableStateOf(modelProvider) }
    var geminiModelInput by remember(geminiModel) { mutableStateOf(geminiModel) }
    var endpointInput by remember(customEndpoint) { mutableStateOf(customEndpoint) }
    var customModelInput by remember(customModel) { mutableStateOf(customModel) }
    var customKeyInput by remember(customKey) { mutableStateOf(customKey) }
    var modelSavedBanner by remember { mutableStateOf(false) }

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

        SettingsCard(title = "AI Keys") {
            OutlinedTextField(
                value = geminiInput,
                onValueChange = { geminiInput = it; savedBanner = false; testMessage = null },
                label = { Text("Gemini API Key") },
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

            Button(
                onClick = {
                    onSaveKeys(geminiInput)
                    savedBanner = true
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = FuryColors.Crimson)
            ) {
                Text(if (savedBanner) "Saved ✓" else "Save Keys")
            }
        }

        SettingsCard(title = "Planner Model") {
            Text(
                text = "Fury plans with Gemini by default, or with any OpenAI-compatible " +
                    "vision endpoint you configure. The phone calls the endpoint directly; " +
                    "keys stay in encrypted on-device storage.",
                style = MaterialTheme.typography.bodySmall,
                color = FuryColors.TextMuted
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = providerInput != "openai",
                    onClick = { providerInput = "gemini"; modelSavedBanner = false },
                    label = { Text("Gemini") }
                )
                FilterChip(
                    selected = providerInput == "openai",
                    onClick = { providerInput = "openai"; modelSavedBanner = false },
                    label = { Text("Custom endpoint") }
                )
            }

            if (providerInput == "openai") {
                OutlinedTextField(
                    value = endpointInput,
                    onValueChange = { endpointInput = it; modelSavedBanner = false; testMessage = null },
                    label = { Text("Endpoint URL (e.g. https://api.openai.com/v1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customModelInput,
                    onValueChange = { customModelInput = it; modelSavedBanner = false; testMessage = null },
                    label = { Text("Model name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customKeyInput,
                    onValueChange = { customKeyInput = it; modelSavedBanner = false; testMessage = null },
                    label = { Text("Endpoint API Key") },
                    visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = geminiModelInput,
                    onValueChange = { geminiModelInput = it; modelSavedBanner = false; testMessage = null },
                    label = { Text("Gemini model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    onSaveModelConfig(
                        providerInput, geminiModelInput, endpointInput, customModelInput, customKeyInput
                    )
                    modelSavedBanner = true
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = FuryColors.Crimson)
            ) {
                Text(if (modelSavedBanner) "Saved ✓" else "Save planner settings")
            }

            OutlinedButton(
                onClick = {
                    // Tests the saved planner configuration, not unsaved edits above.
                    testInFlight = true
                    testMessage = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            if (modelProvider == "openai") {
                                testOpenAiConnection(customEndpoint, customModel, customKey)
                            } else {
                                testGeminiConnection(geminiKey, geminiModel)
                            }
                        }
                        testSucceeded = result.ok
                        testMessage = result.message
                        testInFlight = false
                    }
                },
                enabled = !testInFlight,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, FuryColors.Border)
            ) {
                Text(
                    if (testInFlight) "Testing…" else "Test connection",
                    color = FuryColors.TextPrimary
                )
            }

            testMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (testSucceeded) FuryColors.Emerald else FuryColors.Amber
                )
            }

            SwitchRow(
                title = "Automatic failover",
                subtitle = "If the selected provider stays busy or runs out of quota, " +
                    "Fury continues on the other configured provider instead of failing",
                checked = failoverEnabled,
                onCheckedChange = onFailoverToggle
            )
        }

        SettingsCard(title = "Scheduled Tasks") {
            Text(
                text = "Daily tasks Fury runs at a set time. They go through the same " +
                    "safety gates as typed commands — anything needing approval waits " +
                    "for you and is denied if unanswered. Scheduling never approves " +
                    "an action by itself.",
                style = MaterialTheme.typography.bodySmall,
                color = FuryColors.TextMuted
            )

            if (schedules.isEmpty()) {
                Text(
                    text = "No schedules yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FuryColors.TextMuted
                )
            }
            schedules.forEach { schedule ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = String.format("%02d:%02d", schedule.hour, schedule.minute),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FuryColors.TextPrimary
                        )
                        Text(
                            text = schedule.task,
                            style = MaterialTheme.typography.bodySmall,
                            color = FuryColors.TextMuted
                        )
                    }
                    Switch(
                        checked = schedule.enabled,
                        onCheckedChange = { onToggleSchedule(schedule, it) }
                    )
                    OutlinedButton(onClick = { onRemoveSchedule(schedule) }) {
                        Text("Remove")
                    }
                }
            }

            var newHour by remember { mutableStateOf("") }
            var newMinute by remember { mutableStateOf("") }
            var newTask by remember { mutableStateOf("") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newHour,
                    onValueChange = { newHour = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("HH") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = newMinute,
                    onValueChange = { newMinute = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("MM") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = newTask,
                onValueChange = { newTask = it },
                label = { Text("Task for Fury") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    val h = newHour.toIntOrNull()
                    val m = newMinute.toIntOrNull()
                    if (h != null && m != null && h in 0..23 && m in 0..59 && newTask.isNotBlank()) {
                        onAddSchedule(h, m, newTask.trim())
                        newHour = ""
                        newMinute = ""
                        newTask = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add schedule")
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
                    "Custom wake model 'assets/oww/fury.onnx' loaded ✓ — openWakeWord listens for \"Fury\" on-device."
                } else {
                    "Wake word runs on openWakeWord (free, on-device, no key). Until you add a trained model at 'app/src/main/assets/oww/fury.onnx', the bundled stand-in answers to \"Hey Jarvis\" — see docs/WAKE-WORD.md."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasWakeModel) FuryColors.Emerald else FuryColors.Amber
            )
        }

        SettingsCard(title = "Keep Fury available on MIUI") {
            Text(
                text = "Fury now brings its wake-word listening back by itself — after a reboot, " +
                    "after being swiped away, and when you reopen the app — as long as you left " +
                    "it armed. MIUI can still block those restarts: enable Autostart below, set " +
                    "Battery saver to No restrictions, and allow background pop-up windows. " +
                    "Lock Fury in Recents. Labels vary by MIUI version.",
                style = MaterialTheme.typography.bodySmall,
                color = FuryColors.TextMuted
            )
            OutlinedButton(onClick = onOpenAutostart, modifier = Modifier.fillMaxWidth()) {
                Text("Open Autostart settings")
            }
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

            Text(
                text = "Voice Pitch (${String.format("%.2f", ttsPitch)}x)",
                style = MaterialTheme.typography.bodyMedium,
                color = FuryColors.TextPrimary
            )
            Slider(
                value = ttsPitch,
                onValueChange = onTtsPitchChange,
                valueRange = 0.5f..2.0f
            )

            var voiceMenuOpen by remember { mutableStateOf(false) }
            Text(
                text = "Voice",
                style = MaterialTheme.typography.bodyMedium,
                color = FuryColors.TextPrimary
            )
            Box {
                OutlinedButton(
                    onClick = { voiceMenuOpen = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(ttsVoiceName.ifBlank { "Default (system voice)" })
                }
                DropdownMenu(
                    expanded = voiceMenuOpen,
                    onDismissRequest = { voiceMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Default (system voice)") },
                        onClick = {
                            onTtsVoiceChange("")
                            voiceMenuOpen = false
                        }
                    )
                    voiceNames.forEach { name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                onTtsVoiceChange(name)
                                voiceMenuOpen = false
                            }
                        )
                    }
                }
            }
            if (voiceNames.isEmpty()) {
                Text(
                    text = "No extra voices found — install voices in your phone's Text-to-speech settings to add choices here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FuryColors.TextMuted
                )
            }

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

private data class GeminiTestResult(val ok: Boolean, val message: String)

private val geminiTestClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(45, TimeUnit.SECONDS)
    .build()

private const val TEST_MAX_ATTEMPTS = 3
private const val TEST_RETRY_DELAY_MS = 1_500L

/**
 * Runs a connection test, retrying when the provider answers 429/503 —
 * those mean "busy, try again", not "your key is wrong", and Gemini in
 * particular returns 503 for an overloaded model several times a day.
 * A test that still lands on 503 after the retries says so plainly,
 * instead of leaving the owner thinking the setup is broken.
 * Blocking — call on a background dispatcher.
 */
private fun runConnectionTest(attempt: () -> Pair<GeminiTestResult, Int>): GeminiTestResult {
    var last: GeminiTestResult? = null
    var lastCode = -1
    for (n in 1..TEST_MAX_ATTEMPTS) {
        val (result, code) = attempt()
        if (result.ok) return result
        last = result
        lastCode = code
        if (code != 429 && code != 503) break
        if (n < TEST_MAX_ATTEMPTS) Thread.sleep(TEST_RETRY_DELAY_MS * n)
    }
    if (lastCode == 503) {
        return GeminiTestResult(
            false,
            "Failed — HTTP 503: the model service is overloaded right now. " +
                "That's the provider being busy, not a problem with your key or " +
                "settings — wait a few seconds and test again."
        )
    }
    return last ?: GeminiTestResult(false, "Failed")
}

/**
 * Tests the Gemini configuration, retrying provider-busy responses
 * (429/503) a few times before reporting — see [runConnectionTest].
 * Blocking — call on a background dispatcher.
 */
private fun testGeminiConnection(apiKey: String, model: String): GeminiTestResult {
    if (apiKey.isBlank()) return GeminiTestResult(false, "No Gemini key saved yet — save one first, then test.")
    return runConnectionTest { testGeminiConnectionOnce(apiKey, model) }
}

/**
 * One minimal generateContent call ("ping") against the same endpoint and header
 * shape the planner uses. The key travels in a header and is never logged or shown.
 * Returns the result plus the HTTP code (-1 when no response arrived).
 * Blocking — call on a background dispatcher.
 */
private fun testGeminiConnectionOnce(apiKey: String, model: String): Pair<GeminiTestResult, Int> {
    return try {
        val payload = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", "ping"))
                )
            )
        )
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        geminiTestClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                GeminiTestResult(true, "Connected — Gemini replied OK") to response.code
            } else {
                val detail = runCatching {
                    JSONObject(response.body?.string().orEmpty())
                        .optJSONObject("error")
                        ?.optString("message")
                        .orEmpty()
                }.getOrDefault("")
                val suffix = if (detail.isNotBlank()) ": ${detail.take(120)}" else ""
                GeminiTestResult(false, "Failed — HTTP ${response.code}$suffix") to response.code
            }
        }
    } catch (e: Exception) {
        GeminiTestResult(false, "Failed — ${e.message ?: e.javaClass.simpleName}") to -1
    }
}

/**
 * Tests the custom endpoint, retrying provider-busy responses (429/503)
 * a few times before reporting — see [runConnectionTest].
 * Blocking — call on a background dispatcher.
 */
private fun testOpenAiConnection(endpoint: String, model: String, apiKey: String): GeminiTestResult {
    if (endpoint.isBlank() || model.isBlank() || apiKey.isBlank()) {
        return GeminiTestResult(false, "Endpoint, model and key must all be saved first, then test.")
    }
    return runConnectionTest { testOpenAiConnectionOnce(endpoint, model, apiKey) }
}

/**
 * One minimal chat-completions call ("ping") against the owner's configured
 * OpenAI-compatible endpoint. Same header rule: the key is never logged or shown.
 * Returns the result plus the HTTP code (-1 when no response arrived).
 * Blocking — call on a background dispatcher.
 */
private fun testOpenAiConnectionOnce(endpoint: String, model: String, apiKey: String): Pair<GeminiTestResult, Int> {
    return try {
        val base = endpoint.trim().trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val payload = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", "ping")
                )
            )
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        geminiTestClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                GeminiTestResult(true, "Connected — the endpoint replied OK") to response.code
            } else {
                val detail = runCatching {
                    JSONObject(response.body?.string().orEmpty())
                        .optJSONObject("error")
                        ?.optString("message")
                        .orEmpty()
                }.getOrDefault("")
                val suffix = if (detail.isNotBlank()) ": ${detail.take(120)}" else ""
                GeminiTestResult(false, "Failed — HTTP ${response.code}$suffix") to response.code
            }
        }
    } catch (e: Exception) {
        GeminiTestResult(false, "Failed — ${e.message ?: e.javaClass.simpleName}") to -1
    }
}
