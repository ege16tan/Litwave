# Litwave

Android-Musikplayer in Java (ohne AndroidX, ohne externe Bibliotheken). Litwave liest die Musik vom Gerät, liest Tags direkt aus den Audiodateien und spielt Songs mit Song-Screen, Warteschlange, Benachrichtigung, Liedtexten (lokal und online) und Playlisten ab.

- Paket: `io.github.ege16tan.litwave`
- Label: `Litwave`
- Version: `0.10.0`
- Android: minSdk 24 (Android 7.0+), targetSdk 35
- Art: native Android-App in Java (kein Flutter)

## Funktionen

### Hauptbildschirm

- **Berechtigung:** Beim ersten Start fragt Litwave nach Zugriff auf Audio (Android 13+: „Musik und Audio“, älter: Speicher) und zusätzlich nach Benachrichtigungen (Android 13+). Ohne Audio-Berechtigung zeigt die App einen Hinweis mit Button.
- **Menü (Drei Punkte oben rechts):** „Playlisten“ öffnet die Playlist-Ansicht, „Ordner scannen“ öffnet die Ordner-Auswahl mit Häkchen, „Erneut suchen“ liest die Bibliothek neu ein.
- **Tabs:** Titel, Alben und Ordner. Alben werden nach Album-Interpret und Album gruppiert, innerhalb eines Albums nach Disc- und Tracknummer sortiert.
- **Suche (Lupe):** Die Suche prüft Titel, Interpret, Album, Album-Interpret, Ordner, Pfad, Dateiname, Genre, Jahr und Format. Mehrere Wörter werden mit UND verknüpft (alle müssen passen). Groß-/Kleinschreibung und Umlaute spielen keine Rolle („fur“ findet „Für“, „strasse“ findet „Straße“). Während der Suche stehen Treffer oben, die nach Relevanz sortiert sind (exakter Titel, Titel-Anfang, Titel-Wort, Titel enthält, Interpret, Album, Rest), danach gilt die gewählte Sortierung. Die Treffer zeigen die Suchwörter fett in Akzentfarbe. Ein X im Suchfeld löscht die Eingabe, ein zweites X (neben dem Feld) oder Zurück schließt die Suche. Der Breadcrumb zeigt die Trefferzahl („Suche: „…“ · 12 Treffer“).
- **Sortierung:** Tipp auf die Sortierzeile („Name“) öffnet Name, Interpret, Album, Dauer und Datum. Die Auswahl wird gespeichert.
- **Favoriten:** Das Herz in der Sortierzeile filtert auf Favoriten. Das Herz an jedem Titel schaltet den Favoriten um. Favoriten werden lokal gespeichert.
- **Zufallswiedergabe (Shuffle-Knopf):** startet die sichtbare Liste in zufälliger Reihenfolge.
- **Liste:** Cover-Thumbnail mit abgerundeten Ecken, Titel, Interpret, Dauer und Favoriten-Herz; Zeilen mit Ripple-Feedback.
- **Mini-Player:** echtes Cover, Titel, Interpret, Zurück, Play/Pause, Weiter, Warteschlange und ein dünner Fortschrittsbalken. Play bei leerem Player startet den ersten sichtbaren Titel.
- **Warteschlange:** Symbol im Mini-Player. Tipp auf einen Titel springt dorthin, X entfernt ihn.
- **Breadcrumb:** zeigt Tab, Ordner, Suche (mit Trefferzahl) und Filter. „‹ Alle Ordner“ setzt den Ordnerfilter zurück.

### Song-Screen

- Großes Cover (eingebettetes Bild oder Farbverlauf), Titel, Interpret
- Fortschrittsleiste mit Zeiten zum Spulen
- Shuffle, Zurück, Play/Pause (runder Knopf), Weiter, Wiederholen: drei Zustände (aus, alle, einer), gespeichert. Beide Repeat-Knöpfe zeigen den Zustand. „Zurück“ nutzt bei Shuffle die echte Zufalls-Historie.
- Herz (Favorit umschalten) und Plus (als Nächstes oder am Ende in die Warteschlange)
- Lautstärke-Regler für die Medienlautstärke; Equalizer öffnet den Geräte-Equalizer, sonst erscheint eine Meldung
- Drei-Punkte-Menü: Titelinfo (alle Metadaten, Pfad, Format), Tempo, Einschlaftimer, Zu Playlist hinzufügen, Ordner anzeigen, In Warteschlange
- **Tempo:** Wiedergabegeschwindigkeit 0,5×, 0,75×, 1,0×, 1,25×, 1,5×, 2,0×. Das Tempo gilt für die laufende Sitzung; wenn ein Gerät das Tempo nicht unterstützt, erscheint ein Hinweis.
- **Einschlaftimer:** Aus, 5, 10, 15, 30 oder 60 Minuten oder „Nach diesem Titel“. Nach Ablauf pausiert Litwave die Wiedergabe; „Nach diesem Titel“ stoppt am Ende des aktuellen Titels. Der Timer gilt für die laufende Sitzung.
- Das Layout scrollt auf kleinen Bildschirmen; im Querformat und auf Tablets ist der Player zweispaltig (Cover links, Bedienung rechts)

