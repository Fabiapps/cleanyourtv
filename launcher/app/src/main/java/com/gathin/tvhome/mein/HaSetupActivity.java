package com.gathin.tvhome.mein;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * „Home Assistant einrichten“: wie „Wallpaper ändern“ ein QR-Code mit PIN; am Handy werden Adresse, Token, Szenen
 * und Status-Chips eingegeben (ein 180 Zeichen langer Token ist mit der Fernbedienung unzumutbar). Der Server läuft
 * nur, solange dieser Bildschirm sichtbar ist, und hält nach dem erfolgreichen Speichern an. Gespeichert wird erst,
 * wenn Home Assistant mit Adresse und Token antwortet.
 */
public class HaSetupActivity extends Activity implements UploadServer.Listener, UploadServer.Api {
    private UploadServer server;
    private SettingsScreen screen;
    private ImageView qr;
    private TextView pinView, urlView, status;
    private HaConfig config;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = new HaConfig(this);
        screen = new SettingsScreen(this, "Home Assistant einrichten");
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
        text.addView(label("1. QR-Code mit dem Handy scannen\n2. Diese PIN eingeben:", 13, 500, screen.palette.onSurfaceVariant));
        pinView = label("", 40, 700, Color.WHITE);
        Fonts.tabular(pinView);
        pinView.setLetterSpacing(0.15f);
        text.addView(pinView);
        urlView = label("", 12, 500, screen.palette.onSurfaceVariant);
        text.addView(urlView);
        status = label(config.configured() ? "Eingerichtet. Neu speichern ersetzt die Einstellungen." : "Noch nicht eingerichtet.",
                13, 600, screen.palette.primary);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 14);
        text.addView(status, slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 24));
        tlp.gravity = Gravity.CENTER_VERTICAL;
        content.addView(text, tlp);
        screen.rows.addView(content);
        screen.note("Nur Adressen im lokalen Netz. Der Token wird im Android-Keystore verschlüsselt gespeichert und "
                + "nie angezeigt.");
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
        InetAddress address = QrCode.lanAddress(this);
        if (address == null) {
            status.setText("Kein Netzwerk: der Fernseher braucht LAN oder WLAN.");
            return;
        }
        server = new UploadServer(null, page(), this).api(this);
        try {
            int port = server.start(address);
            String url = "http://" + address.getHostAddress() + ":" + port + "/";
            urlView.setText(url);
            pinView.setText(server.pin());
            qr.setImageBitmap(QrCode.bitmap(url, Ui.dp(this, 170)));
        } catch (IOException e) {
            status.setText("Einrichtungs-Server ließ sich nicht starten.");
            server = null;
        }
    }

    @Override
    protected void onStop() {
        if (server != null) server.stop();
        server = null;
        super.onStop();
    }

    // ---- Routen (Server-Thread, PIN schon geprüft) -------------------------------------------------------

    @Override
    public UploadServer.Reply handle(String method, String path, String body) {
        try {
            if ("GET".equals(method) && "/current".equals(path)) {
                return json(config.toPublicJson().toString());
            }
            if ("POST".equals(method) && "/entities".equals(path)) return entities(new JSONObject(body));
            if ("POST".equals(method) && "/config".equals(path)) return save(new JSONObject(body));
        } catch (JSONException e) {
            return text(400, "Ungültige Anfrage");
        }
        return null;
    }

    private UploadServer.Reply entities(JSONObject req) {
        String url = HaClient.normalize(req.optString("url"));
        String token = tokenFrom(req);
        if (url.isEmpty() || token == null) return text(400, "Bitte Adresse und Token eingeben.");
        String local = HaClient.checkLocal(url);
        if (local != null) return text(400, local);
        try {
            Map<String, JSONObject> states = new HaClient(url, token).states();
            List<String> ids = new ArrayList<>(states.keySet());
            Collections.sort(ids);
            JSONArray out = new JSONArray();
            out.put(new JSONObject().put("id", "light.*").put("name", "Anzahl eingeschalteter Lichter"));
            for (String id : ids) {
                if (!(id.startsWith("scene.") || id.startsWith("sensor.") || id.startsWith("binary_sensor.")
                        || id.startsWith("climate.") || id.startsWith("switch.") || id.startsWith("image.") || id.startsWith("vacuum.")
                        || id.startsWith("device_tracker."))) continue;
                JSONObject attr = states.get(id).optJSONObject("attributes");
                out.put(new JSONObject().put("id", id).put("name", attr != null ? attr.optString("friendly_name", id) : id)
                        .put("state", states.get(id).optString("state"))
                        .put("class", attr != null ? attr.optString("device_class") : "")
                        .put("unit", attr != null ? attr.optString("unit_of_measurement") : ""));
            }
            return json(out.toString());
        } catch (HaClient.HaException e) {
            return text(502, e.getMessage());
        } catch (JSONException e) {
            return text(500, "Interner Fehler");
        }
    }

    private UploadServer.Reply save(JSONObject req) {
        String url = HaClient.normalize(req.optString("url"));
        String newToken = req.optString("token").trim();
        String token = tokenFrom(req);
        if (url.isEmpty() || token == null) return text(400, "Bitte Adresse und Token eingeben.");
        String local = HaClient.checkLocal(url);
        if (local != null) return text(400, local);
        try {
            new HaClient(url, token).ping();
        } catch (HaClient.HaException e) {
            return text(502, e.getMessage() + " Nichts gespeichert.");
        }
        JSONArray scenes = req.optJSONArray("scenes");
        JSONArray chips = req.optJSONArray("chips");
        JSONArray statusItems = req.optJSONArray("status");
        try {
            config.save(url, newToken, scenes != null ? scenes : new JSONArray(), chips != null ? chips : new JSONArray(),
                    statusItems != null ? statusItems : new JSONArray());
        } catch (GeneralSecurityException e) {
            return text(500, "Token ließ sich nicht verschlüsseln. Nichts gespeichert.");
        }
        new MeinSettings(this).bump();
        runOnUiThread(() -> {
            status.setText("Gespeichert. Verbindung zu Home Assistant steht.");
            status.postDelayed(this::finish, 1500);
        });
        return new UploadServer.Reply(200, "text/plain; charset=utf-8",
                "Gespeichert. Verbindung zu Home Assistant steht. Du kannst die Seite schließen.", true);
    }

    /** Neuer Token aus der Anfrage, sonst der gespeicherte. */
    private String tokenFrom(JSONObject req) {
        String t = req.optString("token").trim();
        return t.isEmpty() ? config.token() : t;
    }

    private static UploadServer.Reply json(String body) {
        return new UploadServer.Reply(200, "application/json; charset=utf-8", body, false);
    }

    private static UploadServer.Reply text(int code, String body) {
        return new UploadServer.Reply(code, "text/plain; charset=utf-8", body, false);
    }

    @Override
    public void onUploaded(File file, boolean fit) {
        // keine Datei-Uploads auf dieser Seite
    }

    @Override
    public void onLocked() {
        runOnUiThread(() -> status.setText("Zu viele falsche PINs. Bitte diesen Bildschirm neu öffnen."));
    }


    private String page() {
        try (InputStream in = getAssets().open("mein/ha.html")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return b.toString(StandardCharsets.UTF_8.name());
        } catch (IOException e) {
            return "<h1>Seite fehlt</h1>";
        }
    }
}
