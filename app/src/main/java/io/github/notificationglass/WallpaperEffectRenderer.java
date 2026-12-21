package io.github.notificationglass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.SystemClock;

/**
 * Procedural 60fps Canvas renderer for live wallpaper and lockscreen overlay effects
 * (Butterfly / Optical Twinkling Stars), shared between DesktopWallpaperArt and LockPageBackgroundSync.
 *
 * Visual design principles (artistic authenticity > biological/physical realism):
 * - Zero hard-edged circular backings or dark insect outlines.
 * - Butterfly (幻月款): luminous pearlescent silhouette echoing the artwork's flowing wing shape,
 *   weakened body (no antennae/veins/dark contour), contour-following soft alpha glow, gentle
 *   wingbeat keeping 45%–65% minimum projected width (period 0.8–1.4s), slow organic curve drift
 *   (2%–5% screen width/s), and face-zone attenuation.
 * - Optical Stars (星夜款): slender elongated directional light rays with stable pinhole core
 *   (core scale 0.88–1.10x; rays & glow drive the bloom), subtle silver-blue / pale-gold
 *   dispersion, asynchronous 1.2–2.5s sparkle lifecycle (25% fade-in, 10% peak, 65% decay),
 *   minimal drift (<1% screen width/s), and face-zone avoidance.
 * - Portrait vs. Q-version (chibi) adaptation: portrait uses flowing fantasy wings & elongated
 *   iridescent rays; Q-version uses rounder simplified silhouettes & compact low-weight stars.
 */
final class WallpaperEffectRenderer {
    static final int EFFECT_SNOW = 0;
    static final int EFFECT_BUTTERFLY = 1;
    static final int EFFECT_STARS = 2;

    private static final int BUTTERFLY_COUNT_PORTRAIT = 9;
    private static final int BUTTERFLY_COUNT_CHIBI = 7;
    private static final int STAR_COUNT_PORTRAIT = 20;
    private static final int STAR_COUNT_CHIBI = 14;
    private static final int DUST_COUNT_PORTRAIT = 12;
    private static final int DUST_COUNT_CHIBI = 8;

    // Pearlescent butterfly palettes: {innerShade, midPearl, tipLight, haloTint}
    // Uses soft local chromatic tint at wing root for readability on bright areas without dark outlines.
    private static final int[][][] BUTTERFLY_PALETTES = {
            // 0: 雪景 (Glacier pearl / ice white)
            {
                    {0xB6D8FA, 0xEBF6FF, 0xFFFFFF, 0xC4E4FF},
                    {0xC2DDFC, 0xF2F9FF, 0xFFFFFF, 0xD4ECFF},
                    {0xA8CEFA, 0xE4F2FF, 0xF8FCFF, 0xB8DCFF}
            },
            // 1: 极光 (Aurora pearl / pale aqua)
            {
                    {0xAEE9F0, 0xE8FCFF, 0xFFFFFF, 0xB8F2F7},
                    {0xB6E0FA, 0xECF7FF, 0xFFFFFF, 0xC6E8FF},
                    {0xB8F0E6, 0xEEFFF9, 0xFFFFFF, 0xC4F5EC}
            },
            // 2: 幻月 / 紫境 (Moonlit pearlescent lavender / soft silver-white)
            {
                    {0xCABAF5, 0xF2ECFF, 0xFFFFFF, 0xD9CCFF},
                    {0xD6C0F7, 0xF7EEFF, 0xFFFFFF, 0xE3D1FF},
                    {0xBCC4F5, 0xEEF1FF, 0xFFFFFF, 0xCCD4FF}
            }
    };

    // Optical starlight outer ray tint table (25-slot weighted: ~68% silver-white, ~24% silver/cyan-blue, ~8% soft gold)
    private static final int[] STAR_COLORS_DEFAULT = {
            // 17 silver-white (68%)
            0xFFFFFF, 0xF4F8FF, 0xEEF5FF, 0xFFFFFF, 0xF2F7FF,
            0xFAFCFF, 0xEDF4FF, 0xFFFFFF, 0xF5F9FF, 0xEBF3FF,
            0xFFFFFF, 0xF3F8FF, 0xF7FAFF, 0xEFF6FF, 0xFFFFFF,
            0xF4F8FF, 0xF0F6FF,
            // 6 low-saturation silver/cyan-blue (24%)
            0xB2E2FF, 0xA6DCFF, 0xC0E8FF, 0x9ED6FF, 0xB8E4FF, 0xAEDEFF,
            // 2 soft champagne gold (8%)
            0xFFEDC8, 0xFFF2D4
    };

    private static final int[] STAR_COLORS_VIOLET = {
            // 17 silver-white (68%)
            0xFFFFFF, 0xF7F4FF, 0xF2EEFF, 0xFFFFFF, 0xF8F5FF,
            0xFCFAFF, 0xF1ECFF, 0xFFFFFF, 0xF6F2FF, 0xEFEAFF,
            0xFFFFFF, 0xF5F1FF, 0xF9F7FF, 0xF3EEFF, 0xFFFFFF,
            0xF7F4FF, 0xF2EDFF,
            // 6 soft silver-lilac / ice-blue (24%)
            0xD6C8FF, 0xC8CCFF, 0xDFCEFF, 0xBED4FF, 0xD2C4FF, 0xC4D0FF,
            // 2 soft champagne gold (8%)
            0xFFEDC8, 0xFFF2D4
    };

