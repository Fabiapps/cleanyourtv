package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.TextView;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;

/**
 * Pille, Chip oder Button aus DESIGN.md: Glas (Pillen oben), gefüllt (Szenen-Buttons, „Öffnen“) oder
 * Chip (nicht fokussierbar). Ecken links und rechts getrennt und per Feder veränderbar (Buttongruppe:
 * außen rund, innen 6 dp, ausgewählt volle Pille). Fokus: Skalierung + Ring 2 dp Weiß mit 3 dp Abstand,
 * außerhalb der eigenen Fläche gezeichnet (die Eltern haben clipChildren=false).
 */
public class PillView extends TextView {
    public static final int GLASS = 0, FILLED = 1, CHIP = 2;

    /** Radius, der „voll rund“ bedeutet: wird auf die halbe Höhe begrenzt. */
    public static final float FULL = 10000f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float ringGap, ringWidth;
    private int style = GLASS;
    private float startRadius = FULL, endRadius = FULL;
    private float focusScale = 1.06f;
    private Drawable icon;
    private int iconSize;
    private boolean tintIcon = true;
    /** Ring innen am Rand statt 3 dp außerhalb: für eng stehende Buttons (Buttongruppe mit 2 dp Abstand). */
    private boolean ringInside;
    private Glass glass;

    static final FloatPropertyCompat<PillView> START_RADIUS = new FloatPropertyCompat<PillView>("startRadius") {
        @Override public float getValue(PillView v) { return v.startRadius; }
        @Override public void setValue(PillView v, float value) { v.startRadius = value; v.invalidate(); }
    };
    static final FloatPropertyCompat<PillView> END_RADIUS = new FloatPropertyCompat<PillView>("endRadius") {
        @Override public float getValue(PillView v) { return v.endRadius; }
        @Override public void setValue(PillView v, float value) { v.endRadius = value; v.invalidate(); }
    };

    public PillView(Context ctx) {
        super(ctx);
        ringGap = Ui.dpf(ctx, 3);
        ringWidth = Ui.dpf(ctx, 2);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(ringWidth);
        ring.setColor(0xFFFFFFFF);
        setGravity(Gravity.CENTER);
        setMaxLines(1);
        setHorizontallyScrolling(false);
        setEllipsize(android.text.TextUtils.TruncateAt.END);
        setIncludeFontPadding(false);
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setBackground(null);
        setOutlineProvider(null);   // kein Schatten durch setZ
    }

    /** Glas-Hintergrund (Tönung + Kante, in Phase 2 mit weichgezeichnetem Wallpaper). */
    public PillView glass(Glass g) {
        style = GLASS;
        glass = g;
        setTextColor(0xFFFFFFFF);
        invalidate();
        return this;
    }

    public PillView filled(int background, int foreground) {
        style = FILLED;
        fill.setColor(background);
        setTextColor(foreground);
        invalidate();
        return this;
    }

    public PillView chip(int background, int foreground) {
        filled(background, foreground);
        style = CHIP;
        setFocusable(false);
        setClickable(false);
        return this;
    }

    public PillView text(CharSequence text, float sp, int weight) {
        setText(text);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        Fonts.apply(this, weight);
        return this;
    }

    /** App-Icon in Originalfarben (ohne Einfärbung). */
    public PillView appIcon(Drawable d, float sizeDp, float gapDp) {
        tintIcon = false;
        return icon(d, sizeDp, gapDp);
    }

    public PillView icon(Drawable d, float sizeDp, float gapDp) {
        icon = d == null ? null : d.mutate();
        iconSize = Ui.dp(getContext(), sizeDp);
        if (icon != null) {
            if (tintIcon) icon.setTint(getCurrentTextColor());
            icon.setBounds(0, 0, iconSize, iconSize);
        }
        setCompoundDrawablesRelative(icon, null, null, null);
        setCompoundDrawablePadding(getText().length() == 0 ? 0 : Ui.dp(getContext(), gapDp));
        return this;
    }

