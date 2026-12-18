package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Shader;

import java.lang.reflect.Method;

import dalvik.system.PathClassLoader;

final class LandscapeWallpaper {
    private static final int BANDS = 12;
    private final Rect area = new Rect();
    private final Rect crop = new Rect();
    private final Paint picture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint feather = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix fitMatrix = new Matrix();
    private static final int[] FEATHER_COLORS = {Color.TRANSPARENT, Color.BLACK, Color.TRANSPARENT};
    private static final float[] FEATHER_STOPS = {0f, .5f, 1f};
    private Bitmap sampled;
    private Bitmap[] edges;
    private Bitmap softened;
    private BitmapShader mirror;
    private Palette palette;
    private boolean triedPalette;

    void draw(Canvas canvas, Bitmap image, Rect viewport, Paint paint, boolean immersive,
            float eyeX, float eyeY) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (immersive) {
            float centeredWidth = 2 * width * Math.min(eyeX, 1 - eyeX);
            float centeredHeight = 2 * height * Math.min(eyeY, 1 - eyeY);
            float scale = Math.max(viewport.width() / centeredWidth, viewport.height() / centeredHeight);
            int visibleWidth = Math.min(width, Math.max(1, Math.round(viewport.width() / scale)));
            int visibleHeight = Math.min(height, Math.max(1, Math.round(viewport.height() / scale)));
            int left = clamp(Math.round(width * eyeX - visibleWidth / 2f), width - visibleWidth);
            int top = clamp(Math.round(height * eyeY - visibleHeight / 2f), height - visibleHeight);
            crop.set(left, top, left + visibleWidth, top + visibleHeight);
            canvas.drawBitmap(image, crop, viewport, paint);
            return;
        }

        float scale = Math.min((float) viewport.width() / width, (float) viewport.height() / height);
        int fitWidth = Math.min(viewport.width(), Math.max(1, Math.round(width * scale)));
        int fitHeight = Math.min(viewport.height(), Math.max(1, Math.round(height * scale)));
        int left = viewport.left + (viewport.width() - fitWidth) / 2;
        int top = viewport.top + (viewport.height() - fitHeight) / 2;
        int right = left + fitWidth;
        int bottom = top + fitHeight;
        if (fitWidth == viewport.width() && fitHeight == viewport.height()) {
            canvas.drawBitmap(image, null, viewport, paint);
            return;
        }
        if (sampled != image) {
            sampled = image;
            edges = new Bitmap[4];
            softened = Bitmap.createScaledBitmap(image, Math.max(1, width / 20),
                    Math.max(1, height / 20), true);
            mirror = new BitmapShader(softened, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
        }
        int layer = paint.getAlpha() == 255 && paint.getColorFilter() == null ? canvas.save()
                : canvas.saveLayer(viewport.left, viewport.top, viewport.right, viewport.bottom, paint);
        try {
            drawEdge(canvas, image, picture, 0, viewport.left, viewport.top, left, viewport.bottom);
            drawEdge(canvas, image, picture, 1, right, viewport.top, viewport.right, viewport.bottom);
            drawEdge(canvas, image, picture, 2, left, viewport.top, right, top);
            drawEdge(canvas, image, picture, 3, left, bottom, right, viewport.bottom);
            area.set(left, top, right, bottom);
            canvas.drawBitmap(image, null, area, picture);

            fitMatrix.setScale((float) fitWidth / softened.getWidth(),
                    (float) fitHeight / softened.getHeight());
            fitMatrix.postTranslate(left, top);
            mirror.setLocalMatrix(fitMatrix);
            int widthOfBlend = Math.max(1, Math.round(Math.min(fitWidth, fitHeight) * .13f));
            blendEdge(canvas, true, left, top, bottom, left - viewport.left, widthOfBlend);
            blendEdge(canvas, true, right, top, bottom, viewport.right - right, widthOfBlend);
            blendEdge(canvas, false, top, left, right, top - viewport.top, widthOfBlend);
            blendEdge(canvas, false, bottom, left, right, viewport.bottom - bottom, widthOfBlend);
        } finally {
            canvas.restoreToCount(layer);
        }
    }

