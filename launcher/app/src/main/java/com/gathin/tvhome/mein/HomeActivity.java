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
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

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
    private Glass glass;
    private FrameLayout root;
    private TextView greeting, date;
    private PillView pillInputs, pillNetwork, pillSettings;
    private InputsMenu inputs;
    private int networkIcon;
    private AppRow appRow;
    private HomeBanner banner;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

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
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        Bitmap wallpaper = BitmapFactory.decodeResource(getResources(), R.drawable.mein_wallpaper, o);
        getWindow().setBackgroundDrawable(new BitmapDrawable(getResources(), wallpaper));

        root = new FrameLayout(this);
        root.setClipChildren(false);
        glass = new Glass(root, palette);
        inputs = new InputsMenu(this);

        LinearLayout home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        home.setClipChildren(false);
        home.setClipToPadding(false);
        home.setPadding(dp(48), dp(28), dp(48), dp(28));
        root.addView(home, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        home.addView(buildHeader(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        banner = new HomeBanner(this, palette, glass, this::openLast);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(180));
        blp.topMargin = dp(20);
        home.addView(banner, blp);
        // Freiraum: das Wallpaper bleibt sichtbar (DESIGN.md: bewusst nicht füllen).
        home.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        appRow = new AppRow(this);
        home.addView(appRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        loadApps();
        handleIntent(getIntent());
    }

    // ---- Kopfzeile ----------------------------------------------------------------------------------

    private View buildHeader() {
        FrameLayout header = new FrameLayout(this);
        header.setClipChildren(false);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        greeting = headerText(12, 600);
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setTextColor(0xFFFFFFFF);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 56);
        clock.setTypeface(Fonts.get(this, 300));
        clock.setLetterSpacing(-0.02f);
        clock.setIncludeFontPadding(false);
        Fonts.tabular(clock);
        shadow(clock);
        date = headerText(13, 500);
        left.addView(greeting);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(4);
        clp.bottomMargin = dp(4);
        left.addView(clock, clp);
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

    /** Schritt 5: das „Alle Apps“-Raster. */
    private void showAllApps() {
    }

    // ---- Menüs ----------------------------------------------------------------------------------------

    private void showInputs() {
        inputs.show(pillInputs, new MenuPopup(this, palette, glass));
    }

    private void showSettingsMenu() {
        MenuPopup menu = new MenuPopup(this, palette, glass);
        menu.add(getDrawable(R.drawable.ic_settings), getString(R.string.mein_tv_settings), null,
                () -> open(MeinBridge.systemSettings(this, Settings.ACTION_SETTINGS)));
        menu.add(getDrawable(R.drawable.ic_home_settings), getString(R.string.mein_launcher_settings), null,
                this::openLauncherSettings);
        menu.show(pillSettings, 240);
    }

    private void openLauncherSettings() {
        open(new Intent(this, LauncherSettingsActivity.class));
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
        if (intent == null || intent.getAction() == null) return;
        if (MeinBridge.ACTION_VIEW_INPUTS.equals(intent.getAction())) {
            root.post(this::showInputs);
        } else if (MeinBridge.ACTION_LAUNCHER_SETTINGS.equals(intent.getAction())) {
            openLauncherSettings();
        }
    }

    // ---- Lebenszyklus -------------------------------------------------------------------------------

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
        updateLast();
    }

    @Override
    protected void onPause() {
        MeinBridge.setHomeInFront(false);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
