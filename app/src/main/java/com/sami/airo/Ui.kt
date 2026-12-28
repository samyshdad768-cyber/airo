package com.sami.airo

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

val GOLD = Color.parseColor("#D9BC82")
val CREAM = Color.parseColor("#F4EFE6")
val MUTED = Color.parseColor("#B9B5AD")
val NIGHT = Color.parseColor("#0B0D17")

fun Activity.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

fun Activity.column() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    layoutDirection = View.LAYOUT_DIRECTION_RTL
    setPadding(dp(24), dp(24), dp(24), dp(24))
}

fun Activity.label(value: String, size: Float, color: Int) = TextView(this).apply {
    text = value
    textSize = size
    setTextColor(color)
    gravity = Gravity.CENTER
    setPadding(0, dp(6), 0, dp(6))
}

fun Activity.pill(value: String, filled: Boolean, action: () -> Unit) = Button(this).apply {
    text = value
    textSize = 17f
    isAllCaps = false
    setTextColor(if (filled) Color.parseColor("#15120B") else GOLD)
    background = GradientDrawable().apply {
        cornerRadius = dp(30).toFloat()
        if (filled) setColor(GOLD) else setStroke(dp(1), GOLD)
    }
    setOnClickListener { action() }
}

fun Activity.wide(height: Int = 56, top: Int = 14) = LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT, dp(height)
).apply { topMargin = dp(top) }
