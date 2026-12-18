package io.github.notificationglass;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import android.util.Log;

import java.io.IOException;
import java.io.InputStream;

final class ChibiWallpaperFollow {
    private static final int AURORA_VARIANT = 1;
    private static final int VIOLET_VARIANT = 2;
    private static final int PORTRAIT_WIDTH = 1440;
    private static final int PORTRAIT_HEIGHT = 3520;
    private static final int LANDSCAPE_WIDTH = 3168;
    private static final int LANDSCAPE_HEIGHT = 1440;

    private ChibiWallpaperFollow() {
    }

    static Bitmap build(Context context, int portraitVariant, boolean landscape, boolean showPhone) {
        if (context == null || (portraitVariant != AURORA_VARIANT && portraitVariant != VIOLET_VARIANT)) {
            return null;
        }
        int width = landscape ? LANDSCAPE_WIDTH : PORTRAIT_WIDTH;
        int height = landscape ? LANDSCAPE_HEIGHT : PORTRAIT_HEIGHT;
        Bitmap canvasBitmap;
        try {
            canvasBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError | RuntimeException error) {
            Log.w("NotificationGlass", "ChibiWallpaperFollow", error);
            return null;
        }
        Canvas canvas = new Canvas(canvasBitmap);
        if (portraitVariant == AURORA_VARIANT) {
            drawStarryNightBackdrop(context, canvas, width, height, landscape);
        } else {
            drawPhantomMoonBackdrop(context, canvas, width, height, landscape);
        }

        String spriteAsset = spriteAsset(portraitVariant, showPhone);
        Bitmap sprite = decodeBitmap(context, spriteAsset);
        if (sprite != null && !sprite.isRecycled()) {
            try {
                compositeSprite(canvasBitmap, sprite, landscape, portraitVariant);
            } finally {
                sprite.recycle();
            }
        }
        return canvasBitmap;
    }

