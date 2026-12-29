package com.sami.airo

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings

/** أوامر المقاطع: الذهاب لدقيقة، التقديم والترجيع، وتغيير المقطع */
class MediaCommands(private val context: Context, private val reply: (String) -> Unit) {

    fun handle(air: AirService, heard: String): Boolean {
        val words = heard.trim().split(Regex("\\s+")).map { Phrases.normalize(digits(it)) }
        if (words.size > 7) return false
        val text = words.joinToString(" ")
        fun has(vararg parts: String) = parts.any { it in text }

        val video = has("مقطع", "فيديو")
        val back = has("رجع", "ارجع", "ورا", "السابق", "اللي قبل", "الي قبل")
        val forward = has("قدم", "قدام")
        val time = has("دقيق", "ثاني")
        val little = has("شويه", "شوي")

        when {
            // اسحب = تمرير الشاشة
            has("اسحب", "مرر", "انزل", "اطلع") -> {
                val direction = when {
                    has("يمين") -> Direction.RIGHT
                    has("يسار", "شمال") -> Direction.LEFT
                    has("تحت ورا", "للسابق", "اطلع") -> Direction.DOWN
                    else -> Direction.UP
                }
                air.swipe(direction, little)
            }
            // "الدقيقه 5" موضع محدد
            has("الدقيقه", "للدقيقه", "دقيقه رقم") -> {
                val seconds = seconds(words, true) ?: return false
                control(air) { it.transportControls.seekTo(seconds * 1000L) }
            }
            (forward || back) && (time || little) -> {
                val amount = if (time) seconds(words, false) ?: 10 else 10
                val delta = (if (back) -1 else 1) * amount * 1000L
                control(air) {
                    val state = it.playbackState
                    var position = state?.position ?: 0L
                    if (state?.state == PlaybackState.STATE_PLAYING) {
                        position += SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
                    }
                    it.transportControls.seekTo(maxOf(0L, position + delta))
                }
            }
            has("التالي", "اللي بعد", "الي بعد") || (video && has("غير", "بدل")) -> change(air, true)
            video && back -> change(air, false)
            else -> return false
        }
        return true
    }

    private fun change(air: AirService, next: Boolean) {
        val player = runCatching { player() }.getOrNull()
        val action = if (next) PlaybackState.ACTION_SKIP_TO_NEXT else PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (player != null && (player.playbackState?.actions ?: 0L) and action != 0L) {
            if (next) player.transportControls.skipToNext() else player.transportControls.skipToPrevious()
        } else {
            // تيك توك والمقاطع القصيرة تتغير بالسحب
            air.swipe(if (next) Direction.UP else Direction.DOWN)
        }
    }

    private fun player(): MediaController? {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        val list = manager.getActiveSessions(ComponentName(context, MediaListener::class.java))
        return list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull()
    }

    private fun control(air: AirService, action: (MediaController) -> Unit) {
        try {
            val player = player()
            if (player == null) reply("ما فيه مقطع شغال") else action(player)
        } catch (e: SecurityException) {
            reply("فعّل Airo في الوصول إلى الإشعارات")
            air.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun digits(word: String) = word.map { c ->
        if (c in '\u0660'..'\u0669') '0' + (c - '\u0660') else c
    }.joinToString("")

    private val numbers = mapOf(
        "واحد" to 1, "الاولي" to 1, "دقيقتين" to 2, "اثنين" to 2, "الثانيه" to 2, "ثلاث" to 3,
        "ثلاثه" to 3, "الثالثه" to 3, "اربع" to 4, "اربعه" to 4, "الرابعه" to 4, "خمس" to 5,
        "خمسه" to 5, "الخامسه" to 5, "ست" to 6, "سته" to 6, "سبع" to 7, "سبعه" to 7,
        "ثمان" to 8, "ثمانيه" to 8, "تسع" to 9, "تسعه" to 9, "عشر" to 10, "عشره" to 10,
        "عشرين" to 20, "ثلاثين" to 30, "اربعين" to 40, "خمسين" to 50
    )

    /** يحول "5 و30 ثانيه" أو "دقيقتين" إلى ثوان */
    private fun seconds(words: List<String>, position: Boolean): Int? {
        fun value(word: String): Int? {
            val w = word.removePrefix("و")
            if (":" in w) {
                val parts = w.split(":").mapNotNull { it.toIntOrNull() }
                if (parts.size == 2) return null
            }
            return w.toIntOrNull() ?: numbers[w] ?: numbers[word]
        }
        words.firstOrNull { ":" in it }?.let { clock ->
            val parts = clock.split(":").mapNotNull { it.toIntOrNull() }
            if (parts.size == 2) return parts[0] * 60 + parts[1]
        }
        val values = words.mapNotNull { value(it) }
        val minutes = position || words.any { "دقيق" in it }
        if (values.isEmpty()) {
            return when {
                words.any { it == "دقيقتين" } -> 120
                !position && words.any { "دقيقه" in it } -> 60
                else -> null
            }
        }
        if (!minutes) return values.sum()
        return values.first() * 60 + values.drop(1).sum()
    }
}
