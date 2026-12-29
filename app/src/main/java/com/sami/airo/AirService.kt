package com.sami.airo

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

enum class Direction { UP, DOWN, LEFT, RIGHT }

/** ينفذ السحب على الشاشة */
class AirService : AccessibilityService() {

    companion object {
        var instance: AirService? = null
    }

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { hideCursor(); instance = null; super.onDestroy() }

    private var cursor: View? = null
    private var cursorX = 0f
    private var cursorY = 0f

    private fun screenSize(): Pair<Int, Int> {
        val manager = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= 30) {
            val bounds = manager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            manager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    /** x و y من 0 إلى 1 */
    fun moveCursor(x: Float, y: Float, progress: Float) {
        val (w, h) = screenSize()
        cursorX = (x * w).coerceIn(1f, w - 2f)
        cursorY = (y * h).coerceIn(1f, h - 2f)

        val view = cursor as? CursorView ?: CursorView(this).also {
            val params = WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= 28) {
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            getSystemService(WindowManager::class.java).addView(it, params)
            cursor = it
        }
        view.moveTo(cursorX, cursorY, progress)
    }

    fun hideCursor() {
        cursor?.let { getSystemService(WindowManager::class.java).removeView(it) }
        cursor = null
    }

    fun goHome() { performGlobalAction(GLOBAL_ACTION_HOME) }

    fun goBack() { performGlobalAction(GLOBAL_ACTION_BACK) }

    /** يضغط زر الإرسال فقط إذا كان الواتساب مفتوحاً على نفس الرسالة */
    fun pressWhatsAppSend(message: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString() ?: return false
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return false
        val entry = root.findAccessibilityNodeInfosByViewId("$pkg:id/entry").firstOrNull() ?: return false
        if (entry.text?.toString()?.trim() != message.trim()) return false
        val button = root.findAccessibilityNodeInfosByViewId("$pkg:id/send").firstOrNull() ?: return false
        return button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun showRecents() { performGlobalAction(GLOBAL_ACTION_RECENTS) }

    fun showNotifications() { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }

    /** يضغط مكان النقطة */
    fun click() {
        if (cursorX <= 0f) return
        val path = Path().apply { moveTo(cursorX, cursorY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun swipe(direction: Direction, little: Boolean = false) {
        val w = resources.displayMetrics.widthPixels.toFloat()
        val h = resources.displayMetrics.heightPixels.toFloat()
        val path = Path()
        when (direction) {
            Direction.UP -> { path.moveTo(w / 2, h * 0.70f); path.lineTo(w / 2, h * 0.30f) }
            Direction.DOWN -> { path.moveTo(w / 2, h * 0.30f); path.lineTo(w / 2, h * 0.70f) }
            Direction.LEFT -> { path.moveTo(w * 0.80f, h / 2); path.lineTo(w * 0.20f, h / 2) }
            Direction.RIGHT -> { path.moveTo(w * 0.20f, h / 2); path.lineTo(w * 0.80f, h / 2) }
        }
        // "شويه" تقصر السحبة إلى الثلث
        if (little) {
            val short = Matrix().apply { setScale(0.4f, 0.4f, w / 2, h / 2) }
            path.transform(short)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 180)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