    private static final class ButterflySeed {
        final float x0;
        final float y0;
        final float vx;
        final float vy;
        final float swayAmpX;
        final float swayFreqX;
        final float swayPhaseX;
        final float swayAmpY;
        final float swayFreqY;
        final float swayPhaseY;
        final float flapPeriod;
        final float flapPhase;
        final float minWingScale;
        final float widthRatio;
        final boolean foreground;
        final int tintIndex;

        ButterflySeed(int i) {
            float r1 = hash(i * 23 + 1);
            float r2 = hash(i * 23 + 2);
            float r3 = hash(i * 23 + 3);
            float r4 = hash(i * 23 + 4);
            float r5 = hash(i * 23 + 5);
            float r6 = hash(i * 23 + 6);
            float r7 = hash(i * 23 + 7);
            float r8 = hash(i * 23 + 8);
            float r9 = hash(i * 23 + 9);

            x0 = r1;
            y0 = r2;
            foreground = (i == 1 || i == 5);
            // Main butterfly width 1.6%–3.4% of screen width; 2 foreground accents up to ~4.1%
            widthRatio = foreground
                    ? (0.036f + 0.005f * r3)
                    : (0.017f + 0.016f * r3);

            // Gentle drift speed: ~2.0%–4.6% of screen width per second
            float dir = (i % 2 == 0) ? 1f : -1f;
            float speedScale = foreground ? 1.12f : (0.78f + 0.32f * r4);
            vx = dir * (0.014f + 0.015f * r4) * speedScale;
            vy = -(0.015f + 0.016f * r5) * speedScale;

            // Low-frequency smooth curve undulation (no jitter)
            swayAmpX = (0.038f + 0.032f * r6) * speedScale;
            swayFreqX = 0.28f + 0.22f * r7;
            swayPhaseX = r8 * 6.2831853f;

            swayAmpY = (0.016f + 0.014f * r9) * speedScale;
            swayFreqY = 0.42f + 0.26f * r6;
            swayPhaseY = r2 * 6.2831853f;

            // Wingbeat period 0.85–1.38s; narrowest projected width 47%–62%
            flapPeriod = 0.85f + 0.53f * r7;
            flapPhase = r9 * 6.2831853f;
            minWingScale = 0.47f + 0.15f * r8;
            tintIndex = i % 3;
        }
    }

    private static final class StarSeed {
        final float activeDuration; // 1.2–2.5s single sparkle
        final float cyclePeriod;    // activeDuration + quiet rest interval
        final float timeOffset;
        final float rayRatio;       // primary ray half-length as fraction of screen width
        final float coreRatio;      // tiny pinhole core radius as fraction of screen width
        final float driftVx;        // < 0.7% screen width/s
        final float driftVy;        // < 0.5% screen width/s
        final boolean hero;         // elongated rays + subtle chromatic dispersion
        final int colorIndex;
        final int salt;

        StarSeed(int i) {
            float r1 = hash(i * 31 + 3);
            float r2 = hash(i * 31 + 7);
            float r3 = hash(i * 31 + 11);
            float r4 = hash(i * 31 + 13);
            float r5 = hash(i * 31 + 17);
            float r6 = hash(i * 31 + 19);

            hero = (i % 4 == 0);
            activeDuration = hero ? (1.65f + 0.80f * r1) : (1.20f + 1.05f * r1);
            float restDuration = hero ? (2.2f + 2.4f * r2) : (1.5f + 2.8f * r2);
            cyclePeriod = activeDuration + restDuration;
            timeOffset = r3 * cyclePeriod;

            // Slender optical ray length (hero stars have longer, fine rays like aurora.png)
            rayRatio = hero ? (0.024f + 0.016f * r4) : (0.011f + 0.011f * r4);
            coreRatio = hero ? (0.0024f + 0.0008f * r5) : (0.0017f + 0.0006f * r5);

            // Ultra-slow local drift (< 0.7% screen width/s)
            driftVx = (r5 - 0.5f) * 0.0065f;
            driftVy = (r6 - 0.5f) * 0.0045f;

            colorIndex = (int) (r2 * 1000f) % STAR_COLORS_DEFAULT.length;
            salt = i * 97 + 17;
        }
    }

    private static final class DustSeed {
        final float x;
        final float y;
        final float radiusRatio;
        final float period;
        final float phase;
        final int colorIndex;

        DustSeed(int i) {
            float r1 = hash(i * 37 + 5);
            float r2 = hash(i * 37 + 11);
            float r3 = hash(i * 37 + 17);
            float r4 = hash(i * 37 + 23);

            x = 0.05f + 0.90f * r1;
            // Bias micro-dust toward sky & ambient margins
            y = 0.04f + 0.76f * (r2 * r2 * 0.55f + r2 * 0.45f);
            radiusRatio = 0.0018f + 0.0016f * r3;
            period = 2.6f + 2.8f * r4;
            phase = r1 * 6.2831853f;
            colorIndex = i % STAR_COLORS_DEFAULT.length;
        }
    }

    private static final ButterflySeed[] BUTTERFLIES = new ButterflySeed[BUTTERFLY_COUNT_PORTRAIT];
    private static final StarSeed[] STARS = new StarSeed[STAR_COUNT_PORTRAIT];
    private static final DustSeed[] DUST = new DustSeed[DUST_COUNT_PORTRAIT];

