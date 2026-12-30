package com.sami.airo

import kotlin.math.abs

/** يحوّل التفاتة الرأس إلى اتجاه، ولا يقبل أمراً جديداً قبل الرجوع للوسط */
class HeadDetector {
    private var centerX = 0f
    private var centerY = 0f
    private var samples = 0
    private var armed = true
    private var pending: Direction? = null
    private var since = 0L

    fun reset() {
        samples = 0
        armed = true
        pending = null
    }

    /** yaw و pitch: موضع الأنف بالنسبة لوسط الوجه */
    fun add(yaw: Float, pitch: Float, time: Long): Direction? {
        // أول القراءات تحدد وضع الرأس الطبيعي
        if (samples < CALIBRATE) {
            centerX = (centerX * samples + yaw) / (samples + 1)
            centerY = (centerY * samples + pitch) / (samples + 1)
            samples++
            return null
        }
        val dx = (yaw - centerX) / (LIMIT_X * factor)
        val dy = (pitch - centerY) / (LIMIT_Y * factor)

        if (abs(dx) < 0.6f && abs(dy) < 0.6f) {
            armed = true
            pending = null
            centerX += (yaw - centerX) * 0.02f
            centerY += (pitch - centerY) * 0.02f
            return null
        }
        if (!armed || (abs(dx) < 1f && abs(dy) < 1f)) return null

        val direction = if (abs(dx) > abs(dy)) {
            if (dx > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0) Direction.DOWN else Direction.UP
        }
        if (direction != pending) {
            pending = direction
            since = time
            return null
        }
        if (time - since < 30) return null
        armed = false
        return direction
    }

    companion object {
        /** 1 خفيفة جداً، وكلما زاد احتاج التفاتة أكبر */
        var factor = 1f
        const val CALIBRATE = 8
        // كلما كبر الرقم احتاج التفاتة أكبر
        const val LIMIT_X = 0.035f
        const val LIMIT_Y = 0.024f
    }
}
