package com.sami.airo

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** يسمع أمراً واحداً ثم يقفل المايك. تُستدعى من الخيط الرئيسي */
class VoiceControl(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    private var deadline = 0L

    private val handler = Handler(Looper.getMainLooper())
    private var ready = false
    private var released = false
    private var pending: (() -> Unit)? = null
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = tts.setLanguage(Locale("ar")) >= TextToSpeech.LANG_AVAILABLE
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { handler.post { finished() } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { handler.post { finished() } }
                })
            }
        }
    }

    private fun finished() {
        val next = pending
        pending = null
        if (!released) next?.invoke()
    }

    /** ينطق الجملة ثم ينفذ ما بعدها */
    private fun speak(text: String, then: (() -> Unit)? = null) {
        pending = then
        if (!ready || tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "airo") == TextToSpeech.ERROR) finished()
    }

    private fun reply(text: String) {
        say(text)
        speak(text)
    }

    fun listen() {
        if (recognizer != null || pending != null) return
        // يبدأ الاستماع بعد انتهاء كلامه حتى لا يسمع نفسه
        speak("تفضل") {
            deadline = SystemClock.uptimeMillis() + 12_000
            start()
        }
    }

    fun release() {
        released = true
        close()
        tts.shutdown()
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
                    else {
                        say("ما سمعت زين ($error)")
                        speak("ما سمعتك زين")
                    }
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
            "السلام" in words -> reply("وعليكم السلام ورحمة الله")
            "كيفحالك" in words || "كيفك" in words -> reply("الحمد لله بخير، وأنت كيف حالك؟")
            "اسمك" in words || "منانت" in words || "مينانت" in words -> reply("أنا إيرو، أساعدك تتحكم بجوالك")
            "شكرا" in words -> reply("العفو، في خدمتك")
            "الساعه" in words -> reply("الساعة " + SimpleDateFormat("h:mm a", Locale("ar")).format(Date()))
            "بطاري" in words -> {
                val battery = context.getSystemService(BatteryManager::class.java)
                reply("البطارية ${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} بالمئة")
            }
            "الرئيسي" in words -> air.goHome()
            "ارجع" in words || "رجوع" in words -> air.goBack()
            "اضغط" in words -> air.click()
            "فوق" in words -> air.swipe(Direction.UP)
            "تحت" in words -> air.swipe(Direction.DOWN)
            "يمين" in words -> air.swipe(Direction.RIGHT)
            "شمال" in words || "يسار" in words -> air.swipe(Direction.LEFT)
            else -> reply("ما فهمت الأمر")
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
        if (intent == null) reply("ما لقيت التطبيق")
        else {
            speak("أبشر")
            air.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
