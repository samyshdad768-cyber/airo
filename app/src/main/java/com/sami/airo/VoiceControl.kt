package com.sami.airo

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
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
    private val chooser = Chooser { reply(it) }
    private val media = MediaCommands(context) { reply(it) }
    private val calls = PhoneCalls(context, chooser) { reply(it) }
    private val whatsApp = WhatsApp(context, chooser) { reply(it) }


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

    fun announce(text: String) = reply(text)

    private fun reply(text: String) {
        say(text)
        speak(text)
    }

    // المايك يبقى مفتوحاً حتى يقال "خلاص" أو ترفع 👍 مرة ثانية
    private var active = false
    private var failures = 0
    private val resume: Runnable = object : Runnable {
        override fun run() {
            if (!active || released || !CameraService.running) return
            // لا يسمع وهو يتكلم حتى لا يسمع نفسه
            if (ready && tts.isSpeaking) handler.postDelayed(this, 300)
            else if (recognizer == null) start()
        }
    }

    fun listen() {
        if (active) {
            stop()
            reply("قفلت المايك")
            return
        }
        active = true
        failures = 0
        speak("تفضل") { resume.run() }
    }

    private fun stop() {
        active = false
        handler.removeCallbacks(resume)
        close()
    }

    private fun again() {
        handler.removeCallbacks(resume)
        handler.postDelayed(resume, 500)
    }

    fun release() {
        released = true
        stop()
        tts.shutdown()
    }

    private fun start() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            active = false
            say("خدمة التعرف على الصوت غير موجودة في الجوال")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    close()
                    failures = 0
                    if (!heard.isNullOrEmpty()) run(heard)
                    again()
                }
                override fun onError(error: Int) {
                    close()
                    val silent = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    // السكوت ليس خطأ. الأخطاء المتكررة تقفل المايك
                    if (!silent && ++failures >= 4) {
                        active = false
                        say("وقف المايك (خطأ $error)")
                    } else again()
                }
                override fun onReadyForSpeech(params: Bundle?) { CameraService.error = "الصوت: 🎤 أسمعك" }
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

    private fun run(options: List<String>) {
        val air = AirService.instance ?: return
        val heard = Phrases.canonical(options.first())
        val words = normalize(heard)
        say(heard)
        val audio = context.getSystemService(AudioManager::class.java)
        fun volume(direction: Int) = repeat(2) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
        val openWord = listOf("افتح", "شغل", "روح").firstOrNull { words.startsWith(it) }
        if (words == "خلاص" || words == "اسكت" || "المايك" in words) {
            stop()
            reply("قفلت المايك")
            return
        }
        if (chooser.handle(heard)) return
        if (calls.handle(air, heard)) return
        if (whatsApp.handle(air, heard)) return
        if (media.handle(air, heard)) return
        // الكلام الطويل ليس أمراً (مثل صوت مقطع تشاهده)
        val count = heard.trim().split(" ").size
        if (count > 4) return
        when {
            "الراس" in words -> {
                val off = "وقف" in words || "قفل" in words || "اقفل" in words
                CameraService.headOn = !off
                reply(if (off) "قفلت الرأس" else "شغلت الرأس")
            }
            "القائمه" in words || "المفتوحه" in words -> air.showRecents()
            "الاشعارات" in words -> air.showNotifications()
            "ارفعالصوت" in words || "علالصوت" in words || "علالصوت" in words -> volume(AudioManager.ADJUST_RAISE)
            "وطالصوت" in words || "وطيالصوت" in words || "اخفضالصوت" in words || "قصرالصوت" in words ->
                volume(AudioManager.ADJUST_LOWER)
            words.startsWith("وقف") || "شغلالمقطع" in words -> {
                val key = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            }
            openWord != null -> open(air, options.map { normalize(Phrases.canonical(it)).removePrefix(openWord) })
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
            // اسم تطبيق بدون كلمة افتح
            else -> if (count <= 2) open(air, options.map { normalize(it) }, true)
        }
    }

    private val aliases = mapOf(
        "واتساب" to "whatsapp", "واتس" to "whatsapp", "يوتيوب" to "youtube",
        "تيكتوك" to "tiktok", "سنابشات" to "snapchat", "سناب" to "snapchat",
        "انستقرام" to "instagram", "انستا" to "instagram", "قوقل" to "google", "كروم" to "chrome",
        "الكاميرا" to "camera", "الاعدادات" to "settings", "تلجرام" to "telegram",
        "فيسبوك" to "facebook", "تويتر" to "x", "الاستوديو" to "gallery", "الصور" to "photos",
        "الخرائط" to "maps", "الساعه" to "clock", "الحاسبه" to "calculator",
        "الرسائل" to "messaging", "الهاتف" to "phone", "المتجر" to "playstore"
    )

    /** عدد الحروف المختلفة بين كلمتين */
    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) {
                next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            row = next
        }
        return row[b.length]
    }

    /** الحروف الساكنة فقط، لمقارنة النطق العربي بالاسم الإنجليزي */
    private fun sounds(text: String): String {
        val arabic = mapOf(
            'ب' to "b", 'ت' to "t", 'ط' to "t", 'ث' to "t", 'ج' to "j", 'د' to "d", 'ض' to "d",
            'ر' to "r", 'ز' to "z", 'س' to "s", 'ص' to "s", 'ش' to "s", 'غ' to "g", 'ق' to "k",
            'ك' to "k", 'ف' to "f", 'ل' to "l", 'م' to "m", 'ن' to "n", 'خ' to "k"
        )
        val latin = text.lowercase().replace("ph", "f").replace("sh", "s").replace("ch", "s")
        return latin.map { c ->
            arabic[c] ?: when (c) {
                'c', 'q' -> "k"
                'p' -> "b"
                'v' -> "f"
                'x' -> "ks"
                in "bdfgjklmnrstz" -> c.toString()
                else -> ""
            }
        }.joinToString("")
    }

    /** كلما صغر الرقم كان الاسم أقرب، و null يعني لا تشابه */
    private fun score(said: String, label: String): Int? {
        if (said.length < 2 || label.isEmpty()) return null
        val names = mutableListOf(said, said.removePrefix("ال"))
        aliases.forEach { (arabic, english) ->
            val allowed = if (arabic.length >= 4) 2 else 0
            if (names.take(2).any { distance(it, arabic) <= allowed }) names.add(english)
        }
        if (names.any { it == label }) return 0
        if (names.any { it.length >= 3 && it in label }) return 1
        if (said.length >= 4 && distance(said, label) <= 2) return 2
        val heard = sounds(said.removePrefix("ال"))
        val name = sounds(label)
        if (heard.length >= 3 && name.isNotEmpty() && distance(heard, name) <= 1) return 3
        return null
    }

    private fun open(air: AirService, names: List<String>, quiet: Boolean = false) {
        val manager = context.packageManager
        val launchers = manager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val apps = launchers.map { normalize(it.loadLabel(manager).toString()) to it.activityInfo.packageName }
        val match = names.flatMap { said ->
            apps.mapNotNull { app -> score(said, app.first)?.let { it to app.second } }
        }.minByOrNull { it.first }
        val intent = match?.let { manager.getLaunchIntentForPackage(it.second) }
        if (intent == null) {
            if (!quiet) reply("ما فهمت، أعد")
        } else {
            speak("أبشر")
            air.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
