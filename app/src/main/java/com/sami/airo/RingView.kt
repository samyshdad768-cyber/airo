package com.sami.airo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.View
import kotlin.math.min

/** الحلقات الذهبية وفي وسطها السبابة */
class RingView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val gold = Color.parseColor("#D9BC82")

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) * 0.95f

        fun ring(scale: Float, alpha: Int, stroke: Float, dashed: Boolean = false) {
            paint.color = gold
            paint.alpha = alpha
            paint.strokeWidth = stroke
            paint.pathEffect = if (dashed) DashPathEffect(floatArrayOf(2f, r * 0.06f), 0f) else null
            canvas.drawCircle(cx, cy, r * scale, paint)
        }
        ring(1f, 50, 3f)
        ring(0.84f, 110, 8f, true)
        ring(0.68f, 80, 3f)

        paint.pathEffect = null
        paint.color = Color.parseColor("#F3DFB0")
        paint.strokeWidth = r * 0.11f
        canvas.drawLine(cx, cy + r * 0.28f, cx, cy - r * 0.22f, paint)
        paint.strokeWidth = r * 0.03f
        canvas.drawLine(cx - r * 0.14f, cy - r * 0.34f, cx, cy - r * 0.46f, paint)
        canvas.drawLine(cx + r * 0.14f, cy - r * 0.34f, cx, cy - r * 0.46f, paint)
    }
}
