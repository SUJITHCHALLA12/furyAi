package com.example.furyai.agent

/**
 * Fury's voice and the rules that decide how it talks and how it reads answers.
 * Every spoken line passes through [withAddress], so Fury always says "sir" or
 * "boss" — alternating between the two so the same word does not repeat on
 * every line (the owner's ask, 2026-12-05).
 */
object FuryPersona {

    const val WAKE_REPLY = "I'm ready, boss"
    const val GRATITUDE_REPLY = "Anytime for you, sir"
    const val DONE_REPLY = "All done, boss."

    private val gratitudePhrases = listOf(
        "thank you", "thanks", "thanx", "thx", "appreciate it", "appreciate that",
        "much appreciated", "much obliged", "good job", "great job", "well done",
        "nice job", "awesome job", "you're the best", "you are the best", "cheers"
    )

    // Whole words only. A word like "thanksgiving" or "homework" must not trip these.
    private val commandWords = setOf(
        "open", "launch", "send", "call", "text", "message", "scroll", "click", "tap",
        "type", "search", "play", "go", "back", "home", "close", "delete", "buy", "order",
        "find", "show", "set", "turn", "add", "remind", "book", "navigate", "pay",
        "reply", "write", "post", "start", "stop"
    )

    private val affirmativeWords = setOf(
        "yes", "yeah", "yep", "yup", "sure", "confirm", "confirmed", "ok", "okay", "proceed", "approve"
    )

    private val negativeWords = setOf(
        "no", "nope", "not", "dont", "don't", "cancel", "stop", "wait", "never", "negative", "abort"
    )

    private val riskyTarget = Regex(
        "\\b(send|call|pay|buy|purchase|order|checkout|place order|delete|remove|submit|" +
            "confirm|transfer|book|sign|post|publish)\\b",
        RegexOption.IGNORE_CASE
    )

    private val addressWord = Regex("\\b(sir|boss)\\b", RegexOption.IGNORE_CASE)

    private fun tokens(s: String): List<String> = s.lowercase()
        .replace(Regex("[^a-z0-9'\\s]"), " ")
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }

    private fun joined(words: List<String>) = " " + words.joinToString(" ") + " "

    /** True when the utterance is only thanks, with no task attached. */
    fun isPureGratitude(utterance: String): Boolean {
        val words = tokens(utterance).filterNot { it == "fury" || it == "boss" || it == "sir" }
        if (words.isEmpty() || words.size > 12) return false
        val hasGratitude = gratitudePhrases.any { joined(words).contains(" $it ") }
        val hasCommand = words.any { it in commandWords }
        return hasGratitude && !hasCommand
    }

    /** True for known one-step commands or utterances containing a task command word. */
    fun isTaskUtterance(utterance: String): Boolean =
        QuickCommands.parse(utterance) != null || tokens(utterance).any { it in commandWords }

    /** True when the utterance opens with thanks, even if a task follows. */
    fun startsWithGratitude(utterance: String): Boolean {
        val padded = joined(tokens(utterance))
        return gratitudePhrases.any { padded.startsWith(" $it ") }
    }

    /**
     * Reads a yes/no answer. Any negative word wins, so "no, don't go ahead" is a refusal.
     * Silence or no answer counts as a refusal.
     */
    fun isAffirmative(answer: String?): Boolean {
        if (answer.isNullOrBlank()) return false
        val words = tokens(answer)
        if (words.any { it in negativeWords }) return false
        val padded = joined(words)
        return words.any { it in affirmativeWords } ||
            padded.contains(" go ahead ") || padded.contains(" do it ")
    }

    /** True when tapping this label would send, pay, delete or otherwise commit something. */
    fun isRiskyTarget(label: String): Boolean = riskyTarget.containsMatchIn(label)

    // Alternates the appended address between "boss" and "sir", line by line.
    private val addressFlip = java.util.concurrent.atomic.AtomicInteger(0)

    private fun nextAddress(): String =
        if (addressFlip.getAndIncrement() % 2 == 0) "boss" else "sir"

    /** Makes sure a spoken line ends with a form of address. */
    fun withAddress(text: String): String {
        if (text.isBlank()) return "Boss."
        if (addressWord.containsMatchIn(text)) return text
        val trimmed = text.trimEnd()
        val punct = trimmed.takeLastWhile { it in ".!?" }
        val body = trimmed.dropLast(punct.length).trimEnd().trimEnd(',')
        return "$body, ${nextAddress()}$punct"
    }
}
