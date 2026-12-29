# Litwave – Roadmap

Diese Datei ist der Arbeitsplan. Ich gehe die Phasen der Reihe nach durch und aktualisiere den Status. Jede Phase endet mit einem neuen GitHub-Release (APK über Obtainium) und einem Test auf dem Handy.

Status: `[ ]` offen · `[~]` in Arbeit · `[x]` fertig

| Phase | Thema | Version | Status |
| --- | --- | --- | --- |
| 1 | Metadaten lesen | 0.5.0 | [ ] |
| 2 | Haupt-UI komplett | 0.6.0 | [ ] |
| 3 | Song-Screen und Wiedergabe komplett | 0.7.0 | [ ] |
| 4 | Liedtexte (LRC, entfernbar) | 0.8.0 | [ ] |
| 5 | Hintergrund, Stabilität, Feinschliff | 0.9.0 | [ ] |

## Regeln

- Java ohne AndroidX und ohne externe Bibliotheken (wie bisher).
- Feste Release-Signatur über GitHub Actions. Der Keystore bleibt in den GitHub-Secrets.
- Jede Phase: bauen, Release veröffentlichen, auf dem Handy prüfen.
- Liedtexte sind ein eigener, entfernbarer Baustein (siehe Phase 4). `.lilt` kommt später; die Entscheidung ist offen.

## Ist-Stand (0.4.0)

Fertig:
- Berechtigung für Audio, Ordner-Auswahl, Tab „Ordner“
- Titel, Alben und Ordner aus MediaStore
- Wiedergabe mit Play/Pause, Zurück/Weiter, Shuffle, Repeat, Seek
- Song-Screen mit Cover (eingebettetes Bild), Titel und Interpret
- Lyrics-Knopf und leeres Lyrics-Panel

Offen (Inhalt dieser Roadmap):
- Metadaten kommen nur aus MediaStore: wenige Felder, keine Tracknummer, kein Jahr, keine echten Cover in den Listen
- Suchknopf, Sortierung, Favoriten, Shuffle-Start und Warteschlange ohne Funktion
- Im Song-Screen ohne Funktion: Lautstärke, Equalizer, Mehr-Menü, Favorit, Plus; oberer Repeat-Knopf hat keine eigene Funktion; Repeat wiederholt nur die ganze Liste
- Liedtexte sind nur ein Platzhalter

## Phase 1 – Metadaten lesen (0.5.0) [ ]

Ziel: Litwave liest die Tags direkt aus den Audiodateien.

- [ ] Tags lesen: Titel, Interpret, Album, Album-Interpret, Tracknummer, Discnummer, Jahr, Genre, Dauer
- [ ] Formate: MP3, M4A/AAC, FLAC, OGG; Fallback auf MediaStore, wenn ein Tag fehlt
- [ ] Fehlende Werte sauber ersetzen („Unbekannter Interpret“, „Unbekanntes Album“, Dateiname)
- [ ] Cover aus der Datei laden: als Thumbnail in Liste und Mini-Player, groß im Song-Screen
- [ ] Speicher für Cover begrenzen (verkleinert dekodieren, Cache)
- [ ] Metadaten-Cache: beim erneuten Scan nur geänderte Dateien neu lesen
- [ ] Alben nach Album-Interpret und Album gruppieren, nicht nur nach Albumname
- [ ] Titel in Alben nach Disc- und Tracknummer sortieren, sonst nach Name
- [ ] Test: MP3, FLAC, M4A und OGG mit und ohne Tags, Umlaute, große Cover

## Phase 2 – Haupt-UI komplett (0.6.0) [ ]

Ziel: Jeder Knopf auf dem Hauptbildschirm hat eine Funktion.

- [ ] Suche (Lupe): filtert Titel, Alben und Ordner nach Titel, Interpret, Album und Ordner; ohne Treffer erscheint ein Hinweis
- [ ] Sortierung („Name“): Dialog mit Name, Interpret, Album, Dauer, Datum; Auswahl wird gespeichert
- [ ] Favoriten (Herz in der Liste): filtert auf Favoriten; Favoriten werden lokal gespeichert
- [ ] Favoriten-Herz pro Song in Liste und Song-Screen; Zustand ist sichtbar
- [ ] Zufallswiedergabe (Shuffle-Knopf in der Liste): startet die aktuelle Liste in zufälliger Reihenfolge
- [ ] Warteschlange (Symbol im Mini-Player): zeigt die aktuelle Liste, Sprung zu einem Titel, Entfernen
- [ ] Breadcrumb passt immer zu Tab, Ordner, Suche und Filter; Rückweg zu „Alle Ordner“
- [ ] Mini-Player: echtes Cover, dünner Fortschrittsbalken, Play startet bei leerem Player den ersten sichtbaren Titel
- [ ] Liste: Cover-Thumbnail, Favoriten-Markierung, Dauer; leere Zustände prüfen

