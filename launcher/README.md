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

Der Launcher ist eine normale App und lässt sich entfernen, ohne dass der TV etwas verliert:

```sh
tools/venv/bin/python tools/tv.py 'pm uninstall com.gathin.tvhome'
```

(Das betrifft nur diese selbst installierte App, keine Systempakete.) Für Phase 4 (Home-Übernahme) kommt der
Rückweg zum Google-TV-Launcher hier dazu.

## Dock anpassen

Die App-Reihe kommt aus `app/src/main/res/values/config.xml`, Liste `dock_apps` (Paketnamen, in dieser Reihenfolge;
nicht installierte werden übersprungen). Danach folgt immer „Alle Apps“. Paketnamen auf dem TV:
`tools/tv.py 'pm list packages'`. Ändern, neu bauen, installieren. Ein Dock-Editor in den Launcher-Einstellungen
kommt in Phase 2.

Aktuell: Netflix (`com.netflix.ninja`), Prime Video (`com.amazon.amazonvideo.livingroom`), WOW (`de.sky.online`),
YouTube (`com.google.android.youtube.tv`), Disney+ (`com.disney.disneyplus`), Spotify (`com.spotify.tv.android`).

## Wallpaper ändern

Phase 1: ein mitgeliefertes Standard-Wallpaper, `app/src/main/res/drawable-nodpi/mein_wallpaper.webp`, erzeugt mit
`python3 mein-launcher/tools/render_wallpaper.py`. Phase 2 bringt „Wallpaper ändern“ per QR-Code.

## Lizenzen

`app/src/main/assets/licenses/`: Roboto Flex (OFL 1.1), Hinweise zu Material Icons (Apache 2.0) und zur Basis (MIT).
