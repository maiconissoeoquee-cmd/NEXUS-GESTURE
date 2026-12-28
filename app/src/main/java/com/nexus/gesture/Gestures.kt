package com.nexus.gesture

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.abs
import kotlin.math.hypot

/** Filtra a pose por alguns frames e executa cada comando uma única vez por gesto. */
class Gestures {
    private var x = .5f
    private var y = .5f
    private var candidate = ""
    private var frames = 0
    private var pose = ""
    private var since = 0L
    private var done = false
    private var ox = 0f
    private var oy = 0f
    private var ot = 0L
    private var cool = 0L
    private var paused = false
    private var wasPointing = false
    private var lastUiState = ""

    fun process(p: List<NormalizedLandmark>, now: Long, ui: ControlService) {
        fun d(a: Int, b: Int): Float =
            hypot(p[a].x() - p[b].x(), p[a].y() - p[b].y())

        val palm = d(5, 17).coerceAtLeast(.04f)
        fun extended(tip: Int, pip: Int): Boolean =
            d(tip, 0) > d(pip, 0) + palm * .10f

        val index = extended(8, 6)
        val middle = extended(12, 10)
        val ring = extended(16, 14)
        val pinky = extended(20, 18)
        val pinch = d(4, 8) < palm * .38f && (middle || ring)

        val raw = when {
            pinch -> "PINCH"
            index && middle && ring && pinky -> "OPEN"
            index && middle && !ring && !pinky -> "TWO"
            index && !middle && !ring && !pinky -> "POINT"
            !index && !middle && !ring && !pinky -> "FIST"
            else -> ""
        }

        if (raw != candidate) {
            candidate = raw
            frames = 0
        }
        if (++frames < 3) return

        if (raw != pose) {
            val previous = pose
            pose = raw
            since = now
            done = false
            ot = 0
            if (previous == "POINT" && raw == "FIST" && !paused) {
                ui.tap(x, y, 75)
                done = true
            }
            if (previous == "POINT" && raw != "POINT") {
                wasPointing = false
                ui.stopTracking()
            }
            if (raw == "POINT") wasPointing = true
        }

        val held = now - since
        if (!done && pose == "FIST" && held > 1200) {
            paused = !paused
            done = true
            ui.buzz()
            ui.setScannerState(if (paused) "Pausado" else "Scanner ativo")
        }
        if (paused) return

        if (pose == "POINT" && index) {
            val tx = (1f - p[8].x()).coerceIn(0f, 1f)
            val ty = p[8].y().coerceIn(0f, 1f)
            val dx = tx - x
            val dy = ty - y
            if (abs(dx) > .0015f || abs(dy) > .0015f) {
                val smoothing = .28f
                x += dx * smoothing
                y += dy * smoothing
            }
            ui.dot(x, y)
        }

        if (!done && pose == "PINCH") {
            ui.tap(x, y, 75)
            done = true
        }

        if (!done && pose == "TWO" && held > 700) {
            ui.toggleDot()
            done = true
        }

        if (pose == "OPEN" && now > cool) {
            val cx = 1f - p[9].x()
            val cy = p[9].y()
            if (ot == 0L || now - ot > 350) {
                ox = cx
                oy = cy
                ot = now
                return
            }
            val dx = cx - ox
            val dy = cy - oy
            if (maxOf(abs(dx), abs(dy)) > .18f) {
                ui.swipe(
                    if (abs(dx) > abs(dy)) {
                        if (dx < 0) "LEFT" else "RIGHT"
                    } else {
                        if (dy < 0) "UP" else "DOWN"
                    }
                )
                cool = now + 900
                ot = 0
            }
        }

        val label = if (pose.isEmpty()) "Mão detectada" else "Mão detectada • $pose"
        if (label != lastUiState) {
            lastUiState = label
            ui.setScannerState(label)
        }
    }

    fun onHandLost(ui: ControlService) {
        if (pose.isNotEmpty() || wasPointing) {
            pose = ""
            candidate = ""
            frames = 0
            done = false
            wasPointing = false
            lastUiState = ""
            ot = 0
            ui.stopTracking()
            ui.setScannerState("Procurando mão...")
        }
    }
}
