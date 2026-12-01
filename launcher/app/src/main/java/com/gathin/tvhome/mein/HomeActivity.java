package com.gathin.tvhome.mein;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.gathin.tvhome.LauncherSettingsActivity;
import com.gathin.tvhome.MeinBridge;
import com.gathin.tvhome.R;

import java.util.Calendar;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.Date;
import java.util.Locale;

/** mein-launcher: der neue Startbildschirm nach DESIGN.md. */
public class HomeActivity extends Activity {
    static final String PREFS = "mein_home";
    static final String PREF_LAST_PKG = "last_pkg";
    private final Palette palette = new Palette();
    private WallpaperStore store;
    private MeinSettings settings;
    private long shownWallpaper = -1;
    private long seenSettings;
    private volatile boolean lightLoaded;
    private Bitmap wallpaperBitmap, glassBitmap;
    /** Überblendung zwischen zwei Paletten (slowEffects); palette ist der Zwischenstand, den alle lesen. */
    private final Palette fromPalette = new Palette(), toPalette = new Palette();
    private float colorProgress = 1f;
    private SpringAnimation colorSpring;
    private String shownScheme;
    private static final FloatPropertyCompat<HomeActivity> COLORS = new FloatPropertyCompat<HomeActivity>("colors") {
        @Override public float getValue(HomeActivity a) { return a.colorProgress; }
        @Override public void setValue(HomeActivity a, float value) { a.colorProgress = value; a.applyColors(); }
    };
    private Glass glass;
    /** Eigenes Glas für das Banner: dieselbe weichgezeichnete Kopie, aber einstellbare Tönung. */
    private Glass bannerGlass;
    private FrameLayout root;
    private TextView greeting, date, clock;
    private LinearLayout headerLeft;
    private PillView pillInputs, pillNetwork, pillSettings;
    private InputsMenu inputs;
    private int networkIcon;
    private AppRow appRow;
    private HomeBanner banner;
    private LinearLayout home;
    private FrameLayout gridPage;
    private AllAppsGrid grid;
    private PillView lastPill;
    /** 0 = Startbildschirm, 1 = „Alle Apps“-Raster; Zwischenwerte während der Feder. */
    private float page;
    private SpringAnimation pageSpring;

    private static final FloatPropertyCompat<HomeActivity> PAGE = new FloatPropertyCompat<HomeActivity>("page") {
        @Override public float getValue(HomeActivity a) { return a.page; }
        @Override public void setValue(HomeActivity a, float value) { a.page = value; a.applyPage(); }
    };

