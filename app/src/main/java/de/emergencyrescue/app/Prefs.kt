package de.emergencyrescue.app

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Soll die Überwachung laufen (auch nach Neustart)? */
    var monitoringEnabled: Boolean
        get() = sp.getBoolean("monitoring", false)
        set(v) = sp.edit { putBoolean("monitoring", v) }

    /** Auslöseschwelle in g (Vielfaches der Erdbeschleunigung). */
    var thresholdG: Float
        get() = sp.getFloat("threshold_g", 4.0f)
        set(v) = sp.edit { putFloat("threshold_g", v) }

    /** Sekunden, in denen der Alarm noch abgebrochen werden kann. */
    var countdownSeconds: Int
        get() = sp.getInt("countdown", 20)
        set(v) = sp.edit { putInt("countdown", v) }

    /** Bei Alarm "Nicht stören" abschalten, falls es gerade an ist. Wird nie eingeschaltet. */
    var disableDnd: Boolean
        get() = sp.getBoolean("disable_dnd", true)
        set(v) = sp.edit { putBoolean("disable_dnd", v) }

    /** Notfalldaten in der Sperrbildschirm-Benachrichtigung zeigen. */
    var showOnLockscreen: Boolean
        get() = sp.getBoolean("lockscreen", true)
        set(v) = sp.edit { putBoolean("lockscreen", v) }

    /** Beim App-Start automatisch nach Updates suchen. */
    var autoUpdateCheck: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit { putBoolean("auto_update", v) }

    // ---- Alarmversand
    /** Optionaler Absendername für SMS, Telegram und E-Mail. */
    var senderName: String
        get() = sp.getString("sender_name", "") ?: ""
        set(v) = sp.edit { putString("sender_name", v) }

    var smsEnabled: Boolean
        get() = sp.getBoolean("sms_enabled", false)
        set(v) = sp.edit { putBoolean("sms_enabled", v) }

    /** SMS an alle Notfallkontakte mit Telefonnummer. */
    var smsToContacts: Boolean
        get() = sp.getBoolean("sms_contacts", true)
        set(v) = sp.edit { putBoolean("sms_contacts", v) }

    /** Weitere Nummern, durch Komma getrennt. */
    var smsExtraNumbers: String
        get() = sp.getString("sms_extra", "") ?: ""
        set(v) = sp.edit { putString("sms_extra", v) }

    var telegramEnabled: Boolean
        get() = sp.getBoolean("tg_enabled", false)
        set(v) = sp.edit { putBoolean("tg_enabled", v) }

    var telegramToken: String
        get() = sp.getString("tg_token", "") ?: ""
        set(v) = sp.edit { putString("tg_token", v) }

    /** Chat-IDs, durch Komma getrennt. */
    var telegramChatIds: String
        get() = sp.getString("tg_chats", "") ?: ""
        set(v) = sp.edit { putString("tg_chats", v) }

    var mailEnabled: Boolean
        get() = sp.getBoolean("mail_enabled", false)
        set(v) = sp.edit { putBoolean("mail_enabled", v) }

    var mailHost: String
        get() = sp.getString("mail_host", "") ?: ""
        set(v) = sp.edit { putString("mail_host", v) }

    var mailPort: Int
        get() = sp.getInt("mail_port", 587)
        set(v) = sp.edit { putInt("mail_port", v) }

    /** true = SSL/TLS (meist Port 465), false = STARTTLS (meist Port 587). */
    var mailSsl: Boolean
        get() = sp.getBoolean("mail_ssl", false)
        set(v) = sp.edit { putBoolean("mail_ssl", v) }

    var mailUser: String
        get() = sp.getString("mail_user", "") ?: ""
        set(v) = sp.edit { putString("mail_user", v) }

    var mailPassword: String
        get() = sp.getString("mail_pass", "") ?: ""
        set(v) = sp.edit { putString("mail_pass", v) }

    var mailFrom: String
        get() = sp.getString("mail_from", "") ?: ""
        set(v) = sp.edit { putString("mail_from", v) }

    /** Empfänger, durch Komma getrennt. */
    var mailTo: String
        get() = sp.getString("mail_to", "") ?: ""
        set(v) = sp.edit { putString("mail_to", v) }

    var emergencyData: EmergencyData
        get() = EmergencyData.fromJson(sp.getString("emergency", null))
        set(v) = sp.edit { putString("emergency", v.toJson()) }
}
