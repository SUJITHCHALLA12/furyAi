package com.example.furyai.voice

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.furyai.data.FuryPrefs

/**
 * Restarts wake-word listening after a reboot when the owner left it on.
 * Without this, Fury stayed silent after every restart until the app was
 * opened and armed by hand — one of the ways listening "reset" on its own.
 *
 * Two honest limits: if the owner force-stopped Fury from system settings,
 * Android blocks all starts until the app is opened again (platform rule,
 * no app can override it); and MIUI may block the start until Autostart is
 * enabled for Fury — the Setup tab deep-links straight to that switch.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        if (!FuryPrefs(context).wakeEnabled) return
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) return
        ContextCompat.startForegroundService(
            context,
            Intent(context, WakeWordService::class.java)
                .setAction(WakeWordService.ACTION_START)
        )
    }
}
