package de.emergencyrescue.app

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Steuert Countdown und Alarm. Läuft im App-Prozess, den der Vordergrunddienst am Leben hält. */
object AlarmController {
    sealed interface State {
        data object Idle : State
        data class Countdown(val secondsLeft: Int, val total: Int) : State
        data object Alarming : State
    }

    private const val NOTIFICATION_ID = 2

    private val _sendStatus = MutableStateFlow("")
    /** Stand des Alarmversands (SMS/Telegram/E-Mail) für die Anzeige. */
    val sendStatus: StateFlow<String> = _sendStatus.asStateFlow()
    private var sendJob: Job? = null

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var sound: AlarmSound? = null

    /** Alarm auslösen (Countdown, danach Sirene). Ignoriert, wenn schon ein Alarm läuft. */
    fun trigger(context: Context, gForce: Float? = null, test: Boolean = false) {
        if (_state.value != State.Idle) return
        val app = context.applicationContext
        val total = Prefs(app).countdownSeconds.coerceAtLeast(0)
        val s = AlarmSound(app).also { sound = it }

        _state.value = State.Countdown(total, total)
        wakeScreen(app)
        showNotification(app, gForce)
        openScreen(app)

        job = scope.launch {
            s.enforceLoud()
            for (i in total downTo 1) {
                _state.value = State.Countdown(i, total)
                s.beep()
                if (i % 3 == 0) ensureScreenVisible(app)
                delay(1000)
            }
            _state.value = State.Alarming
            showNotification(app, gForce)
            s.startSiren()
            sendAlerts(app, gForce, test)
            // Lautstärke und "Nicht stören" laufend erzwingen, falls jemand leiser dreht
            var tick = 0
            while (isActive) {
                delay(2000)
                s.enforceLoud()
                if (++tick % 3 == 0) ensureScreenVisible(app)
            }
        }
    }

    /** Verschickt den Alarm; fehlgeschlagene Kanäle werden bis zu 3-mal wiederholt (z. B. kein Netz). */
    private fun sendAlerts(context: Context, gForce: Float?, test: Boolean) {
        val prefs = Prefs(context)
        if (!prefs.smsEnabled && !prefs.telegramEnabled && !prefs.mailEnabled) return
        _sendStatus.value = "Alarm wird verschickt …"
        // Eigener Job: Versand läuft weiter, auch wenn jemand die Sirene stoppt.
        sendJob = scope.launch {
            val text = AlertSender.buildText(context, gForce, test)
            val results = LinkedHashMap<String, AlertSender.Result>()
            var pending = buildList {
                if (prefs.smsEnabled) add("SMS")
                if (prefs.telegramEnabled) add("Telegram")
                if (prefs.mailEnabled) add("E-Mail")
            }
            for (attempt in 1..3) {
                for (ch in pending) {
                    results[ch] = when (ch) {
                        "SMS" -> AlertSender.sendSms(context, text)
                        "Telegram" -> AlertSender.sendTelegram(prefs.telegramToken, prefs.telegramChatIds, text)
                        else -> AlertSender.sendMail(prefs, if (test) "TEST: Emergency Rescue Alarm" else "NOTFALL: Unfall erkannt", text)
                    }
                }
                _sendStatus.value = results.values.joinToString("\n")
                pending = pending.filter { results[it]?.ok != true }
                if (pending.isEmpty() || attempt == 3) break
                delay(30_000)
            }
        }
    }

    /** Countdown abbrechen bzw. Sirene stoppen. */
    fun cancel(context: Context) {
        if (_state.value is State.Countdown) _sendStatus.value = ""
        job?.cancel()
        job = null
        sound?.stop()
        sound = null
        _state.value = State.Idle
        // Bildschirm noch eine Weile anlassen, damit Helfer die Daten lesen können
        screenLock?.let { if (it.isHeld) it.release() }
        screenLock = null
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    private var screenLock: PowerManager.WakeLock? = null

    /** Wenn Helfer z. B. den Notruf wählen, die Anzeige eine Weile nicht wieder nach vorne holen. */
    @Volatile
    var suppressReopenUntil = 0L

    /** Bildschirm einschalten (auch bei ausgeschaltetem Display in der Tasche). */
    @Suppress("DEPRECATION")
    private fun wakeScreen(context: Context) {
        if (screenLock?.isHeld == true) return
        try {
            screenLock = context.getSystemService(PowerManager::class.java).newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "EmergencyRescue:alarm",
            ).apply { acquire(15 * 60 * 1000L) }
        } catch (_: Exception) {
        }
    }

    /**
     * Holt die Notfallanzeige wieder nach vorne, wenn das Handy gesperrt bzw. der Bildschirm aus ist
     * und die Anzeige gerade nicht sichtbar ist (z. B. weil der Sperrbildschirm sie überdeckt).
     */
    private fun ensureScreenVisible(context: Context) {
        if (EmergencyActivity.isVisible) return
        if (SystemClock.elapsedRealtime() < suppressReopenUntil) return
        val km = context.getSystemService(KeyguardManager::class.java)
        val pm = context.getSystemService(PowerManager::class.java)
        if (km.isKeyguardLocked || !pm.isInteractive) {
            wakeScreen(context)
            openScreen(context)
        }
    }

    private fun openScreen(context: Context) {
        // Klappt aus dem Hintergrund nur mit der Berechtigung "Über anderen Apps einblenden";
        // sonst übernimmt der Full-Screen-Intent der Benachrichtigung.
        try {
            context.startActivity(
                Intent(context, EmergencyActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        } catch (_: Exception) {
        }
    }

    private fun showNotification(context: Context, gForce: Float?) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return

        val screen = PendingIntent.getActivity(
            context, 10,
            Intent(context, EmergencyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancel = PendingIntent.getBroadcast(
            context, 11,
            Intent(context, AlarmActionReceiver::class.java).setAction(AlarmActionReceiver.ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarming = _state.value == State.Alarming
        val title = if (alarming) "NOTFALL – Unfall erkannt" else "Aufprall erkannt – alles in Ordnung?"
        val text = buildString {
            if (!alarming) append("Alarm startet gleich. Zum Abbrechen tippen. ")
            if (gForce != null) append("(%.1f g)".format(gForce))
        }
        val data = Prefs(context).emergencyData
        val notification = NotificationCompat.Builder(context, App.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(text, data.summary()).filter { it.isNotBlank() }.joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(0, if (alarming) "Alarm stoppen" else "Mir geht es gut – Abbrechen", cancel)
            .build()
        try {
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }
}
