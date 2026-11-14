package com.example.furyai.agent

object FuryPersona {

    const val WAKE_REPLY = "I'm ready, boss"
    const val GRATITUDE_REPLY = "Anytime for you, sir"

    private val gratitudePhrases = listOf(
        "thank you",
        "thanks",
        "thanx",
        "thx",
        "appreciate it",
        "appreciate that",
        "much appreciated",
        "much obliged",
        "good job",
        "great job",
        "well done",
        "nice job",
        "awesome job",
        "you're the best",
        "you are the best",
        "cheers"
    )

    private val commandVerbs = listOf(
        "open ", "launch ", "send ", "call ", "text ", "message ",
        "scroll ", "click ", "tap ", "type ", "search ", "play ",
        "go ", "back", "home", "close ", "delete ", "buy ", "order "
    )

    fun isPureGratitude(utterance: String): Boolean {
        val normalized = utterance.lowercase()
            .replace("fury", "")
            .replace("boss", "")
            .replace(Regex("[^a-z0-9'\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (normalized.isEmpty()) return false

        val hasGratitude = gratitudePhrases.any { phrase ->
            normalized == phrase ||
                normalized.startsWith("$phrase ") ||
                normalized.endsWith(" $phrase") ||
                normalized.contains(" $phrase ")
        }

        val hasFollowUpCommand = commandVerbs.any { verb -> normalized.contains(verb) }
        return hasGratitude && !hasFollowUpCommand
    }

    fun startsWithGratitude(utterance: String): Boolean {
        val lower = utterance.lowercase().trim()
        return gratitudePhrases.any { lower.startsWith(it) }
    }
}
