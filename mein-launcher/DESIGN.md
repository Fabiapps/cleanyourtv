# DESIGN.md – TV-Launcher

Referenz: `Referenzfoto/` (Screenshots des Entwurfs). Der Entwurf wurde in **px bei 1600 × 900** gebaut.
Ein 1080p-Fernseher hat in Android meist **960 × 540 dp** → Umrechnung **px × 0,6 = dp**, gerundet auf ein 2-dp-Raster.
Die Werte unten sind schon umgerechnet. Prüfe die tatsächliche Dichte mit `adb shell wm density` / `wm size`.

Stil: Material 3 Expressive, dunkel, Farben aus dem Wallpaper. Kein Dot-Expressive, keine Segment-Ziffern, kein Gelb.

---

## 1. Aufbau (von oben nach unten)

| Bereich | Inhalt |
|---|---|
| Kopfzeile links | Begrüßung („Guten Morgen/Tag/Abend“), große Uhr, Datum |
| Kopfzeile rechts | drei Pillen: **Eingänge**, **Netzwerk** (Status), **Einstellungen** (runder Icon-Button) |
| Banner | links **Zuhause** (Home Assistant: Szenen-Symbol, Titel, aktive Szene, Status-Chips, Szenen-Buttongruppe), Trennlinie, rechts **Zuletzt geöffnet** (App-Name, Zeit, Button „Öffnen“) |
| Freiraum | Wallpaper sichtbar (bewusst, nicht füllen) |
| App-Reihe unten | Dock mit App-Bannern (16:9), letzte Kachel **„Alle Apps“** |

## 2. Maße (dp / sp)

**Sichere Zone (Overscan):** 48 dp links/rechts, 28 dp oben/unten.

**Kopfzeile**
- Begrüßung 12 sp, Gewicht 600
- Uhr 56 sp, Gewicht 300, Tabellenziffern, Laufweite −0,02 em
- Datum 13 sp, Gewicht 500
- Text auf dem Wallpaper: Weiß. Falls ein helles Wallpaper die Lesbarkeit gefährdet: dezenter Schatten (0 1 dp 8 dp, Schwarz 35 %), keine Fläche.
- Pillen: Höhe 32 dp, Radius voll, Innenabstand 14/11 dp, Icon 14 dp, Text 12 sp Gewicht 550, Abstand 6 dp

**Banner**
- 20 dp unter der Kopfzeile, Höhe 180 dp, Radius 24 dp, Innenabstand 18 dp vertikal / 24 dp horizontal
- Spalten: links 1,75 Teile, rechts 1 Teil, Abstand 24 dp, Trennlinie 1 dp (Kante, siehe Glas)
- Szenen-Symbol: 32 dp, Expressive-Form (siehe 5), Haus-Icon 14 dp in `onPrimary`
- Titel „Zuhause“ 20 sp, Gewicht 700 · Unterzeile „Szene: …“ 11 sp in `onSurfaceVariant`
- Status-Chips: Höhe 22 dp, Radius 8 dp, Text 11 sp Gewicht 500, Abstand 4 dp, 10 dp unter dem Titel
- Szenen-Buttongruppe: Höhe 40 dp, Abstand **2 dp**, Text 12 sp, Icon 13 dp
  - Außenecken voll rund, innere Ecken 6 dp
  - ausgewählte Szene: volle Pille, `primary`/`onPrimary`, Gewicht 700
  - übrige: `secondaryContainer`/`onSecondaryContainer`, Gewicht 550
- Rechts: Label 11 sp `onSurfaceVariant` · App-Name 28 sp Gewicht 750 · Zeile 11 sp · Button „Öffnen“ Höhe 40 dp, Radius voll, `primary`

**App-Reihe**
- Kachel 16:9, Breite ergibt sich aus Anzahl Dock-Apps (Standard 6 + „Alle Apps“), Abstand 12 dp
- Radius 12 dp, fokussiert 18 dp
- Inhalt: das **Banner der App** (`loadBanner`), Fallback: App-Icon + Name auf Containerfarbe (Reihum `primaryContainer`, `tertiaryContainer`, `secondaryContainer`)
- Fokus: Skalierung 1,08, Ring 2 dp Weiß mit 3 dp Abstand, Radius 12 → 18 dp
- Name nur unter der fokussierten Kachel: 12 sp, Gewicht 600, Weiß, 8 dp darunter

## 3. Farbe

Farbschema wird **einmal pro Wallpaper-Wechsel** aus dem Bild berechnet (Material Color Utilities, Apache 2.0), dunkles Schema.
Einstellung **Schema-Variante**: „Standard (Tonal Spot)“, „Satt (Vibrant)“, „Bildtreu (Content/Fidelity)“ – genaue Klassennamen in der Bibliothek prüfen. Standard für den Start: **Satt**, weil Tonal Spot im Dunkeln schnell bräunlich wirkt.

