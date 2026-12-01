package com.gathin.tvhome.mein;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Size;

import com.gathin.tvhome.R;
import com.gathin.tvhome.mein.mcu.quantize.QuantizerCelebi;
import com.gathin.tvhome.mein.mcu.score.Score;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Map;

/**
 * Das Wallpaper und was einmal pro Wechsel daraus entsteht (AUFTRAG.md Phase 2, DESIGN.md Abschnitte 3 und 4):
 * das Bild in Bildschirmgröße (16:9 mittig zugeschnitten, oder Hochkant-Foto ganz mit weichgezeichneten Seiten),
 * die weichgezeichnete 1/8-Kopie für das Glas und die Quellfarbe für das Farbschema.
 *
 * Ablage: files/wallpaper/ (current.jpg, glass.png), Quellfarbe und Version in SharedPreferences.
 * Notlösung für Tests: ein Bild nach Android/data/com.gathin.tvhome/files/wallpaper-inbox/ legen; der
 * Startbildschirm übernimmt es beim nächsten Start (und in onResume) und löscht es dort.
 */
final class WallpaperStore {
    private static final String TAG = "MeinWallpaper";
    private static final String PREFS = "mein_wallpaper";
    /** Pfirsich der Referenz für das mitgelieferte Wallpaper (berechnet ergäbe es Lila). */
    static final int DEFAULT_SEED = 0xFFFFB68C;
    /** 1/8 der Bildschirmgröße; Radius so, dass es hochskaliert ≈ 24 dp Blur entspricht. */
    static final int GLASS_DIVISOR = 8;
    /** Leichte Kopie für „Milchglas“: 1/4 der Größe, Radius 2 (hochskaliert ≈ 4 dp statt ≈ 24 dp). */
    static final int LIGHT_DIVISOR = 4;
    private static final int LIGHT_RADIUS = 2;
    /** Upload-Grenze aus AUFTRAG.md. */
    static final long MAX_BYTES = 30L * 1024 * 1024;

    private final Context ctx;
    private final File dir;
    private final SharedPreferences prefs;

    WallpaperStore(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        dir = new File(this.ctx.getFilesDir(), "wallpaper");
        prefs = this.ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    File current() {
        return new File(dir, "current.jpg");
    }

    File glassLight() {
        // Der Radius steckt im Namen: ändert er sich, entsteht die Kopie beim nächsten Start neu.
        return new File(dir, "glass-light-r" + LIGHT_RADIUS + ".png");
    }

    File glass() {
        return new File(dir, "glass.png");
    }

    /** Ändert sich mit jedem neuen Wallpaper. */
    long version() {
        return prefs.getLong("version", 0);
    }

    /** Quellfarbe des Farbschemas (ARGB). */
    int seed() {
        return prefs.getInt("seed", DEFAULT_SEED);
    }

    File inbox() {
        File d = ctx.getExternalFilesDir("wallpaper-inbox");
        return d;
    }

    /** Sorgt dafür, dass ein verarbeitetes Wallpaper da ist (beim ersten Start: das mitgelieferte). Hintergrund. */
    synchronized void ensure() {
        if (current().isFile() && glass().isFile() && version() != 0) {
            if (!glassLight().isFile()) makeLightFromCurrent();
            return;
        }
        resetToDefault();
    }

    /** Zurück zum mitgelieferten Standard-Wallpaper. Hintergrund. */
    synchronized void resetToDefault() {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        Bitmap b = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.mein_wallpaper, o);
        try {
            store(fit(b, false), DEFAULT_SEED);
        } catch (IOException e) {
            Log.w(TAG, "Standard-Wallpaper nicht speicherbar", e);
        }
    }

