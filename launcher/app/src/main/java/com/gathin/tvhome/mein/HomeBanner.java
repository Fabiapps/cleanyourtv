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
 * Das Banner (DESIGN.md Abschnitt 1/2): links „Zuhause“ (Home Assistant: Szenen-Symbol, Titel, aktive Szene,
 * Status-Chips und die Szenen als runde Symbol-Buttons, deren Name beim Fokus daneben erscheint; ein Button kann der
 * Licht-Umschalter sein), Trennlinie, rechts „Zuletzt geöffnet“ mit Button „Öffnen“. Ohne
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
    private final TextView focusName;
    private final View divider, statusDivider;
    private final LinearLayout statusColumn, statusRows;
    private final TextView statusLabel;
    private List<HaClient.Status> statusItems = new ArrayList<>();
    private boolean statusEnabled, statusLoaded;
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

        // ---- links: Zuhause ----
        home = column();
        LinearLayout info = home;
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
        info.addView(new View(ctx), new LayoutParams(1, 0, 1f));

        // Runde Symbol-Buttons in einer Reihe, rechts daneben der Name des fokussierten Buttons.
        LinearLayout buttonRow = new LinearLayout(ctx);
        buttonRow.setOrientation(HORIZONTAL);
        buttonRow.setGravity(Gravity.CENTER_VERTICAL);
        buttonRow.setClipChildren(false);
        buttonRow.setClipToPadding(false);
        group = new LinearLayout(ctx);
        group.setOrientation(HORIZONTAL);
        group.setClipChildren(false);
        buttonRow.addView(group, wrap());
        focusName = text("", 13, 600, palette.onSurface);
        focusName.setAlpha(0f);
        focusName.setMaxLines(1);
        LayoutParams flp = wrap();
        flp.setMarginStart(dp(14));
        buttonRow.addView(focusName, flp);
        info.addView(buttonRow, wrap());
        addView(home, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f));

        // ---- Mitte: Wohnung (Status aus Home Assistant, nicht fokussierbar) ----
        statusDivider = new View(ctx);
        statusDivider.setBackgroundColor(0x1FFFFFFF);
        LayoutParams sdl = new LayoutParams(Math.max(1, dp(1)), ViewGroup.LayoutParams.MATCH_PARENT);
        sdl.setMargins(dp(12), 0, dp(12), 0);
        addView(statusDivider, sdl);
        statusColumn = column();
        statusLabel = text("Wohnung", 11, 600, palette.onSurfaceVariant);
        statusColumn.addView(statusLabel);
        statusRows = column();
        LayoutParams srl = wrap();
        srl.topMargin = dp(10);
        statusColumn.addView(statusRows, srl);
        addView(statusColumn, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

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

    private static final float BUTTON = 48, ICON = 22, GAP = 12, SELECTED_CORNER = 15;

    /** Szenen aus Home Assistant als runde Symbol-Buttons; leer: linke Seite ausblenden („Zuletzt geöffnet“ voll). */
    void setScenes(List<HaConfig.Scene> scenes) {
        group.removeAllViews();
        sceneButtons.clear();
        sceneNames.clear();
        sceneToggle.clear();
        for (int i = 0; i < scenes.size(); i++) {
            final int index = i;
            HaConfig.Scene s = scenes.get(i);
            PillView b = new PillView(getContext()).text("", 12, 550);
            b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
            b.icon(getContext().getDrawable(HaConfig.iconRes(s.isToggle() ? "licht" : s.icon)), ICON, 0);
            int side = (int) ((BUTTON - ICON) / 2);
            b.setPaddingRelative(dp(side), 0, dp(side), 0);
            b.setContentDescription(s.name);
            b.corners(PillView.FULL, PillView.FULL);
            b.setOnClickListener(v -> listener.onScene(index));
            b.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    lastFocusedScene = index;
                    openWasLast = false;
                    focusName.setText(sceneNames.get(index));
                }
                Springs.to(focusName, androidx.dynamicanimation.animation.DynamicAnimation.ALPHA,
                        has || anySceneFocused() ? 1f : 0f, Springs.FAST_EFFECTS);
            });
            b.setOnKeyListener((v, keyCode, event) -> event.getAction() == KeyEvent.ACTION_DOWN
                    && keyCode == KeyEvent.KEYCODE_DPAD_LEFT && index == 0);
            LayoutParams lp = new LayoutParams(dp(BUTTON), dp(BUTTON));
            if (i > 0) lp.setMarginStart(dp(GAP));
            group.addView(b, lp);
            sceneButtons.add(b);
            sceneNames.add(s.name);
            sceneToggle.add(s.isToggle());
        }
        updateToggleLabels();
        boolean show = !scenes.isEmpty();
        home.setVisibility(show ? VISIBLE : GONE);
        divider.setVisibility(show ? VISIBLE : GONE);
        updateStatusVisibility();
        lastFocusedScene = Math.min(lastFocusedScene, Math.max(0, scenes.size() - 1));
        int keep = selected;
        selected = -1;
        if (keep >= 0 && keep < scenes.size()) select(keep, false); else clearSelection("", false);
    }

    private boolean anySceneFocused() {
        for (PillView b : sceneButtons) if (b.isFocused()) return true;
        return false;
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
            if (!sceneToggle.get(i)) continue;
            String name = lightsOn > 0 ? "Alle Lichter aus" : "Alle Lichter an";
            sceneNames.set(i, name);
            sceneButtons.get(i).setContentDescription(name);
            if (sceneButtons.get(i).isFocused()) focusName.setText(name);
        }
    }

    /** Ob „Wohnung“ Einträge hat (sonst Spalte ausblenden). */
    void setStatusEnabled(boolean enabled) {
        statusEnabled = enabled;
        updateStatusVisibility();
    }

    private void updateStatusVisibility() {
        boolean show = statusEnabled && home.getVisibility() == VISIBLE;
        statusColumn.setVisibility(show ? VISIBLE : GONE);
        statusDivider.setVisibility(show ? VISIBLE : GONE);
    }

    /** „Wohnung“: Hinweise zuerst, höchstens drei; nichts zu melden: „Alles ruhig“. null: nicht erreichbar. */
    void setStatus(List<HaClient.Status> items) {
        statusItems = items == null ? null : new ArrayList<>(items);
        statusLoaded = true;
        renderStatus();
    }

    private void renderStatus() {
        statusRows.removeAllViews();
        if (!statusLoaded) return;   // vor dem ersten Laden nichts zeigen (kein kurzes „Alles ruhig“)
        List<HaClient.Status> shown = new ArrayList<>();
        if (statusItems != null) {
            for (HaClient.Status st : statusItems) if (st.alert) shown.add(st);
            for (HaClient.Status st : statusItems) if (!st.alert) shown.add(st);
        }
        if (shown.size() > 3) shown = shown.subList(0, 3);
        if (shown.isEmpty()) {
            boolean ok = statusItems != null;
            int soft = darkText ? Palette.withAlpha(palette.surface, 0.72f) : palette.onSurfaceVariant;
            shown.add(new HaClient.Status(ok ? "check" : "warning", ok ? "Alles ruhig" : "Keine Daten", false));
            addStatusRow(shown.get(0), 0x00000000, soft, true);
            return;
        }
        for (HaClient.Status st : shown) {
            if (st.alert) addStatusRow(st, palette.primary, palette.onPrimary, false);
            else addStatusRow(st, palette.secondaryContainer, palette.onSecondaryContainer, false);
        }
    }

    private void addStatusRow(HaClient.Status st, int bg, int fg, boolean plain) {
        PillView row = new PillView(getContext()).chip(bg, fg).text(st.text, 12, st.alert ? 650 : 500)
                .padding(plain ? 0 : 10);
        row.icon(getContext().getDrawable(statusIcon(st.icon)), 15, 7);
        row.corners(Ui.dpf(getContext(), 10), Ui.dpf(getContext(), 10));
        row.setMaxLines(1);
        row.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setFocusable(false);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
        if (statusRows.getChildCount() > 0) lp.topMargin = dp(6);
        statusRows.addView(row, lp);
    }

    private static int statusIcon(String key) {
        switch (key) {
            case "air": return R.drawable.mein_ic_st_air;
            case "drop": return R.drawable.mein_ic_st_drop;
            case "thermo": return R.drawable.mein_ic_st_thermo;
            case "plant": return R.drawable.mein_ic_st_plant;
            case "window": return R.drawable.mein_ic_st_window;
            case "warning": return R.drawable.mein_ic_st_warning;
            case "vacuum": return R.drawable.mein_ic_st_vacuum;
            case "wifi_off": return R.drawable.mein_ic_st_wifi_off;
            default: return R.drawable.mein_ic_st_check;
        }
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

    /** Szene auswählen: Button in primary, Kreis → abgerundetes Quadrat (fastSpatial); das Titel-Symbol morpht. */
    void select(int index, boolean animate) {
        if (index < 0 || index >= sceneButtons.size() || index == selected || sceneToggle.get(index)) return;
        selected = index;
        icon.setShape(index, animate);
        sceneLine.setText("Szene: " + sceneNames.get(index));
        styleButtons(animate);
    }

    /** Keine Szene aktiv (z. B. nach „Alle Lichter aus“): alle Buttons rund in der Containerfarbe. */
    void clearSelection(String line, boolean animate) {
        boolean changed = selected != -1;
        selected = -1;
        sceneLine.setText(line);
        if (changed || !animate) styleButtons(animate);
    }

    private void styleButtons(boolean animate) {
        float corner = Ui.dpf(getContext(), SELECTED_CORNER);
        for (int i = 0; i < sceneButtons.size(); i++) {
            PillView b = sceneButtons.get(i);
            boolean on = i == selected;
            float r = on ? corner : PillView.FULL;
            if (on) b.filled(palette.primary, palette.onPrimary); else b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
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
        for (TextView t : new TextView[]{title, lastName, focusName}) {
            t.setTextColor(strong);
            t.setShadowLayer(r, 0, dy, shadow);
        }
        for (TextView t : new TextView[]{sceneLine, lastLabel, lastLine, statusLabel}) {
            t.setTextColor(soft);
            t.setShadowLayer(r, 0, dy, shadow);
        }
        divider.setBackgroundColor(darkText ? 0x26000000 : 0x1FFFFFFF);
        statusDivider.setBackgroundColor(darkText ? 0x26000000 : 0x1FFFFFFF);
        renderStatus();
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
