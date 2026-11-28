package com.example.furyai.agent

import kotlinx.serialization.json.Json

/** Parses one model action and rejects action names the executor does not implement. */
internal object AgentActionParser {
    private val json = Json { coerceInputValues = true }
    private val allowedActions = setOf(
        "launch", "tap", "type", "swipe", "back", "home", "long_press",
        "double_tap", "wait", "takeover", "finish"
    )

    fun parse(raw: String): AgentAction {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val action = json.decodeFromString<AgentAction>(cleaned)
        require(action.action in allowedActions) { "Unsupported action" }
        val normalized = action.copy(
            x = action.x?.coerceIn(0f, 1000f),
            y = action.y?.coerceIn(0f, 1000f),
            x2 = action.x2?.coerceIn(0f, 1000f),
            y2 = action.y2?.coerceIn(0f, 1000f),
            seconds = action.seconds?.coerceIn(0.1f, 30f)
        )
        when (normalized.action) {
            "launch" -> require(!normalized.packageName.isNullOrBlank()) { "Launch requires package" }
            "tap" -> require(
                (normalized.x != null && normalized.y != null) || !normalized.label.isNullOrBlank()
            ) { "Tap requires coordinates or label" }
            "type" -> require(!normalized.text.isNullOrEmpty()) { "Type requires text" }
            "swipe" -> require(
                normalized.x != null && normalized.y != null &&
                    normalized.x2 != null && normalized.y2 != null
            ) { "Swipe requires start and end coordinates" }
            "long_press", "double_tap" -> require(
                normalized.x != null && normalized.y != null
            ) { "Gesture requires coordinates" }
        }
        return normalized
    }
}
