package com.gathin.tvhome.mein;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Gemeinsamer Aufbau der eigenen Einstellungsseiten: weichgezeichnetes Wallpaper als Hintergrund, Titel, eine
 * Glas-Fläche mit Zeilen (Bezeichnung links, Wert rechts, Fokusring).
 */
class SettingsScreen {
    final Activity activity;
    final Palette palette;
    final Glass glass;
    final LinearLayout rows;
    final TextView title;
    final FrameLayout root;

    SettingsScreen(Activity activity, String titleText) {
        this.activity = activity;
        MeinSettings settings = new MeinSettings(activity);
        WallpaperStore store = new WallpaperStore(activity);
        palette = Palette.fromSeed(store.seed(), settings.variant());
        root = new FrameLayout(activity);
        root.setClipChildren(false);
        glass = new Glass(root, palette);
        glass.apply(palette, settings.glassOn());

        // Hintergrund: die weichgezeichnete Glas-Kopie, abgedunkelt (billig, kein 8-MB-Bitmap).
        Bitmap blurred = BitmapFactory.decodeFile(store.glass().getPath());
        Drawable bg = blurred != null
                ? new LayerDrawable(new Drawable[]{new BitmapDrawable(activity.getResources(), blurred),
                        new ColorDrawable(0x66000000)})
                : new ColorDrawable(palette.surface);
        activity.getWindow().setBackgroundDrawable(bg);
        if (blurred != null) glass.setBlurred(blurred, activity.getResources().getDisplayMetrics().widthPixels);

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        column.setPadding(Ui.dp(activity, 48), Ui.dp(activity, 28), Ui.dp(activity, 48), Ui.dp(activity, 28));
        title = new TextView(activity);
        title.setText(titleText);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Fonts.get(activity, 700, 106));
        title.setIncludeFontPadding(false);
        column.addView(title);

        ScrollView scroll = new ScrollView(activity);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);
        GlassPanel panel = new GlassPanel(activity).glass(glass, 24);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(activity, 12);
        panel.setPadding(pad, pad, pad, pad);
        rows = panel;
        scroll.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(activity, 560),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(activity, 20);
        column.addView(scroll, slp);
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        activity.setContentView(root);
    }

    /** Eine Zeile; value darf null sein. Gibt das Wert-Feld zurück, damit es aktualisiert werden kann. */
    TextView row(int iconRes, String label, String value, View.OnClickListener click) {
        FrameLayout row = new FrameLayout(activity);
        row.setClipChildren(false);
        PillView pill = new PillView(activity).filled(0x00000000, 0xFFFFFFFF).text(label, 15, 550)
                .icon(iconRes == 0 ? new ColorDrawable(0) : activity.getDrawable(iconRes), 18, 12).padding(16).focusScale(1f);
        pill.corners(Ui.dpf(activity, 14), Ui.dpf(activity, 14));
        pill.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        pill.setOnClickListener(click);
        row.addView(pill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        TextView v = new TextView(activity);
        v.setTextColor(palette.primary);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        v.setTypeface(Fonts.get(activity, 600));
        v.setText(value);
        v.setFocusable(false);
        FrameLayout.LayoutParams vlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        vlp.setMarginEnd(Ui.dp(activity, 18));
        row.addView(v, vlp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(activity, 52));
        if (rows.getChildCount() > 0) lp.topMargin = Ui.dp(activity, 4);
        rows.addView(row, lp);
        return v;
    }

    /** Ein erklärender Text unter einer Zeile. */
    void note(String text) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setTextColor(palette.onSurfaceVariant);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(Fonts.get(activity, 500));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(activity, 16), Ui.dp(activity, 2), Ui.dp(activity, 16), Ui.dp(activity, 6));
        rows.addView(t, lp);
    }

    void focusFirst() {
        for (int i = 0; i < rows.getChildCount(); i++) {
            View c = rows.getChildAt(i);
            if (c instanceof FrameLayout) {
                ((FrameLayout) c).getChildAt(0).requestFocus();
                return;
            }
        }
    }
}
