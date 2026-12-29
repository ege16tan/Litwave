# Litwave

Android-App (Demo). Die App zeigt das dunkle Litwave-Design als UI-Demo mit Beispieldaten: Kopfzeile, Tabs (Titel, Alben, Ordner), Liste und Mini-Player unten. Echte Musikdateien werden noch nicht gelesen.

- Paket: `io.github.ege16tan.litwave`
- Label: `Litwave`
- Version: `0.3.0`
- Android: minSdk 24 (Android 7.0+), targetSdk 35

## Bedienung

- Tabs antippen wechselt die Liste (Beispieldaten).
- Eintrag antippen setzt den Titel im Mini-Player und zeigt „Pause“.
- Play/Pause wechselt das Symbol. Zurück/Weiter wechselt den Titel in der aktuellen Liste.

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
