package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Typeface;
import android.util.Log;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Roboto Flex (OFL, Lizenz in assets/licenses/) als variable Schrift. Jede Kombination aus Gewicht und Breite
 * wird einmal gebaut und wiederverwendet. Fällt die Datei aus, gilt die Systemschrift.
 */
public final class Fonts {
    private static final String TAG = "MeinFonts";
    private static final String ASSET = "fonts/RobotoFlex.ttf";
    private static final Map<String, Typeface> CACHE = new HashMap<>();

    private Fonts() {
    }

    public static Typeface get(Context ctx, int weight) {
        return get(ctx, weight, 100);
    }

    /** weight 100–1000 (Achse wght), width 25–151 (Achse wdth, DESIGN.md: 106–108 für große Titel). */
    public static synchronized Typeface get(Context ctx, int weight, int width) {
        String key = weight + "/" + width;
        Typeface t = CACHE.get(key);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(ctx.getAssets(), ASSET)
                    .setFontVariationSettings("'wght' " + weight + ", 'wdth' " + width)
                    .build();
        } catch (RuntimeException e) {
            Log.w(TAG, "Roboto Flex nicht ladbar, nehme die Systemschrift", e);
        }
        if (t == null) t = Typeface.create(Typeface.SANS_SERIF, weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        CACHE.put(key, t);
        return t;
    }

    public static void apply(TextView v, int weight) {
        v.setTypeface(get(v.getContext(), weight));
    }

    /** Tabellenziffern: gleiche Breite für alle Ziffern, damit die Uhr nicht springt. */
    public static void tabular(TextView v) {
        v.setFontFeatureSettings("tnum");
    }
}
