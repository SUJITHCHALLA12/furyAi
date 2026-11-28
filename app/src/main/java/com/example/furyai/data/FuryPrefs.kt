package com.example.furyai.data

import android.content.Context

/** The single store for keys and settings. Services and UI both read it live. */
class FuryPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("furyai_prefs", Context.MODE_PRIVATE)

    var porcupineKey: String
        get() = prefs.getString("porcupine_key", "").orEmpty()
        set(value) = prefs.edit().putString("porcupine_key", value.trim()).apply()

    var geminiKey: String
        get() = prefs.getString("gemini_key", "").orEmpty()
        set(value) = prefs.edit().putString("gemini_key", value.trim()).apply()

    var speechRate: Float
        get() = prefs.getFloat("speech_rate", 1.02f)
        set(value) = prefs.edit().putFloat("speech_rate", value).apply()

    var followUpGratitudeWindow: Boolean
        get() = prefs.getBoolean("followup_window", true)
        set(value) = prefs.edit().putBoolean("followup_window", value).apply()

    var requireSafetyConfirm: Boolean
        get() = prefs.getBoolean("safety_confirm", true)
        set(value) = prefs.edit().putBoolean("safety_confirm", value).apply()
}
