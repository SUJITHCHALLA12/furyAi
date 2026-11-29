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
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.furyai.data.FuryPhase
import com.example.furyai.data.FuryStateHolder
import com.example.furyai.data.FuryUiState

/**
 * The run control capsule (issue #3): a small overlay shown while a task is
 * running, so the owner can steer Fury without opening the app. It mirrors the
 * Fury Core controls — live status, Allow/Deny while a confirmation is pending,
 * Take control, and Stop — and drives the exact same state-holder calls, so the
 * gates and the confirmation race behave identically to the in-app card.
 *
 * Needs the "display over other apps" permission; without it the capsule simply
 * never shows and the in-app controls remain the fallback.
 */
class RunCapsuleOverlay(
    context: Context,
    private val onStop: () -> Unit
) {

    private val app = context.applicationContext
    private val windowManager = app.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    private var root: LinearLayout? = null
    private var statusText: TextView? = null
    private var confirmRow: LinearLayout? = null

    private fun dp(value: Int): Int = (value * app.resources.displayMetrics.density).toInt()

    private fun makeButton(label: String, colour: Int, onClick: () -> Unit): Button =
        Button(app).apply {
            text = label
            setTextColor(colour)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(0xFF37474F.toInt())
            }
            setOnClickListener { onClick() }
        }

    private fun buildView(): LinearLayout {
        val layout = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(0xE6212121.toInt())
                setStroke(dp(1), 0xFFFFB300.toInt())
            }
        }
        statusText = TextView(app).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 2
        }
        layout.addView(statusText)

        confirmRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            addView(makeButton("Allow", 0xFF69F0AE.toInt()) {
                FuryStateHolder.answerConfirmation(true)
            })
            addView(makeButton("Deny", 0xFFFF8A80.toInt()) {
                FuryStateHolder.answerConfirmation(false)
            })
        }
        layout.addView(confirmRow)

        val controlRow = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(makeButton("Take control", 0xFFFFD54F.toInt()) {
                FuryStateHolder.requestTakeControl()
            })
            addView(makeButton("Stop", 0xFFFF8A80.toInt()) {
                // Resolve approval safely, then cancel the listener/task and any in-flight call.
                FuryStateHolder.answerConfirmation(false)
                onStop()
            })
        }
        layout.addView(controlRow)
        return layout
    }

    /** Renders the latest state; shows or hides the capsule as the phase demands. */
    fun update(state: FuryUiState) {
        main.post {
            val running = state.isArmed && (
                state.phase == FuryPhase.EXECUTING ||
                    state.phase == FuryPhase.CONFIRMING ||
                    state.phase == FuryPhase.SPEAKING
                )
            if (!running) {
                hideNow()
                return@post
            }
            if (root == null) showNow()
            val capsule = root ?: return@post
            statusText?.text = buildString {
                append("Fury • ").append(state.phase.label)
                if (state.currentGoal.isNotBlank()) {
                    append("\n").append(state.currentGoal.take(60))
                }
            }
            confirmRow?.visibility =
                if (state.pendingConfirmation != null) View.VISIBLE else View.GONE
            capsule.requestLayout()
        }
    }

    private fun showNow() {
        if (root != null) return
        if (!Settings.canDrawOverlays(app)) return
        val view = buildView()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(96)
        }
        try {
            windowManager?.addView(view, params)
            root = view
        } catch (e: Exception) {
            // Overlay permission revoked between the check and the add.
        }
    }

    private fun hideNow() {
        val view = root ?: return
        root = null
        statusText = null
        confirmRow = null
        try {
            windowManager?.removeView(view)
        } catch (e: IllegalArgumentException) {
            // Already removed.
        }
    }

    fun hide() {
        main.post { hideNow() }
    }
}
