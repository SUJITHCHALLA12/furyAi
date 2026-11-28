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

    var porcupineKey: String
        get() = readKey("porcupine_key")
        set(value) = writeKey("porcupine_key", value)

    var geminiKey: String
        get() = readKey("gemini_key")
        set(value) = writeKey("gemini_key", value)

    var speechRate: Float
        get() = prefs.getFloat("speech_rate", 1.02f)
        set(value) = prefs.edit().putFloat("speech_rate", value).apply()

    var followUpGratitudeWindow: Boolean
        get() = prefs.getBoolean("followup_window", true)
        set(value) = prefs.edit().putBoolean("followup_window", value).apply()

}
