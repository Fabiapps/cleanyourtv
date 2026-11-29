package com.gathin.tvhome.mein;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Glas aus DESIGN.md Abschnitt 4, nur für Banner und Pillen. Phase 1: Tönung surface mit Alpha 0,55 und 1 dp
 * Kante Weiß 12 %. Phase 2 zeichnet darunter den passenden Ausschnitt eines einmal weichgezeichneten
 * 1/8-Wallpapers. Modus „Aus“: deckend surfaceContainerHigh, Kante Weiß 6 %.
 */
public final class Glass {
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on = true;

    public Glass(View anyView, Palette palette) {
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Ui.dpf(anyView.getContext(), 1));
        apply(palette, true);
    }

    public void apply(Palette palette, boolean selective) {
        on = selective;
        tint.setColor(selective ? palette.glassTint() : palette.surfaceContainerHigh);
        edge.setColor(selective ? 0x1FFFFFFF : 0x0FFFFFFF);
    }

    public boolean isOn() {
        return on;
    }

    /** Füllt path (in den Koordinaten von v) mit Glas und zieht die Kante. */
    public void draw(Canvas canvas, View v, Path path) {
        canvas.drawPath(path, tint);
        canvas.drawPath(path, edge);
    }
}
