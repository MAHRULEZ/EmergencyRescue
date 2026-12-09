package de.emergencyrescue.app

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

/**
 * Vordergrunddienst: liest den Beschleunigungssensor und löst bei einem starken Aufprall
 * den Alarm aus. Die dauerhafte Benachrichtigung zeigt die Notfalldaten auch auf dem Sperrbildschirm.
 */
class CrashDetectionService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var startedAt = 0L
    private var lastTrigger = 0L
    private var thresholdG = 4f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SensorManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)

        thresholdG = Prefs(this).thresholdG
        registerSensor()
        if (wakeLock == null) {
            // Ohne Wakelock liefern viele Geräte bei ausgeschaltetem Bildschirm keine Sensordaten.
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EmergencyRescue:monitor")
                .apply { setReferenceCounted(false); acquire() }
        }
        return START_STICKY
    }

    private fun registerSensor() {
        sensorManager.unregisterListener(this)
        // Bevorzugt die "Wake-up"-Variante, die das Gerät auch im Schlaf weckt
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor != null) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        startedAt = SystemClock.elapsedRealtime()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        val now = SystemClock.elapsedRealtime()
        if (g >= thresholdG &&
            now - startedAt > 3_000 &&
            now - lastTrigger > 15_000 &&
            AlarmController.state.value == AlarmController.State.Idle
        ) {
            lastTrigger = now
            AlarmController.trigger(this, g)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun buildNotification(): android.app.Notification {
        val prefs = Prefs(this)
        val data = prefs.emergencyData
        val info = PendingIntent.getActivity(
            this, 0,
            Intent(this, EmergencyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showData = prefs.showOnLockscreen && !data.isEmpty
        val title = if (showData) "NOTFALLDATEN – tippen für Details" else "Unfallüberwachung aktiv"
        val text = if (showData) data.summary() else "Bei starkem Aufprall wird Alarm ausgelöst."
        return NotificationCompat.Builder(this, App.CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(title)
            .setContentText(text.lineSequence().firstOrNull() ?: "")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(
                if (prefs.showOnLockscreen) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_PRIVATE
            )
            .setContentIntent(info)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "de.emergencyrescue.app.STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, CrashDetectionService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CrashDetectionService::class.java))
        }

        /** Nach geänderten Einstellungen/Daten: Benachrichtigung und Schwelle aktualisieren. */
        fun refresh(context: Context) {
            if (Prefs(context).monitoringEnabled) start(context)
        }
    }
}
