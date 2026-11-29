package com.gathin.tvhome.mein;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import com.gathin.tvhome.R;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Startbare Apps: das Dock aus config.xml (dock_apps) und alle Apps für das Raster. Läuft im Hintergrund. */
final class Apps {
    static final class App {
        final String pkg;
        final CharSequence label;
        final Intent launch;
        final Drawable banner;
        final Drawable icon;

        App(String pkg, CharSequence label, Intent launch, Drawable banner, Drawable icon) {
            this.pkg = pkg;
            this.label = label;
            this.launch = launch;
            this.banner = banner;
            this.icon = icon;
        }
    }

    private Apps() {
    }

    /**
     * Die installierten Dock-Apps: das im Launcher geänderte Dock (MeinSettings), sonst dock_apps aus config.xml.
     * Fehlende werden übersprungen.
     */
    static List<App> dock(Context ctx) {
        List<App> out = new ArrayList<>();
        List<String> saved = new MeinSettings(ctx).dock();
        List<String> pkgs = saved != null ? saved : Arrays.asList(ctx.getResources().getStringArray(R.array.dock_apps));
        for (String pkg : pkgs) {
            App a = load(ctx, pkg);
            if (a != null) out.add(a);
        }
        return out;
    }

    /** Alle startbaren Apps (Leanback zuerst), ohne diesen Launcher und ohne hidden_apps, nach Name sortiert. */
    static List<App> all(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Set<String> hidden = new HashSet<>(Arrays.asList(ctx.getResources().getStringArray(R.array.hidden_apps)));
        hidden.add(ctx.getPackageName());
        Map<String, Boolean> pkgs = new LinkedHashMap<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (!hidden.contains(pkg)) pkgs.put(pkg, Boolean.TRUE);
            }
        }
        List<App> out = new ArrayList<>();
        for (String pkg : pkgs.keySet()) {
            App a = load(ctx, pkg);
            if (a != null) out.add(a);
        }
        Collator collator = Collator.getInstance();
        Collections.sort(out, (x, y) -> collator.compare(String.valueOf(x.label), String.valueOf(y.label)));
        return out;
    }

    static App load(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (launch == null) launch = pm.getLaunchIntentForPackage(pkg);
        if (launch == null) return null;
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            if (!ai.enabled) return null;
            Drawable banner = null;
            try {
                banner = pm.getActivityBanner(launch);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            if (banner == null) banner = pm.getApplicationBanner(ai);
            return new App(pkg, pm.getApplicationLabel(ai), launch, banner, pm.getApplicationIcon(ai));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
