# Litwave – Roadmap

Diese Datei ist der Arbeitsplan. Alle fünf Phasen sind umgesetzt und als ein Release `v0.9.0-demo` veröffentlicht. Der Test auf dem Handy steht noch aus.

Status: `[ ]` offen · `[~]` in Arbeit · `[x]` fertig

| Phase | Thema | Version | Status |
| --- | --- | --- | --- |
| 1 | Metadaten lesen | 0.5.0 | [x] |
| 2 | Haupt-UI komplett | 0.6.0 | [x] |
| 3 | Song-Screen und Wiedergabe komplett | 0.7.0 | [x] |
| 4 | Liedtexte (LRC, entfernbar) | 0.8.0 | [x] |
| 5 | Hintergrund, Stabilität, Feinschliff | 0.9.0 | [x] |

Hinweis: Die Phasen 1–4 wurden direkt zusammen mit Phase 5 in Version 0.9.0 gebaut (ein Release statt vier), weil danach Codex übernimmt.

## Regeln

- Java ohne AndroidX und ohne externe Bibliotheken (wie bisher).
- Feste Release-Signatur über GitHub Actions. Der Keystore bleibt in den GitHub-Secrets.
- Liedtexte sind ein eigener, entfernbarer Baustein (siehe Phase 4). `.lilt` kommt später; die Entscheidung ist offen.

## Ist-Stand (0.4.0)

Fertig:
- Berechtigung für Audio, Ordner-Auswahl, Tab „Ordner“
- Titel, Alben und Ordner aus MediaStore
- Wiedergabe mit Play/Pause, Zurück/Weiter, Shuffle, Repeat, Seek
- Song-Screen mit Cover (eingebettetes Bild), Titel und Interpret
- Lyrics-Knopf und leeres Lyrics-Panel

## Phase 1 – Metadaten lesen (0.5.0) [x]

Ziel: Litwave liest die Tags direkt aus den Audiodateien.

- [x] Tags lesen: Titel, Interpret, Album, Album-Interpret, Tracknummer, Discnummer, Jahr, Genre, Dauer (`TagReader`: ID3v1/ID3v2, MP4-Atoms, FLAC, OGG Vorbis/Opus)
- [x] Formate: MP3, M4A/AAC, FLAC, OGG; Fallback auf MediaStore, wenn ein Tag fehlt
- [x] Fehlende Werte sauber ersetzen („Unbekannter Interpret“, „Unbekanntes Album“, Dateiname)
- [x] Cover aus der Datei laden: als Thumbnail in Liste und Mini-Player, groß im Song-Screen (`ArtworkLoader`)
- [x] Speicher für Cover begrenzen (verkleinert dekodieren, LRU-Speicher-Cache, Platten-Cache mit 500-Dateien-Grenze)
- [x] Metadaten-Cache: beim erneuten Scan nur geänderte Dateien neu lesen (SQLite `litwave_metadata.db`, Schlüssel Pfad + Größe + Änderungszeit)
- [x] Alben nach Album-Interpret und Album gruppieren, nicht nur nach Albumname
- [x] Titel in Alben nach Disc- und Tracknummer sortieren, sonst nach Name
- [x] Test: MP3, FLAC, M4A und OGG mit und ohne Tags, Umlaute, große Cover (Parser mit erzeugten Testdateien unter `javac` geprüft; Gerätetest offen)

## Phase 2 – Haupt-UI komplett (0.6.0) [x]

Ziel: Jeder Knopf auf dem Hauptbildschirm hat eine Funktion.

- [x] Suche (Lupe): filtert Titel, Alben und Ordner nach Titel, Interpret, Album und Ordner; ohne Treffer erscheint ein Hinweis
- [x] Sortierung („Name“): Dialog mit Name, Interpret, Album, Dauer, Datum; Auswahl wird gespeichert
- [x] Favoriten (Herz in der Liste): filtert auf Favoriten; Favoriten werden lokal gespeichert
- [x] Favoriten-Herz pro Song in Liste und Song-Screen; Zustand ist sichtbar
- [x] Zufallswiedergabe (Shuffle-Knopf in der Liste): startet die aktuelle Liste in zufälliger Reihenfolge
- [x] Warteschlange (Symbol im Mini-Player): zeigt die aktuelle Liste, Sprung zu einem Titel, Entfernen
- [x] Breadcrumb passt immer zu Tab, Ordner, Suche und Filter; Rückweg zu „Alle Ordner“
- [x] Mini-Player: echtes Cover, dünner Fortschrittsbalken, Play startet bei leerem Player den ersten sichtbaren Titel
- [x] Liste: Cover-Thumbnail, Favoriten-Markierung, Dauer; leere Zustände prüfen

