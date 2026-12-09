package de.emergencyrescue.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.emergencyrescue.app.EmergencyData

/** Anzeige der Notfalldaten für Ersthelfer und Rettungsdienst. */
@Composable
fun EmergencyInfoView(data: EmergencyData, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun dial(number: String) {
        // Helfer telefoniert: Anzeige 3 Minuten lang nicht wieder nach vorne holen
        de.emergencyrescue.app.AlarmController.suppressReopenUntil = android.os.SystemClock.elapsedRealtime() + 180_000
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' }))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { dial("112") },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.Filled.Call, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Notruf 112 wählen", style = MaterialTheme.typography.titleMedium)
        }

        if (data.isEmpty) {
            Text("Keine Notfalldaten hinterlegt.", style = MaterialTheme.typography.bodyLarge)
            return@Column
        }

        InfoCard("Person") {
            Field("Name", data.name)
            Field("Geburtsdatum", data.birthDate)
            Field("Blutgruppe", data.bloodType)
            Field("Organspender", data.organDonor)
        }
        InfoCard("Medizinisch") {
            Field("Allergien", data.allergies, highlight = true)
            Field("Vorerkrankungen", data.conditions, highlight = true)
            Field("Medikamente", data.medications)
            Field("Hinweise", data.notes)
        }
        InfoCard("Krankenversicherung") {
            Field("Krankenkasse", data.insurer)
            Field("Versichertennummer", data.insuranceNumber)
        }
        val contacts = data.contacts.filter { it.phone.isNotBlank() || it.name.isNotBlank() }
        if (contacts.isNotEmpty()) {
            InfoCard("Notfallkontakte") {
                contacts.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                listOf(c.name, c.relation.takeIf { it.isNotBlank() }?.let { "($it)" })
                                    .filterNotNull().joinToString(" "),
                                fontWeight = FontWeight.Bold,
                            )
                            Text(c.phone)
                        }
                        if (c.phone.isNotBlank()) {
                            FilledTonalButton(onClick = { dial(c.phone) }) {
                                Icon(Icons.Filled.Call, contentDescription = "Anrufen")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Field(label: String, value: String, highlight: Boolean = false) {
    if (value.isBlank()) return
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            color = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}
