# mein-launcher

Eigener TV-Launcher auf Basis des CleanYourTV-Launchers (MIT), Branch `mein-launcher`. Auftrag und Design:
[`../mein-launcher/AUFTRAG.md`](../mein-launcher/AUFTRAG.md), [`../mein-launcher/DESIGN.md`](../mein-launcher/DESIGN.md).

Die neue Oberfläche liegt in `app/src/main/java/com/gathin/tvhome/mein/`. `.MainActivity` ist in der Manifest-Datei
ein Alias auf `mein.HomeActivity`, damit Skripte und Tasten-Dienste des Originals unverändert weiterlaufen.
`MainActivity.java` des Originals bleibt unangetastet im Quellbaum, wird aber nicht mehr gestartet.
`MeinBridge.java` reicht paketinterne Helfer des Originals an das Unterpaket durch.

## Bauen

JDK 17 und Android SDK Platform 34 (Build-Tools 34.0.0). `local.properties` mit `sdk.dir=...` anlegen
(steht in `.gitignore`).

```sh
cd launcher
JAVA_HOME=/usr/lib/jvm/java-17-openjdk ./gradlew --no-daemon assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk (mit dem Debug-Schlüssel signiert)
```

Prüfen: `./gradlew --no-daemon testReleaseUnitTest lintRelease` (Lint ohne Fehler). Performance nur mit dem
Release-Build beurteilen.

## Installieren (Phasen 1–3: von Hand, ohne Home-Übernahme)

Nicht `build-and-install.sh` verwenden: das Skript ruft auch mit `STOCK_LAUNCHER=none`
`cmd package set-home-activity` auf. Stattdessen:

```sh
export TV_HOST=<tv ip>
tools/venv/bin/python tools/b64push.py launcher/app/build/outputs/apk/release/app-release.apk /data/local/tmp/mein.apk
tools/venv/bin/python tools/tv.py 'pm install -r /data/local/tmp/mein.apk'
tools/venv/bin/python tools/tv.py 'rm /data/local/tmp/mein.apk'
tools/venv/bin/python tools/tv.py 'am start -n com.gathin.tvhome/.MainActivity'
```

Der Google-TV-Launcher bleibt dabei Home: sein HOME-Filter hat Priorität 2 und ist als bevorzugte Home-Activity
eingetragen. Prüfen mit
`tools/tv.py 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'`.
Keine Tasten-Dienste (`HOME_KEY_SERVICE`, `INPUT_KEY_SERVICE`) einschalten.

## Rückgängig

Eigene Einstellungen, Wallpaper und Dock zurücksetzen: `tools/tv.py 'pm clear com.gathin.tvhome'`.

Der Launcher ist eine normale App und lässt sich entfernen, ohne dass der TV etwas verliert:

```sh
tools/venv/bin/python tools/tv.py 'pm uninstall com.gathin.tvhome'
```

(Das betrifft nur diese selbst installierte App, keine Systempakete.) Für Phase 4 (Home-Übernahme) kommt der
Rückweg zum Google-TV-Launcher hier dazu.

## Launcher-Einstellungen

Einstellungen-Pille (oben rechts) → „Launcher-Einstellungen“: Wallpaper ändern, Hochkant-Fotos (zuschneiden oder
ganz zeigen), Standard-Wallpaper wiederherstellen, Farbschema (Satt/Vibrant, Standard/Tonal Spot,
Bildtreu/Fidelity), Glas (Selektiv/Aus), Dock anpassen und die Einstellungen des Originals.

## Dock anpassen

Am TV: Launcher-Einstellungen → „Dock anpassen“. OK nimmt eine App ins Dock oder heraus (höchstens 8), Links/Rechts
verschiebt sie. „Auf Standard zurücksetzen“ nimmt wieder die Liste aus `config.xml`.

Die Standardliste steht in `app/src/main/res/values/config.xml`, Liste `dock_apps` (Paketnamen, in dieser
Reihenfolge; nicht installierte werden übersprungen). Danach folgt immer „Alle Apps“.

