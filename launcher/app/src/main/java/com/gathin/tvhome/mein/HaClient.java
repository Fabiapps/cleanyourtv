package com.gathin.tvhome.mein;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Home-Assistant-REST (nur aus Hintergrund-Threads aufrufen): Verbindung prüfen, Szene auslösen, Zustände lesen.
 * Nur lokale Adressen (privates Netz, Link-local, .local-Name, der auf eine solche Adresse zeigt). Kurze Timeouts,
 * kein Polling: der Startbildschirm fragt nur in onResume. Der Token erscheint in keiner Meldung und keinem Log.
 */
final class HaClient {
    static final class HaException extends Exception {
        HaException(String message) {
            super(message);
        }
    }

    private final String base, token;

    HaClient(String url, String token) {
        this.base = normalize(url);
        this.token = token;
    }

    /** „http://host:8123“ ohne Schrägstrich am Ende; ohne Schema wird http:// ergänzt. */
    static String normalize(String url) {
        String u = url == null ? "" : url.trim();
        if (!u.isEmpty() && !u.matches("(?i)^https?://.*")) u = "http://" + u;
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    /** Prüft, dass die URL ins lokale Netz zeigt (löst den Namen auf). Fehlertext oder null. */
    static String checkLocal(String url) {
        try {
            URL u = new URL(normalize(url));
            if (!"http".equals(u.getProtocol()) && !"https".equals(u.getProtocol())) return "Nur http:// oder https://";
            for (InetAddress a : InetAddress.getAllByName(u.getHost())) {
                if (!UploadServer.isLocal(a)) return "Die Adresse liegt nicht im lokalen Netz.";
            }
            return null;
        } catch (IOException e) {
            return "Adresse nicht auflösbar oder ungültig.";
        }
    }

    /** GET /api/ muss mit 200 antworten. */
    void ping() throws HaException {
        request("GET", "/api/", null);
    }

    /** Alle Lichter an oder aus. */
    void setAllLights(boolean on) throws HaException {
        try {
            request("POST", "/api/services/light/" + (on ? "turn_on" : "turn_off"),
                    new JSONObject().put("entity_id", "all").toString());
        } catch (JSONException e) {
            throw new HaException("Interner Fehler");
        }
    }

    /** Anzahl eingeschalteter light.*-Entities. */
    static int lightsOn(Map<String, JSONObject> states) {
        int on = 0;
        for (Map.Entry<String, JSONObject> e : states.entrySet()) {
            if (e.getKey().startsWith("light.") && "on".equals(e.getValue().optString("state"))) on++;
        }
        return on;
    }

    void turnOnScene(String entity) throws HaException {
        try {
            request("POST", "/api/services/scene/turn_on", new JSONObject().put("entity_id", entity).toString());
        } catch (JSONException e) {
            throw new HaException("Interner Fehler");
        }
    }

    /** Alle Zustände: entity_id → Zustandsobjekt. */
    Map<String, JSONObject> states() throws HaException {
        String body = request("GET", "/api/states", null);
        Map<String, JSONObject> out = new HashMap<>();
        try {
            JSONArray a = new JSONArray(body);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.put(o.optString("entity_id"), o);
            }
        } catch (JSONException e) {
            throw new HaException("Antwort von Home Assistant nicht lesbar");
        }
        return out;
    }

    private String request(String method, String path, String json) throws HaException {
        return new String(requestBytes(method, path, json, "application/json"), StandardCharsets.UTF_8);
    }

    /** Ein Bild aus Home Assistant (z. B. entity_picture einer image.*-Entity), höchstens 8 MB. */
    byte[] image(String path) throws HaException {
        return requestBytes("GET", path, null, "image/*");
    }

    /** Schalter an oder aus (switch.turn_on / turn_off). */
    void setSwitch(String entity, boolean on) throws HaException {
        try {
            request("POST", "/api/services/switch/" + (on ? "turn_on" : "turn_off"),
                    new JSONObject().put("entity_id", entity).toString());
        } catch (JSONException e) {
            throw new HaException("Interner Fehler");
        }
    }

    /**
     * Gäste-WLAN der FRITZ!Box (Integration FRITZ!Box Tools): {QR-Bild image.*, Schalter switch.*}, je evtl. null.
     * Erkannt am Wort „Gast“/„Guest“ in Entity-ID oder Name; der Schalter muss ein WLAN-Schalter sein.
     */
    static String[] guestWifi(Map<String, JSONObject> states) {
        String image = null, sw = null;
        for (Map.Entry<String, JSONObject> e : states.entrySet()) {
            String id = e.getKey();
            JSONObject attr = e.getValue().optJSONObject("attributes");
            String text = (id + " " + (attr != null ? attr.optString("friendly_name") : "")).toLowerCase(Locale.ROOT);
            boolean guest = text.contains("gast") || text.contains("guest");
            if (!guest) continue;
            if (id.startsWith("image.") && image == null) image = id;
            if (id.startsWith("switch.") && sw == null && (text.contains("wi_fi") || text.contains("wlan")
                    || text.contains("wi-fi") || text.contains("wifi"))) sw = id;
        }
        return new String[]{image, sw};
    }

