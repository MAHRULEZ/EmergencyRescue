package de.emergencyrescue.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CANCEL) AlarmController.cancel(context)
    }

    companion object {
        const val ACTION_CANCEL = "de.emergencyrescue.app.CANCEL_ALARM"
    }
}
