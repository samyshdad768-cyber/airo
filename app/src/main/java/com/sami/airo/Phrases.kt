package com.sami.airo

import android.os.SystemClock

/** توحيد الكلام: مرادفات الأوامر ومطابقة الأسماء */
object Phrases {
    fun normalize(text: String) = text.lowercase()
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
        .trim()

    private val fillers = listOf("يا", "ايرو", "لو", "سمحت", "ممكن", "ابغي", "ابغا", "ابي", "اريد", "بالله", "طيب")

    private val verbs = mapOf(
        "افتح" to listOf("افتحلي", "ادخل", "دخلني", "شغل", "شغلي", "روح", "وديني", "ودني", "خذني", "هات"),
        "ارسل" to listOf("ارسلي", "رسل", "ابعث", "ابعت", "راسل"),
        "اكتب" to listOf("اكتبلي", "سجل"),
        "اتصل" to listOf("اتصلي", "كلم", "كلملي", "دق", "رن")
    )

    /** يحذف كلمات المجاملة ويحول المرادف إلى الأمر الأساسي */
    fun canonical(heard: String): String {
        var words = heard.trim().split(Regex("\\s+"))
        while (words.size > 1 && normalize(words.first()) in fillers) words = words.drop(1)
        val first = normalize(words.first())
        val verb = verbs.entries.firstOrNull { first == it.key || first in it.value }?.key
            ?: return words.joinToString(" ")
        var rest = words.drop(1)
        // "شغل المقطع" و"روح للرئيسيه" أوامر أخرى
        if (rest.any { w -> listOf("مقطع", "فيديو", "رئيسي", "دقيق", "ثانيه", "شوي").any { it in normalize(w) } }) {
            return words.joinToString(" ")
        }
        if (verb == "افتح") {
            while (rest.size > 1 && normalize(rest.first()) in listOf("علي", "الي", "ل", "تطبيق", "برنامج")) {
                rest = rest.drop(1)
            }
        }
        return (listOf(verb) + rest).joinToString(" ")
    }

    /** الأسماء التي تطابق الكلمات المنطوقة ولو جزئياً */
    fun <T> find(said: List<String>, items: List<T>, name: (T) -> String): List<T> {
        fun plain(word: String) = normalize(word).removePrefix("ال")
        val first = normalize(said.first())
        val starts = mutableListOf(said)
        // "لأحمد" و"بأحمد"
        if ((first.startsWith("ل") || first.startsWith("ب")) && first.length > 2) {
            starts.add(listOf(first.drop(1)) + said.drop(1))
        }
        fun matches(words: List<String>, full: String): Boolean {
            val parts = full.split(Regex("\\s+")).map { plain(it) }
            var index = 0
            return words.all { word ->
                val w = plain(word)
                while (index < parts.size &&
                    !(parts[index] == w || (w.length >= 3 && parts[index].startsWith(w)))) index++
                index++ < parts.size
            }
        }
        for (words in starts) {
            val full = items.filter { normalize(name(it)) == normalize(words.joinToString(" ")) }
            if (full.isNotEmpty() && words.size > 1) return full
            val found = items.filter { matches(words, name(it)) }
            if (found.isNotEmpty()) return found
        }
        return emptyList()
    }
}

/** يسأل أي واحد تقصد وينتظر الجواب */
class Chooser(private val reply: (String) -> Unit) {
    private var names: List<String> = emptyList()
    private var action: ((Int) -> Unit)? = null
    private var asked = 0L

    fun ask(options: List<String>, pick: (Int) -> Unit) {
        if (options.size > 5) {
            reply("الأسماء كثيرة، قل الاسم أوضح")
            return
        }
        names = options
        action = pick
        asked = SystemClock.uptimeMillis()
        val numbers = listOf("الأول", "الثاني", "الثالث", "الرابع", "الخامس")
        reply("أي واحد تقصد؟ " + options.indices.joinToString("، ") { "${numbers[it]} ${options[it]}" })
    }

    fun handle(heard: String): Boolean {
        val pick = action ?: return false
        if (SystemClock.uptimeMillis() - asked > 40_000) {
            action = null
            return false
        }
        val said = Phrases.normalize(heard)
        if (said in listOf("لا", "الغي", "الغاء", "كنسل", "ولا واحد")) {
            action = null
            reply("ألغيت")
            return true
        }
        val ordinals = listOf(
            listOf("الاول", "واحد", "1"), listOf("الثاني", "التاني", "اثنين", "2"),
            listOf("الثالث", "التالت", "ثلاثه", "3"), listOf("الرابع", "اربعه", "4"),
            listOf("الخامس", "خمسه", "5")
        )
        val words = said.split(" ")
        var index = ordinals.indexOfFirst { group -> words.any { it in group } }
        if (index < 0) {
            val found = Phrases.find(words, names.indices.toList()) { names[it] }
            val exact = names.indexOfFirst { Phrases.normalize(it) == said }
            index = if (exact >= 0) exact else found.singleOrNull() ?: -1
        }
        if (index !in names.indices) return false
        action = null
        pick(index)
        return true
    }
}
