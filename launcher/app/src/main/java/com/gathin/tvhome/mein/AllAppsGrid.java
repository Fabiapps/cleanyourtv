package com.gathin.tvhome.mein;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Das „Alle Apps“-Raster (DESIGN.md Abschnitt 7): gleiche Spaltenzahl wie die App-Reihe, gleiche Kacheln,
 * scrollt senkrecht. Hoch aus der ersten Reihe führt zurück zur App-Reihe (onLeaveTop).
 */
final class AllAppsGrid extends LinearLayout {
    private final RecyclerView list;
    private final Adapter adapter = new Adapter();
    private final Palette palette;
    private int columns = 7, tileWidth, tileHeight;
    private Consumer<Apps.App> onLaunch;
    private Runnable onLeaveTop;
    private int lastFocused;
    /** Banner/Icon nur für sichtbare Kacheln laden und ein paar Bildschirme davon behalten (nicht alle Apps). */
    private final Executor loader;
    private final LruCache<String, Drawable[]> images = new LruCache<>(48);

    AllAppsGrid(Context ctx, Palette palette, Executor loader) {
        super(ctx);
        this.palette = palette;
        this.loader = loader;
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        TextView title = new TextView(ctx);
        title.setText(com.gathin.tvhome.R.string.mein_all_apps);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Fonts.get(ctx, 700, 106));
        title.setIncludeFontPadding(false);
        title.setShadowLayer(Ui.dpf(ctx, 8), 0, Ui.dpf(ctx, 1), 0x59000000);
        addView(title, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list = new RecyclerView(ctx);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        int pad = Ui.dp(ctx, 14);
        list.setPadding(0, pad, 0, pad);
        list.setItemAnimator(null);
        list.setHasFixedSize(true);
        list.setAdapter(adapter);
        list.setFocusable(false);
        LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.topMargin = Ui.dp(ctx, 4);
        addView(list, lp);
    }

    void configure(int columns, int tileWidth, int tileHeight, Consumer<Apps.App> onLaunch, Runnable onLeaveTop) {
        this.columns = columns;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.onLaunch = onLaunch;
        this.onLeaveTop = onLeaveTop;
        list.setLayoutManager(new GridLayoutManager(getContext(), columns));
        while (list.getItemDecorationCount() > 0) list.removeItemDecorationAt(0);
        list.addItemDecoration(new Spacing(columns, Ui.dp(getContext(), 12)));
    }

    /** Gleicher Abstand wie in der App-Reihe: Spalte c bekommt links c·g/n und rechts g−(c+1)·g/n. */
    private static final class Spacing extends RecyclerView.ItemDecoration {
        private final int columns, gap;

        Spacing(int columns, int gap) {
            this.columns = columns;
            this.gap = gap;
        }

        @Override
        public void getItemOffsets(@NonNull android.graphics.Rect out, @NonNull View view, @NonNull RecyclerView parent,
                                   @NonNull RecyclerView.State state) {
            int pos = parent.getChildAdapterPosition(view);
            if (pos == RecyclerView.NO_POSITION) return;
            int c = pos % columns;
            out.left = c * gap / columns;
            out.right = gap - (c + 1) * gap / columns;
        }
    }

    void setApps(List<Apps.App> apps) {
        images.evictAll();
        adapter.apps = new ArrayList<>(apps);
        adapter.notifyDataSetChanged();
    }

    /** Nach einem Farbwechsel die Ersatzkacheln neu einfärben. */
    void recolor() {
        adapter.notifyItemRangeChanged(0, adapter.getItemCount());
    }

    /** Fokus in das Raster (zuletzt fokussierte Kachel, Start: die erste). */
    boolean focusRemembered() {
        if (adapter.apps.isEmpty()) return false;
        int pos = Math.min(lastFocused, adapter.apps.size() - 1);
        RecyclerView.ViewHolder vh = list.findViewHolderForAdapterPosition(pos);
        if (vh != null) return ((Holder) vh).tile.requestFocus();
        list.scrollToPosition(pos);
        list.post(() -> {
            RecyclerView.ViewHolder later = list.findViewHolderForAdapterPosition(pos);
            if (later != null) ((Holder) later).tile.requestFocus();
        });
        return true;
    }