Standard: Netflix (`com.netflix.ninja`), Prime Video (`com.amazon.amazonvideo.livingroom`), WOW (`de.sky.online`),
YouTube (`com.google.android.youtube.tv`), Disney+ (`com.disney.disneyplus`), Spotify (`com.spotify.tv.android`).

## Wallpaper ändern

Am TV: Launcher-Einstellungen → „Wallpaper ändern“. Der TV zeigt einen QR-Code und eine 6-stellige PIN. Mit dem
Handy (im selben Netz) scannen, Foto wählen, PIN eingeben, „Als Wallpaper setzen“. Das Bild wird beim Dekodieren
verkleinert, nach EXIF gedreht und auf 16:9 zugeschnitten (JPG, PNG, HEIC, höchstens 30 MB); danach berechnet der
Launcher einmal das Farbschema und die weichgezeichnete Kopie für das Glas.

Der Upload-Server läuft nur, solange dieser Bildschirm offen ist: nur im lokalen Netz, zufälliger Port, PIN-Pflicht
(nach 5 Fehlversuchen beendet), nach dem Upload oder beim Schließen sofort aus.

Notlösung über ADB: ein Bild in den Eingangsordner des Launchers legen, er übernimmt es beim nächsten Öffnen.

```sh
tools/venv/bin/python tools/b64push.py foto.jpg /sdcard/Android/data/com.gathin.tvhome/files/wallpaper-inbox/foto.jpg
```

Das mitgelieferte Standard-Wallpaper (`app/src/main/res/drawable-nodpi/mein_wallpaper.webp`) entsteht mit
`python3 mein-launcher/tools/render_wallpaper.py`.

## Home Assistant

Launcher-Einstellungen → „Home Assistant“: der TV zeigt QR-Code und PIN; am Handy lokale Adresse
(z. B. `http://homeassistant.local:8123`) und einen Long-Lived Access Token eingeben (Home Assistant: Profil →
Sicherheit → Langlebige Zugangstoken). „Entities aus Home Assistant laden“ füllt Vorschläge für Szenen und Sensoren.
Gespeichert wird erst, wenn Home Assistant mit Adresse und Token antwortet; der Token liegt verschlüsselt im
Android-Keystore und wird nie angezeigt oder geloggt. Nur Adressen im lokalen Netz.

- Szenen (bis zu 4): Name, `scene.*`-Entity, Symbol. Auslösen per `scene.turn_on`; die zuletzt aktivierte Szene
  liest der Launcher aus Home Assistant, das Szenen-Symbol morpht zur Form der Szene.
- Status-Chips (bis zu 3): Bezeichnung + Entity. Sensor → „Wohnzimmer 21,4 °C“, Fenster-/Türsensor → „Fenster zu“,
  Klima → aktuelle Temperatur, `light.*` → „2 Lichter an“.
- Geladen wird nur, wenn der Startbildschirm sichtbar wird (onResume), kein Dauer-Polling.
- Ohne Einrichtung zeigt das Banner nur „Zuletzt geöffnet“. „Home Assistant entfernen“ löscht URL, Token und Szenen.

## Lizenzen

`app/src/main/assets/licenses/`: Roboto Flex (OFL 1.1), Material Color Utilities (Apache 2.0, eingebettet unter
`mein/mcu/`, siehe dortige README), Hinweise zu Material Icons, ZXing und den nachgebauten Compose-MaterialShapes (Apache 2.0) und zur Basis (MIT).

## Abweichungen von den Regeln des Originals (bewusst, siehe AUFTRAG.md)

`INTERNET`-Berechtigung (Wallpaper-Upload, später Home Assistant), neue Abhängigkeiten (ZXing core, androidx.graphics:graphics-shapes), unverschlüsseltes HTTP zum lokalen Home
Assistant (network security config), APK über der
Größengrenze des Originals. Dadurch schlagen im Fork einige Original-Tests fehl: `test_launcher_no_network` (4) und,
wegen des Activity-Alias, `test_thomson_40fg2s14w_note` (2).
