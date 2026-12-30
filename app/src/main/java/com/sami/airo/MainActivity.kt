package com.sami.airo

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import android.widget.ScrollView
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var toggle: Button
    private lateinit var status: TextView
    private lateinit var headButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            fun yes(ok: Boolean) = if (ok) "✅" else "❌"
            fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
            val version = packageManager.getPackageInfo(packageName, 0).versionName
            @Suppress("DEPRECATION")
            val build = packageManager.getPackageInfo(packageName, 0).versionCode
            status.text = "نسخة $version ($build)\n" +
                "إمكانية الوصول ${yes(AirService.instance != null)}  التحكم ${yes(CameraService.running)}\n" +
                "الكاميرا ${yes(granted(Manifest.permission.CAMERA))}  المايك ${yes(granted(Manifest.permission.RECORD_AUDIO))}\n" +
                "الصور: ${CameraService.frames}  |  يشوف: ${CameraService.seen}\n" +
                CameraService.error
            val headText = if (CameraService.running && CameraService.headOn) "شغال" else "مقفول"
            headButton.text = "تحكم الرأس: $headText"
            handler.postDelayed(this, 300)
        }
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = column().apply { setBackgroundColor(NIGHT) }
        root.addView(label("AIRO", 36f, GOLD).apply { letterSpacing = 0.25f })
        root.addView(label("إشارة واحدة تكفي", 24f, CREAM))
        root.addView(label("حرّك سبابتك أمام الكاميرا", 15f, MUTED))
        root.addView(RingView(this), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(190)))
        toggle = pill("تفعيل التحكم", true) { onToggle() }
        root.addView(toggle, wide(60))
        headButton = pill("تحكم الرأس: مقفول", false) {
            if (CameraService.running) CameraService.headOn = !CameraService.headOn
            else Toast.makeText(this, "فعّل التحكم أولاً", Toast.LENGTH_SHORT).show()
        }
        root.addView(headButton, wide())
        val levels = listOf(1f to "خفيفة جداً", 1.6f to "متوسطة", 2.4f to "ثقيلة")
        val saved = getSharedPreferences("airo", MODE_PRIVATE)
        HeadDetector.factor = saved.getFloat("headFactor", 1f)
        fun levelName() = "لفتة الرأس: " +
            (levels.firstOrNull { it.first == HeadDetector.factor }?.second ?: levels[0].second)
        lateinit var levelButton: Button
        levelButton = pill(levelName(), false) {
            val next = (levels.indexOfFirst { it.first == HeadDetector.factor } + 1) % levels.size
            HeadDetector.factor = levels[next].first
            saved.edit().putFloat("headFactor", HeadDetector.factor).apply()
            levelButton.text = levelName()
        }
        root.addView(levelButton, wide())
        root.addView(pill("إذن التحكم بالمقاطع", false) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }, wide())
        root.addView(pill("دليل الحركات", false) { openGuide() }, wide())
        root.addView(pill("إعدادات إمكانية الوصول", false) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, wide())
        status = label("", 13f, CREAM)
        root.addView(status)
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(NIGHT)
            addView(root)
        })

        // يعرض الدليل في أول تشغيل
        val prefs = getSharedPreferences("airo", MODE_PRIVATE)
        if (!prefs.getBoolean("guideShown", false)) {
            prefs.edit().putBoolean("guideShown", true).apply()
            openGuide()
        }
    }

    private fun openGuide() = startActivity(Intent(this, GuideActivity::class.java))

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) onToggle()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
        updateToggle(CameraService.running)
    }

    private fun onToggle() {
        val service = Intent(this, CameraService::class.java)
        if (CameraService.running) {
            stopService(service)
            updateToggle(false)
            return
        }
        val prefs = getSharedPreferences("airo", MODE_PRIVATE)
        val askMic = !prefs.getBoolean("micAsked", false) &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        val askContacts = !prefs.getBoolean("contactsAsked", false) &&
            checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        val askCall = !prefs.getBoolean("callAsked", false) &&
            checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
        if (askCall || askMic || askContacts || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("micAsked", true).putBoolean("contactsAsked", true).putBoolean("callAsked", true).apply()
            val permissions = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE)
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
}
