package io.github.notificationglass;

import android.content.res.Resources;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class ThemeBackgrounds {
    static final int DARK_PANEL = 0xff293d59;
    static final int NIGHT_BRIGHTNESS = 0x92;
    static final LightingColorFilter NIGHT_FILTER = new LightingColorFilter(
            0xff000000 | NIGHT_BRIGHTNESS * 0x010101, 0);
    static final String SLIDER = "quicksettings_slider_bg";
    static final String HIGHLIGHT_INACTIVE = "status_bar_qs_highlighttile_bg_inactive";
    static final String MEDIA_ACTIVE = "status_bar_qs_media_bg_active";
    static final String MEDIA_INACTIVE = "status_bar_qs_media_bg_inactive";
    private static final File THEME = new File("/data/theme/com.android.systemui");
    static final String DAY = "res/drawable-xxhdpi/";
    static final String NIGHT = "res/drawable-night-xxhdpi/";

    private final Map<String, Bitmap> images = new HashMap<>();
    private final Map<Bitmap, Bitmap> tileImages = new HashMap<>();
    private final Map<Bitmap, Bitmap> reshapedImages = new HashMap<>();
    private long nextCheck;
    private long modified = -1;
    private long size = -1;
    private boolean applied;
    private volatile boolean followNightMode;
    private volatile int nightMode = Configuration.UI_MODE_NIGHT_UNDEFINED;
    private volatile ColorFilter accentFilter;
    private int accentColor = -1;
    private int backdropColor = 0x234c8c;
    private boolean chibiPalette;
    private volatile int ornamentType = ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
    private volatile int cornerRadiusDp;
    private volatile boolean moduleEnabled = true;
    private volatile boolean autoBrightnessDim;
    private volatile boolean muteVolumeDim;
    private volatile boolean largeTileGlow;
    private volatile boolean tileLiquidGlass;
    private volatile boolean sliderLiquidEffect;
    private final Shader[] sliderGradients = new Shader[2];
    private int sliderParamsKey = Integer.MIN_VALUE;
    private final Bitmap[] inactiveSliders = new Bitmap[2];
    private final Bitmap[] dimmedSliders = new Bitmap[2];
    private final Bitmap[] ongoingGradients = new Bitmap[2];
    private final Bitmap[] ongoingSnowflakes = new Bitmap[2];
    private final WeakHashMap<View, ViewOutlineProvider> originalOutlines = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> originalClipToOutline = new WeakHashMap<>();
    private final WeakHashMap<View, TileGlowDrawable> tileGlows = new WeakHashMap<>();
    private record CornerSample(int generation, float ratio) {}
    private static final WeakHashMap<Bitmap, CornerSample> bitmapCornerRatios = new WeakHashMap<>();

    synchronized void setCornerRadiusDp(int radiusDp) {
        int clamped = Math.max(0, Math.min(ThemePreferences.QS_CORNER_MAX, radiusDp));
        if (cornerRadiusDp == clamped) {
            return;
        }
        cornerRadiusDp = clamped;
        tileImages.clear();
        reshapedImages.clear();
        inactiveSliders[0] = null;
        inactiveSliders[1] = null;
        dimmedSliders[0] = null;
        dimmedSliders[1] = null;
        ongoingGradients[0] = null;
        ongoingGradients[1] = null;
        ongoingSnowflakes[0] = null;
        ongoingSnowflakes[1] = null;
    }

    int cornerRadiusDp() {
        return cornerRadiusDp;
    }

    void setAutoBrightnessDim(boolean enabled) {
        autoBrightnessDim = enabled;
    }

    boolean autoBrightnessDim() {
        return autoBrightnessDim;
    }

    void setMuteVolumeDim(boolean enabled) {
        muteVolumeDim = enabled;
    }

    boolean muteVolumeDim() {
        return muteVolumeDim;
    }

    void setModuleEnabled(boolean enabled) {
        moduleEnabled = enabled;
    }

    void setLargeTileGlow(boolean enabled) {
        largeTileGlow = enabled;
    }

    boolean largeTileGlow() {
        return largeTileGlow;
    }

    void setTileLiquidGlass(boolean enabled) {
        tileLiquidGlass = enabled;
    }

    boolean tileLiquidGlass() {
        return tileLiquidGlass;
    }

    void setSliderLiquidEffect(boolean enabled) {
        sliderLiquidEffect = enabled;
    }

    boolean sliderLiquidEffect() {
        return moduleEnabled && sliderLiquidEffect;
    }

    void syncTileLiquidGlass(View target, boolean show, float cornerRadiusPx,
            LockWallpaper follow, boolean stockTile) {
        syncTileLiquidGlass(target, show, cornerRadiusPx, follow, stockTile, 0f);
    }

    void syncTileLiquidGlass(View target, boolean show, float cornerRadiusPx,
            LockWallpaper follow, boolean stockTile, boolean suppressSpecular) {
        syncTileLiquidGlass(target, show, cornerRadiusPx, 0f, false, follow, stockTile, 0f, null,
                suppressSpecular);
    }

    void syncTileLiquidGlass(View target, boolean show, float cornerRadiusPx,
            LockWallpaper follow, boolean stockTile, float insetRatio) {
        syncTileLiquidGlass(target, show, cornerRadiusPx, 0f, false, follow, stockTile, insetRatio, null,
                false);
    }

    void syncTileLiquidGlass(View target, boolean show, float explicitCornerPx, float fallbackCornerPx,
            boolean autoMeasure, LockWallpaper follow, boolean stockTile, float insetRatio,
            Supplier<Drawable> cornerSource) {
        syncTileLiquidGlass(target, show, explicitCornerPx, fallbackCornerPx, autoMeasure, follow,
                stockTile, insetRatio, cornerSource, false);
    }

    void syncTileLiquidGlass(View target, boolean show, float explicitCornerPx, float fallbackCornerPx,
            boolean autoMeasure, LockWallpaper follow, boolean stockTile, float insetRatio,
            Supplier<Drawable> cornerSource, boolean suppressSpecular) {
        if (target == null) {
            return;
        }
        Drawable current = target.getBackground();
        boolean visible = moduleEnabled && show && tileLiquidGlass;
        if (!visible) {
            if (current instanceof TileLiquidGlassDrawable wrapped) {
                Drawable inner = wrapped.getDrawable();
                target.setBackground(inner);
                target.invalidate();
            }
            return;
        }
        if (current instanceof TileLiquidGlassDrawable wrapped) {
            wrapped.configure(explicitCornerPx, fallbackCornerPx, autoMeasure,
                    systemNight(target.getResources()), follow, insetRatio, cornerSource, suppressSpecular);
            target.invalidate();
            return;
        }
        TileLiquidGlassDrawable wrapped = new TileLiquidGlassDrawable(target, current);
        wrapped.configure(explicitCornerPx, fallbackCornerPx, autoMeasure,
                systemNight(target.getResources()), follow, insetRatio, cornerSource, suppressSpecular);
        target.setBackground(wrapped);
        target.invalidate();
    }

    void syncTileGlow(View target, boolean show, float cornerRadiusPx) {
        syncTileGlow(target, show, cornerRadiusPx, 0f, false, null, false, 0f);
    }

    void syncTileGlow(View target, boolean show, float cornerRadiusPx, float wideBoost) {
        syncTileGlow(target, show, cornerRadiusPx, 0f, false, null, false, wideBoost);
    }

    void syncTileGlow(View target, boolean show, float explicitCornerPx, float fallbackCornerPx,
            boolean autoMeasure, Supplier<Drawable> cornerSource) {
        syncTileGlow(target, show, explicitCornerPx, fallbackCornerPx, autoMeasure, cornerSource, false, 0f);
    }

    void syncTileGlow(View target, boolean show, float explicitCornerPx, float fallbackCornerPx,
            boolean autoMeasure, Supplier<Drawable> cornerSource, boolean hideWhenBackgroundNull) {
        syncTileGlow(target, show, explicitCornerPx, fallbackCornerPx, autoMeasure, cornerSource,
                hideWhenBackgroundNull, 0f);
    }

    void syncTileGlow(View target, boolean show, float explicitCornerPx, float fallbackCornerPx,
            boolean autoMeasure, Supplier<Drawable> cornerSource, boolean hideWhenBackgroundNull,
            float wideBoost) {
        if (target == null) {
            return;
        }
        TileGlowDrawable glow = tileGlows.get(target);
        boolean visible = moduleEnabled && show && largeTileGlow && target.isAttachedToWindow();
        if (!visible) {
            if (glow != null) {
                glow.setVisible(false, false);
                target.invalidate();
            }
            return;
        }
        if (glow == null) {
            glow = new TileGlowDrawable(target);
            target.getOverlay().add(glow);
            tileGlows.put(target, glow);
        }
        boolean night = dark(target.getResources())
                || (tileLiquidGlass && systemNight(target.getResources()));
        glow.configure(explicitCornerPx, fallbackCornerPx, autoMeasure, night, cornerSource,
                hideWhenBackgroundNull, wideBoost);
        glow.setVisible(true, false);
        target.invalidate();
    }

    void applyCornerOutline(View view) {
        if (view == null) {
            return;
        }
        int radius = cornerRadiusDp;
        if (!moduleEnabled || radius <= 0) {
            ViewOutlineProvider prior = originalOutlines.remove(view);
            Boolean priorClip = originalClipToOutline.remove(view);
            if (prior != null) {
                view.setOutlineProvider(prior);
            }
            if (priorClip != null) {
                view.setClipToOutline(priorClip);
            }
            if (prior != null || priorClip != null) {
                view.invalidateOutline();
            }
            return;
        }
        if (!originalOutlines.containsKey(view)) {
            originalOutlines.put(view, view.getOutlineProvider());
            originalClipToOutline.put(view, view.getClipToOutline());
        }
        float density = view.getResources().getDisplayMetrics().density;
        float radiusPx = radius * density;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View target, Outline outline) {
                int w = target.getWidth();
                int h = target.getHeight();
                if (w > 0 && h > 0) {
                    float r = Math.min(radiusPx, Math.min(w, h) * 0.5f);
                    outline.setRoundRect(0, 0, w, h, r);
                }
            }
        });
        view.setClipToOutline(true);
        view.invalidateOutline();
    }

    synchronized void setColors(int accent, int backdrop, boolean chibi) {
        setColors(accent, backdrop, chibi, ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE);
    }

    synchronized void setColors(int accent, int backdrop, boolean chibi, int ornament) {
        if (accentColor == accent && backdropColor == backdrop
                && chibiPalette == chibi && ornamentType == ornament) {
            return;
        }
        boolean ornamentChanged = ornamentType != ornament;
        accentColor = accent;
        backdropColor = backdrop;
        chibiPalette = chibi;
        ornamentType = ornament;
        accentFilter = accent < 0 ? null : ThemeColors.layerPaint(accent).getColorFilter();
        tileImages.clear();
        if (ornamentChanged) {
            reshapedImages.clear();
        }
        sliderGradients[0] = null;
        sliderGradients[1] = null;
        inactiveSliders[0] = null;
        inactiveSliders[1] = null;
        dimmedSliders[0] = null;
        dimmedSliders[1] = null;
        ongoingGradients[0] = null;
        ongoingGradients[1] = null;
        ongoingSnowflakes[0] = null;
        ongoingSnowflakes[1] = null;
    }

    synchronized void releaseArtwork() {
        images.clear();
        invalidateMaterialCaches();
    }

    synchronized void invalidateMaterialCaches() {
        tileImages.clear();
        reshapedImages.clear();
        sliderGradients[0] = null;
        sliderGradients[1] = null;
        inactiveSliders[0] = null;
        inactiveSliders[1] = null;
        dimmedSliders[0] = null;
        dimmedSliders[1] = null;
        ongoingGradients[0] = null;
        ongoingGradients[1] = null;
        ongoingSnowflakes[0] = null;
        ongoingSnowflakes[1] = null;
        for (TileGlowDrawable glow : tileGlows.values()) {
            if (glow != null) {
                glow.invalidateSelf();
            }
        }
    }

    int accentColor() {
        return accentColor;
    }

    void setFollowNightMode(boolean enabled) {
        followNightMode = enabled;
    }

    boolean dark(Resources resources) {
        return moduleEnabled && followsSystem() && currentNight(resources);
    }

    boolean followsSystem() {
        return followNightMode && isApplied();
    }

    boolean updateNightMode(int mode) {
        if ((mode != Configuration.UI_MODE_NIGHT_YES && mode != Configuration.UI_MODE_NIGHT_NO)
                || mode == nightMode) {
            return false;
        }
        nightMode = mode;
        return true;
    }

    boolean currentNight(Resources resources) {
        int mode = nightMode;
        return mode == Configuration.UI_MODE_NIGHT_UNDEFINED
                ? systemNight(resources) : mode == Configuration.UI_MODE_NIGHT_YES;
    }

    static boolean systemNight(Resources resources) {
        int mode = Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES
                || (mode == Configuration.UI_MODE_NIGHT_UNDEFINED
                    && resources.getConfiguration().isNightModeActive());
    }

    synchronized boolean isApplied() {
        checkTheme();
        return applied;
    }

    synchronized boolean needsManagedTiles(Resources resources) {
        return moduleEnabled && isApplied()
                && (dark(resources) || accentColor >= 0
                        || ornamentType != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE);
    }

    synchronized Bitmap image(String name, boolean night) {
        checkTheme();
        if (!applied) {
            return null;
        }
        String key = (night ? NIGHT : DAY) + name;
        if (images.containsKey(key)) {
            return images.get(key);
        }
        Bitmap bitmap = null;
        try (ZipFile archive = new ZipFile(THEME)) {
            bitmap = night ? decode(archive, NIGHT + name + ".png") : null;
            if (bitmap == null) {
                bitmap = decode(archive, DAY + name + ".png");
                if (bitmap != null && night) {
                    bitmap = dimmed(bitmap);
                }
            }
        } catch (IOException | RuntimeException unavailable) {
            return null;
        }
        images.put(key, bitmap);
        return bitmap;
    }

    synchronized BitmapDrawable drawable(Resources resources, String name, boolean night) {
        if (chibiPalette || ornamentType != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
            return tileDrawable(resources, name, night);
        }
        Bitmap bitmap = image(name, night);
        if (bitmap == null) {
            return null;
        }
        BitmapDrawable drawable = new BitmapDrawable(resources, bitmap);
        drawable.setColorFilter(accentFilter);
        return drawable;
    }

    synchronized BitmapDrawable tileDrawable(Resources resources, String name, boolean night) {
        Bitmap tile = tileBitmap(name, night);
        return tile == null ? null : new BitmapDrawable(resources, tile);
    }

    synchronized BitmapDrawable reshapedNativeDrawable(Resources resources, String name, boolean night) {
        Bitmap reshaped = reshapedNativeBitmap(name, night);
        return reshaped == null ? null : new BitmapDrawable(resources, reshaped);
    }

    synchronized Bitmap reshapedNativeBitmap(String name, boolean night) {
        Bitmap source = image(name, night);
        if (source == null) {
            return null;
        }
        int unifiedDp = cornerRadiusDp;
        int ornament = ornamentType;
        int ornamentStrength = MaterialParams.current().gradientOrnament();
        if (unifiedDp <= 0 && ornament == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE && ornamentStrength >= 100) {
            return source;
        }
        Bitmap reshaped = reshapedImages.get(source);
        if (reshaped == null) {
            if (ornament == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE && ornamentStrength >= 100) {
                reshaped = reshapeNativeTile(source, unifiedDp);
            } else if (unifiedDp <= 0) {
                reshaped = ThemeGradientOrnaments.applyOrnamentStrengthOnTile(source, ornament, ornamentStrength);
            } else {
                // Always detect & strip snowflakes on the raw unmangled source FIRST so
                // reshapeNativeTile never hollows or fuses snowflakes into the corner halo,
                // then stamp crisp vector ornaments onto the reshaped tile.
                ThemeGradientOrnaments.StrippedTile stripped = ThemeGradientOrnaments.stripTileSnowflakes(source);
                if (stripped != null) {
                    Bitmap base = reshapeNativeTile(stripped.cleanBitmap, unifiedDp);
                    if (ornamentStrength <= 0) {
                        reshaped = base;
                    } else if (ornament != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
                        reshaped = ThemeGradientOrnaments.stampSpotsOnTile(
                                base, stripped.spots, stripped.origWidth, stripped.origHeight,
                                ornament, ornamentStrength / 100f);
                    } else {
                        Bitmap fullReshaped = reshapeNativeTile(source, unifiedDp);
                        reshaped = ThemeGradientOrnaments.blendRawSnowflakes(
                                fullReshaped, base, ornamentStrength / 100f);
                    }
                } else {
                    reshaped = reshapeNativeTile(source, unifiedDp);
                }
            }
            reshapedImages.put(source, reshaped);
        }
        return reshaped;
    }

    synchronized BitmapDrawable inactiveSliderDrawable(Resources resources, boolean night) {
        int preset = night ? 1 : 0;
        Bitmap cached = inactiveSliders[preset];
        if (cached == null) {
            cached = tileBitmap(SLIDER, night);
            inactiveSliders[preset] = cached;
        }
        return cached == null ? null : new BitmapDrawable(resources, cached);
    }

    synchronized Bitmap dimmedSliderBitmap(boolean night) {
        int preset = night ? 1 : 0;
        Bitmap cached = dimmedSliders[preset];
        if (cached == null) {
            Bitmap raw = image(SLIDER, night);
            if (raw != null) {
                MaterialParams mp = MaterialParams.current();
                int ornamentStrength = mp.gradientOrnament();
                Bitmap reshaped;
                if (ornamentType != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE || ornamentStrength < 100) {
                    ThemeGradientOrnaments.StrippedTile stripped = ThemeGradientOrnaments.stripTileSnowflakes(raw);
                    if (stripped != null) {
                        Bitmap cleanReshaped = reshapeNativeTile(stripped.cleanBitmap, cornerRadiusDp, 0.36f, true);
                        if (ornamentStrength <= 0) {
                            reshaped = cleanReshaped;
                        } else if (ornamentType != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
                            reshaped = ThemeGradientOrnaments.stampSpotsOnTile(
                                    cleanReshaped, stripped.spots, stripped.origWidth, stripped.origHeight,
                                    ornamentType, 0.55f * (ornamentStrength / 100f));
                        } else {
                            Bitmap fullReshaped = reshapeNativeTile(raw, cornerRadiusDp, 0.36f, true);
                            reshaped = ThemeGradientOrnaments.blendRawSnowflakes(
                                    fullReshaped, cleanReshaped, ornamentStrength / 100f);
                        }
                    } else {
                        reshaped = reshapeNativeTile(raw, cornerRadiusDp, 0.36f, true);
                    }
                } else {
                    reshaped = reshapeNativeTile(raw, cornerRadiusDp, 0.36f, true);
                }
                cached = (accentColor < 0 && !mp.hasGradientColorAdjust())
                        ? reshaped : tintNativeTile(reshaped, accentColor);
                dimmedSliders[preset] = cached;
            }
        }
        return cached;
    }

    synchronized BitmapDrawable dimmedSliderDrawable(Resources resources, boolean night) {
        Bitmap dimmed = dimmedSliderBitmap(night);
        return dimmed == null ? null : new BitmapDrawable(resources, dimmed);
    }

    synchronized Bitmap tileBitmap(String name, boolean night) {
        Bitmap base = reshapedNativeBitmap(name, night);
        if (base == null) {
            return null;
        }
        if (accentColor < 0 && !MaterialParams.current().hasGradientColorAdjust()) {
            return base;
        }
        Bitmap tile = tileImages.get(base);
        if (tile == null) {
            tile = tintNativeTile(base, accentColor);
            tileImages.put(base, tile);
        }
        return tile;
    }

    synchronized Bitmap ongoingGradientBitmap(boolean night) {
        ensureOngoingLayers(night);
        return ongoingGradients[night ? 1 : 0];
    }

    synchronized Bitmap ongoingSnowflakeBitmap(boolean night) {
        ensureOngoingLayers(night);
        return ongoingSnowflakes[night ? 1 : 0];
    }

    private void ensureOngoingLayers(boolean night) {
        int preset = night ? 1 : 0;
        if (ongoingGradients[preset] != null) {
            return;
        }
        Bitmap raw = image("status_bar_qs_highlighttile_bg_active", night);
        if (raw == null) {
            raw = image("status_bar_qs_tile_bg_active", night);
        }
        if (raw == null) {
            return;
        }
        Bitmap fullGradient = reshapeNativeTile(raw, -1, 1f, true, false, true, false);
        Bitmap fullSnow = ornamentType == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE
                ? reshapeNativeTile(raw, -1, 1f, true, false, false, true)
                : null;
        int width = fullGradient.getWidth();
        int height = fullGradient.getHeight();
        Bitmap croppedGradient = fullGradient;
        Bitmap croppedSnow = fullSnow;
        int cropMinX = 0;
        int cropMinY = 0;
        int cropW = width;
        int cropH = height;
        if (width >= 8 && height >= 8) {
            int[] pixels = new int[width * height];
            fullGradient.getPixels(pixels, 0, width, 0, 0, width, height);
            int minX = width;
            int minY = height;
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; y < height; y++) {
                int row = y * width;
                for (int x = 0; x < width; x++) {
                    if (Color.alpha(pixels[row + x]) >= 16) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            if (maxX > minX && maxY > minY) {
                cropMinX = minX;
                cropMinY = minY;
                cropW = maxX - minX + 1;
                cropH = maxY - minY + 1;
                croppedGradient = Bitmap.createBitmap(fullGradient, minX, minY, cropW, cropH);
                croppedGradient.setDensity(fullGradient.getDensity());
                if (fullSnow != null && fullSnow.getWidth() >= minX + cropW && fullSnow.getHeight() >= minY + cropH) {
                    croppedSnow = Bitmap.createBitmap(fullSnow, minX, minY, cropW, cropH);
                    croppedSnow.setDensity(fullSnow.getDensity());
                }
            }
        }
        ongoingGradients[preset] = (accentColor < 0 && !MaterialParams.current().hasGradientColorAdjust())
                ? croppedGradient : tintNativeTile(croppedGradient, accentColor);
        if (ornamentType != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
            ThemeGradientOrnaments.StrippedTile stripped = ThemeGradientOrnaments.stripTileSnowflakes(raw);
            Bitmap rendered = stripped != null
                    ? ThemeGradientOrnaments.renderIsolatedOrnaments(
                            cropW, cropH, fullGradient.getDensity(), stripped.spots, -cropMinX, -cropMinY, ornamentType)
                    : null;
            ongoingSnowflakes[preset] = rendered != null ? rendered : croppedSnow;
        } else {
            ongoingSnowflakes[preset] = croppedSnow;
        }
    }

    private static Bitmap tintNativeTile(Bitmap source, int accent) {
        int width = source.getWidth();
        int height = source.getHeight();
        int count = width * height;
        int[] pixels = new int[count];
        source.getPixels(pixels, 0, width, 0, 0, width, height);

        MaterialParams mp = MaterialParams.current();
        boolean recolor = accent >= 0;
        boolean adjustContrast = mp.hasGradientColorAdjust();
        boolean ultraPale = false;
        float accH = 0f;
        float baseSatScale = 1f;
        if (recolor) {
            float[] accHsl = new float[3];
            rgbToHsl(Color.red(accent), Color.green(accent), Color.blue(accent), accHsl);
            ultraPale = ThemeColors.isUltraPalePastel(accent);
            accH = ThemeColors.resolveTileAccentHue(accHsl[0], ultraPale);
            float accS = ThemeColors.effectiveHslSaturation(accent, accHsl[1]);
            baseSatScale = ThemeColors.computeTileBaseSatScale(accS, ultraPale);
        }

        float[] hsl = new float[3];
        for (int i = 0; i < count; i++) {
            int p = pixels[i];
            int a = Color.alpha(p);
            if (a == 0) {
                continue;
            }
            int pr = Color.red(p);
            int pg = Color.green(p);
            int pb = Color.blue(p);
            rgbToHsl(pr, pg, pb, hsl);
            float origH = hsl[0];
            float origS = hsl[1];
            float origL = hsl[2];
            if (origS < 0.06f) {
                continue;
            }
            float newH = origH;
            float newS = origS;
            float adjL = origL;
            if (recolor) {
                float highlightKeep = origL > 0.88f
                        ? Math.max(0f, Math.min(1f, (0.98f - origL) / 0.10f))
                        : 1f;
                newH = ThemeColors.computeTileHue(accH, origH, ultraPale);
                newS = Math.max(0f, Math.min(1f, origS * baseSatScale * highlightKeep));
                int tinted = hslToArgb(a, newH, newS, origL);
                adjL = ThemeColors.computeTileLightness(pr, pg, pb, tinted, origL, ultraPale);
            }
            if (adjustContrast) {
                newS = mp.adjustGradientSaturation(newS);
                adjL = mp.adjustGradientLightness(adjL);
            }
            pixels[i] = hslToArgb(a, newH, newS, adjL);
        }

        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        out.setDensity(source.getDensity());
        out.setPixels(pixels, 0, width, 0, 0, width, height);
        return out;
    }

    private static void rgbToHsl(int rInt, int gInt, int bInt, float[] out) {
        float r = rInt / 255f;
        float g = gInt / 255f;
        float b = bInt / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        if (d < 1e-5f) {
            out[0] = 0f;
            out[1] = 0f;
            out[2] = l;
            return;
        }
        float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
        float h;
        if (max == r) {
            h = ((g - b) / d + (g < b ? 6f : 0f)) * 60f;
        } else if (max == g) {
            h = ((b - r) / d + 2f) * 60f;
        } else {
            h = ((r - g) / d + 4f) * 60f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    private static int hslToArgb(int alpha, float h, float s, float l) {
        if (s < 1e-5f) {
            int v = Math.max(0, Math.min(255, Math.round(l * 255f)));
            return Color.argb(alpha, v, v, v);
        }
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float hPrime = (h % 360f) / 60f;
        float x = c * (1f - Math.abs(hPrime % 2f - 1f));
        float m = l - c * 0.5f;
        float r1, g1, b1;
        if (hPrime < 1f) {
            r1 = c; g1 = x; b1 = 0f;
        } else if (hPrime < 2f) {
            r1 = x; g1 = c; b1 = 0f;
        } else if (hPrime < 3f) {
            r1 = 0f; g1 = c; b1 = x;
        } else if (hPrime < 4f) {
            r1 = 0f; g1 = x; b1 = c;
        } else if (hPrime < 5f) {
            r1 = x; g1 = 0f; b1 = c;
        } else {
            r1 = c; g1 = 0f; b1 = x;
        }
        int r = Math.max(0, Math.min(255, Math.round((r1 + m) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round((g1 + m) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round((b1 + m) * 255f)));
        return Color.argb(alpha, r, g, b);
    }

    synchronized Shader sliderTrackGradient(boolean night) {
        MaterialParams mp = MaterialParams.current();
        int key = 31 * (31 * accentColor + mp.gradientContrast()) + mp.gradientSaturation();
        if (key != sliderParamsKey) {
            sliderParamsKey = key;
            sliderGradients[0] = null;
            sliderGradients[1] = null;
        }
        int preset = night ? 1 : 0;
        Shader gradient = sliderGradients[preset];
        if (gradient == null) {
            long colors = sliderColors(night, accentColor);
            int top = 0xff000000 | mp.adjustGradientRgb((int) (colors >>> 32));
            int bottom = 0xff000000 | mp.adjustGradientRgb((int) colors);
            gradient = new LinearGradient(0, 0, 0, 1, top, bottom, Shader.TileMode.CLAMP);
            sliderGradients[preset] = gradient;
        }
        return gradient;
    }

    static long sliderColors(boolean night, int accentColor) {
        int top = night ? 0xff5a7cc2 : 0xff8ab8f6;
        int bottom = night ? 0xff243360 : 0xff425ca8;
        if (accentColor >= 0) {
            float[] hsv = new float[3];
            Color.colorToHSV(accentColor, hsv);
            float hue = hsv[0];
            float saturation = hsv[1];
            float value = hsv[2];
            hsv[0] = (hue + 348f) % 360f;
            hsv[1] = saturation * .78f;
            hsv[2] = night ? Math.min(.78f, Math.max(.50f, value * 1.05f))
                    : Math.min(.96f, Math.max(.72f, value * 1.25f));
            top = Color.HSVToColor(hsv);
            hsv[0] = (hue + 14f) % 360f;
            hsv[1] = Math.min(1f, saturation * 1.15f);
            hsv[2] = night ? Math.max(.22f, value * .45f) : Math.max(.32f, value * .62f);
            bottom = Color.HSVToColor(hsv);
        }
        return ((long) top << 32) | (bottom & 0xffffffffL);
    }

    synchronized Shader ongoingCardGradient(boolean night) {
        return tileGradient(1, .4f, night, 255);
    }

    private Bitmap paintTile(Bitmap source, boolean night, boolean unavailable, boolean activeGlow,
            boolean preserveArt) {
        int width = source.getWidth();
        int height = source.getHeight();
        int unifiedDp = cornerRadiusDp;
        if (unifiedDp > 0) {
            int count = width * height;
            int[] src = new int[count];
            source.getPixels(src, 0, width, 0, 0, width, height);
            int edgeThreshold = unavailable ? 24 : 72;
            int minX = width;
            int minY = height;
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; y < height; y++) {
                int rowOffset = y * width;
                for (int x = 0; x < width; x++) {
                    if (Color.alpha(src[rowOffset + x]) >= edgeThreshold) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            RectF contentRect = maxX >= minX && maxY >= minY
                    ? new RectF(minX, minY, maxX + 1, maxY + 1)
                    : new RectF(0, 0, width, height);
            float scale = source.getDensity() > 0 ? source.getDensity() / 160f : 3f;
            float r = Math.min(unifiedDp * scale, Math.min(contentRect.width(), contentRect.height()) * 0.5f);
            Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            result.setDensity(source.getDensity());
            Canvas canvas = new Canvas(result);
            Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            maskPaint.setColor(Color.WHITE);
            canvas.drawRoundRect(contentRect, r, r, maskPaint);
            Paint layerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            layerPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            int save = canvas.saveLayer(0, 0, width, height, layerPaint);
            try {
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                paint.setShader(tileGradient(width, height, night, unavailable ? 82 : 208));
                canvas.drawRect(contentRect, paint);
                if (preserveArt) {
                    paint.setShader(null);
                    paint.setColorFilter(accentFilter);
                    paint.setAlpha(chibiPalette ? 106 : 170);
                    canvas.drawBitmap(source, 0, 0, paint);
                }
                if (!unavailable) {
                    float glowStroke = Math.max(2f, 2.2f * scale);
                    float blurRadius = Math.max(2f, 3.2f * scale);
                    RectF glowRect = new RectF(
                            contentRect.left + glowStroke * 0.35f,
                            contentRect.top + glowStroke * 0.35f,
                            contentRect.right - glowStroke * 0.35f,
                            contentRect.bottom - glowStroke * 0.35f);
                    float glowR = Math.max(0f, r - glowStroke * 0.35f);
                    Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    glowPaint.setStyle(Paint.Style.STROKE);
                    glowPaint.setStrokeWidth(glowStroke);
                    int glowAlpha = night ? (activeGlow ? 148 : 112) : (activeGlow ? 196 : 148);
                    glowPaint.setColor(Color.argb(glowAlpha, 255, 255, 255));
                    glowPaint.setMaskFilter(new BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL));
                    canvas.drawRoundRect(glowRect, glowR, glowR, glowPaint);

                    Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    rimPaint.setStyle(Paint.Style.STROKE);
                    rimPaint.setStrokeWidth(Math.max(1f, 0.9f * scale));
                    int rimAlpha = night ? (activeGlow ? 110 : 84) : (activeGlow ? 156 : 116);
                    rimPaint.setColor(Color.argb(rimAlpha, 255, 255, 255));
                    canvas.drawRoundRect(glowRect, glowR, glowR, rimPaint);
                }
            } finally {
                canvas.restoreToCount(save);
            }
            return result;
        }
        int count = width * height;
        int[] src = new int[count];
        source.getPixels(src, 0, width, 0, 0, width, height);
        int edgeThreshold = unavailable ? 24 : 72;
        int[] mask = new int[count];
        for (int y = 0; y < height; y++) {
            int rowOffset = y * width;
            int left = -1;
            int right = -1;
            for (int x = 0; x < width; x++) {
                if (Color.alpha(src[rowOffset + x]) >= edgeThreshold) {
                    if (left < 0) {
                        left = x;
                    }
                    right = x;
                }
            }
            int innerLeft = left >= 0 ? left + 2 : width;
            int innerRight = right >= 0 ? right - 2 : -1;
            for (int x = 0; x < width; x++) {
                int idx = rowOffset + x;
                if (x >= innerLeft && x <= innerRight) {
                    mask[idx] = 255;
                } else {
                    int a = Color.alpha(src[idx]);
                    mask[idx] = (a * a) / 255;
                }
            }
        }
        for (int x = 0; x < width; x++) {
            int top = -1;
            int bottom = -1;
            for (int y = 0; y < height; y++) {
                if (Color.alpha(src[y * width + x]) >= edgeThreshold) {
                    if (top < 0) {
                        top = y;
                    }
                    bottom = y;
                }
            }
            int innerTop = top >= 0 ? top + 2 : height;
            int innerBottom = bottom >= 0 ? bottom - 2 : -1;
            for (int y = 0; y < height; y++) {
                int idx = y * width + x;
                int colMask;
                if (y >= innerTop && y <= innerBottom) {
                    colMask = 255;
                } else {
                    int a = Color.alpha(src[idx]);
                    colMask = (a * a) / 255;
                }
                if (colMask < mask[idx]) {
                    mask[idx] = colMask;
                }
            }
        }
        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        result.setDensity(source.getDensity());
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(tileGradient(width, height, night, unavailable ? 82 : 208));
        canvas.drawRect(0, 0, width, height, paint);
        int[] out = new int[count];
        result.getPixels(out, 0, width, 0, 0, width, height);
        for (int i = 0; i < count; i++) {
            int m = mask[i];
            if (m == 0) {
                out[i] = 0;
            } else if (m < 255) {
                int a = (Color.alpha(out[i]) * m + 127) / 255;
                out[i] = (out[i] & 0x00ffffff) | (a << 24);
            }
        }
        result.setPixels(out, 0, width, 0, 0, width, height);
        paint.setShader(null);
        paint.setColorFilter(accentFilter);
        paint.setAlpha(chibiPalette ? 106 : 170);
        canvas.drawBitmap(source, 0, 0, paint);
        return result;
    }

    synchronized Shader tileGradient(float width, float height, boolean night, int opacity) {
        return tileGradient(0, 0, width, height, night, opacity);
    }

    synchronized Shader tileGradient(float left, float top, float right, float bottom,
            boolean night, int opacity) {
        int theme = accentColor < 0 ? (chibiPalette ? 0x7096d6 : 0x516d99) : accentColor;
        float brightness = night ? (chibiPalette ? .86f : .72f) : (chibiPalette ? 1f : .90f);
        return new LinearGradient(left, top, right, bottom,
                tileTone(theme, brightness, opacity), tileTone(backdropColor, brightness, opacity),
                Shader.TileMode.CLAMP);
    }

    private static int tileTone(int rgb, float brightness, int alpha) {
        return Color.argb(alpha, Math.round(Color.red(rgb) * brightness),
                Math.round(Color.green(rgb) * brightness), Math.round(Color.blue(rgb) * brightness));
    }

    private void checkTheme() {
        long now = SystemClock.uptimeMillis();
        if (now < nextCheck) {
            return;
        }
        nextCheck = now + 500;
        long updated = THEME.lastModified();
        long length = THEME.length();
        if (updated == modified && length == size) {
            return;
        }
        modified = updated;
        size = length;
        images.clear();
        tileImages.clear();
        reshapedImages.clear();
        inactiveSliders[0] = null;
        inactiveSliders[1] = null;
        dimmedSliders[0] = null;
        dimmedSliders[1] = null;
        ongoingGradients[0] = null;
        ongoingGradients[1] = null;
        ongoingSnowflakes[0] = null;
        ongoingSnowflakes[1] = null;
        applied = false;
        if (length == 0) {
            return;
        }
        try (ZipFile archive = new ZipFile(THEME)) {
            applied = archive.getEntry(DAY + SLIDER + ".png") != null
                    || archive.getEntry(NIGHT + SLIDER + ".png") != null
                    || archive.getEntry(DAY + MEDIA_INACTIVE + ".png") != null
                    || archive.getEntry(NIGHT + MEDIA_INACTIVE + ".png") != null
                    || archive.getEntry(DAY + "status_bar_qs_tile_bg_inactive.png") != null
                    || archive.getEntry(NIGHT + "status_bar_qs_tile_bg_inactive.png") != null;
        } catch (IOException | RuntimeException unavailable) {
            // SystemUI has its own defaults when a theme is absent or unreadable.
        }
    }

    private static Bitmap decode(ZipFile archive, String path) throws IOException {
        ZipEntry entry = archive.getEntry(path);
        if (entry == null) {
            return null;
        }
        try (InputStream input = archive.getInputStream(entry)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input);
            if (bitmap != null) {
                bitmap.setDensity(480);
            }
            return bitmap;
        }
    }

    private static Bitmap reshapeNativeTile(Bitmap source, int unifiedDp) {
        return reshapeNativeTile(source, unifiedDp, 1f, false, true);
    }

    private static Bitmap reshapeNativeTile(Bitmap source, int unifiedDp,
            float interiorAlphaScale, boolean forceRebuild) {
        return reshapeNativeTile(source, unifiedDp, interiorAlphaScale, forceRebuild, true);
    }

    private static Bitmap reshapeNativeTile(Bitmap source, int unifiedDp,
            float interiorAlphaScale, boolean forceRebuild, boolean includeHalo) {
        return reshapeNativeTile(source, unifiedDp, interiorAlphaScale, forceRebuild, includeHalo, true, true);
    }

    private static Bitmap reshapeNativeTile(Bitmap source, int unifiedDp,
            float interiorAlphaScale, boolean forceRebuild, boolean includeHalo,
            boolean includeGradient, boolean includeDetails) {
        Bitmap working = source;
        int origW = source.getWidth();
        int origH = source.getHeight();
        int minSide = Math.min(origW, origH);
        if (minSide > 0 && minSide < 120) {
            float factor = 186f / minSide;
            int scaledW = Math.max(1, Math.round(origW * factor));
            int scaledH = Math.max(1, Math.round(origH * factor));
            working = Bitmap.createScaledBitmap(source, scaledW, scaledH, true);
            working.setDensity(source.getDensity() > 0 ? source.getDensity() : 480);
        }
        int width = working.getWidth();
        int height = working.getHeight();
        int count = width * height;
        int[] src = new int[count];
        working.getPixels(src, 0, width, 0, 0, width, height);
        int maxAlpha = 0;
        for (int i = 0; i < count; i++) {
            int a = Color.alpha(src[i]);
            if (a > maxAlpha) {
                maxAlpha = a;
            }
        }
        if (maxAlpha < 16) {
            return source;
        }
        int edgeThreshold = Math.max(16, Math.min(72, maxAlpha / 2));
        int minX = width;
        int minY = height;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < height; y++) {
            int rowOffset = y * width;
            for (int x = 0; x < width; x++) {
                if (Color.alpha(src[rowOffset + x]) >= edgeThreshold) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX <= minX || maxY <= minY) {
            return source;
        }
        RectF contentRect = new RectF(minX, minY, maxX + 1, maxY + 1);
        float cx = contentRect.centerX();
        float cy = contentRect.centerY();
        float hw = contentRect.width() * 0.5f;
        float hh = contentRect.height() * 0.5f;
        float minHalf = Math.min(hw, hh);
        float scale = working.getDensity() > 0 ? working.getDensity() / 160f : 3f;
        float radiusScale = (origW == 168 && origH == 168) ? scale * (168f / 186f) : scale;
        float measuredCornerR;
        boolean sharpCorner = Color.alpha(src[minY * width + minX]) >= edgeThreshold
                && Color.alpha(src[minY * width + maxX]) >= edgeThreshold;
        if (sharpCorner) {
            measuredCornerR = 0f;
        } else {
            float measuredRatio = measureBitmapCornerRatio(working);
            measuredCornerR = measuredRatio > 0f
                    ? Math.min(measuredRatio * (minHalf * 2f), minHalf)
                    : minHalf;
        }
        float targetRadius = unifiedDp < 0 ? 0f
                : (unifiedDp > 0 ? Math.min(unifiedDp * radiusScale, minHalf) : measuredCornerR);

        final int angles = 360;
        float[] rawRadius = new float[angles];
        float maxScan = (float) Math.hypot(hw, hh) + 2f;
        for (int i = 0; i < angles; i++) {
            double theta = (i * (2.0 * Math.PI)) / angles;
            float ux = (float) Math.cos(theta);
            float uy = (float) Math.sin(theta);
            float found = minHalf;
            for (float d = maxScan; d >= 0f; d -= 1f) {
                float sx = cx + ux * d;
                float sy = cy + uy * d;
                if (sampleAlpha(src, width, height, sx, sy) >= edgeThreshold) {
                    found = d;
                    break;
                }
            }
            rawRadius[i] = Math.max(1f, found);
        }
        float[] srcRadius = new float[angles];
        float maxDiff = 0f;
        for (int i = 0; i < angles; i++) {
            srcRadius[i] = (rawRadius[(i - 2 + angles) % angles]
                    + 2f * rawRadius[(i - 1 + angles) % angles]
                    + 4f * rawRadius[i]
                    + 2f * rawRadius[(i + 1) % angles]
                    + rawRadius[(i + 2) % angles]) * 0.1f;
            double theta = (i * (2.0 * Math.PI)) / angles;
            float dDst = roundRectRadius((float) Math.cos(theta), (float) Math.sin(theta), hw, hh, targetRadius);
            float diff = Math.abs(srcRadius[i] - dDst);
            if (diff > maxDiff) {
                maxDiff = diff;
            }
        }
        if (!forceRebuild && working == source && maxDiff <= Math.max(3.5f, minHalf * 0.05f)) {
            return source;
        }

        int centerAlpha = Color.alpha(src[Math.min(height - 1, Math.max(0, Math.round(cy))) * width
                + Math.min(width - 1, Math.max(0, Math.round(cx)))]);
        float pxScale = radiusScale / 3f;
        float rimW = Math.max(1.8f, 2.6f * pxScale);
        float haloDepth = Math.max(10f, 22f * pxScale);
        int[] out = new int[count];

        if (centerAlpha < 24) {
            // Hollow pearlescent ring (inactive small tiles & device cards): exact native ice-white halo.
            for (int y = 0; y < height; y++) {
                int rowOffset = y * width;
                float py = y + 0.5f - cy;
                for (int x = 0; x < width; x++) {
                    float px = x + 0.5f - cx;
                    float sdf = roundRectSdf(px, py, hw, hh, targetRadius);
                    if (sdf >= 0.5f) {
                        continue;
                    }
                    float inward = -sdf;
                    float aa = Math.max(0f, Math.min(1f, inward + 0.5f));
                    if (inward > haloDepth) {
                        continue;
                    }
                    float haloA = nativeHaloAlpha(inward, rimW, haloDepth, 216f, 208f);
                    int r = inward <= rimW ? 252 : 235;
                    int g = inward <= rimW ? 254 : 243;
                    int b = 255;
                    int a = Math.min(255, Math.max(0, Math.round(haloA * aa)));
                    if (a > 0) {
                        out[rowOffset + x] = Color.argb(a, r, g, b);
                    }
                }
            }
        } else {
            float srcCornerR = measuredCornerR;

            // Detect whether this native theme PNG has a bright white inner halo along its rim.
            int rimSamples = 0;
            long rimR = 0, rimG = 0, rimB = 0, rimA = 0;
            int[][] probePts = {
                    {Math.round(cx), Math.min(height - 1, minY + 2)},
                    {Math.round(cx), Math.max(0, maxY - 2)},
                    {Math.min(width - 1, minX + 2), Math.round(cy)},
                    {Math.max(0, maxX - 2), Math.round(cy)}
            };
            for (int[] pt : probePts) {
                int p = src[pt[1] * width + pt[0]];
                if (Color.alpha(p) >= 120) {
                    rimA += Color.alpha(p);
                    rimR += Color.red(p);
                    rimG += Color.green(p);
                    rimB += Color.blue(p);
                    rimSamples++;
                }
            }
            boolean hasWhiteHalo = rimSamples > 0
                    && Math.min(rimR / rimSamples, Math.min(rimG / rimSamples, rimB / rimSamples)) >= 200;

            // Sample vibrant interior colors strictly away from the old white inner halo (inwardOld >= haloDepth)
            // so the pink-purple-cyan native gradient stays 100% vivid and never washed out.
            int cTL = sampleInteriorQuadrant(src, width, height, contentRect, cx, cy, hw, hh, srcCornerR, haloDepth, 0.08f, 0.50f, 0.08f, 0.50f);
            int cTR = sampleInteriorQuadrant(src, width, height, contentRect, cx, cy, hw, hh, srcCornerR, haloDepth, 0.50f, 0.92f, 0.08f, 0.50f);
            int cBL = sampleInteriorQuadrant(src, width, height, contentRect, cx, cy, hw, hh, srcCornerR, haloDepth, 0.08f, 0.50f, 0.50f, 0.92f);
            int cBR = sampleInteriorQuadrant(src, width, height, contentRect, cx, cy, hw, hh, srcCornerR, haloDepth, 0.50f, 0.92f, 0.50f, 0.92f);

            // Extract high-frequency white artwork (snowflakes & glossy ice reflections) via normalized
            // interior box-blur high-pass filter. Because the old circular/pill white halo is smooth
            // (low-frequency), lum - blurLum is ~0 on the old halo (0% inner ring/arc!), while crisp
            // snowflakes and glossy sheen stand out strongly and transfer cleanly onto the reshaped tile.
            float[] lum = new float[count];
            boolean[] valid = new boolean[count];
            float detailMinInward = 4.0f * pxScale;
            for (int y = 0; y < height; y++) {
                int rowOffset = y * width;
                float py = y + 0.5f - cy;
                for (int x = 0; x < width; x++) {
                    float px = x + 0.5f - cx;
                    float inOld = -roundRectSdf(px, py, hw, hh, srcCornerR);
                    if (inOld >= detailMinInward) {
                        int sp = src[rowOffset + x];
                        if (Color.alpha(sp) >= 80) {
                            valid[rowOffset + x] = true;
                            lum[rowOffset + x] = 0.299f * Color.red(sp)
                                    + 0.587f * Color.green(sp)
                                    + 0.114f * Color.blue(sp);
                        }
                    }
                }
            }
            int blurR = Math.max(6, Math.round(11f * pxScale));
            float[] blurH = new float[count];
            float[] weightH = new float[count];
            for (int y = 0; y < height; y++) {
                int rowOffset = y * width;
                for (int x = 0; x < width; x++) {
                    if (!valid[rowOffset + x]) {
                        continue;
                    }
                    float sum = 0f;
                    int cnt = 0;
                    int x0 = Math.max(0, x - blurR);
                    int x1 = Math.min(width - 1, x + blurR);
                    for (int k = x0; k <= x1; k++) {
                        if (valid[rowOffset + k]) {
                            sum += lum[rowOffset + k];
                            cnt++;
                        }
                    }
                    blurH[rowOffset + x] = sum;
                    weightH[rowOffset + x] = cnt;
                }
            }
            float[] blurLum = new float[count];
            for (int y = 0; y < height; y++) {
                int rowOffset = y * width;
                for (int x = 0; x < width; x++) {
                    if (!valid[rowOffset + x]) {
                        continue;
                    }
                    float sum = 0f;
                    float cnt = 0f;
                    int y0 = Math.max(0, y - blurR);
                    int y1 = Math.min(height - 1, y + blurR);
                    for (int k = y0; k <= y1; k++) {
                        int idx = k * width + x;
                        if (weightH[idx] > 0f) {
                            sum += blurH[idx];
                            cnt += weightH[idx];
                        }
                    }
                    blurLum[rowOffset + x] = cnt > 0f ? (sum / cnt) : lum[rowOffset + x];
                }
            }

            float invW = 1f / Math.max(1f, contentRect.width());
            float invH = 1f / Math.max(1f, contentRect.height());
            int aTL = Color.alpha(cTL), rTL = Color.red(cTL), gTL = Color.green(cTL), bTL = Color.blue(cTL);
            int aTR = Color.alpha(cTR), rTR = Color.red(cTR), gTR = Color.green(cTR), bTR = Color.blue(cTR);
            int aBL = Color.alpha(cBL), rBL = Color.red(cBL), gBL = Color.green(cBL), bBL = Color.blue(cBL);
            int aBR = Color.alpha(cBR), rBR = Color.red(cBR), gBR = Color.green(cBR), bBR = Color.blue(cBR);

            for (int y = 0; y < height; y++) {
                int rowOffset = y * width;
                float py = y + 0.5f - cy;
                float v = Math.max(0f, Math.min(1f, (y - contentRect.top) * invH));
                float iv = 1f - v;
                for (int x = 0; x < width; x++) {
                    float px = x + 0.5f - cx;
                    float sdfNew = roundRectSdf(px, py, hw, hh, targetRadius);
                    if (sdfNew >= 0.5f) {
                        continue;
                    }
                    float inwardNew = -sdfNew;
                    float aa = Math.max(0f, Math.min(1f, inwardNew + 0.5f));
                    float inwardOld = -roundRectSdf(px, py, hw, hh, srcCornerR);

                    float baseA = 0f;
                    float baseR = 0f;
                    float baseG = 0f;
                    float baseB = 0f;
                    if (includeGradient) {
                        float u = Math.max(0f, Math.min(1f, (x - contentRect.left) * invW));
                        float iu = 1f - u;
                        float wTL = iu * iv, wTR = u * iv, wBL = iu * v, wBR = u * v;
                        baseA = (wTL * aTL + wTR * aTR + wBL * aBL + wBR * aBR) * interiorAlphaScale;
                        baseR = wTL * rTL + wTR * rTR + wBL * rBL + wBR * rBR;
                        baseG = wTL * gTL + wTR * gTR + wBL * gBL + wBR * gBR;
                        baseB = wTL * bTL + wTR * bTR + wBL * bBL + wBR * bBR;
                    }

                    // Layer 2: Composite crisp snowflakes & glossy ice reflections (zero old circular halo).
                    int idx = rowOffset + x;
                    if (includeDetails && valid[idx]) {
                        float excess = lum[idx] - blurLum[idx];
                        if (excess > 7f && lum[idx] > 185f) {
                            float fade = smoothstep(detailMinInward, detailMinInward + 4.5f * pxScale, inwardOld);
                            float da = Math.min(1f, (excess - 7f) / 42f) * fade;
                            if (da > 0.01f) {
                                float ba = baseA / 255f;
                                float outA = da + ba * (1f - da);
                                if (outA > 1e-4f) {
                                    baseR = (255f * da + baseR * ba * (1f - da)) / outA;
                                    baseG = (255f * da + baseG * ba * (1f - da)) / outA;
                                    baseB = (255f * da + baseB * ba * (1f - da)) / outA;
                                    baseA = outA * 255f;
                                }
                            }
                        }
                    }

                    // Layer 3: Composite one unified, continuous native pearlescent halo along the new round-rect perimeter.
                    if (includeHalo && hasWhiteHalo && inwardNew <= haloDepth) {
                        float newHa = nativeHaloAlpha(inwardNew, rimW, haloDepth, 224f, 198f) / 255f;
                        if (newHa > 0.002f) {
                            float hr = inwardNew <= rimW ? 244f : 236f;
                            float hg = inwardNew <= rimW ? 248f : 244f;
                            float hb = 255f;
                            float ba = baseA / 255f;
                            float outA = newHa + ba * (1f - newHa);
                            if (outA > 1e-4f) {
                                baseR = (hr * newHa + baseR * ba * (1f - newHa)) / outA;
                                baseG = (hg * newHa + baseG * ba * (1f - newHa)) / outA;
                                baseB = (hb * newHa + baseB * ba * (1f - newHa)) / outA;
                                baseA = outA * 255f;
                            }
                        }
                    }

                    int ia = Math.min(255, Math.max(0, Math.round(baseA * aa)));
                    if (ia > 0) {
                        out[idx] = Color.argb(
                                ia,
                                Math.min(255, Math.max(0, Math.round(baseR))),
                                Math.min(255, Math.max(0, Math.round(baseG))),
                                Math.min(255, Math.max(0, Math.round(baseB))));
                    }
                }
            }
            if (includeDetails && !includeGradient && !includeHalo) {
                stripGlassOverlayComponents(out, width, height, cx, cy, hw, hh, srcCornerR, pxScale);
            }
        }

        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        result.setDensity(working.getDensity());
        result.setPixels(out, 0, width, 0, 0, width, height);
        return result;
    }

    private static void stripGlassOverlayComponents(int[] out, int width, int height,
            float cx, float cy, float hw, float hh, float srcCornerR, float pxScale) {
        int count = width * height;
        boolean[] visited = new boolean[count];
        int[] queue = new int[count];
        int[] comp = new int[count];
        float minSide = Math.min(hw, hh) * 2f;
        float maxSpan = minSide * 0.35f;
        float minEdgeDist = 6.5f * pxScale;
        float minInteriorDepth = 24f * pxScale;
        for (int start = 0; start < count; start++) {
            if (visited[start] || Color.alpha(out[start]) == 0) {
                continue;
            }
            int qHead = 0;
            int qTail = 0;
            int compSize = 0;
            visited[start] = true;
            queue[qTail++] = start;
            int minX = width;
            int maxX = -1;
            int minY = height;
            int maxY = -1;
            float minInward = Float.MAX_VALUE;
            float maxInward = 0f;
            while (qHead < qTail) {
                int idx = queue[qHead++];
                comp[compSize++] = idx;
                int x = idx % width;
                int y = idx / width;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                float inward = -roundRectSdf(x + 0.5f - cx, y + 0.5f - cy, hw, hh, srcCornerR);
                if (inward < minInward) minInward = inward;
                if (inward > maxInward) maxInward = inward;
                int y0 = Math.max(0, y - 1);
                int y1 = Math.min(height - 1, y + 1);
                int x0 = Math.max(0, x - 1);
                int x1 = Math.min(width - 1, x + 1);
                for (int ny = y0; ny <= y1; ny++) {
                    int nRow = ny * width;
                    for (int nx = x0; nx <= x1; nx++) {
                        int nIdx = nRow + nx;
                        if (!visited[nIdx] && Color.alpha(out[nIdx]) != 0) {
                            visited[nIdx] = true;
                            queue[qTail++] = nIdx;
                        }
                    }
                }
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            float aspect = Math.max(cw, ch) / (float) Math.max(1, Math.min(cw, ch));
            boolean keep = compSize >= 24
                    && minInward >= minEdgeDist
                    && maxInward >= minInteriorDepth
                    && cw <= maxSpan
                    && ch <= maxSpan
                    && aspect <= 2.0f;
            if (!keep) {
                for (int i = 0; i < compSize; i++) {
                    out[comp[i]] = 0;
                }
            }
        }
    }

    private static float nativeHaloAlpha(float inward, float rimW, float haloDepth, float peakRim, float peakInner) {
        if (inward <= 0f || inward >= haloDepth) {
            return 0f;
        }
        if (inward <= rimW) {
            return peakRim;
        }
        float t = (inward - rimW) / Math.max(1f, haloDepth - rimW);
        return peakInner * (float) Math.pow(Math.max(0f, 1f - t), 1.65);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / Math.max(1e-4f, edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    private static float roundRectSdf(float px, float py, float hw, float hh, float r) {
        float qx = Math.abs(px) - (hw - r);
        float qy = Math.abs(py) - (hh - r);
        float ox = Math.max(qx, 0f);
        float oy = Math.max(qy, 0f);
        return (float) Math.hypot(ox, oy) + Math.min(Math.max(qx, qy), 0f) - r;
    }

    private static int sampleInteriorQuadrant(int[] src, int width, int height, RectF rect,
            float cx, float cy, float hw, float hh, float srcCornerR, float minInward,
            float u0, float u1, float v0, float v1) {
        int x0 = Math.max(0, Math.min(width - 1, Math.round(rect.left + rect.width() * u0)));
        int x1 = Math.max(x0 + 1, Math.min(width, Math.round(rect.left + rect.width() * u1)));
        int y0 = Math.max(0, Math.min(height - 1, Math.round(rect.top + rect.height() * v0)));
        int y1 = Math.max(y0 + 1, Math.min(height, Math.round(rect.top + rect.height() * v1)));
        int stepX = Math.max(1, (x1 - x0) / 16);
        int stepY = Math.max(1, (y1 - y0) / 16);
        long sumA = 0, sumR = 0, sumG = 0, sumB = 0;
        int n = 0;
        for (int y = y0; y < y1; y += stepY) {
            int row = y * width;
            float py = y + 0.5f - cy;
            for (int x = x0; x < x1; x += stepX) {
                float px = x + 0.5f - cx;
                if (-roundRectSdf(px, py, hw, hh, srcCornerR) < minInward) {
                    continue;
                }
                int p = src[row + x];
                int a = Color.alpha(p);
                if (a < 40) {
                    continue;
                }
                int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
                if (r > 235 && g > 235 && b > 235) {
                    continue;
                }
                sumA += a;
                sumR += r;
                sumG += g;
                sumB += b;
                n++;
            }
        }
        if (n == 0) {
            return sampleQuadrantColor(src, width, height, rect, u0, u1, v0, v1);
        }
        return Color.argb((int) (sumA / n), (int) (sumR / n), (int) (sumG / n), (int) (sumB / n));
    }

    private static int sampleQuadrantColor(int[] src, int width, int height, RectF rect,
            float u0, float u1, float v0, float v1) {
        int x0 = Math.max(0, Math.min(width - 1, Math.round(rect.left + rect.width() * u0)));
        int x1 = Math.max(x0 + 1, Math.min(width, Math.round(rect.left + rect.width() * u1)));
        int y0 = Math.max(0, Math.min(height - 1, Math.round(rect.top + rect.height() * v0)));
        int y1 = Math.max(y0 + 1, Math.min(height, Math.round(rect.top + rect.height() * v1)));
        int stepX = Math.max(1, (x1 - x0) / 16);
        int stepY = Math.max(1, (y1 - y0) / 16);
        long sumA = 0, sumR = 0, sumG = 0, sumB = 0;
        int n = 0;
        for (int y = y0; y < y1; y += stepY) {
            int row = y * width;
            for (int x = x0; x < x1; x += stepX) {
                int p = src[row + x];
                int a = Color.alpha(p);
                if (a < 24) {
                    continue;
                }
                int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
                // Exclude bright white snowflake highlights from the base gradient sample.
                if (r > 238 && g > 238 && b > 238) {
                    continue;
                }
                sumA += a;
                sumR += r;
                sumG += g;
                sumB += b;
                n++;
            }
        }
        if (n == 0) {
            int cx = Math.min(width - 1, Math.max(0, Math.round(rect.centerX())));
            int cy = Math.min(height - 1, Math.max(0, Math.round(rect.centerY())));
            return src[cy * width + cx];
        }
        return Color.argb((int) (sumA / n), (int) (sumR / n), (int) (sumG / n), (int) (sumB / n));
    }

    private static float roundRectRadius(float ux, float uy, float hw, float hh, float r) {
        float ax = Math.abs(ux);
        float ay = Math.abs(uy);
        float tx = ax > 1e-6f ? hw / ax : Float.MAX_VALUE;
        float ty = ay > 1e-6f ? hh / ay : Float.MAX_VALUE;
        float tBox = Math.min(tx, ty);
        if (r <= 0.001f) {
            return tBox;
        }
        float ix = hw - r;
        float iy = hh - r;
        float bx = ax * tBox;
        float by = ay * tBox;
        if (bx <= ix || by <= iy) {
            return tBox;
        }
        float dot = ax * ix + ay * iy;
        float disc = dot * dot - (ix * ix + iy * iy - r * r);
        return dot + (float) Math.sqrt(Math.max(0f, disc));
    }

    private static float sampleAlpha(int[] src, int width, int height, float x, float y) {
        if (x < 0f || y < 0f || x > width - 1f || y > height - 1f) {
            return 0f;
        }
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = Math.min(x0 + 1, width - 1);
        int y1 = Math.min(y0 + 1, height - 1);
        float fx = x - x0;
        float fy = y - y0;
        float a00 = Color.alpha(src[y0 * width + x0]);
        float a10 = Color.alpha(src[y0 * width + x1]);
        float a01 = Color.alpha(src[y1 * width + x0]);
        float a11 = Color.alpha(src[y1 * width + x1]);
        return (a00 * (1f - fx) + a10 * fx) * (1f - fy) + (a01 * (1f - fx) + a11 * fx) * fy;
    }

    private static int samplePremulBilinear(int[] src, int width, int height, float x, float y) {
        if (x < -0.5f || y < -0.5f || x > width - 0.5f || y > height - 0.5f) {
            return 0;
        }
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = x0 + 1;
        int y1 = y0 + 1;
        float fx = x - x0;
        float fy = y - y0;
        float w00 = (1f - fx) * (1f - fy);
        float w10 = fx * (1f - fy);
        float w01 = (1f - fx) * fy;
        float w11 = fx * fy;
        int p00 = (x0 >= 0 && y0 >= 0 && x0 < width && y0 < height) ? src[y0 * width + x0] : 0;
        int p10 = (x1 >= 0 && y0 >= 0 && x1 < width && y0 < height) ? src[y0 * width + x1] : 0;
        int p01 = (x0 >= 0 && y1 >= 0 && x0 < width && y1 < height) ? src[y1 * width + x0] : 0;
        int p11 = (x1 >= 0 && y1 >= 0 && x1 < width && y1 < height) ? src[y1 * width + x1] : 0;
        float a00 = Color.alpha(p00), a10 = Color.alpha(p10), a01 = Color.alpha(p01), a11 = Color.alpha(p11);
        float a = w00 * a00 + w10 * a10 + w01 * a01 + w11 * a11;
        if (a < 0.5f) {
            return 0;
        }
        float r = (w00 * Color.red(p00) * a00 + w10 * Color.red(p10) * a10
                + w01 * Color.red(p01) * a01 + w11 * Color.red(p11) * a11) / a;
        float g = (w00 * Color.green(p00) * a00 + w10 * Color.green(p10) * a10
                + w01 * Color.green(p01) * a01 + w11 * Color.green(p11) * a11) / a;
        float b = (w00 * Color.blue(p00) * a00 + w10 * Color.blue(p10) * a10
                + w01 * Color.blue(p01) * a01 + w11 * Color.blue(p11) * a11) / a;
        int ia = Math.min(255, Math.max(0, Math.round(a)));
        int ir = Math.min(255, Math.max(0, Math.round(r)));
        int ig = Math.min(255, Math.max(0, Math.round(g)));
        int ib = Math.min(255, Math.max(0, Math.round(b)));
        return Color.argb(ia, ir, ig, ib);
    }

    private static Bitmap dimmed(Bitmap source) {
        int width = source.getWidth();
        int height = source.getHeight();
        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        result.setDensity(source.getDensity());
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            source.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int pixel = row[x];
                int red = Color.red(pixel);
                int green = Color.green(pixel);
                int blue = Color.blue(pixel);
                // Near-white reflections retain more luminance than the colored body of a tile.
                int neutral = Math.min(red, Math.min(green, blue));
                float highlight = Math.max(0, neutral - 148) / 107f;
                float factor = 0.60f + 0.28f * highlight * highlight;
                row[x] = Color.argb(Color.alpha(pixel), Math.round(red * factor),
                        Math.round(green * factor), Math.round(blue * factor));
            }
            result.setPixels(row, 0, width, 0, y, width, 1);
        }
        return result;
    }

    private static final class TileGlowDrawable extends Drawable {
        private static final String TILE_GLOW_SHADER = """
                uniform float2 size;
                uniform float cornerRadius;
                uniform float density;
                uniform float night;
                uniform float glowScale;
                uniform float alpha;
                uniform float wideBoost;

                float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
                    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
                    float outside = length(max(cornerCoord, 0.0)) - radius;
                    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
                    return outside + inside;
                }

                half4 over(half4 front, half4 back) {
                    return front + back * (1.0 - front.a);
                }

                half4 main(float2 p) {
                    float2 halfSize = size * 0.5;
                    float2 coord = p - halfSize;
                    float sd = sdRoundedRect(coord, halfSize, cornerRadius);
                    if (sd >= 0.5 || glowScale <= 0.001 || alpha <= 0.001) {
                        return half4(0.0);
                    }
                    float edgeAA = smoothstep(0.5, -0.75, sd);
                    float inwardDp = max(0.0, -sd) / max(density, 0.5);
                    float maxInward = wideBoost > 0.001 ? 22.0 : 14.0;
                    if (inwardDp >= maxInward) {
                        return half4(0.0);
                    }
                    half bA = wideBoost > 0.001
                            ? half(exp(-inwardDp / 5.2) * (1.0 - smoothstep(16.0, 22.0, inwardDp))
                                    * mix(0.26, 0.18, night) * glowScale * wideBoost)
                            : half(0.0);
                    half wA = half(exp(-inwardDp / 2.65) * mix(0.22, 0.16, night) * glowScale);
                    half mA = half(exp(-inwardDp / 0.95) * mix(0.30, 0.22, night) * glowScale);
                    half rA = half((1.0 - smoothstep(0.45, 1.15, inwardDp)) * mix(0.68, 0.48, night) * glowScale);

                    half4 broad = half4(half3(0.92, 0.96, 1.0) * bA, bA);
                    half4 wide = half4(half3(0.91, 0.955, 1.0) * wA, wA);
                    half4 mid = half4(half3(0.955, 0.985, 1.0) * mA, mA);
                    half4 rim = half4(half3(1.0) * rA, rA);
                    half4 result = over(rim, over(mid, over(wide, broad)));
                    return result * half(edgeAA * alpha);
                }
                """;
        private static final float[] FALLBACK_WIDTHS_DP = {7.0f, 4.75f, 2.75f, 1.3f, 0.55f};
        private static final int[] DAY_COLORS = {
                0x14e8f3ff, 0x22edf6ff, 0x38f2f8ff, 0x64f7fbff, 0xb8ffffff
        };
        private static final int[] NIGHT_COLORS = {
                0x10e8f3ff, 0x1aedf6ff, 0x2af2f8ff, 0x4cf7fbff, 0x88ffffff
        };

        private final WeakReference<View> hostRef;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF area = new RectF();
        private final RectF insetArea = new RectF();
        private final float density;
        private float explicitCornerPx;
        private float fallbackCornerPx;
        private boolean autoMeasure;
        private boolean hideWhenBackgroundNull;
        private float wideBoost;
        private Supplier<Drawable> cornerSource;
        private boolean night;
        private int alpha = 255;
        private RuntimeShader glowShader;
        private boolean shaderUnavailable;
        private float lastW = -1f, lastH = -1f, lastR = -1f, lastGlowScale = -1f, lastAlpha = -1f,
                lastWideBoost = -1f;
        private boolean lastNight;

        TileGlowDrawable(View host) {
            hostRef = new WeakReference<>(host);
            density = host.getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.STROKE);
            setBounds(0, 0, host.getWidth(), host.getHeight());
            host.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int w = r - l;
                int h = b - t;
                Rect cur = getBounds();
                if (cur.width() != w || cur.height() != h) {
                    setBounds(0, 0, w, h);
                    invalidateSelf();
                }
            });
        }

        void configure(float explicitCornerPx, float fallbackCornerPx, boolean autoMeasure,
                boolean night, Supplier<Drawable> cornerSource, boolean hideWhenBackgroundNull,
                float wideBoost) {
            this.explicitCornerPx = explicitCornerPx;
            this.fallbackCornerPx = fallbackCornerPx;
            this.autoMeasure = autoMeasure;
            this.night = night;
            this.cornerSource = cornerSource;
            this.hideWhenBackgroundNull = hideWhenBackgroundNull;
            this.wideBoost = Math.max(0f, wideBoost);
            invalidateSelf();
        }

        private float resolveCornerRadiusPx(float minSide) {
            float maxR = minSide * 0.5f;
            if (explicitCornerPx > 0f) {
                return Math.min(explicitCornerPx, maxR);
            }
            if (autoMeasure) {
                Drawable src = cornerSource != null ? cornerSource.get() : null;
                if (src == null) {
                    View host = hostRef.get();
                    src = host != null ? host.getBackground() : null;
                }
                float ratio = measureDrawableCornerRatio(src);
                if (ratio > 0f) {
                    return Math.min(minSide * ratio, maxR);
                }
            }
            return fallbackCornerPx > 0f ? Math.min(fallbackCornerPx, maxR) : Math.min(22f * density, maxR);
        }

        @Override
        public void draw(Canvas canvas) {
            if (!isVisible() || alpha <= 0) {
                return;
            }
            if (hideWhenBackgroundNull) {
                View host = hostRef.get();
                if (host == null || host.getBackground() == null) {
                    return;
                }
            }
            Rect bounds = getBounds();
            int w = bounds.width();
            int h = bounds.height();
            if (w <= 0 || h <= 0) {
                return;
            }
            float minSide = Math.min(w, h);
            float r = resolveCornerRadiusPx(minSide);
            MaterialParams mp = MaterialParams.current();
            float glowScale = mp.scaleGradientGlowAlpha(255) / 255f;
            if (glowScale <= 0.001f) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated() && !shaderUnavailable) {
                try {
                    if (glowShader == null) {
                        glowShader = new RuntimeShader(TILE_GLOW_SHADER);
                    }
                    float normAlpha = alpha / 255f;
                    if (w != lastW || h != lastH || r != lastR || night != lastNight
                            || glowScale != lastGlowScale || normAlpha != lastAlpha
                            || wideBoost != lastWideBoost) {
                        glowShader.setFloatUniform("size", w, h);
                        glowShader.setFloatUniform("cornerRadius", r);
                        glowShader.setFloatUniform("density", density);
                        glowShader.setFloatUniform("night", night ? 1f : 0f);
                        glowShader.setFloatUniform("glowScale", glowScale);
                        glowShader.setFloatUniform("alpha", normAlpha);
                        glowShader.setFloatUniform("wideBoost", wideBoost);
                        lastW = w;
                        lastH = h;
                        lastR = r;
                        lastNight = night;
                        lastGlowScale = glowScale;
                        lastAlpha = normAlpha;
                        lastWideBoost = wideBoost;
                    }
                    shaderPaint.setShader(glowShader);
                    int save = canvas.save();
                    try {
                        canvas.translate(bounds.left, bounds.top);
                        canvas.drawRect(0, 0, w, h, shaderPaint);
                    } finally {
                        shaderPaint.setShader(null);
                        canvas.restoreToCount(save);
                    }
                    return;
                } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
                    shaderUnavailable = true;
                }
            }
            area.set(bounds);
            int[] colors = night ? NIGHT_COLORS : DAY_COLORS;
            for (int i = 0; i < FALLBACK_WIDTHS_DP.length; i++) {
                int color = colors[i];
                int a = mp.scaleGradientGlowAlpha((Color.alpha(color) * alpha + 127) / 255);
                if (a <= 0) {
                    continue;
                }
                float strokePx = FALLBACK_WIDTHS_DP[i] * density;
                float halfStroke = strokePx * 0.5f;
                insetArea.set(area);
                insetArea.inset(halfStroke, halfStroke);
                float sr = Math.max(0f, r - halfStroke);
                paint.setStrokeWidth(strokePx);
                paint.setColor((color & 0x00ffffff) | (a << 24));
                canvas.drawRoundRect(insetArea, sr, sr, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            shaderPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class TileLiquidGlassDrawable extends DrawableWrapper {
        private final View host;
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final Rect glassBounds = new Rect();
        private final RectF area = new RectF();
        private final float[] corners = new float[4];
        private float cornerRadiusPx;
        private float fallbackCornerPx;
        private boolean autoMeasure;
        private boolean hideWhenBackgroundNull;
        private Supplier<Drawable> cornerSource;
        private float insetRatio;
        private boolean night;
        private LockWallpaper follow;
        private boolean suppressSpecular;
        private int alpha = 255;

        TileLiquidGlassDrawable(View host, Drawable original) {
            super(original);
            this.host = host;
            this.alpha = original != null ? original.getAlpha() : 255;
        }

        void configure(float cornerRadiusPx, float fallbackCornerPx, boolean autoMeasure,
                boolean night, LockWallpaper follow, float insetRatio,
                Supplier<Drawable> cornerSource, boolean suppressSpecular) {
            this.cornerRadiusPx = cornerRadiusPx;
            this.fallbackCornerPx = fallbackCornerPx;
            this.autoMeasure = autoMeasure;
            this.night = night;
            this.follow = follow;
            this.insetRatio = insetRatio;
            this.cornerSource = cornerSource;
            this.suppressSpecular = suppressSpecular;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            if (alpha <= 0) {
                return;
            }
            Rect bounds = getBounds();
            int w = bounds.width();
            int h = bounds.height();
            if (w <= 0 || h <= 0 || !host.isAttachedToWindow()) {
                super.draw(canvas);
                return;
            }
            Drawable inner = getDrawable();
            boolean isDeviceCard = host.getClass().getName().startsWith("com.oplus.deviceplugin.sdk.");
            boolean isSquare = Math.abs(w - h) <= Math.max(w, h) * 0.15f;
            float effectiveInset = insetRatio;
            if (effectiveInset <= 0f && isSquare && cornerRadiusPx <= 0f && !autoMeasure && inner != null
                    && !isDeviceCard) {
                // Defensive fallback for 1x1 circular QS tiles whose transparent PNG padding is ~5% per side.
                effectiveInset = 0.048f;
            }
            int inset = (inner != null && effectiveInset > 0f)
                    ? Math.round(Math.min(w, h) * effectiveInset) : 0;
            glassBounds.set(bounds.left + inset, bounds.top + inset,
                    bounds.right - inset, bounds.bottom - inset);
            if (glassBounds.isEmpty()) {
                glassBounds.set(bounds);
            }
            float minSide = Math.min(glassBounds.width(), glassBounds.height());
            float maxR = minSide * 0.5f;
            float r;
            if (cornerRadiusPx > 0f) {
                r = Math.min(cornerRadiusPx, maxR);
            } else if (autoMeasure || isDeviceCard) {
                Drawable src = cornerSource != null ? cornerSource.get() : null;
                if (src == null) {
                    src = inner;
                }
                float ratio = measureDrawableCornerRatio(src);
                if (ratio > 0f) {
                    r = Math.min(maxR, minSide * ratio);
                } else if (fallbackCornerPx > 0f) {
                    r = Math.min(fallbackCornerPx, maxR);
                } else {
                    r = isDeviceCard ? minSide * (16f / 62f) : maxR;
                }
            } else {
                r = maxR;
            }
            area.set(glassBounds);
            clipPath.rewind();
            clipPath.addRoundRect(area, r, r, Path.Direction.CW);
            LiquidGlass.setUniformRadius(corners, r);
            LiquidGlass.trackPosition(host);

            boolean refracted = false;
            LockWallpaper backdrop = follow;
            if (backdrop != null && backdrop.enabled()) {
                refracted = LiquidGlass.drawRefractedBackdrop(canvas, host, glassBounds, corners, clipPath,
                        9.5f, 20f, 24f, 0.48f, backdrop.shadeGlassOpacity(alpha),
                        (recording, padded) -> {
                            backdrop.observeView(host);
                            return backdrop.drawPageLensBackdrop(recording, padded, host, night, 255, true);
                        });
            }
            int tileTint = MaterialParams.current().scaleTintArgb(night ? 0x2a101826 : 0x2affffff);
            int tileTintAlpha = ((tileTint >>> 24) & 0xff) * alpha / 255;
            if (inner != null) {
                if (tileTintAlpha > 0) {
                    tintPaint.setColor((tileTintAlpha << 24) | (tileTint & 0x00ffffff));
                    canvas.drawRoundRect(area, r, r, tintPaint);
                }
                if (alpha < 255 && inner instanceof LayerDrawable) {
                    int layer = canvas.saveLayerAlpha(bounds.left, bounds.top, bounds.right, bounds.bottom, alpha);
                    try {
                        super.draw(canvas);
                    } finally {
                        canvas.restoreToCount(layer);
                    }
                } else {
                    super.draw(canvas);
                }
                LiquidGlass.drawGlassGrain(canvas, glassBounds, clipPath, alpha);
            } else if (suppressSpecular) {
                if (tileTintAlpha > 0) {
                    tintPaint.setColor((tileTintAlpha << 24) | (tileTint & 0x00ffffff));
                    canvas.drawRoundRect(area, r, r, tintPaint);
                }
                LiquidGlass.drawGlassGrain(canvas, glassBounds, clipPath, alpha);
            } else {
                int specularAlpha = Math.round(alpha * 0.28f);
                if (specularAlpha > 0) {
                    LiquidGlass.drawSpecularOverlay(canvas, host, glassBounds, corners, clipPath,
                            night, !refracted, specularAlpha, night ? 0x2a101826 : 0x2affffff);
                }
                int remainingGrainAlpha = Math.max(0, alpha - specularAlpha);
                if (remainingGrainAlpha > 0) {
                    LiquidGlass.drawGlassGrain(canvas, glassBounds, clipPath, remainingGrainAlpha);
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = Math.max(0, Math.min(255, alpha));
            if (!(getDrawable() instanceof LayerDrawable)) {
                super.setAlpha(this.alpha);
            } else {
                invalidateSelf();
            }
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }

    static float measureDrawableCornerRatio(Drawable drawable) {
        Bitmap bitmap = unwrapBitmap(drawable, 0);
        if (bitmap == null || bitmap.isRecycled()) {
            return 0f;
        }
        int generation = bitmap.getGenerationId();
        synchronized (bitmapCornerRatios) {
            CornerSample cached = bitmapCornerRatios.get(bitmap);
            if (cached != null && cached.generation == generation) {
                return cached.ratio;
            }
        }
        float ratio = measureBitmapCornerRatio(bitmap);
        synchronized (bitmapCornerRatios) {
            bitmapCornerRatios.put(bitmap, new CornerSample(generation, ratio));
        }
        return ratio;
    }

    private static Bitmap unwrapBitmap(Drawable drawable, int depth) {
        if (drawable == null || depth > 6) {
            return null;
        }
        if (drawable instanceof BitmapDrawable bd) {
            return bd.getBitmap();
        }
        if (drawable instanceof DrawableWrapper wrapper) {
            Bitmap found = unwrapBitmap(wrapper.getDrawable(), depth + 1);
            if (found != null) {
                return found;
            }
        }
        if (drawable instanceof LayerDrawable layers) {
            int count = layers.getNumberOfLayers();
            for (int i = count - 1; i >= 0; i--) {
                Drawable layer = layers.getDrawable(i);
                if (layer != null && layer.getAlpha() > 0) {
                    Bitmap found = unwrapBitmap(layer, depth + 1);
                    if (found != null) {
                        return found;
                    }
                }
            }
            for (int i = count - 1; i >= 0; i--) {
                Bitmap found = unwrapBitmap(layers.getDrawable(i), depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        Drawable current = drawable.getCurrent();
        if (current != null && current != drawable) {
            return unwrapBitmap(current, depth + 1);
        }
        return null;
    }

    interface PixelRowReader {
        void readRow(int x, int y, int width, int[] out);
    }

    static final class CornerMetrics {
        private CornerMetrics() {}

        static float measure(int w, int h, PixelRowReader reader) {
            if (w < 8 || h < 8 || reader == null) {
                return 0f;
            }
            int step = Math.max(1, Math.min(w, h) / 48);
            int[] row = new int[w];
            int maxAlpha = 0;
            for (int y = 0; ; y += step) {
                int sy = Math.min(y, h - 1);
                reader.readRow(0, sy, w, row);
                for (int x = 0; x < w; x++) {
                    int a = row[x] >>> 24;
                    if (a > maxAlpha) {
                        maxAlpha = a;
                    }
                }
                if (sy == h - 1) {
                    break;
                }
            }
            if (maxAlpha < 16) {
                return 0f;
            }
            int thresh = Math.max(8, (maxAlpha + 1) / 2);
            int minX = w;
            int minY = h;
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; ; y += step) {
                int sy = Math.min(y, h - 1);
                reader.readRow(0, sy, w, row);
                for (int x = 0; x < w; x++) {
                    if ((row[x] >>> 24) >= thresh) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (sy < minY) minY = sy;
                        if (sy > maxY) maxY = sy;
                    }
                }
                if (sy == h - 1) {
                    break;
                }
            }
            if (maxX < minX || maxY < minY) {
                return 0f;
            }
            int refineTop = Math.max(0, minY - step + 1);
            for (int y = minY - 1; y >= refineTop; y--) {
                reader.readRow(0, y, w, row);
                boolean hit = false;
                for (int x = 0; x < w; x++) {
                    if ((row[x] >>> 24) >= thresh) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        hit = true;
                    }
                }
                if (hit) {
                    minY = y;
                }
            }
            int refineBottom = Math.min(h - 1, maxY + step - 1);
            for (int y = maxY + 1; y <= refineBottom; y++) {
                reader.readRow(0, y, w, row);
                boolean hit = false;
                for (int x = 0; x < w; x++) {
                    if ((row[x] >>> 24) >= thresh) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        hit = true;
                    }
                }
                if (hit) {
                    maxY = y;
                }
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            int minSide = Math.min(cw, ch);
            if (minSide < 8) {
                return 0f;
            }
            int limit = minSide / 2;
            // Read both ends of each sampled row. A badge, notch or square corner
            // should not stand in for the other three corners.
            int stride = Math.max(1, limit / 64);
            float[][] samples = new float[4][(limit + stride - 1) / stride];
            int[] counts = new int[4];
            for (int dy = 1; dy < limit; dy += stride) {
                for (int side = 0; side < 2; side++) {
                    reader.readRow(minX, side == 0 ? minY + dy : maxY - dy, cw, row);
                    for (int end = 0; end < 2; end++) {
                        int index = side * 2 + end;
                        int dx = 0;
                        while (dx <= limit && (row[end == 0 ? dx : cw - 1 - dx] >>> 24) < thresh) {
                            dx++;
                        }
                        if (dx > 0 && dx <= limit) {
                            float fy = dy + 0.5f;
                            samples[index][counts[index]++] = dx + fy + (float) Math.sqrt(2f * dx * fy);
                        }
                    }
                }
            }
            float[] radii = new float[4];
            for (int i = 0; i < 4; i++) {
                if (counts[i] > 0) {
                    java.util.Arrays.sort(samples[i], 0, counts[i]);
                    radii[i] = samples[i][counts[i] / 2];
                }
            }
            java.util.Arrays.sort(radii);
            float med = (radii[1] + radii[2]) * .5f;
            if (med == 0f) return 0f;
            float ratio = med / minSide;
            if (ratio >= 0.46f) {
                return 0.5f;
            }
            return Math.max(0.05f, Math.min(0.5f, ratio));
        }
    }

    static float measureCornerRatio(int w, int h, PixelRowReader reader) {
        return CornerMetrics.measure(w, h, reader);
    }

    private static float measureBitmapCornerRatio(Bitmap bitmap) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        if (w < 8 || h < 8) {
            return 0f;
        }
        try {
            return measureCornerRatio(w, h, (x, y, width, out) -> bitmap.getPixels(out, 0, width, x, y, width, 1));
        } catch (RuntimeException ignored) {
            return 0f;
        }
    }
}