    static {
        for (int i = 0; i < BUTTERFLY_COUNT_PORTRAIT; i++) {
            BUTTERFLIES[i] = new ButterflySeed(i);
        }
        for (int i = 0; i < STAR_COUNT_PORTRAIT; i++) {
            STARS[i] = new StarSeed(i);
        }
        for (int i = 0; i < DUST_COUNT_PORTRAIT; i++) {
            DUST[i] = new DustSeed(i);
        }
    }

    private final Paint wingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wingGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wingHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint streakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Portrait: flowing, slightly asymmetric pearlescent fantasy butterfly wings
    private final Path portraitForewing = new Path();
    private final Path portraitHindwing = new Path();
    private final Path portraitLeadingEdge = new Path();

    // Q-version: softer, rounder simplified pearlescent butterfly wings
    private final Path chibiForewing = new Path();
    private final Path chibiHindwing = new Path();

    // Slender optical ray needle path (normalized unit length along +X/-X, razor-thin waist)
    private final Path horizontalRayNeedle = new Path();
    private final Path verticalRayNeedle = new Path();

    // Pre-allocated unit-radius RadialGradients (zero per-frame allocations)
    private final RadialGradient whiteCoreGrad;
    private final RadialGradient softWhiteGlowGrad;
    private final RadialGradient softCyanGlowGrad;
    private final RadialGradient softLilacGlowGrad;
    private final RadialGradient softGoldGlowGrad;

    // Pre-allocated normalized ray fade gradients (center bright -> tip alpha=0 at r=1)
    private final RadialGradient whiteRayGrad;
    private final RadialGradient cyanRayGrad;
    private final RadialGradient lilacRayGrad;
    private final RadialGradient goldRayGrad;

    // Pre-allocated wing pearlescent gradients per palette & tint (normalized to unit wing box)
    private final LinearGradient[][] wingGradients = new LinearGradient[3][3];
    // Pre-allocated unit-length shooting star gradients & reusable local matrix (zero per-frame allocations)
    private final LinearGradient shootingStarDefaultGrad = makeShootingStarGradient(0xB8E6FF);
    private final LinearGradient shootingStarVioletGrad = makeShootingStarGradient(0xD8CCFF);
    private final Matrix shootingStarMatrix = new Matrix();
    private final long startTimeMs = SystemClock.uptimeMillis();

    WallpaperEffectRenderer() {
        wingPaint.setStyle(Paint.Style.FILL);
        wingGlowPaint.setStyle(Paint.Style.FILL);
        wingHighlightPaint.setStyle(Paint.Style.STROKE);
        wingHighlightPaint.setStrokeCap(Paint.Cap.ROUND);
        bodyPaint.setStyle(Paint.Style.FILL);

        glowPaint.setStyle(Paint.Style.FILL);
        rayPaint.setStyle(Paint.Style.FILL);
        corePaint.setStyle(Paint.Style.FILL);
        streakPaint.setStyle(Paint.Style.STROKE);
        streakPaint.setStrokeCap(Paint.Cap.ROUND);

        buildButterflyPaths();
        buildOpticalRayPaths();

        whiteCoreGrad = new RadialGradient(
                0f, 0f, 1f,
                new int[]{0xFFFFFFFF, 0xEAFFFFFF, 0x66FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.34f, 0.70f, 1f},
                Shader.TileMode.CLAMP);

        softWhiteGlowGrad = makeSoftGlowGradient(0xFFFFFF);
        softCyanGlowGrad = makeSoftGlowGradient(0xAEE2FF);
        softLilacGlowGrad = makeSoftGlowGradient(0xD8CCFF);
        softGoldGlowGrad = makeSoftGlowGradient(0xFFEBC4);

        whiteRayGrad = makeOpticalRayGradient(0xFFFFFF, 0xE6F0FF);
        cyanRayGrad = makeOpticalRayGradient(0xFFFFFF, 0xA6DEFF);
        lilacRayGrad = makeOpticalRayGradient(0xFFFFFF, 0xD2C6FF);
        goldRayGrad = makeOpticalRayGradient(0xFFFFFF, 0xFFE9BA);

        for (int p = 0; p < 3; p++) {
            for (int t = 0; t < 3; t++) {
                int[] pal = BUTTERFLY_PALETTES[p][t];
                wingGradients[p][t] = new LinearGradient(
                        0f, 0.12f, 1.02f, -0.78f,
                        new int[]{
                                argb(215, pal[0]),
                                argb(236, pal[1]),
                                argb(252, pal[2])
                        },
                        new float[]{0f, 0.46f, 1f},
                        Shader.TileMode.CLAMP);
            }
        }
    }

    private static LinearGradient makeShootingStarGradient(int tailRgb) {
        return new LinearGradient(
                0f, 0f, 1f, 0f,
                new int[]{
                        argb(205, 0xFFFFFF),
                        argb(72, tailRgb),
                        0x00FFFFFF
                },
                new float[]{0f, 0.40f, 1f},
                Shader.TileMode.CLAMP);
    }

    private static RadialGradient makeSoftGlowGradient(int rgb) {
        return new RadialGradient(
                0f, 0f, 1f,
                new int[]{
                        argb(128, rgb),
                        argb(46, rgb),
                        argb(10, rgb),
                        argb(0, rgb)
                },
                new float[]{0f, 0.30f, 0.65f, 1f},
                Shader.TileMode.CLAMP);
    }

