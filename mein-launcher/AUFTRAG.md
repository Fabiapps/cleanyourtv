# Auftrag: CleanYourTV-Launcher zu meinem eigenen TV-Launcher umbauen

Lies zuerst diese Datei, dann `DESIGN.md`, dann die Bilder in `Referenzfoto/`, dann die README und den Code unter `launcher/`.
Arbeite in Phasen. Nach jeder Phase: bauen, auf dem TV installieren, Screenshot ziehen, mit der Referenz vergleichen,
mir kurz berichten und **auf mein OK warten**, bevor du die nächste Phase beginnst.

## Ausgangslage

- Repo: mein Fork von CleanYourTV (`Fabiapps/cleanyourtv`), Arbeits-Branch `mein-launcher`. Original als Remote `upstream`.
- Basis ist der vorhandene Launcher unter `launcher/` (Java, Android-Views, MIT-Lizenz). Er ist auf meinem Board getestet.
  **Behalte seine bewährten Teile**: Home-Übernahme, Umgang mit setupwraith, Tasten-Dienste (Input/Home-Key-Service),
  Eingänge-Umschaltung, `config.xml`/Theme-Mechanik, Build-Skript.
  **Ersetze das Aussehen** komplett durch `DESIGN.md` und ergänze die neuen Funktionen unten.
- Lizenz: MIT-Hinweis des Originals behalten, Font-/Icon-Lizenzen bündeln.
- Halte die Änderungen möglichst in eigenen Dateien/Klassen, damit spätere `git pull upstream main` wenig Konflikte geben.

## Verhältnis zu CLAUDE.md / AGENTS.md / PROMPT.md des Originals

- Das Original-`PROMPT.md` im Hauptordner ist **nicht** dein Auftrag. Dein Auftrag ist diese Datei.
- `AGENTS.md` beschreibt Regeln für Beiträge zum Original (u. a. kein `INTERNET`, keine neuen Abhängigkeiten,
  APK-Größengrenze 576 KB, nur `config.xml` ändern). **Diese gelten für meinen Fork bewusst nicht**: Hier sind
  `INTERNET` (für Home Assistant und den QR-Upload), neue Abhängigkeiten und größere Umbauten erlaubt.
  Es gibt keine Pull Requests ans Original.
- **Weiter gelten** die Sicherheitsregeln aus `AGENTS.md` für den Fernseher: nichts deinstallieren, Home-Schutz,
  setupwraith-WLAN-Prüfung, keine Factory-Pakete starten, keine Android-Kernpakete deaktivieren,
  keine IPs/Kennungen in Commits.
- Bei Widersprüchen gilt diese Datei.

## Gerät

- TCL 55QM8B (intern „Smart TV Pro“, Board **G08**), **Android 14 / Google TV**, SDK 34, MediaTek, Build `tcl9618-user 14 UTT2.250416.001 AU02`
- `ro.adb.secure=1`. ADB über Port 5555, IP: frag mich (nicht ins Repo schreiben – der Fork ist öffentlich)
- Bereits entrümpelt mit `meine-liste.txt`. Google-TV-Launcher (`com.google.android.apps.tv.launcherx`) und
  Einrichtungsassistent (`com.google.android.tungsten.setupwraith`) sind **noch aktiv**.
- Schwache Hardware: vermutlich 4× Cortex-A55 + Mali-G52. Prüfe mit `/proc/cpuinfo`, `/proc/meminfo`.

## Tech

- Bleib bei Java und Views (keine Umstellung auf Compose/Kotlin).
- Federn: `androidx.dynamicanimation` (`SpringAnimation`) mit den Werten aus `DESIGN.md` Abschnitt 5.
  Animationen nur über `scaleX/Y`, `alpha`, `translation` (Hardware-Layer), nie über Layoutgrößen.
- Formen-Morph (eine Stelle): `androidx.graphics:graphics-shapes` (`RoundedPolygon`, `Morph`) und auf ein `Canvas` zeichnen.
- Farbschema aus dem Wallpaper: Material Color Utilities (Java, Apache 2.0). Prüfe, wie es aktuell eingebunden wird.
- Schrift: Roboto Flex (OFL) statt der bisherigen Schrift (Outfit), Lizenztext bündeln. Wenn Roboto Flex
  messbar Speicher oder Startzeit kostet: sag es mir, Outfit ist als Ausweichlösung schon im Projekt.
- **Recherchiere aktuelle stabile Versionen** neuer Abhängigkeiten. Halte dich an die JDK-/SDK-Vorgaben der README.

## Bauen & Installieren – WICHTIG

- `launcher/build-and-install.sh` macht den Launcher normalerweise sofort zum Standard-Home.
  **Während der Phasen 1–3 nur mit `STOCK_LAUNCHER=none`** ausführen (laut Skript wird dann nichts deaktiviert und
  der Google-TV-Launcher bleibt Home) – prüfe das im Skript, bevor du es startest. Alternativ nur bauen (Gradle)
  und das APK installieren. Öffnen per `adb shell am start -n …`.
  `HOME_KEY_SERVICE` und andere Tasten-Dienste in diesen Phasen **nicht** einschalten.
- Wenn `adb install` auf Android 14 hängt: APK per `adb push` kopieren und `adb shell pm install -r <pfad>`.
- Performance nur mit **Release-Builds** beurteilen.
- Screenshots: `tools/tv.py --screenshot shots/<name>.png [TASTE]`. Tasten per `adb shell input keyevent`.

## Phase 1 – Neues Aussehen