    /** Ein Bild aus der Inbox übernehmen, falls eins da ist. true, wenn sich das Wallpaper geändert hat. */
    synchronized boolean importInbox(boolean portraitFit) {
        File d = inbox();
        File[] files = d != null ? d.listFiles() : null;
        if (files == null) return false;
        boolean changed = false;
        for (File f : files) {
            if (!f.isFile()) continue;
            try {
                if (f.length() <= MAX_BYTES) {
                    setFromFile(f, portraitFit);
                    changed = true;
                }
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Bild aus der Inbox nicht lesbar: " + f.getName(), e);
            } finally {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        return changed;
    }

    /** Ein Bild (JPG, PNG, HEIC, WebP) als Wallpaper setzen. Hintergrund. */
    synchronized void setFromFile(File file, boolean portraitFit) throws IOException {
        Bitmap decoded = decode(file);
        if (decoded == null) throw new IOException("Bildformat nicht lesbar");
        store(fit(decoded, portraitFit));
    }

    // ---- Verarbeitung ---------------------------------------------------------------------------------

    private Size screen() {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        int w = Math.max(dm.widthPixels, dm.heightPixels), h = Math.min(dm.widthPixels, dm.heightPixels);
        // 16:9 erzwingen (manche TVs melden 1920x1032 o. ä. ohne Systemleisten).
        h = Math.round(w * 9f / 16f);
        return new Size(w, h);
    }

    /**
     * Beim Dekodieren verkleinern: nie ein volles 50-MP-Bitmap im Speicher. Ziel: so klein wie möglich, aber groß
     * genug, dass die kürzere relevante Seite den Bildschirm noch füllt. EXIF-Drehung wird angewendet.
     */
    private Bitmap decode(File file) throws IOException {
        Size s = screen();
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.Source src = ImageDecoder.createSource(file);
            return ImageDecoder.decodeBitmap(src, (decoder, info, source) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                float scale = Math.max(s.getWidth() / (float) w, s.getHeight() / (float) h);
                if (scale < 1f) decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), bounds);
        int rotation = exifRotation(file);
        int w = rotation % 180 == 0 ? bounds.outWidth : bounds.outHeight;
        int h = rotation % 180 == 0 ? bounds.outHeight : bounds.outWidth;
        int sample = 1;
        while (w / (sample * 2) >= s.getWidth() && h / (sample * 2) >= s.getHeight()) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeFile(file.getPath(), o);
        if (b == null || rotation == 0) return b;
        Matrix m = new Matrix();
        m.postRotate(rotation);
        Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        if (r != b) b.recycle();
        return r;
    }

    private static int exifRotation(File file) {
        try (InputStream in = new FileInputStream(file)) {
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (o) {
                case ExifInterface.ORIENTATION_ROTATE_90: return 90;
                case ExifInterface.ORIENTATION_ROTATE_180: return 180;
                case ExifInterface.ORIENTATION_ROTATE_270: return 270;
                default: return 0;
            }
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /**
     * Auf Bildschirmgröße bringen: 16:9 mittig zuschneiden. Mit portraitFit und einem Hochkant-Foto stattdessen ganz
     * zeigen, die Seiten mit einer weichgezeichneten, zugeschnittenen Kopie gefüllt.
     */
    private Bitmap fit(Bitmap src, boolean portraitFit) {
        Size s = screen();
        int W = s.getWidth(), H = s.getHeight();
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        boolean portrait = src.getHeight() > src.getWidth();
        if (portraitFit && portrait) {
            Bitmap small = Bitmap.createScaledBitmap(cover(src, W / GLASS_DIVISOR, H / GLASS_DIVISOR),
                    W / GLASS_DIVISOR, H / GLASS_DIVISOR, true);
            Bitmap soft = Blur.blur(small, 6);
            c.drawBitmap(soft, null, new Rect(0, 0, W, H), p);
            c.drawColor(0x40000000);   // Seiten etwas abdunkeln, damit das Foto vorne steht
            float scale = Math.min(W / (float) src.getWidth(), H / (float) src.getHeight());
            int dw = Math.round(src.getWidth() * scale), dh = Math.round(src.getHeight() * scale);
            int l = (W - dw) / 2, t = (H - dh) / 2;
            c.drawBitmap(src, null, new Rect(l, t, l + dw, t + dh), p);
            small.recycle();
            soft.recycle();
        } else {
            c.drawBitmap(src, cropRect(src.getWidth(), src.getHeight(), W, H), new Rect(0, 0, W, H), p);
        }
        src.recycle();
        return out;
    }

    /** Ausschnitt der Quelle mit dem Seitenverhältnis W:H, mittig. */
    private static Rect cropRect(int sw, int sh, int W, int H) {
        float target = W / (float) H;
        if (sw / (float) sh > target) {
            int cw = Math.round(sh * target);
            int l = (sw - cw) / 2;
            return new Rect(l, 0, l + cw, sh);
        }
        int ch = Math.round(sw / target);
        int t = (sh - ch) / 2;
        return new Rect(0, t, sw, t + ch);
    }

    private static Bitmap cover(Bitmap src, int W, int H) {
        Rect r = cropRect(src.getWidth(), src.getHeight(), W, H);
        return Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height());
    }

    /** Speichern: Bild, Glas-Kopie (1/8, weichgezeichnet), Quellfarbe; danach neue Version. */
    private void store(Bitmap screenSized) throws IOException {
        store(screenSized, 0);
    }

    /** Wie store(Bitmap), mit fester Quellfarbe (0 = aus dem Bild berechnen). */
    private void store(Bitmap screenSized, int fixedSeed) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Ordner nicht anlegbar: " + dir);
        int gw = screenSized.getWidth() / GLASS_DIVISOR, gh = screenSized.getHeight() / GLASS_DIVISOR;
        Bitmap small = Bitmap.createScaledBitmap(screenSized, gw, gh, true);
        Bitmap soft = Blur.blur(small, 6);
        write(screenSized, Bitmap.CompressFormat.JPEG, 92, current());
        write(soft, Bitmap.CompressFormat.PNG, 100, glass());
        writeLight(screenSized);
        int seed = fixedSeed != 0 ? fixedSeed : seedColor(small);
        small.recycle();
        soft.recycle();
        screenSized.recycle();
        prefs.edit().putInt("seed", seed).putLong("version", System.currentTimeMillis()).commit();
    }

    /** Leichte Glas-Kopie für Wallpaper von vor dieser Version nachträglich aus current.jpg erzeugen. */
    private void makeLightFromCurrent() {
        Bitmap b = BitmapFactory.decodeFile(current().getPath());
        if (b == null) return;
        try {
            writeLight(b);
        } catch (IOException e) {
            Log.w(TAG, "leichte Glas-Kopie nicht speicherbar", e);
        } finally {
            b.recycle();
        }
    }

    private void writeLight(Bitmap screenSized) throws IOException {
        Bitmap small = Bitmap.createScaledBitmap(screenSized, screenSized.getWidth() / LIGHT_DIVISOR,
                screenSized.getHeight() / LIGHT_DIVISOR, true);
        Bitmap soft = Blur.blur(small, LIGHT_RADIUS);
        write(soft, Bitmap.CompressFormat.PNG, 100, glassLight());
        small.recycle();
        soft.recycle();
    }

    private static void write(Bitmap b, Bitmap.CompressFormat format, int quality, File target) throws IOException {
        File tmp = new File(target.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            if (!b.compress(format, quality, out)) throw new IOException("Komprimieren fehlgeschlagen");
        }
        if (!tmp.renameTo(target)) throw new IOException("Umbenennen fehlgeschlagen: " + target);
    }

    /** Quellfarbe wie Material You: Farben quantisieren (Celebi) und bewerten (Score). */
    static int seedColor(Bitmap small) {
        int w = small.getWidth(), h = small.getHeight();
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        Map<Integer, Integer> colors = QuantizerCelebi.quantize(px, 128);
        List<Integer> ranked = Score.score(colors);
        return ranked.isEmpty() ? 0xFF4285F4 : ranked.get(0);
    }
}
