package com.sami.airo

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

enum class Direction { UP, DOWN, LEFT, RIGHT }

/** ينفذ السحب على الشاشة */
class AirService : AccessibilityService() {

    companion object {
        var instance: AirService? = null
    }

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun swipe(direction: Direction) {
        val w = resources.displayMetrics.widthPixels.toFloat()
        val h = resources.displayMetrics.heightPixels.toFloat()
        val path = Path()
        when (direction) {
            Direction.UP -> { path.moveTo(w / 2, h * 0.70f); path.lineTo(w / 2, h * 0.30f) }
            Direction.DOWN -> { path.moveTo(w / 2, h * 0.30f); path.lineTo(w / 2, h * 0.70f) }
            Direction.LEFT -> { path.moveTo(w * 0.80f, h / 2); path.lineTo(w * 0.20f, h / 2) }
            Direction.RIGHT -> { path.moveTo(w * 0.20f, h / 2); path.lineTo(w * 0.80f, h / 2) }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 250)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
