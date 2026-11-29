package com.gathin.tvhome.mein;

import android.graphics.Color;

/**
 * Die Farbrollen aus DESIGN.md Abschnitt 3. Phase 1: ein festes dunkles Schema, passend zum Standard-Wallpaper
 * (Material-3-Rollen zu einem Pfirsich/Orange-Seed, Variante „Satt“). Phase 2 berechnet es aus dem Wallpaper.
 */
public final class Palette {
    public int primary = 0xFFFFB68C;
    public int onPrimary = 0xFF542200;
    public int primaryContainer = 0xFF7A3300;
    public int onPrimaryContainer = 0xFFFFDBC9;
    public int secondaryContainer = 0xFF5D4135;
    public int onSecondaryContainer = 0xFFFFDBCC;
    public int tertiaryContainer = 0xFF4E4A16;
    public int onTertiaryContainer = 0xFFF0E78C;
    public int surface = 0xFF1C120E;
    public int surfaceContainerHigh = 0xFF2E2420;
    public int onSurface = 0xFFF2DFD7;
    public int onSurfaceVariant = 0xFFD8C2B8;
    public int outline = 0xFFA08D84;

    /** Glas-Tönung: surface mit Alpha 0,55 (DESIGN.md Abschnitt 4). */
    public int glassTint() {
        return withAlpha(surface, 0.55f);
    }

    /** Die Containerfarbe für Kacheln ohne App-Banner, reihum. */
    public int fallbackContainer(int index) {
        switch (index % 3) {
            case 0: return primaryContainer;
            case 1: return tertiaryContainer;
            default: return secondaryContainer;
        }
    }

    public int onFallbackContainer(int index) {
        switch (index % 3) {
            case 0: return onPrimaryContainer;
            case 1: return onTertiaryContainer;
            default: return onSecondaryContainer;
        }
    }

    public static int withAlpha(int color, float alpha) {
        return Color.argb(Math.round(alpha * 255), Color.red(color), Color.green(color), Color.blue(color));
    }
}
