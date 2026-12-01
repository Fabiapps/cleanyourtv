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

## Startbildschirm (Phase 4, eingerichtet am 29.11.2026)

Auf diesem TCL G08 (Google TV 14) bleibt der Google-TV-Launcher (`launcherx`) im System Home, und **nichts ist
deaktiviert**. Der Dienst „Home-Taste“ (`HomeKeyService`, eine Bedienungshilfe des Originals) schickt jeden
Wechsel auf Google TV sofort zum neuen Launcher: HOME-Taste, Aufwachen aus Standby und Kaltstart (dort ist Google
TV etwa 1,5 s zu sehen). Einstellung dafür in `config.xml`: `stock_home_redirect` = `launcherx`.

Warum so und nicht mit deaktiviertem `launcherx`:
- `cmd package set-home-activity` meldet „Success“, ändert auf diesem Build aber nichts.
- Mit `launcherx` aus übernimmt setupwraiths `RecoveryActivity` Home (`tools/disable.sh` verweigert das;
  `docs/TROUBLESHOOTING.md`: Absturzschleife, Werksreset nach Neustart). setupwraith mit abzuschalten hieße:
  das gespeicherte WLAN gehört ihm (wäre weg) und Chromecast hängt an ihm.

`key_filter` ist aus: mit Tastenfilter lief die Lautstärke beim Gedrückthalten nur noch einen Schritt (mit der
echten Fernbedienung getestet). Ohne Filter läuft die Umleitung über Fensterwechsel. Geprüft mit der echten
Fernbedienung: HOME aus Apps, App-Tasten, Input (TCL-Quellenmenü), Sprachtaste, Standby, Lautstärke halten. Die
Einstellungen-Taste öffnet weiter die Schnellleisten von Google TV/TCL (umbelegen ginge nur mit Tastenfilter).

### Bauen und installieren (Updates)

```sh
cd launcher && JAVA_HOME=/usr/lib/jvm/java-17-openjdk ./gradlew --no-daemon assembleRelease && cd ..
TV_HOST=<tv ip> SKIP_BUILD=1 STOCK_LAUNCHER=none HOME_KEY_SERVICE=1 launcher/build-and-install.sh
```

`STOCK_LAUNCHER=none` deaktiviert nichts; das Skript installiert, startet, vergibt die Standortberechtigung (für
den WLAN-Namen) und schaltet „Home-Taste“ (wieder) ein. Danach prüfen: aus einer App HOME drücken, dann
`tools/tv.py 'dumpsys activity activities' | grep mFocusedApp` → `com.gathin.tvhome/.MainActivity`.

### Rückweg zu Google TV

Am TV: Einstellungen → System → Bedienungshilfen → „Home-Taste“ ausschalten. Oder per ADB:

```sh
tools/venv/bin/python tools/tv.py "settings put secure enabled_accessibility_services ''"
tools/venv/bin/python tools/tv.py 'cmd package set-home-activity --user 0 com.google.android.apps.tv.launcherx/.home.HomeActivity'
```

(Vorher waren keine Bedienungshilfen aktiv; sind inzwischen andere an, nur `com.gathin.tvhome/.HomeKeyService`
aus der Liste nehmen.) Da nichts deaktiviert ist, ist sonst nichts zurückzusetzen. ADB bleibt dafür erreichbar.

Eigene Einstellungen, Wallpaper, Dock und Home-Assistant-Daten zurücksetzen:
`tools/tv.py 'pm clear com.gathin.tvhome'` (danach „Home-Taste“ mit dem Installationsbefehl oben wieder
einschalten). Den Launcher ganz entfernen (nur diese selbst installierte App, keine Systempakete; Google TV ist
danach sofort wieder Home):

```sh
tools/venv/bin/python tools/tv.py 'pm uninstall com.gathin.tvhome'
```

## Launcher-Einstellungen

Einstellungen-Pille (oben rechts) → „Launcher-Einstellungen“: Wallpaper ändern, Hochkant-Fotos (zuschneiden oder
ganz zeigen), Standard-Wallpaper wiederherstellen, Farbschema (Satt/Vibrant, Standard/Tonal Spot,
Bildtreu/Fidelity), Glas (Selektiv/Aus), Banner-Glas (Dezent 55 %, Mittel 40 %, Klar 25 %, Fast klar 10 %,
Milchglas: leicht weichgezeichnet mit 2 % Weiß), Home Assistant, Dock anpassen und die Einstellungen des Originals.

Lesbarkeit: Der Launcher misst bei jedem Wallpaper- oder Stufenwechsel einmal die Helligkeit hinter dem Banner und
hinter Begrüßung/Uhr/Datum; bei hellem Hintergrund wird die Schrift dort dunkel (Farbton des Schemas).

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
  Am TV stehen sie als runde Symbol-Buttons unter Titel und Chips; der Name erscheint beim Fokus daneben. Statt
  einer Szene geht `light.*`: ein Umschalter, der alle Lichter ausschaltet, solange eins brennt, sonst alle an.
  Danach ist keine Szene mehr markiert, bis wieder eine ausgelöst wird.
  Der Umschalter kann beim Einschalten eine Szene auslösen (Feld `"on": "scene.…"`, z. B. Gemütlich).
- Wohnung (bis zu 8 Einträge, am TV höchstens drei, Hinweise zuerst, sonst „Alles ruhig“): Messwerte stehen immer da
  (CO₂ ab 1000 ppm „lüften“, Luftfeuchte ab 70 %, Bodenfeuchte unter 30 % „gießen“, Temperatur); Saugroboter
  (`vacuum.*`: saugt mit Raum, fährt zurück, Fehler, Tank-/Wasser-Probleme), getrennte Verbindung, offene Fenster/Türen,
  Wasser und Rauch erscheinen nur, wenn etwas los ist. Geladen wird nur beim Zurückkehren auf den Startbildschirm.
- Gäste-WLAN (Einstellungen-Knopf oben rechts → „Gäste-WLAN“): zeigt den QR-Code des FRITZ!Box-Gastzugangs aus
  Home Assistant (Integration FRITZ!Box Tools, `image.*` und `switch.*` mit „Gast“ im Namen) und schaltet den
  Gastzugang an oder aus. Nur sichtbar, wenn Home Assistant eingerichtet ist.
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
