package ai.candlemind.helper

import android.app.Service
import android.content.Intent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-consented screen capture and on-device OCR of the visible timer.
 * No broker data/credentials are accessed and no trading actions are automated.
 * Timer OCR is a prototype; signal generation awaits validated chart OHLC extraction.
 */
class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val processing = AtomicBoolean(false)
    private var lastProcessMs = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("CANDLEMIND screen connection")
            .setContentText("Consented capture active; timer OCR prototype running.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID, notification)

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, resultData)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                releaseCapture()
                stopSelf()
            }
        }, null)
        startCaptureSurface()
        return START_NOT_STICKY
    }

    private fun startCaptureSurface() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader?.setOnImageAvailableListener({ reader ->
            val frame = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastProcessMs < OCR_INTERVAL_MS || !processing.compareAndSet(false, true)) {
                frame.close()
                return@setOnImageAvailableListener
            }
            lastProcessMs = now
            try {
                val plane = frame.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val bitmap = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
                bitmap.copyPixelsFromBuffer(plane.buffer)
                val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
                bitmap.recycle()
                frame.close()
                recognizer.process(InputImage.fromBitmap(cropped, 0))
                    .addOnSuccessListener { result ->
                        val detected = TimerOcr.parse(result.text)
                        val event = Intent(ACTION_TIMER_UPDATE).setPackage(packageName)
                            .putExtra(EXTRA_TIMER_SECONDS, detected ?: -1)
                            .putExtra(EXTRA_OCR_TEXT, result.text.take(500))
                        sendBroadcast(event)
                    }
                    .addOnFailureListener {
                        sendBroadcast(Intent(ACTION_TIMER_UPDATE).setPackage(packageName).putExtra(EXTRA_TIMER_SECONDS, -1))
                    }
                    .addOnCompleteListener {
                        cropped.recycle()
                        processing.set(false)
                    }
            } catch (_: Exception) {
                frame.close()
                processing.set(false)
            }
        }, null)
        display = projection?.createVirtualDisplay(
            "CANDLEMIND-Capture", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader?.surface, null, null
        )
    }

    private fun releaseCapture() {
        display?.release(); display = null
        imageReader?.close(); imageReader = null
        projection = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "CANDLEMIND screen connection", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        releaseCapture()
        recognizer.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        const val ACTION_TIMER_UPDATE = "ai.candlemind.helper.TIMER_UPDATE"
        const val EXTRA_TIMER_SECONDS = "timer_seconds"
        const val EXTRA_OCR_TEXT = "ocr_text"
        private const val CHANNEL_ID = "candlemind_capture"
        private const val NOTIFICATION_ID = 4104
        private const val OCR_INTERVAL_MS = 900L
    }
}