| Rolle | Einsatz |
|---|---|
| `primary` / `onPrimary` | Hauptbutton „Öffnen“, ausgewählte Szene, Szenen-Symbol |
| `secondaryContainer` / `on…` | Chips, nicht ausgewählte Szenen |
| `primaryContainer`, `tertiaryContainer` | Fallback-Kacheln ohne Banner |
| `surface` | Glas-Tönung (mit Alpha), Hintergrund falls kein Wallpaper |
| `surfaceContainerHigh` | Banner/Pillen im Modus „Glas aus“ |
| `onSurface`, `onSurfaceVariant` | Text im Banner |
| Weiß | Uhr/Begrüßung/Datum auf dem Wallpaper, Fokusring, App-Name unter Kachel |

Kontrast Text ≥ 4,5 : 1 prüfen, auch bei hellen Wallpapern.

## 4. Glas (ressourcenschonend, ohne Live-Blur)

Nur **Banner** und **Pillen**. App-Kacheln nie (dort liegen die App-Banner).

Umsetzung:
1. Beim Wallpaper-Wechsel: Wallpaper auf **1/8** verkleinern, einmal weichzeichnen (z. B. Stack-Blur in Kotlin auf dem kleinen Bitmap, Radius so, dass es hochskaliert ≈ 24 dp Blur entspricht), als Datei speichern.
2. Beim Zeichnen: Banner/Pille clippen → den **passenden Ausschnitt** des weichgezeichneten Bildes hochskaliert dahinter zeichnen (gleiche Position wie das Wallpaper) → Tönung `surface` mit **Alpha 0,55** → Kante 1 dp Weiß **12 %**.
3. Kein `RenderEffect`, kein Haze, kein Blur pro Frame.

Einstellung **Glas**: „Selektiv“ (Standard) / „Aus“ (Banner und Pillen deckend `surfaceContainerHigh`, Kante Weiß 6 %).

## 5. Bewegung

Federn aus Material 3 Expressive (Dämpfung / Steifigkeit). Nur Federn, keine dauerbasierten Easings für Zustände.

| Element | Feder |
|---|---|
| Fokus-Skalierung der Kachel | fastSpatial 0,6 / 800 |
| Eckenradius der Kachel | defaultSpatial 0,8 / 380 |
| Name unter Kachel ein/aus | fastEffects 1,0 / 3800 (kein Überschwingen) |
| Szenen-Button aktiv (Pille/Radius) | fastSpatial |
| Druck-Feedback (Scale 0,95) | fastSpatial |
| Szenen-Symbol Formwechsel (Morph) | defaultSpatial |
| Farbwechsel nach Wallpaper-Wechsel | slowEffects 1,0 / 800 |

Formen für das Szenen-Symbol (eine pro Szene, `MaterialShapes` bzw. `androidx.graphics:graphics-shapes`): Cookie9Sided, Flower, Sunny, Clover4Leaf. **Einziger Morph auf dem Screen.**

**Regeln (Hardware: TCL G08, vermutlich 4× Cortex-A55, Mali-G52 – mit `/proc/cpuinfo` prüfen):**
- Pro Moment animiert nur das fokussierte Element.
- Animationen nur über Scale, Alpha, Translation (bei Views: `SpringAnimation` auf `SCALE_X/Y`, `ALPHA`, `TRANSLATION_*`, Hardware-Layer), nie über Layoutgrößen (`width`, `padding`).
- Kein Video, kein Live-Blur, keine überlagerten Transparenzen außer Glas über Wallpaper.
- Systemeinstellung „Animationen entfernen“ respektieren.

## 6. Typografie

Roboto Flex (OFL), als Ressource gebündelt, Lizenztext in `assets/licenses/`. Achse `wdth` 106–108 für große Titel.
Zahlen mit Tabellenziffern.

## 7. Navigation (Steuerkreuz)

- Fokusreihenfolge: Pillen (oben rechts) ↔ Banner (Szenen-Buttons, „Öffnen“) ↔ App-Reihe.
- Hoch/Runter springt genau eine Ebene. Hoch aus der App-Reihe → Banner. Hoch aus dem Banner → Pillen.
- Enden einer Reihe „fallen nicht durch“.
- Letzten Fokus pro Bereich merken. Start-Fokus: erste Dock-App.
- Runter aus der App-Reihe → „Alle Apps“-Raster (gleiche Spaltenzahl, scrollt).
