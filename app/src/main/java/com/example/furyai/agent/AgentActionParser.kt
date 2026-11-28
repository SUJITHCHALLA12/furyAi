package com.example.furyai.agent

import kotlinx.serialization.json.Json

/** Parses one model action and rejects action names the executor does not implement. */
internal object AgentActionParser {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val allowedActions = setOf(
        "open_app", "click", "type", "tap_xy", "scroll", "back", "home",
        "wait", "confirm", "takeover", "done", "fail"
    )

    fun parse(raw: String): AgentAction {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val action = json.decodeFromString<AgentAction>(cleaned)
        require(action.action in allowedActions) { "Unsupported action" }
        return action.copy(
            x = action.x?.coerceIn(0f, 1000f),
            y = action.y?.coerceIn(0f, 1000f)
        )
    }
}
