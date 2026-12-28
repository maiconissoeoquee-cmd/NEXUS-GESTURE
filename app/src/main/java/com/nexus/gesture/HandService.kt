package com.nexus.gesture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class HandService : LifecycleService() {
    private val analyzerExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var hands: HandLandmarker? = null
    private val gestures = Gestures()
    private var lastFrame = 0L
    private var lastHand = 0L
    private var cameraProvider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var preview: Preview? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (hands != null) return START_NOT_STICKY

        foreground()
        val control = ControlService.instance
        if (control == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        control.setScannerState("Carregando modelo...")
        try {
            hands = HandLandmarker.createFromOptions(
                this,
                HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                    .setRunningMode(RunningMode.VIDEO)
                    .setNumHands(1)
                    .setMinHandDetectionConfidence(.45f)
                    .setMinHandPresenceConfidence(.45f)
                    .setMinTrackingConfidence(.45f)
                    .build()
            )
        } catch (error: Exception) {
            control.setScannerState("Erro ao carregar modelo")
            stopSelf()
            return START_NOT_STICKY
        }

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val activeControl = ControlService.instance
                if (activeControl == null) {
                    stopSelf()
                    return@addListener
                }
                cameraProvider = provider

                val previewUseCase = Preview.Builder().build().also {
                    it.setSurfaceProvider(activeControl.cameraPreviewView().surfaceProvider)
                }
                val analysisUseCase = ImageAnalysis.Builder()
                    .setTargetResolution(Size(640, 480))
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().also {
                        it.setAnalyzer(analyzerExecutor) { image -> analyze(image) }
                    }
                preview = previewUseCase
                analysis = analysisUseCase

                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_FRONT_CAMERA, previewUseCase, analysisUseCase
                )
                activeControl.setScannerState("Câmera ativa • procurando mão")
                activeControl.showMiniCamera(true)
            } catch (error: Exception) {
                ControlService.instance?.setScannerState("Falha ao abrir câmera")
                stopSelf()
            }
        }, mainExecutor)
        return START_NOT_STICKY
    }

    private fun analyze(image: ImageProxy) {
        var raw: Bitmap? = null
        var rotated: Bitmap? = null
        try {
            val now = SystemClock.uptimeMillis()
            if (now - lastFrame < 40) return
            lastFrame = now

            raw = image.toBitmap()
            val matrix = Matrix().apply {
                postRotate(image.imageInfo.rotationDegrees.toFloat())
            }
            rotated = Bitmap.createBitmap(raw!!, 0, 0, raw!!.width, raw!!.height, matrix, true)
            val result = hands?.detectForVideo(BitmapImageBuilder(rotated!!).build(), now)
            val points = result?.landmarks()?.firstOrNull()
            val control = ControlService.instance

            if (points != null && control != null) {
                lastHand = now
                gestures.process(points, now, control)
            } else if (control != null && (lastHand == 0L || now - lastHand > 250L)) {
                gestures.onHandLost(control)
                control.setScannerState("Procurando mão...")
            }
        } catch (error: Exception) {
            ControlService.instance?.setScannerState("Erro no scanner: ${error.javaClass.simpleName}")
        } finally {
            if (rotated != null && rotated !== raw && !rotated.isRecycled) rotated?.recycle()
            if (raw != null && !raw!!.isRecycled) raw?.recycle()
            image.close()
        }
    }

    private fun foreground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("g", "Gestos", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, HandService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(this, "g")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Nexus Gesture ativo")
            .setContentText("Scanner da câmera frontal")
            .setContentIntent(stop)
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(1, notification)
        }
    }

    override fun onDestroy() {
        analysis?.clearAnalyzer()
        cameraProvider?.unbindAll()
        runCatching { hands?.close() }
        hands = null
        analyzerExecutor.shutdownNow()
        ControlService.instance?.setScannerState("Scanner parado")
        ControlService.instance?.stopTracking()
        super.onDestroy()
    }
}
