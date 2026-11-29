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
                for (j in 0 until rawSteps.length()) steps.add(rawSteps.optString(j))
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
        return result
    }

    fun save(context: Context, skills: List<FurySkill>) {
        val array = JSONArray()
        skills.forEach { skill ->
            array.put(
                JSONObject()
                    .put("id", skill.id)
                    .put("goal", skill.goal)
                    .put("steps", JSONArray(skill.steps))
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