    void resetMemory() {
        lastFocused = 0;
        list.scrollToPosition(0);
    }

    private final class Holder extends RecyclerView.ViewHolder {
        final TileView tile;
        final TextView name;
        String boundPkg;

        Holder(LinearLayout item, TileView tile, TextView name) {
            super(item);
            this.tile = tile;
            this.name = name;
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        List<Apps.App> apps = new ArrayList<>();

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context ctx = parent.getContext();
            LinearLayout item = new LinearLayout(ctx);
            item.setOrientation(VERTICAL);
            item.setGravity(Gravity.START);
            item.setClipChildren(false);
            item.setClipToPadding(false);
            int gap = Ui.dp(ctx, 12);
            TileView tile = new TileView(ctx);
            item.addView(tile, new LayoutParams(tileWidth, tileHeight));
            TextView name = new TextView(ctx);
            name.setTextColor(Color.WHITE);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            name.setTypeface(Fonts.get(ctx, 600));
            name.setMaxLines(1);
            name.setIncludeFontPadding(false);
            name.setGravity(Gravity.CENTER_HORIZONTAL);
            name.setAlpha(0f);
            name.setShadowLayer(Ui.dpf(ctx, 8), 0, Ui.dpf(ctx, 1), 0x59000000);
            LayoutParams nlp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 16));
            nlp.topMargin = Ui.dp(ctx, 8) + Math.round(tileHeight * 0.04f);
            item.addView(name, nlp);
            // Spalten füllen die Breite; die Kachel sitzt mittig in ihrer Zelle.
            item.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            item.setPadding(0, 0, 0, gap);
            Holder h = new Holder(item, tile, name);
            tile.setOnFocusChangeListener((v, has) -> {
                Springs.to(name, DynamicAnimation.ALPHA, has ? 1f : 0f, Springs.FAST_EFFECTS);
                if (has) lastFocused = h.getBindingAdapterPosition();
            });
            tile.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                int pos = h.getBindingAdapterPosition();
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP && pos < columns) {
                    if (onLeaveTop != null) onLeaveTop.run();
                    return true;
                }
                // Enden einer Reihe fallen nicht durch.
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && pos % columns == 0) return true;
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                        && (pos % columns == columns - 1 || pos == apps.size() - 1)) return true;
                return keyCode == KeyEvent.KEYCODE_DPAD_DOWN && pos + columns >= apps.size()
                        && pos / columns == (apps.size() - 1) / columns;
            });
            tile.setOnClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && onLaunch != null) onLaunch.accept(apps.get(pos));
            });
            return h;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Apps.App app = apps.get(position);
            h.name.setText(app.label);
            h.boundPkg = app.pkg;
            Drawable[] img = app.banner != null || app.icon != null ? new Drawable[]{app.banner, app.icon}
                    : images.get(app.pkg);
            if (img != null) {
                h.tile.setContent(img[0], img[1], app.label, palette.fallbackContainer(position),
                        palette.onFallbackContainer(position));
            } else {
                // Bis das Bild da ist: nur die Kachelfläche (kein kurzes Aufblitzen der Ersatzdarstellung).
                h.tile.setContent(null, null, "", palette.fallbackContainer(position),
                        palette.onFallbackContainer(position));
                Context ctx = h.tile.getContext().getApplicationContext();
                loader.execute(() -> {
                    Drawable[] loaded = Apps.images(ctx, app);
                    post(() -> {
                        images.put(app.pkg, loaded);
                        int pos = h.getBindingAdapterPosition();
                        if (app.pkg.equals(h.boundPkg) && pos != RecyclerView.NO_POSITION) {
                            h.tile.setContent(loaded[0], loaded[1], app.label, palette.fallbackContainer(pos),
                                    palette.onFallbackContainer(pos));
                        }
                    });
                });
            }
            h.name.setAlpha(h.tile.isFocused() ? 1f : 0f);
        }

        @Override
        public int getItemCount() {
            return apps.size();
        }
    }
}