    private static RadialGradient makeOpticalRayGradient(int coreRgb, int outerRgb) {
        return new RadialGradient(
                0f, 0f, 1f,
                new int[]{
                        argb(255, coreRgb),
                        argb(215, coreRgb),
                        argb(105, outerRgb),
                        argb(24, outerRgb),
                        argb(0, outerRgb)
                },
                new float[]{0f, 0.16f, 0.46f, 0.78f, 1f},
                Shader.TileMode.CLAMP);
    }

    private void buildButterflyPaths() {
        // Portrait forewing: graceful sweeping fantasy silhouette echoing violet.png
        portraitForewing.reset();
        portraitForewing.moveTo(0f, -0.10f);
        portraitForewing.cubicTo(0.28f, -0.58f, 0.84f, -0.96f, 1.08f, -0.68f);
        portraitForewing.cubicTo(1.18f, -0.50f, 1.00f, -0.06f, 0.72f, 0.12f);
        portraitForewing.cubicTo(0.46f, 0.24f, 0.16f, 0.14f, 0f, 0.06f);
        portraitForewing.close();

        // Portrait hindwing: flowing, softly tapered lower wing
        portraitHindwing.reset();
        portraitHindwing.moveTo(0f, 0.04f);
        portraitHindwing.cubicTo(0.26f, 0.06f, 0.68f, 0.18f, 0.76f, 0.48f);
        portraitHindwing.cubicTo(0.80f, 0.68f, 0.58f, 0.90f, 0.38f, 0.84f);
        portraitHindwing.cubicTo(0.20f, 0.76f, 0.08f, 0.50f, 0f, 0.28f);
        portraitHindwing.close();

        // Delicate luminous leading edge shimmer (no realistic wing veins)
        portraitLeadingEdge.reset();
        portraitLeadingEdge.moveTo(0.06f, -0.12f);
        portraitLeadingEdge.cubicTo(0.32f, -0.52f, 0.78f, -0.84f, 1.01f, -0.64f);

        // Q-version forewing: rounder, simpler pearlescent fairy silhouette
        chibiForewing.reset();
        chibiForewing.moveTo(0f, -0.08f);
        chibiForewing.cubicTo(0.24f, -0.56f, 0.78f, -0.78f, 0.94f, -0.44f);
        chibiForewing.cubicTo(1.02f, -0.22f, 0.82f, 0.12f, 0.52f, 0.16f);
        chibiForewing.cubicTo(0.28f, 0.20f, 0.10f, 0.10f, 0f, 0.06f);
        chibiForewing.close();

        // Q-version hindwing: soft rounded teardrop
        chibiHindwing.reset();
        chibiHindwing.moveTo(0f, 0.05f);
        chibiHindwing.cubicTo(0.24f, 0.08f, 0.58f, 0.24f, 0.60f, 0.50f);
        chibiHindwing.cubicTo(0.60f, 0.72f, 0.36f, 0.80f, 0.18f, 0.68f);
        chibiHindwing.cubicTo(0.08f, 0.58f, 0.02f, 0.38f, 0f, 0.24f);
        chibiHindwing.close();
    }

    private void buildOpticalRayPaths() {
        // Ultra-slender tapered light needle (minimal solid center area — looks like optical flare, not UI icon)
        float w = 0.042f;
        horizontalRayNeedle.reset();
        horizontalRayNeedle.moveTo(-1f, 0f);
        horizontalRayNeedle.quadTo(-0.18f, -w, 0f, -w * 1.15f);
        horizontalRayNeedle.quadTo(0.18f, -w, 1f, 0f);
        horizontalRayNeedle.quadTo(0.18f, w, 0f, w * 1.15f);
        horizontalRayNeedle.quadTo(-0.18f, w, -1f, 0f);
        horizontalRayNeedle.close();

        verticalRayNeedle.reset();
        verticalRayNeedle.moveTo(0f, -1f);
        verticalRayNeedle.quadTo(w, -0.18f, w * 1.15f, 0f);
        verticalRayNeedle.quadTo(w, 0.18f, 0f, 1f);
        verticalRayNeedle.quadTo(-w, 0.18f, -w * 1.15f, 0f);
        verticalRayNeedle.quadTo(-w, -0.18f, 0f, -1f);
        verticalRayNeedle.close();
    }

    static boolean isDesktopSnowPath(String path) {
        if (path == null) {
            return false;
        }
        String normalized = path.replace('\\', '/');
        return normalized.startsWith("source/img_") && normalized.endsWith(".png");
    }

    static boolean isLockSnowPath(String path) {
        if (path == null) {
            return false;
        }
        String normalized = path.replace('\\', '/');
        return normalized.contains("snow_4s/img_") && normalized.endsWith(".png");
    }

    static int resolveEffect(int preference, int lockVariant, int portraitVariant) {
        if (preference == ThemePreferences.WALLPAPER_EFFECT_BUTTERFLY) {
            return EFFECT_BUTTERFLY;
        }
        if (preference == ThemePreferences.WALLPAPER_EFFECT_STARS) {
            return EFFECT_STARS;
        }
        if (preference == ThemePreferences.WALLPAPER_EFFECT_FOLLOW) {
            int variant = resolvePaletteVariant(lockVariant, portraitVariant);
            if (variant == 1) {
                return EFFECT_STARS;
            }
            if (variant == 2) {
                return EFFECT_BUTTERFLY;
            }
            return EFFECT_SNOW;
        }
        return EFFECT_SNOW;
    }

