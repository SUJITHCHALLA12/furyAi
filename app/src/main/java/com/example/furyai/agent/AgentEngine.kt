package com.example.furyai.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.furyai.accessibility.AutopilotAccessibilityService
import com.example.furyai.data.FuryPhase
import com.example.furyai.data.FuryPrefs
import com.example.furyai.data.FuryStateHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
data class AgentAction(
    val thought: String = "",
    val action: String = "fail",
    val elementId: Int? = null,
    val text: String? = null,
    val x: Float? = null,
    val y: Float? = null,
    val direction: String? = null,
    val message: String? = null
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
        FuryStateHolder.addLog("FURY", text)

        val ready = withTimeoutOrNull(5_000) { ttsReady.await() } ?: false
        if (!ready) {
            Log.w(TAG, "TTS not ready, skipping: $text")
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
        val apiKey = prefs.geminiKey
        if (apiKey.isBlank()) {
            FuryStateHolder.addLog("ERROR", "Gemini key missing")
            speak("Sir, my Gemini API key is missing. Add it in Setup, then arm me again.")
            return
        }

        FuryStateHolder.setPhase(FuryPhase.EXECUTING)
        val history = mutableListOf<String>()
        var justApproved = false

        for (step in 1..maxSteps) {
            val uiDump = service.dumpScreenState()
            val screenshot = if (uiDump.lines().size < 8) service.captureScreenshotBase64() else null

            val decision = planNextAction(apiKey, userGoal, uiDump, history, screenshot)
            if (decision == null) {
                FuryStateHolder.setPhase(FuryPhase.ERROR)
                FuryStateHolder.addLog("ERROR", "Planner unreachable", "Check the Gemini key and network")
                speak("Sorry boss, I lost connection to my planner.")
                return
            }
            history.add("Step $step: ${decision.action} (${decision.thought})")
            FuryStateHolder.addLog("ACTION", "Step $step: ${decision.action}", decision.thought)

            // If the user just approved a confirm, skip the second prompt for the same tap.
            val skipGuard = justApproved
            justApproved = false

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
                    justApproved = true
                }
                "open_app" -> {
                    if (!service.launchApp(decision.text.orEmpty())) {
                        history.add("Failed to find app ${decision.text}")
                    }
                }
                "click" -> {
                    val id = decision.elementId
                    if (id != null) {
                        val label = service.labelOf(id)
                        // Code-level guard: risky taps need approval even if the model forgot to ask.
                        if (!skipGuard && prefs.requireSafetyConfirm && FuryPersona.isRiskyTarget(label)) {
                            val shown = label.ifBlank { "this" }
                            val approved = askUserConfirmation("Boss, should I tap \"$shown\"?")
                            if (!approved) {
                                speak("Understood, sir. I won't tap that.")
                                return
                            }
                            history.add("User approved tap on '$label'")
                        }
                        service.clickElement(id)
                    }
                }
                "type" -> {
                    val id = decision.elementId
                    val txt = decision.text
                    if (id != null && txt != null) service.typeIntoElement(id, txt)
                }
                "tap_xy" -> {
                    if (decision.x != null && decision.y != null) {
                        service.tapCoordinates(decision.x, decision.y)
                    }
                }
                "scroll" -> service.scroll(decision.direction ?: "down")
                "back" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                "home" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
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
    ): AgentAction? = withContext(Dispatchers.IO) {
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

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    Log.e(TAG, "Gemini HTTP ${resp.code}: $body")
                    return@withContext null
                }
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
        }.onFailure { Log.e(TAG, "Planner failure", it) }.getOrNull()
    }

    private fun buildPrompt(goal: String, uiDump: String, history: List<String>): String = """
        You are Fury, a loyal, sharp Android autopilot assistant. Control the phone step by step to finish the user's goal.

        PERSONA RULES
        - Every spoken "message" must address the user as "sir" or "boss".
        - If the user is only thanking you, return action "done" with message "${FuryPersona.GRATITUDE_REPLY}".

        SAFETY RULES
        - Before tapping Send, Call, Pay, Buy, Order, Submit, Delete, Remove, Transfer or Confirm, return action "confirm" with a short question. Tap only after the user approves.
        - Never enter payment details or passwords.

        OUTPUT
        Reply with ONLY one JSON object, no markdown:
        {"thought":"short reasoning","action":"open_app|click|type|tap_xy|scroll|back|home|wait|confirm|done|fail","elementId":0,"text":"app name or text to type","x":0.0,"y":0.0,"direction":"up|down|left|right","message":"spoken line for confirm, done or fail"}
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
