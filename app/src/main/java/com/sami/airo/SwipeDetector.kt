package com.sami.airo

import kotlin.math.abs

/** يحوّل حركة طرف السبابة إلى اتجاه */
class SwipeDetector {
    private data class Point(val x: Float, val y: Float, val time: Long)

    private val points = ArrayDeque<Point>()
    private var blockedUntil = 0L

    // عدّل هذه الأرقام لتغيير الحساسية
    private val minDistance = 0.18f
    private val windowMs = 400L
    private val cooldownMs = 900L

    fun reset() = points.clear()

    fun add(x: Float, y: Float, time: Long): Direction? {
        if (time < blockedUntil) return null
        points.addLast(Point(x, y, time))
        while (time - points.first().time > windowMs) points.removeFirst()

        val dx = x - points.first().x
        val dy = y - points.first().y
        if (abs(dx) < minDistance && abs(dy) < minDistance) return null

        points.clear()
        blockedUntil = time + cooldownMs
        return if (abs(dx) > abs(dy)) {
            if (dx > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0) Direction.DOWN else Direction.UP
        }
    }
}