- Layout und Komponenten gemäß `DESIGN.md`: Kopfzeile (Begrüßung, Uhr, Datum), drei Pillen (Eingänge, Netzwerk,
  Einstellungen), Banner (vorerst Beispieldaten für Zuhause + echtes „Zuletzt geöffnet“), App-Reihe mit echten
  App-Bannern, „Alle Apps“-Raster.
- Vorhandene Funktionen weiterverwenden: Dock-Apps/Reihenfolge, Eingänge-Dropdown, Netzwerk-Anzeige, Einstellungen.
- „Zuletzt geöffnet“: Der Launcher merkt sich selbst, welche App er zuletzt gestartet hat (keine Zusatzberechtigung).
- Fokus: ein Fokus pro Moment, Federn und Navigation exakt nach `DESIGN.md` (Abschnitte 5 und 7).
  Der bisherige „springende Glas-Highlight“ des Originals entfällt zugunsten von Skalierung + Ring + Radius.
- Ein mitgeliefertes Standard-Wallpaper.

## Phase 2 – Wallpaper per QR-Code + Farben + Glas

- Launcher-Einstellungen → „Wallpaper ändern“: TV zeigt QR-Code + 6-stellige PIN.
- Dafür startet ein **kleiner HTTP-Server nur, solange dieser Bildschirm offen ist**, nur im lokalen Netz,
  zufälliger Port, PIN-Pflicht, Upload-Limit **30 MB**, nach Upload oder Schließen sofort beenden.
- Upload-Seite: schlicht, mobil, deutsch, Dateiauswahl + Vorschau + „Als Wallpaper setzen“.
- Bildverarbeitung: beim Dekodieren verkleinern (kein volles 50-MP-Bitmap im Speicher), EXIF-Drehung beachten,
  JPG/PNG/HEIC, auf **16:9 mittig zuschneiden** und auf Bildschirmgröße skalieren.
  Option für Hochkant-Fotos: „ganz zeigen“ (Foto mittig, Seiten mit weichgezeichneter Kopie gefüllt).
- Danach einmalig: Farbschema berechnen (Variante einstellbar, Standard „Satt/Vibrant“) und weichgezeichnete
  1/8-Kopie für das Glas erzeugen und speichern (siehe `DESIGN.md` Abschnitt 4).
- Notlösung für Tests: Bild per ADB in den Wallpaper-Ordner des Launchers legen → wird beim nächsten Start übernommen.
- Einstellung „Glas: Selektiv / Aus“.

## Phase 3 – Home Assistant im Banner

- Einstellungen: HA-URL (lokal) + Long-Lived Access Token. Token sicher speichern (Android Keystore), nie loggen.
- Szenen frei konfigurierbar (Name, `scene.*`-Entity, Icon), Standard: Filmabend, Gemütlich, Hell, Alles aus.
  Auslösen per REST (`scene.turn_on`). Aktive Szene merken, Szenen-Symbol morpht zur Form der Szene.
- Status-Chips konfigurierbar (z. B. Temperatur, Anzahl Lichter an, Fenster). Werte nur laden, wenn der
  Startbildschirm sichtbar ist (onResume), **kein Dauer-Polling** im Hintergrund.
- Ohne HA-Konfiguration: Banner zeigt nur „Zuletzt geöffnet“ über die volle Breite.

## Phase 4 – Startbildschirm übernehmen (erst nach meinem ausdrücklichen OK)

- Jetzt `build-and-install.sh` bzw. dessen Home-Logik verwenden. Vorher erklären, was genau passiert.
- Übernahme prüfen: `dumpsys activity activities | grep mFocusedApp` nach Druck auf HOME.
- Google-TV-Launcher erst deaktivieren, wenn der neue nachweislich als Home läuft.
- setupwraith: Vor dem Deaktivieren `dumpsys wifi | grep -o 'cname=[^ ]*'` prüfen (gespeichertes WLAN wird sonst gelöscht).
  Mich vorher fragen.
- Mit mir alle Fernbedienungstasten testen (Netflix, YouTube, Prime, Input, Einstellungen, Sprachtaste,
  Lautstärke gedrückt halten). Fehlendes über die vorhandenen Tasten-Dienste neu belegen. Vorher sagen, ob ich dabei
  die Tastenwiederholung der Lautstärke verliere (laut Original auf manchen TCL-Builds der Fall).
- Prüfen, was beim Einschalten erscheint, mich fragen: Home oder Live-TV.
- Rückweg dokumentieren (`pm enable --user 0 com.google.android.apps.tv.launcherx`, Home zurücksetzen).
  ADB muss dafür erreichbar bleiben.

## Später (nicht jetzt)

- Diashow-Szene (Album über Launcher oder Home Assistant per `androidtv.adb_command` starten).
- Wallpaper-Rotation, Wallpaper per HA-Szene.

## Regeln

1. Nichts deinstallieren. Keine Systempakete deaktivieren außer in Phase 4 wie beschrieben, nach meinem OK.
2. Performance: ein animiertes Element pro Moment, kein Live-Blur, kein Video, kein Netzwerk-Polling.
   Ruckler mit `adb shell dumpsys gfxinfo <paket>` messen und berichten.
3. Keine Markenlogos selbst zeichnen – App-Grafiken kommen ausschließlich von den installierten Apps.
4. Wenn eine API nicht so existiert wie beschrieben: im aktuellen Quellcode/API-Reference prüfen und mir sagen.
5. Regelmäßig committen und auf `origin mein-launcher` pushen. README im Launcher-Ordner aktualisieren
   (Bauen, Installieren, Rückgängig, Wallpaper ändern, Dock anpassen).
