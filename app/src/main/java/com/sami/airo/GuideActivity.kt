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
        root.addView(label("ارفع يدك أمام الكاميرا الأمامية", 15f, MUTED))

        listOf(
            "✌️" to "إصبعان نصف ثانية: تظهر النقطة، وتبقى حتى ترفعهما مرة ثانية",
            "☝" to "والنقطة مفتوحة: السبابة تحركها",
            "⏺" to "ثبّت النقطة على الشيء ثانية: ضغط وفتح",
            "✋" to "كف ثابت ثانيتين: يشغل أو يقفل تحكم الرأس",
            "🙂 ↔ ↕" to "لفتة رأس خفيفة: تمرير، ثم ارجع للوسط",
            "👍" to "إبهام لأعلى ثانية: يفتح المايك ويبقى مفتوحاً، وتقفله بنفس الحركة أو بقول خلاص، وقل: فوق، تحت، ارجع، الرئيسية، اضغط، افتح واتساب، افتح القائمة، ارفع الصوت، وقف، افتح محادثة أحمد، أرسل لأحمد أنا جاي، ثم: أرسل، اتصل بأحمد ثم: نعم، روح للدقيقة 5، قدم شوية، ارجع دقيقة، غير المقطع، اسحب شوية",
            "✋✊✋✊" to "افتح واقفل يدك مرتين: الصفحة الرئيسية",
            "☝ ↕" to "والنقطة مقفلة: إصبع واحد للأعلى أو الأسفل يمرر",
            "☝ ↔" to "والنقطة مقفلة: إصبع واحد لليمين أو اليسار ينقلك"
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
        root.addView(label("في التمرير: حرّك بسرعة ثم ارجع براحتك، الرجوع لا يُحسب أمراً", 14f, MUTED))
        root.addView(pill("فهمت", true) { finish() }, wide(56, 16))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(NIGHT)
            addView(root)
        })
    }
}
