package com.sami.airo

import kotlin.math.abs

/** يحوّل حركة طرف السبابة إلى اتجاه */
class SwipeDetector {
    private data class Point(val x: Float, val y: Float, val time: Long)

    private val points = ArrayDeque<Point>()
    private var blockedUntil = 0L
    private var last: Direction? = null
    private var lastTime = 0L

    // عدّل هذه الأرقام لتغيير الحساسية
    private val windowMs = 300L
    private val cooldownMs = 250L
    // مدة تجاهل الحركة العكسية (رجوع الإصبع للنص)
    private val returnMs = 800L

    fun reset() = points.clear()

    fun add(x: Float, y: Float, time: Long, palm: Float): Direction? {
        // اليد البعيدة تكفيها حركة أصغر
        val minDistance = (palm * 0.6f).coerceIn(0.07f, 0.14f)
        if (time < blockedUntil) return null
        points.addLast(Point(x, y, time))
        while (time - points.first().time > windowMs) points.removeFirst()

        val dx = x - points.first().x
        val dy = y - points.first().y
        if (abs(dx) < minDistance && abs(dy) < minDistance) return null

        points.clear()
        val direction = if (abs(dx) > abs(dy)) {
            if (dx > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0) Direction.DOWN else Direction.UP
        }
        if (direction == last?.opposite() && time - lastTime < returnMs) return null

        last = direction
        lastTime = time
        blockedUntil = time + cooldownMs
        return direction
    }

    private fun Direction.opposite() = when (this) {
        Direction.UP -> Direction.DOWN
        Direction.DOWN -> Direction.UP
        Direction.LEFT -> Direction.RIGHT
        Direction.RIGHT -> Direction.LEFT
    }
}
