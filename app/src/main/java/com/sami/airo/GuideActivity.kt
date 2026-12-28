package com.sami.airo

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.widget.ScrollView

/** شاشة تشرح الحركات */
class GuideActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = column()
        root.addView(label("دليل الحركات", 26f, GOLD))
        root.addView(label("ارفع سبابتك أمام الكاميرا الأمامية ثم حرّكها", 15f, MUTED))

        listOf(
            "↑" to "للأعلى: سحب لأعلى (المقطع التالي)",
            "↓" to "للأسفل: سحب لأسفل (المقطع السابق)",
            "←" to "لليسار: سحب لليسار",
            "→" to "لليمين: سحب لليمين"
        ).forEach { (arrow, text) ->
            val card = column().apply {
                background = GradientDrawable().apply {
                    setColor(0xFF161A2B.toInt())
                    cornerRadius = dp(22).toFloat()
                }
                setPadding(dp(16), dp(10), dp(16), dp(10))
            }
            card.addView(label(arrow, 34f, GOLD))
            card.addView(label(text, 16f, CREAM))
            root.addView(card, wide(120, 12))
        }
        root.addView(label("حرّك بسرعة ثم ارجع للوسط براحتك، الرجوع لا يُحسب أمراً", 14f, MUTED))
        root.addView(pill("فهمت", true) { finish() }, wide(56, 16))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(NIGHT)
            addView(root)
        })
    }
}
