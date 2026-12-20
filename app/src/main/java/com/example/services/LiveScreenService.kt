package com.example.services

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
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DeviceTelemetryHelper
import com.example.data.FamilyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Foreground service streaming explicit user-consented MediaProjection frames to Firestore
 * while keeping a prominent ongoing notification with a one-tap Stop button.
 */
class LiveScreenService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: FamilyRepository

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    private var activeDeviceId: String = ""
    private var activeParentUid: String = ""
    private var lastUploadMs: Long = 0L
    private var sequenceNumber: Long = 0L
    private var isUploading: Boolean = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopStreamingAndSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = FamilyRepository(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            stopStreamingAndSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        val deviceId = intent.getStringExtra(EXTRA_DEVICE_ID).orEmpty()
        val parentUid = intent.getStringExtra(EXTRA_PARENT_UID).orEmpty()

        if (resultCode != Activity.RESULT_OK || resultData == null || deviceId.isBlank() || parentUid.isBlank()) {
            Log.w(TAG, "Missing MediaProjection consent extras; stopping service.")
            stopStreamingAndSelf()
            return START_NOT_STICKY
        }

        activeDeviceId = deviceId
        activeParentUid = parentUid

        // Must enter foreground with mediaProjection type before calling getMediaProjection on API 34+
        val notification = buildNotification()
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

        startProjection(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, data)
            if (projection == null) {
                stopStreamingAndSelf()
                return
            }
            mediaProjection = projection

            val thread = HandlerThread("LiveScreenCapture").apply { start() }
            handlerThread = thread
            val looperHandler = Handler(thread.looper)
            handler = looperHandler

            projection.registerCallback(projectionCallback, looperHandler)

            val metrics = resources.displayMetrics
            val screenWidth = metrics.widthPixels.coerceAtLeast(360)
            val screenHeight = metrics.heightPixels.coerceAtLeast(640)
            val scale = minOf(1f, MAX_CAPTURE_WIDTH / screenWidth.toFloat())
            val captureWidth = (screenWidth * scale).roundToInt().coerceAtLeast(180)
            val captureHeight = (screenHeight * scale).roundToInt().coerceAtLeast(320)

            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ ir ->
                processNextFrame(ir)
            }, looperHandler)

            virtualDisplay = projection.createVirtualDisplay(
                "FamilyGuardLive",
                captureWidth,
                captureHeight,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                looperHandler
            )

            _isStreaming.value = true
            _frameCount.value = 0L
            serviceScope.launch {
                val telemetry = DeviceTelemetryHelper.collect(applicationContext)
                repository.updateDeviceChildTelemetry(
                    deviceId = activeDeviceId,
                    telemetry = telemetry,
                    liveActive = true,
                    liveRequested = false,
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            stopStreamingAndSelf()
        }
    }

    private fun processNextFrame(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        try {
            val now = System.currentTimeMillis()
            if (isUploading || now - lastUploadMs < FRAME_INTERVAL_MS) {
                return
            }
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + max(0, rowPadding / pixelStride)

            val rawBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            rawBitmap.copyPixelsFromBuffer(buffer)
            val cropped = if (paddedWidth != image.width) {
                Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height).also {
                    rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            val base64 = encodeJpegBase64(cropped)
            val w = cropped.width
            val h = cropped.height
            cropped.recycle()

            if (base64.length in 16..340000 && activeDeviceId.isNotBlank() && activeParentUid.isNotBlank()) {
                isUploading = true
                lastUploadMs = now
                val seq = ++sequenceNumber
                serviceScope.launch {
                    try {
                        repository.uploadLiveFrame(
                            deviceId = activeDeviceId,
                            parentUid = activeParentUid,
                            jpegBase64 = base64,
                            width = w,
                            height = h,
                            seq = seq,
                        )
                        _frameCount.value = seq
                    } finally {
                        isUploading = false
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Frame capture skipped: ${e.message}")
            isUploading = false
        } finally {
            image.close()
        }
    }

    private fun encodeJpegBase64(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 42, stream)
        var bytes = stream.toByteArray()
        if (bytes.size > 200_000) {
            stream.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 26, stream)
            bytes = stream.toByteArray()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun stopStreamingAndSelf() {
        val devId = activeDeviceId
        _isStreaming.value = false
        try {
            virtualDisplay?.release()
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Cleanup warning: ${e.message}")
        } finally {
            virtualDisplay = null
            imageReader = null
            mediaProjection = null
            handlerThread?.quitSafely()
            handlerThread = null
            handler = null
        }

        if (devId.isNotBlank()) {
            val telemetry = DeviceTelemetryHelper.collect(applicationContext)
            serviceScope.launch {
                repository.updateDeviceChildTelemetry(
                    deviceId = devId,
                    telemetry = telemetry,
                    liveActive = false,
                )
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        _isStreaming.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_live),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_live_text)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, LiveScreenService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_live_title))
            .setContentText(getString(R.string.notification_live_text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.action_stop_live), stopPending)
            .build()
    }

    companion object {
        private const val TAG = "LiveScreenService"
        private const val CHANNEL_ID = "family_guard_live_channel"
        private const val NOTIFICATION_ID = 4102
        private const val MAX_CAPTURE_WIDTH = 340f
        private const val FRAME_INTERVAL_MS = 950L

        const val ACTION_START = "com.example.action.START_LIVE"
        const val ACTION_STOP = "com.example.action.STOP_LIVE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_DEVICE_ID = "device_id"
        const val EXTRA_PARENT_UID = "parent_uid"

        private val _isStreaming = MutableStateFlow(false)
        val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

        private val _frameCount = MutableStateFlow(0L)
        val frameCount: StateFlow<Long> = _frameCount.asStateFlow()

        fun start(
            context: Context,
            resultCode: Int,
            data: Intent,
            deviceId: String,
            parentUid: String,
        ) {
            val intent = Intent(context, LiveScreenService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_DEVICE_ID, deviceId)
                putExtra(EXTRA_PARENT_UID, parentUid)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LiveScreenService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
