package com.example.furyai.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

class AutopilotAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AutopilotAccessibilityService? = null
            private set
    }

    private val currentNodes = mutableListOf<AccessibilityNodeInfo>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        releaseNodes()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun releaseNodes() {
        currentNodes.forEach { it.recycle() }
        currentNodes.clear()
    }

    fun dumpScreenState(): String {
        releaseNodes()
        val root = rootInActiveWindow ?: return "NO_ACTIVE_WINDOW"
        val sb = StringBuilder()
        sb.appendLine("Current Package: ${root.packageName ?: "unknown"}")

        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null || !node.isVisibleToUser) return

            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val isInteractive = node.isClickable || node.isEditable || node.isScrollable

            if (isInteractive || text.isNotEmpty() || desc.isNotEmpty()) {
                val idx = currentNodes.size
                currentNodes.add(node)
                val rect = Rect().also { node.getBoundsInScreen(it) }
                val role = node.className?.toString()?.substringAfterLast('.') ?: "View"
                val flags = buildList {
                    if (node.isClickable) add("click")
                    if (node.isEditable) add("edit")
                    if (node.isScrollable) add("scroll")
                    if (node.isFocused) add("focused")
                }.joinToString(",")

                sb.appendLine(
                    "[$idx] $role [$flags] text=\"$text\" desc=\"$desc\" " +
                        "center=(${rect.centerX()},${rect.centerY()})"
                )
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i))
            }
        }

        traverse(root)
        return sb.toString()
    }

    fun labelOf(index: Int): String {
        val node = currentNodes.getOrNull(index) ?: return ""
        return (node.text?.toString() ?: node.contentDescription?.toString()).orEmpty().trim()
    }

    fun clickElement(index: Int): Boolean {
        val node = currentNodes.getOrNull(index) ?: return false
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) {
            target = target.parent
        }
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect().also { node.getBoundsInScreen(it) }
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun typeIntoElement(index: Int, text: String): Boolean {
        val node = currentNodes.getOrNull(index) ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("furyAi", text))
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            null,
            null
        )
    }

    fun scroll(direction: String): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val h = dm.heightPixels.toFloat()
        val path = Path().apply {
            when (direction.lowercase()) {
                "down" -> { moveTo(cx, h * 0.75f); lineTo(cx, h * 0.25f) }
                "up" -> { moveTo(cx, h * 0.25f); lineTo(cx, h * 0.75f) }
                "left" -> { moveTo(dm.widthPixels * 0.8f, h * 0.5f); lineTo(dm.widthPixels * 0.2f, h * 0.5f) }
                else -> { moveTo(dm.widthPixels * 0.2f, h * 0.5f); lineTo(dm.widthPixels * 0.8f, h * 0.5f) }
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 300L)
        return dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            null,
            null
        )
    }

    fun launchApp(appNameOrPackage: String): Boolean {
        val pm = packageManager
        pm.getLaunchIntentForPackage(appNameOrPackage)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return true
        }
        val apps = pm.getInstalledApplications(0)
        val match = apps.firstOrNull {
            pm.getApplicationLabel(it).toString().equals(appNameOrPackage, ignoreCase = true)
        } ?: apps.firstOrNull {
            pm.getApplicationLabel(it).toString().contains(appNameOrPackage, ignoreCase = true)
        } ?: return false

        val intent = pm.getLaunchIntentForPackage(match.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    suspend fun captureScreenshotBase64(): String? = suspendCancellableCoroutine { cont ->
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val hwBuffer = screenshot.hardwareBuffer
                    val hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, screenshot.colorSpace)
                    hwBuffer.close()
                    if (hwBitmap == null) {
                        if (cont.isActive) cont.resume(null)
                        return
                    }
                    val softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    hwBitmap.recycle()

                    val scaled = Bitmap.createScaledBitmap(
                        softBitmap,
                        softBitmap.width / 2,
                        softBitmap.height / 2,
                        true
                    )
                    softBitmap.recycle()

                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                    scaled.recycle()
                    if (cont.isActive) {
                        cont.resume(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
                    }
                }

                override fun onFailure(errorCode: Int) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        )
    }
}
