package com.gathin.tvhome.mein;

import android.content.Context;
import android.provider.Settings;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.gathin.tvhome.R;

import java.util.HashMap;
import java.util.Map;

/**
 * Die Federn aus Material 3 Expressive (DESIGN.md Abschnitt 5) als Dämpfung/Steifigkeit, und ein Helfer, der pro
 * View und Eigenschaft eine Feder wiederverwendet. Bei „Animationen entfernen“ springt der Wert sofort ans Ziel.
 */
public final class Springs {
    /** Fokus-Skalierung, Szenen-Button aktiv, Druck-Feedback. */
    public static final float[] FAST_SPATIAL = {0.6f, 800f};
    /** Eckenradius der Kachel, Szenen-Symbol-Morph. */
    public static final float[] DEFAULT_SPATIAL = {0.8f, 380f};
    /** Name unter der Kachel ein/aus: kein Überschwingen. */
    public static final float[] FAST_EFFECTS = {1.0f, 3800f};
    /** Farbwechsel nach Wallpaper-Wechsel. */
    public static final float[] SLOW_EFFECTS = {1.0f, 800f};

    private Springs() {
    }

    /** Android-Einstellung „Animationen entfernen“ (Animator-Dauer 0). */
    public static boolean off(Context ctx) {
        return Settings.Global.getFloat(ctx.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
    }

    public static void to(View v, DynamicAnimation.ViewProperty property, float target, float[] spec) {
        to(v, v, property, target, spec);
    }

    /** Animiert property von obj zum Ziel; die Federn hängen als Map am Tag R.id.mein_springs von v. */
    @SuppressWarnings("unchecked")
    public static <T> void to(View v, T obj, FloatPropertyCompat<T> property, float target, float[] spec) {
        Object tag = v.getTag(R.id.mein_springs);
        Map<Object, SpringAnimation> map;
        if (tag instanceof Map) {
            map = (Map<Object, SpringAnimation>) tag;
        } else {
            map = new HashMap<>();
            v.setTag(R.id.mein_springs, map);
        }
        SpringAnimation anim = map.get(property);
        if (off(v.getContext())) {
            if (anim != null) anim.cancel();
            property.setValue(obj, target);
            return;
        }
        if (anim == null) {
            anim = new SpringAnimation(obj, property);
            anim.setSpring(new SpringForce());
            map.put(property, anim);
        }
        anim.getSpring().setDampingRatio(spec[0]).setStiffness(spec[1]).setFinalPosition(target);
        anim.start();
    }
}
