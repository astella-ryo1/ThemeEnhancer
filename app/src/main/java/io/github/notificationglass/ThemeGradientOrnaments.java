package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/**
 * Replaces baked-in snowflake ornaments on 「主题色渐变」 (Theme-Color Gradient) surfaces
 * with variant-matched motifs while keeping exact position, bounding size, and opacity:
 * - Snow (0) / Other / Custom: keep original snowflake untouched
 * - Aurora (1): 4-point celestial star
 * - Violet (2): delicate twin-wing butterfly
 */
final class ThemeGradientOrnaments {
    static final int ORNAMENT_SNOWFLAKE = 0;
    static final int ORNAMENT_STAR = 1;
    static final int ORNAMENT_BUTTERFLY = 2;

    static final class Spot {
        final float cx;
        final float cy;
        final float width;
        final float height;
        final float peakAlpha;
        final int maxOrigAlpha;
        final int minX;
        final int minY;
        final int maxX;
        final int maxY;
        final float rx;
        final float ry;

        Spot(float cx, float cy, float width, float height, float peakAlpha, int maxOrigAlpha,
                int minX, int minY, int maxX, int maxY, float rx, float ry) {
            this.cx = cx;
            this.cy = cy;
            this.width = width;
            this.height = height;
            this.peakAlpha = peakAlpha;
            this.maxOrigAlpha = maxOrigAlpha;
            this.minX = minX;
            this.minY = minY;
            this.maxX = maxX;
            this.maxY = maxY;
            this.rx = rx;
            this.ry = ry;
        }
    }

    static final class BaseBackdropPlan {
        final int width;
        final int height;
        final int[] rawPixels;
        final int[] cleanPixels;
        final List<Spot> spots;

        BaseBackdropPlan(int width, int height, int[] rawPixels, int[] cleanPixels, List<Spot> spots) {
            this.width = width;
            this.height = height;
            this.rawPixels = rawPixels;
            this.cleanPixels = cleanPixels;
            this.spots = spots;
        }
    }

    static final class StrippedTile {
        final Bitmap cleanBitmap;
        final List<Spot> spots;
        final int origWidth;
        final int origHeight;

        StrippedTile(Bitmap cleanBitmap, List<Spot> spots, int origWidth, int origHeight) {
            this.cleanBitmap = cleanBitmap;
            this.spots = spots;
            this.origWidth = origWidth;
            this.origHeight = origHeight;
        }
    }

    private ThemeGradientOrnaments() {}

    /**
     * Detects and cleanly inpaints snowflakes directly on the raw unreshaped tile bitmap so
     * ThemeBackgrounds.reshapeNativeTile() can reshape the snowflake-free gradient without
     * hollowing or fragmenting snowflakes, followed by crisp vector stamping via stampSpotsOnTile().
     */
    static StrippedTile stripTileSnowflakes(Bitmap source) {
        if (source == null || source.isRecycled()) {
            return null;
        }
        int w = source.getWidth();
        int h = source.getHeight();
        if (w < 24 || h < 24) {
            return null;
        }
        int[] pixels = new int[w * h];
        source.getPixels(pixels, 0, w, 0, 0, w, h);
        List<Spot> spots = detectSpots(pixels, w, h, false, false);
        if (spots.isEmpty()) {
            return null;
        }
        inpaintSpots(pixels, w, h, spots, false);
        Bitmap clean = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        clean.setDensity(source.getDensity());
        clean.setPixels(pixels, 0, w, 0, 0, w, h);
        return new StrippedTile(clean, spots, w, h);
    }

    /**
     * Stamps pre-detected spots onto a reshaped tile bitmap (scaling coordinates cleanly when
     * reshapeNativeTile upscaled small tiles) while preserving target opacity bounds.
     */
    static Bitmap stampSpotsOnTile(
            Bitmap target, List<Spot> rawSpots, int origW, int origH, int ornament, float alphaScale) {
        if (target == null || target.isRecycled() || rawSpots == null || rawSpots.isEmpty()
                || ornament == ORNAMENT_SNOWFLAKE || alphaScale <= 0.005f) {
            return target;
        }
        int tw = target.getWidth();
        int th = target.getHeight();
        if (tw < 8 || th < 8 || origW <= 0 || origH <= 0) {
            return target;
        }
        float sx = tw / (float) origW;
        float sy = th / (float) origH;
        float sAvg = 0.5f * (sx + sy);
        float aScale = Math.max(0.01f, Math.min(1f, alphaScale));
        List<Spot> scaled = new ArrayList<>(rawSpots.size());
        for (Spot s : rawSpots) {
            float cx = s.cx * sx;
            float cy = s.cy * sy;
            float sw = s.width * sx;
            float sh = s.height * sy;
            float rx = s.rx * sAvg;
            float ry = s.ry * sAvg;
            int minX = Math.max(0, (int) Math.floor(cx - rx));
            int minY = Math.max(0, (int) Math.floor(cy - ry));
            int maxX = Math.min(tw - 1, (int) Math.ceil(cx + rx));
            int maxY = Math.min(th - 1, (int) Math.ceil(cy + ry));
            int capA = clampByte(Math.round(s.maxOrigAlpha * aScale));
            scaled.add(new Spot(cx, cy, sw, sh, s.peakAlpha * aScale, capA, minX, minY, maxX, maxY, rx, ry));
        }
        int[] pixels = new int[tw * th];
        target.getPixels(pixels, 0, tw, 0, 0, tw, th);
        stampOrnaments(pixels, tw, th, scaled, ornament, null);
        Bitmap out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
        out.setDensity(target.getDensity());
        out.setPixels(pixels, 0, tw, 0, 0, tw, th);
        return out;
    }

    /**
     * Renders pre-detected tile spots directly onto a transparent cropped overlay canvas
     * (used for Ongoing Notification gradient ornament overlays without high-pass fragmentation).
     */
    static Bitmap renderIsolatedOrnaments(
            int width, int height, int density, List<Spot> rawSpots, int offsetX, int offsetY, int ornament) {
        if (width < 4 || height < 4 || rawSpots == null || rawSpots.isEmpty()
                || ornament == ORNAMENT_SNOWFLAKE) {
            return null;
        }
        List<Spot> shifted = new ArrayList<>(rawSpots.size());
        for (Spot s : rawSpots) {
            float cx = s.cx + offsetX;
            float cy = s.cy + offsetY;
            if (cx < -s.rx || cy < -s.ry || cx > width + s.rx || cy > height + s.ry) {
                continue;
            }
            shifted.add(new Spot(
                    cx, cy, s.width, s.height, s.peakAlpha, s.maxOrigAlpha,
                    Math.max(0, s.minX + offsetX), Math.max(0, s.minY + offsetY),
                    Math.min(width - 1, s.maxX + offsetX), Math.min(height - 1, s.maxY + offsetY),
                    s.rx, s.ry));
        }
        if (shifted.isEmpty()) {
            return null;
        }
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        if (density > 0) {
            out.setDensity(density);
        }
        Canvas canvas = new Canvas(out);
        drawOrnamentsOnCanvas(canvas, width, height, shifted, ornament);
        return out;
    }

