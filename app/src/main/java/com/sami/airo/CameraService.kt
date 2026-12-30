package com.sami.airo

import android.Manifest
import android.content.pm.PackageManager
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
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.Executors
import kotlin.math.hypot

/** يشغّل الكاميرا الأمامية ويتتبع السبابة */
class CameraService : LifecycleService() {

    companion object {
        var running = false
        /** تحكم الرأس، يبدأ مقفولاً */
        var headOn = false
        // معلومات الفحص التي تظهر في الشاشة الرئيسية
        var frames = 0
        var seen = "لا يوجد"
        var error = ""
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val detector = SwipeDetector()
    private val mouse = MouseControl()
    private var openAt = 0L
    private var firstPumpAt = 0L
    private var cursorOn = false
    private val head = HeadDetector()
    private var face: FaceLandmarker? = null
    private var frameNo = 0
    private var palmSince = 0L
    private var palmDone = false
    private var palmX = 0f
    private var palmY = 0f
    private var lastSeen = 0L
    private var zoom = 0
    private val scales = floatArrayOf(1f, 0.65f, 0.45f)
    private var touchSince = 0L
    private var touchDone = false
    private var micSince = 0L
    private var micDone = false
    private var voice: VoiceControl? = null
    private var landmarker: HandLandmarker? = null
    private var provider: ProcessCameraProvider? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        headOn = false
        HeadDetector.factor = getSharedPreferences("airo", MODE_PRIVATE).getFloat("headFactor", 1f)
        frames = 0
        seen = "لا يوجد"
        error = ""
        showNotification()
        voice = VoiceControl(this)

        worker.execute {
            face = try {
                val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                    .setRunningMode(RunningMode.VIDEO)
                    .setNumFaces(1)
                    .build()
                FaceLandmarker.createFromOptions(this, options)
            } catch (e: Exception) {
                error = "نموذج الوجه: ${e.message}"
                null
            }
            landmarker = try {
                createLandmarker(Delegate.GPU)
            } catch (e: Exception) {
                try {
                    createLandmarker(Delegate.CPU)
                } catch (e2: Exception) {
                    error = "النموذج: ${e2.message}"
                    null
                }
            }
        }
        startCamera()
    }

