package com.sami.airo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.abs
import kotlin.math.exp

/** النقطة البيضاء، تنزلق بسلاسة بين قراءات الكاميرا */
class CursorView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val radius = 9 * density
    private var px = -100f
    private var py = -100f
    private var tx = -100f
    private var ty = -100f
    private var progress = 0f
    private var last = 0L

    fun moveTo(x: Float, y: Float, ring: Float) {
        if (px < 0f) { px = x; py = y }
        tx = x
        ty = y
        progress = ring
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val step = 1f - exp(-(now - last).coerceAtMost(50L) / 35f)
        last = now
        px += (tx - px) * step
        py += (ty - py) * step

        paint.style = Paint.Style.FILL
        paint.color = Color.DKGRAY
        canvas.drawCircle(px, py, radius, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(px, py, radius * 0.75f, paint)

        if (progress > 0f) {
            val r = radius * 2.2f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4 * density
            paint.color = GOLD
            canvas.drawArc(px - r, py - r, px + r, py + r, -90f, 360f * progress, false, paint)
        }
        if (abs(tx - px) > 0.5f || abs(ty - py) > 0.5f) postInvalidateOnAnimation()
    }
}
