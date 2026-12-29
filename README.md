# Litwave

Android-App (Demo). Die App liest Musik vom Gerät (MediaStore), zeigt Titel, Alben und Ordner und spielt Songs mit einem eigenen Song-Screen ab.

- Paket: `io.github.ege16tan.litwave`
- Label: `Litwave`
- Version: `0.4.0`
- Android: minSdk 24 (Android 7.0+), targetSdk 35

## Funktionen

- **Berechtigung:** Beim ersten Start fragt Litwave nach Zugriff auf Audio (Android 13+: „Musik und Audio“, älter: Speicher). Ohne Berechtigung zeigt die App einen Hinweis mit Button.
- **Ordner scannen:** Das Drei-Punkte-Menü oben rechts öffnet „Ordner scannen“. Dort wählt man mit Häkchen, welche Ordner gelesen werden. „Alle“ wählt alle Ordner. Im Tab „Ordner“ zeigt ein Tipp auf einen Ordner nur dessen Titel.
- **Titel, Alben, Ordner:** echte Daten vom Gerät. Alben und Ordner werden aus den gescannten Titeln gebildet.
- **Wiedergabe:** Titel antippen startet den Song und öffnet den Song-Screen. Der Mini-Player unten steuert Play/Pause, Zurück und Weiter. Antippen öffnet den Song-Screen.
- **Song-Screen:** großes Cover (eingebettetes Bild oder Farbverlauf), Titel, Interpret, Lyrics-Button „Liedtexte“ auf dem Cover und als Icon, Favorit/Plus (noch ohne Funktion), Fortschrittsleiste zum Spulen, Shuffle, Zurück, Play/Pause, Weiter, Wiederholen.
- **Liedtexte:** Der Lyrics-Button öffnet ein Panel. Liedertexte im `.lilt`-Format folgen im nächsten Schritt.

## Signatur

Alle Releases werden mit demselben festen Release-Schlüssel signiert. Der Schlüssel liegt nur als Base64 in den GitHub-Actions-Secrets `ANDROID_KEYSTORE_BASE64` und `ANDROID_KEYSTORE_PASSWORD`. Er ist nicht im Repo.

Die früheren Releases `v0.1.0-demo` und `v0.2.0-demo` wurden mit wechselnden Debug-Schlüsseln signiert. Deshalb muss man die App nach einem dieser Releases einmal deinstallieren. Ab `v0.3.0-demo` funktionieren Updates über Obtainium ohne Neuinstallation.

## Bauen

Braucht JDK 17, Gradle 8.9 und Android SDK 35 (`ANDROID_HOME` gesetzt).

Debug-APK (lokaler Test, Debug-Schlüssel):

```
gradle assembleDebug --no-daemon
```

Signierte Release-APK:

```
LITWAVE_KEYSTORE_FILE=/pfad/litwave-release.p12 \
LITWAVE_KEYSTORE_PASSWORD=... \
LITWAVE_KEY_ALIAS=litwave \
gradle assembleRelease --no-daemon
```

Ohne Keystore-Umgebungsvariablen bleibt die Release-APK unsigniert; der Workflow bricht dann bei der Signaturprüfung ab.

## Releases

Bei jedem veröffentlichten GitHub-Release baut `.github/workflows/demo-apk.yml` die signierte Release-APK, prüft die Signatur und hängt sie als `litwave-demo-<tag>.apk` an das Release.
