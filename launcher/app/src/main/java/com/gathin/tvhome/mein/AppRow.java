package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.dynamicanimation.animation.DynamicAnimation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Die App-Reihe unten (DESIGN.md Abschnitt 2): Dock-Kacheln 16:9 mit 12 dp Abstand, zuletzt „Alle Apps“.
 * Der Name steht nur unter der fokussierten Kachel (12 sp, Gewicht 600, Weiß, 8 dp darunter) und blendet mit
 * fastEffects ein und aus. Die Enden der Reihe fallen nicht durch; die zuletzt fokussierte Kachel wird gemerkt.
 */
final class AppRow extends LinearLayout {
    private final LinearLayout tiles;
    private final TextView name;
    private final List<TileView> views = new ArrayList<>();
    private int lastFocused;
    private int tileWidth, tileHeight;

    AppRow(Context ctx) {
        super(ctx);
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        tiles = new LinearLayout(ctx);
        tiles.setOrientation(HORIZONTAL);
        tiles.setClipChildren(false);
        tiles.setClipToPadding(false);
        addView(tiles, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout labelRow = new FrameLayout(ctx);
        labelRow.setClipChildren(false);
        name = new TextView(ctx);
        name.setTextColor(Color.WHITE);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTypeface(Fonts.get(ctx, 600));
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setMaxLines(1);
        name.setIncludeFontPadding(false);
        name.setAlpha(0f);
        name.setShadowLayer(Ui.dpf(ctx, 8), 0, Ui.dpf(ctx, 1), 0x59000000);
        labelRow.addView(name, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 16));
        // 8 dp unter der Kachel, gemessen ab ihrer fokussierten Größe (Skalierung 1,08 um die Mitte).
        lp.topMargin = Ui.dp(ctx, 8);
        addView(labelRow, lp);
        OnLayoutChangeListener relayout = (v, l, t, r, b, ol, ot, or, ob) -> placeName();
        name.addOnLayoutChangeListener(relayout);
        tiles.addOnLayoutChangeListener(relayout);
    }

    /** Kachelgröße aus der verfügbaren Breite: n Kacheln, 12 dp Abstand, 16:9. */
    void layoutFor(int contentWidth, int count) {
        int gap = Ui.dp(getContext(), 12);
        tileWidth = (contentWidth - (count - 1) * gap) / Math.max(1, count);
        tileHeight = Math.round(tileWidth * 9f / 16f);
        ((LayoutParams) getChildAt(1).getLayoutParams()).topMargin =
                Ui.dp(getContext(), 8) + Math.round(tileHeight * 0.04f);
    }

    int tileWidth() {
        return tileWidth;
    }

    int tileHeight() {
        return tileHeight;
    }

    TileView add(int index) {
        TileView t = new TileView(getContext());
        LayoutParams lp = new LayoutParams(tileWidth, tileHeight);
        if (index > 0) lp.setMarginStart(Ui.dp(getContext(), 12));
        tiles.addView(t, lp);
        views.add(t);
        t.setOnFocusChangeListener((v, has) -> onTileFocus(views.indexOf(t), has));
        t.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            int i = views.indexOf(t);
            // Die Enden fallen nicht durch.
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && i == 0) return true;
            return keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && i == views.size() - 1;
        });
        return t;
    }

    void recolor(Palette p) {
        for (int i = 0; i < views.size(); i++) views.get(i).setColors(p.fallbackContainer(i), p.onFallbackContainer(i));
    }

    void clear() {
        tiles.removeAllViews();
        views.clear();
    }

    List<TileView> tiles() {
        return views;
    }

    /** Fokus auf die zuletzt fokussierte Kachel (Start: die erste). */
    boolean focusRemembered() {
        if (views.isEmpty()) return false;
        return views.get(Math.min(lastFocused, views.size() - 1)).requestFocus();
    }

    void resetMemory() {
        lastFocused = 0;
    }

    boolean hasFocusedTile() {
        for (TileView t : views) if (t.isFocused()) return true;
        return false;
    }

    /** Den Namen mittig unter die gemerkte Kachel setzen; nach jedem Layout neu (Breiten erst dann bekannt). */
    private void placeName() {
        if (views.isEmpty()) return;
        TileView t = views.get(Math.min(lastFocused, views.size() - 1));
        name.setTranslationX(t.getLeft() + t.getWidth() / 2f - name.getWidth() / 2f);
    }

    private void onTileFocus(int index, boolean has) {
        if (has) {
            lastFocused = index;
            name.setText(views.get(index).getLabel());
            placeName();
            Springs.to(name, DynamicAnimation.ALPHA, 1f, Springs.FAST_EFFECTS);
        } else {
            // Nur ausblenden, wenn der Fokus die Reihe ganz verlässt (sonst setzt die nächste Kachel den Namen).
            post(() -> {
                if (!hasFocusedTile()) Springs.to(name, DynamicAnimation.ALPHA, 0f, Springs.FAST_EFFECTS);
            });
        }
    }
}
