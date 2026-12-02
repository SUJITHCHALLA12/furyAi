package com.example.furyai.agent

/**
 * Deterministic quick commands: whole-utterance, single-step tasks that can be
 * executed locally without a planner call ("open WhatsApp", "go back",
 * "wait 5 seconds"). Anything longer, chained or ambiguous returns null and
 * the planner handles the task as usual.
 *
 * A match here never bypasses [AgentGates]: the engine resolves a launch
 * label to its installed package and runs the same gate check before acting,
 * so a blocked or browser app named by its label is still stopped.
 */
internal object QuickCommands {

    private val fillerPrefix =
        Regex("^(hey\\s+fury|ok\\s+fury|fury|please)[,\\s]+", RegexOption.IGNORE_CASE)
    private val waitPattern =
        Regex("^wait\\s+(?:for\\s+)?(\\d{1,3})\\s*(s|sec|secs|second|seconds)?$")
    private val launchPattern = Regex("^(?:open|launch|start|run)\\s+(.+)$")

    fun parse(utterance: String): AgentAction? {
        var text = utterance.trim().lowercase()
            .replace(Regex("[.!?]+$"), "")
            .trim()
        // Strip a leading address/filler, possibly repeated ("hey fury, please open ...").
        repeat(2) { text = text.replace(fillerPrefix, "").trim() }
        text = text.removeSuffix(" please").trim()
        if (text.isEmpty()) return null

        when (text) {
            "back", "go back" -> return AgentAction(action = "back")
            "home", "go home", "go to home", "go to home screen", "home screen" ->
                return AgentAction(action = "home")
            "wait" -> return AgentAction(action = "wait", seconds = 2f)
        }

        waitPattern.matchEntire(text)?.let { match ->
            val seconds = match.groupValues[1].toFloatOrNull() ?: return null
            return AgentAction(action = "wait", seconds = seconds)
        }

        launchPattern.matchEntire(text)?.let { match ->
            val name = match.groupValues[1].trim()
            // Chained or qualified requests ("open X and send ...") belong to the planner.
            if (name.isEmpty() || name.contains(" and ") || name.contains(" then ") ||
                name.contains(",") || name.split(Regex("\\s+")).size > 3
            ) {
                return null
            }
            return AgentAction(action = "launch", packageName = name)
        }

        return null
    }
}