    /**
     * Replaces a standalone single-snowflake lockscreen sprite (e.g. UMj9otW2.png, cfKFEuvK.png)
     * with ONE variant-matched Star or Butterfly matching its exact canvas size, center, diameter,
     * soft outer glow, and opacity.
     */
    static Bitmap replaceOnSingleSnowflakeSprite(Bitmap source, int ornament) {
        if (source == null || source.isRecycled() || ornament == ORNAMENT_SNOWFLAKE) {
            return source;
        }
        Bitmap readable = source.getConfig() == Bitmap.Config.HARDWARE
                ? source.copy(Bitmap.Config.ARGB_8888, false)
                : source;
        if (readable == null) {
            return source;
        }
        int w = readable.getWidth();
        int h = readable.getHeight();
        if (w < 8 || h < 8) {
            if (readable != source) {
                readable.recycle();
            }
            return source;
        }
        int[] pixels = new int[w * h];
        try {
            readable.getPixels(pixels, 0, w, 0, 0, w, h);
        } finally {
            if (readable != source) {
                readable.recycle();
            }
        }
        int peakA = 0;
        for (int c : pixels) {
            int a = (c >>> 24) & 0xff;
            if (a > peakA) {
                peakA = a;
            }
        }
        if (peakA < 24) {
            return source;
        }
        int coreThresh = Math.max(24, Math.min(96, peakA / 2));
        int minX = w, minY = h, maxX = -1, maxY = -1;
        double sumX = 0, sumY = 0, sumW = 0;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int a = (pixels[row + x] >>> 24) & 0xff;
                if (a >= coreThresh) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    sumX += (x + 0.5) * a;
                    sumY += (y + 0.5) * a;
                    sumW += a;
                }
            }
        }
        if (maxX < minX || maxY < minY || sumW <= 0) {
            return source;
        }
        float cx = (float) (sumX / sumW);
        float cy = (float) (sumY / sumW);
        float coreW = maxX - minX + 1;
        float coreH = maxY - minY + 1;
        float maxFit = Math.min(w, h) * 0.90f;
        float diameter = Math.min(maxFit, Math.max(6f, 0.5f * (coreW + coreH) * 1.06f));
        float alphaF = Math.max(0.45f, Math.min(0.98f, peakA / 255f));

        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setDensity(source.getDensity());
        Canvas canvas = new Canvas(out);
        int alpha = clampByte(Math.round(alphaF * 255f));
        int seed = Math.abs(w * 31 + h);

        // Subtle white halo matching original standalone snowflake sprite glow.
        if (diameter >= 14f) {
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.FILL);
            glow.setMaskFilter(new android.graphics.BlurMaskFilter(
                    Math.max(1.2f, diameter * 0.10f), android.graphics.BlurMaskFilter.Blur.NORMAL));
            int glowAlpha = clampByte(Math.round(alpha * 0.42f));
            if (ornament == ORNAMENT_STAR) {
                drawAuroraStar(canvas, glow, cx, cy, diameter * 0.96f, glowAlpha, seed);
            } else if (ornament == ORNAMENT_BUTTERFLY) {
                drawVioletButterfly(canvas, glow, cx, cy, diameter * 0.96f, glowAlpha, true, seed);
            }
        }

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        if (ornament == ORNAMENT_STAR) {
            drawAuroraStar(canvas, paint, cx, cy, diameter, alpha, seed);
        } else if (ornament == ORNAMENT_BUTTERFLY) {
            drawVioletButterfly(canvas, paint, cx, cy, diameter, alpha, true, seed);
        }
        return out;
    }

    /**
     * Replaces snowflakes on a pure gradient tile/slider/media/device-card bitmap.
     * Returns the original bitmap unchanged when ornament is ORNAMENT_SNOWFLAKE or no snowflakes exist.
     */
    /**
     * Applies both ornament variant (snowflake / star / butterfly) and strength (0..100%)
     * to a raw tile bitmap. Strength 0 strips ornaments cleanly; strength 1..99 fades them.
     */
    static Bitmap applyOrnamentStrengthOnTile(Bitmap source, int ornament, int strengthPct) {
        if (source == null || source.isRecycled()) {
            return source;
        }
        int strength = Math.max(0, Math.min(100, strengthPct));
        if (strength >= 100 && ornament == ORNAMENT_SNOWFLAKE) {
            return source;
        }
        StrippedTile stripped = stripTileSnowflakes(source);
        if (stripped == null) {
            return source;
        }
        if (strength <= 0) {
            return stripped.cleanBitmap;
        }
        float scale = strength / 100f;
        if (ornament != ORNAMENT_SNOWFLAKE) {
            return stampSpotsOnTile(stripped.cleanBitmap, stripped.spots,
                    stripped.origWidth, stripped.origHeight, ornament, scale);
        }
        return blendRawSnowflakes(source, stripped.cleanBitmap, scale);
    }

    static Bitmap blendRawSnowflakes(Bitmap raw, Bitmap clean, float rawWeight) {
        if (raw == null || clean == null || raw.getWidth() != clean.getWidth()
                || raw.getHeight() != clean.getHeight()) {
            return clean != null ? clean : raw;
        }
        float w = Math.max(0f, Math.min(1f, rawWeight));
        if (w <= 0.005f) {
            return clean;
        }
        if (w >= 0.995f) {
            return raw;
        }
        int width = raw.getWidth();
        int height = raw.getHeight();
        int count = width * height;
        int[] rawPx = new int[count];
        int[] cleanPx = new int[count];
        raw.getPixels(rawPx, 0, width, 0, 0, width, height);
        clean.getPixels(cleanPx, 0, width, 0, 0, width, height);
        float inv = 1f - w;
        for (int i = 0; i < count; i++) {
            int rp = rawPx[i];
            int cp = cleanPx[i];
            if (rp == cp) {
                continue;
            }
            int a = clampByte(Math.round(((rp >>> 24) & 0xff) * w + ((cp >>> 24) & 0xff) * inv));
            int r = clampByte(Math.round(((rp >>> 16) & 0xff) * w + ((cp >>> 16) & 0xff) * inv));
            int g = clampByte(Math.round(((rp >>> 8) & 0xff) * w + ((cp >>> 8) & 0xff) * inv));
            int b = clampByte(Math.round((rp & 0xff) * w + (cp & 0xff) * inv));
            cleanPx[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        out.setDensity(raw.getDensity());
        out.setPixels(cleanPx, 0, width, 0, 0, width, height);
        return out;
    }

    static boolean applyOrnamentStrengthOnPureSurface(
            int[] pixels, int w, int h, int ornament, int strengthPct, boolean allowCenterCircle) {
        int strength = Math.max(0, Math.min(100, strengthPct));
        if (pixels == null || w < 24 || h < 24 || (ornament == ORNAMENT_SNOWFLAKE && strength >= 100)) {
            return false;
        }
        List<Spot> spots = detectSpots(pixels, w, h, false, allowCenterCircle);
        if (spots.isEmpty()) {
            return false;
        }
        int[] rawCopy = (ornament == ORNAMENT_SNOWFLAKE && strength > 0) ? pixels.clone() : null;
        inpaintSpots(pixels, w, h, spots, false);
        if (strength <= 0) {
            return true;
        }
        float scale = strength / 100f;
        if (ornament == ORNAMENT_SNOWFLAKE && rawCopy != null) {
            float inv = 1f - scale;
            for (int i = 0; i < pixels.length; i++) {
                int rp = rawCopy[i];
                int cp = pixels[i];
                if (rp == cp) {
                    continue;
                }
                int a = clampByte(Math.round(((rp >>> 24) & 0xff) * scale + ((cp >>> 24) & 0xff) * inv));
                int r = clampByte(Math.round(((rp >>> 16) & 0xff) * scale + ((cp >>> 16) & 0xff) * inv));
                int g = clampByte(Math.round(((rp >>> 8) & 0xff) * scale + ((cp >>> 8) & 0xff) * inv));
                int b = clampByte(Math.round((rp & 0xff) * scale + (cp & 0xff) * inv));
                pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
            }
            return true;
        }
        List<Spot> scaled = scaleSpotsAlpha(spots, scale);
        stampOrnaments(pixels, w, h, scaled, ornament, null);
        return true;
    }

    static boolean applyOrnamentStrengthOnAppIcon(
            int[] pixels, int w, int h, BaseBackdropPlan plan, int ornament, int strengthPct) {
        int strength = Math.max(0, Math.min(100, strengthPct));
        if (pixels == null || plan == null || plan.width != w || plan.height != h
                || plan.spots.isEmpty() || (ornament == ORNAMENT_SNOWFLAKE && strength >= 100)) {
            return false;
        }
        int[] rawCopy = (ornament == ORNAMENT_SNOWFLAKE && strength > 0) ? pixels.clone() : null;
        boolean[] allowedMask = new boolean[w * h];
        List<Spot> activeSpots = new ArrayList<>(plan.spots.size());
        for (Spot spot : plan.spots) {
            int total = 0;
            int matched = 0;
            for (int y = spot.minY; y <= spot.maxY; y++) {
                int row = y * w;
                for (int x = spot.minX; x <= spot.maxX; x++) {
                    if (!inSpotDisc(spot, x, y)) {
                        continue;
                    }
                    int idx = row + x;
                    int bc = plan.rawPixels[idx];
                    if (((bc >>> 24) & 0xff) < 16) {
                        continue;
                    }
                    total++;
                    if (maxChannelDiff(pixels[idx], bc) <= 44) {
                        matched++;
                        allowedMask[idx] = true;
                        pixels[idx] = plan.cleanPixels[idx];
                    }
                }
            }
            if (total > 0 && matched >= total * 0.40f) {
                activeSpots.add(spot);
            }
        }
        if (activeSpots.isEmpty()) {
            return false;
        }
        if (strength <= 0) {
            return true;
        }
        float scale = strength / 100f;
        if (ornament == ORNAMENT_SNOWFLAKE && rawCopy != null) {
            float inv = 1f - scale;
            for (int i = 0; i < pixels.length; i++) {
                if (!allowedMask[i]) {
                    continue;
                }
                int rp = rawCopy[i];
                int cp = pixels[i];
                if (rp == cp) {
                    continue;
                }
                int a = clampByte(Math.round(((rp >>> 24) & 0xff) * scale + ((cp >>> 24) & 0xff) * inv));
                int r = clampByte(Math.round(((rp >>> 16) & 0xff) * scale + ((cp >>> 16) & 0xff) * inv));
                int g = clampByte(Math.round(((rp >>> 8) & 0xff) * scale + ((cp >>> 8) & 0xff) * inv));
                int b = clampByte(Math.round((rp & 0xff) * scale + (cp & 0xff) * inv));
                pixels[i] = (a << 24) | (r << 16) | (g << 8) | b;
            }
            return true;
        }
        stampOrnaments(pixels, w, h, scaleSpotsAlpha(activeSpots, scale), ornament, allowedMask);
        return true;
    }

    private static List<Spot> scaleSpotsAlpha(List<Spot> spots, float scale) {
        if (scale >= 0.995f) {
            return spots;
        }
        List<Spot> out = new ArrayList<>(spots.size());
        for (Spot s : spots) {
            out.add(new Spot(s.cx, s.cy, s.width, s.height, s.peakAlpha * scale,
                    clampByte(Math.round(s.maxOrigAlpha * scale)),
                    s.minX, s.minY, s.maxX, s.maxY, s.rx, s.ry));
        }
        return out;
    }

    static Bitmap replaceOnTileBitmap(Bitmap source, int ornament) {
        if (source == null || source.isRecycled() || ornament == ORNAMENT_SNOWFLAKE) {
            return source;
        }
        int w = source.getWidth();
        int h = source.getHeight();
        if (w < 24 || h < 24) {
            return source;
        }
        int[] pixels = new int[w * h];
        source.getPixels(pixels, 0, w, 0, 0, w, h);
        if (!replaceOnPureSurface(pixels, w, h, ornament, false)) {
            return source;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setDensity(source.getDensity());
        out.setPixels(pixels, 0, w, 0, 0, w, h);
        return out;
    }

    /**
     * Replaces snowflakes in-place on a pure gradient surface (QS tiles, sliders, media cards,
     * icon/folder backdrops, fancy clock/calendar backgrounds).
     */
    static boolean replaceOnPureSurface(int[] pixels, int w, int h, int ornament, boolean allowCenterCircle) {
        if (pixels == null || ornament == ORNAMENT_SNOWFLAKE || w < 24 || h < 24) {
            return false;
        }
        List<Spot> spots = detectSpots(pixels, w, h, false, allowCenterCircle);
        if (spots.isEmpty()) {
            return false;
        }
        inpaintSpots(pixels, w, h, spots, false);
        stampOrnaments(pixels, w, h, spots, ornament, null);
        return true;
    }

    /**
     * Precomputes snowflake spots and clean inpainted base pixels for new_iphone_style_bg.png
     * so all app icons sharing that backdrop can swap ornaments cleanly with foreground occlusion.
     */
    static BaseBackdropPlan buildBaseBackdropPlan(int[] rawBasePixels, int w, int h) {
        if (rawBasePixels == null || w < 24 || h < 24) {
            return null;
        }
        int[] clean = rawBasePixels.clone();
        List<Spot> spots = detectSpots(clean, w, h, false, false);
        if (!spots.isEmpty()) {
            inpaintSpots(clean, w, h, spots, false);
        }
        return new BaseBackdropPlan(w, h, rawBasePixels, clean, spots);
    }

    /**
     * Replaces backdrop snowflakes on an app icon that sits on top of new_iphone_style_bg.png,
     * preserving any overlapping foreground glyphs/mascots pixel-accurately.
     */
    static boolean replaceOnAppIcon(int[] pixels, int w, int h, BaseBackdropPlan plan, int ornament) {
        if (pixels == null || ornament == ORNAMENT_SNOWFLAKE || plan == null
                || plan.width != w || plan.height != h || plan.spots.isEmpty()) {
            return false;
        }
        boolean[] allowedMask = new boolean[w * h];
        List<Spot> activeSpots = new ArrayList<>(plan.spots.size());
        for (Spot spot : plan.spots) {
            int total = 0;
            int matched = 0;
            for (int y = spot.minY; y <= spot.maxY; y++) {
                int row = y * w;
                for (int x = spot.minX; x <= spot.maxX; x++) {
                    if (!inSpotDisc(spot, x, y)) {
                        continue;
                    }
                    int idx = row + x;
                    int bc = plan.rawPixels[idx];
                    if (((bc >>> 24) & 0xff) < 16) {
                        continue;
                    }
                    total++;
                    if (maxChannelDiff(pixels[idx], bc) <= 44) {
                        matched++;
                        allowedMask[idx] = true;
                        pixels[idx] = plan.cleanPixels[idx];
                    }
                }
            }
            if (total > 0 && matched >= total * 0.40f) {
                activeSpots.add(spot);
            }
        }
        if (activeSpots.isEmpty()) {
            return false;
        }
        stampOrnaments(pixels, w, h, activeSpots, ornament, allowedMask);
        return true;
    }

    /**
     * Replaces corner snowflakes on composite lockscreen widget PNGs (e.g. WeChat, QQ, Theme, Weather)
     * strictly inside the corner perimeter of their blue-purple gradient body while leaving mascots
     * and text labels completely untouched.
     */
    static boolean replaceOnCompositeLockWidget(int[] pixels, int w, int h, int ornament) {
        if (pixels == null || ornament == ORNAMENT_SNOWFLAKE || w < 48 || h < 48) {
            return false;
        }
        List<Spot> spots = detectSpots(pixels, w, h, true, false);
        if (spots.isEmpty()) {
            return false;
        }
        inpaintSpots(pixels, w, h, spots, true);
        stampOrnaments(pixels, w, h, spots, ornament, null);
        return true;
    }

    /**
     * Replaces isolated white snowflakes on a transparent overlay bitmap (such as
     * ThemeBackgrounds' ongoingSnowflakes layer for Ongoing Notification gradient backgrounds).
     */
    static Bitmap replaceOnIsolatedOverlay(Bitmap snowOverlay, int ornament) {
        if (snowOverlay == null || snowOverlay.isRecycled() || ornament == ORNAMENT_SNOWFLAKE) {
            return snowOverlay;
        }
        int w = snowOverlay.getWidth();
        int h = snowOverlay.getHeight();
        if (w < 8 || h < 8) {
            return snowOverlay;
        }
        int[] pixels = new int[w * h];
        snowOverlay.getPixels(pixels, 0, w, 0, 0, w, h);
        List<Spot> spots = detectTransparentOverlaySpots(pixels, w, h);
        if (spots.isEmpty()) {
            return snowOverlay;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setDensity(snowOverlay.getDensity());
        Canvas canvas = new Canvas(out);
        drawOrnamentsOnCanvas(canvas, w, h, spots, ornament);
        return out;
    }

    private static List<Spot> detectTransparentOverlaySpots(int[] pixels, int w, int h) {
        int count = w * h;
        boolean[] mask = new boolean[count];
        for (int i = 0; i < count; i++) {
            if (Color.alpha(pixels[i]) >= 16) {
                mask[i] = true;
            }
        }
        int minSide = Math.min(w, h);
        int closeR = Math.max(2, Math.min(6, Math.round(minSide * 0.022f)));
        boolean[] grouped = dilateBox(mask, w, h, closeR);
        boolean[] visited = new boolean[count];
        int[] queue = new int[count];
        List<Spot> spots = new ArrayList<>();
        for (int start = 0; start < count; start++) {
            if (!grouped[start] || visited[start]) {
                continue;
            }
            int qh = 0, qt = 0;
            visited[start] = true;
            queue[qt++] = start;
            int minX = w, minY = h, maxX = -1, maxY = -1;
            double sumX = 0, sumY = 0, sumW = 0;
            int peakA = 0;
            int realPx = 0;
            while (qh < qt) {
                int idx = queue[qh++];
                int x = idx % w;
                int y = idx / w;
                if (mask[idx]) {
                    realPx++;
                    int a = Color.alpha(pixels[idx]);
                    if (a > peakA) peakA = a;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    sumX += (x + 0.5) * a;
                    sumY += (y + 0.5) * a;
                    sumW += a;
                }
                for (int ny = Math.max(0, y - 1); ny <= Math.min(h - 1, y + 1); ny++) {
                    int nr = ny * w;
                    for (int nx = Math.max(0, x - 1); nx <= Math.min(w - 1, x + 1); nx++) {
                        int ni = nr + nx;
                        if (grouped[ni] && !visited[ni]) {
                            visited[ni] = true;
                            queue[qt++] = ni;
                        }
                    }
                }
            }
            if (maxX >= minX && maxY >= minY) {
                int cw = maxX - minX + 1;
                int ch = maxY - minY + 1;
                if (realPx >= 12 && cw >= 4 && ch >= 4 && sumW > 0) {
                    float cx = (float) (sumX / sumW);
                    float cy = (float) (sumY / sumW);
                    float alpha = Math.max(0.32f, Math.min(0.96f, peakA / 255f));
                    float r = Math.max(cw, ch) * 0.5f;
                    spots.add(new Spot(cx, cy, cw, ch, alpha, peakA, minX, minY, maxX, maxY, r, r));
                }
            }
        }
        return spots;
    }

    private static boolean[] dilateBox(boolean[] src, int w, int h, int r) {
        if (r <= 0) {
            return src;
        }
        int count = w * h;
        boolean[] horiz = new boolean[count];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int last = -r - 1;
            for (int x = 0; x < w; x++) {
                if (src[row + x]) {
                    last = x;
                }
                if (x - last <= r) {
                    horiz[row + x] = true;
                }
            }
            last = w + r;
            for (int x = w - 1; x >= 0; x--) {
                if (src[row + x]) {
                    last = x;
                }
                if (last - x <= r) {
                    horiz[row + x] = true;
                }
            }
        }
        boolean[] out = new boolean[count];
        for (int x = 0; x < w; x++) {
            int last = -r - 1;
            for (int y = 0; y < h; y++) {
                if (horiz[y * w + x]) {
                    last = y;
                }
                if (y - last <= r) {
                    out[y * w + x] = true;
                }
            }
            last = h + r;
            for (int y = h - 1; y >= 0; y--) {
                if (horiz[y * w + x]) {
                    last = y;
                }
                if (last - y <= r) {
                    out[y * w + x] = true;
                }
            }
        }
        return out;
    }

    private static final class RawCluster {
        int minX, minY, maxX, maxY;
        int realPx;
        double sumX, sumY, sumW;
        float maxExcess;
        float sumPeakNorm;
        int peakSamples;
        int maxOrigA;
        boolean merged;

        RawCluster(int minX, int minY, int maxX, int maxY, int realPx,
                double sumX, double sumY, double sumW, float maxExcess,
                float sumPeakNorm, int peakSamples, int maxOrigA) {
            this.minX = minX;
            this.minY = minY;
            this.maxX = maxX;
            this.maxY = maxY;
            this.realPx = realPx;
            this.sumX = sumX;
            this.sumY = sumY;
            this.sumW = sumW;
            this.maxExcess = maxExcess;
            this.sumPeakNorm = sumPeakNorm;
            this.peakSamples = peakSamples;
            this.maxOrigA = maxOrigA;
        }
    }

    private static List<Spot> detectSpots(
            int[] pixels, int w, int h, boolean compositeWidget, boolean allowCenterCircle) {
        List<Spot> result = new ArrayList<>();
        int count = w * h;

        // 1. Find the opaque colored gradient body bounding box (ignoring text labels outside the bubble).
        int bodyMinX = w, bodyMinY = h, bodyMaxX = -1, bodyMaxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int c = pixels[row + x];
                if (((c >>> 24) & 0xff) < 48) {
                    continue;
                }
                if (compositeWidget && !isColoredGradientPixel(c)) {
                    continue;
                }
                if (x < bodyMinX) bodyMinX = x;
                if (x > bodyMaxX) bodyMaxX = x;
                if (y < bodyMinY) bodyMinY = y;
                if (y > bodyMaxY) bodyMaxY = y;
            }
        }
        if (bodyMaxX - bodyMinX < 20 || bodyMaxY - bodyMinY < 20) {
            return result;
        }
        // For square lockscreen shortcut sprites with a text label below the icon bubble (e.g. 121x163),
        // restrict the body vertically to the top square glass bubble so v-coordinates never skew.
        int bw = bodyMaxX - bodyMinX + 1;
        int bh = bodyMaxY - bodyMinY + 1;
        if (compositeWidget && bh > bw * 1.15f) {
            bodyMaxY = Math.min(bodyMaxY, bodyMinY + bw - 1);
            bh = bodyMaxY - bodyMinY + 1;
        }
        int minSide = Math.min(bw, bh);
        float pxScale = minSide / 168f;

        // 2. Compute opaque pixel mask + luma + integral images for O(w*h) smooth interior blur.
        boolean[] valid = new boolean[count];
        float[] lum = new float[count];
        int stride = w + 1;
        double[] lumSum = new double[(h + 1) * stride];
        int[] cntSum = new int[(h + 1) * stride];

        int rimInset = minSide <= 90 ? 1 : Math.max(2, Math.round(3.0f * pxScale));
        for (int y = 0; y < h; y++) {
            int row = y * w;
            double rowLum = 0;
            int rowCnt = 0;
            int sRow = (y + 1) * stride;
            int prevRow = y * stride;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                int c = pixels[idx];
                if (((c >>> 24) & 0xff) >= 70 && x >= bodyMinX + rimInset && x <= bodyMaxX - rimInset
                        && y >= bodyMinY + rimInset && y <= bodyMaxY - rimInset
                        && isInsideOpaqueBody(pixels, w, h, x, y, rimInset)) {
                    valid[idx] = true;
                    float l = 0.299f * ((c >>> 16) & 0xff)
                            + 0.587f * ((c >>> 8) & 0xff)
                            + 0.114f * (c & 0xff);
                    lum[idx] = l;
                    rowLum += l;
                    rowCnt++;
                }
                lumSum[sRow + x + 1] = lumSum[prevRow + x + 1] + rowLum;
                cntSum[sRow + x + 1] = cntSum[prevRow + x + 1] + rowCnt;
            }
        }

        // 3. Build high-pass white-detail candidate mask using O(1) integral box blur (~9.5% of minSide).
        int blurR = Math.max(6, Math.round(minSide * 0.095f));
        boolean[] cand = new boolean[count];
        float[] excessArr = new float[count];
        float[] bgLumArr = new float[count];
        for (int y = bodyMinY; y <= bodyMaxY; y++) {
            int row = y * w;
            int y0 = Math.max(0, y - blurR);
            int y1 = Math.min(h - 1, y + blurR);
            int sy0 = y0 * stride;
            int sy1 = (y1 + 1) * stride;
            for (int x = bodyMinX; x <= bodyMaxX; x++) {
                int idx = row + x;
                if (!valid[idx]) {
                    continue;
                }
                int x0 = Math.max(0, x - blurR);
                int x1 = Math.min(w - 1, x + blurR);
                int cnt = cntSum[sy1 + x1 + 1] - cntSum[sy0 + x1 + 1]
                        - cntSum[sy1 + x0] + cntSum[sy0 + x0];
                if (cnt <= 0) {
                    continue;
                }
                float meanLum = (float) ((lumSum[sy1 + x1 + 1] - lumSum[sy0 + x1 + 1]
                        - lumSum[sy1 + x0] + lumSum[sy0 + x0]) / cnt);
                float excess = lum[idx] - meanLum;
                bgLumArr[idx] = meanLum;
                excessArr[idx] = excess;
                int c = pixels[idx];
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                float sat = mx > 0 ? (mx - mn) / (float) mx : 0f;
                float minExcess = meanLum < 120f ? 6.5f : 8.5f;
                if (excess >= minExcess && lum[idx] >= 92f && sat <= 0.34f) {
                    cand[idx] = true;
                }
            }
        }

        // 4A. Pass 1: strip huge rim/halo/mascot components from raw cand[] so morphological closing
        //     only bridges disconnected arms of a hollow snowflake and never fuses into the border halo.
        float maxSpan = minSide * (minSide <= 90 ? 0.34f : 0.28f);
        int maxSnowPixels = Math.round(maxSpan * maxSpan * 0.90f);
        boolean[] visited = new boolean[count];
        int[] queue = new int[count];
        boolean[] fragMask = new boolean[count];
        for (int start = 0; start < count; start++) {
            if (!cand[start] || visited[start]) {
                continue;
            }
            int qh = 0, qt = 0;
            visited[start] = true;
            queue[qt++] = start;
            int minX = w, minY = h, maxX = -1, maxY = -1;
            while (qh < qt) {
                int idx = queue[qh++];
                int x = idx % w;
                int y = idx / w;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                for (int ny = Math.max(0, y - 1); ny <= Math.min(h - 1, y + 1); ny++) {
                    int nr = ny * w;
                    for (int nx = Math.max(0, x - 1); nx <= Math.min(w - 1, x + 1); nx++) {
                        int ni = nr + nx;
                        if (cand[ni] && !visited[ni]) {
                            visited[ni] = true;
                            queue[qt++] = ni;
                        }
                    }
                }
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            if (cw <= maxSpan && ch <= maxSpan && qt <= maxSnowPixels) {
                for (int k = 0; k < qt; k++) {
                    fragMask[queue[k]] = true;
                }
            }
        }

        // 4B. Pass 2: light morphological closing on fragMask[] to bridge tiny intra-arm gaps
        //     without ever bridging the clean gap between two distinct neighboring snowflakes.
        int closeR = Math.max(1, Math.min(3, Math.round(minSide * 0.009f)));
        boolean[] groupMask = dilateBox(fragMask, w, h, closeR);
        java.util.Arrays.fill(visited, false);
        List<RawCluster> clusters = new ArrayList<>();

        for (int start = 0; start < count; start++) {
            if (!groupMask[start] || visited[start]) {
                continue;
            }
            int qh = 0, qt = 0;
            visited[start] = true;
            queue[qt++] = start;
            int minX = w, minY = h, maxX = -1, maxY = -1;
            int realPx = 0;
            double sumX = 0, sumY = 0, sumW = 0;
            float maxExcess = 0f;
            float sumPeakNorm = 0f;
            int peakSamples = 0;
            int maxOrigA = 0;

            while (qh < qt) {
                int idx = queue[qh++];
                int x = idx % w;
                int y = idx / w;
                if (fragMask[idx]) {
                    realPx++;
                    int oa = (pixels[idx] >>> 24) & 0xff;
                    if (oa > maxOrigA) maxOrigA = oa;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    float ex = excessArr[idx];
                    if (ex > maxExcess) maxExcess = ex;
                    float denom = Math.max(28f, 255f - bgLumArr[idx]);
                    if (ex >= 12f) {
                        sumPeakNorm += Math.min(1f, ex / denom);
                        peakSamples++;
                    }
                    sumX += (x + 0.5) * ex;
                    sumY += (y + 0.5) * ex;
                    sumW += ex;
                }
                for (int ny = Math.max(0, y - 1); ny <= Math.min(h - 1, y + 1); ny++) {
                    int nr = ny * w;
                    for (int nx = Math.max(0, x - 1); nx <= Math.min(w - 1, x + 1); nx++) {
                        int ni = nr + nx;
                        if (groupMask[ni] && !visited[ni]) {
                            visited[ni] = true;
                            queue[qt++] = ni;
                        }
                    }
                }
            }
            if (realPx >= 4 && maxX >= minX && maxY >= minY) {
                clusters.add(new RawCluster(minX, minY, maxX, maxY, realPx, sumX, sumY, sumW,
                        maxExcess, sumPeakNorm, peakSamples, maxOrigA));
            }
        }

        // 4C. Pass 3: proximity merge ONLY for small disconnected arm fragments of a hollow
        //     snowflake (never merging two distinct complete neighboring snowflakes).
        float mergeGap = Math.max(4f, minSide * 0.035f);
        float fragMaxDim = minSide * 0.085f;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < clusters.size(); i++) {
                RawCluster a = clusters.get(i);
                if (a.merged) continue;
                int aw = a.maxX - a.minX + 1;
                int ah = a.maxY - a.minY + 1;
                float aDim = Math.max(aw, ah);
                for (int j = i + 1; j < clusters.size(); j++) {
                    RawCluster b = clusters.get(j);
                    if (b.merged) continue;
                    int bw2 = b.maxX - b.minX + 1;
                    int bh2 = b.maxY - b.minY + 1;
                    float bDim = Math.max(bw2, bh2);
                    // Require the smaller piece to be arm-fragment sized so two full neighboring
                    // snowflakes (e.g. big + medium top-right pair) are never merged together.
                    if (Math.min(aDim, bDim) > fragMaxDim) {
                        continue;
                    }
                    int dx = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
                    int dy = Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
                    if (Math.hypot(dx, dy) > mergeGap) {
                        continue;
                    }
                    int uMinX = Math.min(a.minX, b.minX);
                    int uMaxX = Math.max(a.maxX, b.maxX);
                    int uMinY = Math.min(a.minY, b.minY);
                    int uMaxY = Math.max(a.maxY, b.maxY);
                    int uw = uMaxX - uMinX + 1;
                    int uh = uMaxY - uMinY + 1;
                    if (uw > maxSpan || uh > maxSpan) {
                        continue;
                    }
                    float uAspect = Math.max(uw, uh) / (float) Math.max(1, Math.min(uw, uh));
                    if (uAspect > 1.55f) {
                        continue;
                    }
                    a.minX = uMinX;
                    a.maxX = uMaxX;
                    a.minY = uMinY;
                    a.maxY = uMaxY;
                    aDim = Math.max(uw, uh);
                    a.realPx += b.realPx;
                    a.sumX += b.sumX;
                    a.sumY += b.sumY;
                    a.sumW += b.sumW;
                    if (b.maxExcess > a.maxExcess) a.maxExcess = b.maxExcess;
                    a.sumPeakNorm += b.sumPeakNorm;
                    a.peakSamples += b.peakSamples;
                    if (b.maxOrigA > a.maxOrigA) a.maxOrigA = b.maxOrigA;
                    b.merged = true;
                    changed = true;
                }
            }
        }

        // 5. Filter unified clusters with strict snowflake geometry & reflection rules.
        int minCompPixels = Math.max(6, Math.round(12f * pxScale * pxScale));
        int minDim = Math.max(4, Math.round(5.0f * pxScale));

        for (RawCluster cl : clusters) {
            if (cl.merged) {
                continue;
            }
            int compSize = cl.realPx;
            int cw = cl.maxX - cl.minX + 1;
            int ch = cl.maxY - cl.minY + 1;
            if (compSize < minCompPixels || cw < minDim || ch < minDim) {
                continue;
            }
            if (cw > maxSpan || ch > maxSpan) {
                continue;
            }
            float aspect = Math.max(cw, ch) / (float) Math.max(1, Math.min(cw, ch));
            if (aspect > 1.50f) {
                continue;
            }
            float fillRatio = compSize / (float) (cw * ch);
            if (fillRatio < 0.12f || fillRatio > 0.86f) {
                continue;
            }
            float cx = cl.sumW > 0 ? (float) (cl.sumX / cl.sumW) : (cl.minX + cl.maxX + 1) * 0.5f;
            float cy = cl.sumW > 0 ? (float) (cl.sumY / cl.sumW) : (cl.minY + cl.maxY + 1) * 0.5f;
            float u = (cx - bodyMinX) / (float) Math.max(1, bw);
            float v = (cy - bodyMinY) / (float) Math.max(1, bh);

            // Strictly exclude top-left diagonal glass-window reflection zone (minSide-normalized).
            float dxTL = (cx - bodyMinX) / (float) minSide;
            float dyTL = (cy - bodyMinY) / (float) minSide;
            if (dxTL < 0.39f && dyTL < 0.39f && (dxTL + dyTL) < 0.56f) {
                continue;
            }

            if (allowCenterCircle && Math.hypot(u - 0.5f, v - 0.5f) < 0.30f) {
                continue;
            }
            if (compositeWidget) {
                boolean inTopRight = u >= 0.68f && v <= 0.34f;
                boolean inBottomLeft = u <= 0.26f && v >= 0.68f;
                if ((!inTopRight && !inBottomLeft) || aspect > 1.40f) {
                    continue;
                }
            }
            if (!verifyCleanGradientRing(pixels, w, h, cl.minX, cl.minY, cl.maxX, cl.maxY, compositeWidget)) {
                continue;
            }

            // Full enclosing disc covering 100% of snowflake arms, tips, and translucent aura.
            float padPx = Math.max(2f, 2.2f * pxScale);
            float rx = Math.max(cw, ch) * 0.54f + padPx;
            float ry = rx;
            int mMinX = Math.max(0, (int) Math.floor(cx - rx));
            int mMinY = Math.max(0, (int) Math.floor(cy - ry));
            int mMaxX = Math.min(w - 1, (int) Math.ceil(cx + rx));
            int mMaxY = Math.min(h - 1, (int) Math.ceil(cy + ry));
            float avgNorm = cl.peakSamples > 0 ? (cl.sumPeakNorm / cl.peakSamples) : (cl.maxExcess / 110f);
            float peakAlpha = Math.max(0.32f, Math.min(0.95f, avgNorm * 1.18f));
            result.add(new Spot(cx, cy, cw, ch, peakAlpha, cl.maxOrigA, mMinX, mMinY, mMaxX, mMaxY, rx, ry));
        }
        return result;
    }

    private static boolean inSpotDisc(Spot s, int x, int y) {
        float dx = (x + 0.5f - s.cx) / s.rx;
        float dy = (y + 0.5f - s.cy) / s.ry;
        return dx * dx + dy * dy <= 1.0f;
    }

    private static boolean isInsideOpaqueBody(int[] pixels, int w, int h, int x, int y, int inset) {
        if (x - inset < 0 || x + inset >= w || y - inset < 0 || y + inset >= h) {
            return false;
        }
        return ((pixels[(y - inset) * w + x] >>> 24) & 0xff) >= 50
                && ((pixels[(y + inset) * w + x] >>> 24) & 0xff) >= 50
                && ((pixels[y * w + (x - inset)] >>> 24) & 0xff) >= 50
                && ((pixels[y * w + (x + inset)] >>> 24) & 0xff) >= 50;
    }

    private static boolean isColoredGradientPixel(int c) {
        int a = (c >>> 24) & 0xff;
        if (a < 80) return false;
        int r = (c >>> 16) & 0xff;
        int g = (c >>> 8) & 0xff;
        int b = c & 0xff;
        int mx = Math.max(r, Math.max(g, b));
        int mn = Math.min(r, Math.min(g, b));
        return mx - mn >= 14 && b >= g - 8;
    }

    private static boolean verifyCleanGradientRing(
            int[] pixels, int w, int h, int minX, int minY, int maxX, int maxY, boolean requireColoredRing) {
        int ring = 3;
        int x0 = Math.max(0, minX - ring);
        int y0 = Math.max(0, minY - ring);
        int x1 = Math.min(w - 1, maxX + ring);
        int y1 = Math.min(h - 1, maxY + ring);
        int opaqueCount = 0;
        int coloredCount = 0;
        int nearWhiteCount = 0;
        int totalRing = 0;
        for (int y = y0; y <= y1; y++) {
            int row = y * w;
            for (int x = x0; x <= x1; x++) {
                if (x >= minX && x <= maxX && y >= minY && y <= maxY) {
                    continue;
                }
                totalRing++;
                int c = pixels[row + x];
                if (((c >>> 24) & 0xff) >= 70) {
                    opaqueCount++;
                    int r = (c >>> 16) & 0xff;
                    int g = (c >>> 8) & 0xff;
                    int b = c & 0xff;
                    if (r > 238 && g > 238 && b > 238) {
                        nearWhiteCount++;
                    }
                    if (isColoredGradientPixel(c)) {
                        coloredCount++;
                    }
                }
            }
        }
        if (totalRing == 0 || opaqueCount < totalRing * 0.50f) {
            return false;
        }
        if (nearWhiteCount > opaqueCount * 0.45f) {
            return false;
        }
        if (requireColoredRing && coloredCount < opaqueCount * 0.45f) {
            return false;
        }
        return true;
    }

    /**
     * Erases each detected snowflake's full enclosing disc via a 2D least-squares planar fit
     * over BOTH Alpha and RGB from the surrounding clean gradient ring (eliminating alpha ghosts).
     */
    private static void inpaintSpots(int[] pixels, int w, int h, List<Spot> spots, boolean coloredRingOnly) {
        boolean[] globalMask = new boolean[w * h];
        for (Spot s : spots) {
            for (int y = s.minY; y <= s.maxY; y++) {
                int row = y * w;
                for (int x = s.minX; x <= s.maxX; x++) {
                    if (inSpotDisc(s, x, y)) {
                        globalMask[row + x] = true;
                    }
                }
            }
        }

        int[] outCopy = pixels.clone();
        for (Spot s : spots) {
            int ringPad = Math.max(4, Math.round(s.rx * 0.35f));
            int rx0 = Math.max(0, s.minX - ringPad);
            int ry0 = Math.max(0, s.minY - ringPad);
            int rx1 = Math.min(w - 1, s.maxX + ringPad);
            int ry1 = Math.min(h - 1, s.maxY + ringPad);

            double s00 = 0, s01 = 0, s02 = 0, s11 = 0, s12 = 0, s22 = 0;
            double[] b0 = new double[4], b1 = new double[4], b2 = new double[4];
            for (int y = ry0; y <= ry1; y++) {
                int row = y * w;
                double dy = y - s.cy;
                for (int x = rx0; x <= rx1; x++) {
                    int idx = row + x;
                    if (globalMask[idx]) {
                        continue;
                    }
                    int c = pixels[idx];
                    int a = (c >>> 24) & 0xff;
                    if (a < 40) {
                        continue;
                    }
                    int r = (c >>> 16) & 0xff;
                    int g = (c >>> 8) & 0xff;
                    int b = c & 0xff;
                    if (coloredRingOnly && !isColoredGradientPixel(c)) {
                        continue;
                    }
                    if (!coloredRingOnly && r > 244 && g > 244 && b > 244) {
                        continue;
                    }
                    double dx = x - s.cx;
                    s00 += 1.0;
                    s01 += dx;
                    s02 += dy;
                    s11 += dx * dx;
                    s12 += dx * dy;
                    s22 += dy * dy;
                    b0[0] += a; b1[0] += a * dx; b2[0] += a * dy;
                    b0[1] += r; b1[1] += r * dx; b2[1] += r * dy;
                    b0[2] += g; b1[2] += g * dx; b2[2] += g * dy;
                    b0[3] += b; b1[3] += b * dx; b2[3] += b * dy;
                }
            }
            if (s00 < 4.0) {
                continue;
            }
            double[][] coeff = new double[4][3];
            for (int ch = 0; ch < 4; ch++) {
                solvePlane3x3(s00, s01, s02, s11, s12, s22, b0[ch], b1[ch], b2[ch], coeff[ch]);
            }

            for (int y = s.minY; y <= s.maxY; y++) {
                int row = y * w;
                double dy = y - s.cy;
                for (int x = s.minX; x <= s.maxX; x++) {
                    float nx = (x + 0.5f - s.cx) / s.rx;
                    float ny = (y + 0.5f - s.cy) / s.ry;
                    float r2 = nx * nx + ny * ny;
                    if (r2 > 1.0f) {
                        continue;
                    }
                    int idx = row + x;
                    int orig = pixels[idx];
                    int a = (orig >>> 24) & 0xff;
                    if (a < 16) {
                        continue;
                    }
                    float dist = (float) Math.sqrt(r2);
                    float blend = dist <= 0.85f ? 1f : Math.max(0f, (1f - dist) / 0.15f);
                    double dx = x - s.cx;
                    int ta = clampByte((int) Math.round(coeff[0][0] + coeff[0][1] * dx + coeff[0][2] * dy));
                    int tr = clampByte((int) Math.round(coeff[1][0] + coeff[1][1] * dx + coeff[1][2] * dy));
                    int tg = clampByte((int) Math.round(coeff[2][0] + coeff[2][1] * dx + coeff[2][2] * dy));
                    int tb = clampByte((int) Math.round(coeff[3][0] + coeff[3][1] * dx + coeff[3][2] * dy));
                    int or = (orig >>> 16) & 0xff;
                    int og = (orig >>> 8) & 0xff;
                    int ob = orig & 0xff;
                    int fa = a >= 40 ? clampByte(Math.round(a + (ta - a) * blend)) : a;
                    int fr = clampByte(Math.round(or + (tr - or) * blend));
                    int fg = clampByte(Math.round(og + (tg - og) * blend));
                    int fb = clampByte(Math.round(ob + (tb - ob) * blend));
                    outCopy[idx] = (fa << 24) | (fr << 16) | (fg << 8) | fb;
                }
            }
        }
        System.arraycopy(outCopy, 0, pixels, 0, pixels.length);
    }

    private static void solvePlane3x3(
            double a00, double a01, double a02,
            double a11, double a12, double a22,
            double b0, double b1, double b2, double[] out) {
        a11 += 1e-3;
        a22 += 1e-3;
        double det = a00 * (a11 * a22 - a12 * a12)
                - a01 * (a01 * a22 - a12 * a02)
                + a02 * (a01 * a12 - a11 * a02);
        if (Math.abs(det) < 1e-6) {
            out[0] = b0 / Math.max(1.0, a00);
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        double invDet = 1.0 / det;
        double c00 = (a11 * a22 - a12 * a12) * invDet;
        double c01 = -(a01 * a22 - a12 * a02) * invDet;
        double c02 = (a01 * a12 - a11 * a02) * invDet;
        double c11 = (a00 * a22 - a02 * a02) * invDet;
        double c12 = -(a00 * a12 - a01 * a02) * invDet;
        double c22 = (a00 * a11 - a01 * a01) * invDet;
        out[0] = c00 * b0 + c01 * b1 + c02 * b2;
        out[1] = c01 * b0 + c11 * b1 + c12 * b2;
        out[2] = c02 * b0 + c12 * b1 + c22 * b2;
    }

    private static void stampOrnaments(
            int[] pixels, int w, int h, List<Spot> spots, int ornament, boolean[] allowedMask) {
        // Compute per-pixel max original alpha cap so dimmed translucent inactive tiles never over-brighten.
        int[] alphaCap = new int[w * h];
        for (Spot s : spots) {
            int cap = Math.max(16, s.maxOrigAlpha);
            for (int y = s.minY; y <= s.maxY; y++) {
                int row = y * w;
                for (int x = s.minX; x <= s.maxX; x++) {
                    if (inSpotDisc(s, x, y) && cap > alphaCap[row + x]) {
                        alphaCap[row + x] = cap;
                    }
                }
            }
        }

        Bitmap overlay = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(overlay);
        drawOrnamentsOnCanvas(canvas, w, h, spots, ornament);
        int[] over = new int[w * h];
        overlay.getPixels(over, 0, w, 0, 0, w, h);
        overlay.recycle();

        for (int i = 0; i < pixels.length; i++) {
            int ov = over[i];
            int oa = (ov >>> 24) & 0xff;
            if (oa == 0) {
                continue;
            }
            if (allowedMask != null && !allowedMask[i]) {
                continue;
            }
            int dst = pixels[i];
            int da = (dst >>> 24) & 0xff;
            if (da < 16) {
                continue;
            }
            int capA = alphaCap[i] > 0 ? Math.max(da, alphaCap[i]) : 255;
            float sa = (oa / 255f) * Math.min(1f, da / 140f);
            float dstA = da / 255f;
            float outA = sa + dstA * (1f - sa);
            if (outA <= 1e-4f) {
                continue;
            }
            int sr = (ov >>> 16) & 0xff;
            int sg = (ov >>> 8) & 0xff;
            int sb = ov & 0xff;
            int dr = (dst >>> 16) & 0xff;
            int dg = (dst >>> 8) & 0xff;
            int db = dst & 0xff;
            int nr = clampByte(Math.round((sr * sa + dr * dstA * (1f - sa)) / outA));
            int ng = clampByte(Math.round((sg * sa + dg * dstA * (1f - sa)) / outA));
            int nb = clampByte(Math.round((sb * sa + db * dstA * (1f - sa)) / outA));
            int fa = Math.min(capA, clampByte(Math.round(outA * 255f)));
            pixels[i] = (fa << 24) | (nr << 16) | (ng << 8) | nb;
        }
    }

    static void drawPreviewOrnament(
            Canvas canvas, float cx, float cy, float diameter, int alpha, int ornament, boolean rightSide) {
        if (alpha <= 0 || diameter <= 1f) {
            return;
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (ornament == ORNAMENT_STAR) {
            paint.setStyle(Paint.Style.FILL);
            drawAuroraStar(canvas, paint, cx, cy, diameter, alpha, rightSide ? 1 : 0);
        } else if (ornament == ORNAMENT_BUTTERFLY) {
            paint.setStyle(Paint.Style.FILL);
            drawVioletButterfly(canvas, paint, cx, cy, diameter, alpha, rightSide, rightSide ? 1 : 0);
        } else {
            float r = diameter * 0.46f;
            int mainAlpha = clampByte(alpha);
            int softAlpha = clampByte(Math.round(alpha * 0.34f));
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(rightSide ? 12f : -18f);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new android.graphics.RadialGradient(
                    0f, 0f, r * 1.08f,
                    new int[]{(softAlpha << 24) | 0x00f4f9ff, 0x00ffffff},
                    new float[]{0f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            canvas.drawCircle(0f, 0f, r * 1.08f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            float mainStroke = Math.max(0.75f, diameter * 0.024f);
            float fineStroke = Math.max(0.6f, mainStroke * 0.72f);
            paint.setColor((mainAlpha << 24) | 0x00ffffff);
            for (int k = 0; k < 6; k++) {
                canvas.save();
                canvas.rotate(k * 60f);
                paint.setStrokeWidth(mainStroke);
                canvas.drawLine(0f, -r * 0.14f, 0f, -r, paint);

                paint.setStrokeWidth(fineStroke);
                float outerY = -r * 0.68f;
                float outerLen = r * 0.25f;
                canvas.drawLine(0f, outerY, -outerLen * 0.72f, outerY - outerLen * 0.68f, paint);
                canvas.drawLine(0f, outerY, outerLen * 0.72f, outerY - outerLen * 0.68f, paint);

                float innerY = -r * 0.40f;
                float innerLen = r * 0.20f;
                canvas.drawLine(0f, innerY, -innerLen * 0.76f, innerY - innerLen * 0.64f, paint);
                canvas.drawLine(0f, innerY, innerLen * 0.76f, innerY - innerLen * 0.64f, paint);
                canvas.restore();
            }

            Path hex = new Path();
            float hr = r * 0.20f;
            for (int k = 0; k < 6; k++) {
                double rad = Math.toRadians(k * 60.0 - 30.0);
                float hx = (float) (Math.cos(rad) * hr);
                float hy = (float) (Math.sin(rad) * hr);
                if (k == 0) {
                    hex.moveTo(hx, hy);
                } else {
                    hex.lineTo(hx, hy);
                }
            }
            hex.close();
            paint.setStrokeWidth(fineStroke);
            canvas.drawPath(hex, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(0f, 0f, Math.max(0.8f, r * 0.07f), paint);
            canvas.restore();
        }
    }

    static void drawOrnamentsOnCanvas(Canvas canvas, int w, int h, List<Spot> spots, int ornament) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < spots.size(); i++) {
            Spot s = spots.get(i);
            float diameter = 0.5f * (s.width + s.height);
            int alpha = clampByte(Math.round(s.peakAlpha * 255f));
            if (ornament == ORNAMENT_STAR) {
                drawAuroraStar(canvas, paint, s.cx, s.cy, diameter, alpha, i);
            } else if (ornament == ORNAMENT_BUTTERFLY) {
                boolean rightSide = s.cx > w * 0.5f;
                drawVioletButterfly(canvas, paint, s.cx, s.cy, diameter, alpha, rightSide, i);
            }
        }
    }

    /**
     * Crisp 4-point celestial Aurora star sized strictly within the replaced snowflake's exact diameter.
     * Matches the slender 4-point star language in ChibiWallpaperFollow & WallpaperEffectRenderer.
     */
    private static void drawAuroraStar(
            Canvas canvas, Paint paint, float cx, float cy, float diameter, int alpha, int index) {
        float r = diameter * 0.50f;
        float rot = (index % 2 == 0) ? -5f : 7f;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rot);

        if (diameter >= 15f) {
            Path sub = buildFourPointStarPath(r * 0.44f, r * 0.44f, 0.16f);
            canvas.save();
            canvas.rotate(45f);
            paint.setColor((clampByte(Math.round(alpha * 0.58f)) << 24) | 0x00eef7ff);
            canvas.drawPath(sub, paint);
            canvas.restore();
        }

        float innerRatio = diameter < 14f ? 0.24f : 0.19f;
        Path main = buildFourPointStarPath(r, r, innerRatio);
        paint.setColor((alpha << 24) | 0x00ffffff);
        canvas.drawPath(main, paint);

        paint.setColor((clampByte(Math.min(255, Math.round(alpha * 1.08f))) << 24) | 0x00ffffff);
        canvas.drawCircle(0f, 0f, Math.max(0.8f, r * 0.16f), paint);

        canvas.restore();
    }

    private static Path buildFourPointStarPath(float rx, float ry, float innerRatio) {
        float ix = rx * innerRatio;
        float iy = ry * innerRatio;
        Path p = new Path();
        p.moveTo(0f, -ry);
        p.quadTo(ix * 0.42f, -iy * 0.42f, rx, 0f);
        p.quadTo(ix * 0.42f, iy * 0.42f, 0f, ry);
        p.quadTo(-ix * 0.42f, iy * 0.42f, -rx, 0f);
        p.quadTo(-ix * 0.42f, -iy * 0.42f, 0f, -ry);
        p.close();
        return p;
    }

    /**
     * Delicate twin-wing Violet butterfly sized strictly within the replaced snowflake's exact diameter.
     * Matches the butterfly silhouette aesthetic in ChibiWallpaperFollow & WallpaperEffectRenderer.
     */
    private static void drawVioletButterfly(
            Canvas canvas, Paint paint, float cx, float cy, float diameter, int alpha,
            boolean rightSide, int index) {
        float s = diameter * 0.52f;
        float baseTilt = rightSide ? -22f : 18f;
        float rot = baseTilt + ((index % 2 == 0) ? 0f : (rightSide ? 10f : -8f));

        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rot);

        Path wings = new Path();
        // Right upper forewing with sharp V-notch waist separation
        wings.moveTo(0.06f * s, -0.08f * s);
        wings.cubicTo(0.30f * s, -0.74f * s, 0.88f * s, -0.94f * s, 1.00f * s, -0.50f * s);
        wings.cubicTo(1.04f * s, -0.18f * s, 0.72f * s, 0.04f * s, 0.16f * s, 0.06f * s);
        wings.close();

        // Left upper forewing
        wings.moveTo(-0.06f * s, -0.08f * s);
        wings.cubicTo(-0.30f * s, -0.74f * s, -0.88f * s, -0.94f * s, -1.00f * s, -0.50f * s);
        wings.cubicTo(-1.04f * s, -0.18f * s, -0.72f * s, 0.04f * s, -0.16f * s, 0.06f * s);
        wings.close();

        // Right lower hindwing
        wings.moveTo(0.10f * s, 0.16f * s);
        wings.cubicTo(0.66f * s, 0.18f * s, 0.74f * s, 0.64f * s, 0.36f * s, 0.86f * s);
        wings.cubicTo(0.16f * s, 0.94f * s, 0.04f * s, 0.66f * s, 0.04f * s, 0.24f * s);
        wings.close();

        // Left lower hindwing
        wings.moveTo(-0.10f * s, 0.16f * s);
        wings.cubicTo(-0.66f * s, 0.18f * s, -0.74f * s, 0.64f * s, -0.36f * s, 0.86f * s);
        wings.cubicTo(-0.16f * s, 0.94f * s, -0.04f * s, 0.66f * s, -0.04f * s, 0.24f * s);
        wings.close();

        // Translucent upper-wing filigree slits on larger butterflies (d >= 34px).
        if (diameter >= 34f) {
            Path cutouts = new Path();
            cutouts.addOval(new RectF(0.36f * s, -0.52f * s, 0.72f * s, -0.28f * s), Path.Direction.CW);
            cutouts.addOval(new RectF(-0.72f * s, -0.52f * s, -0.36f * s, -0.28f * s), Path.Direction.CW);
            Path translucent = new Path(wings);
            translucent.op(cutouts, Path.Op.INTERSECT);
            wings.op(cutouts, Path.Op.DIFFERENCE);
            paint.setColor((clampByte(Math.round(alpha * 0.48f)) << 24) | 0x00f8f4ff);
            canvas.drawPath(translucent, paint);
        }

        paint.setColor((alpha << 24) | 0x00ffffff);
        canvas.drawPath(wings, paint);

        float bodyW = Math.max(0.75f, 0.085f * s);
        canvas.drawRoundRect(-bodyW, -0.40f * s, bodyW, 0.52f * s, bodyW, bodyW, paint);

        if (diameter >= 20f) {
            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeWidth(Math.max(0.7f, 0.055f * s));
            stroke.setColor((clampByte(Math.round(alpha * 0.85f)) << 24) | 0x00ffffff);
            Path ant = new Path();
            ant.moveTo(0.03f * s, -0.38f * s);
            ant.quadTo(0.14f * s, -0.70f * s, 0.28f * s, -0.80f * s);
            ant.moveTo(-0.03f * s, -0.38f * s);
            ant.quadTo(-0.14f * s, -0.70f * s, -0.28f * s, -0.80f * s);
            canvas.drawPath(ant, stroke);
        }

        canvas.restore();
    }

    private static int maxChannelDiff(int c1, int c2) {
        int da = Math.abs(((c1 >>> 24) & 0xff) - ((c2 >>> 24) & 0xff));
        int dr = Math.abs(((c1 >>> 16) & 0xff) - ((c2 >>> 16) & 0xff));
        int dg = Math.abs(((c1 >>> 8) & 0xff) - ((c2 >>> 8) & 0xff));
        int db = Math.abs((c1 & 0xff) - (c2 & 0xff));
        return Math.max(Math.max(da, dr), Math.max(dg, db));
    }

    private static int clampByte(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
