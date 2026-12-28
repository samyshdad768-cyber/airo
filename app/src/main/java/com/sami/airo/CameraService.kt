package com.sami.airo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.Executors
import kotlin.math.hypot

/** يشغّل الكاميرا الأمامية ويتتبع السبابة */
class CameraService : LifecycleService() {

    companion object {
        var running = false
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val detector = SwipeDetector()
    private var landmarker: HandLandmarker? = null
    private var provider: ProcessCameraProvider? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        showNotification()

        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(1)
            .build()
        landmarker = HandLandmarker.createFromOptions(this, options)
        startCamera()
    }

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("airo", "Airo", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, "airo")
            .setContentTitle("Airo يعمل")
            .setContentText("التحكم بالسبابة مفعّل")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
        ServiceCompat.startForeground(this, 1, notification, type)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            provider = future.get()
            val analysis = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(worker, ::analyze)
            provider?.unbindAll()
            provider?.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(image: ImageProxy) {
        image.use {
            val bitmap = it.toBitmap()
            // تدوير الصورة وعكسها لتطابق اتجاه المستخدم
            val matrix = Matrix().apply {
                postRotate(it.imageInfo.rotationDegrees.toFloat())
                postScale(-1f, 1f)
            }
            val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            val time = SystemClock.uptimeMillis()
            val result = landmarker?.detectForVideo(BitmapImageBuilder(upright).build(), time) ?: return
            val hand = result.landmarks().firstOrNull()
            if (hand == null) { detector.reset(); return }

            // 0 المعصم، 6 مفصل السبابة، 8 طرف السبابة
            fun fromWrist(i: Int) = hypot(hand[i].x() - hand[0].x(), hand[i].y() - hand[0].y())
            if (fromWrist(8) <= fromWrist(6)) { detector.reset(); return }

            val direction = detector.add(hand[8].x(), hand[8].y(), time) ?: return
            ContextCompat.getMainExecutor(this).execute { AirService.instance?.swipe(direction) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        provider?.unbindAll()
        worker.execute { landmarker?.close(); landmarker = null }
        worker.shutdown()
        super.onDestroy()
    }
}
