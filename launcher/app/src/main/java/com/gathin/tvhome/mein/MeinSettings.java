package com.gathin.tvhome.mein;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Die Einstellungen der neuen Oberfläche (Phase 2): Schema-Variante, Glas, Hochkant-Fotos, Dock. */
final class MeinSettings {
    static final String VARIANT_VIBRANT = "vibrant", VARIANT_TONAL = "tonal_spot", VARIANT_FIDELITY = "fidelity";
    static final String GLASS_SELECTIVE = "selective", GLASS_OFF = "off";
    static final String PORTRAIT_CROP = "crop", PORTRAIT_FIT = "fit";

    private static final String PREFS = "mein_settings";
    private final SharedPreferences prefs;

    MeinSettings(Context ctx) {
        prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** DESIGN.md: Standard „Satt“, weil Tonal Spot im Dunkeln schnell bräunlich wirkt. */
    String variant() {
        return prefs.getString("variant", VARIANT_VIBRANT);
    }

    void setVariant(String v) {
        prefs.edit().putString("variant", v).apply();
    }

    boolean glassOn() {
        return !GLASS_OFF.equals(prefs.getString("glass", GLASS_SELECTIVE));
    }

    void setGlassOn(boolean on) {
        prefs.edit().putString("glass", on ? GLASS_SELECTIVE : GLASS_OFF).apply();
    }

    /** Deckkraft der Glas-Tönung des Banners: 0,55 (Dezent, DESIGN.md), 0,40 (Mittel, Standard), 0,25 (Klar),
     *  0,10 (Fast klar), 0 (Milchglas: Blur, weißer Schleier 2 %, hellere Kante, Lichtreflex). */
    float bannerTint() {
        return prefs.getFloat("banner_tint", 0.40f);
    }

    void setBannerTint(float alpha) {
        prefs.edit().putFloat("banner_tint", alpha).apply();
    }

    /** Hochkant-Fotos: zuschneiden (Standard) oder ganz zeigen mit weichgezeichneten Seiten. */
    boolean portraitFit() {
        return PORTRAIT_FIT.equals(prefs.getString("portrait", PORTRAIT_CROP));
    }

    void setPortraitFit(boolean fit) {
        prefs.edit().putString("portrait", fit ? PORTRAIT_FIT : PORTRAIT_CROP).apply();
    }

    /** Das im Launcher geänderte Dock, oder null: dann gilt dock_apps aus config.xml. */
    List<String> dock() {
        String s = prefs.getString("dock", null);
        if (s == null) return null;
        List<String> out = new ArrayList<>();
        for (String p : s.split(",")) if (!p.trim().isEmpty()) out.add(p.trim());
        return out;
    }

    void setDock(List<String> pkgs) {
        prefs.edit().putString("dock", pkgs == null ? null : String.join(",", pkgs)).apply();
    }

    /** Ändert sich bei jeder Einstellung, damit der Startbildschirm in onResume neu anwendet. */
    long revision() {
        return prefs.getLong("revision", 0);
    }

    void bump() {
        prefs.edit().putLong("revision", System.currentTimeMillis()).apply();
    }
}
