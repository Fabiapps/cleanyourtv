package com.gathin.tvhome.mein;

import android.graphics.Matrix;

import androidx.graphics.shapes.CornerRounding;
import androidx.graphics.shapes.RoundedPolygon;
import androidx.graphics.shapes.RoundedPolygonKt;
import androidx.graphics.shapes.ShapesKt;
import androidx.graphics.shapes.Shapes_androidKt;

import java.util.ArrayList;
import java.util.List;

/**
 * Die vier Formen für das Szenen-Symbol (DESIGN.md Abschnitt 5), nachgebaut nach androidx.compose.material3.
 * MaterialShapes (Apache 2.0): MaterialShapes gibt es nur für Compose, die Parameter hier sind dieselben, gebaut
 * mit androidx.graphics:graphics-shapes. Alle Formen sind normalisiert (Einheitsquadrat 0..1).
 */
final class ExpressiveShapes {
    private ExpressiveShapes() {
    }

    private static RoundedPolygon[] cache;

    /** Cookie9Sided, Flower, Sunny, Clover4Leaf; Szene i bekommt Form i % 4. */
    static synchronized RoundedPolygon[] all() {
        if (cache == null) cache = new RoundedPolygon[]{cookie9(), flower(), sunny(), clover4()};
        return cache;
    }

    private static RoundedPolygon cookie9() {
        RoundedPolygon star = ShapesKt.star(RoundedPolygon.Companion, 9, 1f, 0.8f, new CornerRounding(0.5f, 0f));
        return rotateNeg90(star).normalized();
    }

    private static RoundedPolygon sunny() {
        return ShapesKt.star(RoundedPolygon.Companion, 8, 1f, 0.8f, new CornerRounding(0.15f, 0f)).normalized();
    }

    private static RoundedPolygon clover4() {
        return custom(new float[][]{{0.500f, 0.074f, 0f}, {0.725f, -0.099f, 0.476f}}, 4, true).normalized();
    }

    private static RoundedPolygon flower() {
        return custom(new float[][]{{0.370f, 0.187f, 0f}, {0.416f, 0.049f, 0.381f}, {0.479f, 0.001f, 0.095f}}, 8, true)
                .normalized();
    }

    private static RoundedPolygon rotateNeg90(RoundedPolygon p) {
        Matrix m = new Matrix();
        m.setRotate(-90f);
        return Shapes_androidKt.transformed(p, m);
    }

    /**
     * Wie MaterialShapes.customPolygon/doRepeat: Punkte {x, y, radius} um die Mitte (0,5|0,5) wiederholen, mit
     * Spiegelung jeder zweiten Wiederholung.
     */
    private static RoundedPolygon custom(float[][] points, int reps, boolean mirroring) {
        float cx = 0.5f, cy = 0.5f;
        List<float[]> out = new ArrayList<>();
        if (mirroring) {
            int n = points.length;
            float[] angles = new float[n], dist = new float[n];
            for (int i = 0; i < n; i++) {
                float dx = points[i][0] - cx, dy = points[i][1] - cy;
                angles[i] = (float) Math.toDegrees(Math.atan2(dy, dx));
                dist[i] = (float) Math.hypot(dx, dy);
            }
            int actualReps = reps * 2;
            float section = 360f / actualReps;
            for (int it = 0; it < actualReps; it++) {
                for (int index = 0; index < n; index++) {
                    int i = it % 2 == 0 ? index : n - 1 - index;
                    if (i > 0 || it % 2 == 0) {
                        float a = section * it + (it % 2 == 0 ? angles[i] : section - angles[i] + 2 * angles[0]);
                        double r = Math.toRadians(a);
                        out.add(new float[]{(float) (Math.cos(r) * dist[i] + cx), (float) (Math.sin(r) * dist[i] + cy),
                                points[i][2]});
                    }
                }
            }
        } else {
            for (int k = 0; k < points.length * reps; k++) {
                float[] p = points[k % points.length];
                double a = Math.toRadians((k / points.length) * 360f / reps);
                float dx = p[0] - cx, dy = p[1] - cy;
                out.add(new float[]{(float) (dx * Math.cos(a) - dy * Math.sin(a) + cx),
                        (float) (dx * Math.sin(a) + dy * Math.cos(a) + cy), p[2]});
            }
        }
        float[] vertices = new float[out.size() * 2];
        List<CornerRounding> rounding = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            vertices[2 * i] = out.get(i)[0];
            vertices[2 * i + 1] = out.get(i)[1];
            rounding.add(out.get(i)[2] == 0f ? CornerRounding.Unrounded : new CornerRounding(out.get(i)[2], 0f));
        }
        return RoundedPolygonKt.RoundedPolygon(vertices, CornerRounding.Unrounded, rounding, cx, cy);
    }
}
