package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;

import java.util.List;

/**
 * mein-launcher: öffentliche Brücke zu den paketinternen Helfern des Originals, damit die neue Oberfläche in
 * {@code com.gathin.tvhome.mein} sie nutzen kann, ohne dass Dateien des Originals geändert werden müssen.
 */
public final class MeinBridge {
    public static final String ACTION_LAUNCHER_SETTINGS = MainActivity.ACTION_LAUNCHER_SETTINGS;
    public static final String ACTION_APP_LIBRARY = MainActivity.ACTION_APP_LIBRARY;
    public static final String ACTION_VIEW_INPUTS = MainActivity.ACTION_VIEW_INPUTS;

    private MeinBridge() {
    }

    /** HomeKeyService liest dieses Feld, um zu wissen, ob Home vorne ist. */
    public static void setHomeInFront(boolean inFront) {
        MainActivity.inFront = inFront;
    }

    public static void recordOpened(Context ctx, String pkg) {
        LastOpened.record(ctx, pkg);
    }

    public static long lastOpened(Context ctx, String pkg) {
        return LastOpened.get(ctx, pkg);
    }

    public static String describeOpened(Context ctx, long when) {
        return LastOpened.describe(ctx, when);
    }

    /** Die Einstellungen des TVs (Standard-Action, sonst die Herstellerseite), wie im Original. */
    public static Intent systemSettings(Context ctx, String action) {
        return SystemSettings.intent(ctx, action);
    }

    public static Integer mappedSource(List<String> mappings, String inputId) {
        return InputSources.mapped(mappings, inputId);
    }

    /** Der in den TV-Einstellungen vergebene Eingangsname, aufgeräumt wie im Original (null, wenn keiner). */
    public static String tidyInputName(CharSequence raw) {
        return InputNames.tidy(raw);
    }

    public static boolean inputActionIsComponent(String inputAction) {
        return InputSources.isComponent(inputAction);
    }
}
