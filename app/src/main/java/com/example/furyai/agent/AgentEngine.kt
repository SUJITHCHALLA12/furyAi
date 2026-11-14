package com.example.furyai.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.furyai.accessibility.AutopilotAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

@Serializable
data class AgentAction(
    val thought: String,
    val action: String,
    val elementId: Int? = null,
    val text: String? = null,
    val x: Float? = null,
    val y: Float? = null,
    val direction: String? = null,
    val message: String? = null
)

class AgentEngine(
    context: Context,
    private val geminiApiKey: String
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(1.02f)
                ttsReady = true
            }
        }
    }

    suspend fun speak(text: String) = withContext(Dispatchers.Main) {
        if (!ttsReady) delay(300)
        suspendCancellableCoroutine { cont ->
            val id = System.currentTimeMillis().toString()
            val engine = tts
            if (engine == null) {
                if (cont.isActive) cont.resume(Unit)
                return@suspendCancellableCoroutine
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (cont.isActive) cont.resume(Unit)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (cont.isActive) cont.resume(Unit)
                }
            })
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }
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
            speak("Boss, please enable furyAi in Accessibility Settings first.")
            return
        }

        if (geminiApiKey.isBlank()) {
            speak("Sir, my Gemini API key is missing.")
            return
        }

        val history = mutableListOf<String>()

        for (step in 1..maxSteps) {
            val uiDump = service.dumpScreenState()
            val screenshotB64 = if (uiDump.lines().size < 8) {
                service.captureScreenshotBase64()
            } else null

            val decision = planNextAction(userGoal, uiDump, history, screenshotB64)
            if (decision == null) {
                speak("Sorry boss, I lost connection to my planner.")
                return
            }

            history.add("Step $step: ${decision.action} (${decision.thought})")

            when (decision.action) {
                "done" -> {
                    speak(decision.message ?: "All done, boss.")
                    return
                }
                "fail" -> {
                    speak(decision.message ?: "I couldn't complete that for you, sir.")
                    return
                }
                "confirm" -> {
                    val prompt = decision.message ?: "Boss, should I go ahead with this?"
                    val approved = askUserConfirmation(prompt)
                    if (!approved) {
                        speak("Understood, sir. Cancelled.")
                        return
                    }
                    history.add("User confirmed: yes")
                }
                "open_app" -> {
                    val ok = service.launchApp(decision.text.orEmpty())
                    if (!ok) history.add("Failed to find app ${decision.text}")
                }
                "click" -> decision.elementId?.let { service.clickElement(it) }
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

        speak("Boss, I reached the step limit before finishing that task.")
    }

    private suspend fun planNextAction(
        goal: String,
        uiDump: String,
        history: List<String>,
        screenshotB64: String?
    ): AgentAction? = withContext(Dispatchers.IO) {
        val systemPrompt = """
            You are Fury (inside the furyAi app), a loyal, sharp personal Android Autopilot assistant.
            Persona rules:
            - ALWAYS address the user respectfully as "sir" or "boss" in every spoken "message".
            - If the user is only expressing thanks or gratitude, respond with action="done" and message="${FuryPersona.GRATITUDE_REPLY}".
            - Safety rule: ALWAYS use action="confirm" right BEFORE sending a message, placing a call, deleting data, or confirming a purchase.

            Control the device step-by-step to accomplish the user's goal.
            Reply ONLY with a single JSON object matching:
            {
              "thought": "short reasoning",
              "action": "open_app|click|type|tap_xy|scroll|back|home|wait|confirm|done|fail",
              "elementId": 0,
              "text": "app name or input text",
              "x": 0.0,
              "y": 0.0,
              "direction": "up|down|left|right",
              "message": "spoken message for confirm/done/fail"
            }
        """.trimIndent()

        val userPrompt = """
            USER GOAL: $goal
            ACTION HISTORY:
            ${history.takeLast(6).joinToString("\n")}

            CURRENT SCREEN UI NODES:
            $uiDump
        """.trimIndent()

        val parts = JSONArray().apply {
            put(JSONObject().put("text", "$systemPrompt\n\n$userPrompt"))
            if (screenshotB64 != null) {
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", screenshotB64)
                    )
                )
            }
        }

        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$geminiApiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val rawText = JSONObject(body)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                json.decodeFromString<AgentAction>(rawText)
            }
        }.getOrNull()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}
