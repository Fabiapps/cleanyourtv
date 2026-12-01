package com.gathin.tvhome.mein;

import android.content.Context;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gathin.tvhome.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Das Banner (DESIGN.md Abschnitt 1/2): links „Zuhause“ (Home Assistant: Szenen-Symbol, Titel, aktive Szene und
 * Status-Chips, daneben die Szenen als 2×2-Block; ein Platz kann der Licht-Umschalter sein), Trennlinie, rechts „Zuletzt geöffnet“ mit Button „Öffnen“. Ohne
 * Home-Assistant-Konfiguration zeigt es nur „Zuletzt geöffnet“ über die volle Breite.
 * Glas, Höhe 180 dp, Radius 24 dp, Innenabstand 18/24 dp, Spalten 1,75 : 1 mit 24 dp Abstand.
 */
final class HomeBanner extends GlassPanel {
    interface Listener {
        void onOpenLast();

        /** Szene index wurde gedrückt. */
        void onScene(int index);
    }

    private final Palette palette;
    private final Listener listener;
    private final LinearLayout home, chipRow, group;
    private final LinearLayout[] groupRows = new LinearLayout[2];
    private final View divider;
    private final TextView sceneLine;
    private final List<PillView> sceneButtons = new ArrayList<>();
    private final List<String> sceneNames = new ArrayList<>();
    private final List<Boolean> sceneToggle = new ArrayList<>();
    /** Eingeschaltete Lichter (für den Umschalter: an → „Alle aus“, aus → „Alle an“). */
    private int lightsOn;
    private final TextView lastName, lastLine;
    private final PillView open;
    private int selected = -1;
    private int lastFocusedScene = 0;
    private boolean openWasLast;
    private final SceneIcon icon;
    private final TextView title, lastLabel;
    private final List<PillView> chips = new ArrayList<>();
    /** Dunkle Schrift, wenn der Hintergrund hinter dem Banner hell ist (HomeActivity misst ihn). */
    private boolean darkText;

    HomeBanner(Context ctx, Palette palette, Glass glass, Listener listener) {
        super(ctx);
        this.palette = palette;
        this.listener = listener;
        glass(glass, 24);
        setOrientation(HORIZONTAL);
        setPadding(dp(24), dp(18), dp(24), dp(18));

        // ---- links: Zuhause (Info-Spalte + 2×2-Block) ----
        home = new LinearLayout(ctx);
        home.setOrientation(HORIZONTAL);
        home.setClipChildren(false);
        home.setClipToPadding(false);
        LinearLayout info = column();
        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        icon = new SceneIcon(ctx);
        icon.set(ctx.getDrawable(R.drawable.mein_ic_home), palette.primary, palette.onPrimary);
        titleRow.addView(icon, new LayoutParams(dp(32), dp(32)));
        LinearLayout titles = new LinearLayout(ctx);
        titles.setOrientation(VERTICAL);
        title = text("Zuhause", 20, 700, palette.onSurface);
        // wrap_content: mit dem Standard match_parent nahm der Titel die Breite der Szenenzeile an („Zuhau“).
        titles.addView(title, wrap());
        sceneLine = text("", 11, 500, palette.onSurfaceVariant);
        LayoutParams slp = wrap();
        slp.topMargin = dp(2);
        titles.addView(sceneLine, slp);
        LayoutParams tlp = wrap();
        tlp.setMarginStart(dp(10));
        titleRow.addView(titles, tlp);
        info.addView(titleRow);

        chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(HORIZONTAL);
        LayoutParams clp = wrap();
        clp.topMargin = dp(10);
        info.addView(chipRow, clp);
        home.addView(info, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        group = new LinearLayout(ctx);
        group.setOrientation(VERTICAL);
        group.setGravity(Gravity.CENTER_VERTICAL);
        group.setClipChildren(false);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(HORIZONTAL);
            row.setClipChildren(false);
            LayoutParams rlp = wrap();
            if (r > 0) rlp.topMargin = dp(GAP);
            group.addView(row, rlp);
            groupRows[r] = row;
        }
        LayoutParams glp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        glp.setMarginStart(dp(12));
        home.addView(group, glp);
        addView(home, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.75f));