    static int resolvePaletteVariant(int lockVariant, int portraitVariant) {
        if (lockVariant >= 0 && lockVariant <= 2) {
            return lockVariant;
        }
        if (portraitVariant >= 0 && portraitVariant <= 2) {
            return portraitVariant;
        }
        return 0;
    }

    void draw(Canvas canvas, Rect bounds, int effect, int paletteVariant) {
        draw(canvas, bounds, effect, paletteVariant, false);
    }

    void draw(Canvas canvas, Rect bounds, int effect, int paletteVariant, boolean isChibi) {
        if (canvas == null || bounds == null || bounds.width() <= 0 || bounds.height() <= 0) {
            return;
        }
        if (effect != EFFECT_BUTTERFLY && effect != EFFECT_STARS) {
            return;
        }
        float elapsedSec = (SystemClock.uptimeMillis() - startTimeMs) / 1000f;
        int safeVariant = (paletteVariant >= 0 && paletteVariant <= 2) ? paletteVariant : 0;

        int save = canvas.save();
        canvas.clipRect(bounds);
        canvas.translate(bounds.left, bounds.top);
        if (effect == EFFECT_BUTTERFLY) {
            drawButterflies(canvas, bounds.width(), bounds.height(), elapsedSec, safeVariant, isChibi);
        } else {
            drawStars(canvas, bounds.width(), bounds.height(), elapsedSec, safeVariant, isChibi);
        }
        canvas.restoreToCount(save);
    }

    private void drawButterflies(Canvas canvas, float w, float h, float t, int variant, boolean isChibi) {
        int[][] palette = BUTTERFLY_PALETTES[variant];
        int count = isChibi ? BUTTERFLY_COUNT_CHIBI : BUTTERFLY_COUNT_PORTRAIT;
        float aspect = (h > 0f) ? (w / h) : 0.45f;
        Path forewing = isChibi ? chibiForewing : portraitForewing;
        Path hindwing = isChibi ? chibiHindwing : portraitHindwing;

        for (int i = 0; i < count; i++) {
            ButterflySeed s = BUTTERFLIES[i];

            // Continuous low-frequency organic curve flight (2%–5% screen width/s)
            float xNorm = wrap01(s.x0 + s.vx * t + s.swayAmpX * (float) Math.sin(t * s.swayFreqX + s.swayPhaseX));
            float yNorm = wrap01(s.y0 + s.vy * aspect * t + s.swayAmpY * (float) Math.sin(t * s.swayFreqY + s.swayPhaseY));

            float edgeAlpha = edgeFade(xNorm, 0.08f) * edgeFade(yNorm, 0.08f);
            if (edgeAlpha <= 0.01f) {
                continue;
            }

            // Gently attenuate when passing across the character's face area so it never distracts
            float faceFactor = faceClearanceFactor(xNorm, yNorm, isChibi, 0.28f);
            float baseAlpha = (isChibi ? 0.78f : (s.foreground ? 0.90f : 0.82f)) * edgeAlpha * faceFactor;
            if (baseAlpha <= 0.02f) {
                continue;
            }

            // Analytical smooth velocity vector for natural heading (zero per-frame jitter)
            float dxPerSec = s.vx + s.swayAmpX * s.swayFreqX * (float) Math.cos(t * s.swayFreqX + s.swayPhaseX);
            float dyPerSec = s.vy * aspect + s.swayAmpY * s.swayFreqY * (float) Math.cos(t * s.swayFreqY + s.swayPhaseY);
            float headingDeg = (float) Math.toDegrees(Math.atan2(dyPerSec * h, dxPerSec * w)) + 90f;

            // Gentle wingbeat: period 0.85–1.38s, narrowest projection 47%–62% (never flat line or flip)
            float omega = 6.2831853f / s.flapPeriod;
            float phase = t * omega + s.flapPhase;
            float rawWave = 0.5f + 0.5f * (float) Math.sin(phase);
            float smoothWave = rawWave * rawWave * (3f - 2f * rawWave);
            float foreFlapX = s.minWingScale + (1f - s.minWingScale) * smoothWave;

            // Slight graceful lag on hindwing
            float hindWave = 0.5f + 0.5f * (float) Math.sin(phase - 0.22f);
            float hindSmooth = hindWave * hindWave * (3f - 2f * hindWave);
            float hindMin = Math.min(0.68f, s.minWingScale + 0.06f);
            float hindFlapX = hindMin + (1f - hindMin) * hindSmooth;

            // Subtle artistic asymmetry between left and right wings (3/4 viewing angle)
            float sideBias = (dxPerSec >= 0f) ? 0.06f : -0.06f;
            float leftScaleX = Math.max(0.45f, foreFlapX * (1f - sideBias));
            float rightScaleX = Math.max(0.45f, foreFlapX * (1f + sideBias));
            float leftHindX = Math.max(0.48f, hindFlapX * (1f - sideBias));
            float rightHindX = Math.max(0.48f, hindFlapX * (1f + sideBias));

            // Butterfly half-span (total width ≈ 1.7%–3.4% of screen width; slightly smaller on Q-version)
            float halfSpan = w * s.widthRatio * (isChibi ? 0.44f : 0.50f);
            // Tiny gentle buoyancy lift synced with downstroke
            float liftPx = (0.5f - smoothWave) * halfSpan * 0.10f;
            float px = xNorm * w;
            float py = yNorm * h + liftPx;

            int[] pal = palette[s.tintIndex];
            LinearGradient wingGrad = wingGradients[variant][s.tintIndex];

            canvas.save();
            canvas.translate(px, py);
            canvas.rotate(headingDeg);

            // 1. Contour-following pearlescent alpha glow (moves with wings — zero circular backing)
            int outerHaloAlpha = clampAlpha((isChibi ? 28 : 42) * baseAlpha);
            int innerHaloAlpha = clampAlpha((isChibi ? 52 : 76) * baseAlpha);
            drawWingSilhouettePair(canvas, forewing, hindwing, halfSpan * 1.20f,
                    leftScaleX, rightScaleX, leftHindX, rightHindX,
                    argb(outerHaloAlpha, pal[3]), wingGlowPaint);
            drawWingSilhouettePair(canvas, forewing, hindwing, halfSpan * 1.09f,
                    leftScaleX, rightScaleX, leftHindX, rightHindX,
                    argb(innerHaloAlpha, pal[2]), wingGlowPaint);

            // 2. Main luminous pearlescent wing pair (unified fantasy silhouette, no veins / no dark outline)
            wingPaint.setShader(wingGrad);
            wingPaint.setAlpha(clampAlpha(232 * baseAlpha));
            drawHingedWing(canvas, forewing, hindwing, halfSpan, -1f, leftScaleX, leftHindX, wingPaint);
            drawHingedWing(canvas, forewing, hindwing, halfSpan, 1f, rightScaleX, rightHindX, wingPaint);
            wingPaint.setShader(null);

            // 3. Soft leading-edge pearl shimmer on portrait butterflies
            if (!isChibi) {
                wingHighlightPaint.setColor(argb(clampAlpha(145 * baseAlpha * (0.65f + 0.35f * smoothWave)), 0xFFFFFF));
                wingHighlightPaint.setStrokeWidth(Math.max(0.045f, 1.1f / Math.max(1f, halfSpan)));
                drawLeadingShimmer(canvas, portraitLeadingEdge, halfSpan, -1f, leftScaleX, wingHighlightPaint);
                drawLeadingShimmer(canvas, portraitLeadingEdge, halfSpan, 1f, rightScaleX, wingHighlightPaint);
            }

            // 4. Weakened luminous center axis (delicate pearl sliver — no insect head or antennae)
            bodyPaint.setColor(argb(clampAlpha(175 * baseAlpha), pal[2]));
            float axisW = halfSpan * 0.055f;
            float axisH = halfSpan * 0.30f;
            canvas.drawOval(-axisW, -axisH * 0.72f, axisW, axisH, bodyPaint);

            canvas.restore();
        }
    }

