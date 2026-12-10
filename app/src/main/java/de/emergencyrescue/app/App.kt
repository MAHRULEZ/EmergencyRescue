package de.emergencyrescue.app

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        createChannels()
        removeOwnDndRules()
    }

    /**
     * Ältere Versionen haben "Nicht stören" nach dem Alarm wieder eingeschaltet. Android hat dafür
     * eine eigene Regel "Bitte nicht stören (Emergency Rescue)" angelegt, die aktiv blieb. Weg damit.
     */
    private fun removeOwnDndRules() {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            if (!nm.isNotificationPolicyAccessGranted) return
            nm.automaticZenRules.keys.toList().forEach { id -> nm.removeAutomaticZenRule(id) }
        } catch (_: Exception) {
        }
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        // Alter Kanal war "lautlos" und wird von vielen Handys auf dem Sperrbildschirm ausgeblendet.
        nm.deleteNotificationChannel("monitoring")
        val monitoring = NotificationChannel(
            CHANNEL_MONITORING, "Notfalldaten auf dem Sperrbildschirm", NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Dauerhafte Benachrichtigung, solange die Überwachung läuft. Zeigt die Notfalldaten auf dem Sperrbildschirm."
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        val alarm = NotificationChannel(
            CHANNEL_ALARM, "Unfallalarm", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alarm nach erkanntem Aufprall"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null) // Ton spielt die App selbst über den Alarm-Kanal
            enableVibration(false)
            setBypassDnd(true)
        }
        val updates = NotificationChannel(
            CHANNEL_UPDATES, "Updates", NotificationManager.IMPORTANCE_DEFAULT
        )
        nm.createNotificationChannels(listOf(monitoring, alarm, updates))
    }

    companion object {
        const val CHANNEL_MONITORING = "monitoring_lockscreen"
        const val CHANNEL_ALARM = "alarm"
        const val CHANNEL_UPDATES = "updates"
    }
}
