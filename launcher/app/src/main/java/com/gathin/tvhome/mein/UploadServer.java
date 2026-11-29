package com.gathin.tvhome.mein;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Kleiner HTTP-Server für den Wallpaper-Upload (AUFTRAG.md Phase 2): läuft nur, solange der Bildschirm
 * „Wallpaper ändern“ offen ist, lauscht nur auf der LAN-Adresse des TVs auf einem zufälligen Port, nimmt nur
 * Verbindungen aus privaten Netzen an, verlangt die 6-stellige PIN, begrenzt den Upload auf 30 MB und hält nach
 * dem ersten gültigen Upload an. Nach 5 falschen PINs beendet er sich ebenfalls.
 *
 * GET / liefert die Upload-Seite, POST /upload nimmt die Datei roh im Body (Header X-Pin, X-Fit).
 */
final class UploadServer {
    interface Listener {
        /** Auf dem Server-Thread: eine gültige Datei liegt in file. */
        void onUploaded(File file, boolean fit);

        /** Auf dem Server-Thread: zu viele falsche PINs, Server beendet. */
        void onLocked();
    }

    /** Antwort einer Api-Route; stop beendet den Server nach dem Senden. */
    static final class Reply {
        final int code;
        final String type, body;
        final boolean stop;

        Reply(int code, String type, String body, boolean stop) {
            this.code = code;
            this.type = type;
            this.body = body;
            this.stop = stop;
        }
    }

    /** Weitere Routen (PIN schon geprüft, Body höchstens 64 KB, UTF-8). null = nicht gefunden. */
    interface Api {
        Reply handle(String method, String path, String body);
    }

    private static final int MAX_API_BODY = 64 * 1024;
    private Api api;

    UploadServer api(Api api) {
        this.api = api;
        return this;
    }

    private static final String TAG = "MeinUpload";
    private static final int MAX_HEADER = 16 * 1024;
    private static final int MAX_FAILED_PINS = 5;

    private final String pin;
    private final File target;
    private final String page;
    private final Listener listener;
    private ServerSocket socket;
    private Thread thread;
    private volatile boolean running;
    private int failed;

    UploadServer(File target, String page, Listener listener) {
        this.target = target;
        this.page = page;
        this.listener = listener;
        SecureRandom r = new SecureRandom();
        pin = String.format(Locale.ROOT, "%06d", r.nextInt(1_000_000));
    }

    String pin() {
        return pin;
    }

