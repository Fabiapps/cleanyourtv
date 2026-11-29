package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;

/**
 * Eine App-Kachel (DESIGN.md Abschnitt 2, „App-Reihe“): 16:9, das Banner der App, sonst Icon und Name auf einer
 * Containerfarbe. Fokus: Skalierung 1,08 (fastSpatial), Radius 12 → 18 dp (defaultSpatial), Ring 2 dp Weiß mit
 * 3 dp Abstand außerhalb der Fläche. Das Bild wird einmal in Kachelgröße gerendert und per BitmapShader mit
 * geglätteten Ecken gezeichnet; eine Radius-Änderung zeichnet nur diese Kachel neu, ohne neues Layout.
 */
public class TileView extends View {
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radiusRest, radiusFocus, ringGap, ringWidth;
    private float radius;
    private Drawable banner, icon;
    private CharSequence label = "";
    private Bitmap bitmap;
    private boolean bitmapStale = true;
    private boolean tintIcon;
    private StaticLayout labelLayout;

    static final FloatPropertyCompat<TileView> RADIUS = new FloatPropertyCompat<TileView>("radius") {
        @Override public float getValue(TileView v) { return v.radius; }
        @Override public void setValue(TileView v, float value) { v.radius = value; v.invalidate(); }
    };

    public TileView(Context ctx) {
        super(ctx);
        radiusRest = Ui.dpf(ctx, 12);
        radiusFocus = Ui.dpf(ctx, 18);
        radius = radiusRest;
        ringGap = Ui.dpf(ctx, 3);
        ringWidth = Ui.dpf(ctx, 2);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(ringWidth);
        ring.setColor(0xFFFFFFFF);
        text.setTextSize(Ui.sp(ctx, 13));
        text.setTypeface(Fonts.get(ctx, 600));
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setOutlineProvider(null);
    }

    /** Banner der App (oder null) und, als Ersatz, Icon und Name auf der Containerfarbe. */
    public void setContent(Drawable banner, Drawable icon, CharSequence label, int container, int onContainer) {
        this.banner = banner;
        this.icon = icon == null ? null : icon.mutate();
        this.label = label == null ? "" : label;
        fill.setColor(container);
        text.setColor(onContainer);
        if (this.icon != null && tintIcon) this.icon.setTint(onContainer);
        setContentDescription(label);
        bitmapStale = true;
        labelLayout = null;
        invalidate();
    }

    /** Nur die Farben der Ersatzdarstellung ändern (Banner-Bild bleibt). */
    public void setColors(int container, int onContainer) {
        fill.setColor(container);
        text.setColor(onContainer);
        if (icon != null && tintIcon) icon.setTint(onContainer);
        if (bitmap == null) invalidate();
    }

    public CharSequence getLabel() {
        return label;
    }

    /** Eigene Vektor-Symbole („Alle Apps“) werden eingefärbt, App-Icons nie. Vor setContent aufrufen. */
    public void setTintIcon(boolean tint) {
        tintIcon = tint;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        bitmapStale = true;
        labelLayout = null;
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        setZ(focused ? 1f : 0f);   // fokussierte Kachel über den Nachbarn zeichnen (ohne Schatten: kein Outline)
        Springs.to(this, DynamicAnimation.SCALE_X, focused ? 1.08f : 1f, Springs.FAST_SPATIAL);
        Springs.to(this, DynamicAnimation.SCALE_Y, focused ? 1.08f : 1f, Springs.FAST_SPATIAL);
        Springs.to(this, this, RADIUS, focused ? radiusFocus : radiusRest, Springs.DEFAULT_SPATIAL);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (PillView.isPressKey(keyCode) && event.getRepeatCount() == 0) {
            Springs.to(this, DynamicAnimation.SCALE_X, 0.95f, Springs.FAST_SPATIAL);
            Springs.to(this, DynamicAnimation.SCALE_Y, 0.95f, Springs.FAST_SPATIAL);
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (PillView.isPressKey(keyCode)) {
            float s = isFocused() ? 1.08f : 1f;
            Springs.to(this, DynamicAnimation.SCALE_X, s, Springs.FAST_SPATIAL);
            Springs.to(this, DynamicAnimation.SCALE_Y, s, Springs.FAST_SPATIAL);
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (bitmapStale) renderBitmap(w, h);
        rect.set(0, 0, w, h);
        if (bitmap != null) {
            canvas.drawRoundRect(rect, radius, radius, image);
        } else {
            canvas.drawRoundRect(rect, radius, radius, fill);
            drawFallback(canvas, w, h);
        }
        if (isFocused()) {
            float o = ringGap + ringWidth / 2f;
            rect.set(-o, -o, w + o, h + o);
            canvas.drawRoundRect(rect, radius + o, radius + o, ring);
        }
    }

    /** Das Banner einmal in Kachelgröße rendern (mittig zugeschnitten auf 16:9). */
    private void renderBitmap(int w, int h) {
        bitmapStale = false;
        if (bitmap != null) {
            bitmap.recycle();
            bitmap = null;
        }
        image.setShader(null);
        if (banner == null) return;
        int bw = Math.max(1, banner.getIntrinsicWidth()), bh = Math.max(1, banner.getIntrinsicHeight());
        if (banner.getIntrinsicWidth() <= 0) {
            bw = w;
            bh = h;
        }
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        float scale = Math.max(w / (float) bw, h / (float) bh);
        int dw = Math.round(bw * scale), dh = Math.round(bh * scale);
        int left = (w - dw) / 2, top = (h - dh) / 2;
        banner.setBounds(left, top, left + dw, top + dh);
        banner.draw(c);
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(new Matrix());
        image.setShader(shader);
    }

    /** Ersatz ohne Banner: Icon und Name nebeneinander, mittig. */
    private void drawFallback(Canvas canvas, int w, int h) {
        int iconSize = icon != null ? Math.round(Math.min(h * 0.38f, Ui.dpf(getContext(), 22))) : 0;
        int gap = icon != null ? Ui.dp(getContext(), 8) : 0;
        int pad = Ui.dp(getContext(), 10);
        int maxText = Math.max(0, w - 2 * pad - iconSize - gap);
        if (labelLayout == null || labelLayout.getWidth() != maxText) {
            CharSequence t = TextUtils.ellipsize(label, text, maxText, TextUtils.TruncateAt.END);
            int tw = (int) Math.ceil(text.measureText(t, 0, t.length()));
            labelLayout = StaticLayout.Builder.obtain(t, 0, t.length(), text, Math.max(1, Math.min(tw, maxText)))
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setMaxLines(1).build();
        }
        int total = iconSize + gap + labelLayout.getWidth();
        int x = (w - total) / 2;
        if (icon != null) {
            int top = (h - iconSize) / 2;
            icon.setBounds(x, top, x + iconSize, top + iconSize);
            icon.draw(canvas);
        }
        canvas.save();
        canvas.translate(x + iconSize + gap, (h - labelLayout.getHeight()) / 2f);
        labelLayout.draw(canvas);
        canvas.restore();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (bitmap != null) {
            bitmap.recycle();
            bitmap = null;
            bitmapStale = true;
        }
    }
}