### Große Bildschirme, Querformat und Tastatur

- **Querformat (Handy):** Der Song-Screen zeigt Cover und Bedienung nebeneinander (`res/layout-land/activity_player.xml`).
- **Tablets (ab 600 dp Breite):** Der Song-Screen ist zweispaltig (`res/layout-sw600dp/activity_player.xml`). Ab 720 dp Breite zeigt der Hauptbildschirm den Inhalt in einer zentrierten Spalte (`res/layout-sw720dp/activity_main.xml`).
- **Mehrfenster:** `android:resizeableActivity="true"` – die App lässt sich im Split-Screen, in freien Fenstern, auf ChromeOS und mit Samsung DeX nutzen.
- **Tastatur:** Im Song-Screen Leertaste oder Enter = Play/Pause, ←/→ = 5 Sekunden zurück/vor, Esc = Liedtexte schließen oder Player verlassen. Auf dem Hauptbildschirm öffnet Strg+F die Suche, Esc schließt die Suche.
- **PC:** Litwave ist eine native Android-App in Java, kein Flutter. Die Layouts sind für Tablets, Querformat, Chromebooks und DeX vorbereitet. Eine eigene Windows-/macOS-/Linux-Version ist nicht Teil dieses Codes; dafür wäre eine Neuentwicklung (z. B. mit Flutter) oder ein separates Desktop-Programm nötig. Die Entscheidung ist offen.

### Metadaten

- Tags direkt aus der Datei: MP3 (ID3v1 und ID3v2.2/2.3/2.4), M4A/AAC (MP4-Atoms), FLAC (Vorbis-Kommentar), OGG Vorbis und Opus
- Felder: Titel, Interpret, Album, Album-Interpret, Tracknummer, Discnummer, Jahr, Genre, Dauer
- Fehlende Werte kommen aus MediaStore, sonst Dateiname, „Unbekannter Interpret“ oder „Unbekanntes Album“
- Cover werden verkleinert geladen und in einem Speicher-Cache (LRU) und Platten-Cache (`cache/artwork`, begrenzt auf 500 Dateien) gehalten
- Metadaten-Cache (SQLite `litwave_metadata.db`): unveränderte Dateien werden beim nächsten Scan nicht neu gelesen
- `TagReader` ist reines Java ohne Android-Klassen und mit `javac` testbar

### Liedtexte (lokal und online)

- Eigenes Paket `io.github.ege16tan.litwave.lyrics`
- **Lokal, in dieser Reihenfolge:**
  1. Datei mit demselben Namen wie die Audiodatei und der Endung `.lrc` im selben Ordner
  2. Eingebettete Liedtexte aus den Tags: MP3 (ID3v2 `USLT` als Klartext, `SYLT` als getakteter Text – Millisekunden werden in LRC umgewandelt), FLAC/OGG/Opus (Vorbis-Kommentar `SYNCEDLYRICS`, `LYRICS`, `UNSYNCEDLYRICS`), M4A/MP4 (`©lyr`, `©lrc`)
- **LRC:** `[mm:ss]`, `[mm:ss.xx]`, `[mm:ss.xxx]`, mehrere Zeitmarken pro Zeile, Tags `[ti:]`, `[ar:]`, `[al:]`, `[offset:]`; LRC ohne Zeitmarken wird als Klartext angezeigt
- **Online (LRCLIB):** Wenn lokal kein Liedtext gefunden wird und das Panel offen ist, sucht Litwave automatisch online bei LRCLIB (`https://lrclib.net`, kostenlos, kein Schlüssel, HTTPS). Gesucht wird nach Titel und Interpret; bei unbekanntem Interpreten nur nach Titel. Litwave wählt den besten Treffer (getakteter Text vor Klartext, passende Dauer, passender Interpret). Mit „Titel/Interpret ändern“ lässt sich manuell suchen, „Online suchen“ bzw. „Erneut suchen“ startet die Suche neu.
- **Cache:** Gefundene Liedtexte werden 30 Tage, „nicht gefunden“ 6 Stunden lokal im Cache (`cache/lyrics`) gehalten, damit nicht bei jedem Öffnen neu geladen wird.
- **Anzeige:** Getaktete Texte heben die aktuelle Zeile hervor und scrollen mit; Tipp auf eine Zeile springt zur Stelle. Klartext ohne Zeitmarken wird ohne Hervorhebung und ohne Sprungfunktion gelesen. Die Quelle steht klein unter dem Titel („Gefunden in Datei oder Titel-Tags“ oder „Quelle: LRCLIB · Titel – Interpret“). Das Panel folgt dem Songwechsel. Zustände: wird geladen, Suche online, kein Liedtext gefunden, keine Internetverbindung.
- **Berechtigung:** `android.permission.INTERNET` (nur für die Online-Suche)

