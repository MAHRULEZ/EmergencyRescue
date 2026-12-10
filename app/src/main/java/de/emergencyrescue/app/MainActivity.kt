package de.emergencyrescue.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.emergencyrescue.app.ui.EmergencyTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { EmergencyTheme { MainScreen() } }
    }
}

private enum class Tab(val label: String) { Monitor("Überwachung"), Data("Notfalldaten"), Send("Versand"), Settings("Einstellungen") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen() {
    var tab by remember { mutableStateOf(Tab.Monitor) }
    var pendingUpdate by remember { mutableStateOf<Updater.Release?>(null) }
    val context = LocalContext.current

    // Automatische Update-Prüfung beim Start
    LaunchedEffect(Unit) {
        if (Prefs(context).autoUpdateCheck && Updater.isConfigured) {
            pendingUpdate = try { Updater.checkForUpdate() } catch (_: Exception) { null }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Emergency Rescue") }) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.Monitor -> Icons.Filled.Warning
                                    Tab.Data -> Icons.Filled.Favorite
                                    Tab.Send -> Icons.Filled.Send
                                    Tab.Settings -> Icons.Filled.Settings
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (tab) {
                Tab.Monitor -> MonitorTab()
                Tab.Data -> DataTab()
                Tab.Send -> SendTab()
                Tab.Settings -> SettingsTab()
            }
        }
    }

    pendingUpdate?.let { release ->
        UpdateDialog(release, onDismiss = { pendingUpdate = null })
    }
}

// ---------------------------------------------------------------- Überwachung

@Composable
private fun MonitorTab() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var enabled by remember { mutableStateOf(prefs.monitoringEnabled) }
    var threshold by remember { mutableFloatStateOf(prefs.thresholdG) }
    var countdown by remember { mutableIntStateOf(prefs.countdownSeconds) }
    var missing by remember { mutableStateOf(missingPermissions(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { missing = missingPermissions(context) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        missing = missingPermissions(context)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) Color(0xFF2E7D32) else MaterialTheme.colorScheme.surfaceVariant,
        )
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (enabled) "Überwachung aktiv" else "Überwachung aus",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (enabled) "Bei starkem Aufprall wird Alarm ausgelöst." else "Zum Starten einschalten.",
                    color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = { on ->
                if (on && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                enabled = on
                prefs.monitoringEnabled = on
                if (on) CrashDetectionService.start(context) else CrashDetectionService.stop(context)
            })
        }
    }

    if (missing.isNotEmpty()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(16.dp)) {
                Text("Noch nicht alles erlaubt", style = MaterialTheme.typography.titleMedium)
                Text("Damit der Alarm sicher funktioniert, fehlen: " + missing.joinToString(", ") +
                    ". Unter Einstellungen kannst du sie freigeben.")
            }
        }
    }

    Text("Empfindlichkeit", style = MaterialTheme.typography.titleMedium)
    Text("Auslösen ab ${"%.1f".format(threshold)} g " + when {
        threshold <= 1f -> "(Testmodus: löst praktisch sofort aus, da das Handy schon im Ruhezustand 1 g misst)"
        threshold < 2f -> "(Testmodus: löst schon beim Schütteln aus)"
        threshold < 3f -> "(sehr empfindlich, auch bei Stürzen des Handys)"
        threshold < 5f -> "(empfohlen)"
        else -> "(nur sehr starke Stöße)"
    })
    Slider(
        value = threshold,
        onValueChange = { threshold = (it * 2).roundToInt() / 2f },
        onValueChangeFinished = { prefs.thresholdG = threshold; CrashDetectionService.refresh(context) },
        valueRange = 0f..8f,
        steps = 15,
    )

    Text("Abbruch-Countdown", style = MaterialTheme.typography.titleMedium)
    Text("${formatDuration(countdown)} Zeit zum Abbrechen, bevor der laute Alarm startet und Nachrichten verschickt werden")
    Slider(
        value = countdown.toFloat(),
        onValueChange = { countdown = ((it / 5f).roundToInt() * 5).coerceIn(5, 300) },
        onValueChangeFinished = { prefs.countdownSeconds = countdown },
        valueRange = 5f..300f,
        steps = 58,
    )

    OutlinedButton(onClick = { AlarmController.trigger(context, test = true) }, modifier = Modifier.fillMaxWidth()) {
        Text("Testalarm auslösen")
    }
    Text(
        "Beim Testalarm werden eingeschaltete Nachrichten (SMS, Telegram, E-Mail) mit dem Hinweis TEST verschickt, " +
            "wenn du den Countdown nicht abbrichst.",
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        "Hinweis: Die App ersetzt keinen Notruf. Ein Aufprall wird nur erkannt, solange die Überwachung läuft.",
        style = MaterialTheme.typography.bodySmall,
    )
}

