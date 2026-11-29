package com.gathin.tvhome.mein;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import com.gathin.tvhome.LauncherSettingsActivity;
import com.gathin.tvhome.R;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Launcher-Einstellungen der neuen Oberfläche (AUFTRAG.md Phase 2). Jede Änderung gilt beim Zurückkehren. */
public class MeinSettingsActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MeinSettings settings;
    private TextView variantValue, glassValue, portraitValue, haValue, bannerValue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new MeinSettings(this);
        SettingsScreen screen = new SettingsScreen(this, "Launcher-Einstellungen");

        screen.row(R.drawable.mein_ic_wallpaper, "Wallpaper ändern", "per Handy",
                v -> startActivity(new Intent(this, WallpaperActivity.class)));
        portraitValue = screen.row(0, "Hochkant-Fotos", "", v -> {
            settings.setPortraitFit(!settings.portraitFit());
            settings.bump();
            updateValues();
        });
        screen.note("Gilt für das nächste Wallpaper: zuschneiden oder ganz zeigen mit weichgezeichneten Seiten.");
        screen.row(0, "Standard-Wallpaper wiederherstellen", null, v -> {
            worker.execute(() -> {
                new WallpaperStore(this).resetToDefault();
                runOnUiThread(() -> Toast.makeText(this, "Standard-Wallpaper gesetzt", Toast.LENGTH_SHORT).show());
            });
        });
        variantValue = screen.row(R.drawable.mein_ic_palette, "Farbschema", "", v -> {
            String next = MeinSettings.VARIANT_VIBRANT.equals(settings.variant()) ? MeinSettings.VARIANT_TONAL
                    : MeinSettings.VARIANT_TONAL.equals(settings.variant()) ? MeinSettings.VARIANT_FIDELITY
                    : MeinSettings.VARIANT_VIBRANT;
            settings.setVariant(next);
            settings.bump();
            updateValues();
        });
        glassValue = screen.row(0, "Glas", "", v -> {
            settings.setGlassOn(!settings.glassOn());
            settings.bump();
            updateValues();
        });
        bannerValue = screen.row(0, "Banner-Glas", "", v -> {
            float t = settings.bannerTint();
            settings.setBannerTint(t > 0.5f ? 0.40f : t > 0.3f ? 0.25f : t > 0.15f ? 0.10f : t > 0.05f ? 0f : 0.55f);
            settings.bump();
            updateValues();
        });
        haValue = screen.row(R.drawable.mein_ic_home, "Home Assistant", "",
                v -> startActivity(new Intent(this, HaSetupActivity.class)));
        screen.row(0, "Home Assistant entfernen", null, v -> {
            new HaConfig(this).clear();
            settings.bump();
            updateValues();
            Toast.makeText(this, "Home-Assistant-Einstellungen gelöscht", Toast.LENGTH_SHORT).show();
        });
        screen.row(R.drawable.mein_ic_apps, "Dock anpassen", null,
                v -> startActivity(new Intent(this, DockEditorActivity.class)));
        screen.row(R.drawable.ic_home_settings, "Weitere Einstellungen (Original)", null,
                v -> startActivity(new Intent(this, LauncherSettingsActivity.class)));
        updateValues();
        screen.focusFirst();
    }

    private void updateValues() {
        String v = settings.variant();
        variantValue.setText(MeinSettings.VARIANT_TONAL.equals(v) ? "Standard (Tonal Spot)"
                : MeinSettings.VARIANT_FIDELITY.equals(v) ? "Bildtreu (Fidelity)" : "Satt (Vibrant)");
        glassValue.setText(settings.glassOn() ? "Selektiv" : "Aus");
        float t = settings.bannerTint();
        bannerValue.setText(t > 0.5f ? "Dezent (55 %)" : t > 0.3f ? "Mittel (40 %)" : t > 0.15f ? "Klar (25 %)"
                : t > 0.05f ? "Fast klar (10 %)" : "Milchglas (2 % weiß)");
        portraitValue.setText(settings.portraitFit() ? "Ganz zeigen" : "Zuschneiden");
        haValue.setText(new HaConfig(this).configured() ? "eingerichtet" : "nicht eingerichtet");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (haValue != null) updateValues();
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
