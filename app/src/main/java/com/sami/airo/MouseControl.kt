package com.sami.airo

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
        if (!visible || (pinch > NEAR && !waiting)) {
            // وسط الصورة يغطي الشاشة كاملة
            val targetX = ((tipX - 0.2f) / 0.6f).coerceIn(0f, 1f)
            val targetY = ((tipY - 0.2f) / 0.5f).coerceIn(0f, 1f)
            x = if (visible) x + (targetX - x) * SMOOTH else targetX
            y = if (visible) y + (targetY - y) * SMOOTH else targetY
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
        const val NEAR = 0.65f
        const val DOUBLE_MS = 900L
        const val SMOOTH = 0.4f
    }
}
