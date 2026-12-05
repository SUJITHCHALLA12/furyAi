package com.example.furyai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** The single store for keys and settings. Services and UI both read it live. */
class FuryPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("furyai_prefs", Context.MODE_PRIVATE)

    // API keys live in an encrypted store. If that store cannot be created on this
    // device, fall back to the plain prefs so key storage never crashes the app.
    private val securePrefs: SharedPreferences? = try {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            "furyai_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        null
    }

    private fun readKey(name: String): String {
        val secure = securePrefs
        if (secure != null) {
            try {
                val stored = secure.getString(name, null)
                if (stored != null) return stored
                // Migrate a key saved by an older build in the plain prefs.
                val legacy = prefs.getString(name, "").orEmpty()
                if (legacy.isNotEmpty()) {
                    secure.edit().putString(name, legacy).apply()
                    prefs.edit().remove(name).apply()
                    return legacy
                }
                return ""
            } catch (e: Exception) {
                // Encrypted store unreadable; fall through to the plain prefs.
            }
        }
        return prefs.getString(name, "").orEmpty()
    }

    private fun writeKey(name: String, value: String) {
        val trimmed = value.trim()
        val secure = securePrefs
        if (secure != null) {
            secure.edit().putString(name, trimmed).apply()
            // Make sure no plaintext copy lingers from an older build.
            if (prefs.contains(name)) prefs.edit().remove(name).apply()
        } else {
            prefs.edit().putString(name, trimmed).apply()
        }
    }

    var geminiKey: String
        get() = readKey("gemini_key")
        set(value) = writeKey("gemini_key", value)

    // Planner provider selection (issue #2). Gemini stays the default; the owner
    // can instead point Fury at any OpenAI-compatible chat-completions endpoint.
    var modelProvider: String
        get() = prefs.getString("model_provider", PROVIDER_GEMINI) ?: PROVIDER_GEMINI
        set(value) = prefs.edit().putString("model_provider", value).apply()

    var geminiModel: String
        get() {
            val saved = prefs.getString("gemini_model", null)?.trim().orEmpty()
            // Upgrade the former app default for existing installs as well as new ones.
            // Explicit custom model selections remain untouched.
            if (saved == LEGACY_DEFAULT_GEMINI_MODEL) {
                prefs.edit().putString("gemini_model", DEFAULT_GEMINI_MODEL).apply()
                return DEFAULT_GEMINI_MODEL
            }
            return saved.ifBlank { DEFAULT_GEMINI_MODEL }
        }
        set(value) = prefs.edit().putString("gemini_model", value.trim()).apply()

    var customEndpoint: String
        get() = prefs.getString("custom_endpoint", "") ?: ""
        set(value) = prefs.edit().putString("custom_endpoint", value.trim()).apply()

    var customModel: String
        get() = prefs.getString("custom_model", "") ?: ""
        set(value) = prefs.edit().putString("custom_model", value.trim()).apply()

    var customKey: String
        get() = readKey("custom_key")
        set(value) = writeKey("custom_key", value)

    var speechRate: Float
        get() = prefs.getFloat("speech_rate", 1.02f)
        set(value) = prefs.edit().putFloat("speech_rate", value).apply()

    // Voice changing (owner's ask, 2026-12-05): which installed TTS voice Fury
    // speaks with, and its pitch. Empty voice name = the engine's default voice.
    var ttsVoiceName: String
        get() = prefs.getString("tts_voice_name", "") ?: ""
        set(value) = prefs.edit().putString("tts_voice_name", value).apply()

    var ttsPitch: Float
        get() = prefs.getFloat("tts_pitch", 1.0f)
        set(value) = prefs.edit().putFloat("tts_pitch", value).apply()

    var followUpGratitudeWindow: Boolean
        get() = prefs.getBoolean("followup_window", true)
        set(value) = prefs.edit().putBoolean("followup_window", value).apply()

    // Automatic provider failover (owner's multi-free-API strategy): when the
    // selected provider stays unavailable — busy (429/503) or out of quota —
    // a model call continues on the other configured provider instead of
    // failing. On unless the owner turns it off in Settings.
    var failoverEnabled: Boolean
        get() = prefs.getBoolean("failover_enabled", true)
        set(value) = prefs.edit().putBoolean("failover_enabled", value).apply()

    // The owner's standing intent: wake listening was left ON. The boot
    // receiver, the task-removed restart and the app's auto-resume all read
    // this, so listening survives a reboot or the app being swiped away
    // instead of silently staying off until Fury is re-armed by hand.
    // Set when the owner arms Fury or wakes it manually; cleared only by an
    // explicit stop (the notification's Stop action or disarming in the app).
    var wakeEnabled: Boolean
        get() = prefs.getBoolean("wake_enabled", false)
        set(value) = prefs.edit().putBoolean("wake_enabled", value).apply()

    companion object {
        const val PROVIDER_GEMINI = "gemini"
        const val PROVIDER_OPENAI = "openai"
        const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"
        private const val LEGACY_DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    }
}
