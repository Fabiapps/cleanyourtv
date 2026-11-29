package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Das Szenen-Symbol im Banner: Expressive-Form in primary mit Haus-Icon (14 dp, onPrimary) in der Mitte.
 * Phase 1: statische Cookie-Form mit 9 Bögen. Phase 3 morpht zwischen Cookie9Sided, Flower, Sunny und
 * Clover4Leaf (androidx.graphics:graphics-shapes).
 */
final class SceneIcon extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private Drawable icon;
    private int iconSize;

    SceneIcon(Context ctx) {
        super(ctx);
        iconSize = Ui.dp(ctx, 14);
    }

    void set(Drawable icon, int shapeColor, int iconColor) {
        this.icon = icon == null ? null : icon.mutate();
        if (this.icon != null) this.icon.setTint(iconColor);
        fill.setColor(shapeColor);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cookie(path, w / 2f, h / 2f, Math.min(w, h) / 2f, 9);
    }

    /** Ein „Keks“: Radius schwankt weich mit lobes Bögen zwischen 86 % und 100 %. */
    static void cookie(Path p, float cx, float cy, float r, int lobes) {
        p.reset();
        int steps = lobes * 16;
        for (int i = 0; i <= steps; i++) {
            double a = 2 * Math.PI * i / steps - Math.PI / 2;
            double rr = r * (0.93 + 0.07 * Math.cos(lobes * (a + Math.PI / 2)));
            float x = (float) (cx + rr * Math.cos(a)), y = (float) (cy + rr * Math.sin(a));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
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
