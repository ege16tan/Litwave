# Litwave

Android-App (Demo). Die App zeigt jetzt das dunkle Litwave-Design als UI-Demo mit Beispieldaten: Kopfzeile, Tabs (Titel, Alben, Ordner), Liste und Mini-Player unten. Echte Musikdateien werden noch nicht gelesen.

- Paket: `io.github.ege16tan.litwave`
- Label: `Litwave`
- Version: `0.2.0`
- Android: minSdk 24 (Android 7.0+), targetSdk 35

## Bedienung

- Tabs antippen wechselt die Liste (Beispieldaten).
- Eintrag antippen setzt den Titel im Mini-Player und zeigt „Pause“.
- Play/Pause wechselt das Symbol. Zurück/Weiter wechselt den Titel in der aktuellen Liste.

## Bauen

Braucht JDK 17, Gradle 8.9 und Android SDK 35 (`ANDROID_HOME` gesetzt).

```
gradle assembleDebug --no-daemon
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Releases

Bei jedem veröffentlichten GitHub-Release baut `.github/workflows/demo-apk.yml` die APK und hängt sie als `litwave-demo-<tag>.apk` an das Release.
