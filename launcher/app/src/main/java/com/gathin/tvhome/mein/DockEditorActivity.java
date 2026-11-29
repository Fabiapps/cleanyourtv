package com.gathin.tvhome.mein;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dock anpassen: alle Apps, die Dock-Apps zuerst mit ihrem Platz. OK nimmt eine App ins Dock oder heraus,
 * Links/Rechts verschiebt eine Dock-App nach vorne oder hinten. Gespeichert wird sofort (MeinSettings), der
 * Startbildschirm lädt das Dock beim Zurückkehren neu. Danach folgt im Dock immer „Alle Apps“.
 */
public class DockEditorActivity extends Activity {
    static final int MAX_DOCK = 8;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MeinSettings settings;
    private SettingsScreen screen;
    private List<Apps.App> all = new ArrayList<>();
    private final List<String> dock = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new MeinSettings(this);
        screen = new SettingsScreen(this, "Dock anpassen");
        screen.note("Lädt die Apps …");
        worker.execute(() -> {
            List<Apps.App> apps = Apps.all(this);
            List<String> current = new ArrayList<>();
            for (Apps.App a : Apps.dock(this)) current.add(a.pkg);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                all = apps;
                dock.clear();
                dock.addAll(current);
                rebuild(null);
            });
        });
    }

    /** Liste neu aufbauen; focusPkg behält den Fokus auf dieser App. */
    private void rebuild(String focusPkg) {
        screen.rows.removeAllViews();
        screen.note("OK: ins Dock oder heraus · Links/Rechts: Reihenfolge ändern · danach folgt immer „Alle Apps“");
        View focus = null;
        List<Apps.App> ordered = new ArrayList<>();
        for (String pkg : dock) {
            for (Apps.App a : all) if (a.pkg.equals(pkg)) ordered.add(a);
        }
        for (Apps.App a : all) if (!dock.contains(a.pkg)) ordered.add(a);
        for (Apps.App a : ordered) {
            int pos = dock.indexOf(a.pkg);
            TextView value = screen.row(0, String.valueOf(a.label), pos >= 0 ? "Platz " + (pos + 1) : "–",
                    v -> toggle(a.pkg));
            PillView pill = (PillView) ((FrameLayout) value.getParent()).getChildAt(0);
            pill.appIcon(a.icon, 22, 12);
            pill.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) return move(a.pkg, -1);
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return move(a.pkg, +1);
                return false;
            });
            if (a.pkg.equals(focusPkg)) focus = pill;
        }
        screen.row(0, "Auf Standard zurücksetzen", "config.xml", v -> {
            settings.setDock(null);
            settings.bump();
            dock.clear();
            for (Apps.App a : Apps.dock(this)) dock.add(a.pkg);
            rebuild(null);
        });
        if (focus != null) focus.requestFocus(); else screen.focusFirst();
    }

    private void toggle(String pkg) {
        if (dock.contains(pkg)) {
            dock.remove(pkg);
        } else if (dock.size() < MAX_DOCK) {
            dock.add(pkg);
        } else {
            android.widget.Toast.makeText(this, "Höchstens " + MAX_DOCK + " Apps im Dock", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        save();
        rebuild(pkg);
    }

    /** Eine Dock-App um einen Platz verschieben; true = Taste verbraucht (auch am Rand, damit nichts durchfällt). */
    private boolean move(String pkg, int delta) {
        int i = dock.indexOf(pkg);
        if (i < 0) return true;
        int j = i + delta;
        if (j < 0 || j >= dock.size()) return true;
        dock.remove(i);
        dock.add(j, pkg);
        save();
        rebuild(pkg);
        return true;
    }

    private void save() {
        settings.setDock(new ArrayList<>(dock));
        settings.bump();
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
