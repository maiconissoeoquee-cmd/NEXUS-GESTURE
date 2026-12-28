package com.nexus.gesture

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.abs
import kotlin.math.hypot

/** Dispara na transição de pose: gesto mantido não repete comando. */
class Gestures {
    private var x = .5f
    private var y = .5f
    private var candidate = ""
    private var frames = 0
    private var pose = ""
    private var since = 0L
    private var done = false
    private var bentAt = 0L
    private var ox = 0f
    private var oy = 0f
    private var ot = 0L
    private var cool = 0L
    private var paused = false

    fun process(p: List<NormalizedLandmark>, now: Long, ui: ControlService) {
        fun d(a: Int, b: Int) = hypot(p[a].x() - p[b].x(), p[a].y() - p[b].y())
        fun up(tip: Int) = d(tip, 0) > d(tip - 2, 0) * 1.1f
        val i = up(8); val m = up(12); val r = up(16); val k = up(20)
        val raw = when {
            d(4, 8) < d(0, 9) * .25f && m && r -> "PINCH"
            i && m && r && k -> "OPEN"
            i && m && !r && !k -> "TWO"
            i && !m && !r && !k -> "POINT"
            !i && !m && !r && !k -> "FIST"
            else -> ""
        }
        if (raw != candidate) { candidate = raw; frames = 0 }
        if (++frames < 3) return

        if (raw != pose) {
            if (!paused && raw == "POINT" && pose == "FIST" && bentAt > 0 && now - bentAt < 700) ui.tap(x, y, 50)
            bentAt = if (pose == "POINT" && raw == "FIST") now else 0L
            pose = raw; since = now; done = false; ot = 0
        }
        val held = now - since
        if (!done && pose == "FIST" && held > 1200) { paused = !paused; done = true; ui.buzz() }
        if (paused) return

        if (pose == "POINT" && d(8, 0) > d(6, 0) * 1.25f) {
            val tx = ((.5f - p[8].x()) * 1.8f + .5f).coerceIn(0f, 1f)
            val ty = ((p[8].y() - .5f) * 1.8f + .5f).coerceIn(0f, 1f)
            val a = (hypot(tx - x, ty - y) * 6).coerceIn(.12f, .8f)
            x += (tx - x) * a; y += (ty - y) * a
            ui.dot(x, y)
        }
        if (!done && pose == "PINCH") { ui.tap(x, y, 700); done = true }
        if (!done && pose == "TWO" && held > 700) { ui.toggleDot(); done = true }
        if (pose == "OPEN" && now > cool) {
            val cx = 1 - p[9].x()
            val cy = p[9].y()
            if (ot == 0L || now - ot > 400) { ox = cx; oy = cy; ot = now; return }
            val dx = cx - ox
            val dy = cy - oy
            if (maxOf(abs(dx), abs(dy)) > .22f) {
                ui.swipe(if (abs(dx) > abs(dy)) { if (dx < 0) "LEFT" else "RIGHT" } else { if (dy < 0) "UP" else "DOWN" })
                cool = now + 1000; ot = 0
            }
        }
    }
}