    private static void drawStarryNightBackdrop(Context context, Canvas canvas, int w, int h, boolean landscape) {
        String origAsset = landscape
                ? "wallpaper/landscape-no-phone/aurora.png"
                : "wallpaper/portrait-no-phone/bz_1.png";
        int[] veilColors = {0xff10213e, 0xff183456, 0xff263e5e, 0xff203652, 0xff16263e};
        float[] veilPos = {0f, 0.28f, 0.58f, 0.84f, 1f};
        Bitmap bgBmp = buildAbstractedBackdrop(context, origAsset, w, h, landscape, false, veilColors, veilPos);
        if (bgBmp != null) {
            try {
                Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
                canvas.drawBitmap(bgBmp, null, new Rect(0, 0, w, h), bmpPaint);
            } finally {
                bgBmp.recycle();
            }
        } else {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            bg.setShader(new LinearGradient(0f, 0f, 0f, h, veilColors, veilPos, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, bg);
        }

        // Shared series halftone polka-dot template
        drawHalftoneDots(canvas, w, h, landscape, 0xffd0e4fa, 88f / 255f);

        // Theme motifs: single-tone translucent slender hollow 4-point star (compact 184x172 ratio, zero sticker feel)
        float ref = Math.min(w, h);
        float starX = w * (landscape ? 0.72f : 0.74f);
        float starY = h * (landscape ? 0.28f : 0.34f);
        drawSlenderFourPointStar(canvas, starX, starY, ref * 0.184f, ref * 0.172f, -4f, 0x76e2f0ff, 0.062f, 0.52f);
        drawSlenderFourPointStar(canvas, starX + ref * 0.114f, starY - ref * 0.118f, ref * 0.028f, ref * 0.028f, 6f, 0x6ce2f0ff, 0.09f, 0f);

        float sm1X = w * (landscape ? 0.24f : 0.165f);
        float sm1Y = h * (landscape ? 0.44f : 0.475f);
        drawSlenderFourPointStar(canvas, sm1X, sm1Y, ref * 0.064f, ref * 0.060f, 5f, 0x70e2f0ff, 0.068f, 0f);
        drawSlenderFourPointStar(canvas, sm1X + ref * 0.049f, sm1Y - ref * 0.076f, ref * 0.022f, ref * 0.022f, -6f, 0x60e2f0ff, 0.09f, 0f);

        float sm2X = w * (landscape ? 0.79f : 0.83f);
        float sm2Y = h * (landscape ? 0.68f : 0.68f);
        drawSlenderFourPointStar(canvas, sm2X, sm2Y, ref * 0.061f, ref * 0.058f, -6f, 0x70e2f0ff, 0.068f, 0f);
        drawSlenderFourPointStar(canvas, sm2X - ref * 0.054f, sm2Y + ref * 0.073f, ref * 0.020f, ref * 0.020f, 8f, 0x5ee2f0ff, 0.09f, 0f);
    }

    private static void drawPhantomMoonBackdrop(Context context, Canvas canvas, int w, int h, boolean landscape) {
        String origAsset = landscape
                ? "wallpaper/landscape-no-phone/violet.png"
                : "wallpaper/portrait-no-phone/bz_2.png";
        int[] veilColors = {0xffe8d0ff, 0xfffce0f8, 0xfffee8f6, 0xffe2e4ff, 0xffcceaff};
        float[] veilPos = {0f, 0.30f, 0.56f, 0.78f, 1f};
        Bitmap bgBmp = buildAbstractedBackdrop(context, origAsset, w, h, landscape, true, veilColors, veilPos);
        if (bgBmp != null) {
            try {
                Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
                canvas.drawBitmap(bgBmp, null, new Rect(0, 0, w, h), bmpPaint);
            } finally {
                bgBmp.recycle();
            }
        } else {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            bg.setShader(new LinearGradient(0f, 0f, 0f, h, veilColors, veilPos, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, bg);
        }

        // Shared series halftone polka-dot template
        drawHalftoneDots(canvas, w, h, landscape, 0xfffffdff, 156f / 255f);

        // Theme motifs: bespoke filigree crescent moon + tucked starlet & original-traced 3/4 flying butterflies
        float ref = Math.min(w, h);
        float moonX = w * (landscape ? 0.72f : 0.74f);
        float moonY = h * (landscape ? 0.29f : 0.34f);
        drawBespokeCrescentMoon(canvas, moonX, moonY, ref * 0.172f, -8f, 0xd6fffdff);

        float bf1X = w * (landscape ? 0.24f : 0.165f);
        float bf1Y = h * (landscape ? 0.44f : 0.475f);
        drawOrigFlyingButterfly(canvas, bf1X, bf1Y, ref * 0.068f, -4f, 0xd8fffdff, false, true);

        float bf2X = w * (landscape ? 0.79f : 0.83f);
        float bf2Y = h * (landscape ? 0.68f : 0.68f);
        drawOrigFlyingButterfly(canvas, bf2X, bf2Y, ref * 0.064f, 14f, 0xd4fffdff, true, false);
    }

    private static Bitmap buildAbstractedBackdrop(
            Context context, String assetPath, int targetW, int targetH, boolean landscape,
            boolean phantomMoon, int[] veilColors, float[] veilPos) {
        Bitmap orig = decodeBitmapSampled(context, assetPath, 240, 560);
        if (orig == null || orig.isRecycled()) {
            return null;
        }
        int bw = landscape ? 396 : 180;
        int bh = landscape ? 180 : 440;
        Bitmap scaled = null;
        try {
            scaled = Bitmap.createScaledBitmap(orig, bw, bh, true);
        } catch (OutOfMemoryError | RuntimeException error) {
            Log.w("NotificationGlass", "ChibiWallpaperFollow", error);
            return null;
        } finally {
            if (scaled != orig) {
                orig.recycle();
            }
        }
        try {
            int n = bw * bh;
            int[] px = new int[n];
            scaled.getPixels(px, 0, bw, 0, 0, bw, bh);
            float[] rSrc = new float[n];
            float[] gSrc = new float[n];
            float[] bSrc = new float[n];
            for (int i = 0; i < n; i++) {
                int c = px[i];
                float r = (c >>> 16) & 0xff;
                float g = (c >>> 8) & 0xff;
                float b = c & 0xff;
                if (phantomMoon) {
                    // High-key luminous pearlescent lift before blur so dark horizon never turns grey
                    r = (float) Math.pow(r / 255f, 0.58) * 255f;
                    g = (float) Math.pow(g / 255f, 0.58) * 255f;
                    b = (float) Math.pow(b / 255f, 0.58) * 255f;
                    r = Math.max(r, 204f * 0.86f + r * 0.14f);
                    g = Math.max(g, 192f * 0.86f + g * 0.14f);
                    b = Math.max(b, 248f * 0.86f + b * 0.14f);
                    float luma = 0.299f * r + 0.587f * g + 0.114f * b;
                    r = clamp255(luma + (r - luma) * 1.18f);
                    g = clamp255(luma + (g - luma) * 1.18f);
                    b = clamp255(luma + (b - luma) * 1.18f);
                }
                rSrc[i] = r;
                gSrc[i] = g;
                bSrc[i] = b;
            }

            // Dual-scale separable box blur (3 passes approximates Gaussian cleanly)
            float[] rEnv = rSrc.clone();
            float[] gEnv = gSrc.clone();
            float[] bEnv = bSrc.clone();
            boxBlur3(rEnv, bw, bh, phantomMoon ? 4 : 5);
            boxBlur3(gEnv, bw, bh, phantomMoon ? 4 : 5);
            boxBlur3(bEnv, bw, bh, phantomMoon ? 4 : 5);

            float[] rMid = rSrc.clone();
            float[] gMid = gSrc.clone();
            float[] bMid = bSrc.clone();
            boxBlur3(rMid, bw, bh, 15);
            boxBlur3(gMid, bw, bh, 15);
            boxBlur3(bMid, bw, bh, 15);

            float cBoxX = bw * (phantomMoon ? 0.50f : 0.45f);
            float cBoxY = bh * 0.50f;
            float cBoxRx = bw * (phantomMoon ? 0.50f : 0.56f);
            float cBoxRy = bh * (phantomMoon ? 0.27f : 0.30f);

            float[] rBlend = new float[n];
            float[] gBlend = new float[n];
            float[] bBlend = new float[n];
            float rMean = 0f;
            float gMean = 0f;
            float bMean = 0f;
            for (int y = 0; y < bh; y++) {
                float dy = (y - cBoxY) / cBoxRy;
                float dy2 = dy * dy;
                int row = y * bw;
                for (int x = 0; x < bw; x++) {
                    float dx = (x - cBoxX) / cBoxRx;
                    float d2 = dx * dx + dy2;
                    float cm = d2 < 1f ? (float) Math.pow(1f - d2, 1.4) : 0f;
                    int idx = row + x;
                    float r = rEnv[idx] * (1f - cm) + rMid[idx] * cm;
                    float g = gEnv[idx] * (1f - cm) + gMid[idx] * cm;
                    float b = bEnv[idx] * (1f - cm) + bMid[idx] * cm;
                    rBlend[idx] = r;
                    gBlend[idx] = g;
                    bBlend[idx] = b;
                    rMean += r;
                    gMean += g;
                    bMean += b;
                }
            }
            rMean /= n;
            gMean /= n;
            bMean /= n;

            float charCx = bw * (landscape ? (1565f / 3168f) : (337f / 720f));
            float charCy = bh * (landscape ? (828.5f / 1440f) : (1079f / 1760f)) + (phantomMoon ? bh * 0.01f : 0f);
            float charRx = bw * (phantomMoon ? 0.46f : 0.54f);
            float charRy = bh * (phantomMoon ? 0.19f : 0.22f);

            float opCx = bw * 0.24f;
            float opCy = bh * 0.24f;
            float opRx = bw * 0.56f;
            float opRy = bh * 0.18f;

            for (int y = 0; y < bh; y++) {
                float yn = y / (float) Math.max(1, bh - 1);
                int vCol = sampleGradient(veilColors, veilPos, yn);
                float vr = (vCol >>> 16) & 0xff;
                float vg = (vCol >>> 8) & 0xff;
                float vb = vCol & 0xff;
                float dyC = (y - cBoxY) / cBoxRy;
                float dyCh = (y - charCy) / charRy;
                float dyOp = (y - opCy) / opRy;
                int row = y * bw;
                for (int x = 0; x < bw; x++) {
                    int idx = row + x;
                    float r = rBlend[idx];
                    float g = gBlend[idx];
                    float b = bBlend[idx];
                    if (!phantomMoon) {
                        r = rMean + (r - rMean) * 0.70f;
                        g = gMean + (g - gMean) * 0.70f;
                        b = bMean + (b - bMean) * 0.70f;
                    }
                    float dxC = (x - cBoxX) / cBoxRx;
                    float d2C = dxC * dxC + dyC * dyC;
                    float cm = d2C < 1f ? (float) Math.pow(1f - d2C, 1.4) : 0f;
                    float aVeil = phantomMoon
                            ? Math.min(0.65f, 0.38f + 0.10f * cm)
                            : Math.min(0.88f, 0.54f + 0.14f * cm);
                    r = r * (1f - aVeil) + vr * aVeil;
                    g = g * (1f - aVeil) + vg * aVeil;
                    b = b * (1f - aVeil) + vb * aVeil;

                    float dxCh = (x - charCx) / charRx;
                    float d2Ch = dxCh * dxCh + dyCh * dyCh;
                    if (d2Ch < 1f) {
                        float mCh = (1f - d2Ch) * (1f - d2Ch);
                        if (phantomMoon) {
                            float a = 0.15f * mCh;
                            r = r * (1f - a) + 196f * a;
                            g = g * (1f - a) + 184f * a;
                            b = b * (1f - a) + 246f * a;
                        } else {
                            float a = 0.14f * mCh;
                            r = r * (1f - a) + 72f * a;
                            g = g * (1f - a) + 102f * a;
                            b = b * (1f - a) + 140f * a;
                        }
                    }

                    if (phantomMoon) {
                        float dxOp = (x - opCx) / opRx;
                        float d2Op = dxOp * dxOp + dyOp * dyOp;
                        if (d2Op < 1f) {
                            float mOp = 0.16f * (1f - d2Op) * (1f - d2Op);
                            r = 255f - (255f - r) * (1f - mOp);
                            g = 255f - (255f - g) * (1f - mOp);
                            b = 255f - (255f - b) * (1f - mOp);
                        }
                    }

                    px[idx] = 0xff000000
                            | (clampByte(Math.round(r)) << 16)
                            | (clampByte(Math.round(g)) << 8)
                            | clampByte(Math.round(b));
                }
            }
            return Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError | RuntimeException error) {
            Log.w("NotificationGlass", "ChibiWallpaperFollow", error);
            return null;
        } finally {
            scaled.recycle();
        }
    }

    private static void boxBlur3(float[] data, int w, int h, int radius) {
        if (radius <= 0) {
            return;
        }
        float[] tmp = new float[w * h];
        for (int pass = 0; pass < 3; pass++) {
            boxBlurH(data, tmp, w, h, radius);
            boxBlurV(tmp, data, w, h, radius);
        }
    }

    private static void boxBlurH(float[] src, float[] dst, int w, int h, int r) {
        float inv = 1f / (2 * r + 1);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = src[row] * (r + 1);
            for (int x = 1; x <= r; x++) {
                sum += src[row + Math.min(w - 1, x)];
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = sum * inv;
                int xAdd = Math.min(w - 1, x + r + 1);
                int xSub = Math.max(0, x - r);
                sum += src[row + xAdd] - src[row + xSub];
            }
        }
    }

    private static void boxBlurV(float[] src, float[] dst, int w, int h, int r) {
        float inv = 1f / (2 * r + 1);
        for (int x = 0; x < w; x++) {
            float sum = src[x] * (r + 1);
            for (int y = 1; y <= r; y++) {
                sum += src[Math.min(h - 1, y) * w + x];
            }
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = sum * inv;
                int yAdd = Math.min(h - 1, y + r + 1);
                int ySub = Math.max(0, y - r);
                sum += src[yAdd * w + x] - src[ySub * w + x];
            }
        }
    }

