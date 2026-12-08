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

    /** Notfalldaten in der Sperrbildschirm-Benachrichtigung zeigen. */
    var showOnLockscreen: Boolean
        get() = sp.getBoolean("lockscreen", true)
        set(v) = sp.edit { putBoolean("lockscreen", v) }

    /** Beim App-Start automatisch nach Updates suchen. */
    var autoUpdateCheck: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit { putBoolean("auto_update", v) }

    var emergencyData: EmergencyData
        get() = EmergencyData.fromJson(sp.getString("emergency", null))
        set(v) = sp.edit { putString("emergency", v.toJson()) }
}
