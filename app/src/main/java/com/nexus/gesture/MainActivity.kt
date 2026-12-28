package com.nexus.gesture

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
        }
        status = TextView(this).apply {
            text = "NEXUS GESTURE 0.2\nScanner por câmera frontal"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        }
        box.addView(status)

        fun button(label: String, action: () -> Unit) {
            box.addView(Button(this).apply {
                text = label
                setOnClickListener { action() }
            })
        }

        button("1. Ativar acessibilidade") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        button("2. Iniciar scanner") {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS), 1
                )
            } else {
                startScanner()
            }
        }
        button("Mostrar mini câmera") {
            val control = ControlService.instance
            if (control == null) {
                Toast.makeText(this, "Ative a acessibilidade primeiro", Toast.LENGTH_LONG).show()
            } else {
                control.showMiniCamera(true)
            }
        }
        button("Esconder mini câmera") {
            ControlService.instance?.showMiniCamera(false)
        }
        button("Parar scanner") {
            stopService(Intent(this, HandService::class.java))
            ControlService.instance?.showMiniCamera(false)
            status.text = "Scanner parado"
        }
        setContentView(box)
    }

    private fun startScanner() {
        val control = ControlService.instance
        if (control == null) {
            Toast.makeText(this, "Ative a acessibilidade primeiro", Toast.LENGTH_LONG).show()
            return
        }
        control.showMiniCamera(true)
        startForegroundService(Intent(this, HandService::class.java))
        status.text = "Scanner iniciado • mini câmera aberta"
        window.decorView.postDelayed({ moveTaskToBack(true) }, 700)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                startScanner()
            } else {
                Toast.makeText(this, "A permissão da câmera é necessária", Toast.LENGTH_LONG).show()
            }
        }
    }
}
