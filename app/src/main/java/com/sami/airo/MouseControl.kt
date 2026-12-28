package com.sami.airo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/** مرشح يثبت النقطة عند السكون ويسرعها عند الحركة */
private class OneEuro {
    private var value = 0f
    private var speed = 0f

    fun reset(start: Float) { value = start; speed = 0f }

    fun filter(target: Float, dt: Float): Float {
        fun alpha(cutoff: Float) = 1f / (1f + (1f / (2f * PI.toFloat() * cutoff)) / dt)
        speed += alpha(1f) * ((target - value) / dt - speed)
        value += alpha(1.2f + 6f * abs(speed)) * (target - value)
        return value
    }
}

/** يحرك المؤشر ويضغط عند تثبيته */
class MouseControl {
    var x = 0.5f
        private set
    var y = 0.5f
        private set
    /** اكتمال دائرة الضغط من 0 إلى 1 */
    var progress = 0f
        private set
    var visible = false
        private set

    private val filterX = OneEuro()
    private val filterY = OneEuro()
    private var lastTime = 0L
    private var anchorX = 0f
    private var anchorY = 0f
    private var anchorTime = 0L
    private var armed = false

    fun hide() {
        visible = false
        progress = 0f
    }

    /** ترجع true عند اكتمال التثبيت */
    fun update(tipX: Float, tipY: Float, time: Long): Boolean {
        // وسط الصورة يغطي الشاشة كاملة
        val targetX = ((tipX - 0.2f) / 0.6f).coerceIn(0f, 1f)
        val targetY = ((tipY - 0.2f) / 0.5f).coerceIn(0f, 1f)

        if (!visible) {
            visible = true
            armed = false
            x = targetX
            y = targetY
            filterX.reset(x)
            filterY.reset(y)
            anchorX = x
            anchorY = y
            anchorTime = time
        } else {
            val dt = ((time - lastTime) / 1000f).coerceIn(0.01f, 0.1f)
            x = filterX.filter(targetX, dt)
            y = filterY.filter(targetY, dt)
        }
        lastTime = time

        // لا يضغط مرة ثانية إلا بعد تحريك النقطة
        if (hypot(x - anchorX, y - anchorY) > if (armed) STILL else MOVE) {
            anchorX = x
            anchorY = y
            anchorTime = time
            armed = true
        }
        progress = if (armed) ((time - anchorTime - WAIT_MS) / HOLD_MS).coerceIn(0f, 1f) else 0f
        if (progress < 1f) return false
        armed = false
        progress = 0f
        return true
    }

    companion object {
        const val STILL = 0.03f
        const val MOVE = 0.06f
        const val WAIT_MS = 300L
        const val HOLD_MS = 800f
    }
}