    private void drawWingSilhouettePair(Canvas canvas, Path forewing, Path hindwing, float scale,
            float leftScaleX, float rightScaleX, float leftHindX, float rightHindX,
            int color, Paint paint) {
        paint.setShader(null);
        paint.setColor(color);
        drawHingedWing(canvas, forewing, hindwing, scale, -1f, leftScaleX, leftHindX, paint);
        drawHingedWing(canvas, forewing, hindwing, scale, 1f, rightScaleX, rightHindX, paint);
    }

    private void drawHingedWing(Canvas canvas, Path forewing, Path hindwing, float scale,
            float side, float foreScaleX, float hindScaleX, Paint paint) {
        // Hindwing slightly behind forewing
        canvas.save();
        canvas.scale(side * scale * hindScaleX, scale);
        canvas.drawPath(hindwing, paint);
        canvas.restore();

        // Forewing
        canvas.save();
        canvas.scale(side * scale * foreScaleX, scale);
        canvas.drawPath(forewing, paint);
        canvas.restore();
    }

    private void drawLeadingShimmer(Canvas canvas, Path edgePath, float scale,
            float side, float foreScaleX, Paint paint) {
        canvas.save();
        canvas.scale(side * scale * foreScaleX, scale);
        canvas.drawPath(edgePath, paint);
        canvas.restore();
    }

