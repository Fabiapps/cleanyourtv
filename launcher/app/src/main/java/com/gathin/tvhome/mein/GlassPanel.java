package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.widget.LinearLayout;

/** Eine Fläche mit Glas-Hintergrund und festem Eckenradius: das Banner und die Dropdown-Menüs. */
public class GlassPanel extends LinearLayout {
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private Glass glass;
    private float radius;

    public GlassPanel(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
    }

    public GlassPanel glass(Glass g, float radiusDp) {
        glass = g;
        radius = Ui.dpf(getContext(), radiusDp);
        invalidate();
        return this;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (glass == null) return;
        rect.set(0, 0, getWidth(), getHeight());
        path.reset();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        glass.draw(canvas, this, path);
    }
}