    /** Zeitpunkt eines Szenen-Zustands (ISO-8601, Zeit der letzten Aktivierung) in ms; 0, wenn keiner. */
    static long sceneTime(String entity, Map<String, JSONObject> states) {
        JSONObject s = states.get(entity);
        if (s == null) return 0;
        try {
            return java.time.OffsetDateTime.parse(s.optString("state")).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private byte[] requestBytes(String method, String path, String json, String accept) throws HaException {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(base + path).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(5000);
            c.setRequestMethod(method);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Accept", accept);
            if (json != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = c.getResponseCode();
            if (code == 401 || code == 403) throw new HaException("Token wird von Home Assistant abgelehnt.");
            if (code == 404) throw new HaException("Nicht gefunden (falsche Entity oder Adresse?).");
            if (code < 200 || code >= 300) throw new HaException("Home Assistant antwortet mit Fehler " + code + ".");
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    b.write(buf, 0, n);
                    if (b.size() > 8 * 1024 * 1024) throw new HaException("Antwort zu groß");
                }
                return b.toByteArray();
            }
        } catch (IOException e) {
            throw new HaException("Home Assistant nicht erreichbar.");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---- Status-Chips -----------------------------------------------------------------------------------

    /**
     * Text eines Chips. Entity „light.*“ (Domain + .*): Anzahl eingeschalteter Entities, z. B. „2 Lichter an“.
     * Sensor: „Bezeichnung Wert Einheit“ („Wohnzimmer 21 °C“). Fenster/Tür-Sensor: „Bezeichnung offen/zu“.
     * Klima: aktuelle Temperatur. Unbekannt oder nicht erreichbar: null (Chip wird ausgelassen).
     */
    static String chipText(HaConfig.Chip chip, Map<String, JSONObject> states) {
        String label = chip.label.isEmpty() ? "" : chip.label;
        if (chip.entity.endsWith(".*")) {
            String domain = chip.entity.substring(0, chip.entity.length() - 1);
            int on = 0;
            for (Map.Entry<String, JSONObject> e : states.entrySet()) {
                if (e.getKey().startsWith(domain) && "on".equals(e.getValue().optString("state"))) on++;
            }
            if (on == 0) return null;   // nichts an: Chip ausblenden
            return (on + " " + (on == 1 ? singular(label) : label)).trim();
        }
        JSONObject s = states.get(chip.entity);
        if (s == null) return null;
        String state = s.optString("state");
        if ("unavailable".equals(state) || "unknown".equals(state)) return null;
        JSONObject attr = s.optJSONObject("attributes");
        if (attr == null) attr = new JSONObject();
        String value;
        if (chip.entity.startsWith("binary_sensor.")) {
            String dc = attr.optString("device_class");
            boolean opening = dc.equals("window") || dc.equals("door") || dc.equals("opening") || dc.equals("garage_door");
            value = "on".equals(state) ? (opening ? "offen" : "an") : (opening ? "zu" : "aus");
        } else if (chip.entity.startsWith("climate.")) {
            double t = attr.optDouble("current_temperature", Double.NaN);
            if (Double.isNaN(t)) return null;
            value = number(t) + " °C";
        } else {
            String unit = attr.optString("unit_of_measurement");
            try {
                value = number(Double.parseDouble(state)) + (unit.isEmpty() ? "" : " " + unit);
            } catch (NumberFormatException e) {
                value = state;
            }
        }
        return (label + " " + value).trim();
    }

    /** „Lichter an“ → „Licht an“, „Lampen an“ → „Lampe an“ für die Anzahl 1. Andere Wörter bleiben. */
    static String singular(String label) {
        int sp = label.indexOf(' ');
        String word = sp < 0 ? label : label.substring(0, sp);
        String rest = sp < 0 ? "" : label.substring(sp);
        String one;
        if (word.equals("Lichter")) one = "Licht";
        else if (word.equals("Lampen")) one = "Lampe";
        else if (word.equals("Leuchten")) one = "Leuchte";
        else if (word.equals("Geräte")) one = "Gerät";
        else one = word;
        return one + rest;
    }

    // ---- „Wohnung“ --------------------------------------------------------------------------------------

    /** Ein Eintrag für „Wohnung“: Symbol, Text, Hinweis (alert: braucht Aufmerksamkeit, kommt nach vorn). */
    static final class Status {
        final String icon, text;
        final boolean alert;

        Status(String icon, String text, boolean alert) {
            this.icon = icon;
            this.text = text;
            this.alert = alert;
        }
    }

    /**
     * Was ein Eintrag gerade zu sagen hat, oder null (nichts zu melden / nicht erreichbar). Messwerte (CO₂, Feuchte,
     * Temperatur, Bodenfeuchte) stehen immer da und werden bei Grenzwerten zum Hinweis. Zustände (Saugroboter,
     * Verbindung, Fenster, Wasser, Rauch) erscheinen nur, wenn etwas los ist.
     */
    static Status status(HaConfig.Chip item, Map<String, JSONObject> states) {
        JSONObject s = states.get(item.entity);
        if (s == null) return null;
        String state = s.optString("state");
        if ("unavailable".equals(state) || "unknown".equals(state)) return null;
        JSONObject attr = s.optJSONObject("attributes");
        if (attr == null) attr = new JSONObject();
        String dc = attr.optString("device_class");
        String label = item.label.isEmpty() ? attr.optString("friendly_name", item.entity) : item.label;
        String id = item.entity;
        if (id.startsWith("vacuum.")) return vacuum(label, id.substring("vacuum.".length()), state, states);
        if (id.startsWith("binary_sensor.")) {
            boolean on = "on".equals(state);
            switch (dc) {
                case "connectivity":
                    return on ? null : new Status("wifi_off", label + " getrennt", true);
                case "window": case "door": case "opening": case "garage_door":
                    return on ? new Status("window", label + " offen", true) : null;
                case "moisture":
                    return on ? new Status("drop", label + ": Wasser!", true) : null;
                case "problem": case "smoke": case "gas": case "safety": case "carbon_monoxide":
                    return on ? new Status("warning", label, true) : null;
                default:
                    return on ? new Status("check", label, false) : null;
            }
        }
        if (id.startsWith("switch.") || id.startsWith("light.") || id.startsWith("input_boolean.")) {
            return "on".equals(state) ? new Status("check", label + " an", false) : null;
        }
        double v;
        try {
            v = Double.parseDouble(state);
        } catch (NumberFormatException e) {
            return new Status("check", label + " " + state, false);
        }
        String unit = attr.optString("unit_of_measurement");
        String value = number(v) + (unit.isEmpty() ? "" : " " + unit);
        switch (dc) {
            case "carbon_dioxide":
                return v >= 1000 ? new Status("air", label + " " + value + " · lüften", true)
                        : new Status("air", label + " " + value, false);
            case "humidity":
                return v >= 70 ? new Status("drop", label + " " + value + " · lüften", true)
                        : new Status("drop", label + " " + value, false);
            case "moisture":
                return v < 30 ? new Status("plant", label + " " + value + " · gießen", true)
                        : new Status("plant", label + " " + value, false);
            case "temperature":
                return new Status("thermo", label + " " + value, false);
            default:
                return new Status("check", label + " " + value, false);
        }
    }

    /** Saugroboter: nur wenn er fährt, einen Fehler hat oder eins seiner Problem-Signale (Tanks, Wasser) an ist. */
    private static Status vacuum(String label, String prefix, String state, Map<String, JSONObject> states) {
        if ("error".equals(state)) return new Status("warning", label + ": Fehler", true);
        for (Map.Entry<String, JSONObject> e : states.entrySet()) {
            String id = e.getKey();
            if (!id.startsWith("binary_sensor." + prefix + "_") || !"on".equals(e.getValue().optString("state"))) continue;
            JSONObject a = e.getValue().optJSONObject("attributes");
            if (a == null || !"problem".equals(a.optString("device_class"))) continue;
            return new Status("warning", label + ": " + problemName(a.optString("friendly_name"), states.get("vacuum." + prefix)), true);
        }
        String room = "";
        for (String suffix : new String[]{"_aktueller_raum", "_current_room"}) {
            JSONObject r = states.get("sensor." + prefix + suffix);
            if (r != null && !r.optString("state").isEmpty() && !"unknown".equals(r.optString("state"))) {
                room = " · " + r.optString("state");
                break;
            }
        }
        switch (state) {
            case "cleaning": return new Status("vacuum", label + " saugt" + room, false);
            case "returning": return new Status("vacuum", label + " fährt zurück", false);
            case "paused": return new Status("vacuum", label + " pausiert" + room, false);
            default: return null;
        }
    }

    /** „Qrevo Curv 2 Flow Dock Frischwassertank“ → „Frischwassertank prüfen“ (Gerätename und „Dock“ weg). */
    private static String problemName(String friendly, JSONObject vacuum) {
        String device = vacuum == null ? "" : vacuum.optJSONObject("attributes") == null ? ""
                : vacuum.optJSONObject("attributes").optString("friendly_name");
        String n = friendly;
        if (!device.isEmpty() && n.startsWith(device)) n = n.substring(device.length()).trim();
        if (n.startsWith("Dock ")) n = n.substring(5);
        return n + " prüfen";
    }

    private static String number(double v) {
        DecimalFormat f = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        return f.format(v);
    }

    /** Die zuletzt aktivierte der konfigurierten Szenen (Zustand einer Szene = Zeitstempel der letzten Aktivierung). */
    static int latestScene(List<HaConfig.Scene> scenes, Map<String, JSONObject> states) {
        int best = -1;
        String bestTime = "";
        for (int i = 0; i < scenes.size(); i++) {
            JSONObject s = states.get(scenes.get(i).entity);
            if (s == null) continue;
            String t = s.optString("state");
            // ISO-8601 in UTC: lexikalisch vergleichbar.
            if (t.length() >= 19 && Character.isDigit(t.charAt(0)) && t.compareTo(bestTime) > 0) {
                bestTime = t;
                best = i;
            }
        }
        return best;
    }
}