    private final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            loadApps();
        }
    };
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** Home Assistant getrennt, damit eine Szene nicht hinter dem Laden der Apps wartet. */
    private final ExecutorService haWorker = Executors.newSingleThreadExecutor();
    private String shownScenes;

    private final BroadcastReceiver timeTick = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateDayTexts();
        }
    };

    private final ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network network) { postNetwork(); }
        @Override public void onLost(Network network) { postNetwork(); }
        @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) { postNetwork(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new WallpaperStore(this);
        settings = new MeinSettings(this);

        root = new FrameLayout(this);
        root.setClipChildren(false);
        glass = new Glass(root, palette);
        bannerGlass = new Glass(root, palette).tintAlpha(settings.bannerTint());
        // Schneller Weg: ein schon verarbeitetes Wallpaper sofort zeigen; sonst erzeugt es der Hintergrund-Thread.
        if (store.current().isFile() && store.glass().isFile()) {
            palette.copyFrom(Palette.fromSeed(store.seed(), settings.variant()));
            shownScheme = schemeKey(store.version());
            glass.apply(palette, settings.glassOn());
            bannerGlass.apply(palette, settings.glassOn());
            showWallpaper(loadWallpaper(), store.version());
        }
        inputs = new InputsMenu(this);

        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        home.setClipChildren(false);
        home.setClipToPadding(false);
        home.setPadding(dp(48), dp(28), dp(48), dp(28));
        root.addView(home, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        home.addView(buildHeader(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        banner = new HomeBanner(this, palette, bannerGlass, new HomeBanner.Listener() {
            @Override public void onOpenLast() { openLast(); }
            @Override public void onScene(int index) { triggerScene(index); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(180));
        blp.topMargin = dp(20);
        home.addView(banner, blp);
        // Freiraum: das Wallpaper bleibt sichtbar (DESIGN.md: bewusst nicht füllen).
        home.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        appRow = new AppRow(this);
        home.addView(appRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        gridPage = new FrameLayout(this);
        gridPage.setClipChildren(false);
        // Sonst schneidet der Innenabstand die vergrößerte, fokussierte Kachel am Rand ab (Ring links/oben).
        gridPage.setClipToPadding(false);
        gridPage.setPadding(dp(48), dp(28), dp(48), 0);
        grid = new AllAppsGrid(this, palette, worker);
        gridPage.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        gridPage.setVisibility(View.INVISIBLE);
        root.addView(gridPage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> applyPage());
        setContentView(root);
        // Sobald das Banner sein Layout hat: Helligkeit dahinter messen (Schriftfarbe).
        banner.addOnLayoutChangeListener((v, l, t, r, bo, ol, ot, or, ob) -> {
            if (l != ol || t != ot || r != or || bo != ob) updateBannerContrast();
        });
        IntentFilter pkgs = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pkgs.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pkgs.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pkgs.addDataScheme("package");
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(packagesChanged, pkgs, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(packagesChanged, pkgs);
        }
        loadApps();
        handleIntent(getIntent());
    }

    // ---- Kopfzeile ----------------------------------------------------------------------------------

    private View buildHeader() {
        FrameLayout header = new FrameLayout(this);
        header.setClipChildren(false);

        LinearLayout left = new LinearLayout(this);
        headerLeft = left;
        left.setOrientation(LinearLayout.VERTICAL);
        greeting = headerText(12, 600);
        TextClock tc = new TextClock(this);
        clock = tc;
        tc.setFormat24Hour("HH:mm");
        tc.setFormat12Hour("h:mm");
        tc.setTextColor(0xFFFFFFFF);
        tc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 56);
        tc.setTypeface(Fonts.get(this, 300));
        tc.setLetterSpacing(-0.02f);
        tc.setIncludeFontPadding(false);
        Fonts.tabular(tc);
        shadow(tc);
        date = headerText(13, 500);
        left.addView(greeting);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(4);
        clp.bottomMargin = dp(4);
        left.addView(tc, clp);
        left.addView(date);
        header.addView(left);

        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pills.setClipChildren(false);
        pillInputs = pill(getString(R.string.mein_inputs), R.drawable.mein_ic_tv);
        pillInputs.setOnClickListener(v -> showInputs());
        pillNetwork = pill(getString(R.string.mein_lan), R.drawable.ic_ethernet);
        pillNetwork.setOnClickListener(v -> open(MeinBridge.systemSettings(this, Settings.ACTION_WIFI_SETTINGS)));
        pillSettings = pill("", R.drawable.mein_ic_tune);
        pillSettings.setContentDescription(getString(R.string.mein_settings));
        pillSettings.setPaddingRelative(dp(9), 0, 0, 0);
        pillSettings.setOnClickListener(v -> showSettingsMenu());
        for (PillView p : new PillView[]{pillInputs, pillNetwork, pillSettings}) {
            p.setOnFocusChangeListener((v, has) -> {
                if (has) lastPill = (PillView) v;
            });
        }
        // Enden der Pillenreihe fallen nicht durch.
        pillSettings.setOnKeyListener((v, k, e) -> e.getAction() == KeyEvent.ACTION_DOWN && k == KeyEvent.KEYCODE_DPAD_RIGHT);
        pills.addView(pillInputs, pillParams(ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        pills.addView(pillNetwork, pillParams(ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        pills.addView(pillSettings, pillParams(dp(32), 6));
        header.addView(pills, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.TOP));
        return header;
    }

    private TextView headerText(float sp, int weight) {
        TextView t = new TextView(this);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Fonts.get(this, weight));
        t.setIncludeFontPadding(false);
        shadow(t);
        return t;
    }

    /** Dezenter Schatten (0 1 dp 8 dp, Schwarz 35 %) für Lesbarkeit auf hellen Wallpapern, keine Fläche. */
    private void shadow(TextView t) {
        t.setShadowLayer(Ui.dpf(this, 8), 0, Ui.dpf(this, 1), 0x59000000);
    }

    private PillView pill(String text, int iconRes) {
        PillView p = new PillView(this).glass(glass).text(text, 12, 550).padding(text.isEmpty() ? 0 : 14);
        p.setPaddingRelative(text.isEmpty() ? 0 : dp(14), 0, text.isEmpty() ? 0 : dp(11), 0);
        p.icon(getDrawable(iconRes), 14, 6);
        return p;
    }

    private LinearLayout.LayoutParams pillParams(int width, int startMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, dp(32));
        lp.setMarginStart(dp(startMarginDp));
        return lp;
    }

    private void updateDayTexts() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        greeting.setText(hour >= 5 && hour < 11 ? R.string.mein_greeting_morning
                : hour >= 11 && hour < 18 ? R.string.mein_greeting_day : R.string.mein_greeting_evening);
        String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM");
        date.setText(DateFormat.format(pattern, new Date()));
    }

    private void postNetwork() {
        root.post(this::updateNetwork);
    }

    private void updateNetwork() {
        NetworkStatus s = NetworkStatus.read(this);
        if (!s.label.contentEquals(pillNetwork.getText())) pillNetwork.setText(s.label);
        if (s.icon != networkIcon) {
            networkIcon = s.icon;
            pillNetwork.icon(getDrawable(s.icon), 14, 6);
        }
    }

    // ---- App-Reihe ------------------------------------------------------------------------------------

    private void loadApps() {
        worker.execute(() -> {
            List<Apps.App> dock = Apps.dock(this);
            runOnUiThread(() -> showDock(dock));
            List<Apps.App> all = Apps.all(this, false);
            runOnUiThread(() -> {
                if (!isDestroyed()) grid.setApps(all);
            });
        });
    }

    private void showDock(List<Apps.App> dock) {
        if (isDestroyed()) return;
        boolean hadFocus = appRow.hasFocusedTile();
        appRow.clear();
        int contentWidth = getResources().getDisplayMetrics().widthPixels - 2 * dp(48);
        appRow.layoutFor(contentWidth, dock.size() + 1);
        for (int i = 0; i < dock.size(); i++) {
            Apps.App app = dock.get(i);
            TileView t = appRow.add(i);
            t.setContent(app.banner, app.icon, app.label, palette.fallbackContainer(i), palette.onFallbackContainer(i));
            t.setOnClickListener(v -> launch(app));
        }
        int n = dock.size();
        TileView all = appRow.add(n);
        all.setTintIcon(true);
        all.setContent(null, getDrawable(R.drawable.mein_ic_apps), getString(R.string.mein_all_apps),
                palette.fallbackContainer(n), palette.onFallbackContainer(n));
        all.setOnClickListener(v -> showAllApps());
        grid.configure(dock.size() + 1, appRow.tileWidth(), appRow.tileHeight(), this::launch, this::closeAllApps);
        if (hadFocus || getCurrentFocus() == null || getCurrentFocus() == pillInputs) appRow.focusRemembered();
    }

    private void launch(Apps.App app) {
        try {
            startActivity(new Intent(app.launch).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            MeinBridge.recordOpened(this, app.pkg);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(PREF_LAST_PKG, app.pkg).apply();
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.mein_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateLast() {
        String pkg = getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_LAST_PKG, null);
        CharSequence label = null;
        if (pkg != null) {
            try {
                label = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0));
            } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            }
        }
        banner.setLast(label, label == null ? 0 : MeinBridge.lastOpened(this, pkg));
    }

    private void openLast() {
        String pkg = getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_LAST_PKG, null);
        Apps.App app = pkg == null ? null : Apps.load(this, pkg);
        if (app != null) launch(app); else Toast.makeText(this, R.string.mein_not_available, Toast.LENGTH_SHORT).show();
    }

    // ---- Home Assistant (AUFTRAG.md Phase 3) ----------------------------------------------------------

    /**
     * In onResume: Szenen aus der Konfiguration, dann einmal die Zustände holen (Chips, zuletzt aktivierte Szene).
     * Kein Polling: solange der Startbildschirm nicht sichtbar ist, wird nichts geladen.
     */
    private void refreshHome() {
        HaConfig config = new HaConfig(this);
        List<HaConfig.Scene> scenes = config.configured() ? config.scenes() : new java.util.ArrayList<>();
        StringBuilder key = new StringBuilder(config.url());
        for (HaConfig.Scene sc : scenes) key.append('|').append(sc.name).append(sc.entity).append(sc.icon);
        if (!key.toString().equals(shownScenes)) {
            shownScenes = key.toString();
            banner.setScenes(scenes);
            if (config.activeScene() >= 0) banner.select(config.activeScene(), false);
            else banner.clearSelection("", false);
            banner.setChips(new java.util.ArrayList<>());
        }
        if (!config.configured()) return;
        List<HaConfig.Chip> chips = config.chips();
        List<HaConfig.Chip> statusConfig = config.status();
        banner.setStatusEnabled(config.configured() && !statusConfig.isEmpty());
        String url = config.url();
        haWorker.execute(() -> {
            String token = config.token();
            List<String> texts = new java.util.ArrayList<>();
            List<HaClient.Status> status = new java.util.ArrayList<>();
            boolean reachable = true;
            int latest = -1, lights = -1;
            long latestTime = 0;
            try {
                if (token == null) throw new HaClient.HaException("Token fehlt");
                java.util.Map<String, org.json.JSONObject> states = new HaClient(url, token).states();
                for (HaConfig.Chip c : chips) {
                    String t = HaClient.chipText(c, states);
                    if (t != null) texts.add(t);
                }
                latest = HaClient.latestScene(scenes, states);
                if (latest >= 0) latestTime = HaClient.sceneTime(scenes.get(latest).entity, states);
                lights = HaClient.lightsOn(states);
                for (HaConfig.Chip c : statusConfig) {
                    HaClient.Status st = HaClient.status(c, states);
                    if (st != null) status.add(st);
                }
            } catch (HaClient.HaException e) {
                texts.clear();
                texts.add("Home Assistant nicht erreichbar");
                reachable = false;
            }
            // Nach dem Licht-Umschalter gilt eine Szene erst wieder, wenn sie danach ausgelöst wurde.
            int active = latest >= 0 && latestTime > config.lightsToggledAt() ? latest : -1;
            boolean toggledLast = latest >= 0 && active < 0;
            int lightCount = lights;
            List<HaClient.Status> statusShown = reachable ? status : null;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                banner.setChips(texts);
                banner.setStatus(statusShown);
                if (lightCount >= 0) banner.setLightsOn(lightCount);
                if (active >= 0) {
                    config.setActiveScene(active);
                    banner.select(active, true);
                } else if (toggledLast) {
                    banner.clearSelection(lightCount > 0 ? "Alle Lichter an" : "Alle Lichter aus", true);
                }
            });
        });
    }

    /** Szene auslösen: sofort anzeigen (Morph), bei Fehler zurück und Hinweis. */
    private void triggerScene(int index) {
        HaConfig config = new HaConfig(this);
        List<HaConfig.Scene> scenes = config.scenes();
        if (!config.configured() || index >= scenes.size()) return;
        if (scenes.get(index).isToggle()) {
            HaConfig.Scene toggle = scenes.get(index);
            // „An“ mit hinterlegter Szene: diese Szene auslösen (z. B. Gemütlich), damit sie auch markiert ist.
            if (banner.lightsOn() == 0 && !toggle.onScene.isEmpty()) {
                for (int i = 0; i < scenes.size(); i++) {
                    if (scenes.get(i).entity.equals(toggle.onScene)) {
                        banner.setLightsOn(1);
                        triggerScene(i);
                        banner.postDelayed(this::refreshHome, 1200);
                        return;
                    }
                }
            }
            toggleLights(config);
            return;
        }
        int before = banner.selected();
        banner.select(index, true);
        String entity = scenes.get(index).entity, url = config.url();
        haWorker.execute(() -> {
            String error = null;
            try {
                String token = config.token();
                if (token == null) throw new HaClient.HaException("Token fehlt, bitte neu einrichten.");
                new HaClient(url, token).turnOnScene(entity);
                config.setActiveScene(index);
            } catch (HaClient.HaException e) {
                error = e.getMessage();
            }
            String message = error;
            if (message != null) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    banner.select(before, true);
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    /** Licht-Umschalter: brennt etwas, alles aus; sonst alles an. Danach Zustände neu holen (Chip, Beschriftung). */
    private void toggleLights(HaConfig config) {
        boolean on = banner.lightsOn() == 0;
        String url = config.url();
        config.setLightsToggled(System.currentTimeMillis());
        banner.clearSelection(on ? "Alle Lichter an" : "Alle Lichter aus", true);
        banner.setLightsOn(on ? 1 : 0);   // sofort umbeschriften; refreshHome setzt die echte Zahl
        haWorker.execute(() -> {
            String error = null;
            try {
                String token = config.token();
                if (token == null) throw new HaClient.HaException("Token fehlt, bitte neu einrichten.");
                new HaClient(url, token).setAllLights(on);
            } catch (HaClient.HaException e) {
                error = e.getMessage();
            }
            String message = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                // HA meldet die neuen Zustände nicht sofort: kurz warten, dann einmal neu laden.
                banner.postDelayed(this::refreshHome, 1200);
            });
        });
    }

    // ---- Wallpaper ------------------------------------------------------------------------------------

    /** Bild + Glas-Kopie aus dem Speicher (Paar, damit beide zur selben Version gehören). */
    private Bitmap[] loadWallpaper() {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        Bitmap wp = BitmapFactory.decodeFile(store.current().getPath(), o);
        Bitmap gl = BitmapFactory.decodeFile(store.glass().getPath(), o);
        Bitmap light = store.glassLight().isFile() ? BitmapFactory.decodeFile(store.glassLight().getPath(), o) : null;
        return wp != null && gl != null ? new Bitmap[]{wp, gl, light} : null;
    }

    private void showWallpaper(Bitmap[] pair, long version) {
        if (pair == null) return;
        wallpaperBitmap = pair[0];
        glassBitmap = pair[1];
        getWindow().setBackgroundDrawable(new BitmapDrawable(getResources(), wallpaperBitmap));
        glass.setBlurred(glassBitmap, getResources().getDisplayMetrics().widthPixels);
        bannerGlass.setBlurred(glassBitmap, getResources().getDisplayMetrics().widthPixels);
        bannerGlass.setBlurredLight(pair[2], getResources().getDisplayMetrics().widthPixels);
        lightLoaded = pair[2] != null;
        shownWallpaper = version;
        invalidateGlass();
        if (banner != null) banner.post(this::updateBannerContrast);
    }

    /**
     * Wie hell ist der Hintergrund hinter dem Banner (weichgezeichnete 1/8-Kopie, mit der Tönung der Glas-Stufe
     * verrechnet)? Hell: dunkle Schrift im Banner. Nur bei Wallpaper- oder Stufenwechsel, nicht pro Frame.
     */
    private void updateBannerContrast() {
        if (glassBitmap == null || banner == null || banner.getWidth() == 0) return;
        int[] loc = new int[2];
        banner.getLocationOnScreen(loc);
        float k = glassBitmap.getWidth() / (float) getResources().getDisplayMetrics().widthPixels;
        int x0 = clamp((int) (loc[0] * k), glassBitmap.getWidth() - 1);
        int y0 = clamp((int) (loc[1] * k), glassBitmap.getHeight() - 1);
        int x1 = clamp((int) ((loc[0] + banner.getWidth()) * k), glassBitmap.getWidth());
        int y1 = clamp((int) ((loc[1] + banner.getHeight()) * k), glassBitmap.getHeight());
        if (x1 <= x0 || y1 <= y0) return;
        double sum = 0;
        int n = 0;
        for (int y = y0; y < y1; y += 2) {
            for (int x = x0; x < x1; x += 2) {
                sum += android.graphics.Color.luminance(glassBitmap.getPixel(x, y));
                n++;
            }
        }
        double l = n == 0 ? 0 : sum / n;
        float a = settings.glassOn() ? settings.bannerTint() : 1f;
        double surfaceL = android.graphics.Color.luminance(palette.surface);
        // Milchglas: 2 % Weiß statt dunkler Tönung.
        double eff = a <= 0.001f ? l * 0.98 + 0.02 : l * (1 - a) + surfaceL * a;
        // Ab ≈ 0,35 relativer Helligkeit hat dunkle Schrift den besseren Kontrast als helle.
        banner.setDarkText(eff > 0.35);
        updateHeaderContrast();
    }

    /** Mittlere relative Helligkeit der weichgezeichneten Kopie hinter v (0..1), oder -1 ohne Daten. */
    private double luminanceBehind(View v) {
        if (glassBitmap == null || v == null || v.getWidth() == 0) return -1;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        float k = glassBitmap.getWidth() / (float) getResources().getDisplayMetrics().widthPixels;
        int x0 = clamp((int) (loc[0] * k), glassBitmap.getWidth() - 1);
        int y0 = clamp((int) (loc[1] * k), glassBitmap.getHeight() - 1);
        int x1 = clamp((int) ((loc[0] + v.getWidth()) * k), glassBitmap.getWidth());
        int y1 = clamp((int) ((loc[1] + v.getHeight()) * k), glassBitmap.getHeight());
        if (x1 <= x0 || y1 <= y0) return -1;
        double sum = 0;
        int n = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                sum += android.graphics.Color.luminance(glassBitmap.getPixel(x, y));
                n++;
            }
        }
        return n == 0 ? -1 : sum / n;
    }

    /**
     * Begrüßung, Uhr und Datum liegen ohne Glas direkt auf dem Wallpaper: ist es dahinter hell, dunkel schreiben
     * (surface, im Farbton des Schemas) mit leichtem hellem Schein statt des dunklen Schattens.
     */
    private void updateHeaderContrast() {
        double l = luminanceBehind(headerLeft);
        if (l < 0) return;
        boolean dark = l > 0.35;
        int color = dark ? palette.surface : 0xFFFFFFFF;
        for (TextView t : new TextView[]{greeting, clock, date}) {
            t.setTextColor(color);
            if (dark) {
                t.setShadowLayer(Ui.dpf(this, 4), 0, Ui.dpf(this, 1), 0x40FFFFFF);
            } else {
                shadow(t);
            }
        }
    }

    private static int clamp(int v, int max) {
        return Math.max(0, Math.min(v, max));
    }

    private void invalidateGlass() {
        if (banner == null) return;
        banner.invalidate();
        pillInputs.invalidate();
        pillNetwork.invalidate();
        pillSettings.invalidate();
    }

    private String schemeKey(long version) {
        return version + "/" + settings.variant() + "/" + settings.glassOn() + "/" + settings.bannerTint();
    }

    /**
     * Im Hintergrund: Standard erzeugen, falls nötig, Inbox übernehmen; bei neuer Version das Bild neu laden, bei
     * neuer Version oder geänderter Variante/Glas-Einstellung die Farben überblenden.
     */
    private void refreshWallpaper() {
        boolean fit = settings.portraitFit();
        String variant = settings.variant();
        worker.execute(() -> {
            store.ensure();
            store.importInbox(fit);
            long v = store.version();
            Bitmap[] pair = v != shownWallpaper ? loadWallpaper() : null;
            // Leichte Glas-Kopie (Milchglas) für ein schon gezeigtes Wallpaper erst jetzt erzeugt: nachladen.
            if (pair == null && !lightLoaded && store.glassLight().isFile()) {
                Bitmap light = BitmapFactory.decodeFile(store.glassLight().getPath());
                if (light != null) runOnUiThread(() -> {
                    bannerGlass.setBlurredLight(light, getResources().getDisplayMetrics().widthPixels);
                    lightLoaded = true;
                    invalidateGlass();
                });
            }
            Palette next = Palette.fromSeed(store.seed(), variant);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (pair != null) showWallpaper(pair, v);
                String key = schemeKey(v);
                if (!key.equals(shownScheme)) {
                    boolean first = shownScheme == null;
                    shownScheme = key;
                    animateColors(next, !first);
                }
            });
        });
    }

    private void animateColors(Palette next, boolean animate) {
        fromPalette.copyFrom(palette);
        toPalette.copyFrom(next);
        if (colorSpring == null) {
            colorSpring = new SpringAnimation(this, COLORS);
            colorSpring.setMinimumVisibleChange(1f / 256f);   // eine Farbstufe
            colorSpring.setSpring(new SpringForce(1f).setDampingRatio(Springs.SLOW_EFFECTS[0])
                    .setStiffness(Springs.SLOW_EFFECTS[1]));
            colorSpring.addEndListener((a, canceled, value, velocity) -> grid.recolor());
        }
        colorSpring.cancel();
        if (!animate || Springs.off(this)) {
            COLORS.setValue(this, 1f);
            grid.recolor();
            return;
        }
        colorProgress = 0f;
        colorSpring.setStartValue(0f);
        colorSpring.getSpring().setFinalPosition(1f);
        colorSpring.start();
    }

    /** Zwischenstand der Farben an alle Flächen geben (nur während der Überblendung, ≈ eine halbe Sekunde). */
    private void applyColors() {
        palette.lerp(fromPalette, toPalette, colorProgress);
        glass.apply(palette, settings.glassOn());
        bannerGlass.tintAlpha(settings.bannerTint()).apply(palette, settings.glassOn());
        banner.recolor();
        appRow.recolor(palette);
        invalidateGlass();
        updateBannerContrast();
    }

    // ---- Navigation (DESIGN.md Abschnitt 7) ---------------------------------------------------------

    private enum Level { PILLS, BANNER, ROW, GRID, OTHER }

    private Level levelOf(View focused) {
        for (View v = focused; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
            if (v == gridPage) return Level.GRID;
            if (v == banner) return Level.BANNER;
            if (v == appRow) return Level.ROW;
            if (v == pillInputs || v == pillNetwork || v == pillSettings) return Level.PILLS;
        }
        return Level.OTHER;
    }

    /** Hoch/Runter springt genau eine Ebene, auf das dort zuletzt fokussierte Element. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN
                && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN)) {
            Level level = levelOf(getCurrentFocus());
            boolean up = key == KeyEvent.KEYCODE_DPAD_UP;
            switch (level) {
                case PILLS:
                    if (!up && !(banner.focusable() && banner.focusRemembered())) appRow.focusRemembered();
                    return true;
                case BANNER:
                    if (up) focusPills(); else appRow.focusRemembered();
                    return true;
                case ROW:
                    if (up) {
                        if (!(banner.focusable() && banner.focusRemembered())) focusPills();
                    } else {
                        showAllApps();
                    }
                    return true;
                case GRID:
                    break;   // das Raster regelt Hoch aus der ersten Reihe und sein Ende selbst
                default:
                    if (getCurrentFocus() == null) {
                        appRow.focusRemembered();
                        return true;
                    }
            }
        }
        if (event.getAction() == KeyEvent.ACTION_UP && key == KeyEvent.KEYCODE_BACK && page > 0.5f) {
            closeAllApps();
            return true;
        }
        // Ein Launcher bleibt bei Zurück auf seiner Startseite (sonst käme der Google-TV-Launcher darunter hervor).
        if (key == KeyEvent.KEYCODE_BACK) return true;
        return super.dispatchKeyEvent(event);
    }

    private void focusPills() {
        PillView p = lastPill != null && lastPill.getVisibility() == View.VISIBLE ? lastPill
                : pillInputs.getVisibility() == View.VISIBLE ? pillInputs : pillNetwork;
        p.requestFocus();
    }

    /** Runter aus der App-Reihe (oder „Alle Apps“): das Raster fährt von unten herein. */
    private void showAllApps() {
        gridPage.setVisibility(View.VISIBLE);
        animatePage(1f);
        grid.focusRemembered();
    }

    private void closeAllApps() {
        animatePage(0f);
        appRow.focusRemembered();
    }

    private void animatePage(float target) {
        if (pageSpring == null) {
            pageSpring = new SpringAnimation(this, PAGE);
            // page läuft von 0 bis 1: ohne feinere Schwelle hält die Feder sie sofort für „angekommen“ (der Wechsel
            // sprang in ≈ 50 ms). Ein Pixel der Bildschirmhöhe ist genau genug.
            pageSpring.setMinimumVisibleChange(1f / Math.max(1, getResources().getDisplayMetrics().heightPixels));
            pageSpring.setSpring(new SpringForce().setDampingRatio(Springs.DEFAULT_SPATIAL[0])
                    .setStiffness(Springs.DEFAULT_SPATIAL[1]));
            pageSpring.addEndListener((anim, canceled, value, velocity) -> {
                if (!canceled && value < 0.01f) gridPage.setVisibility(View.INVISIBLE);
            });
        }
        if (Springs.off(this)) {
            pageSpring.cancel();
            PAGE.setValue(this, target);
            if (target == 0f) gridPage.setVisibility(View.INVISIBLE);
            return;
        }
        pageSpring.getSpring().setFinalPosition(target);
        pageSpring.start();
    }

    /** Nur Translation, kein neues Layout: der Startbildschirm fährt nach oben, das Raster folgt. */
    private void applyPage() {
        float h = root.getHeight();
        home.setTranslationY(-page * h);
        // Das Glas hängt am Wallpaper, nicht an der Fläche: beim Verschieben neu zeichnen.
        banner.invalidate();
        pillInputs.invalidate();
        pillNetwork.invalidate();
        pillSettings.invalidate();
        gridPage.setTranslationY((1f - page) * h);
    }

    // ---- Menüs ----------------------------------------------------------------------------------------

    private void showInputs() {
        inputs.show(pillInputs, new MenuPopup(this, palette, glass));
    }

    private void showSettingsMenu() {
        MenuPopup menu = new MenuPopup(this, palette, glass);
        menu.add(getDrawable(R.drawable.ic_settings), getString(R.string.mein_tv_settings), null,
                () -> open(MeinBridge.systemSettings(this, Settings.ACTION_SETTINGS)));
        if (new HaConfig(this).configured()) {
            menu.add(getDrawable(R.drawable.ic_wifi), "Gäste-WLAN", null, () -> open(new Intent(this,
                    GuestWifiActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)));
        }
        menu.add(getDrawable(R.drawable.ic_home_settings), getString(R.string.mein_launcher_settings), null,
                this::openLauncherSettings);
        menu.show(pillSettings, 240);
    }

    private void openLauncherSettings() {
        // Immer frisch im eigenen Task öffnen (nicht dort weitermachen, wo man zuletzt war).
        open(new Intent(this, MeinSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private void open(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.mein_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    /** Die Tasten-Dienste und Skripte des Originals schicken diese Actions an .MainActivity (jetzt der Alias). */
    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (intent.hasCategory(Intent.CATEGORY_HOME) && page > 0f) {
            // Home-Taste im Raster: zurück zum Startbildschirm, Fokus auf die erste Dock-App.
            animatePage(0f);
            grid.resetMemory();
            appRow.resetMemory();
            appRow.focusRemembered();
        }
        if (intent.getAction() == null) return;
        if (MeinBridge.ACTION_VIEW_INPUTS.equals(intent.getAction())) {
            root.post(this::showInputs);
        } else if (MeinBridge.ACTION_LAUNCHER_SETTINGS.equals(intent.getAction())) {
            openLauncherSettings();
        }
    }

    // ---- Lebenszyklus -------------------------------------------------------------------------------

    private boolean focusRowOnReturn;

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter tick = new IntentFilter(Intent.ACTION_TIME_TICK);
        tick.addAction(Intent.ACTION_TIME_CHANGED);
        tick.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(timeTick, tick, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(timeTick, tick);
        }
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null) cm.registerDefaultNetworkCallback(networkCallback);
        updateDayTexts();
        updateNetwork();
        pillInputs.setVisibility(inputs.hasInputs() ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStop() {
        // Über eine Pille verlassen (Einstellungen, Eingänge): bei der Rückkehr gehört der Fokus in die App-Reihe.
        View f = getCurrentFocus();
        focusRowOnReturn = f == pillInputs || f == pillNetwork || f == pillSettings;
        unregisterReceiver(timeTick);
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null) {
            try {
                cm.unregisterNetworkCallback(networkCallback);
            } catch (IllegalArgumentException ignored) {
            }
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        MeinBridge.setHomeInFront(true);
        if (focusRowOnReturn) {
            focusRowOnReturn = false;
            if (page < 0.5f) appRow.focusRemembered();
        }
        updateLast();
        refreshWallpaper();
        refreshHome();
        // Dock im Launcher geändert: neu laden (Fokus auf die erste Dock-App).
        if (settings.revision() != seenSettings) {
            if (seenSettings != 0) {
                appRow.resetMemory();
                loadApps();
            }
            seenSettings = settings.revision();
        }
    }

    @Override
    protected void onPause() {
        MeinBridge.setHomeInFront(false);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        haWorker.shutdownNow();
        unregisterReceiver(packagesChanged);
        super.onDestroy();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
