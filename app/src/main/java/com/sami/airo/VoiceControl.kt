package com.sami.airo

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast

/** يسمع أمراً واحداً ثم يقفل المايك. تُستدعى من الخيط الرئيسي */
class VoiceControl(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    private var deadline = 0L

    fun listen() {
        if (recognizer != null) return
        deadline = SystemClock.uptimeMillis() + 12_000
        start()
    }

    private fun start() {
        if (recognizer != null) return
        CameraService.error = ""
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            say("خدمة التعرف على الصوت غير موجودة في الجوال")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            // ينتظر أطول قبل أن يعتبر الكلام منتهياً (بعض الجوالات تتجاهلها)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = say("🎤 أسمعك")
                override fun onResults(results: Bundle) {
                    val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    close()
                    if (heard != null) run(heard)
                }
                override fun onError(error: Int) {
                    close()
                    val silent = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    // لم يسمع شيئاً بعد: يعيد الاستماع حتى تنتهي المهلة
                    if (silent && CameraService.running && SystemClock.uptimeMillis() < deadline) start()
                    else say("ما سمعت زين ($error)")
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(intent)
        }
    }

    fun close() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun say(text: String) {
        CameraService.error = "الصوت: $text"
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private fun normalize(text: String) = text.lowercase()
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه')
        .replace(" ", "")

    private fun run(heard: String) {
        val air = AirService.instance ?: return
        val words = normalize(heard)
        say(heard)
        when {
            words.startsWith("افتح") -> open(air, words.removePrefix("افتح"))
            "الرئيسي" in words -> air.goHome()
            "ارجع" in words || "رجوع" in words -> air.goBack()
            "اضغط" in words -> air.click()
            "فوق" in words -> air.swipe(Direction.UP)
            "تحت" in words -> air.swipe(Direction.DOWN)
            "يمين" in words -> air.swipe(Direction.RIGHT)
            "شمال" in words || "يسار" in words -> air.swipe(Direction.LEFT)
        }
    }

    private fun open(air: AirService, name: String) {
        if (name.isEmpty()) return
        val aliases = mapOf(
            "واتساب" to "whatsapp", "واتس" to "whatsapp", "يوتيوب" to "youtube",
            "تيكتوك" to "tiktok", "سناب" to "snapchat", "انستقرام" to "instagram",
            "انستا" to "instagram", "قوقل" to "google", "كروم" to "chrome",
            "الكاميرا" to "camera", "الاعدادات" to "settings", "تلجرام" to "telegram",
            "فيسبوك" to "facebook"
        )
        val wanted = listOfNotNull(name, name.removePrefix("ال"), aliases[name])
        val manager = context.packageManager
        val launchers = manager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val apps = launchers.map { normalize(it.loadLabel(manager).toString()) to it.activityInfo.packageName }
        // التطابق الكامل أولاً ثم الجزئي
        val match = apps.firstOrNull { app -> app.first in wanted }
            ?: apps.firstOrNull { app -> wanted.any { it.length > 2 && it in app.first } }
        val intent = match?.let { manager.getLaunchIntentForPackage(it.second) }
        if (intent == null) say("ما لقيت التطبيق")
        else air.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
