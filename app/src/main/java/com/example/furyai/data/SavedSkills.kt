package com.example.furyai.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A saved reusable skill (issue #19): a run the owner reviewed and chose to
 * keep. Reuse re-runs the goal through the live planner, so the current screen
 * is re-read and every step passes the normal safety gates again — the stored
 * steps are an inspectable record of what the original run did, not a script
 * that gets replayed blindly.
 */
data class FurySkill(
    val id: String = UUID.randomUUID().toString(),
    val goal: String,
    val steps: List<String>,
    val createdAt: Long = System.currentTimeMillis()
)

/** Persists saved skills in the app's private preferences. */
object SavedSkillStore {
    private const val PREFS_NAME = "furyai_prefs"
    private const val KEY = "saved_skills_json"
    private val sensitiveTerms = Regex(
        """\b(password|passcode|pin|otp|one[ -]?time(?: password)?|verification code|captcha|cvv|card number|security code|api key|access token|secret)\b""",
        RegexOption.IGNORE_CASE
    )
    private val numberLikeSecret = Regex("""(?<!\d)(?:\d[ -]?){4,19}(?!\d)""")
    private val allowedActions = setOf(
        "launch", "tap", "type", "swipe", "back", "home", "long_press",
        "double_tap", "wait", "takeover", "finish"
    )
    private val packageNamePattern = Regex("""[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+""")

    /** Be conservative: likely credentials or one-time codes cannot be saved as a goal. */
    fun isGoalSafe(goal: String): Boolean =
        goal.trim().length in 1..1000 &&
            sensitiveTerms.find(goal) == null &&
            numberLikeSecret.find(goal) == null

    private fun safeTraceStep(value: String): String? {
        val action = value.substringBefore(" · ").trim()
        if (action !in allowedActions) return null
        if (action != "launch") return action
        val packageName = value.substringAfter(" · ", "").trim()
        return if (packageNamePattern.matches(packageName)) "$action · $packageName" else action
    }

    fun load(context: Context): List<FurySkill> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        val result = mutableListOf<FurySkill>()
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val steps = mutableListOf<String>()
                val rawSteps = item.optJSONArray("steps") ?: JSONArray()
                for (j in 0 until rawSteps.length()) {
                    safeTraceStep(rawSteps.optString(j))?.let(steps::add)
                }
                result.add(
                    FurySkill(
                        id = item.optString("id"),
                        goal = item.optString("goal"),
                        steps = steps,
                        createdAt = item.optLong("createdAt", 0L)
                    )
                )
            }
        }
        val safeSkills = result
            .filter { isGoalSafe(it.goal) }
            .map { skill -> skill.copy(steps = skill.steps.mapNotNull(::safeTraceStep)) }
        if (safeSkills != result) save(context, safeSkills)
        return safeSkills
    }

    fun save(context: Context, skills: List<FurySkill>) {
        val array = JSONArray()
        skills.filter { isGoalSafe(it.goal) }.forEach { skill ->
            array.put(
                JSONObject()
                    .put("id", skill.id)
                    .put("goal", skill.goal)
                    .put("steps", JSONArray(skill.steps.mapNotNull(::safeTraceStep)))
                    .put("createdAt", skill.createdAt)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }
}
