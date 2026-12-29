package com.sami.airo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.ContactsContract.CommonDataKinds.Phone

/** الاتصال بالاسم، ولا يتصل إلا بعد قول "نعم" */
class PhoneCalls(
    private val context: Context,
    private val chooser: Chooser,
    private val reply: (String) -> Unit
) {
    private var waiting: Pair<String, String>? = null
    private var asked = 0L

    private fun normalize(text: String) = text.lowercase()
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
        .trim()

    private fun granted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** ترجع true إذا كان الكلام يخص الاتصال */
    fun handle(air: AirService, heard: String): Boolean {
        val words = heard.trim().split(Regex("\\s+"))
        val first = normalize(words.first())

        val person = waiting
        if (person != null && SystemClock.uptimeMillis() - asked < 30_000 && words.size <= 2) {
            if (first in listOf("نعم", "ايوه", "ايوا", "اي", "اتصل", "تمام")) {
                waiting = null
                reply("أتصل بـ ${person.first}")
                air.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", person.second, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            }
            if (first in listOf("لا", "الغي", "الغاء", "كنسل")) {
                waiting = null
                reply("ألغيت الاتصال")
                return true
            }
        }

        if (first !in listOf("اتصل", "كلم", "دق")) return false
        var rest = words.drop(1)
        while (rest.isNotEmpty() && normalize(rest.first()) in listOf("على", "علي", "ب", "ل", "مع")) {
            rest = rest.drop(1)
        }
        if (rest.isEmpty()) {
            reply("قل اسم الشخص")
            return true
        }
        if (!granted(Manifest.permission.CALL_PHONE) || !granted(Manifest.permission.READ_CONTACTS)) {
            reply("اسمح لي بالاتصال وجهات الاتصال من إعدادات التطبيق")
            return true
        }

        val contacts = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                val number = cursor.getString(1) ?: continue
                contacts.add(name to number)
            }
        }
        val found = Phrases.find(rest, contacts) { it.first }.distinctBy { it.first }
        when {
            found.isEmpty() -> reply("ما لقيت الاسم")
            found.size == 1 -> confirm(found.first())
            else -> chooser.ask(found.map { it.first }) { confirm(found[it]) }
        }
        return true
    }

    private fun confirm(person: Pair<String, String>) {
        waiting = person
        asked = SystemClock.uptimeMillis()
        reply("أتصل بـ ${person.first}؟ قل نعم أو لا")
    }
}