    private static int sampleGradient(int[] colors, float[] pos, float t) {
        if (t <= pos[0]) {
            return colors[0];
        }
        int last = colors.length - 1;
        if (t >= pos[last]) {
            return colors[last];
        }
        for (int i = 0; i < last; i++) {
            if (t >= pos[i] && t <= pos[i + 1]) {
                float u = (t - pos[i]) / Math.max(1e-6f, pos[i + 1] - pos[i]);
                u = u * u * (3f - 2f * u);
                int c0 = colors[i];
                int c1 = colors[i + 1];
                int r = Math.round(((c0 >>> 16) & 0xff) + (((c1 >>> 16) & 0xff) - ((c0 >>> 16) & 0xff)) * u);
                int g = Math.round(((c0 >>> 8) & 0xff) + (((c1 >>> 8) & 0xff) - ((c0 >>> 8) & 0xff)) * u);
                int b = Math.round((c0 & 0xff) + ((c1 & 0xff) - (c0 & 0xff)) * u);
                return 0xff000000 | (clampByte(r) << 16) | (clampByte(g) << 8) | clampByte(b);
            }
        }
        return colors[last];
    }

    private static Bitmap decodeBitmapSampled(Context context, String assetPath, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ModuleAssets.open(context, assetPath)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while ((bounds.outWidth / (sample * 2)) >= reqW && (bounds.outHeight / (sample * 2)) >= reqH) {
                    sample *= 2;
                }
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream in = ModuleAssets.open(context, assetPath)) {
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException | OutOfMemoryError error) {
            Log.w("NotificationGlass", "ChibiWallpaperFollow", error);
            return null;
        }
    }

    private static float clamp255(float v) {
        return v < 0f ? 0f : (v > 255f ? 255f : v);
    }

    private static void drawHalftoneDots(
            Canvas canvas, int w, int h, boolean landscape, int dotRgb, float maxAlpha) {
        float pitch = Math.min(w, h) / 22.85f;
        int cols = (int) (w / pitch) + 2;
        int rows = (int) (h / pitch) + 2;
        float x0 = (w - (cols - 1) * pitch) * 0.5f;
        float y0 = pitch * 0.5f;
        int baseRgb = dotRgb & 0x00ffffff;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);

        for (int row = 0; row < rows; row++) {
            float cy = y0 + row * pitch;
            float yn = cy / h;
            for (int col = 0; col < cols; col++) {
                float cx = x0 + col * pitch;
                float xn = cx / w;
                float topW = Math.max(0f, 1f - yn / (0.33f + 0.17f * xn));
                float botW = Math.max(0f, (yn - (0.64f + 0.14f * xn)) / (0.36f - 0.14f * xn));
                float strength = Math.max(topW, botW);
                if (strength <= 0.02f) {
                    continue;
                }
                strength = Math.min(1f, strength);
                float sSmooth = strength * strength * (3f - 2f * strength);
                float r = pitch * (0.09f + 0.13f * sSmooth);
                int alpha = clampByte(Math.round(255f * maxAlpha * (0.18f + 0.82f * sSmooth)));
                if (alpha <= 1) {
                    continue;
                }
                paint.setColor((alpha << 24) | baseRgb);
                canvas.drawCircle(cx, cy, r, paint);
            }
        }
    }

    private static Path buildFourPointStarPath(float rx, float ry, float innerRatio) {
        float wx = rx * innerRatio;
        float wy = ry * innerRatio;
        Path path = new Path();
        path.moveTo(0f, -ry);
        path.quadTo(wx, -wy, rx, 0f);
        path.quadTo(wx, wy, 0f, ry);
        path.quadTo(-wx, wy, -rx, 0f);
        path.quadTo(-wx, -wy, 0f, -ry);
        path.close();
        return path;
    }

    private static void drawSlenderFourPointStar(
            Canvas canvas, float cx, float cy, float rx, float ry, float rotDeg,
            int argb, float innerRatio, float hollowScale) {
        Path path = buildFourPointStarPath(rx, ry, innerRatio);
        if (hollowScale > 0f) {
            Path cutout = buildFourPointStarPath(rx * hollowScale, ry * hollowScale, innerRatio * 1.35f);
            path.op(cutout, Path.Op.DIFFERENCE);
            Path coreDot = buildFourPointStarPath(rx * 0.14f, ry * 0.14f, 0.14f);
            path.op(coreDot, Path.Op.UNION);
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    private static void drawBespokeCrescentMoon(
            Canvas canvas, float cx, float cy, float radius, float rotDeg, int argb) {
        Path outer = new Path();
        outer.addCircle(0f, 0f, radius, Path.Direction.CW);
        Path inner = new Path();
        inner.addCircle(radius * 0.36f, -radius * 0.14f, radius * 0.86f, Path.Direction.CW);
        outer.op(inner, Path.Op.DIFFERENCE);

        // Delicate filigree inner crescent slit (guarded inside outer rim)
        Path slitOuter = new Path();
        slitOuter.addCircle(-radius * 0.04f, radius * 0.02f, radius * 0.82f, Path.Direction.CW);
        Path slitInner = new Path();
        slitInner.addCircle(radius * 0.16f, -radius * 0.06f, radius * 0.77f, Path.Direction.CW);
        slitOuter.op(slitInner, Path.Op.DIFFERENCE);
        Path rimGuard = new Path();
        rimGuard.addCircle(0f, 0f, radius * 0.89f, Path.Direction.CW);
        slitOuter.op(rimGuard, Path.Op.INTERSECT);
        outer.op(slitOuter, Path.Op.DIFFERENCE);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);
        canvas.drawPath(outer, paint);

        // Tiny tucked 4-point starlet inside the crescent's embrace
        int starA = Math.round(((argb >>> 24) & 0xff) * 0.88f);
        paint.setColor((clampByte(starA) << 24) | (argb & 0x00ffffff));
        canvas.translate(radius * 0.34f, -radius * 0.12f);
        canvas.rotate(8f);
        canvas.drawPath(buildFourPointStarPath(radius * 0.13f, radius * 0.13f, 0.09f), paint);
        canvas.restore();
    }

    private static void drawOrigFlyingButterfly(
            Canvas canvas, float cx, float cy, float size, float rotDeg, int argb,
            boolean flipX, boolean withCompanion) {
        Path path = new Path();
        // Iconic swept-upward primary wing traced from 幻月原画
        path.moveTo(-0.08f * size, 0.12f * size);
        path.cubicTo(-0.52f * size, -0.02f * size, -0.64f * size, -0.58f * size, -0.48f * size, -1.04f * size);
        path.cubicTo(-0.28f * size, -0.78f * size, -0.02f * size, -0.34f * size, 0.10f * size, 0.02f * size);
        path.cubicTo(0.04f * size, 0.14f * size, -0.02f * size, 0.16f * size, -0.08f * size, 0.12f * size);
        path.close();

        // Slender blade-like angled right wing
        path.moveTo(0.02f * size, 0.00f * size);
        path.cubicTo(0.34f * size, -0.34f * size, 0.68f * size, -0.58f * size, 0.94f * size, -0.74f * size);
        path.cubicTo(0.74f * size, -0.38f * size, 0.42f * size, -0.04f * size, 0.12f * size, 0.18f * size);
        path.cubicTo(0.04f * size, 0.16f * size, -0.02f * size, 0.08f * size, 0.02f * size, 0.00f * size);
        path.close();

        // Lower tucked hindwing lobes
        path.moveTo(-0.08f * size, 0.08f * size);
        path.cubicTo(-0.44f * size, 0.14f * size, -0.58f * size, 0.42f * size, -0.36f * size, 0.62f * size);
        path.cubicTo(-0.18f * size, 0.74f * size, -0.02f * size, 0.52f * size, 0.04f * size, 0.22f * size);
        path.close();

        path.moveTo(0.02f * size, 0.14f * size);
        path.cubicTo(0.24f * size, 0.22f * size, 0.32f * size, 0.56f * size, 0.12f * size, 0.76f * size);
        path.cubicTo(-0.06f * size, 0.84f * size, -0.14f * size, 0.60f * size, -0.06f * size, 0.24f * size);
        path.close();

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotDeg);
        if (flipX) {
            canvas.scale(-1f, 1f);
        }
        canvas.drawPath(path, paint);

        if (withCompanion) {
            Path comp = new Path();
            comp.moveTo(0.46f * size, 0.30f * size);
            comp.cubicTo(0.68f * size, 0.26f * size, 0.84f * size, 0.34f * size, 0.96f * size, 0.46f * size);
            comp.cubicTo(1.08f * size, 0.28f * size, 1.18f * size, 0.10f * size, 1.28f * size, -0.04f * size);
            comp.cubicTo(1.30f * size, 0.20f * size, 1.20f * size, 0.48f * size, 1.04f * size, 0.64f * size);
            comp.cubicTo(0.86f * size, 0.62f * size, 0.66f * size, 0.48f * size, 0.46f * size, 0.30f * size);
            comp.close();
            int compA = Math.round(((argb >>> 24) & 0xff) * 0.85f);
            paint.setColor((clampByte(compA) << 24) | (argb & 0x00ffffff));
            canvas.drawPath(comp, paint);
        }
        canvas.restore();
    }

    private static String spriteAsset(int portraitVariant, boolean showPhone) {
        String prefix = showPhone ? "art/" : "art/no-phone/";
        return portraitVariant == AURORA_VARIANT
                ? prefix + "tile-inactive.png"
                : prefix + "tile-active.png";
    }

    private static Bitmap decodeBitmap(Context context, String assetPath) {
        try (InputStream input = ModuleAssets.open(context, assetPath)) {
            return BitmapFactory.decodeStream(input);
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException | OutOfMemoryError error) {
            Log.w("NotificationGlass", "ChibiWallpaperFollow", error);
            return null;
        }
    }

    private static void compositeSprite(Bitmap backdrop, Bitmap sprite, boolean landscape, int portraitVariant) {
        Rect src = opaqueBounds(sprite);
        if (src.isEmpty()) {
            return;
        }
        int bw = backdrop.getWidth();
        int bh = backdrop.getHeight();
        float cx = bw * (landscape ? (1565f / 3168f) : (337f / 720f));
        float cy = bh * (landscape ? (828.5f / 1440f) : (1079f / 1760f));
        float baseH = bh * (landscape ? (593f / 1440f) : (440f / 1760f));
        float scaleAdj = portraitVariant == AURORA_VARIANT ? 0.96f : 1.04f;
        float dstH = baseH * scaleAdj;
        float dstW = dstH * src.width() / Math.max(1f, src.height());
        int targetW = Math.max(1, Math.round(dstW));
        int targetH = Math.max(1, Math.round(dstH));
        Canvas canvas = new Canvas(backdrop);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (targetW < src.width() || targetH < src.height()) {
            Bitmap resized = downscaleArea(sprite, src, targetW, targetH);
            if (resized != null) {
                try {
                    canvas.drawBitmap(resized, cx - targetW * 0.5f, cy - targetH * 0.5f, paint);
                    return;
                } finally {
                    resized.recycle();
                }
            }
        }
        RectF dst = new RectF(cx - dstW * 0.5f, cy - dstH * 0.5f, cx + dstW * 0.5f, cy + dstH * 0.5f);
        canvas.drawBitmap(sprite, src, dst, paint);
    }

    private static Bitmap downscaleArea(Bitmap sprite, Rect src, int dstW, int dstH) {
        int sw = src.width();
        int sh = src.height();
        if (sw <= 0 || sh <= 0 || dstW <= 0 || dstH <= 0) {
            return null;
        }
        try {
            int[] srcPx = new int[sw * sh];
            sprite.getPixels(srcPx, 0, sw, src.left, src.top, sw, sh);
            int[] dstPx = new int[dstW * dstH];
            float scaleX = (float) sw / dstW;
            float scaleY = (float) sh / dstH;
            for (int dy = 0; dy < dstH; dy++) {
                float sy0 = dy * scaleY;
                float sy1 = (dy + 1) * scaleY;
                int iy0 = Math.max(0, (int) Math.floor(sy0));
                int iy1 = Math.min(sh - 1, (int) Math.ceil(sy1) - 1);
                int dstRow = dy * dstW;
                for (int dx = 0; dx < dstW; dx++) {
                    float sx0 = dx * scaleX;
                    float sx1 = (dx + 1) * scaleX;
                    int ix0 = Math.max(0, (int) Math.floor(sx0));
                    int ix1 = Math.min(sw - 1, (int) Math.ceil(sx1) - 1);
                    float wSum = 0f;
                    float aSum = 0f;
                    float rSum = 0f;
                    float gSum = 0f;
                    float bSum = 0f;
                    for (int iy = iy0; iy <= iy1; iy++) {
                        float wy = Math.min(iy + 1f, sy1) - Math.max(iy, sy0);
                        if (wy <= 0f) {
                            continue;
                        }
                        int srcRow = iy * sw;
                        for (int ix = ix0; ix <= ix1; ix++) {
                            float wx = Math.min(ix + 1f, sx1) - Math.max(ix, sx0);
                            if (wx <= 0f) {
                                continue;
                            }
                            float w = wx * wy;
                            int c = srcPx[srcRow + ix];
                            int a = (c >>> 24) & 0xff;
                            wSum += w;
                            if (a > 0) {
                                float wa = w * a;
                                aSum += wa;
                                rSum += wa * ((c >>> 16) & 0xff);
                                gSum += wa * ((c >>> 8) & 0xff);
                                bSum += wa * (c & 0xff);
                            }
                        }
                    }
                    if (aSum <= 1e-4f || wSum <= 1e-6f) {
                        dstPx[dstRow + dx] = 0;
                    } else {
                        int outA = clampByte(Math.round(aSum / wSum));
                        int outR = clampByte(Math.round(rSum / aSum));
                        int outG = clampByte(Math.round(gSum / aSum));
                        int outB = clampByte(Math.round(bSum / aSum));
                        dstPx[dstRow + dx] = (outA << 24) | (outR << 16) | (outG << 8) | outB;
                    }
                }
            }
            return Bitmap.createBitmap(dstPx, dstW, dstH, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError | RuntimeException error) {
            Log.w("NotificationGlass", "ChibiWallpaperFollow", error);
            return null;
        }
    }

    private static float clamp01(float value) {
        return value < 0f ? 0f : (value > 1f ? 1f : value);
    }

    private static Rect opaqueBounds(Bitmap sprite) {
        int w = sprite.getWidth();
        int h = sprite.getHeight();
        int minX = w;
        int minY = h;
        int maxX = -1;
        int maxY = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            sprite.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) > 12) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        return maxX >= minX && maxY >= minY ? new Rect(minX, minY, maxX + 1, maxY + 1) : new Rect();
    }

    private static int clampByte(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