### Playlisten

- **Öffnen:** Drei-Punkte-Menü auf dem Hauptbildschirm → „Playlisten“
- **Anlegen und löschen:** „Neue Playlist“ fragt nach dem Namen (gleiche Namen werden nicht doppelt erlaubt, Groß-/Kleinschreibung egal). Das Papierkorb-Symbol löscht eine Playlist nach Rückfrage.
- **Füllen:** In einer Playlist zeigt „Titel hinzufügen“ eine Mehrfachauswahl aller Titel, die noch nicht in der Playlist sind. Das X an einer Zeile entfernt einen Titel direkt.
- **Abspielen:** „Playlist abspielen“ startet ab dem ersten Titel, Tipp auf einen Titel ab dieser Stelle.
- **Speicherort:** `filesDir/playlists.json` (lokal auf dem Gerät, `PlaylistStore`)
- **Aus dem Player:** Im Drei-Punkte-Menü des Song-Screens legt „Zu Playlist hinzufügen“ den aktuellen Titel in eine bestehende Playlist oder in eine neue.

### Hintergrund

- Foreground-Service `PlaybackService` mit Benachrichtigung (Cover, Titel, Interpret, Zurück/Play/Pause/Weiter)
- Steuerung auf dem Sperrbildschirm und über Kopfhörer-/Bluetooth-Tasten (`MediaSession`)
- Pause bei Audio-Fokus-Verlust (Anruf oder andere App) und Weiter danach; Pause, wenn Kopfhörer abgezogen werden
- Die Wiedergabe läuft weiter, wenn der Song-Screen geschlossen wird
- Die Session wird gespeichert: Nach einem App-Neustart ist der letzte Titel an der letzten Position geladen, Play setzt dort fort
- Nicht abspielbare Titel werden übersprungen und gemeldet

## Liedtexte entfernen

Der Liedtext-Teil (lokal und online) ist ein eigener Baustein und lässt sich komplett entfernen. Die App baut danach ohne Liedtexte weiter.

1. Den Ordner `app/src/main/java/io/github/ege16tan/litwave/lyrics/` löschen (enthält auch `LrclibClient.java` und `LyricsCache.java`).
2. In `PlayerActivity.java` alle Zeilen zwischen `// LYRICS-BEGIN` und `// LYRICS-END` löschen. Das sind **sechs** kleine Blöcke.
3. In `app/src/main/res/layout/activity_player.xml` sowie in den Layout-Varianten `app/src/main/res/layout-land/activity_player.xml` und `app/src/main/res/layout-sw600dp/activity_player.xml` jeweils die drei `<include>`-Elemente für `@layout/lyrics_button`, `@layout/lyrics_chip` und `@layout/lyrics_panel` löschen.
4. Diese Dateien löschen:
   - `res/layout/lyrics_button.xml`
   - `res/layout/lyrics_chip.xml`
   - `res/layout/lyrics_panel.xml`
   - `res/values/strings_lyrics.xml`
   - `res/drawable/lyrics_ic_lyrics.xml`
   - `res/drawable/lyrics_bg_panel.xml`
   - `res/drawable/lyrics_bg_chip.xml`
   - `res/drawable/lyrics_bg_button_primary.xml`
   - `res/drawable/lyrics_bg_button_secondary.xml`
5. Optional: `<uses-permission android:name="android.permission.INTERNET" />` aus `AndroidManifest.xml` entfernen (die App nutzt das Netz nur für die Online-Liedtexte). `TagReader.readLyrics` wird danach nicht mehr aufgerufen und kann als toter Code bleiben oder mit entfernt werden.
6. Fertig. `res/drawable/ic_close.xml` bleibt, weil die Suche es auch nutzt.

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
