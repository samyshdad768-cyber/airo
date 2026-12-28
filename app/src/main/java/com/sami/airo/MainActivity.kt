package com.sami.airo

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private val gold = Color.parseColor("#D9BC82")
    private lateinit var toggle: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.parseColor("#0B0D17"))
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        root.addView(text("AIRO", 40f, gold).apply { letterSpacing = 0.25f })
        root.addView(text("حرّك سبابتك أمام الكاميرا", 18f, Color.parseColor("#F4EFE6")))
        toggle = goldButton("تفعيل التحكم") { onToggle() }
        root.addView(toggle, spaced())
        root.addView(goldButton("إعدادات إمكانية الوصول") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, spaced())
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        updateToggle(CameraService.running)
    }

    private fun onToggle() {
        val service = Intent(this, CameraService::class.java)
        if (CameraService.running) {
            stopService(service)
            updateToggle(false)
            return
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            val permissions = mutableListOf(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(permissions.toTypedArray(), 1)
            return
        }
        if (AirService.instance == null) {
            Toast.makeText(this, "فعّل Airo من إعدادات إمكانية الوصول أولاً", Toast.LENGTH_LONG).show()
            return
        }
        ContextCompat.startForegroundService(this, service)
        updateToggle(true)
    }

    private fun updateToggle(on: Boolean) {
        toggle.text = if (on) "إيقاف التحكم" else "تفعيل التحكم"
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun goldButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 18f
        setTextColor(Color.parseColor("#15120B"))
        background = GradientDrawable().apply {
            setColor(gold)
            cornerRadius = dp(30).toFloat()
        }
        setOnClickListener { action() }
    }

    private fun spaced() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(60)
    ).apply { topMargin = dp(24) }
}
