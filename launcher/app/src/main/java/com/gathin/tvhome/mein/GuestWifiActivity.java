package com.gathin.tvhome.mein;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gathin.tvhome.R;

import org.json.JSONObject;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * „Gäste-WLAN“: zeigt den QR-Code des FRITZ!Box-Gastzugangs aus Home Assistant (FRITZ!Box Tools: image.* und
 * switch.* mit „Gast“ im Namen). Ist der Gastzugang aus, erscheint der QR-Code erst nach „Einschalten“. Geladen wird
 * nur beim Öffnen und nach dem Umschalten, kein Polling. Das WLAN-Passwort kennt der Launcher nicht.
 */
public class GuestWifiActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private SettingsScreen screen;
    private ImageView qr;
    private TextView status, switchValue;
    private String switchEntity;
    private boolean guestOn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screen = new SettingsScreen(this, "Gäste-WLAN");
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
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setVisibility(View.INVISIBLE);
        content.addView(qr, new LinearLayout.LayoutParams(Ui.dp(this, 210), Ui.dp(this, 210)));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label("Mit der Handykamera scannen.\nDas Handy fragt dann, ob es sich verbinden soll.", 14, 500,
                screen.palette.onSurface));
        status = label("Lädt …", 13, 600, screen.palette.primary);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 14);
        text.addView(status, slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 24));
        tlp.gravity = Gravity.CENTER_VERTICAL;
        content.addView(text, tlp);
        screen.rows.addView(content);

        switchValue = screen.row(R.drawable.ic_wifi, "Gastzugang", "", v -> toggle());
        screen.note("Der QR-Code kommt von der FRITZ!Box über Home Assistant; ein neues Gast-Passwort ist sofort "
                + "dabei. Nach dem Einschalten braucht die FRITZ!Box etwa eine halbe Minute.");
    }

    @Override
    protected void onStart() {
        super.onStart();
        load();
        screen.focusFirst();
    }

    private void load() {
        HaConfig config = new HaConfig(this);
        if (!config.configured()) {
            status.setText("Home Assistant ist nicht eingerichtet.");
            return;
        }
        String url = config.url();
        worker.execute(() -> {
            String error = null, sw = null;
            boolean on = false;
            Bitmap image = null;
            try {
                String token = config.token();
                if (token == null) throw new HaClient.HaException("Token fehlt, bitte Home Assistant neu einrichten.");
                HaClient ha = new HaClient(url, token);
                Map<String, JSONObject> states = ha.states();
                String[] ids = HaClient.guestWifi(states);
                sw = ids[1];
                if (ids[0] == null && sw == null) {
                    throw new HaClient.HaException("Kein Gäste-WLAN in Home Assistant gefunden (FRITZ!Box Tools).");
                }
                on = sw == null || "on".equals(states.get(sw).optString("state"));
                if (on && ids[0] != null) {
                    JSONObject attr = states.get(ids[0]).optJSONObject("attributes");
                    String path = attr != null ? attr.optString("entity_picture") : "";
                    if (path.isEmpty()) path = "/api/image_proxy/" + ids[0];
                    byte[] bytes = ha.image(path);
                    image = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (image == null) throw new HaClient.HaException("QR-Code nicht lesbar.");
                }
            } catch (HaClient.HaException e) {
                error = e.getMessage();
            }
            String message = error, entity = sw;
            boolean isOn = on;
            Bitmap shown = image;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                switchEntity = entity;
                guestOn = isOn;
                switchValue.setText(entity == null ? "" : isOn ? "an" : "aus");
                if (shown != null) {
                    // Pixelgenau vergrößern: ein QR-Code soll scharfe Kanten behalten.
                    android.graphics.drawable.BitmapDrawable d =
                            new android.graphics.drawable.BitmapDrawable(getResources(), shown);
                    d.setFilterBitmap(false);
                    qr.setImageDrawable(d);
                    qr.setVisibility(View.VISIBLE);
                } else {
                    qr.setVisibility(View.INVISIBLE);
                }
                if (message != null) status.setText(message);
                else if (!isOn) status.setText("Das Gäste-WLAN ist aus. Unten einschalten.");
                else status.setText("");
            });
        });
    }

    private void toggle() {
        HaConfig config = new HaConfig(this);
        if (switchEntity == null || !config.configured()) return;
        boolean target = !guestOn;
        String entity = switchEntity, url = config.url();
        status.setText(target ? "Wird eingeschaltet …" : "Wird ausgeschaltet …");
        worker.execute(() -> {
            String error = null;
            try {
                String token = config.token();
                if (token == null) throw new HaClient.HaException("Token fehlt, bitte Home Assistant neu einrichten.");
                new HaClient(url, token).setSwitch(entity, target);
            } catch (HaClient.HaException e) {
                error = e.getMessage();
            }
            String message = error;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (message != null) {
                    status.setText(message);
                    return;
                }
                // Home Assistant übernimmt den neuen Zustand nicht sofort: kurz warten, dann einmal neu laden.
                status.postDelayed(this::load, 2500);
            });
        });
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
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
}