    private void drawStars(Canvas canvas, float w, float h, float t, int variant, boolean isChibi) {
        int[] palette = (variant == 2) ? STAR_COLORS_VIOLET : STAR_COLORS_DEFAULT;
        int starCount = isChibi ? STAR_COUNT_CHIBI : STAR_COUNT_PORTRAIT;
        int dustCount = isChibi ? DUST_COUNT_CHIBI : DUST_COUNT_PORTRAIT;

        // 1. Subtle stationary micro-dust pinpricks for sky depth
        for (int i = 0; i < dustCount; i++) {
            DustSeed d = DUST[i];
            float breath = 0.5f + 0.5f * (float) Math.sin((6.2831853f / d.period) * t + d.phase);
            float env = breath * breath;
            float faceFactor = faceClearanceFactor(d.x, d.y, isChibi, 0.15f);
            float alpha = (isChibi ? 0.34f : 0.48f) * env * faceFactor;
            if (alpha <= 0.03f) {
                continue;
            }
            float x = d.x * w;
            float y = d.y * h;
            float r = Math.max(1.4f, w * d.radiusRatio);
            int rgb = palette[d.colorIndex];
            drawSoftRadialGlow(canvas, x, y, r * 2.8f, glowGradientForColor(rgb, variant), alpha * 0.45f);
            drawSoftRadialGlow(canvas, x, y, r, whiteCoreGrad, alpha);
        }

        // 2. Optical diffraction stars: slender rays + stable core + asynchronous 1.2–2.5s sparkle
        for (int i = 0; i < starCount; i++) {
            StarSeed s = STARS[i];
            float shifted = t + s.timeOffset;
            int cycle = (int) Math.floor(shifted / s.cyclePeriod);
            float localTime = shifted - cycle * s.cyclePeriod;
            if (localTime < 0f || localTime >= s.activeDuration) {
                continue;
            }

            float p = localTime / s.activeDuration;
            float env = sparkleEnvelope(p);
            if (env <= 0.015f) {
                continue;
            }

            // Deterministic constrained respawn position per cycle (biased to sky & margins)
            float baseX = 0.06f + 0.88f * hash(cycle * 53 + s.salt);
            float rawY = hash(cycle * 71 + s.salt + 19);
            float baseY = 0.04f + 0.72f * (rawY * rawY * 0.58f + rawY * 0.42f);

            // Ultra-slow local drift (< 0.7% screen width/s)
            float xNorm = baseX + s.driftVx * localTime;
            float yNorm = baseY + s.driftVy * localTime;
            float edge = edgeFade(xNorm, 0.04f) * edgeFade(yNorm, 0.04f);
            // Strongly avoid flashing over the character's face
            float faceFactor = faceClearanceFactor(xNorm, yNorm, isChibi, 0.08f);
            float intensity = env * edge * faceFactor;
            if (intensity <= 0.02f) {
                continue;
            }

            float x = xNorm * w;
            float y = yNorm * h;
            int rgb = palette[s.colorIndex];

            // Core stays nearly constant (0.88x–1.10x); ray length & glow drive the flash
            float coreScale = 0.88f + 0.22f * env;
            float rayGrowth = 0.24f + 0.76f * (float) Math.pow(env, 0.82);
            float chibiScale = isChibi ? 0.70f : 1.0f;

            float baseRay = w * s.rayRatio * chibiScale * rayGrowth;
            float coreR = Math.max(1.8f, w * s.coreRatio * (isChibi ? 0.85f : 1.0f) * coreScale);

            // 2a. Soft continuous atmospheric halo (no circular rim)
            float haloR = baseRay * (isChibi ? 0.42f : 0.52f);
            drawSoftRadialGlow(canvas, x, y, haloR, glowGradientForColor(rgb, variant),
                    intensity * (isChibi ? 0.42f : 0.56f));

            // 2b. Slender directional light rays (vertical slightly longer than horizontal like optical flare)
            float vRay = baseRay * (isChibi ? 1.0f : 1.18f);
            float hRay = baseRay * (isChibi ? 0.92f : 0.86f);
            RadialGradient rayGrad = rayGradientForColor(rgb, variant);

            // Subtle chromatic dispersion fringe on portrait hero stars (echoing aurora.png iridescence)
            if (!isChibi && s.hero && env > 0.22f) {
                float dispAlpha = intensity * 0.34f;
                drawOpticalCross(canvas, x + 1.1f, y - 0.6f, hRay * 1.04f, vRay * 1.04f,
                        cyanRayGrad, dispAlpha);
                drawOpticalCross(canvas, x - 1.1f, y + 0.6f, hRay * 0.96f, vRay * 0.96f,
                        (variant == 2) ? lilacRayGrad : goldRayGrad, dispAlpha * 0.72f);
            }

            // Primary slender optical cross
            drawOpticalCross(canvas, x, y, hRay, vRay, rayGrad, intensity * (isChibi ? 0.84f : 0.96f));

            // Faint 45° secondary diffraction rays on portrait hero stars
            if (!isChibi && s.hero && env > 0.30f) {
                float diagLen = baseRay * 0.38f;
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(45f);
                drawOpticalCross(canvas, 0f, 0f, diagLen, diagLen, rayGrad, intensity * 0.34f);
                canvas.restore();
            }

            // 2c. Crisp pure-white pinhole core (stable size)
            drawSoftRadialGlow(canvas, x, y, coreR * 1.6f, whiteCoreGrad, intensity * 0.98f);
        }

        // 3. Occasional delicate shooting star (portrait only, rare & understated)
        if (!isChibi) {
            drawShootingStar(canvas, w, h, t, variant);
        }
    }

    private void drawOpticalCross(Canvas canvas, float cx, float cy, float hLen, float vLen,
            RadialGradient rayGrad, float alpha) {
        int a = clampAlpha(255 * alpha);
        if (a <= 2 || hLen <= 1f || vLen <= 1f) {
            return;
        }
        rayPaint.setShader(rayGrad);
        rayPaint.setAlpha(a);

        // Horizontal slender needle
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(hLen, hLen);
        canvas.drawPath(horizontalRayNeedle, rayPaint);
        canvas.restore();

        // Vertical slender needle
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(vLen, vLen);
        canvas.drawPath(verticalRayNeedle, rayPaint);
        canvas.restore();

        rayPaint.setShader(null);
    }

    private void drawSoftRadialGlow(Canvas canvas, float cx, float cy, float radius,
            RadialGradient grad, float alpha) {
        int a = clampAlpha(255 * alpha);
        if (a <= 1 || radius <= 0.5f) {
            return;
        }
        glowPaint.setShader(grad);
        glowPaint.setAlpha(a);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(radius, radius);
        canvas.drawCircle(0f, 0f, 1f, glowPaint);
        canvas.restore();
        glowPaint.setShader(null);
    }