        // ---- Trennlinie ----
        divider = new View(ctx);
        divider.setBackgroundColor(0x1FFFFFFF);
        LayoutParams dlp = new LayoutParams(Math.max(1, dp(1)), ViewGroup.LayoutParams.MATCH_PARENT);
        dlp.setMargins(dp(12), 0, dp(12), 0);
        addView(divider, dlp);

        // ---- rechts: Zuletzt geöffnet ----
        LinearLayout last = column();
        lastLabel = text("Zuletzt geöffnet", 11, 600, palette.onSurfaceVariant);
        last.addView(lastLabel);
        lastName = text("", 28, 750, palette.onSurface);
        lastName.setTypeface(Fonts.get(ctx, 750, 106));
        lastName.setMaxLines(1);
        lastName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LayoutParams nlp = wrap();
        nlp.topMargin = dp(6);
        last.addView(lastName, nlp);
        lastLine = text("", 11, 500, palette.onSurfaceVariant);
        LayoutParams llp = wrap();
        llp.topMargin = dp(4);
        last.addView(lastLine, llp);
        last.addView(new View(ctx), new LayoutParams(1, 0, 1f));
        open = new PillView(ctx).text("Öffnen", 12, 700).padding(20);
        open.filled(palette.primary, palette.onPrimary);
        open.icon(ctx.getDrawable(R.drawable.mein_ic_play), 13, 8);
        open.focusScale(1.04f);
        open.setOnClickListener(v -> listener.onOpenLast());
        open.setOnFocusChangeListener((v, has) -> {
            if (has) openWasLast = true;
        });
        open.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT) return false;
            // Links zurück auf den Button im 2×2-Block, von dem man kam (nicht auf den geometrisch nächsten).
            if (hasScenes()) sceneButtons.get(lastFocusedScene).requestFocus();
            return true;
        });
        last.addView(open, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        addView(last, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        setScenes(new ArrayList<>());
    }

    boolean hasScenes() {
        return !sceneButtons.isEmpty();
    }

    private static final float BUTTON_W = 150, BUTTON_H = 44, GAP = 6, CORNER = 12;

    /**
     * Szenen aus Home Assistant als 2×2-Block (Reihe für Reihe); leer: linke Seite ausblenden („Zuletzt geöffnet“
     * über die volle Breite).
     */
    void setScenes(List<HaConfig.Scene> scenes) {
        for (LinearLayout row : groupRows) row.removeAllViews();
        sceneButtons.clear();
        sceneNames.clear();
        sceneToggle.clear();
        for (int i = 0; i < scenes.size(); i++) {
            final int index = i;
            HaConfig.Scene s = scenes.get(i);
            PillView b = new PillView(getContext()).text(s.name, 12, 550).padding(14);
            b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
            b.icon(getContext().getDrawable(HaConfig.iconRes(s.isToggle() ? "licht" : s.icon)), 14, 8);
            b.ringInside();   // 6 dp Abstand im Block: Ring innen, keine Vergrößerung
            b.corners(dp(CORNER), dp(CORNER));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(v -> listener.onScene(index));
            b.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    lastFocusedScene = index;
                    openWasLast = false;
                }
            });
            // Links aus der linken Spalte fällt nicht in die Info-Spalte (dort ist nichts fokussierbar).
            b.setOnKeyListener((v, keyCode, event) -> event.getAction() == KeyEvent.ACTION_DOWN
                    && keyCode == KeyEvent.KEYCODE_DPAD_LEFT && index % 2 == 0);
            LayoutParams lp = new LayoutParams(dp(BUTTON_W), dp(BUTTON_H));
            if (i % 2 == 1) lp.setMarginStart(dp(GAP));
            groupRows[Math.min(1, i / 2)].addView(b, lp);
            sceneButtons.add(b);
            sceneNames.add(s.name);
            sceneToggle.add(s.isToggle());
        }
        updateToggleLabels();
        boolean show = !scenes.isEmpty();
        home.setVisibility(show ? VISIBLE : GONE);
        divider.setVisibility(show ? VISIBLE : GONE);
        lastFocusedScene = Math.min(lastFocusedScene, Math.max(0, scenes.size() - 1));
        int keep = selected;
        selected = -1;
        if (show) select(keep >= 0 && keep < scenes.size() ? keep : firstScene(), false);
    }

    /** Anzahl eingeschalteter Lichter (aus onResume); ändert die Beschriftung des Licht-Umschalters. */
    void setLightsOn(int count) {
        if (count == lightsOn) return;
        lightsOn = count;
        updateToggleLabels();
    }

    int lightsOn() {
        return lightsOn;
    }

    private void updateToggleLabels() {
        for (int i = 0; i < sceneButtons.size(); i++) {
            if (sceneToggle.get(i)) sceneButtons.get(i).setText(lightsOn > 0 ? "Alle aus" : "Alle an");
        }
    }

    private int firstScene() {
        for (int i = 0; i < sceneToggle.size(); i++) if (!sceneToggle.get(i)) return i;
        return -1;
    }

    /** Hoch/Runter innerhalb des 2×2-Blocks; false, wenn es dort nicht weitergeht (dann wechselt die Ebene). */
    boolean moveInGroup(View focused, boolean up) {
        int i = sceneButtons.indexOf(focused);
        if (i < 0) return false;
        int target = up ? i - 2 : i + 2;
        if (!up && target >= sceneButtons.size() && i / 2 == 0 && sceneButtons.size() > 2) {
            target = sceneButtons.size() - 1;   // drei Szenen: von rechts oben nach links unten
        }
        if (target < 0 || target >= sceneButtons.size()) return false;
        return sceneButtons.get(target).requestFocus();
    }

    /** Status-Chips (fertige Texte); leer: Zeile ausblenden. */
    void setChips(List<String> texts) {
        chipRow.removeAllViews();
        chips.clear();
        for (int i = 0; i < texts.size(); i++) {
            PillView chip = new PillView(getContext()).chip(palette.secondaryContainer, palette.onSecondaryContainer)
                    .text(texts.get(i), 11, 500).padding(10);
            chip.corners(Ui.dpf(getContext(), 8), Ui.dpf(getContext(), 8));
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(22));
            if (i > 0) lp.setMarginStart(dp(4));
            chipRow.addView(chip, lp);
            chips.add(chip);
        }
        chipRow.setVisibility(texts.isEmpty() ? GONE : VISIBLE);
    }

    int selected() {
        return selected;
    }

    /** Szene auswählen: volle Pille in primary, die anderen abgerundete Rechtecke (fastSpatial); Form morpht. */
    void select(int index, boolean animate) {
        if (index < 0 || index >= sceneButtons.size() || index == selected || sceneToggle.get(index)) return;
        selected = index;
        icon.setShape(index, animate);
        sceneLine.setText("Szene: " + sceneNames.get(index));
        float full = PillView.FULL, corner = Ui.dpf(getContext(), CORNER);
        for (int i = 0; i < sceneButtons.size(); i++) {
            PillView b = sceneButtons.get(i);
            boolean on = i == index;
            float r = on ? full : corner;
            if (on) b.filled(palette.primary, palette.onPrimary); else b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
            Fonts.apply(b, on ? 700 : 550);
            if (animate) b.animateCorners(r, r); else b.corners(r, r);
        }
    }

    /** Neue Farben aus der (gemeinsamen) Palette übernehmen, z. B. während der Überblendung nach Wallpaper-Wechsel. */
    /** Hell oder dunkel schreiben; ändert nur Texte und Trennlinie, nicht die farbigen Buttons und Chips. */
    void setDarkText(boolean dark) {
        if (dark == darkText) return;
        darkText = dark;
        recolor();
    }

    boolean darkText() {
        return darkText;
    }

    void recolor() {
        icon.set(getContext().getDrawable(R.drawable.mein_ic_home), palette.primary, palette.onPrimary);
        // Dunkel: surface (fast schwarz, im Farbton des Schemas), die kleinen Zeilen mit 72 % Deckkraft;
        // statt des dunklen Schattens ein leichter heller Schein.
        int strong = darkText ? palette.surface : palette.onSurface;
        int soft = darkText ? Palette.withAlpha(palette.surface, 0.72f) : palette.onSurfaceVariant;
        float r = Ui.dpf(getContext(), 2), dy = Ui.dpf(getContext(), 1);
        int shadow = darkText ? 0x40FFFFFF : 0x80000000;
        for (TextView t : new TextView[]{title, lastName}) {
            t.setTextColor(strong);
            t.setShadowLayer(r, 0, dy, shadow);
        }
        for (TextView t : new TextView[]{sceneLine, lastLabel, lastLine}) {
            t.setTextColor(soft);
            t.setShadowLayer(r, 0, dy, shadow);
        }
        divider.setBackgroundColor(darkText ? 0x26000000 : 0x1FFFFFFF);
        for (PillView c : chips) c.chip(palette.secondaryContainer, palette.onSecondaryContainer);
        for (int i = 0; i < sceneButtons.size(); i++) {
            PillView b = sceneButtons.get(i);
            if (i == selected) b.filled(palette.primary, palette.onPrimary);
            else b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
        }
        open.filled(palette.primary, palette.onPrimary);
        invalidate();
    }

    /** „Zuletzt geöffnet“ setzen; label null: noch nichts geöffnet, dann ohne Button. */
    void setLast(CharSequence label, long when) {
        if (label == null) {
            lastName.setText("–");
            lastLine.setText("Noch keine App über den Startbildschirm geöffnet");
            open.setVisibility(INVISIBLE);
            open.setFocusable(false);
            return;
        }
        lastName.setText(label);
        String ago = "";
        long now = System.currentTimeMillis();
        if (when > 0 && now - when < DateUtils.MINUTE_IN_MILLIS) {
            ago = "gerade eben";
        } else if (when > 0) {
            ago = DateUtils.getRelativeTimeSpanString(when, now, DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE).toString();
            // Mitten im Satz: „vor 2 Std.“, nicht „Vor 2 Std.“
            if (ago.startsWith("Vor ")) ago = "v" + ago.substring(1);
        }
        lastLine.setText(ago);
        open.setVisibility(VISIBLE);
        open.setFocusable(true);
    }

    /** Fokus auf das zuletzt fokussierte Element im Banner (Start: die aktive Szene). */
    boolean focusRemembered() {
        if ((openWasLast || sceneButtons.isEmpty()) && open.isFocusable()) return open.requestFocus();
        if (!sceneButtons.isEmpty()) return sceneButtons.get(lastFocusedScene).requestFocus();
        return false;
    }

    /** Ob das Banner überhaupt etwas Fokussierbares hat (ohne HA und ohne zuletzt geöffnete App: nein). */
    boolean focusable() {
        return !sceneButtons.isEmpty() || open.isFocusable();
    }

    // ---- Helfer ----

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(getContext());
        c.setOrientation(VERTICAL);
        c.setClipChildren(false);
        c.setClipToPadding(false);
        return c;
    }

    private TextView text(String s, float sp, int weight, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Fonts.get(getContext(), weight));
        t.setIncludeFontPadding(false);
        // Enger Schatten (0 1 dp 2 dp, Schwarz 50 %): helle, auch kleine Schrift bleibt auf hellen Wallpapern und bei
        // durchsichtigem Banner-Glas lesbar (ein weicher 8-dp-Schatten reichte für 11-sp-Text nicht).
        t.setShadowLayer(Ui.dpf(getContext(), 2), 0, Ui.dpf(getContext(), 1), 0x80000000);
        return t;
    }

    private static LayoutParams wrap() {
        return new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float v) {
        return Ui.dp(getContext(), v);
    }
}