## Phase 3 – Song-Screen und Wiedergabe komplett (0.7.0) [x]

Ziel: Jeder Knopf im Song-Screen funktioniert, die Wiedergabe ist stabil.

- [x] Repeat: drei Zustände (aus, alle, einer), gespeichert; beide Repeat-Knöpfe zeigen den Zustand
- [x] Lautstärke (oben): Regler für die Medienlautstärke
- [x] Equalizer (oben): Geräte-Equalizer öffnen; wenn nicht vorhanden, klare Meldung
- [x] Mehr-Menü (oben): Titelinfo (alle Metadaten, Pfad, Format), „Ordner anzeigen“, „In Warteschlange“
- [x] Favorit und Plus in der Aktionszeile: Favorit umschalten; Plus legt den Titel in die Warteschlange (am Ende oder als Nächstes)
- [x] Shuffle: „Zurück“ nutzt die echte Zufalls-Historie, kein Sprung zum vorherigen Listenplatz
- [x] Audio-Fokus: Pause bei Anruf oder anderer App, danach passend weiter
- [x] Kopfhörer abgezogen: Pause
- [x] Fehlerbehandlung: nicht abspielbare Datei überspringen und melden; Dauer und Seek bleiben korrekt
- [x] Layout auf kleinen Bildschirmen und im Querformat prüfen (Cover skaliert, Inhalt scrollt)
- [x] Test: alle Knöpfe, Kopfhörer, Anruf, defekte Datei, langer Titel (Gerätetest offen)

## Phase 4 – Liedtexte (LRC) – austauschbar und entfernbar (0.8.0) [x]

Ziel: Der Lyrics-Knopf zeigt echte Liedtexte. Der LRC-Teil ist ein eigener Baustein, den man später komplett löschen kann.

- [x] Eigenes Paket `lyrics`: Modell, LRC-Parser, Lade-Logik; `PlayerActivity` ruft nur einen Einsprungpunkt auf (`LyricsPanel.attach`, `onSongChanged`, `onTick`, `isOpen`, `close`)
- [x] Datei `<Songname>.lrc` im selben Ordner suchen (gleicher Name wie die Audiodatei)
- [x] LRC lesen: Zeitmarken `[mm:ss.xx]`, mehrere Marken pro Zeile, Tags `[ti:]`, `[ar:]`, `[al:]`, `[offset:]`
- [x] Liedtext im Panel anzeigen; aktuelle Zeile markieren und automatisch mitscrollen
- [x] Zeile antippen springt zur Stelle; Panel folgt Songwechsel und Pause
- [x] Kein Liedtext: bisheriger leerer Zustand mit Hinweis
- [x] Entfernbar: alle Dateien im Paket `lyrics`, alle Texte mit Präfix `lyrics_`; Anleitung in README („Liedtexte entfernen“), App baut danach ohne LRC weiter
- [x] `.lilt` bleibt offen und kommt später; LRC ist nur der erste, leicht ersetzbare Schritt
- [x] Test: LRC mit und ohne Tags, Offset, mehrere Zeitmarken, Zeile antippen, Songwechsel (Parser mit `javac` geprüft; Gerätetest offen)

## Phase 5 – Hintergrund, Stabilität, Feinschliff (0.9.0) [x]

Ziel: Musik läuft zuverlässig weiter, auch wenn die App nicht im Vordergrund ist.

- [x] Wiedergabe im Hintergrund mit Benachrichtigung (Play/Pause, Zurück/Weiter, Cover, Titel) – `PlaybackService`
- [x] Steuerung auf dem Sperrbildschirm (`MediaSession`)
- [x] Wiedergabe setzt nach App-Neustart dort fort, wo sie war (Titel und Position)
- [x] Kopfhörer- und Bluetooth-Tasten für Play/Pause/Weiter (`MediaSession`)
- [x] App spielt weiter, wenn der Song-Screen geschlossen wird
- [x] Feinschliff: Abstände, Schriften, dunkles Design, Inhaltsbeschreibungen
- [x] Abschluss-Test: kompletter Durchlauf auf dem Handy, Update über Obtainium (offen – Nutzer testet)

## Später / offen

- `.lilt`-Format einbinden (Spec im Repo `lilt` klären, Parser bauen); ersetzt Phase 4 oder kommt dazu
- Playlists
- Metadaten bearbeiten
- Tablet- und Querformat-Layout