    public PillView padding(float horizontalDp) {
        int h = Ui.dp(getContext(), horizontalDp);
        setPaddingRelative(h, 0, h, 0);
        return this;
    }

    public PillView corners(float startPx, float endPx) {
        startRadius = startPx;
        endRadius = endPx;
        invalidate();
        return this;
    }

    /** Ecken per Feder (fastSpatial) ändern, z. B. wenn ein Szenen-Button aktiv wird. */
    public void animateCorners(float startPx, float endPx) {
        float half = getHeight() / 2f;
        startRadius = Math.min(startRadius, half);
        endRadius = Math.min(endRadius, half);
        Springs.to(this, this, START_RADIUS, Math.min(startPx, half > 0 ? half : startPx), Springs.FAST_SPATIAL);
        Springs.to(this, this, END_RADIUS, Math.min(endPx, half > 0 ? half : endPx), Springs.FAST_SPATIAL);
    }

    /** Fokusring innen zeichnen und nicht vergrößern: nichts ragt über die eigene Fläche in die Nachbarn. */
    public PillView ringInside() {
        ringInside = true;
        focusScale = 1f;
        return this;
    }

    public PillView focusScale(float scale) {
        focusScale = scale;
        return this;
    }

    @Override
    public void setTextColor(int color) {
        super.setTextColor(color);
        if (icon != null && tintIcon) icon.setTint(color);
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        setZ(focused ? 1f : 0f);   // über den Nachbarn zeichnen, sonst deckt der rechte Nachbar den Ring ab
        Springs.to(this, DynamicAnimation.SCALE_X, focused ? focusScale : 1f, Springs.FAST_SPATIAL);
        Springs.to(this, DynamicAnimation.SCALE_Y, focused ? focusScale : 1f, Springs.FAST_SPATIAL);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (isPressKey(keyCode) && event.getRepeatCount() == 0) {
            Springs.to(this, DynamicAnimation.SCALE_X, 0.95f, Springs.FAST_SPATIAL);
            Springs.to(this, DynamicAnimation.SCALE_Y, 0.95f, Springs.FAST_SPATIAL);
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (isPressKey(keyCode)) {
            float s = isFocused() ? focusScale : 1f;
            Springs.to(this, DynamicAnimation.SCALE_X, s, Springs.FAST_SPATIAL);
            Springs.to(this, DynamicAnimation.SCALE_Y, s, Springs.FAST_SPATIAL);
        }
        return super.onKeyUp(keyCode, event);
    }

    static boolean isPressKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_BUTTON_A;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), half = h / 2f;
        float rs = Math.min(startRadius, half), re = Math.min(endRadius, half);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float left = rtl ? re : rs, right = rtl ? rs : re;
        rect.set(getScrollX(), getScrollY(), getScrollX() + w, getScrollY() + h);
        roundRect(path, rect, left, right);
        if (style == GLASS && glass != null) {
            glass.draw(canvas, this, path);
        } else {
            canvas.drawPath(path, fill);
        }
        super.onDraw(canvas);
    }

    @Override
    public void draw(Canvas canvas) {
        super.draw(canvas);
        if (!isFocused()) return;
        float h = getHeight(), half = h / 2f;
        float rs = Math.min(startRadius, half), re = Math.min(endRadius, half);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        // Außen: 3 dp Abstand + halbe Strichbreite. Innen: halbe Strichbreite nach innen, Radien entsprechend kleiner.
        float o = ringInside ? -ringWidth / 2f : ringGap + ringWidth / 2f;
        rect.set(getScrollX() - o, getScrollY() - o, getScrollX() + getWidth() + o, getScrollY() + h + o);
        roundRect(path, rect, Math.max(0f, (rtl ? re : rs) + o), Math.max(0f, (rtl ? rs : re) + o));
        canvas.drawPath(path, ring);
    }

    /** Rechteck mit eigenem Radius links (oben+unten) und rechts (oben+unten). */
    static void roundRect(Path p, RectF r, float left, float right) {
        p.reset();
        p.addRoundRect(r, new float[]{left, left, right, right, right, right, left, left}, Path.Direction.CW);
    }
}
