package com.example.furyai.agent

import android.content.Context

/** Loads small, owner-maintained UI notes for one exact app package. */
internal object AppSkillNotes {
    private const val MAX_NOTE_CHARS = 4_000
    private val packageNamePattern = Regex("^[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+$")

    fun load(context: Context, packageName: String?): String? {
        val safePackage = packageName
            ?.trim()
            ?.takeIf { it.length <= 255 && packageNamePattern.matches(it) }
            ?: return null

        return runCatching {
            context.assets.open("skills/$safePackage.md").bufferedReader().use { reader ->
                reader.readText().take(MAX_NOTE_CHARS).trim().takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
    }
}
