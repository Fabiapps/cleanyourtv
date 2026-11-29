package com.gathin.tvhome.mein;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/**
 * Glas aus DESIGN.md Abschnitt 4, nur für Banner, Pillen und Menüs. Modus „Selektiv“: den passenden Ausschnitt
 * des einmal weichgezeichneten 1/8-Wallpapers hochskaliert in die Form zeichnen (gleiche Lage wie das Wallpaper),
 * darüber Tönung surface mit Alpha 0,55 und 1 dp Kante Weiß 12 %. Modus „Aus“: deckend surfaceContainerHigh,
 * Kante Weiß 6 %. Kein RenderEffect, kein Blur pro Frame: pro Zeichnen nur eine Shader-Matrix.
 */
public final class Glass {
    private final Paint blur = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final int[] loc = new int[2];
    private BitmapShader shader, lightShader;
    private float bitmapScale = 1f, lightScale = 1f;
    private final Paint lightBlur = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private boolean on = true;
    /** Deckkraft der Tönung über dem weichgezeichneten Bild (DESIGN.md: 0,55; das Banner ist einstellbar). */
    private float tintAlpha = 0.55f;
    /** „Milchglas“ (Tönung 0): Blur wie sonst, statt dunkler Tönung ein weißer Schleier (2 %), hellere Kante und
     *  Lichtreflex oben. */
    private final Paint milk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int sheenHeight = -1;

    public Glass(View anyView, Palette palette) {
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Ui.dpf(anyView.getContext(), 1));
        apply(palette, true);
    }

    public void apply(Palette palette, boolean selective) {
        on = selective;
        tint.setColor(selective ? Palette.withAlpha(palette.surface, tintAlpha) : palette.surfaceContainerHigh);
        edge.setColor(!selective ? 0x0FFFFFFF : isClear() ? 0x40FFFFFF : 0x1FFFFFFF);
    }

    /** Deckkraft der Tönung im Modus „Selektiv“; wirkt beim nächsten apply(). */
    public Glass tintAlpha(float alpha) {
        tintAlpha = alpha;
        return this;
    }

    /** Die weichgezeichnete Kopie; screenWidth ist die Breite, auf die sie hochskaliert wird. */
    public void setBlurred(Bitmap blurred, int screenWidth) {
        if (blurred == null) {
            shader = null;
            blur.setShader(null);
            return;
        }
        shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        blur.setShader(shader);
        bitmapScale = screenWidth / (float) blurred.getWidth();
    }

    /** Die leicht weichgezeichnete Kopie für „Milchglas“ (darf null sein: dann die normale). */
    public void setBlurredLight(Bitmap light, int screenWidth) {
        if (light == null) {
            lightShader = null;
            lightBlur.setShader(null);
            return;
        }
        lightShader = new BitmapShader(light, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        lightBlur.setShader(lightShader);
        lightScale = screenWidth / (float) light.getWidth();
    }

    public boolean isOn() {
        return on;
    }

    private boolean isClear() {
        return tintAlpha <= 0.001f;
    }

    /** Füllt path (in den Koordinaten von v) mit Glas und zieht die Kante. */
    public void draw(Canvas canvas, View v, Path path) {
        if (on && isClear()) {
            // Milchglas: weichgezeichnetes Wallpaper, weißer Schleier 2 %, Lichtreflex (Weiß 10 % → 0 bis zur halben
            // Höhe) und hellere Kante. Der Reflex-Shader wird nur bei neuer Höhe neu angelegt.
            if (lightShader != null) {
                drawBlur(canvas, v, path, lightShader, lightBlur, lightScale);
            } else if (shader != null) {
                drawBlur(canvas, v, path, shader, blur, bitmapScale);
            }
            milk.setColor(0x05FFFFFF);   // ≈ 2 % Weiß
            canvas.drawPath(path, milk);
            int h = v.getHeight();
            if (h != sheenHeight) {
                sheenHeight = h;
                sheen.setShader(new LinearGradient(0, v.getScrollY(), 0, v.getScrollY() + h * 0.5f,
                        0x1AFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            }
            canvas.drawPath(path, sheen);
            canvas.drawPath(path, edge);
            return;
        }
        if (on && shader != null) drawBlur(canvas, v, path, shader, blur, bitmapScale);
        canvas.drawPath(path, tint);
        canvas.drawPath(path, edge);
    }

    /** Den passenden Ausschnitt der weichgezeichneten Kopie in path zeichnen. */
    private void drawBlur(Canvas canvas, View v, Path path, BitmapShader sh, Paint paint, float k) {
        // Lokaler Punkt p liegt auf dem Bildschirm bei loc + p·s; das Blur-Bild deckt den Bildschirm mit Faktor k.
        v.getLocationOnScreen(loc);
        float s = v.getScaleX() == 0f ? 1f : v.getScaleX();
        matrix.setScale(k / s, k / s);
        matrix.postTranslate(-loc[0] / s + v.getScrollX(), -loc[1] / s + v.getScrollY());
        sh.setLocalMatrix(matrix);
        canvas.drawPath(path, paint);
    }
}