    private void drawShootingStar(Canvas canvas, float w, float h, float t, int variant) {
        float period = 11.5f;
        float duration = 0.88f;
        int cycle = (int) Math.floor(t / period);
        float local = t - cycle * period;
        if (local < 0f || local > duration) {
            return;
        }
        float p = local / duration;
        float fade = (float) Math.sin(p * Math.PI);
        float startX = w * (0.14f + 0.56f * hash(cycle * 41 + 9));
        float startY = h * (0.04f + 0.14f * hash(cycle * 41 + 17));
        float dx = w * 0.24f;
        float dy = h * 0.11f;
        float headX = startX + dx * p;
        float headY = startY + dy * p;
        float tailP = Math.max(0f, p - 0.34f);
        float tailX = startX + dx * tailP;
        float tailY = startY + dy * tailP;

        float segDx = tailX - headX;
        float segDy = tailY - headY;
        float len = (float) Math.hypot(segDx, segDy);
        if (len < 1e-3f || !Float.isFinite(len)) {
            return;
        }
        LinearGradient grad = (variant == 2) ? shootingStarVioletGrad : shootingStarDefaultGrad;
        shootingStarMatrix.reset();
        shootingStarMatrix.setScale(len, 1f);
        shootingStarMatrix.postRotate((float) Math.toDegrees(Math.atan2(segDy, segDx)));
        shootingStarMatrix.postTranslate(headX, headY);
        grad.setLocalMatrix(shootingStarMatrix);
        streakPaint.setShader(grad);
        streakPaint.setAlpha(clampAlpha(255f * fade));







        streakPaint.setStrokeWidth(Math.max(1.2f, w * 0.0016f));
        try {
            canvas.drawLine(tailX, tailY, headX, headY, streakPaint);
        } finally {
            streakPaint.setShader(null);
            streakPaint.setAlpha(255);
        }

        drawSoftRadialGlow(canvas, headX, headY, Math.max(3.0f, w * 0.0045f), whiteCoreGrad, fade * 0.85f);
    }

    private RadialGradient glowGradientForColor(int rgb, int variant) {
        int r = Color.red(rgb);
        int g = Color.green(rgb);
        int b = Color.blue(rgb);
        if (r > b + 16) {
            return softGoldGlowGrad;
        }
        if (b > r + 14) {
            return (variant == 2 && r > g) ? softLilacGlowGrad : softCyanGlowGrad;
        }
        return softWhiteGlowGrad;
    }

    private RadialGradient rayGradientForColor(int rgb, int variant) {
        int r = Color.red(rgb);
        int g = Color.green(rgb);
        int b = Color.blue(rgb);
        if (r > b + 16) {
            return goldRayGrad;
        }
        if (b > r + 14) {
            return (variant == 2 && r > g) ? lilacRayGrad : cyanRayGrad;
        }
        return whiteRayGrad;
    }

    /**
     * Sparkle envelope matching spec:
     * - 0%–25%: smooth fade-in
     * - 25%–35%: brief luminous peak
     * - 35%–100%: graceful tail decay
     */
    private static float sparkleEnvelope(float p) {
        if (p <= 0f || p >= 1f) {
            return 0f;
        }
        if (p < 0.25f) {
            float u = p / 0.25f;
            return u * u * (3f - 2f * u);
        }
        if (p < 0.35f) {
            float u = (p - 0.25f) / 0.10f;
            return 0.96f + 0.04f * (float) Math.sin(u * Math.PI);
        }
        float u = (p - 0.35f) / 0.65f;
        float rem = 1f - u;
        return rem * rem * (0.45f + 0.55f * rem);
    }

    /**
     * Softly attenuates alpha over the character's face region so effects never obscure the face.
     */
    private static float faceClearanceFactor(float xNorm, float yNorm, boolean isChibi, float minAlpha) {
        float cx = 0.50f;
        float cy = isChibi ? 0.44f : 0.33f;
        float rx = isChibi ? 0.26f : 0.23f;
        float ry = isChibi ? 0.14f : 0.12f;
        float dx = (xNorm - cx) / rx;
        float dy = (yNorm - cy) / ry;
        float d2 = dx * dx + dy * dy;
        if (d2 >= 1.56f) {
            return 1f;
        }
        if (d2 <= 0.49f) {
            return minAlpha;
        }
        float d = (float) Math.sqrt(d2);
        float u = (d - 0.70f) / 0.55f;
        float smooth = u * u * (3f - 2f * u);
        return minAlpha + (1f - minAlpha) * smooth;
    }

    private static float edgeFade(float v, float margin) {
        if (v <= 0f || v >= 1f) {
            return 0f;
        }
        if (v < margin) {
            float u = v / margin;
            return u * u * (3f - 2f * u);
        }
        if (v > 1f - margin) {
            float u = (1f - v) / margin;
            return u * u * (3f - 2f * u);
        }
        return 1f;
    }

    private static float wrap01(float v) {
        float m = v % 1f;
        return m < 0f ? m + 1f : m;
    }

    private static int clampAlpha(float alpha) {
        if (alpha <= 0f) {
            return 0;
        }
        if (alpha >= 255f) {
            return 255;
        }
        return (int) alpha;
    }

    private static int argb(int alpha, int rgb) {
        return ((alpha & 0xFF) << 24) | (rgb & 0x00FFFFFF);
    }

    private static float hash(int n) {
        int x = n * 0x27d4eb2d;
        x = (x ^ (x >>> 15)) * 0x85ebca6b;
        x = x ^ (x >>> 13);
        return (x & 0x7fffffff) / (float) 0x7fffffff;
    }
}
