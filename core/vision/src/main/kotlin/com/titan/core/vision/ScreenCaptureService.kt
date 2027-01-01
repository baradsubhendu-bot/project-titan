package com.titan.core.vision

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

data class ScreenCaptureState(
    val isActive: Boolean = false,
    val lastCaptureAtMs: Long = 0L,
    val lastWidth: Int = 0,
    val lastHeight: Int = 0,
    val lastSizeKb: Int = 0,
    val skippedDuplicates: Int = 0,
    val throttledCount: Int = 0,
    val totalCaptures: Int = 0,
    val statusMessage: String = "Screen capture is OFF. Grant consent to capture on demand.",
    val lastJpegBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScreenCaptureState) return false
        return isActive == other.isActive &&
            lastCaptureAtMs == other.lastCaptureAtMs &&
            lastWidth == other.lastWidth &&
            lastHeight == other.lastHeight &&
            lastSizeKb == other.lastSizeKb &&
            skippedDuplicates == other.skippedDuplicates &&
            throttledCount == other.throttledCount &&
            totalCaptures == other.totalCaptures &&
            statusMessage == other.statusMessage &&
            (lastJpegBytes?.contentEquals(other.lastJpegBytes) ?: (other.lastJpegBytes == null))
    }

    override fun hashCode(): Int {
        var result = isActive.hashCode()
        result = 31 * result + lastCaptureAtMs.hashCode()
        result = 31 * result + lastWidth
        result = 31 * result + lastHeight
        result = 31 * result + lastSizeKb
        result = 31 * result + skippedDuplicates
        result = 31 * result + throttledCount
        result = 31 * result + totalCaptures
        result = 31 * result + statusMessage.hashCode()
        result = 31 * result + (lastJpegBytes?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * User-authorized MediaProjection screen capture foreground service (Android 10 / API 29+).
 *
 * Security & battery guarantees:
 * - Starts ONLY after explicit user MediaProjection consent dialog.
 * - Shows a persistent visible notification with a one-tap Stop action.
 * - Captures on demand only (no silent continuous recording).
 * - Scales down, compresses to JPEG, skips duplicate frames (dHash), throttles rapid captures,
 *   and recycles every Bitmap/Image immediately to protect 4 GB RAM devices.
 */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var lastFrameHash: Long? = null
    private var screenWidth: Int = 720
    private var screenHeight: Int = 1280
    private var screenDpi: Int = 320
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureSession("Screen capture stopped by user.")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_DATA_INTENT)
                }
                if (resultCode != Activity.RESULT_OK || data == null) {
                    _state.value = _state.value.copy(
                        isActive = false,
                        statusMessage = "Screen capture permission was not granted.",
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundWithProjectionType()
                initProjection(resultCode, data)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithProjectionType() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initProjection(resultCode: Int, data: Intent) {
        releaseMedia()
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = mgr.getMediaProjection(resultCode, data)
        if (proj == null) {
            _state.value = _state.value.copy(
                isActive = false,
                statusMessage = "Android could not start MediaProjection.",
            )
            stopSelf()
            return
        }
        projection = proj
        val cb = object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post {
                    stopCaptureSession("Screen capture ended by Android.")
                    stopSelf()
                }
            }
        }
        projectionCallback = cb
        proj.registerCallback(cb, mainHandler)

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        screenWidth = dm.widthPixels.coerceAtLeast(320)
        screenHeight = dm.heightPixels.coerceAtLeast(480)
        screenDpi = dm.densityDpi.coerceAtLeast(160)

        // Create a compact virtual display & ImageReader sized for low RAM
        val captureSize = ScreenCaptureOptimizer.computeScaledSize(screenWidth, screenHeight, 960)
        val reader = ImageReader.newInstance(captureSize.width, captureSize.height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        virtualDisplay = proj.createVirtualDisplay(
            "TitanScreenCapture",
            captureSize.width,
            captureSize.height,
            screenDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler,
        )

        lastFrameHash = null
        _state.value = ScreenCaptureState(
            isActive = true,
            statusMessage = "Authorized & ready. Tap Capture Frame to analyze the current screen.",
        )
    }

    /**
     * Captures the latest frame on demand with throttling, duplicate detection,
     * adaptive scaling, JPEG compression, and immediate bitmap cleanup.
     */
    fun captureFrame(
        maxDimensionPx: Int = 896,
        jpegQuality: Int = 74,
        minIntervalMs: Long = 1000L,
        allowDuplicate: Boolean = true,
    ): ByteArray? {
        val reader = imageReader ?: run {
            _state.value = _state.value.copy(statusMessage = "Screen capture is not active.")
            return null
        }
        val now = System.currentTimeMillis()
        val prev = _state.value
        if (ScreenCaptureOptimizer.shouldThrottle(prev.lastCaptureAtMs, now, minIntervalMs)) {
            _state.value = prev.copy(
                throttledCount = prev.throttledCount + 1,
                statusMessage = "Capture throttled to save battery/RAM. Try again in a moment.",
            )
            return prev.lastJpegBytes
        }

        var image: Image? = null
        var fullBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        return try {
            image = reader.acquireLatestImage()
            if (image == null) {
                _state.value = prev.copy(statusMessage = "Waiting for a fresh screen frame… try tapping Capture again.")
                return prev.lastJpegBytes
            }
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + (rowPadding / pixelStride)
            fullBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            fullBitmap.copyPixelsFromBuffer(buffer)

            val cropped = if (paddedWidth != image.width) {
                Bitmap.createBitmap(fullBitmap, 0, 0, image.width, image.height).also {
                    fullBitmap?.recycle()
                    fullBitmap = null
                }
            } else {
                fullBitmap!!.also { fullBitmap = null }
            }

            // Compute compact 9x8 luma grid dHash for duplicate-frame detection
            val hash = computeBitmapDHash(cropped)
            if (!allowDuplicate && ScreenCaptureOptimizer.isDuplicateFrame(lastFrameHash, hash)) {
                cropped.recycle()
                _state.value = prev.copy(
                    skippedDuplicates = prev.skippedDuplicates + 1,
                    statusMessage = "Unchanged screen detected — skipped duplicate frame.",
                )
                return prev.lastJpegBytes
            }
            lastFrameHash = hash

            val target = ScreenCaptureOptimizer.computeScaledSize(cropped.width, cropped.height, maxDimensionPx)
            scaledBitmap = if (target.width != cropped.width || target.height != cropped.height) {
                Bitmap.createScaledBitmap(cropped, target.width, target.height, true).also {
                    cropped.recycle()
                }
            } else {
                cropped
            }

            val out = ByteArrayOutputStream()
            scaledBitmap!!.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(35, 95), out)
            val bytes = out.toByteArray()
            val w = scaledBitmap!!.width
            val h = scaledBitmap!!.height
            _state.value = prev.copy(
                lastCaptureAtMs = now,
                lastWidth = w,
                lastHeight = h,
                lastSizeKb = (bytes.size / 1024).coerceAtLeast(1),
                totalCaptures = prev.totalCaptures + 1,
                statusMessage = "Captured ${w}×${h} (${(bytes.size / 1024).coerceAtLeast(1)} KB JPEG).",
                lastJpegBytes = bytes,
            )
            bytes
        } catch (e: OutOfMemoryError) {
            _state.value = prev.copy(statusMessage = "Low memory — switch to Lite mode and retry.")
            null
        } catch (e: Exception) {
            _state.value = prev.copy(statusMessage = "Screen capture failed: ${e.message}")
            null
        } finally {
            image?.close()
            fullBitmap?.recycle()
            scaledBitmap?.recycle()
        }
    }

    private fun computeBitmapDHash(src: Bitmap): Long {
        val tiny = Bitmap.createScaledBitmap(src, 9, 8, false)
        return try {
            val luma = IntArray(72)
            var i = 0
            for (y in 0 until 8) {
                for (x in 0 until 9) {
                    val px = tiny.getPixel(x, y)
                    luma[i++] = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
                }
            }
            ScreenCaptureOptimizer.computeDHashFromLumaGrid(luma)
        } finally {
            tiny.recycle()
        }
    }

    private fun stopCaptureSession(reason: String) {
        releaseMedia()
        lastFrameHash = null
        _state.value = ScreenCaptureState(
            isActive = false,
            statusMessage = reason,
            lastJpegBytes = null,
        )
    }

    private fun releaseMedia() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        projectionCallback?.let { cb ->
            runCatching { projection?.unregisterCallback(cb) }
        }
        projectionCallback = null
        runCatching { projection?.stop() }
        projection = null
    }

    override fun onDestroy() {
        stopCaptureSession("Screen capture stopped.")
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Screen Capture (User Authorized)",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Visible indicator while Project Titan has screen capture permission active."
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val stopPending = PendingIntent.getService(this, 101, stopIntent, flags)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Project Titan · Screen Capture Ready")
            .setContentText("Captures only when you tap Analyze. Never hidden.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_delete, "Stop Capture", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "titan_screen_capture"
        const val NOTIFICATION_ID = 4042
        const val ACTION_START = "com.titan.core.vision.ACTION_START_CAPTURE"
        const val ACTION_STOP = "com.titan.core.vision.ACTION_STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA_INTENT = "data_intent"

        @Volatile
        var instance: ScreenCaptureService? = null
            private set

        private val _state = MutableStateFlow(ScreenCaptureState())
        val state: StateFlow<ScreenCaptureState> = _state.asStateFlow()

        fun clearPreview() {
            _state.value = _state.value.copy(
                lastJpegBytes = null,
                statusMessage = if (_state.value.isActive) "Captured frame cleared." else "Screen capture is OFF.",
            )
        }

        fun startService(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