// ---------------------------------------------------------------- Notfalldaten

@Composable
private fun DataTab() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val initial = remember { prefs.emergencyData }
    var name by remember { mutableStateOf(initial.name) }
    var birth by remember { mutableStateOf(initial.birthDate) }
    var blood by remember { mutableStateOf(initial.bloodType) }
    var insurer by remember { mutableStateOf(initial.insurer) }
    var insNo by remember { mutableStateOf(initial.insuranceNumber) }
    var allergies by remember { mutableStateOf(initial.allergies) }
    var meds by remember { mutableStateOf(initial.medications) }
    var conditions by remember { mutableStateOf(initial.conditions) }
    var donor by remember { mutableStateOf(initial.organDonor) }
    var notes by remember { mutableStateOf(initial.notes) }
    val contacts = remember { mutableStateListOf<EmergencyContact>().apply { addAll(initial.contacts) } }

    fun save() {
        prefs.emergencyData = EmergencyData(
            name.trim(), birth.trim(), blood.trim(), insurer.trim(), insNo.trim(),
            allergies.trim(), meds.trim(), conditions.trim(), donor.trim(), notes.trim(),
            contacts.map { EmergencyContact(it.name.trim(), it.relation.trim(), it.phone.trim()) }
                .filter { it.name.isNotBlank() || it.phone.isNotBlank() },
        )
        CrashDetectionService.refresh(context)
        Toast.makeText(context, "Gespeichert", Toast.LENGTH_SHORT).show()
    }

    Section("Person")
    Input("Name", name) { name = it }
    Input("Geburtsdatum", birth) { birth = it }
    Input("Blutgruppe", blood) { blood = it }
    Input("Organspender (z. B. Ja, Ausweis im Geldbeutel)", donor) { donor = it }

    Section("Krankenversicherung")
    Input("Krankenkasse", insurer) { insurer = it }
    Input("Versichertennummer (KV-Nummer)", insNo) { insNo = it }

    Section("Medizinisch")
    Input("Allergien", allergies, multiline = true) { allergies = it }
    Input("Vorerkrankungen", conditions, multiline = true) { conditions = it }
    Input("Medikamente", meds, multiline = true) { meds = it }
    Input("Weitere Hinweise", notes, multiline = true) { notes = it }

    Section("Notfallkontakte")
    contacts.forEachIndexed { i, c ->
        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kontakt ${i + 1}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { contacts.removeAt(i) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Entfernen")
                    }
                }
                Input("Name", c.name) { contacts[i] = contacts[i].copy(name = it) }
                Input("Beziehung (z. B. Partnerin)", c.relation) { contacts[i] = contacts[i].copy(relation = it) }
                Input("Telefon", c.phone, keyboard = KeyboardType.Phone) { contacts[i] = contacts[i].copy(phone = it) }
            }
        }
    }
    OutlinedButton(onClick = { contacts.add(EmergencyContact()) }) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Kontakt hinzufügen")
    }

    Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text("Speichern") }
    OutlinedButton(
        onClick = { context.startActivity(Intent(context, EmergencyActivity::class.java)) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Vorschau: so sehen Helfer die Daten") }
    Text(
        "Die Daten werden nur auf diesem Gerät gespeichert. Sie sind im Notfall auch ohne Entsperren sichtbar.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Input(
    label: String,
    value: String,
    multiline: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = !multiline,
        minLines = if (multiline) 2 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

// ---------------------------------------------------------------- Versand

@Composable
private fun SendTab() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val scope = rememberCoroutineScope()

    Text(
        "Wenn der Countdown abläuft, ohne dass jemand abbricht, verschickt die App zusätzlich zum Alarmton " +
            "eine Nachricht mit deinen Notfalldaten über die hier eingeschalteten Wege. " +
            "Ohne Netz wird es bis zu 3-mal wiederholt.",
        style = MaterialTheme.typography.bodyMedium,
    )

    var senderName by remember { mutableStateOf(prefs.senderName) }
    Input("Absendername (optional)", senderName) { senderName = it; prefs.senderName = it }
    Text(
        "Steht in SMS und Telegram-Nachrichten oben und unten und wird bei E-Mails als Absendername angezeigt.",
        style = MaterialTheme.typography.bodySmall,
    )

    // ---- SMS
    var smsOn by remember { mutableStateOf(prefs.smsEnabled) }
    var smsContacts by remember { mutableStateOf(prefs.smsToContacts) }
    var smsExtra by remember { mutableStateOf(prefs.smsExtraNumbers) }
    var smsStatus by remember { mutableStateOf("") }
    var smsPerm by remember { mutableStateOf(AlertSender.hasSmsPermission(context)) }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        smsPerm = AlertSender.hasSmsPermission(context)
        if (!smsPerm) smsStatus = "Ohne die Berechtigungen für SMS und Telefon können keine SMS verschickt werden."
    }
    ChannelCard("SMS", smsOn, onToggle = {
        smsOn = it
        prefs.smsEnabled = it
        if (it && !smsPerm) smsLauncher.launch(AlertSender.SMS_PERMISSIONS)
    }) {
        SwitchRow("An alle Notfallkontakte", smsContacts) { smsContacts = it; prefs.smsToContacts = it }
        Input("Weitere Nummern (mit Komma getrennt)", smsExtra, keyboard = KeyboardType.Phone) {
            smsExtra = it; prefs.smsExtraNumbers = it
        }
        val numbers = remember(smsContacts, smsExtra) { AlertSender.smsNumbers(context) }
        Text(
            if (numbers.isEmpty()) "Noch keine Nummer. Trag Notfallkontakte ein oder eine Nummer oben."
            else "Geht an: " + numbers.joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
        )
        if (!smsPerm) TextButton(onClick = { smsLauncher.launch(AlertSender.SMS_PERMISSIONS) }) { Text("SMS-Berechtigungen erteilen") }
        TestButton(smsStatus) {
            smsStatus = "Sende …"
            scope.launch { smsStatus = AlertSender.sendSms(context, AlertSender.buildText(context, null, test = true)).toString() }
        }
    }

    // ---- Telegram
    var tgOn by remember { mutableStateOf(prefs.telegramEnabled) }
    var tgToken by remember { mutableStateOf(prefs.telegramToken) }
    var tgChats by remember { mutableStateOf(prefs.telegramChatIds) }
    var tgStatus by remember { mutableStateOf("") }
    ChannelCard("Telegram", tgOn, onToggle = { tgOn = it; prefs.telegramEnabled = it }) {
        Text(
            "1. In Telegram mit @BotFather einen Bot anlegen (/newbot) und den Token hier eintragen.\n" +
                "2. Jede Person, die den Alarm bekommen soll, schreibt dem Bot einmal eine Nachricht " +
                "(oder du fügst den Bot einer Gruppe hinzu und schreibst dort).\n" +
                "3. „Chat-IDs suchen“ tippen.",
            style = MaterialTheme.typography.bodySmall,
        )
        Input("Bot-Token", tgToken) { tgToken = it; prefs.telegramToken = it }
        Input("Chat-IDs (mit Komma getrennt)", tgChats) { tgChats = it; prefs.telegramChatIds = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                tgStatus = "Suche …"
                scope.launch {
                    tgStatus = try {
                        val chats = AlertSender.findTelegramChats(tgToken)
                        if (chats.isEmpty()) "Keine Chats gefunden. Hat schon jemand dem Bot geschrieben?"
                        else {
                            val merged = (tgChats.split(',').map { it.trim() }.filter { it.isNotEmpty() } + chats.map { it.second }).distinct()
                            tgChats = merged.joinToString(", ")
                            prefs.telegramChatIds = tgChats
                            "Gefunden: " + chats.joinToString(", ") { "${it.first} (${it.second})" }
                        }
                    } catch (e: Exception) {
                        "Fehler: ${e.message}"
                    }
                }
            }) { Text("Chat-IDs suchen") }
        }
        TestButton(tgStatus) {
            tgStatus = "Sende …"
            scope.launch { tgStatus = AlertSender.sendTelegram(tgToken, tgChats, AlertSender.buildText(context, null, test = true)).toString() }
        }
    }

    // ---- E-Mail
    var mailOn by remember { mutableStateOf(prefs.mailEnabled) }
    var host by remember { mutableStateOf(prefs.mailHost) }
    var port by remember { mutableStateOf(prefs.mailPort.toString()) }
    var ssl by remember { mutableStateOf(prefs.mailSsl) }
    var user by remember { mutableStateOf(prefs.mailUser) }
    var pass by remember { mutableStateOf(prefs.mailPassword) }
    var from by remember { mutableStateOf(prefs.mailFrom) }
    var to by remember { mutableStateOf(prefs.mailTo) }
    var mailStatus by remember { mutableStateOf("") }
    ChannelCard("E-Mail", mailOn, onToggle = { mailOn = it; prefs.mailEnabled = it }) {
        Text(
            "Versand über dein eigenes Postfach (SMTP). Bei Gmail, GMX, web.de usw. ein App-Passwort verwenden. " +
                "Beispiele: smtp.gmail.com, smtp.gmx.net, smtp.web.de, Port 587.",
            style = MaterialTheme.typography.bodySmall,
        )
        Input("SMTP-Server", host) { host = it; prefs.mailHost = it }
        Input("Port", port, keyboard = KeyboardType.Number) {
            port = it.filter { c -> c.isDigit() }.take(5)
            port.toIntOrNull()?.let { p -> prefs.mailPort = p }
        }
        SwitchRow("SSL/TLS statt STARTTLS (meist Port 465)", ssl) { ssl = it; prefs.mailSsl = it }
        Input("Benutzername / E-Mail-Adresse", user, keyboard = KeyboardType.Email) { user = it; prefs.mailUser = it }
        PasswordInput("Passwort / App-Passwort", pass) { pass = it; prefs.mailPassword = it }
        Input("Absender-Adresse (leer = Benutzername)", from, keyboard = KeyboardType.Email) { from = it; prefs.mailFrom = it }
        Input("Empfänger (mit Komma getrennt)", to, keyboard = KeyboardType.Email) { to = it; prefs.mailTo = it }
        TestButton(mailStatus) {
            mailStatus = "Sende …"
            scope.launch {
                mailStatus = AlertSender.sendMail(prefs, "TEST: Emergency Rescue Alarm", AlertSender.buildText(context, null, test = true)).toString()
            }
        }
    }

    Text(
        "Zugangsdaten und Nummern bleiben nur auf diesem Gerät.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun ChannelCard(title: String, enabled: Boolean, onToggle: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            if (enabled) content()
        }
    }
}

