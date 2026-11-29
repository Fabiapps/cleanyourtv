package com.gathin.tvhome.mein;

import android.animation.ArgbEvaluator;
import android.graphics.Color;

import com.gathin.tvhome.mein.mcu.dynamiccolor.DynamicScheme;
import com.gathin.tvhome.mein.mcu.hct.Hct;
import com.gathin.tvhome.mein.mcu.scheme.SchemeFidelity;
import com.gathin.tvhome.mein.mcu.scheme.SchemeTonalSpot;
import com.gathin.tvhome.mein.mcu.scheme.SchemeVibrant;

/**
 * Die Farbrollen aus DESIGN.md Abschnitt 3. Berechnet aus der Quellfarbe des Wallpapers (Material Color Utilities,
 * dunkles Schema), Variante einstellbar: Satt (Vibrant, Standard), Standard (Tonal Spot), Bildtreu (Fidelity).
 * Die Startwerte gelten, bis das erste Schema berechnet ist.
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

    private static final ArgbEvaluator ARGB = new ArgbEvaluator();

    /** Dunkles Schema zur Quellfarbe seed in der Variante aus MeinSettings. */
    static Palette fromSeed(int seed, String variant) {
        Hct source = Hct.fromInt(seed);
        DynamicScheme s;
        if (MeinSettings.VARIANT_TONAL.equals(variant)) {
            s = new SchemeTonalSpot(source, true, 0.0);
        } else if (MeinSettings.VARIANT_FIDELITY.equals(variant)) {
            s = new SchemeFidelity(source, true, 0.0);
        } else {
            s = new SchemeVibrant(source, true, 0.0);
        }
        Palette p = new Palette();
        p.primary = s.getPrimary();
        p.onPrimary = s.getOnPrimary();
        p.primaryContainer = s.getPrimaryContainer();
        p.onPrimaryContainer = s.getOnPrimaryContainer();
        p.secondaryContainer = s.getSecondaryContainer();
        p.onSecondaryContainer = s.getOnSecondaryContainer();
        p.tertiaryContainer = s.getTertiaryContainer();
        p.onTertiaryContainer = s.getOnTertiaryContainer();
        p.surface = s.getSurface();
        p.surfaceContainerHigh = s.getSurfaceContainerHigh();
        p.onSurface = s.getOnSurface();
        p.onSurfaceVariant = s.getOnSurfaceVariant();
        p.outline = s.getOutline();
        return p;
    }

    void copyFrom(Palette o) {
        lerp(o, o, 0f);
    }

    /** Diese Palette auf den Zwischenstand von a nach b bei t (0..1) setzen. */
    void lerp(Palette a, Palette b, float t) {
        primary = mix(a.primary, b.primary, t);
        onPrimary = mix(a.onPrimary, b.onPrimary, t);
        primaryContainer = mix(a.primaryContainer, b.primaryContainer, t);
        onPrimaryContainer = mix(a.onPrimaryContainer, b.onPrimaryContainer, t);
        secondaryContainer = mix(a.secondaryContainer, b.secondaryContainer, t);
        onSecondaryContainer = mix(a.onSecondaryContainer, b.onSecondaryContainer, t);
        tertiaryContainer = mix(a.tertiaryContainer, b.tertiaryContainer, t);
        onTertiaryContainer = mix(a.onTertiaryContainer, b.onTertiaryContainer, t);
        surface = mix(a.surface, b.surface, t);
        surfaceContainerHigh = mix(a.surfaceContainerHigh, b.surfaceContainerHigh, t);
        onSurface = mix(a.onSurface, b.onSurface, t);
        onSurfaceVariant = mix(a.onSurfaceVariant, b.onSurfaceVariant, t);
        outline = mix(a.outline, b.outline, t);
    }

    private static int mix(int a, int b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        return (Integer) ARGB.evaluate(t, a, b);
    }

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