    private fun createLandmarker(delegate: Delegate): HandLandmarker {
        val base = BaseOptions.builder()
            .setModelAssetPath("hand_landmarker.task")
            .setDelegate(delegate)
            .build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.4f)
            .setMinHandPresenceConfidence(0.4f)
            .setMinTrackingConfidence(0.4f)
            .build()
        return HandLandmarker.createFromOptions(this, options)
    }

    private fun showNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("airo", "Airo", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, "airo")
            .setContentTitle("Airo يعمل")
            .setContentText("التحكم بالإشارة مفعّل")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        var type = 0
        if (Build.VERSION.SDK_INT >= 30) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
        }
        ServiceCompat.startForeground(this, 1, notification, type)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            provider = future.get()
            @Suppress("DEPRECATION")
            val analysis = ImageAnalysis.Builder()
                .setTargetResolution(android.util.Size(720, 960))
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(worker, ::analyze)
            provider?.unbindAll()
            try {
                provider?.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            } catch (e: Exception) {
                error = "الكاميرا: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyze(image: ImageProxy) {
        frames++
        try {
            process(image)
        } catch (e: Exception) {
            error = "التحليل: ${e.message}"
            image.close()
        }
    }

    private fun process(image: ImageProxy) {
        image.use {
            val bitmap = it.toBitmap()
            // تدوير الصورة وعكسها لتطابق اتجاه المستخدم
            if (headOn) {
                frameNo++
                // إذا ما فيه يد أمام الكاميرا يعطي الوجه أغلب الصور
                val handVisible = SystemClock.uptimeMillis() - lastSeen < 600
                val faceFrame = if (handVisible) frameNo % 2 == 0 else frameNo % 4 != 0
                if (faceFrame) {
                    checkHead(bitmap, it.imageInfo.rotationDegrees.toFloat())
                    return
                }
            } else head.reset()

            // يقص وسط الصورة (تكبير) ثم يدوّرها ويعكسها ويصغرها في خطوة واحدة
            val scale = scales[zoom]
            val cropW = (bitmap.width * scale).toInt()
            val cropH = (bitmap.height * scale).toInt()
            val shrink = minOf(1f, 640f / maxOf(cropW, cropH))
            val matrix = Matrix().apply {
                postRotate(it.imageInfo.rotationDegrees.toFloat())
                postScale(-shrink, shrink)
            }
            val zoomed = Bitmap.createBitmap(
                bitmap, (bitmap.width - cropW) / 2, (bitmap.height - cropH) / 2, cropW, cropH, matrix, true)
            val time = SystemClock.uptimeMillis()
            val result = landmarker?.detectForVideo(BitmapImageBuilder(zoomed).build(), time) ?: return
            val hand = result.landmarks().firstOrNull()
            seen = if (hand == null) "لا توجد يد" else "يد"
            if (hand == null && time - lastSeen < 350) return
            if (hand != null) lastSeen = time
            if (hand == null) {
                zoom = (zoom + 1) % scales.size
                detector.reset(); hideCursor(); micSince = 0L; micDone = false; return }

            fun distance(a: Int, b: Int) = hypot(hand[a].x() - hand[b].x(), hand[a].y() - hand[b].y())
            // 0 المعصم، 4 الإبهام، 8 طرف السبابة، 12 طرف الوسطى
            val indexUp = distance(8, 0) > distance(6, 0) * 1.05f
            val middleUp = distance(12, 0) > distance(10, 0) * 1.1f

            // 👍 الإبهام مرفوع لأعلى وباقي الأصابع مطوية: يفتح المايك
            val thumbUp = !middleUp &&
                listOf(8 to 6, 12 to 10, 16 to 14, 20 to 18)
                    .all { (tip, joint) -> distance(tip, 0) < distance(joint, 0) } &&
                hand[4].y() < hand[5].y() - distance(0, 9) * 0.5f &&
                hand[4].y() < hand[3].y()
            if (thumbUp) {
                seen = "إبهام لأعلى 👍"
                detector.reset()
                if (micSince == 0L) micSince = time
                if (!micDone && time - micSince >= 1000) {
                    micDone = true
                    ContextCompat.getMainExecutor(this).execute { if (running) voice?.listen() }
                }
                return
            }
            micSince = 0L
            micDone = false

            // القبضة: كل الأصابع الأربعة مطوية، والإبهام بعيد عن طرف السبابة أو السبابة ملتصقة بالكف
            val fist = listOf(8 to 6, 12 to 10, 16 to 14, 20 to 18)
                .all { (tip, joint) -> distance(tip, 0) < distance(joint, 0) }

            // الرئيسية: كف مفتوح ثم قبضة، مرتين
            val open = listOf(8 to 6, 12 to 10, 16 to 14, 20 to 18)
                .all { (tip, joint) -> distance(tip, 0) > distance(joint, 0) * 1.1f }
            if (!open) {
                palmSince = 0L
                palmDone = false
            }
            if (open) {
                seen = "كف مفتوح ✋"
                detector.reset()
                hideCursor()
                openAt = time
                val moved = hypot(hand[0].x() - palmX, hand[0].y() - palmY) > distance(0, 9) * 0.5f
                if (palmSince == 0L || moved) {
                    palmSince = time
                    palmX = hand[0].x()
                    palmY = hand[0].y()
                } else if (!palmDone && time - palmSince >= 2000) {
                    palmDone = true
                    headOn = !headOn
                    val text = if (headOn) "شغلت الرأس" else "قفلت الرأس"
                    ContextCompat.getMainExecutor(this).execute { if (running) voice?.announce(text) }
                }
                return
            }
            if (fist) {
                seen = "قبضة ✊"
                detector.reset()
                hideCursor()
                // تُحسب القبضة فقط إذا سبقها كف مفتوح
                if (openAt != 0L && time - openAt < 800) {
                    openAt = 0L
                    if (time - firstPumpAt > 2500) {
                        firstPumpAt = time
                    } else {
                        firstPumpAt = 0L
                        onMain { it.goHome() }
                    }
                }
                return
            }

            // ✌️ يفتح النقطة أو يغلقها
            val two = indexUp && middleUp &&
                distance(16, 0) < distance(14, 0) * 1.1f &&
                distance(20, 0) < distance(18, 0) * 1.1f
            if (two) {
                seen = "إصبعان ✌️"
                detector.reset()
                if (touchSince == 0L) touchSince = time
                if (!touchDone && time - touchSince >= 500) {
                    touchDone = true
                    cursorOn = !cursorOn
                    mouse.hide()
                    val x = mouse.x
                    val y = mouse.y
                    val on = cursorOn
                    onMain { if (on) it.moveCursor(x, y, 0f) else it.hideCursor() }
                }
                return
            }
            touchSince = 0L
            touchDone = false

            if (indexUp && !cursorOn) {
                // النقطة مقفلة: إصبع واحد يمرر
                seen = "إصبع للتمرير"
                hideCursor()
                val direction = detector.add(hand[8].x(), hand[8].y(), time, distance(0, 9)) ?: return
                onMain { it.swipe(direction) }
            } else if (indexUp && cursorOn) {
                seen = "النقطة"
                detector.reset()
                val clicked = mouse.update(hand[8].x(), hand[8].y(), time)
                val x = mouse.x
                val y = mouse.y
                val progress = mouse.progress
                onMain {
                    it.moveCursor(x, y, progress)
                    if (clicked) it.click()
                }
            } else {
                detector.reset()
                hideCursor()
            }
        }
    }

    private fun checkHead(bitmap: Bitmap, rotation: Float) {
        val shrink = minOf(1f, 480f / maxOf(bitmap.width, bitmap.height))
        val matrix = Matrix().apply {
            postRotate(rotation)
            postScale(-shrink, shrink)
        }
        val image = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        val time = SystemClock.uptimeMillis()
        val result = face?.detectForVideo(BitmapImageBuilder(image).build(), time) ?: return
        val points = result.faceLandmarks().firstOrNull()
        if (points == null) { head.reset(); return }

        // 1 طرف الأنف، 234 و454 جانبا الوجه، 10 الجبهة، 152 الذقن
        val width = points[454].x() - points[234].x()
        val height = points[152].y() - points[10].y()
        if (kotlin.math.abs(width) < 0.01f || height < 0.01f) return
        val yaw = (points[1].x() - (points[234].x() + points[454].x()) / 2) / kotlin.math.abs(width)
        val pitch = (points[1].y() - (points[10].y() + points[152].y()) / 2) / height
        seen = "الرأس %.2f , %.2f".format(yaw, pitch)
        val direction = head.add(yaw, pitch, time) ?: return
        onMain { it.swipe(direction) }
    }

    /** يوقف تحريك النقطة، وتبقى ظاهرة ما دامت مفتوحة */
    private fun hideCursor() {
        if (!mouse.visible) return
        mouse.hide()
        val x = mouse.x
        val y = mouse.y
        val on = cursorOn
        onMain { if (on) it.moveCursor(x, y, 0f) else it.hideCursor() }
    }

    private fun onMain(action: (AirService) -> Unit) {
        ContextCompat.getMainExecutor(this).execute {
            if (running) AirService.instance?.let(action)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        voice?.release()
        AirService.instance?.hideCursor()
        provider?.unbindAll()
        worker.execute { landmarker?.close(); landmarker = null; face?.close(); face = null }
        worker.shutdown()
        super.onDestroy()
    }
}
