package com.example.furyai.agent

import org.json.JSONArray
import org.json.JSONObject

/** Token usage reported by a planner response, when the provider returns it. */
data class PlannerUsage(val promptTokens: Int? = null, val completionTokens: Int? = null)

/** One parsed planner reply: the action (null when unparsable) plus any usage figures. */
data class PlannerReply(val action: AgentAction?, val usage: PlannerUsage = PlannerUsage())

/**
 * Wire formats for the two planner providers: Gemini's generateContent API and
 * any OpenAI-compatible chat-completions endpoint the owner configures.
 * Pure functions, so they are unit-tested on the JVM; the engine adds HTTP,
 * timing and cancellation around them. Keys are never part of a body built here.
 */
object PlannerProtocol {
    const val TEXT_REPLY_SYSTEM_PROMPT =
        "You are Fury, a helpful on-device assistant. Answer briefly in plain text."

    // ---------- Gemini (generativelanguage.googleapis.com) ----------

    fun geminiUrl(model: String): String =
        "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

    fun geminiBody(prompt: String, screenshotB64: String?): String {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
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
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
            .toString()
    }

    fun geminiTextBody(prompt: String): String =
        JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", TEXT_REPLY_SYSTEM_PROMPT))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            .toString()

    fun parseGeminiText(body: String): String {
        val parts = JSONObject(body)
            .getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
        return (0 until parts.length())
            .mapNotNull {
                parts.optJSONObject(it)?.optString("text", "")?.takeIf { text -> text.isNotBlank() }
            }
            .joinToString("\n")
    }

    fun parseGemini(body: String): PlannerReply {
        val root = JSONObject(body)
        val usage = root.optJSONObject("usageMetadata")?.let {
            PlannerUsage(
                promptTokens = it.optInt("promptTokenCount", -1).takeIf { v -> v >= 0 },
                completionTokens = it.optInt("candidatesTokenCount", -1).takeIf { v -> v >= 0 }
            )
        } ?: PlannerUsage()
        val text = root.getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        return PlannerReply(runCatching { AgentActionParser.parse(text) }.getOrNull(), usage)
    }

    // ---------- OpenAI-compatible (chat completions) ----------

    /** Accepts a base URL ("https://host/v1") or a full chat-completions URL. */
    fun openAiUrl(endpoint: String): String {
        val base = endpoint.trim().trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    fun openAiBody(model: String, prompt: String, screenshotB64: String?): String {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
        if (screenshotB64 != null) {
            content.put(
                JSONObject()
                    .put("type", "image_url")
                    .put(
                        "image_url",
                        JSONObject().put("url", "data:image/jpeg;base64,$screenshotB64")
                    )
            )
        }
        val message = JSONObject().put("role", "user").put("content", content)
        return JSONObject()
            .put("model", model)
            .put("messages", JSONArray().put(message))
            .toString()
    }

    fun openAiTextBody(model: String, prompt: String): String =
        JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("role", "system")
                            .put("content", TEXT_REPLY_SYSTEM_PROMPT)
                    )
                    .put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", prompt)
                    )
            )
            .toString()

    fun parseOpenAiText(body: String): String =
        JSONObject(body)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")

    fun parseOpenAi(body: String): PlannerReply {
        val root = JSONObject(body)
        val usage = root.optJSONObject("usage")?.let {
            PlannerUsage(
                promptTokens = it.optInt("prompt_tokens", -1).takeIf { v -> v >= 0 },
                completionTokens = it.optInt("completion_tokens", -1).takeIf { v -> v >= 0 }
            )
        } ?: PlannerUsage()
        val content = root.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
        return PlannerReply(runCatching { AgentActionParser.parse(content) }.getOrNull(), usage)
    }
}
