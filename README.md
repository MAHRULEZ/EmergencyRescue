# Emergency Rescue

Android-App, die bei einem starken Aufprall (z. B. Unfall) Alarm schlägt und die hinterlegten
medizinischen Notfalldaten anzeigt, auch auf dem Sperrbildschirm.

## Funktionen

- **Unfallerkennung** über den Beschleunigungssensor in einem Vordergrunddienst (läuft auch bei
  ausgeschaltetem Bildschirm, startet nach Neustart automatisch wieder).
- **Abbruch-Countdown** (5–60 s, Standard 20 s) mit Pieptönen und Vibration gegen Fehlalarme,
  z. B. wenn das Handy nur herunterfällt.
- **Alarm** mit Sirene in voller Lautstärke über den Alarm-Kanal. Mit Zugriff auf „Nicht stören“
  schaltet die App den Modus während des Alarms ab und stellt ihn danach wieder her.
- **Vollbild-Alarm** über dem Sperrbildschirm mit Notfalldaten und Knopf „Notruf 112 wählen“.
- **Notfalldaten**: Name, Geburtsdatum, Blutgruppe, Krankenkasse, Versichertennummer, Allergien,
  Vorerkrankungen, Medikamente, Organspende, Hinweise, Notfallkontakte (mit Anruf-Knopf).
  Die Daten bleiben nur auf dem Gerät.
- **Sperrbildschirm**: Solange die Überwachung läuft, zeigt die Benachrichtigung eine Kurzfassung
  der Notfalldaten; Tippen öffnet die vollständige Ansicht ohne Entsperren.
- **Selbst-Update** über GitHub Releases: Die App prüft beim Start das neueste Release, lädt die
  APK und startet die Installation.

## Neue Version veröffentlichen

1. Code nach `main` pushen.
2. Auf GitHub unter *Releases → Draft a new release* ein Release mit neuem Tag anlegen,
   z. B. `v0.2.0`, und veröffentlichen.
3. GitHub Actions baut die signierte APK und hängt sie an das Release (ca. 5 Minuten).
   Die installierten Apps finden das Update automatisch.

Benötigte Repository-Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Alle Releases müssen mit demselben Schlüssel signiert sein, sonst lässt Android das Update nicht zu.
Den Schlüssel gut aufbewahren.

## Lokal bauen

Android Studio öffnen oder `gradlew assembleDebug`. Für Selbst-Updates aus einem lokalen Build
`-PupdateRepo=owner/repo` angeben.
