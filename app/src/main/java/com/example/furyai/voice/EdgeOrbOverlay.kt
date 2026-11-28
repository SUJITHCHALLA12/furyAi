package com.example.furyai.voice

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * A small round handle pinned to the right edge of the screen while Fury is armed.
 * Tapping it is the same as pressing Wake Fury: it asks the service for a manual wake.
 * Needs the "display over other apps" permission; without it the orb simply never shows.
 */
class EdgeOrbOverlay(context: Context, private val onTap: () -> Unit) {

    private val app = context.applicationContext
    private val windowManager = app.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var view: TextView? = null

    private val idleColour = 0xFFFF6D00.toInt()
    private val listeningColour = 0xFFC62828.toInt()

    fun show() {
        main.post {
            if (view != null) return@post
            if (!Settings.canDrawOverlays(app)) return@post
            val size = (52 * app.resources.displayMetrics.density).toInt()
            val orb = TextView(app).apply {
                text = "F"
                setTextColor(Color.WHITE)
                textSize = 20f
                gravity = Gravity.CENTER
                setTypeface(typeface, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(idleColour)
                }
                setOnClickListener { onTap() }
            }
            val params = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                x = 0
            }
            try {
                windowManager?.addView(orb, params)
                view = orb
            } catch (e: Exception) {
                // Overlay permission revoked between the check and the add.
            }
        }
    }

    /** Red while Fury is capturing a spoken command, orange when idle. */
    fun setListening(on: Boolean) {
        main.post {
            (view?.background as? GradientDrawable)
                ?.setColor(if (on) listeningColour else idleColour)
        }
    }

    fun hide() {
        main.post {
            val orb = view ?: return@post
            view = null
            try {
                windowManager?.removeView(orb)
            } catch (e: IllegalArgumentException) {
                // Already removed.
            }
        }
    }
}
