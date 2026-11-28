package com.example.furyai.accessibility

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Base64
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** API 29 screen capture path. Projection permission must be granted by the owner each run. */
object ScreenCapture {
    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var displayWidth: Int = 0
        private set

    @Volatile
    var displayHeight: Int = 0
        private set

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private val lock = Any()

    fun start(service: Service, resultCode: Int, data: Intent) {
        stop()
        val manager = service.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val activeProjection = manager.getMediaProjection(resultCode, data) ?: return
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (service.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        displayWidth = width
        displayHeight = height
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)

        activeProjection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = stop()
        }, null)

        val display = activeProjection.createVirtualDisplay(
            "FuryScreenCapture",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            null
        )
        synchronized(lock) {
            projection = activeProjection
            reader = imageReader
            virtualDisplay = display
            isRunning = display != null
        }
    }

    fun captureJpegBase64(): String? = synchronized(lock) {
        val image = runCatching { reader?.acquireLatestImage() }.getOrNull() ?: return null
        try {
            val plane = image.planes.firstOrNull() ?: return null
            val width = image.width
            val height = image.height
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * width
            val paddedWidth = width + rowPadding / pixelStride
            val source = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            source.copyPixelsFromBuffer(plane.buffer as ByteBuffer)
            val frame = Bitmap.createBitmap(source, 0, 0, width, height)
            source.recycle()
            if (isBlank(frame)) {
                frame.recycle()
                return null
            }
            val output = ByteArrayOutputStream()
            frame.compress(Bitmap.CompressFormat.JPEG, 75, output)
            frame.recycle()
            Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        } finally {
            image.close()
        }
    }

    @Suppress("DEPRECATION")
    fun updateDisplaySize(context: Context) {
        val metrics = DisplayMetrics()
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .defaultDisplay.getRealMetrics(metrics)
        displayWidth = metrics.widthPixels.coerceAtLeast(1)
        displayHeight = metrics.heightPixels.coerceAtLeast(1)
    }

    private fun isBlank(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 32).coerceAtLeast(1)
        val stepY = (bitmap.height / 32).coerceAtLeast(1)
        for (y in 0 until bitmap.height step stepY) {
            for (x in 0 until bitmap.width step stepX) {
                if ((bitmap.getPixel(x, y) and 0x00FFFFFF) > 0x00070707) return false
            }
        }
        return true
    }

    fun stop() {
        synchronized(lock) {
            runCatching { virtualDisplay?.release() }
            runCatching { reader?.close() }
            val activeProjection = projection
            projection = null
            virtualDisplay = null
            reader = null
            isRunning = false
            runCatching { activeProjection?.stop() }
        }
    }
}

class CaptureService : Service() {
    companion object {
        const val ACTION_START = "com.example.furyai.capture.START"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val CHANNEL_ID = "fury_screen_capture"
        private const val NOTIFICATION_ID = 1002
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Fury screen access")
            .setContentText("Screen capture is active for your task")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (intent?.action == ACTION_START) {
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
            val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
            } else {
                intent.getParcelableExtra(EXTRA_RESULT_DATA)
            }
            if (resultData != null && resultCode == android.app.Activity.RESULT_OK) {
                val started = runCatching { ScreenCapture.start(this, resultCode, resultData) }
                    .isSuccess && ScreenCapture.isRunning
                if (!started) stopSelf(startId)
            } else {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Fury screen capture",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        ScreenCapture.stop()
        super.onDestroy()
    }
}
