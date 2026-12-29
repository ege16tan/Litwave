# Litwave

Android-App (Demo). Aktuell zeigt die App nur „Hello World“ – so testen wir, ob der APK-Build und der Start klappen.

- Paket: `io.github.ege16tan.litwave`
- Label: `Litwave`
- Version: `0.1.0`
- Android: minSdk 24 (Android 7.0+), targetSdk 35

## Bauen

Braucht JDK 17, Gradle 8.9 und Android SDK 35 (`ANDROID_HOME` gesetzt).

```
gradle assembleDebug --no-daemon
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Releases

Bei jedem veröffentlichten GitHub-Release baut `.github/workflows/demo-apk.yml` die APK und hängt sie als `litwave-demo-<tag>.apk` an das Release.
