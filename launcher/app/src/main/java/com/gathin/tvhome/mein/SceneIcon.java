package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.graphics.shapes.Morph;
import androidx.graphics.shapes.RoundedPolygon;
import androidx.graphics.shapes.Shapes_androidKt;

/**
 * Das Szenen-Symbol im Banner: Expressive-Form in primary mit Haus-Icon (14 dp, onPrimary) in der Mitte. Wechselt
 * die aktive Szene, morpht die Form zur Form dieser Szene (defaultSpatial) – der einzige Morph auf dem Screen.
 */
final class SceneIcon extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path unit = new Path(), path = new Path();
    private final Matrix scale = new Matrix();
    private Drawable icon;
    private final int iconSize;
    private int shape = 0;
    private Morph morph;
    private float progress = 1f;
    private SpringAnimation spring;

    private static final FloatPropertyCompat<SceneIcon> PROGRESS = new FloatPropertyCompat<SceneIcon>("morph") {
        @Override public float getValue(SceneIcon v) { return v.progress; }
        @Override public void setValue(SceneIcon v, float value) { v.progress = value; v.rebuild(); }
    };

    SceneIcon(Context ctx) {
        super(ctx);
        iconSize = Ui.dp(ctx, 14);
        rebuild();
    }

    void set(Drawable icon, int shapeColor, int iconColor) {
        this.icon = icon == null ? null : icon.mutate();
        if (this.icon != null) this.icon.setTint(iconColor);
        fill.setColor(shapeColor);
        invalidate();
    }

    /** Zur Form der Szene index wechseln; animate=false setzt sie sofort. */
    void setShape(int index, boolean animate) {
        RoundedPolygon[] shapes = ExpressiveShapes.all();
        int target = Math.floorMod(index, shapes.length);
        if (target == shape && morph == null) return;
        // Aus der aktuell sichtbaren Form starten: eine laufende Animation endet auf ihrer Zielform.
        int from = shape;
        shape = target;
        if (!animate || Springs.off(getContext())) {
            if (spring != null) spring.cancel();
            morph = null;
            progress = 1f;
            rebuild();
            return;
        }
        morph = new Morph(shapes[from], shapes[target]);
        if (spring == null) {
            spring = new SpringAnimation(this, PROGRESS);
            spring.setMinimumVisibleChange(1f / 500f);   // Fortschritt 0..1: feine Schwelle, sonst springt der Morph
            spring.setSpring(new SpringForce(1f).setDampingRatio(Springs.DEFAULT_SPATIAL[0])
                    .setStiffness(Springs.DEFAULT_SPATIAL[1]));
        }
        spring.cancel();
        progress = 0f;
        spring.setStartValue(0f);
        spring.start();
    }

    /** Pfad im Einheitsquadrat neu erzeugen und auf die View-Größe skalieren. */
    private void rebuild() {
        unit.reset();
        if (morph != null) {
            Shapes_androidKt.toPath(morph, progress, unit);
        } else {
            Shapes_androidKt.toPath(ExpressiveShapes.all()[shape], unit);
        }
        scale.setScale(getWidth(), getHeight());
        unit.transform(scale, path);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuild();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawPath(path, fill);
        if (icon != null) {
            int l = (getWidth() - iconSize) / 2, t = (getHeight() - iconSize) / 2;
            icon.setBounds(l, t, l + iconSize, t + iconSize);
            icon.draw(canvas);
        }
    }
}
