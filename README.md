# Litwave

Android-Musikplayer in Java (ohne AndroidX, ohne externe Bibliotheken). Litwave liest die Musik vom Gerät, liest Tags direkt aus den Audiodateien und spielt Songs mit Song-Screen, Warteschlange, Benachrichtigung und LRC-Liedtexten ab.

- Paket: `io.github.ege16tan.litwave`
- Label: `Litwave`
- Version: `0.9.0`
- Android: minSdk 24 (Android 7.0+), targetSdk 35

## Funktionen

### Hauptbildschirm

- **Berechtigung:** Beim ersten Start fragt Litwave nach Zugriff auf Audio (Android 13+: „Musik und Audio“, älter: Speicher) und zusätzlich nach Benachrichtigungen (Android 13+). Ohne Audio-Berechtigung zeigt die App einen Hinweis mit Button.
- **Ordner scannen:** Das Drei-Punkte-Menü oben rechts öffnet „Ordner scannen“. Dort wählt man mit Häkchen, welche Ordner gelesen werden.
- **Tabs:** Titel, Alben und Ordner. Alben werden nach Album-Interpret und Album gruppiert, innerhalb eines Albums nach Disc- und Tracknummer sortiert.
- **Suche (Lupe):** filtert Titel, Alben und Ordner nach Titel, Interpret, Album und Ordnername. X oder Zurück schließt die Suche.
- **Sortierung:** Tipp auf die Sortierzeile („Name“) öffnet Name, Interpret, Album, Dauer und Datum. Die Auswahl wird gespeichert.
- **Favoriten:** Das Herz in der Sortierzeile filtert auf Favoriten. Das Herz an jedem Titel schaltet den Favoriten um. Favoriten werden lokal gespeichert.
- **Zufallswiedergabe (Shuffle-Knopf):** startet die sichtbare Liste in zufälliger Reihenfolge.
- **Liste:** Cover-Thumbnail, Titel, Interpret, Dauer und Favoriten-Herz.
- **Mini-Player:** echtes Cover, Titel, Interpret, Zurück, Play/Pause, Weiter, Warteschlange und ein dünner Fortschrittsbalken. Play bei leerem Player startet den ersten sichtbaren Titel.
- **Warteschlange:** Symbol im Mini-Player. Tipp auf einen Titel springt dorthin, X entfernt ihn.
- **Breadcrumb:** zeigt Tab, Ordner, Suche und Filter. „‹ Alle Ordner“ setzt den Ordnerfilter zurück.

### Song-Screen

- Großes Cover (eingebettetes Bild oder Farbverlauf), Titel, Interpret
- Fortschrittsleiste mit Zeiten zum Spulen
- Shuffle, Zurück, Play/Pause, Weiter, Wiederholen: drei Zustände (aus, alle, einer), gespeichert. Beide Repeat-Knöpfe zeigen den Zustand. „Zurück“ nutzt bei Shuffle die echte Zufalls-Historie.
- Herz (Favorit umschalten) und Plus (als Nächstes oder am Ende in die Warteschlange)
- Lautstärke-Regler für die Medienlautstärke; Equalizer öffnet den Geräte-Equalizer, sonst erscheint eine Meldung
- Drei-Punkte-Menü: Titelinfo (alle Metadaten, Pfad, Format), „Ordner anzeigen“, „In Warteschlange“
- Das Layout scrollt auf kleinen Bildschirmen und im Querformat

### Metadaten

- Tags direkt aus der Datei: MP3 (ID3v1 und ID3v2.2/2.3/2.4), M4A/AAC (MP4-Atoms), FLAC (Vorbis-Kommentar), OGG Vorbis und Opus
- Felder: Titel, Interpret, Album, Album-Interpret, Tracknummer, Discnummer, Jahr, Genre, Dauer
- Fehlende Werte kommen aus MediaStore, sonst Dateiname, „Unbekannter Interpret“ oder „Unbekanntes Album“
- Cover werden verkleinert geladen und in einem Speicher-Cache (LRU) und Platten-Cache (`cache/artwork`, begrenzt auf 500 Dateien) gehalten
- Metadaten-Cache (SQLite `litwave_metadata.db`): unveränderte Dateien werden beim nächsten Scan nicht neu gelesen
- `TagReader` ist reines Java ohne Android-Klassen und mit `javac` testbar

### Liedtexte (LRC)

- Eigenes Paket `io.github.ege16tan.litwave.lyrics`
- Sucht eine Datei mit demselben Namen wie die Audiodatei und der Endung `.lrc` im selben Ordner
- LRC: `[mm:ss]`, `[mm:ss.xx]`, `[mm:ss.xxx]`, mehrere Zeitmarken pro Zeile, Tags `[ti:]`, `[ar:]`, `[al:]`, `[offset:]`
- Aktuelle Zeile wird hervorgehoben und scrollt mit; Zeile antippen springt zur Stelle; das Panel folgt dem Songwechsel
- Ohne LRC-Datei erscheint ein Hinweis

### Hintergrund

- Foreground-Service `PlaybackService` mit Benachrichtigung (Cover, Titel, Interpret, Zurück/Play/Pause/Weiter)
- Steuerung auf dem Sperrbildschirm und über Kopfhörer-/Bluetooth-Tasten (`MediaSession`)
- Pause bei Audio-Fokus-Verlust (Anruf oder andere App) und Weiter danach; Pause, wenn Kopfhörer abgezogen werden
- Die Wiedergabe läuft weiter, wenn der Song-Screen geschlossen wird
- Die Session wird gespeichert: Nach einem App-Neustart ist der letzte Titel an der letzten Position geladen, Play setzt dort fort
- Nicht abspielbare Titel werden übersprungen und gemeldet

## Liedtexte entfernen

Der LRC-Teil ist ein eigener Baustein und lässt sich komplett entfernen. Die App baut danach ohne Liedtexte weiter.

1. Ordner `app/src/main/java/io/github/ege16tan/litwave/lyrics/` löschen.
2. In `PlayerActivity.java` alle Zeilen zwischen `// LYRICS-BEGIN` und `// LYRICS-END` löschen (4 kleine Blöcke).
3. In `app/src/main/res/layout/activity_player.xml` die beiden `<include layout="@layout/lyrics_button" … />`, `<include layout="@layout/lyrics_chip" … />` und `<include layout="@layout/lyrics_panel" … />` löschen.
4. Diese Dateien löschen: `res/layout/lyrics_button.xml`, `res/layout/lyrics_chip.xml`, `res/layout/lyrics_panel.xml`, `res/values/strings_lyrics.xml`, `res/drawable/lyrics_ic_lyrics.xml`, `res/drawable/lyrics_bg_panel.xml`, `res/drawable/lyrics_bg_chip.xml`.
5. Fertig. `res/drawable/ic_close.xml` bleibt, weil die Suche es auch nutzt.

`.lilt` ist noch offen und kann den LRC-Teil später ersetzen oder ergänzen.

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
