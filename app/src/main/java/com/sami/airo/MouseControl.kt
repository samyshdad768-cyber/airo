package com.sami.airo

import kotlin.math.hypot

/** يحرك المؤشر ويكتشف الضغطتين */
class MouseControl {
    var x = 0.5f
        private set
    var y = 0.5f
        private set
    var visible = false
        private set

    private var pinched = false
    private var firstPinch = 0L

    fun hide() {
        visible = false
        pinched = false
        firstPinch = 0L
    }

    /** ترجع true عند اكتمال ضغطتين */
    fun update(tipX: Float, tipY: Float, pinch: Float, time: Long): Boolean {
        // المؤشر يثبت أثناء اقتراب الإبهام حتى لا يزيح عن الهدف
        val waiting = firstPinch != 0L && time - firstPinch < DOUBLE_MS
        if (!visible || (pinch > NEAR && !(waiting && pinch < OPEN_WIDE))) {
            // وسط الصورة يغطي الشاشة كاملة
            val targetX = ((tipX - 0.2f) / 0.6f).coerceIn(0f, 1f)
            val targetY = ((tipY - 0.2f) / 0.5f).coerceIn(0f, 1f)
            val moved = hypot(targetX - x, targetY - y)
            val alpha = if (visible) (0.25f + moved * 12f).coerceAtMost(1f) else 1f
            x += (targetX - x) * alpha
            y += (targetY - y) * alpha
            visible = true
        }

        if (!pinched && pinch < CLOSED) {
            pinched = true
            if (firstPinch != 0L && time - firstPinch < DOUBLE_MS) {
                firstPinch = 0L
                return true
            }
            firstPinch = time
        } else if (pinched && pinch > OPEN) {
            pinched = false
        }
        return false
    }

    companion object {
        const val CLOSED = 0.30f
        const val OPEN = 0.45f
        const val NEAR = 0.45f
        const val OPEN_WIDE = 0.6f
        const val DOUBLE_MS = 900L
    }
}
