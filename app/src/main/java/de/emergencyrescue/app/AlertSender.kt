package de.emergencyrescue.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

/** Verschickt den Alarm per SMS, Telegram und E-Mail (je nach Einstellung). */
object AlertSender {
    data class Result(val channel: String, val ok: Boolean, val detail: String) {
        override fun toString() = "$channel: ${if (ok) "gesendet" else "Fehler"}${if (detail.isNotBlank()) " ($detail)" else ""}"
    }

    fun buildText(context: Context, gForce: Float?, test: Boolean = false): String {
        val prefs = Prefs(context)
        val data = prefs.emergencyData
        val sender = prefs.senderName.trim()
        val who = data.name.ifBlank { "dem Besitzer dieses Handys" }
        val time = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())
        return buildString {
            if (sender.isNotEmpty()) append("Absender: $sender\n")
            if (test) append("TEST – kein echter Notfall.\n")
            append("NOTFALL: Bei $who wurde um $time ein starker Aufprall erkannt")
            if (gForce != null) append(" (%.1f g)".format(gForce))
            append(", und der Alarm wurde nicht abgebrochen. Bitte sofort melden bzw. Hilfe holen (Notruf 112).")
            val summary = data.summary()
            if (summary.isNotBlank()) append("\n\nNotfalldaten:\n").append(summary)
            append("\n\n– ").append(if (sender.isNotEmpty()) "$sender über Emergency Rescue" else "Emergency Rescue")
        }
    }

    /** Alle eingeschalteten Kanäle; Fehler eines Kanals stoppen die anderen nicht. */
    suspend fun sendAll(context: Context, gForce: Float?, test: Boolean = false): List<Result> {
        val prefs = Prefs(context)
        val text = buildText(context, gForce, test)
        val subject = if (test) "TEST: Emergency Rescue Alarm" else "NOTFALL: Unfall erkannt"
        return buildList {
            if (prefs.smsEnabled) add(sendSms(context, text))
            if (prefs.telegramEnabled) add(sendTelegram(prefs.telegramToken, prefs.telegramChatIds, text))
            if (prefs.mailEnabled) add(sendMail(prefs, subject, text))
        }
    }

    // ------------------------------------------------------------ SMS

    fun smsNumbers(context: Context): List<String> {
        val prefs = Prefs(context)
        val fromContacts = if (prefs.smsToContacts) prefs.emergencyData.contacts.map { it.phone } else emptyList()
        return (fromContacts + splitList(prefs.smsExtraNumbers))
            .map { n -> n.filter { it.isDigit() || it == '+' } }
            .filter { it.length >= 3 }
            .distinct()
    }

    /** Samsung prüft beim Senden auch die SIM-Daten (getGroupIdLevel1), dafür braucht es READ_PHONE_STATE. */
    val SMS_PERMISSIONS = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)

    fun hasSmsPermission(context: Context) = SMS_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** SmsManager für die Standard-SIM für SMS (wichtig bei Dual-SIM). */
    private fun smsManager(context: Context): SmsManager {
        val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
        val base: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) return base
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            base.createForSubscriptionId(subId)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subId)
        }
    }

    suspend fun sendSms(context: Context, text: String): Result = withContext(Dispatchers.IO) {
        val numbers = smsNumbers(context)
        if (numbers.isEmpty()) return@withContext Result("SMS", false, "keine Nummer hinterlegt")
        if (!hasSmsPermission(context)) return@withContext Result("SMS", false, "Berechtigung fehlt")
        val sms = try {
            smsManager(context)
        } catch (e: Exception) {
            return@withContext Result("SMS", false, "keine SIM für SMS: ${e.message}")
        }
        val errors = mutableListOf<String>()
        numbers.forEach { n ->
            try {
                sms.sendMultipartTextMessage(n, null, sms.divideMessage(text), null, null)
            } catch (e: SecurityException) {
                errors += "$n: Berechtigung fehlt (${e.message})"
            } catch (e: Exception) {
                errors += "$n: ${e.message}"
            }
        }
        if (errors.isEmpty()) Result("SMS", true, "an ${numbers.size} Nummer(n)")
        else Result("SMS", false, errors.joinToString("; "))
    }

    // ------------------------------------------------------------ Telegram

    suspend fun sendTelegram(token: String, chatIds: String, text: String): Result = withContext(Dispatchers.IO) {
        val ids = splitList(chatIds)
        if (token.isBlank() || ids.isEmpty()) return@withContext Result("Telegram", false, "Bot-Token oder Chat-ID fehlt")
        val errors = mutableListOf<String>()
        ids.forEach { id ->
            try {
                val body = "chat_id=" + enc(id) + "&text=" + enc(text)
                val (code, resp) = http("https://api.telegram.org/bot${token.trim()}/sendMessage", body)
                if (code != 200) errors += "$id: " + (runCatching { JSONObject(resp).optString("description") }.getOrNull() ?: "HTTP $code")
            } catch (e: Exception) {
                errors += "$id: ${e.message}"
            }
        }
        if (errors.isEmpty()) Result("Telegram", true, "an ${ids.size} Chat(s)")
        else Result("Telegram", false, errors.joinToString("; "))
    }

    /** Liest die Chats, die dem Bot zuletzt geschrieben haben (Name -> Chat-ID). */
    suspend fun findTelegramChats(token: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val (code, resp) = http("https://api.telegram.org/bot${token.trim()}/getUpdates", null)
        val json = JSONObject(resp)
        if (code != 200 || !json.optBoolean("ok")) throw IllegalStateException(json.optString("description", "HTTP $code"))
        val result = json.getJSONArray("result")
        val chats = LinkedHashMap<String, String>()
        for (i in 0 until result.length()) {
            val u = result.getJSONObject(i)
            val msg = u.optJSONObject("message") ?: u.optJSONObject("channel_post") ?: u.optJSONObject("my_chat_member") ?: continue
            val chat = msg.optJSONObject("chat") ?: continue
            val id = chat.optLong("id").toString()
            val name = chat.optString("title").ifBlank {
                listOf(chat.optString("first_name"), chat.optString("last_name")).filter { it.isNotBlank() }.joinToString(" ")
            }.ifBlank { chat.optString("username") }
            chats[id] = name
        }
        chats.map { (id, name) -> name to id }
    }

    // ------------------------------------------------------------ E-Mail

    suspend fun sendMail(prefs: Prefs, subject: String, text: String): Result = withContext(Dispatchers.IO) {
        val to = splitList(prefs.mailTo)
        if (prefs.mailHost.isBlank() || prefs.mailUser.isBlank() || to.isEmpty())
            return@withContext Result("E-Mail", false, "Server, Benutzer oder Empfänger fehlt")
        try {
            val props = Properties().apply {
                put("mail.smtp.host", prefs.mailHost.trim())
                put("mail.smtp.port", prefs.mailPort.toString())
                put("mail.smtp.auth", "true")
                put("mail.smtp.connectiontimeout", "20000")
                put("mail.smtp.timeout", "20000")
                put("mail.smtp.writetimeout", "20000")
                if (prefs.mailSsl) {
                    put("mail.smtp.ssl.enable", "true")
                } else {
                    put("mail.smtp.starttls.enable", "true")
                    put("mail.smtp.starttls.required", "true")
                }
            }
            val user = prefs.mailUser.trim()
            val pass = prefs.mailPassword
            val session = Session.getInstance(props, object : Authenticator() {
                override fun getPasswordAuthentication() = PasswordAuthentication(user, pass)
            })
            val msg = MimeMessage(session).apply {
                val fromAddr = prefs.mailFrom.trim().ifBlank { user }
                val name = prefs.senderName.trim()
                setFrom(if (name.isNotEmpty()) InternetAddress(fromAddr, name, "UTF-8") else InternetAddress(fromAddr))
                setRecipients(Message.RecipientType.TO, to.map { InternetAddress(it) }.toTypedArray())
                setSubject(subject, "UTF-8")
                setText(text, "UTF-8")
                sentDate = Date()
            }
            Transport.send(msg)
            Result("E-Mail", true, "an ${to.size} Empfänger")
        } catch (e: Exception) {
            Result("E-Mail", false, e.message ?: e.javaClass.simpleName)
        }
    }

    // ------------------------------------------------------------ Hilfen

    private fun splitList(s: String) = s.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun http(url: String, formBody: String?): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 20_000
        try {
            if (formBody != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return code to text
        } finally {
            conn.disconnect()
        }
    }
}