    /** Startet auf address (LAN-Adresse des TVs) mit einem zufälligen freien Port; gibt den Port zurück. */
    int start(InetAddress address) throws IOException {
        socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress(address, 0), 4);
        running = true;
        thread = new Thread(this::loop, "mein-upload");
        thread.start();
        return socket.getLocalPort();
    }

    void stop() {
        running = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
    }

    private void loop() {
        while (running) {
            try (Socket client = socket.accept()) {
                client.setSoTimeout(30_000);
                if (!isLocal(client.getInetAddress())) continue;
                handle(client);
            } catch (SocketException e) {
                if (running) Log.w(TAG, "Socket", e);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Anfrage abgebrochen", e);
            }
        }
    }

    /** Nur private Netze (192.168/16, 10/8, 172.16/12), Link-local und das Gerät selbst. */
    static boolean isLocal(InetAddress a) {
        return a != null && (a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isLoopbackAddress());
    }

    private void handle(Socket client) throws IOException {
        InputStream in = client.getInputStream();
        OutputStream out = client.getOutputStream();
        String head = readHead(in);
        if (head == null) {
            respond(out, 400, "text/plain", "Ungültige Anfrage");
            return;
        }
        String[] lines = head.split("\r\n");
        String[] request = lines[0].split(" ");
        if (request.length < 2) {
            respond(out, 400, "text/plain", "Ungültige Anfrage");
            return;
        }
        Map<String, String> headers = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int c = lines[i].indexOf(':');
            if (c > 0) headers.put(lines[i].substring(0, c).trim().toLowerCase(Locale.ROOT), lines[i].substring(c + 1).trim());
        }
        String method = request[0], path = request[1];
        if ("GET".equals(method) && ("/".equals(path) || path.startsWith("/?"))) {
            respond(out, 200, "text/html; charset=utf-8", page);
            return;
        }
        boolean check = "POST".equals(method) && "/check".equals(path);
        boolean upload = target != null && "POST".equals(method) && "/upload".equals(path);
        if (!check && !upload && api == null) {
            respond(out, 404, "text/plain", "Nicht gefunden");
            return;
        }
        if (!pinMatches(headers.get("x-pin"))) {
            failed++;
            if (failed >= MAX_FAILED_PINS) {
                respond(out, 403, "text/plain", "Zu viele falsche PINs. Bitte am Fernseher neu öffnen.");
                stop();
                listener.onLocked();
            } else {
                respond(out, 403, "text/plain", "PIN falsch");
            }
            return;
        }
        if (check) {
            // PIN vorab prüfen, ohne Datei: so sieht das Handy „PIN falsch“, statt dass ein laufender Upload abbricht.
            respond(out, 200, "text/plain", "OK");
            return;
        }
        if (!upload) {
            int len;
            try {
                len = Integer.parseInt(headers.getOrDefault("content-length", "0"));
            } catch (NumberFormatException e) {
                len = -1;
            }
            if (len < 0 || len > MAX_API_BODY) {
                respond(out, 413, "text/plain", "Anfrage zu groß");
                return;
            }
            byte[] body = new byte[len];
            int got = 0;
            while (got < len) {
                int n = in.read(body, got, len - got);
                if (n < 0) break;
                got += n;
            }
            Reply r = api.handle(method, path, new String(body, 0, got, StandardCharsets.UTF_8));
            if (r == null) {
                respond(out, 404, "text/plain", "Nicht gefunden");
                return;
            }
            respond(out, r.code, r.type, r.body);
            if (r.stop) stop();
            return;
        }
        long length;
        try {
            length = Long.parseLong(headers.getOrDefault("content-length", "-1"));
        } catch (NumberFormatException e) {
            length = -1;
        }
        if (length <= 0) {
            respond(out, 411, "text/plain", "Keine Datei");
            return;
        }
        if (length > WallpaperStore.MAX_BYTES) {
            respond(out, 413, "text/plain", "Datei größer als 30 MB");
            return;
        }
        File tmp = new File(target.getPath() + ".part");
        long copied = 0;
        try (OutputStream file = new FileOutputStream(tmp)) {
            byte[] buf = new byte[64 * 1024];
            while (copied < length) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, length - copied));
                if (n < 0) break;
                file.write(buf, 0, n);
                copied += n;
            }
        }
        if (copied != length || !tmp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            respond(out, 400, "text/plain", "Upload unvollständig");
            return;
        }
        respond(out, 200, "text/plain", "OK");
        // Nach dem ersten gültigen Upload sofort beenden.
        stop();
        listener.onUploaded(target, "1".equals(headers.get("x-fit")));
    }

    private boolean pinMatches(String given) {
        if (given == null) return false;
        return MessageDigest.isEqual(given.trim().getBytes(StandardCharsets.UTF_8), pin.getBytes(StandardCharsets.UTF_8));
    }

    /** Liest bis zur Leerzeile; null, wenn der Kopf zu groß ist oder die Verbindung vorher endet. */
    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int state = 0;
        while (b.size() < MAX_HEADER) {
            int c = in.read();
            if (c < 0) return null;
            b.write(c);
            state = (c == '\r' && (state == 0 || state == 2)) ? state + 1
                    : (c == '\n' && (state == 1 || state == 3)) ? state + 1 : 0;
            if (state == 4) return b.toString("ISO-8859-1");
        }
        return null;
    }

    private static void respond(OutputStream out, int code, String type, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        String status = code == 200 ? "OK" : code == 404 ? "Not Found" : code == 403 ? "Forbidden"
                : code == 502 ? "Bad Gateway"
                : code == 413 ? "Payload Too Large" : code == 411 ? "Length Required" : "Bad Request";
        String head = "HTTP/1.1 " + code + " " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: "
                + data.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(data);
        out.flush();
    }
}
