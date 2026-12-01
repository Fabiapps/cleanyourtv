package com.gathin.tvhome.mein;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * Home-Assistant-Einstellungen (AUFTRAG.md Phase 3): lokale URL, Token (verschlüsselt, TokenVault), Szenen (Name,
 * scene.*-Entity, Icon) und Status-Chips (Bezeichnung, Entity). Ohne URL oder Token gilt HA als nicht eingerichtet.
 */
final class HaConfig {
    static final int MAX_SCENES = 4, MAX_CHIPS = 3, MAX_STATUS = 8;
    /** Icons, die eine Szene haben kann (Schlüssel in der Konfiguration). */
    static final String[] ICONS = {"film", "licht", "sonne", "aus", "haus", "arbeit", "sofa", "lampe"};
    /** Statt einer Szene: alle Lichter an/aus (light.turn_on/turn_off für alle). */
    static final String LIGHTS_TOGGLE = "light.*";

    static final class Scene {
        final String name, entity, icon;
        /** Nur beim Licht-Umschalter: Szene, die „an“ auslöst (leer: alle Lichter einfach einschalten). */
        final String onScene;

        Scene(String name, String entity, String icon) {
            this(name, entity, icon, "");
        }

        Scene(String name, String entity, String icon, String onScene) {
            this.name = name;
            this.entity = entity;
            this.icon = icon;
            this.onScene = onScene;
        }

        /** Kein Szenen-Zustand, sondern der Licht-Umschalter (wird nie „aktive Szene“). */
        boolean isToggle() {
            return LIGHTS_TOGGLE.equals(entity);
        }
    }

    static final class Chip {
        final String label, entity;

        Chip(String label, String entity) {
            this.label = label;
            this.entity = entity;
        }
    }

    private static final String PREFS = "mein_ha";
    private final SharedPreferences prefs;

    HaConfig(Context ctx) {
        prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    String url() {
        return prefs.getString("url", "");
    }

    boolean hasToken() {
        return prefs.contains("token");
    }

    /** Der Token im Klartext, nur für den HTTP-Header; null, wenn keiner da oder nicht entschlüsselbar. */
    String token() {
        String stored = prefs.getString("token", null);
        if (stored == null) return null;
        try {
            return TokenVault.decrypt(stored);
        } catch (GeneralSecurityException e) {
            return null;
        }
    }

    boolean configured() {
        return !url().isEmpty() && hasToken();
    }

    List<Scene> scenes() {
        List<Scene> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("scenes", defaultScenes().toString()));
            for (int i = 0; i < a.length() && out.size() < MAX_SCENES; i++) {
                JSONObject o = a.getJSONObject(i);
                String name = o.optString("name").trim(), entity = o.optString("entity").trim();
                if (!name.isEmpty() && (entity.startsWith("scene.") || entity.equals(LIGHTS_TOGGLE))) out.add(new Scene(name, entity, o.optString("icon", "haus"), o.optString("on").trim()));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    /** Einträge für „Wohnung“ (Bezeichnung + Entity; gleiche Form wie Chips, eigene Liste). */
    List<Chip> status() {
        List<Chip> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("status", "[]"));
            for (int i = 0; i < a.length() && out.size() < MAX_STATUS; i++) {
                JSONObject o = a.getJSONObject(i);
                String entity = o.optString("entity").trim();
                if (!entity.isEmpty()) out.add(new Chip(o.optString("label").trim(), entity));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    List<Chip> chips() {
        List<Chip> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("chips", "[]"));
            for (int i = 0; i < a.length() && out.size() < MAX_CHIPS; i++) {
                JSONObject o = a.getJSONObject(i);
                String entity = o.optString("entity").trim();
                if (!entity.isEmpty()) out.add(new Chip(o.optString("label").trim(), entity));
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    /** Zuletzt hier ausgelöste Szene (Index), falls HA keine Zeitstempel liefert. */
    int activeScene() {
        return prefs.getInt("active", 0);
    }

    void setActiveScene(int index) {
        prefs.edit().putInt("active", index).putLong("toggled_at", 0).apply();
    }

    /** Wann der Licht-Umschalter zuletzt gedrückt wurde (ms): danach gilt keine Szene mehr als aktiv. */
    long lightsToggledAt() {
        return prefs.getLong("toggled_at", 0);
    }

    void setLightsToggled(long when) {
        prefs.edit().putLong("toggled_at", when).putInt("active", -1).apply();
    }

    /** Für die Einrichtungsseite: alles außer dem Token. */
    JSONObject toPublicJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("url", url());
        o.put("tokenSet", hasToken());
        o.put("scenes", new JSONArray(prefs.getString("scenes", defaultScenes().toString())));
        o.put("chips", new JSONArray(prefs.getString("chips", "[]")));
        o.put("status", new JSONArray(prefs.getString("status", "[]")));
        return o;
    }

    /** Speichern; token leer heißt: bisherigen behalten. */
    void save(String url, String token, JSONArray scenes, JSONArray chips, JSONArray status)
            throws GeneralSecurityException {
        SharedPreferences.Editor e = prefs.edit().putString("url", url).putString("scenes", scenes.toString())
                .putString("chips", chips.toString()).putString("status", status.toString());
        if (token != null && !token.isEmpty()) e.putString("token", TokenVault.encrypt(token));
        e.apply();
    }

    void clear() {
        prefs.edit().clear().apply();
    }

    static JSONArray defaultScenes() {
        JSONArray a = new JSONArray();
        String[][] d = {{"Filmabend", "scene.filmabend", "film"}, {"Gemütlich", "scene.gemutlich", "licht"},
                {"Hell", "scene.hell", "sonne"}, {"Alles aus", "scene.alles_aus", "aus"}};
        try {
            for (String[] s : d) a.put(new JSONObject().put("name", s[0]).put("entity", s[1]).put("icon", s[2]));
        } catch (JSONException ignored) {
        }
        return a;
    }

    static int iconRes(String key) {
        switch (key == null ? "" : key) {
            case "film": return com.gathin.tvhome.R.drawable.mein_ic_movie;
            case "licht": return com.gathin.tvhome.R.drawable.mein_ic_bulb;
            case "sonne": return com.gathin.tvhome.R.drawable.mein_ic_sun;
            case "aus": return com.gathin.tvhome.R.drawable.mein_ic_power;
            case "arbeit": return com.gathin.tvhome.R.drawable.mein_ic_work;
            case "sofa": return com.gathin.tvhome.R.drawable.mein_ic_sofa;
            case "lampe": return com.gathin.tvhome.R.drawable.mein_ic_ceiling_light;
            default: return com.gathin.tvhome.R.drawable.mein_ic_home;
        }
    }
}