## Phase 3 – Song-Screen und Wiedergabe komplett (0.7.0) [ ]

Ziel: Jeder Knopf im Song-Screen funktioniert, die Wiedergabe ist stabil.

- [ ] Repeat: drei Zustände (aus, alle, einer), gespeichert; beide Repeat-Knöpfe zeigen den Zustand
- [ ] Lautstärke (oben): Regler für die Medienlautstärke
- [ ] Equalizer (oben): Geräte-Equalizer öffnen; wenn nicht vorhanden, klare Meldung
- [ ] Mehr-Menü (oben): Titelinfo (alle Metadaten, Pfad, Format), „Ordner anzeigen“, „In Warteschlange“
- [ ] Favorit und Plus in der Aktionszeile: Favorit umschalten; Plus legt den Titel in die Warteschlange (am Ende oder als Nächstes)
- [ ] Shuffle: „Zurück“ nutzt die echte Zufalls-Historie, kein Sprung zum vorherigen Listenplatz
- [ ] Audio-Fokus: Pause bei Anruf oder anderer App, danach passend weiter
- [ ] Kopfhörer abgezogen: Pause
- [ ] Fehlerbehandlung: nicht abspielbare Datei überspringen und melden; Dauer und Seek bleiben korrekt
- [ ] Layout auf kleinen Bildschirmen und im Querformat prüfen (Cover skalieren oder scrollen)
- [ ] Test: alle Knöpfe, Kopfhörer, Anruf, defekte Datei, langer Titel

## Phase 4 – Liedtexte (LRC) – austauschbar und entfernbar (0.8.0) [ ]

Ziel: Der Lyrics-Knopf zeigt echte Liedtexte. Der LRC-Teil ist ein eigener Baustein, den man später komplett löschen kann.

- [ ] Eigenes Paket `lyrics`: Modell, LRC-Parser, Lade-Logik; `PlayerActivity` ruft nur einen Einsprungpunkt auf
- [ ] Datei `<Songname>.lrc` im selben Ordner suchen (gleicher Name wie die Audiodatei)
- [ ] LRC lesen: Zeitmarken `[mm:ss.xx]`, mehrere Marken pro Zeile, Tags `[ti:]`, `[ar:]`, `[al:]`, `[offset:]`
- [ ] Liedtext im Panel anzeigen; aktuelle Zeile markieren und automatisch mitscrollen
- [ ] Zeile antippen springt zur Stelle; Panel folgt Songwechsel und Pause
- [ ] Kein Liedtext: bisheriger leerer Zustand mit Hinweis
- [ ] Entfernbar: alle Dateien im Paket `lyrics`, alle Texte mit Präfix `lyrics_`; Anleitung in README („Liedtexte entfernen“), App baut danach ohne LRC weiter
- [ ] `.lilt` bleibt offen und kommt später; LRC ist nur der erste, leicht ersetzbare Schritt
- [ ] Test: LRC mit und ohne Tags, Offset, mehrere Zeitmarken, Zeile antippen, Songwechsel

## Phase 5 – Hintergrund, Stabilität, Feinschliff (0.9.0) [ ]

Ziel: Musik läuft zuverlässig weiter, auch wenn die App nicht im Vordergrund ist.

- [ ] Wiedergabe im Hintergrund mit Benachrichtigung (Play/Pause, Zurück/Weiter, Cover, Titel)
- [ ] Steuerung auf dem Sperrbildschirm
- [ ] Wiedergabe setzt nach App-Neustart dort fort, wo sie war (Titel und Position)
- [ ] Kopfhörer- und Bluetooth-Tasten für Play/Pause/Weiter
- [ ] App spielt weiter, wenn der Song-Screen geschlossen wird
- [ ] Feinschliff: Abstände, Schriften, dunkles Design, Inhaltsbeschreibungen
- [ ] Abschluss-Test: kompletter Durchlauf auf dem Handy, Update über Obtainium

## Später / offen

- `.lilt`-Format einbinden (Spec im Repo `lilt` klären, Parser bauen); ersetzt Phase 4 oder kommt dazu
- Playlists
- Metadaten bearbeiten
- Tablet- und Querformat-Layout
