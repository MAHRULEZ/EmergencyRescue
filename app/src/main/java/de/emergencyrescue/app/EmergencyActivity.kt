package de.emergencyrescue.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.emergencyrescue.app.ui.EmergencyInfoView
import de.emergencyrescue.app.ui.EmergencyTheme

/** Alarm-Countdown, Alarm und Notfalldaten. Wird auch über dem Sperrbildschirm angezeigt. */
class EmergencyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        enableEdgeToEdge()
        val data = Prefs(this).emergencyData
        setContent {
            EmergencyTheme {
                val state by AlarmController.state.collectAsStateWithLifecycle()
                val sendStatus by AlarmController.sendStatus.collectAsStateWithLifecycle()
                EmergencyScreen(
                    state = state,
                    sendStatus = sendStatus,
                    data = data,
                    onCancel = { AlarmController.cancel(this) },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
    }

    override fun onStop() {
        isVisible = false
        super.onStop()
    }

    companion object {
        @Volatile
        var isVisible = false
    }
}

@Composable
private fun EmergencyScreen(
    state: AlarmController.State,
    sendStatus: String,
    data: EmergencyData,
    onCancel: () -> Unit,
    onClose: () -> Unit,
) {
    val alarmBg = Color(0xFFB71C1C)
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .safeDrawingPadding(),
        ) {
            when (state) {
                is AlarmController.State.Countdown -> Column(
                    Modifier.fillMaxWidth().background(Color(0xFFE65100)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Aufprall erkannt!", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("Alarm in", color = Color.White)
                    Text(
                        if (state.secondsLeft >= 60) "%d:%02d".format(state.secondsLeft / 60, state.secondsLeft % 60)
                        else "${state.secondsLeft}",
                        color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Black,
                    )
                    LinearProgressIndicator(
                        progress = { if (state.total > 0) state.secondsLeft.toFloat() / state.total else 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                    )
                    Button(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) { Text("Mir geht es gut – Abbrechen", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                }

                AlarmController.State.Alarming -> Column(
                    Modifier.fillMaxWidth().background(alarmBg).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("NOTFALL", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Diese Person hatte vermutlich einen Unfall.\nBitte Notruf 112 wählen und unten die Notfalldaten beachten.",
                        color = Color.White, textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = alarmBg),
                    ) { Text("Alarmton stoppen", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    if (sendStatus.isNotBlank()) Text(sendStatus, color = Color.White)
                }

                AlarmController.State.Idle -> Text(
                    "Notfalldaten",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp),
                )
            }

            EmergencyInfoView(data, Modifier.padding(16.dp))

            if (state == AlarmController.State.Idle) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text("Schließen") }
            }
        }
    }
}
