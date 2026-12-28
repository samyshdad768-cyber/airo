package com.sami.airo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** النقطة البيضاء */
class CursorView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val radius = 9 * resources.displayMetrics.density
    private var px = 0f
    private var py = 0f

    fun moveTo(x: Float, y: Float) {
        px = x
        py = y
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = Color.DKGRAY
        canvas.drawCircle(px, py, radius, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(px, py, radius * 0.75f, paint)
    }
}
