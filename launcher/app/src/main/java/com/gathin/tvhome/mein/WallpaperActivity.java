package com.gathin.tvhome.mein;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * „Wallpaper ändern“ (AUFTRAG.md Phase 2): zeigt QR-Code und 6-stellige PIN. Der Upload-Server läuft nur, solange
 * dieser Bildschirm sichtbar ist (onStart bis onStop), und hält nach dem Upload sofort an.
 */
public class WallpaperActivity extends Activity implements UploadServer.Listener {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private UploadServer server;
    private SettingsScreen screen;
    private ImageView qr;
    private TextView pinView, urlView, status;
    private boolean done;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screen = new SettingsScreen(this, "Wallpaper ändern");
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        int pad = Ui.dp(this, 12);
        content.setPadding(pad, pad, pad, pad);

        qr = new ImageView(this);
        GradientDrawable white = new GradientDrawable();
        white.setColor(Color.WHITE);
        white.setCornerRadius(Ui.dpf(this, 16));
        qr.setBackground(white);
        int qp = Ui.dp(this, 10);
        qr.setPadding(qp, qp, qp, qp);
        content.addView(qr, new LinearLayout.LayoutParams(Ui.dp(this, 190), Ui.dp(this, 190)));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label("1. QR-Code mit dem Handy scannen\n2. Foto auswählen\n3. Diese PIN eingeben:", 13, 500,
                screen.palette.onSurfaceVariant));
        pinView = label("", 40, 700, Color.WHITE);
        Fonts.tabular(pinView);
        pinView.setLetterSpacing(0.15f);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 8);
        text.addView(pinView, plp);
        urlView = label("", 12, 500, screen.palette.onSurfaceVariant);
        text.addView(urlView);
        status = label("", 13, 600, screen.palette.primary);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 14);
        text.addView(status, slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 24));
        tlp.gravity = Gravity.CENTER_VERTICAL;
        content.addView(text, tlp);
        screen.rows.addView(content);
        screen.note("Das Handy muss im selben Netzwerk sein. Die Seite funktioniert nur, solange dieser Bildschirm "
                + "offen ist. Höchstens 30 MB, JPG, PNG oder HEIC.");
    }

    private TextView label(String s, float sp, int weight, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Fonts.get(this, weight));
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (done) return;
        InetAddress address = lanAddress();
        if (address == null) {
            status.setText("Kein Netzwerk: der Fernseher braucht LAN oder WLAN.");
            return;
        }
        File target = new File(getCacheDir(), "upload.bin");
        boolean fit = new MeinSettings(this).portraitFit();
        server = new UploadServer(target, page(fit), this);
        try {
            int port = server.start(address);
            String url = "http://" + address.getHostAddress() + ":" + port + "/";
            urlView.setText(url);
            pinView.setText(server.pin());
            qr.setImageBitmap(qrCode(url, Ui.dp(this, 170)));
            status.setText("Wartet auf ein Foto …");
        } catch (IOException e) {
            status.setText("Upload-Server ließ sich nicht starten.");
            server = null;
        }
    }

    @Override
    protected void onStop() {
        if (server != null) server.stop();
        server = null;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    @Override
    public void onUploaded(File file, boolean fit) {
        runOnUiThread(() -> status.setText("Bild empfangen, wird verarbeitet …"));
        worker.execute(() -> {
            String result;
            try {
                new WallpaperStore(this).setFromFile(file, fit);
                result = null;
            } catch (IOException | RuntimeException e) {
                result = "Das Bild ließ sich nicht lesen. Bitte ein anderes Foto versuchen.";
            } finally {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            String error = result;
            runOnUiThread(() -> {
                if (error != null) {
                    status.setText(error);
                    return;
                }
                done = true;
                status.setText("Fertig! Neues Wallpaper gesetzt.");
                status.postDelayed(this::finish, 1500);
            });
        });
    }

    @Override
    public void onLocked() {
        runOnUiThread(() -> status.setText("Zu viele falsche PINs. Bitte diesen Bildschirm neu öffnen."));
    }

    /** Die IPv4-Adresse des TVs im aktiven Netz (LAN oder WLAN). */
    private InetAddress lanAddress() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network net = cm != null ? cm.getActiveNetwork() : null;
        LinkProperties lp = net != null ? cm.getLinkProperties(net) : null;
        if (lp == null) return null;
        for (LinkAddress la : lp.getLinkAddresses()) {
            InetAddress a = la.getAddress();
            if (a instanceof Inet4Address && !a.isLoopbackAddress() && UploadServer.isLocal(a)) return a;
        }
        return null;
    }

    private String page(boolean fit) {
        try (InputStream in = getAssets().open("mein/upload.html")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return b.toString(StandardCharsets.UTF_8.name()).replace("__FIT__", fit ? "1" : "0");
        } catch (IOException e) {
            return "<h1>Upload-Seite fehlt</h1>";
        }
    }

    private static Bitmap qrCode(String text, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 0);
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints);
            int[] px = new int[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) px[y * size + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
            }
            return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888);
        } catch (WriterException e) {
            return null;
        }
    }
}