@Composable
private fun TestButton(status: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text("Testnachricht senden") }
    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun PasswordInput(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

// ---------------------------------------------------------------- Einstellungen

@Composable
private fun SettingsTab() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    Section("Berechtigungen")
    key(refresh) {
        val nm = context.getSystemService(NotificationManager::class.java)
        PermissionRow(
            "Benachrichtigungen",
            "Für die Überwachung und den Alarm",
            nm.areNotificationsEnabled(),
        ) {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else openAppNotificationSettings(context)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            PermissionRow(
                "Vollbild-Alarm",
                "Alarm erscheint auch auf dem Sperrbildschirm",
                nm.canUseFullScreenIntent(),
            ) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                )
            }
        }
        PermissionRow(
            "Über Sperrbildschirm einblenden",
            "Notfallanzeige erscheint bei Alarm sofort, ohne Entsperren (\"Über anderen Apps einblenden\")",
            Settings.canDrawOverlays(context),
        ) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
        }
        PermissionRow(
            "\"Nicht stören\" umgehen",
            "Damit die App \"Nicht stören\" bei einem Alarm abschalten kann",
            nm.isNotificationPolicyAccessGranted,
        ) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        PermissionRow(
            "Akku-Optimierung aus",
            "Damit Android die Überwachung nicht beendet",
            context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
        ) {
            @Suppress("BatteryLife")
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            )
        }
        PermissionRow(
            "Updates installieren",
            "Erlaubt der App, neue Versionen zu installieren",
            Updater.canInstall(context),
        ) { Updater.openInstallPermissionSettings(context) }
    }

    Text(
        "Xiaomi, Huawei, Oppo u. ä.: zusätzlich in den App-Infos unter „Weitere Berechtigungen“ " +
            "„Auf Sperrbildschirm anzeigen“ und „Pop-up-Fenster im Hintergrund“ erlauben.",
        style = MaterialTheme.typography.bodySmall,
    )
    TextButton(onClick = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }) { Text("App-Infos öffnen") }

    Section("\"Nicht stören\"")
    var dnd by remember { mutableStateOf(prefs.disableDnd) }
    SwitchRow("Bei Alarm \"Nicht stören\" abschalten, falls es an ist", dnd) { dnd = it; prefs.disableDnd = it }
    Text(
        "Die App schaltet \"Nicht stören\" nie ein und stellt es nach dem Alarm auch nicht wieder her. " +
            "Die Sirene läuft über den Alarm-Kanal und ist meist auch bei aktivem \"Nicht stören\" zu hören.",
        style = MaterialTheme.typography.bodySmall,
    )

    Section("Sperrbildschirm")
    var lock by remember { mutableStateOf(prefs.showOnLockscreen) }
    SwitchRow("Notfalldaten in der Benachrichtigung zeigen", lock) {
        lock = it
        prefs.showOnLockscreen = it
        CrashDetectionService.refresh(context)
    }

    Section("Updates")
    UpdateSection(prefs)
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (granted) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        if (!granted) TextButton(onClick = onFix) { Text("Erlauben") }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun UpdateSection(prefs: Prefs) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var auto by remember { mutableStateOf(prefs.autoUpdateCheck) }

    Text("Installierte Version: ${Updater.currentVersion}")
    if (!Updater.isConfigured) {
        Text("Diese Version wurde ohne Update-Quelle gebaut.", style = MaterialTheme.typography.bodySmall)
        return
    }
    Text("Quelle: github.com/${Updater.repo}", style = MaterialTheme.typography.bodySmall)
    SwitchRow("Beim Start automatisch prüfen", auto) { auto = it; prefs.autoUpdateCheck = it }
    Button(onClick = {
        status = "Suche nach Updates …"
        scope.launch {
            status = try {
                val r = Updater.checkForUpdate()
                release = r
                if (r == null) "Du hast die neueste Version." else ""
            } catch (e: Exception) {
                "Fehler: ${e.message}"
            }
        }
    }) { Text("Nach Updates suchen") }
    if (status.isNotEmpty()) Text(status)
    release?.let { UpdateDialog(it, onDismiss = { release = null }) }
}

