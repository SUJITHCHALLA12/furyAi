package com.example.furyai.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.furyai.accessibility.AutopilotAccessibilityService
import com.example.furyai.accessibility.ScreenCapture
import com.example.furyai.data.FuryPhase
import com.example.furyai.data.FuryPrefs
import com.example.furyai.data.FuryStateHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

@Serializable
data class AgentAction(
    val thought: String = "",
    val action: String = "fail",
    val elementId: Int? = null,
    val text: String? = null,
    val x: Float? = null,
    val y: Float? = null,
    val direction: String? = null,
    val message: String? = null,
    val needs_confirm: Boolean = false
)

/**
 * Speaks, plans and acts. Settings are read from [prefs] on every call, so the
 * speech-speed slider and the safety toggle take effect without re-arming.
 */
class AgentEngine(
    context: Context,
    private val prefs: FuryPrefs
) {
    companion object {
        private const val TAG = "FuryAgent"
        private const val GEMINI_MODEL = "gemini-2.5-flash"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val pending = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val ttsReady = CompletableDeferred<Boolean>()

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) = finish(utteranceId)
        override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = finish(utteranceId)
    }

    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            if (ok) {
                tts.language = Locale.US
                tts.setOnUtteranceProgressListener(progressListener)
            }
            ttsReady.complete(ok)
        }
    }

    private fun finish(id: String?) {
        if (id != null) pending.remove(id)?.complete(Unit)
    }

    /** Speaks a line with a form of address, and mirrors it to the live card and log. */
    suspend fun speak(raw: String) {
        val text = FuryPersona.withAddress(raw)
        FuryStateHolder.setPhase(FuryPhase.SPEAKING)
        FuryStateHolder.setLastSpoken(text)
        FuryStateHolder.addLog("FURY", "Spoken response")

        val ready = withTimeoutOrNull(5_000) { ttsReady.await() } ?: false
        if (!ready) {
            Log.w(TAG, "TTS not ready")
            return
        }

        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        pending[id] = done

        val accepted = withContext(Dispatchers.Main) {
            tts.setSpeechRate(prefs.speechRate)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.ERROR
        }
        if (!accepted) {
            pending.remove(id)
            return
        }
        withTimeoutOrNull(30_000) { done.await() }
        pending.remove(id)
    }

    suspend fun handleUtterance(
        utterance: String,
        askUserConfirmation: suspend (String) -> Boolean,
        maxSteps: Int = 15
    ): Boolean {
        if (FuryPersona.isPureGratitude(utterance)) {
            speak(FuryPersona.GRATITUDE_REPLY)
            return false
        }
        if (FuryPersona.startsWithGratitude(utterance)) {
            speak(FuryPersona.GRATITUDE_REPLY)
        }
        runGoal(utterance, askUserConfirmation, maxSteps)
        return true
    }

    suspend fun runGoal(
        userGoal: String,
        askUserConfirmation: suspend (String) -> Boolean,
        maxSteps: Int = 15
    ) {
        val service = AutopilotAccessibilityService.instance
        if (service == null) {
            FuryStateHolder.addLog("ERROR", "Accessibility is off")
            speak("Boss, please enable furyAi in Accessibility Settings first.")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !ScreenCapture.isRunning) {
            FuryStateHolder.addLog("ERROR", "Screen capture is not enabled")
            speak("Please enable Screen capture in Setup before starting a task.")
            return
        }
        val apiKey = prefs.geminiKey
        if (apiKey.isBlank()) {
            FuryStateHolder.addLog("ERROR", "Gemini key missing")
            speak("Sir, my Gemini API key is missing. Add it in Setup, then arm me again.")
            return
        }

        FuryStateHolder.setPhase(FuryPhase.EXECUTING)
        val history = mutableListOf<String>()
        for (step in 1..maxSteps) {
            val uiDump = withContext(Dispatchers.Main) { service.dumpScreenState() }
            val screenshot = withTimeoutOrNull(5_000) {
                withContext(Dispatchers.Main) { service.captureScreenshotBase64() }
            }
            if (screenshot.isNullOrBlank()) {
                FuryStateHolder.setPhase(FuryPhase.CONFIRMING)
                FuryStateHolder.addLog("ERROR", "Manual takeover required")
                speak("The screen is unavailable to inspect. I stopped so you can take control.")
                return
            }

            val decision = planNextAction(apiKey, userGoal, uiDump, history, screenshot)
            if (decision == null) {
                FuryStateHolder.setPhase(FuryPhase.ERROR)
                FuryStateHolder.addLog("ERROR", "Planner unreachable", "Check the Gemini key and network")
                speak("Sorry boss, I lost connection to my planner.")
                return
            }
            history.add("Step $step: ${decision.action}")
            FuryStateHolder.addLog("ACTION", "Step $step: ${decision.action}")

            val (activePackage, targetLabel, focusedPassword) = withContext(Dispatchers.Main) {
                Triple(
                    service.activeAppPackage()?.takeIf { appPackage ->
                        val capturedPackage = uiDump.lineSequence()
                            .firstOrNull { it.startsWith("Current Package:") }
                            ?.substringAfter(':')?.trim()
                        appPackage == capturedPackage
                    },
                    decision.elementId?.let(service::labelOf).orEmpty(),
                    service.hasFocusedPasswordField()
                )
            }
            val gate = AgentGates.check(
                action = decision.action,
                activePackage = activePackage,
                launchTarget = decision.text,
                targetLabel = targetLabel,
                screenText = uiDump,
                focusedPassword = focusedPassword,
                modelNeedsConfirm = decision.needs_confirm
            )
            when (gate) {
                AgentGates.Decision.BLOCK -> {
                    FuryStateHolder.setPhase(FuryPhase.ERROR)
                    FuryStateHolder.addLog("ERROR", "Blocked app")
                    speak("I cannot control that app.")
                    return
                }
                AgentGates.Decision.TAKEOVER -> {
                    FuryStateHolder.setPhase(FuryPhase.CONFIRMING)
                    FuryStateHolder.addLog("ERROR", "Manual takeover required")
                    speak("This screen needs you to take control. I stopped here.")
                    return
                }
                AgentGates.Decision.CONFIRM -> Unit
                AgentGates.Decision.ALLOW -> Unit
            }

            if (gate == AgentGates.Decision.CONFIRM && decision.action != "confirm") {
                val label = targetLabel.ifBlank { decision.text.orEmpty() }
                val prompt = if (label.isBlank()) {
                    "Boss, should I proceed with this action?"
                } else {
                    "Boss, should I proceed with $label?"
                }
                if (!askUserConfirmation(prompt)) {
                    FuryStateHolder.addLog("ACTION", "Action denied")
                    history.add("The user denied the action.")
                    continue
                }
                history.add("The user approved the action.")
            }

            when (decision.action) {
                "done" -> {
                    speak(decision.message ?: FuryPersona.DONE_REPLY)
                    return
                }
                "fail" -> {
                    FuryStateHolder.setPhase(FuryPhase.ERROR)
                    speak(decision.message ?: "I couldn't complete that for you, sir.")
                    return
                }
                "confirm" -> {
                    val approved = askUserConfirmation(
                        decision.message ?: "Boss, should I go ahead with this?"
                    )
                    if (!approved) {
                        speak("Understood, sir. Cancelled.")
                        return
                    }
                    history.add("User confirmed: yes")
                }
                "open_app" -> {
                    if (!withContext(Dispatchers.Main) { service.launchApp(decision.text.orEmpty()) }) {
                        history.add("Failed to find app ${decision.text}")
                    }
                }
                "click" -> {
                    val id = decision.elementId
                    if (id != null) {
                        withContext(Dispatchers.Main) { service.clickElement(id) }
                    }
                }
                "type" -> {
                    val id = decision.elementId
                    val txt = decision.text
                    if (id != null && txt != null) {
                        if (!withContext(Dispatchers.Main) { service.typeIntoElement(id, txt) }) {
                            FuryStateHolder.addLog("ERROR", "Text entry refused")
                        }
                    }
                }
                "tap_xy" -> {
                    if (decision.x != null && decision.y != null) {
                        withContext(Dispatchers.Main) {
                            service.tapCoordinates(decision.x, decision.y)
                        }
                    }
                }
                "scroll" -> withContext(Dispatchers.Main) {
                    service.scroll(decision.direction ?: "down")
                }
                "back" -> withContext(Dispatchers.Main) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                }
                "home" -> withContext(Dispatchers.Main) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                }
                "wait" -> delay(1500)
            }

            delay(1200)
        }

        FuryStateHolder.setPhase(FuryPhase.ERROR)
        speak("Boss, I reached the step limit before finishing that task.")
    }

    private suspend fun planNextAction(
        apiKey: String,
        goal: String,
        uiDump: String,
        history: List<String>,
        screenshotB64: String?
    ): AgentAction? = suspendCancellableCoroutine { continuation ->
        val parts = JSONArray().put(JSONObject().put("text", buildPrompt(goal, uiDump, history)))
        if (screenshotB64 != null) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", screenshotB64)
                )
            )
        }

        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

        // The key goes in a header, not the URL, so it stays out of logs.
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val call = client.newCall(req)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) {
                Log.e(TAG, "Planner request failed (${e.javaClass.simpleName})")
                if (continuation.isActive) continuation.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use { resp ->
                        if (!resp.isSuccessful) {
                            Log.e(TAG, "Gemini HTTP ${resp.code}")
                            return@use null
                        }
                        val body = resp.body?.string().orEmpty()
                        val text = JSONObject(body)
                            .getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                        val clean = text.trim()
                            .removePrefix("```json")
                            .removePrefix("```")
                            .removeSuffix("```")
                            .trim()
                        json.decodeFromString<AgentAction>(clean)
                    }
                }.onFailure { Log.e(TAG, "Planner response rejected (${it.javaClass.simpleName})") }
                    .getOrNull()
                if (continuation.isActive) continuation.resume(result)
            }
        })
    }

    private fun buildPrompt(goal: String, uiDump: String, history: List<String>): String = """
        You are Fury, a loyal, sharp Android autopilot assistant. Control the phone step by step to finish the user's goal.

        PERSONA RULES
        - Every spoken "message" must address the user as "sir" or "boss".
        - If the user is only thanking you, return action "done" with message "${FuryPersona.GRATITUDE_REPLY}".

        SAFETY RULES
        - Before tapping Send, Call, Pay, Buy, Order, Submit, Delete, Remove, Transfer or Confirm, return action "confirm" with a short question. Tap only after the user approves.
        - Return action "takeover" for logins, passwords, PINs, OTPs, CAPTCHAs, or payment card screens.
        - Never enter payment details or passwords.

        OUTPUT
        Reply with ONLY one JSON object, no markdown:
        {"thought":"short reasoning","action":"open_app|click|type|tap_xy|scroll|back|home|wait|confirm|takeover|done|fail","elementId":0,"text":"app name or text to type","x":0.0,"y":0.0,"direction":"up|down|left|right","message":"spoken line for confirm, done or fail","needs_confirm":false}
        elementId must be an integer index taken from the node list.

        USER GOAL: $goal

        ACTION HISTORY (latest last):
        ${history.takeLast(6).joinToString("\n")}

        CURRENT SCREEN NODES:
        $uiDump
    """.trimIndent()

    fun shutdown() {
        pending.values.forEach { it.complete(Unit) }
        pending.clear()
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
    }
}
