package com.gathin.tvhome.mein;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;

/**
 * Kompaktes Glas-Dropdown unter einer Pille (Eingänge, Einstellungen). Zeilen sind PillViews mit Fokusring,
 * ohne Skalierung. Öffnet mit einer kurzen Feder auf Alpha und Translation.
 */
public final class MenuPopup {
    private final Activity activity;
    private final Palette palette;
    private final GlassPanel panel;
    private final LinearLayout rows;
    private PopupWindow window;

    public MenuPopup(Activity activity, Palette palette, Glass glass) {
        this.activity = activity;
        this.palette = palette;
        panel = new GlassPanel(activity).glass(glass, 20);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(activity, 8);
        panel.setPadding(pad, pad, pad, pad);
        rows = panel;
    }

    public boolean isEmpty() {
        return rows.getChildCount() == 0;
    }

    /** Eine Zeile; status (darf null sein) steht gedämpft hinter dem Titel. */
    public void add(Drawable icon, String title, String status, Runnable action) {
        PillView row = new PillView(activity).filled(Color.TRANSPARENT, 0xFFFFFFFF);
        SpannableStringBuilder text = new SpannableStringBuilder(title);
        if (status != null) {
            int start = text.length();
            text.append("  ·  ").append(status);
            text.setSpan(new ForegroundColorSpan(palette.onSurfaceVariant), start, text.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        row.text(text, 13, 550).icon(icon, 16, 10).padding(14).focusScale(1f)
                .corners(Ui.dpf(activity, 12), Ui.dpf(activity, 12));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setOnClickListener(v -> {
            dismiss();
            action.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(activity, 40));
        lp.topMargin = rows.getChildCount() == 0 ? 0 : Ui.dp(activity, 4);
        rows.addView(row, lp);
    }

    public void separator() {
        View line = new View(activity);
        line.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Ui.dp(activity, 1)));
        int m = Ui.dp(activity, 6), h = Ui.dp(activity, 12);
        lp.setMargins(h, m, h, m);
        rows.addView(line, lp);
    }

    /** Hängt das Menü rechtsbündig unter anchor und fokussiert die erste Zeile. */
    public void show(View anchor, int minWidthDp) {
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int width = Math.max(Ui.dp(activity, minWidthDp), Math.min(panel.getMeasuredWidth(), Ui.dp(activity, 360)));
        window = new PopupWindow(panel, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));   // nötig, damit Zurück schließt
        window.setOutsideTouchable(true);
        window.setAnimationStyle(0);
        window.setElevation(0f);
        window.setClippingEnabled(false);
        panel.setAlpha(0f);
        panel.setTranslationY(-Ui.dpf(activity, 8));
        window.showAsDropDown(anchor, 0, Ui.dp(activity, 10), Gravity.END);
        Springs.to(panel, androidx.dynamicanimation.animation.DynamicAnimation.ALPHA, 1f, Springs.FAST_EFFECTS);
        Springs.to(panel, androidx.dynamicanimation.animation.DynamicAnimation.TRANSLATION_Y, 0f, Springs.FAST_SPATIAL);
        for (int i = 0; i < rows.getChildCount(); i++) {
            View child = rows.getChildAt(i);
            if (child.isFocusable()) {
                child.requestFocus();
                break;
            }
        }
    }

    public void dismiss() {
        if (window != null && window.isShowing()) window.dismiss();
    }
}
