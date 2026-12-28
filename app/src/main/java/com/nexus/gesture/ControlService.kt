package com.nexus.gesture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.view.PreviewView

private class ReticleView(context: Context) : View(context) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF55A8FF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3.2f * resources.displayMetrics.density
    }
    private val center = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x6655A8FF
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val d = resources.displayMetrics.density
        canvas.drawCircle(cx, cy, 13f * d, glow)
        canvas.drawCircle(cx, cy, 10f * d, ring)
        canvas.drawCircle(cx, cy, 2.8f * d, center)
        canvas.drawLine(cx - 17f * d, cy, cx - 12f * d, cy, ring)
        canvas.drawLine(cx + 12f * d, cy, cx + 17f * d, cy, ring)
        canvas.drawLine(cx, cy - 17f * d, cx, cy - 12f * d, ring)
        canvas.drawLine(cx, cy + 12f * d, cx, cy + 17f * d, ring)
    }
}

class ControlService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var reticle: ReticleView
    private lateinit var reticleLp: WindowManager.LayoutParams
    private lateinit var cameraPanel: FrameLayout
    private lateinit var expandedPanel: LinearLayout
    private lateinit var previewView: PreviewView
    private lateinit var scannerStatus: TextView
    private lateinit var collapsedButton: TextView
    private lateinit var cameraLp: WindowManager.LayoutParams
    private val size = DisplayMetrics()
    private var reticleEnabled = true
    private var pointing = false
    private var cameraAdded = false

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WindowManager::class.java)

        reticle = ReticleView(this)
        reticleLp = WindowManager.LayoutParams(
            dp(38), dp(38), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
        }
        wm.addView(reticle, reticleLp)
        reticle.visibility = View.INVISIBLE

        buildCameraPanel()
        instance = this
    }

    private fun buildCameraPanel() {
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        scannerStatus = TextView(this).apply {
            text = "Iniciando scanner..."
            textSize = 11f
            setTextColor(0xFFE8F1FF.toInt())
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }

        expandedPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xEE101820.toInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), 0xFF3B6E9D.toInt())
            }
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "NEXUS SCANNER"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(8), dp(7), dp(8), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
        }
        val collapse = TextView(this).apply {
            text = "—"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { setCameraCollapsed(true) }
        }
        val hide = TextView(this).apply {
            text = "×"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFB7B7.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { showMiniCamera(false) }
        }
        header.addView(title)
        header.addView(collapse)
        header.addView(hide)

        title.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.rawX
                    dragStartY = event.rawY
                    dragOriginX = cameraLp.x
                    dragOriginY = cameraLp.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    cameraLp.x = (dragOriginX + dragStartX - event.rawX).toInt().coerceAtLeast(0)
                    cameraLp.y = (dragOriginY + event.rawY - dragStartY).toInt().coerceAtLeast(0)
                    if (cameraAdded) runCatching { wm.updateViewLayout(cameraPanel, cameraLp) }
                    true
                }
                else -> true
            }
        }

        expandedPanel.addView(header)
        expandedPanel.addView(previewView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(142)
        ))
        expandedPanel.addView(scannerStatus)

        collapsedButton = TextView(this).apply {
            text = "CAM  •  ABRIR"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                setColor(0xEE101820.toInt())
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), 0xFF55A8FF.toInt())
            }
            setOnClickListener { setCameraCollapsed(false) }
        }

        cameraPanel = FrameLayout(this).apply {
            addView(expandedPanel, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
            addView(collapsedButton, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        cameraLp = WindowManager.LayoutParams(
            dp(232), dp(218), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = dp(110)
            if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
        }
        setCameraCollapsed(false)
    }

    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragOriginX = 0
    private var dragOriginY = 0

    fun cameraPreviewView(): PreviewView = previewView

    fun showMiniCamera(show: Boolean) {
        main.post {
            if (show && !cameraAdded) {
                runCatching { wm.addView(cameraPanel, cameraLp); cameraAdded = true }
                    .onFailure { scannerStatus.text = "Não foi possível abrir a mini câmera" }
            } else if (!show && cameraAdded) {
                runCatching { wm.removeView(cameraPanel) }
                cameraAdded = false
            }
        }
    }

    private fun setCameraCollapsed(collapsed: Boolean) {
        expandedPanel.visibility = if (collapsed) View.GONE else View.VISIBLE
        collapsedButton.visibility = if (collapsed) View.VISIBLE else View.GONE
        cameraLp.width = dp(if (collapsed) 118 else 232)
        cameraLp.height = dp(if (collapsed) 42 else 218)
        if (cameraAdded) runCatching { wm.updateViewLayout(cameraPanel, cameraLp) }
    }

    fun setScannerState(message: String) {
        main.post {
            if (::scannerStatus.isInitialized) scannerStatus.text = message
            if (::collapsedButton.isInitialized) collapsedButton.text =
                if (message.contains("detect", ignoreCase = true)) "CAM  •  MÃO OK" else "CAM  •  ABRIR"
        }
    }

    private fun measure() = wm.defaultDisplay.getRealMetrics(size)

    fun dot(x: Float, y: Float) {
        main.post {
            measure()
            reticleLp.x = (x.coerceIn(0f, 1f) * size.widthPixels).toInt() - reticleLp.width / 2
            reticleLp.y = (y.coerceIn(0f, 1f) * size.heightPixels).toInt() - reticleLp.height / 2
            runCatching { wm.updateViewLayout(reticle, reticleLp) }
            pointing = true
            reticle.visibility = if (reticleEnabled) View.VISIBLE else View.INVISIBLE
        }
    }

    fun stopTracking() {
        main.post {
            pointing = false
            reticle.visibility = View.INVISIBLE
        }
    }

    fun tap(x: Float, y: Float, ms: Long) {
        main.post {
            measure()
            val px = x.coerceIn(0f, 1f) * (size.widthPixels - 1)
            val py = y.coerceIn(0f, 1f) * (size.heightPixels - 1)
            stroke(px, py, px, py, ms.coerceIn(40L, 250L))
        }
    }

    private fun stroke(x: Float, y: Float, x2: Float, y2: Float, ms: Long) {
        val path = Path().apply { moveTo(x, y); if (x != x2 || y != y2) lineTo(x2, y2) }
        val stroke = GestureDescription.StrokeDescription(path, 0, ms)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun swipe(dir: String) {
        main.post {
            measure()
            val w = size.widthPixels / 2f
            val h = size.heightPixels.toFloat()
            when (dir) {
                "LEFT" -> performGlobalAction(GLOBAL_ACTION_BACK)
                "RIGHT" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
                "UP" -> stroke(w, h * .72f, w, h * .30f, 250)
                else -> stroke(w, h * .30f, w, h * .72f, 250)
            }
        }
    }

    fun toggleDot() {
        reticleEnabled = !reticleEnabled
        reticle.visibility = if (reticleEnabled && pointing) View.VISIBLE else View.INVISIBLE
        buzz()
    }

    fun buzz() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(Vibrator::class.java)?.vibrate(
                VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }

    private fun cleanup() {
        main.removeCallbacksAndMessages(null)
        if (::cameraPanel.isInitialized && cameraAdded) runCatching { wm.removeView(cameraPanel) }
        cameraAdded = false
        if (::reticle.isInitialized) runCatching { wm.removeView(reticle) }
        instance = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return false
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    companion object { @Volatile var instance: ControlService? = null }
}
