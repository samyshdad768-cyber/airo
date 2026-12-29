package com.sami.airo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils

/** أوامر الواتساب: فتح محادثة، كتابة، ثم إرسال بعد التأكيد */
class WhatsApp(private val context: Context, private val reply: (String) -> Unit) {
    private class Contact(val name: String, val number: String)

    // الرسالة المكتوبة التي تنتظر كلمة "أرسل"
    private var draft: String? = null
    private var draftTime = 0L

    private fun normalize(text: String) = text.lowercase()
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
        .trim()

    /** ترجع true إذا كان الكلام أمر واتساب */
    fun handle(air: AirService, heard: String): Boolean {
        val words = heard.trim().split(Regex("\\s+"))
        val plain = words.map { normalize(it) }
        val first = plain.first()

        if (plain.size == 1 && first in listOf("ارسل", "ارسلها", "رسل")) {
            send(air)
            return true
        }
        val isChat = plain.any { it == "محادثه" || it == "المحادثه" || it == "دردشه" }
        val isWrite = first in listOf("ارسل", "رسل", "اكتب")
        if (!isChat && !isWrite) return false

        var rest = words.drop(1)
        while (rest.isNotEmpty() && normalize(rest.first()) in
            listOf("محادثه", "المحادثه", "دردشه", "رساله", "مع", "حق", "الي", "الى", "ل")) {
            rest = rest.drop(1)
        }
        if (rest.isEmpty()) {
            reply("قل اسم الشخص")
            return true
        }
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            reply("اسمح لي بجهات الاتصال من إعدادات التطبيق")
            return true
        }

        val contacts = contacts()
        // يجرب أطول اسم ممكن أولاً، والباقي هو الرسالة
        for (count in minOf(4, rest.size) downTo 1) {
            var said = normalize(rest.take(count).joinToString(" "))
            val options = mutableListOf(said)
            if (said.startsWith("ل") && said.length > 2) options.add(said.drop(1))
            val exact = contacts.filter { normalize(it.name) in options }
            val found = exact.ifEmpty {
                if (count < rest.size && isWrite) emptyList()
                else contacts.filter { c -> options.any { normalize(c.name).startsWith(it) } }
            }
            val people = found.distinctBy { it.number }
            if (people.isEmpty()) continue
            if (people.map { it.name }.distinct().size > 1) {
                reply("فيه أكثر من اسم، قل الاسم كامل")
                return true
            }
            open(air, people.first(), if (isWrite) rest.drop(count).joinToString(" ") else "",
                first != "اكتب")
            return true
        }
        reply("ما لقيت الاسم")
        return true
    }

    private fun open(air: AirService, person: Contact, message: String, askSend: Boolean) {
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b")
            .firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
        if (pkg == null) {
            reply("الواتساب غير موجود")
            return
        }
        var link = "https://wa.me/${person.number}"
        if (message.isNotEmpty()) link += "?text=" + Uri.encode(message)
        air.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        draft = message.ifEmpty { null }
        draftTime = SystemClock.uptimeMillis()
        when {
            message.isEmpty() -> reply("أبشر، محادثة ${person.name}")
            askSend -> reply("كتبتها لـ ${person.name}. إذا تمام قل أرسل")
            else -> reply("كتبتها لـ ${person.name}")
        }
    }

    private fun send(air: AirService) {
        val message = draft
        if (message == null || SystemClock.uptimeMillis() - draftTime > 90_000) {
            reply("ما فيه رسالة جاهزة")
            return
        }
        if (air.pressWhatsAppSend(message)) {
            draft = null
            reply("تم الإرسال")
        } else reply("ما قدرت أرسل، اضغط زر الإرسال بنفسك")
    }

    private fun contacts(): List<Contact> {
        val phone = ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
        val whats = "vnd.android.cursor.item/vnd.com.whatsapp.profile"
        val rows = mutableListOf<Triple<String, String, Boolean>>()
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.DISPLAY_NAME,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.MIMETYPE
            ),
            "${ContactsContract.Data.MIMETYPE} IN (?, ?)", arrayOf(phone, whats), null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                val data = cursor.getString(1) ?: continue
                rows.add(Triple(name, data, cursor.getString(2) == whats))
            }
        }
        // رقم الواتساب المسجل أدق من رقم الهاتف
        return rows.groupBy { it.first }.mapNotNull { (name, list) ->
            val number = list.firstOrNull { it.third }?.second?.substringBefore('@')
                ?: list.firstNotNullOfOrNull { international(it.second) }
            number?.let { Contact(name, it) }
        }
    }

    private fun international(raw: String): String? {
        val digits = PhoneNumberUtils.normalizeNumber(raw)
        return when {
            digits.startsWith("+") -> digits.drop(1)
            digits.startsWith("00") -> digits.drop(2)
            digits.startsWith("05") && digits.length == 10 -> "966" + digits.drop(1)
            digits.startsWith("7") && digits.length == 9 -> "967$digits"
            else -> null
        }
    }
}
