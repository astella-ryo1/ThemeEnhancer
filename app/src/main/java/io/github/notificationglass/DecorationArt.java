package io.github.notificationglass;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;

import de.robv.android.xposed.XposedBridge;

final class DecorationArt {
    private Context context;
    private boolean loaded;
    private Artwork banner;
    private Artwork activeTile;
    private Artwork inactiveTile;
    private Artwork sliderBlue;
    private Artwork sliderPurple;
    private Artwork sliderBlack;
    private boolean slidersLoaded;
    private volatile boolean enabled = true;
    private volatile boolean phoneArt = true;

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    synchronized void releaseArtwork() {
        loaded = slidersLoaded = false;
        banner = activeTile = inactiveTile = null;
        sliderBlue = sliderPurple = sliderBlack = null;
    }

    synchronized void setPhoneArt(boolean enabled) {
        if (phoneArt == enabled) {
            return;
        }
        phoneArt = enabled;
        loaded = false;
        banner = null;
        activeTile = null;
        inactiveTile = null;
    }

    boolean enabled() {
        return enabled;
    }

    void initialize(Context context) {
        this.context = context;
    }

    synchronized Artwork banner() {
        if (!enabled) {
            return null;
        }
        load();
        return banner;
    }

    synchronized Artwork tile(boolean active) {
        if (!enabled) {
            return null;
        }
        load();
        return active ? activeTile : inactiveTile;
    }

    Artwork lockBanner(int variant) {
        return switch (variant) {
            case 0 -> banner();
            case 1 -> tile(false);
            case 2 -> tile(true);
            // The Q wallpaper uses the automatic banner palette.
            default -> null;
        };
    }

    Artwork bannerArtwork(int variant, boolean night, boolean darkBackdrop) {
        if (!enabled) {
            return null;
        }
        Artwork fixed = lockBanner(variant);
        return fixed != null ? fixed : night ? tile(false) : darkBackdrop ? tile(true) : banner();
    }

    synchronized Artwork slider(boolean brightness, boolean active) {
        if (!enabled) {
            return null;
        }
        if (!slidersLoaded && context != null) {
            slidersLoaded = true;
            try {
                sliderBlue = read(context, "slider-blue");
                sliderPurple = framePurpleSliderArt(read(context, "slider-purple"));
                sliderBlack = read(context, "slider-black");
            } catch (RuntimeException error) {
                XposedBridge.log(error);
            }
        }
        return active ? (brightness ? sliderBlue : sliderPurple) : sliderBlack;
    }

    private synchronized void load() {
        if (loaded || context == null) {
            return;
        }
        loaded = true;
        try {
            String prefix = phoneArt ? "" : "no-phone/";
            banner = read(context, prefix + "banner");
            activeTile = read(context, prefix + "tile-active");
            inactiveTile = read(context, prefix + "tile-inactive");
        } catch (RuntimeException error) {
            XposedBridge.log(error);
        }
    }

    private static Artwork framePurpleSliderArt(Artwork art) {
        if (art == null) {
            return null;
        }
        // Retain the viewport used to align the figure with the blue art, including the
        // transparent space left by the removed accessory.
        Bitmap bitmap = art.bitmap();
        Rect crop = new Rect(Math.round(bitmap.getWidth() * 0.19f),
                Math.round(bitmap.getHeight() * 0.0872f), Math.round(bitmap.getWidth() * 0.84f),
                Math.round(bitmap.getHeight() * 0.9121f));
        return new Artwork(bitmap, crop);
    }

    static Stamp addToBackdrop(View backdrop, int alpha) {
        Stamp stamp = new Stamp();
        stamp.setAlpha(alpha);
        stamp.setBounds(0, 0, backdrop.getWidth(), backdrop.getHeight());
        backdrop.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) ->
                stamp.setBounds(0, 0, right - left, bottom - top));
        backdrop.getOverlay().add(stamp);
        return stamp;
    }

    private static Artwork read(Context context, String name) {
        try (InputStream input = GlassModule.openModuleAsset(context, "art/" + name + ".png")) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 2;
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null || !bitmap.hasAlpha()) {
                return null;
            }
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            int[] row = new int[width];
            Rect content = new Rect();
            for (int y = 0; y < height; y++) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1);
                for (int x = 0; x < width; x++) {
                    if (Color.alpha(row[x]) >= 64) {
                        content.union(x, y, x + 1, y + 1);
                    }
                }
            }
            return content.isEmpty() ? null : new Artwork(bitmap, content);
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException error) {
            XposedBridge.log(error);
            return null;
        }
    }

    record Artwork(Bitmap bitmap, Rect content) {}

    static final class Stamp extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect position = new Rect();
        // Attached overlays outlive the module toggle. DecorationArt owns the loaded bitmaps.
        private WeakReference<Artwork> artwork = new WeakReference<>(null);
        private int height;
        private int right;
        private int bottom;
        private boolean centerVertically;
        private boolean centerHorizontally;
        private float relativeHeight;
        private float maxWidth;

        void configure(Artwork art, float density, int heightDp, int rightDp, int bottomDp,
                boolean centerVertically) {
            if (artwork.get() != art) artwork = new WeakReference<>(art);
            height = Math.round(heightDp * density);
            right = Math.round(rightDp * density);
            bottom = Math.round(bottomDp * density);
            this.centerVertically = centerVertically;
            centerHorizontally = false;
            relativeHeight = 0;
            invalidateSelf();
        }

        void configurePanel(Artwork art, float heightFraction, float widthFraction, int rightPx,
                boolean centered) {
            if (artwork.get() != art) artwork = new WeakReference<>(art);
            relativeHeight = heightFraction;
            maxWidth = widthFraction;
            right = rightPx;
            centerVertically = true;
            centerHorizontally = centered;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Artwork art = artwork.get();
            Rect bounds = getBounds();
            if (!isVisible() || art == null || bounds.isEmpty()) {
                return;
            }
            float aspect = (float) art.content().width() / art.content().height();
            int drawHeight = relativeHeight > 0 ? Math.round(Math.min(bounds.height() * relativeHeight,
                    bounds.width() * maxWidth / aspect)) : height;
            int width = Math.round(drawHeight * aspect);
            int x = centerHorizontally ? bounds.centerX() + width / 2 : bounds.right - right;
            int y = centerVertically ? bounds.centerY() + drawHeight / 2 : bounds.bottom - bottom;
            position.set(x - width, y - drawHeight, x, y);
            int save = canvas.save();
            try {
                if (canvas.clipRect(bounds)) {
                    canvas.drawBitmap(art.bitmap(), art.content(), position, paint);
                }
            } finally {
                canvas.restoreToCount(save);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
