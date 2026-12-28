package com.nexus.gesture

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.Executors

class HandService : LifecycleService() {
    private val thread = Executors.newSingleThreadExecutor()
    private var hands: HandLandmarker? = null
    private val gestures = Gestures()
    private var last = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (hands != null) return START_NOT_STICKY
        foreground()
        hands = HandLandmarker.createFromOptions(this, HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
            .setRunningMode(RunningMode.VIDEO).setNumHands(1)
            .setMinHandDetectionConfidence(.6f).build())
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val analysis = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
            analysis.setAnalyzer(thread) { analyze(it) }
            future.get().bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
        }, mainExecutor)
        return START_NOT_STICKY
    }

    private fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.uptimeMillis()
            val ui = ControlService.instance
            if (ui == null || now - last < 50) return
            last = now
            val raw = image.toBitmap()
            val m = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
            val bmp = android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            val result = hands?.detectForVideo(BitmapImageBuilder(bmp).build(), now)
            val points = result?.landmarks()?.firstOrNull()
            if (points != null) gestures.process(points, now, ui)
            if (bmp !== raw) bmp.recycle()
            raw.recycle()
        } finally {
            image.close()
        }
    }

    private fun foreground() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("g", "Gestos", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0,
            Intent(this, HandService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "g").setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Nexus Gesture ativo").setContentText("Toque para parar").setContentIntent(stop).build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        else startForeground(1, n)
    }

    override fun onDestroy() {
        thread.execute { hands?.close(); hands = null }
        thread.shutdown()
        super.onDestroy()
    }
}
