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
 * Das Banner (DESIGN.md Abschnitt 1/2): links „Zuhause“ (Phase 1 mit Beispieldaten: Szenen-Symbol, Titel,
 * aktive Szene, Status-Chips, Szenen-Buttongruppe), Trennlinie, rechts „Zuletzt geöffnet“ mit Button „Öffnen“.
 * Glas, Höhe 180 dp, Radius 24 dp, Innenabstand 18/24 dp, Spalten 1,75 : 1 mit 24 dp Abstand.
 */
final class HomeBanner extends GlassPanel {
    interface Listener {
        void onOpenLast();
    }

    private static final String[] SCENES = {"Filmabend", "Gemütlich", "Hell", "Alles aus"};
    private static final int[] SCENE_ICONS = {R.drawable.mein_ic_movie, R.drawable.mein_ic_bulb,
            R.drawable.mein_ic_sun, R.drawable.mein_ic_power};
    private static final String[] SAMPLE_CHIPS = {"Wohnzimmer 21 °C", "Licht gedimmt", "Fenster zu"};

    private final Palette palette;
    private final TextView sceneLine;
    private final List<PillView> sceneButtons = new ArrayList<>();
    private final TextView lastName, lastLine;
    private final PillView open;
    private int selected = 0;
    private int lastFocusedScene = 0;
    private boolean openWasLast;
    private final SceneIcon icon;
    private final TextView title, lastLabel;
    private final List<PillView> chips = new ArrayList<>();

    HomeBanner(Context ctx, Palette palette, Glass glass, Listener listener) {
        super(ctx);
        this.palette = palette;
        glass(glass, 24);
        setOrientation(HORIZONTAL);
        setPadding(dp(24), dp(18), dp(24), dp(18));

        // ---- links: Zuhause ----
        LinearLayout home = column();
        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        icon = new SceneIcon(ctx);
        icon.set(ctx.getDrawable(R.drawable.mein_ic_home), palette.primary, palette.onPrimary);
        titleRow.addView(icon, new LayoutParams(dp(32), dp(32)));
        LinearLayout titles = new LinearLayout(ctx);
        titles.setOrientation(VERTICAL);
        title = text("Zuhause", 20, 700, palette.onSurface);
        titles.addView(title);
        sceneLine = text("", 11, 500, palette.onSurfaceVariant);
        LayoutParams slp = wrap();
        slp.topMargin = dp(2);
        titles.addView(sceneLine, slp);
        LayoutParams tlp = wrap();
        tlp.setMarginStart(dp(10));
        titleRow.addView(titles, tlp);
        home.addView(titleRow);

        LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(HORIZONTAL);
        for (int i = 0; i < SAMPLE_CHIPS.length; i++) {
            PillView chip = new PillView(ctx).chip(palette.secondaryContainer, palette.onSecondaryContainer)
                    .text(SAMPLE_CHIPS[i], 11, 500).padding(10);
            chip.corners(Ui.dpf(ctx, 8), Ui.dpf(ctx, 8));
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(22));
            if (i > 0) lp.setMarginStart(dp(4));
            chipRow.addView(chip, lp);
            chips.add(chip);
        }
        LayoutParams clp = wrap();
        clp.topMargin = dp(10);
        home.addView(chipRow, clp);
        home.addView(new View(ctx), new LayoutParams(1, 0, 1f));

        LinearLayout group = new LinearLayout(ctx);
        group.setOrientation(HORIZONTAL);
        group.setClipChildren(false);
        for (int i = 0; i < SCENES.length; i++) {
            final int index = i;
            PillView b = new PillView(ctx).text(SCENES[i], 12, 550).padding(16);
            b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
            b.icon(ctx.getDrawable(SCENE_ICONS[i]), 13, 8);
            b.focusScale(1.04f);
            b.setOnClickListener(v -> select(index, true));
            b.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    lastFocusedScene = index;
                    openWasLast = false;
                }
            });
            b.setOnKeyListener((v, keyCode, event) -> event.getAction() == KeyEvent.ACTION_DOWN
                    && keyCode == KeyEvent.KEYCODE_DPAD_LEFT && index == 0);
            LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            if (i > 0) lp.setMarginStart(dp(2));
            group.addView(b, lp);
            sceneButtons.add(b);
        }
        home.addView(group, wrap());
        addView(home, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.75f));

        // ---- Trennlinie ----
        View divider = new View(ctx);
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
        open.setOnKeyListener((v, keyCode, event) -> event.getAction() == KeyEvent.ACTION_DOWN
                && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT);
        last.addView(open, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        addView(last, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        select(0, false);
    }

    /** Szene auswählen: volle Pille in primary, die anderen außen rund und innen 6 dp (fastSpatial). */
    private void select(int index, boolean animate) {
        selected = index;
        icon.setShape(index, animate);
        sceneLine.setText("Szene: " + SCENES[index]);
        float full = PillView.FULL, inner = Ui.dpf(getContext(), 6);
        for (int i = 0; i < sceneButtons.size(); i++) {
            PillView b = sceneButtons.get(i);
            boolean on = i == index;
            float start = on || i == 0 ? full : inner;
            float end = on || i == sceneButtons.size() - 1 ? full : inner;
            if (on) b.filled(palette.primary, palette.onPrimary); else b.filled(palette.secondaryContainer, palette.onSecondaryContainer);
            Fonts.apply(b, on ? 700 : 550);
            if (animate) b.animateCorners(start, end); else b.corners(start, end);
        }
    }

    /** Neue Farben aus der (gemeinsamen) Palette übernehmen, z. B. während der Überblendung nach Wallpaper-Wechsel. */
    void recolor() {
        icon.set(getContext().getDrawable(R.drawable.mein_ic_home), palette.primary, palette.onPrimary);
        title.setTextColor(palette.onSurface);
        sceneLine.setTextColor(palette.onSurfaceVariant);
        lastLabel.setTextColor(palette.onSurfaceVariant);
        lastName.setTextColor(palette.onSurface);
        lastLine.setTextColor(palette.onSurfaceVariant);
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
        lastLine.setText(ago.length() > 0 ? ago + " · öffnet die App" : "öffnet die App");
        open.setVisibility(VISIBLE);
        open.setFocusable(true);
    }

    /** Fokus auf das zuletzt fokussierte Element im Banner (Start: die aktive Szene). */
    boolean focusRemembered() {
        if (openWasLast && open.isFocusable()) return open.requestFocus();
        return sceneButtons.get(lastFocusedScene).requestFocus();
    }

    boolean containsFocus() {
        return findFocus() != null;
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
        return t;
    }

    private static LayoutParams wrap() {
        return new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(float v) {
        return Ui.dp(getContext(), v);
    }
}