@Composable
private fun UpdateDialog(release: Updater.Release, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (progress == null) onDismiss() },
        title = { Text("Update auf Version ${release.version}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (release.notes.isNotBlank()) Text(release.notes.take(1500))
                progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = progress == null, onClick = {
                if (!Updater.canInstall(context)) {
                    Updater.openInstallPermissionSettings(context)
                    return@TextButton
                }
                progress = 0f
                error = null
                scope.launch {
                    try {
                        val file = Updater.download(context, release) { progress = it }
                        Updater.install(context, file)
                        onDismiss()
                    } catch (e: Exception) {
                        error = "Download fehlgeschlagen: ${e.message}"
                        progress = null
                    }
                }
            }) { Text("Herunterladen und installieren") }
        },
        dismissButton = {
            TextButton(enabled = progress == null, onClick = onDismiss) { Text("Später") }
        },
    )
}

// ---------------------------------------------------------------- Hilfsfunktionen

private fun formatDuration(seconds: Int): String =
    if (seconds < 60) "$seconds Sekunden"
    else "%d:%02d Minuten".format(seconds / 60, seconds % 60)

private fun missingPermissions(context: Context): List<String> {
    val nm = context.getSystemService(NotificationManager::class.java)
    return buildList {
        if (!nm.areNotificationsEnabled()) add("Benachrichtigungen")
        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) add("Vollbild-Alarm")
        if (!Settings.canDrawOverlays(context)) add("Über Sperrbildschirm einblenden")
        if (Prefs(context).disableDnd && !nm.isNotificationPolicyAccessGranted) add("\"Nicht stören\" umgehen")
        if (!context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName))
            add("Akku-Optimierung aus")
    }
}

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    )
}
