package com.nexus.gesture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class ControlService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var view: View
    private lateinit var lp: WindowManager.LayoutParams
    private val size = DisplayMetrics()
    private var visible = true
    private val hide = Runnable { view.visibility = View.INVISIBLE }

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        val px = (10 * resources.displayMetrics.density).toInt()
        view = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x994D8DFF.toInt()) }
            visibility = View.INVISIBLE
        }
        lp = WindowManager.LayoutParams(px, px, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0
        wm.addView(view, lp)
        instance = this
    }

    private fun measure() = wm.defaultDisplay.getRealMetrics(size)

    fun dot(x: Float, y: Float) {
        main.post {
            measure()
            lp.x = (x * size.widthPixels).toInt() - lp.width / 2
            lp.y = (y * size.heightPixels).toInt() - lp.height / 2
            wm.updateViewLayout(view, lp)
            view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
            main.removeCallbacks(hide)
            main.postDelayed(hide, 500)
        }
    }

    fun tap(x: Float, y: Float, ms: Long) {
        main.post {
            measure()
            val px = x * (size.widthPixels - 1)
            val py = y * (size.heightPixels - 1)
            stroke(px, py, px, py, ms)
        }
    }

    private fun stroke(x: Float, y: Float, x2: Float, y2: Float, ms: Long) {
        val path = Path().apply { moveTo(x, y); if (x != x2 || y != y2) lineTo(x2, y2) }
        val s = GestureDescription.StrokeDescription(path, 0, ms)
        dispatchGesture(GestureDescription.Builder().addStroke(s).build(), null, null)
    }

    fun swipe(dir: String) {
        main.post {
            measure()
            val w = size.widthPixels / 2f
            val h = size.heightPixels.toFloat()
            when (dir) {
                "LEFT" -> performGlobalAction(GLOBAL_ACTION_BACK)
                "RIGHT" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
                "UP" -> stroke(w, h * .35f, w, h * .7f, 250)
                else -> stroke(w, h * .7f, w, h * .35f, 250)
            }
        }
    }

    fun toggleDot() { visible = !visible; buzz() }

    fun buzz() {
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        main.removeCallbacksAndMessages(null)
        wm.removeView(view)
        return false
    }

    companion object { @Volatile var instance: ControlService? = null }
}
