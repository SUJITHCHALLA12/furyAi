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
import android.os.Build
import android.annotation.TargetApi
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    @Suppress("DEPRECATION")
    fun dumpScreenState(): String {
        releaseNodes()
        val root = rootInActiveWindow ?: return "NO_ACTIVE_WINDOW"
        val sb = StringBuilder()
        sb.appendLine("Current Package: ${root.packageName ?: "unknown"}")

        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null) return
            try {
                if (!node.isVisibleToUser) return

                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val isInteractive = node.isClickable || node.isEditable || node.isScrollable

                if (isInteractive || text.isNotEmpty() || desc.isNotEmpty()) {
                    val idx = currentNodes.size
                    currentNodes.add(AccessibilityNodeInfo.obtain(node))
                    val rect = Rect().also { node.getBoundsInScreen(it) }
                    val role = node.className?.toString()?.substringAfterLast('.') ?: "View"
                    val flags = buildList {
                        if (node.isClickable) add("click")
                        if (node.isEditable) add("edit")
                        if (node.isScrollable) add("scroll")
                        if (node.isFocused) add("focused")
                        if (node.isPassword) add("password")
                    }.joinToString(",")

                    sb.appendLine(
                        "[$idx] $role [$flags] text=\"$text\" desc=\"$desc\" " +
                            "center=(${rect.centerX()},${rect.centerY()})"
                    )
                }

                for (i in 0 until node.childCount) {
                    traverse(node.getChild(i))
                }
            } finally {
                node.recycle()
            }
        }

        traverse(root)
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    fun hasFocusedPasswordField(): Boolean {
        val root = rootInActiveWindow ?: return false
        fun containsFocusedPassword(node: AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            if (node.isFocused && node.isPassword) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                try {
                    if (containsFocusedPassword(child)) return true
                } finally {
                    child.recycle()
                }
            }
            return false
        }
        return try {
            containsFocusedPassword(root)
        } finally {
            root.recycle()
        }
    }

    @Suppress("DEPRECATION")
    fun activeAppPackage(): String? {
        val activeWindows = windows ?: return null
        try {
            val appWindow = activeWindows.firstOrNull {
                it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive
            } ?: return null
            val root = appWindow.root ?: return null
            return try {
                root.packageName?.toString()?.takeIf { it.isNotBlank() }
            } finally {
                root.recycle()
            }
        } finally {
            activeWindows.forEach { it.recycle() }
        }
    }

    fun labelOf(index: Int): String {
        val node = currentNodes.getOrNull(index) ?: return ""
        return (node.text?.toString() ?: node.contentDescription?.toString()).orEmpty().trim()
    }

    @Suppress("DEPRECATION")
    fun clickElement(index: Int): Boolean {
        val node = currentNodes.getOrNull(index) ?: return false
        var target: AccessibilityNodeInfo? = AccessibilityNodeInfo.obtain(node)
        while (target != null && !target.isClickable) {
            val parent = target.parent
            target.recycle()
            target = parent
        }
        if (target != null) {
            try {
                if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            } finally {
                target.recycle()
            }
        }
        val rect = Rect().also { node.getBoundsInScreen(it) }
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun clickLabel(label: String): Boolean {
        val index = currentNodes.indexOfFirst { node ->
            val nodeLabel = (node.text ?: node.contentDescription)?.toString().orEmpty()
            nodeLabel.equals(label, ignoreCase = true)
        }
        return index >= 0 && clickElement(index)
    }

    fun typeIntoElement(index: Int, text: String): Boolean {
        val node = currentNodes.getOrNull(index) ?: return false
        // Password entry is never automated, even if the model selected this node.
        if (node.isPassword) return false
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

    fun typeText(text: String, label: String?): Boolean {
        val index = currentNodes.indexOfFirst { node ->
            if (!node.isEditable) return@indexOfFirst false
            if (label.isNullOrBlank()) node.isFocused
            else {
                val nodeLabel = (node.text ?: node.contentDescription)?.toString().orEmpty()
                nodeLabel.contains(label, ignoreCase = true)
            }
        }
        return index >= 0 && typeIntoElement(index, text)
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

    fun tapRelativeCoordinates(x: Float, y: Float): Boolean {
        val (pixelX, pixelY) = toDisplayPixels(x, y)
        return tapCoordinates(pixelX, pixelY)
    }

    fun swipeRelativeCoordinates(x: Float, y: Float, x2: Float, y2: Float, seconds: Float): Boolean {
        val (pixelX, pixelY) = toDisplayPixels(x, y)
        val (pixelX2, pixelY2) = toDisplayPixels(x2, y2)
        val path = Path().apply {
            moveTo(pixelX, pixelY)
            lineTo(pixelX2, pixelY2)
        }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            (seconds.coerceIn(0.1f, 10f) * 1000).toLong()
        )
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun longPressRelativeCoordinates(x: Float, y: Float, seconds: Float): Boolean {
        val (pixelX, pixelY) = toDisplayPixels(x, y)
        val path = Path().apply { moveTo(pixelX, pixelY) }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            (seconds.coerceIn(0.5f, 10f) * 1000).toLong()
        )
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun doubleTapRelativeCoordinates(x: Float, y: Float): Boolean {
        val (pixelX, pixelY) = toDisplayPixels(x, y)
        val path = Path().apply { moveTo(pixelX, pixelY) }
        val builder = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .addStroke(GestureDescription.StrokeDescription(path, 120L, 60L))
        return dispatchGesture(builder.build(), null, null)
    }

    private fun toDisplayPixels(x: Float, y: Float): Pair<Float, Float> {
        if (ScreenCapture.displayWidth <= 0 || ScreenCapture.displayHeight <= 0) {
            ScreenCapture.updateDisplaySize(this)
        }
        val maxX = (ScreenCapture.displayWidth - 1).coerceAtLeast(0)
        val maxY = (ScreenCapture.displayHeight - 1).coerceAtLeast(0)
        val pixelX = maxX * x.coerceIn(0f, 1000f) / 1000f
        val pixelY = maxY * y.coerceIn(0f, 1000f) / 1000f
        return pixelX to pixelY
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

    suspend fun captureScreenshotBase64(): String? {
        // Android 10 uses the explicitly granted MediaProjection path.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return withContext(Dispatchers.IO) { ScreenCapture.captureJpegBase64() }
        }
        return captureScreenshotApi30()
    }

    @TargetApi(Build.VERSION_CODES.R)
    private suspend fun captureScreenshotApi30(): String? =
        suspendCancellableCoroutine { cont ->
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