    private void blendEdge(Canvas canvas, boolean vertical, int seam, int start, int end,
            int gutter, int width) {
        int spread = Math.min(gutter, width);
        if (spread <= 0) {
            return;
        }
        int near = seam - spread;
        int far = seam + spread;
        LinearGradient mask = vertical ? new LinearGradient(near, 0, far, 0,
                FEATHER_COLORS, FEATHER_STOPS, Shader.TileMode.CLAMP)
                : new LinearGradient(0, near, 0, far, FEATHER_COLORS, FEATHER_STOPS, Shader.TileMode.CLAMP);
        feather.setShader(new ComposeShader(mirror, mask, PorterDuff.Mode.DST_IN));
        if (vertical) {
            canvas.drawRect(near, start, far, end, feather);
        } else {
            canvas.drawRect(start, near, end, far, feather);
        }
        feather.setShader(null);
    }

    private void drawEdge(Canvas canvas, Bitmap image, Paint paint, int side,
            int left, int top, int right, int bottom) {
        area.set(left, top, right, bottom);
        if (area.isEmpty()) {
            return;
        }
        if (edges[side] == null) {
            edges[side] = sample(image, side);
        }
        canvas.drawBitmap(edges[side], null, area, paint);
    }

    private Bitmap sample(Bitmap image, int side) {
        boolean vertical = side < 2;
        int length = vertical ? image.getHeight() : image.getWidth();
        int thickness = Math.max(1, (vertical ? image.getWidth() : image.getHeight()) / 14);
        int[] colors = new int[BANDS];
        for (int i = 0; i < BANDS; i++) {
            int start = Math.min(length - 1, length * i / BANDS);
            int end = Math.max(start + 1, length * (i + 1) / BANDS);
            int x = vertical ? (side == 0 ? 0 : image.getWidth() - thickness) : start;
            int y = vertical ? start : (side == 2 ? 0 : image.getHeight() - thickness);
            Bitmap band = Bitmap.createBitmap(image, x, y, vertical ? thickness : end - start,
                    vertical ? end - start : thickness);
            colors[i] = dominantColor(band);
            if (band != image) {
                band.recycle();
            }
        }
        return Bitmap.createBitmap(colors, vertical ? 1 : BANDS, vertical ? BANDS : 1,
                Bitmap.Config.ARGB_8888);
    }

    private int dominantColor(Bitmap region) {
        if (!triedPalette) {
            triedPalette = true;
            try {
                // This is the same unfiltered Palette pipeline used by ColorOS BitmapColorUtilsKt.
                ClassLoader loader = new PathClassLoader("/product/priv-app/Wallpapers/Wallpapers.apk",
                        Bitmap.class.getClassLoader());
                Class<?> type = loader.loadClass("androidx.palette.graphics.Palette");
                Method from = type.getMethod("from", Bitmap.class);
                Class<?> builder = from.getReturnType();
                palette = new Palette(from, builder.getMethod("clearFilters"), builder.getMethod("generate"),
                        type.getMethod("getDominantColor", int.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                // Use local edge samples if the firmware Palette cannot be loaded.
            }
        }
        int fallback = region.getPixel(region.getWidth() / 2, region.getHeight() / 2) | 0xff000000;
        if (palette != null) {
            try {
                Object builder = palette.from().invoke(null, region);
                palette.clear().invoke(builder);
                return (int) palette.dominant().invoke(palette.generate().invoke(builder), fallback);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                palette = null;
            }
        }
        int[] histogram = new int[512];
        int best = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int color = region.getPixel(region.getWidth() * (2 * x + 1) / 16,
                        region.getHeight() * (2 * y + 1) / 16);
                int bucket = ((color >>> 21) & 7) << 6 | ((color >>> 13) & 7) << 3 | (color >>> 5) & 7;
                if (++histogram[bucket] > best) {
                    best = histogram[bucket];
                    fallback = color | 0xff000000;
                }
            }
        }
        return fallback;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }

    private record Palette(Method from, Method clear, Method generate, Method dominant) {}
}
