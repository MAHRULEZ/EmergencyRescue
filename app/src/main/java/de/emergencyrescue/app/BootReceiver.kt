package de.emergencyrescue.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Startet die Überwachung nach einem Neustart oder Update wieder, wenn sie eingeschaltet war. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            if (Prefs(context).monitoringEnabled) CrashDetectionService.start(context)
        }
    }
}
