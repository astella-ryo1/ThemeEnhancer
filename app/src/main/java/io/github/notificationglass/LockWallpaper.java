package io.github.notificationglass;

import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.View;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.json.JSONArray;
import org.json.JSONObject;

final class LockWallpaper {
    // The legacy lock_wallpaper setting still stores the original six bits.
    static final int ALL = (1 << ThemePreferences.LEGACY_SCOPE_COUNT) - 1;
    private static final String OPTIONS = "io.github.notificationglass.lock_wallpaper";
    static final String MIRROR = "io.github.notificationglass.lock_wallpaper_variant";
    static final String PORTRAIT_MIRROR = "io.github.notificationglass.lock_portrait_variant";
    static final float MAX_LAYER_BLUR_DP = 20f;
    private static final String THEME_VALUE = "33d273715c7548";
    private static final String UNLOCK_ENGINE_PKG = "oplus_customize_unlock_change_pkg";
    private static final String UIENGINE_PACKAGE = "com.oplus.uiengine";
    private static final File CONFIG = new File("/data/theme/config");
    private static final File ARCHIVE_DIR = new File("/data/theme/applying/livewallpaper");
    private static final File ORIGINAL_ARCHIVE = new File(ARCHIVE_DIR, ThemePreferences.CUSTOM_THEME_ID);
    private static final File LOCAL_ARCHIVE = new File(ARCHIVE_DIR, ThemePreferences.LOCAL_THEME_ID);

    static File archive() {
        return selectArchive(ThemePreferences.wallpaperThemeId(), ORIGINAL_ARCHIVE, LOCAL_ARCHIVE);
    }

    static File selectArchive(String id, File original, File local) {
        boolean useLocal = ThemePreferences.LOCAL_THEME_ID.equals(id);
        File preferred = useLocal ? local : original;
        File fallback = useLocal ? original : local;
        if (preferred.isFile() && preferred.canRead() && preferred.length() > 0) return preferred;
        return fallback.isFile() && fallback.canRead() && fallback.length() > 0 ? fallback : preferred;
    }

    static final String[] IMAGES = {
        "assets/bz_0.png", "assets/bz_1.png", "assets/bz_2.png", "assets/bz_3.jpg"
    };
    static final String[] PORTRAIT_NO_PHONE = {
        "wallpaper/portrait-no-phone/bz_0.png", "wallpaper/portrait-no-phone/bz_1.png",
        "wallpaper/portrait-no-phone/bz_2.png", "wallpaper/portrait-no-phone/bz_3.jpg"
    };
    static final String[] LANDSCAPE_IMAGES = {
        "wallpaper/landscape/snow.png", "wallpaper/landscape/aurora.png",
        "wallpaper/landscape/violet.png", "wallpaper/landscape/chibi.png"
    };
    static final String[] LANDSCAPE_NO_PHONE = {
        "wallpaper/landscape-no-phone/snow.png", "wallpaper/landscape-no-phone/aurora.png",
        "wallpaper/landscape-no-phone/violet.png", "wallpaper/landscape-no-phone/chibi.png"
    };
    static final String[] PREVIEW_ASSETS = LANDSCAPE_IMAGES;
    static final String[] PREVIEW_NO_PHONE_ASSETS = LANDSCAPE_NO_PHONE;
    private static final int DEFAULT = IMAGES.length;
    private static final int CHIBI = 3;
    private static final int PRESET_CHIBI_AURORA = 104;
    private static final int PRESET_CHIBI_VIOLET = 105;
    private static final int CUSTOM_WALLPAPER_VARIANT = 200;
    // Light Mode theme colors sampled from desktop 「立牌」 (widget2/bz_0..2.jpg):
    // Snow #CEE2FD, Aurora #CCCEEC, Violet #F5E9FD (+ Chibi fallback).
    private static final int[] LIGHT_THEME_COLORS = {0xcee2fd, 0xccceec, 0xf5e9fd, 0xcee2fd};
    // Dark Mode theme colors sampled from desktop 「便签」 (widget1/SQhFdiMx, qr1Le2o7, 77ONzGYt):
    // Snow #A5D4F8, Aurora #B4BCF1, Violet #E4BFED (+ Chibi fallback).
    private static final int[] DARK_THEME_COLORS = {0xa5d4f8, 0xb4bcf1, 0xe4bfed, 0xa5d4f8};
    // The Q wallpaper uses the lavender in its backdrop as the second tile tone.
    private static final int[] TILE_BACKDROPS = {0x4269af, 0x34527b, 0xb29cd8, 0xa088cf, 0x234c8c};
    private static final int[] DARK_TILE_BACKDROPS = {0x4269af, 0x34527b, 0x987fc4, 0xa088cf, 0x234c8c};
    private static final float[] EYE_X = {.49f, .47f, .48f, .53f, .53f};
    private static final float[] EYE_Y = {.35f, .36f, .35f, .59f, .425f};

    private final Context context;
    private final int scopeIndex;
    private final boolean publish;
    private final boolean protectWhiteText;
    private final boolean settingsScope;
    private final boolean scopedCardBackdrop;
    private final WeakHashMap<Drawable, Boolean> drawables = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> views = new WeakHashMap<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect source = new Rect();
    private final Rect viewport = new Rect();
    private final Rect viewBounds = new Rect();
    private final LandscapeWallpaper landscape = new LandscapeWallpaper();
    private final int[] viewLocation = new int[2];
    private final int[] rootLocation = new int[2];
    private volatile int selected = -1;
    private volatile int lockVariant = -1;
    private volatile boolean enabled;
    private volatile boolean modificationsEnabled;
    private volatile int accent = -1;
    private volatile boolean lastNightMode;
    private volatile RenderOptions renderOptions;
    private volatile SurfaceOptions surfaceOptions;
    private volatile MaterialParams materialParams = MaterialParams.STANDARD;
    private volatile int backgroundMode;
    private volatile int cardMode;
    private volatile boolean bouncerFollows;
    private volatile boolean lockEngineActive;
    private final PageLayer pageLayer = new PageLayer();
    private final PageLayer cardLayer = new PageLayer();
    private final PageLayer opaqueShadeCardLayer = new PageLayer();
    private final PageLayer navigationLayer = new PageLayer();
    private LensBlur lensBlur;
    private LensBlur alternateLensBlur;
    private Bitmap lensSharpBitmap;
    private BitmapShader lensSharpShader;
    private final Matrix lensShaderMatrix = new Matrix();
    private final Paint lensShaderPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float[] lensShaderTransform = new float[4];
    private SurfaceOptions.BackgroundParams lastFilterParams;
    private int lastFilterDim;
    private ColorMatrixColorFilter pageFilter;
    private Runnable onAccentChanged;
    private Bitmap bitmap;
    private int displayedVariant = DEFAULT;
    private String cachedWebWallpaperKey;
    private String cachedWebWallpaperUri;
    private Bitmap fittedWallpaper;
    private int fittedVariant = -1;
    private int fittedDecoded = -1;
    private boolean fittedPhoneArt = true;
    private boolean fittedChibiFollow;
    private int fittedPortraitVariant = -1;
    private int contrastBrightness = 255;
    private int decoded = -1;
    private volatile boolean phoneArt = true;
    private volatile boolean chibiWallpaperEnabled = true;
    private volatile boolean chibiWallpaperFollow;
    private volatile int portraitVariant;
    private volatile boolean globalAdaptation = true;
    private volatile int pagePresetWallpaper;
    private volatile String pageCustomWallpaperId = "";
    private boolean decodedPhoneArt = true;
    private boolean decodedChibiFollow;
    private int decodedPortraitVariant = -1;
    private int decodedPresetWallpaper = -1;
    private String decodedCustomWallpaperId = "";
    private record ClockFrame(int variant, int target, Bitmap image) {}
    private volatile ClockFrame clockFrame;

    private long modified = -1;
    private long size = -1;
    private long nextArchiveCheck;
    private int customLoadRetryCount;
    private boolean customRetryPending;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable customRetryTask = () -> {
        customRetryPending = false;
        synchronized (views) {
            views.keySet().forEach(View::invalidate);
        }
    };
    private long configModified = -1;
    private long configLength = -1;
    private boolean matchingTheme;
    private boolean matchingScopeTheme;
    private static volatile long cachedScopeConfigModified = Long.MIN_VALUE;
    private static volatile long cachedScopeConfigLength = -1L;
    private static volatile boolean cachedSystemUiScopeTheme;

    static boolean shouldProtectWhiteText(String packageName) {
        return !"com.heytap.browser".equals(packageName);
    }

    LockWallpaper(Context context, boolean publish) {
        this.context = context;
        this.publish = publish;
        String packageName = context.getPackageName();
        int index = scopeIndex(packageName);
        scopeIndex = index;
        settingsScope = "com.android.settings".equals(packageName) || SubSettingsBackgrounds.supports(packageName);
        scopedCardBackdrop = PhoneSettingsBackgrounds.PACKAGE.equals(packageName)
                || SubSettingsBackgrounds.supports(packageName);
        protectWhiteText = shouldProtectWhiteText(packageName);
        ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                refresh();
            }
        };
        observe(Settings.System.getUriFor(THEME_VALUE), observer);
        observe(Settings.System.getUriFor(UNLOCK_ENGINE_PKG), observer);
        observe(Settings.Global.getUriFor(OPTIONS), observer);
        observe(RenderOptions.uri(), observer);
        observe(SurfaceOptions.uri(), observer);
        observe(ThemePreferences.moduleUri(), observer);
        observe(ThemePreferences.scopesUri(), observer);
        observe(ThemePreferences.lockFollowUri(), observer);
        observe(ThemePreferences.lockPageBgSyncUri(), observer);
        observe(ThemePreferences.phoneArtUri(), observer);
        observe(ThemePreferences.chibiWallpaperEnabledUri(), observer);
        observe(ThemePreferences.chibiWallpaperFollowUri(), observer);
        observe(Settings.Global.getUriFor(PORTRAIT_MIRROR), observer);
        observe(ThemePreferences.globalAdaptationUri(), observer);
        observe(ThemePreferences.pagePresetWallpaperUri(), observer);
        observe(ThemePreferences.pageCustomWallpaperIdUri(), observer);
        observe(MaterialParams.uri(), observer);
        if (!publish) {
            observe(Settings.Global.getUriFor(MIRROR), observer);
        }
        Context appCtx = context.getApplicationContext();
        if (appCtx != null) {
            try {
                appCtx.registerComponentCallbacks(new ComponentCallbacks() {
                    @Override
                    public void onConfigurationChanged(Configuration newConfig) {
                        refresh();
                    }

                    @Override
                    public void onLowMemory() {
                    }
                });
            } catch (RuntimeException ignored) {
            }
        }
        refresh();
    }

    private void observe(Uri uri, ContentObserver observer) {
        try {
            context.getContentResolver().registerContentObserver(uri, false, observer);
        } catch (RuntimeException unavailable) {
            // The initial read still works on builds that restrict observers.
        }
    }

    static int options(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), OPTIONS, ALL) & ALL;
        } catch (RuntimeException unavailable) {
            return ALL;
        }
    }

    static int scopeIndex(String packageName) {
        return ThemePreferences.modificationScopeIndex(packageName);
    }

    private String themePackage() {
        String pkg = context.getPackageName();
        if (PhoneSettingsBackgrounds.PACKAGE.equals(pkg)) {
            return "com.android.contacts";
        }
        if (SubSettingsBackgrounds.supports(pkg)) {
            return "com.android.settings";
        }
        return pkg;
    }

    static boolean setOptions(Context context, int options) {
        if (context == null) {
            return false;
        }
        int bits = options & ALL;
        try {
            return options(context) == bits
                    || Settings.Global.putInt(context.getContentResolver(), OPTIONS, bits);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static int effectiveLockVariant(int raw, int portrait, boolean chibiEnabled) {
        if (raw != CHIBI || chibiEnabled) return raw;
        return portrait >= 0 && portrait < CHIBI ? portrait : 0;
    }

    void refresh() {
        boolean previouslyEnabled = enabled;
        boolean moduleWasEnabled = modificationsEnabled;
        RenderOptions previous = renderOptions;
        SurfaceOptions previousSurfaces = surfaceOptions;
        MaterialParams previousMaterial = materialParams;
        RenderOptions options = RenderOptions.read(context);
        SurfaceOptions surfaces = SurfaceOptions.read(context, options);
        MaterialParams nextMaterial = MaterialParams.refresh(context);
        materialParams = nextMaterial;
        modificationsEnabled = ThemePreferences.isModuleEffective(context)
                && ThemePreferences.packageEnabled(context, options, context.getPackageName());
        boolean moduleChanged = modificationsEnabled != moduleWasEnabled;
        if (moduleChanged && !modificationsEnabled) releaseArtwork();
        int follow = ThemePreferences.readLockFollow(context);
        boolean nextGlobalAdaptation = ThemePreferences.readGlobalAdaptation(context);
        boolean globalAdaptationChanged = nextGlobalAdaptation != globalAdaptation;
        globalAdaptation = nextGlobalAdaptation;
        boolean backgroundAdapted = modificationsEnabled && (!scopedCardBackdrop || globalAdaptation);
        int previousBackgroundMode = backgroundMode;
        backgroundMode = backgroundAdapted
                ? surfaces.backgroundMode(scopeIndex, options.perScope()) : SurfaceOptions.DEFAULT;
        cardMode = backgroundAdapted
                ? surfaces.cardMode(scopeIndex, options.perScope()) : SurfaceOptions.DEFAULT;
        boolean oldBouncer = bouncerFollows;
        boolean oldEngineActive = lockEngineActive;
        boolean nextEngineActive = isLockEngineActive();
        lockEngineActive = nextEngineActive;
        bouncerFollows = publish && modificationsEnabled && nextEngineActive;
        enabled = backgroundAdapted && backgroundMode != SurfaceOptions.DEFAULT;
        renderOptions = options;
        surfaceOptions = surfaces;
        int mode = options.effectiveMode(scopeIndex, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        boolean lockMatches = matchesTheme();
        int rawVariant = lockMatches && (enabled || mode == RenderOptions.LOCK || publish)
                ? currentVariant() : -1;
        boolean nextChibiEnabled = ThemePreferences.readChibiWallpaperEnabled(context);
        boolean nextChibiFollow = nextChibiEnabled && ThemePreferences.readChibiWallpaperFollow(context);
        int nextPortraitVariant = rawVariant >= 0 && rawVariant < CHIBI ? rawVariant : readPortraitVariant(context);
        int variant = effectiveLockVariant(rawVariant, nextPortraitVariant, nextChibiEnabled);
        int previousVariant = lockVariant;
        lockVariant = variant;
        boolean chibiFollowChanged = nextChibiEnabled != chibiWallpaperEnabled
                || nextChibiFollow != chibiWallpaperFollow
                || nextPortraitVariant != portraitVariant;
        chibiWallpaperEnabled = nextChibiEnabled;
        chibiWallpaperFollow = nextChibiFollow;
        portraitVariant = nextPortraitVariant;
        int accentVariant = variant == CHIBI && chibiWallpaperFollow
                && (portraitVariant == 1 || portraitVariant == 2) ? portraitVariant : variant;
        boolean nightMode = isNightMode(context);
        boolean nightChanged = nightMode != lastNightMode;
        lastNightMode = nightMode;
        int previousAccent = accent;
        accent = !modificationsEnabled ? -1 : switch (mode) {
            case RenderOptions.CUSTOM -> options.effectiveColor(scopeIndex);
            case RenderOptions.LOCK -> accentVariant >= 0 && accentVariant < IMAGES.length
                    ? clothesColor(accentVariant, nightMode) : -1;
            default -> -1;
        };
        int nextPagePreset = ThemePreferences.readPagePresetWallpaper(context);
        String nextPageCustomId = ThemePreferences.readPageCustomWallpaperId(context);
        boolean presetOrCustomChanged = nextPagePreset != pagePresetWallpaper
                || !nextPageCustomId.equals(pageCustomWallpaperId);
        pagePresetWallpaper = nextPagePreset;
        pageCustomWallpaperId = nextPageCustomId;
        int next = -1;
        if (backgroundAdapted) {
            if (backgroundMode == SurfaceOptions.LOCK) {
                next = variant >= 0 ? variant : -1;
            } else if (backgroundMode == SurfaceOptions.PRESET) {
                next = nextPagePreset < 4 ? nextPagePreset
                        : (nextPagePreset == 4 ? PRESET_CHIBI_AURORA : PRESET_CHIBI_VIOLET);
            } else if (backgroundMode == SurfaceOptions.CUSTOM && !nextPageCustomId.isEmpty()) {
                next = CUSTOM_WALLPAPER_VARIANT;
            }
        }
        boolean nextPhoneArt = ThemePreferences.readPhoneArt(context);
        boolean phoneArtChanged = nextPhoneArt != phoneArt;
        phoneArt = nextPhoneArt;
        if (phoneArtChanged || chibiFollowChanged || presetOrCustomChanged || previousBackgroundMode != backgroundMode
                || selected != next || previousVariant != variant && backgroundMode == SurfaceOptions.LOCK) {
            invalidateArtworkCache();
        }
        boolean artworkChanged = selected != next || (publish || enabled) && previousVariant != variant
                || phoneArtChanged || chibiFollowChanged || presetOrCustomChanged;
        boolean surfaceChanged = !surfaces.equals(previousSurfaces) || oldBouncer != bouncerFollows
                || oldEngineActive != nextEngineActive
                || !nextMaterial.equals(previousMaterial);
        if (!moduleChanged && !artworkChanged && (!settingsScope || previouslyEnabled == enabled)
                && previousAccent == accent && !nightChanged && options.equals(previous) && !surfaceChanged
                && !globalAdaptationChanged && !presetOrCustomChanged) {
            return;
        }
        selected = next;
        synchronized (drawables) {
            drawables.keySet().forEach(Drawable::invalidateSelf);
        }
        synchronized (views) {
            views.keySet().forEach(View::invalidate);
        }
        if ((moduleChanged || previousAccent != accent || nightChanged || artworkChanged || surfaceChanged
                || previouslyEnabled != enabled || globalAdaptationChanged || !options.equals(previous))
                && onAccentChanged != null) {
            onAccentChanged.run();
        }
    }

    synchronized void releaseArtwork() {
        invalidateArtworkCache();
        bitmap = null;
    }

    private synchronized void invalidateArtworkCache() {
        decoded = -1;
        fittedVariant = -1;
        fittedWallpaper = null;
        clockFrame = null;
        pageLayer.key = null;
        pageLayer.node = null;
        cardLayer.key = null;
        cardLayer.node = null;
        opaqueShadeCardLayer.key = null;
        opaqueShadeCardLayer.node = null;
        navigationLayer.key = null;
        navigationLayer.node = null;
        cachedWebWallpaperKey = null;
        cachedWebWallpaperUri = null;
        lensBlur = null;
        alternateLensBlur = null;
        lensSharpBitmap = null;
        lensSharpShader = null;
    }

    private int currentVariant() {
        return readLockVariant(context, publish);
    }

    static Uri lockVariantSystemUri() {
        return Settings.System.getUriFor(THEME_VALUE);
    }

    static Uri unlockEnginePkgUri() {
        return Settings.System.getUriFor(UNLOCK_ENGINE_PKG);
    }

    static int readLockVariant(Context context, boolean publishMirror) {
        int variant = -1;
        try {
            variant = parse(Settings.System.getString(context.getContentResolver(), THEME_VALUE));
        } catch (RuntimeException unavailable) {
            // Some processes may only be able to read the SystemUI mirror.
        }
        try {
            if (publishMirror) {
                int old = Settings.Global.getInt(context.getContentResolver(), MIRROR, -1);
                if (variant != old) {
                    Settings.Global.putInt(context.getContentResolver(), MIRROR, variant);
                }
                if (variant >= 0 && variant < CHIBI) {
                    int oldPortrait = Settings.Global.getInt(context.getContentResolver(), PORTRAIT_MIRROR, -1);
                    if (variant != oldPortrait) {
                        Settings.Global.putInt(context.getContentResolver(), PORTRAIT_MIRROR, variant);
                    }
                }
            } else if (variant < 0) {
                variant = Settings.Global.getInt(context.getContentResolver(), MIRROR, -1);
            }
        } catch (RuntimeException unavailable) {
            // Direct theme reads can still be used.
        }
        return variant;
    }

    static int resolveControlCenterAccent(Context context) {
        if (context == null || !ThemePreferences.isModuleEffective(context)) {
            return -1;
        }
        RenderOptions options = RenderOptions.read(context);
        int systemUiScope = scopeIndex(ControlActivity.SYSTEM_UI);
        if (!ThemePreferences.scopeEnabled(context, options, systemUiScope)) {
            return -1;
        }
        if (ThemePreferences.readModule(context).style() != Style.OFF
                && Boolean.FALSE.equals(ThemePreferences.readNotificationOption(context, ControlActivity.QS_THEME))) {
            return -1;
        }
        int follow = ThemePreferences.readLockFollow(context);
        int mode = options.effectiveMode(systemUiScope, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        if (mode == RenderOptions.CUSTOM) {
            return options.effectiveColor(systemUiScope) & 0xffffff;
        }
        if (mode == RenderOptions.LOCK) {
            if (!hasSystemUiScopeTheme()) {
                return -1;
            }
            int variant = readLockVariant(context, false);
            if (variant < 0 || variant >= IMAGES.length) {
                return -1;
            }
            int portrait = variant < CHIBI ? variant : readPortraitVariant(context);
            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(context);
            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(context);
            int accentVariant = variant == CHIBI
                    ? (!chibiEnabled || (chibiFollow && (portrait == 1 || portrait == 2)) ? portrait : variant)
                    : variant;
            return clothesColor(accentVariant, isNightMode(context)) & 0xffffff;
        }
        return -1;
    }

    static int resolveControlCenterOrnament(Context context) {
        if (context == null || !ThemePreferences.isModuleEffective(context)) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        RenderOptions options = RenderOptions.read(context);
        int systemUiScope = scopeIndex(ControlActivity.SYSTEM_UI);
        if (!ThemePreferences.scopeEnabled(context, options, systemUiScope)) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        if (ThemePreferences.readModule(context).style() != Style.OFF
                && Boolean.FALSE.equals(ThemePreferences.readNotificationOption(context, ControlActivity.QS_THEME))) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        int follow = ThemePreferences.readLockFollow(context);
        int mode = options.effectiveMode(systemUiScope, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        if (mode != RenderOptions.LOCK || !hasSystemUiScopeTheme()) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        int variant = readLockVariant(context, false);
        return ornamentForLockVariant(context, variant);
    }

    static int ornamentForLockVariant(Context context, int variant) {
        if (variant == 1) {
            return ThemeGradientOrnaments.ORNAMENT_STAR;
        }
        if (variant == 2) {
            return ThemeGradientOrnaments.ORNAMENT_BUTTERFLY;
        }
        if (variant == CHIBI && context != null) {
            int portrait = readPortraitVariant(context);
            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(context);
            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(context);
            if (!chibiEnabled || (chibiFollow && (portrait == 1 || portrait == 2))) {
                if (portrait == 1) {
                    return ThemeGradientOrnaments.ORNAMENT_STAR;
                }
                if (portrait == 2) {
                    return ThemeGradientOrnaments.ORNAMENT_BUTTERFLY;
                }
            }
        }
        return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
    }

    int ornamentType() {
        if (!modificationsEnabled) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        RenderOptions options = renderOptions;
        if (options == null) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        int follow = ThemePreferences.readLockFollow(context);
        int mode = options.effectiveMode(scopeIndex, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        if (mode != RenderOptions.LOCK) {
            return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        }
        int v = lockVariant;
        if (v == 1) {
            return ThemeGradientOrnaments.ORNAMENT_STAR;
        }
        if (v == 2) {
            return ThemeGradientOrnaments.ORNAMENT_BUTTERFLY;
        }
        if (v == CHIBI && (!chibiWallpaperEnabled
                || (chibiWallpaperFollow && (portraitVariant == 1 || portraitVariant == 2)))) {
            if (portraitVariant == 1) {
                return ThemeGradientOrnaments.ORNAMENT_STAR;
            }
            if (portraitVariant == 2) {
                return ThemeGradientOrnaments.ORNAMENT_BUTTERFLY;
            }
        }
        return ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
    }

    private static boolean hasSystemUiScopeTheme() {
        long time = CONFIG.lastModified();
        long length = CONFIG.length();
        if (time == cachedScopeConfigModified && length == cachedScopeConfigLength) {
            return cachedSystemUiScopeTheme;
        }
        boolean matched = false;
        try {
            if (CONFIG.isFile() && length > 0) {
                String config = new String(Files.readAllBytes(CONFIG.toPath()), StandardCharsets.UTF_8);
                JSONObject data = new JSONObject(config);
                matched = containsTheme(data.optJSONArray("other"), ControlActivity.SYSTEM_UI);
            }
        } catch (Exception unavailable) {
            matched = false;
        }
        cachedScopeConfigModified = time;
        cachedScopeConfigLength = length;
        cachedSystemUiScopeTheme = matched;
        return matched;
    }

    static int readPortraitVariant(Context context) {
        if (context == null) {
            return 0;
        }
        try {
            int value = Settings.Global.getInt(context.getContentResolver(), PORTRAIT_MIRROR, 0);
            return value >= 0 && value < CHIBI ? value : 0;
        } catch (RuntimeException unavailable) {
            return 0;
        }
    }

    boolean enabled() {
        return enabled;
    }

    boolean modificationsEnabled() {
        return modificationsEnabled;
    }

    int accent() {
        return accent;
    }

    int surfaceColor() {
        return accent < 0 ? RenderOptions.DEFAULT_COLOR : accent;
    }

    static boolean isNightMode(Context context) {
        try {
            int sysMode = Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (sysMode == Configuration.UI_MODE_NIGHT_YES) {
                return true;
            }
            if (sysMode == Configuration.UI_MODE_NIGHT_NO) {
                return false;
            }
        } catch (RuntimeException ignored) {
        }
        if (context != null && context.getResources() != null) {
            return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        }
        return false;
    }

    static int clothesColor(int variant) {
        return clothesColor(variant, isNightMode(null));
    }

    static int clothesColor(int variant, boolean night) {
        int[] palette = night ? DARK_THEME_COLORS : LIGHT_THEME_COLORS;
        return palette[variant >= 0 && variant < palette.length ? variant : 0];
    }

    int cardMode() {
        return cardMode;
    }

    int backgroundMode() {
        return backgroundMode;
    }

    private boolean isLockEngineActive() {
        try {
            String pkg = Settings.System.getString(context.getContentResolver(), UNLOCK_ENGINE_PKG);
            return UIENGINE_PACKAGE.equals(pkg);
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    boolean isThemedLockScreenActive() {
        return modificationsEnabled && lockEngineActive && lockVariant >= 0;
    }

    boolean bouncerFollows() {
        return bouncerFollows && lockEngineActive && lockVariant >= 0;
    }

    SurfaceOptions.BackgroundParams params() {
        return surfaceOptions.params();
    }

    int bannerArtVariant() {
        int variant = lockVariant;
        return variant >= 0 && variant <= CHIBI ? variant : -1;
    }

    int portraitVariant() {
        return portraitVariant;
    }

    boolean usesChibiTilePalette() {
        return selected == CHIBI || selected == PRESET_CHIBI_AURORA || selected == PRESET_CHIBI_VIOLET;
    }

    int tileBackdrop() {
        int variant = selected;
        int[] palette = isNightMode(context) ? DARK_TILE_BACKDROPS : TILE_BACKDROPS;
        if (variant == PRESET_CHIBI_AURORA || variant == PRESET_CHIBI_VIOLET) {
            variant = CHIBI;
        } else if (variant == CUSTOM_WALLPAPER_VARIANT) {
            variant = DEFAULT;
        }
        return palette[variant >= 0 && variant < palette.length ? variant : DEFAULT];
    }

    synchronized boolean hasAppliedTheme() {
        refreshThemeConfig();
        return modificationsEnabled && matchingScopeTheme;
    }

    void onAccentChanged(Runnable listener) {
        onAccentChanged = listener;
    }

    Bitmap bouncerSource() {
        if (!bouncerFollows()) return null;
        int target = lockVariant < CHIBI ? lockVariant : portraitVariant;
        Bitmap image = LockPageBackgroundSync.cachedAsset(target >= 0 && target < CHIBI ? target : 0);
        return image != null ? image : clockWallpaperSource();
    }

    private int clockTarget(int variant) {
        if (variant < CHIBI) return variant;
        int portrait = portraitVariant;
        return chibiWallpaperFollow && (portrait == 1 || portrait == 2) ? portrait : -1;
    }

    Bitmap clockWallpaperSource() {
        ClockFrame frame = clockFrame;
        int variant = lockVariant;
        if (!isThemedLockScreenActive() || frame == null || frame.variant != variant
                || frame.target != clockTarget(variant) || frame.image.isRecycled()) return null;
        return frame.image;
    }

    // Called on styleWorker, outside the monitor shared by all draw hooks.
    void prepareClockWallpaper() {
        int variant = lockVariant;
        if (!isThemedLockScreenActive() || variant < 0 || variant >= IMAGES.length) return;
        int target = clockTarget(variant);
        if (clockWallpaperSource() != null) return;
        Bitmap image = target < 0 ? null : LockPageBackgroundSync.prepareAsset(context, target);
        if (image == null && variant == CHIBI && target >= 0) {
            image = ChibiWallpaperFollow.build(context, target, false, false);
        }
        if (image == null) image = readNoPhonePortrait(variant, archive());
        synchronized (this) {
            if (image != null && !image.isRecycled() && isThemedLockScreenActive()
                    && variant == lockVariant && target == clockTarget(variant)) {
                clockFrame = new ClockFrame(variant, target, image);
            }
        }
    }

    boolean hasAlternate() {
        int variant = selected;
        return (variant >= 0 && variant < DEFAULT)
                || variant == PRESET_CHIBI_AURORA
                || variant == PRESET_CHIBI_VIOLET
                || variant == CUSTOM_WALLPAPER_VARIANT;
    }

    private static int parse(String value) {
        if (value == null) {
            return -1;
        }
        try {
            double number = Double.parseDouble(value);
            int index = (int) number;
            return number == index && index >= 0 && index < IMAGES.length ? index : -1;
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    Drawable wrap(Drawable original, boolean themed, BooleanSupplier dim) {
        if (original instanceof FollowingDrawable) {
            return original;
        }
        return track(new FollowingDrawable(original, themed, dim, null));
    }

    boolean ownsPageBackground(View root) {
        return root.getBackground() instanceof FollowingDrawable;
    }

    Drawable wrapSettings(Drawable original, BooleanSupplier dim, BooleanSupplier active) {
        if (original instanceof FollowingDrawable) {
            return original;
        }
        return track(new FollowingDrawable(original, false, dim, active));
    }

    <T extends Drawable> T track(T drawable) {
        synchronized (drawables) {
            drawables.put(drawable, true);
        }
        return drawable;
    }

    void observeView(View view) {
        synchronized (views) {
            views.put(view, true);
        }
    }

    synchronized boolean draw(Canvas canvas, Rect bounds, boolean dim, int alpha) {
        return draw(canvas, bounds, null, false, dim, alpha);
    }

    synchronized boolean drawPanel(Canvas canvas, Rect bounds, boolean dim, int alpha) {
        return draw(canvas, bounds, null, false, dim, alpha, false);
    }

    synchronized boolean drawPanelLensBackdrop(Canvas canvas, Rect bounds, View view, View panel,
            boolean dim, int alpha) {
        return draw(canvas, bounds, view, true, dim, alpha, false, null, 0f, pageLayer, false, panel, false, true);
    }

    synchronized boolean drawPageLensBackdrop(Canvas canvas, Rect bounds, View view, boolean dim,
            int alpha, boolean includeScroll) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, false, null, 0f, pageLayer, false, null, true, true);
    }

    synchronized boolean drawSharpLensBackdrop(Canvas canvas, Rect bounds, View view, boolean dim,
            int alpha, boolean includeScroll) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, false, null, -1f, pageLayer, false);
    }

    synchronized boolean drawInWindow(Canvas canvas, View view, boolean dim) {
        viewBounds.set(view.getScrollX(), view.getScrollY(),
                view.getScrollX() + view.getWidth(), view.getScrollY() + view.getHeight());
        return draw(canvas, viewBounds, view, true, dim, 255, false, view.getBackground(), 0f);
    }

    synchronized boolean drawScrim(Canvas canvas, Rect bounds, View view, boolean dim, int alpha) {
        return draw(canvas, bounds, view, true, dim, alpha, false, null, 0f);
    }

    synchronized boolean drawGeneralPageBackdrop(Canvas canvas, Rect bounds, View view, boolean dim, int alpha) {
        return draw(canvas, bounds, view, true, dim, alpha, false, null, 0f, pageLayer, false);
    }

    int shadeGlassOpacity(int alpha) {
        return (100 - params().transparency()) * alpha / 100;
    }

    synchronized boolean drawShadeGlassBackdrop(Canvas canvas, Rect bounds, View view, boolean dim, int alpha) {
        return drawShadeGlassBackdrop(canvas, bounds, view, dim, alpha, false);
    }

    synchronized boolean drawShadeGlassBackdrop(Canvas canvas, Rect bounds, View view, boolean dim, int alpha,
            boolean opaqueFallback) {
        if (!enabled || bounds.isEmpty() || alpha <= 0) {
            return false;
        }
        int maskAlpha = opaqueFallback ? alpha : shadeGlassOpacity(alpha);
        PageLayer layer = opaqueFallback ? opaqueShadeCardLayer : cardLayer;
        return maskAlpha > 0 && draw(canvas, bounds, view, true, dim, maskAlpha, false, null, 22f, layer, false, null, true);
    }

    synchronized boolean drawPageBackdrop(Canvas canvas, Rect bounds, View view, boolean dim, int alpha,
            Drawable original) {
        return draw(canvas, bounds, view, true, dim, alpha, false, original, 0f);
    }

    boolean isWindowDimmed(View view) {
        View root = view == null ? null : view.getRootView();
        Drawable bg = root == null ? null : root.getBackground();
        if (bg instanceof FollowingDrawable backdrop) {
            return backdrop.dim.getAsBoolean();
        }
        return view != null && ThemeBackgrounds.systemNight(view.getResources());
    }

    synchronized boolean drawCardBackdrop(Canvas canvas, Rect bounds, View view) {
        boolean dim = isWindowDimmed(view);
        if (draw(canvas, bounds, view, false, dim, 198, false, null, 18f)) {
            return true;
        }
        if (!(scopedCardBackdrop || SettingsPageBackgrounds.isAppListPage(view))
                || !SurfaceOptions.isGlass(cardMode) || bounds.isEmpty()) {
            return false;
        }
        if ((!enabled || selected < 0) && draw(canvas, bounds, view, false, dim, 255, true, null, 18f)) {
            return true;
        }
        paint.setColorFilter(null);
        paint.setColor(pageColor(dim));
        canvas.drawRect(bounds, paint);
        return true;
    }

    synchronized void drawFrostedCardBackdrop(Canvas canvas, Rect bounds, View view, int opacity) {
        draw(canvas, bounds, view, false, ThemeBackgrounds.systemNight(view.getResources()),
                opacity, false, null, 24f, opacity == 150 ? cardLayer : navigationLayer);
    }

    synchronized void drawNavigationMenu(Canvas canvas, View view, Rect bounds, android.graphics.Path path) {
        boolean dim = ThemeBackgrounds.systemNight(view.getResources());
        int saved = canvas.save();
        try {
            canvas.clipPath(path);
            boolean wallpaperDrawn = draw(canvas, bounds, view, false, dim, 255, false, null, 12f,
                    navigationLayer);
            paint.setColorFilter(null);
            paint.setColor(pageColor(dim));
            paint.setAlpha(wallpaperDrawn ? 104 : 255);
            canvas.drawRect(bounds, paint);
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    synchronized void drawHallHeader(Canvas canvas, Rect bounds, View view, Drawable pageBackground) {
        boolean dim = pageBackground instanceof FollowingDrawable backdrop ? backdrop.dim.getAsBoolean() : isWindowDimmed(view);
        if (draw(canvas, bounds, view, false, dim, 255, false, null, 0f)) {
            return;
        }
        paint.setColorFilter(null);
        paint.setColor(pageColor(dim));
        canvas.drawRect(bounds, paint);
    }

    synchronized boolean hasCustomPageBackdrop() {
        return enabled && (backgroundMode == SurfaceOptions.COLOR || prepareBitmap(selected));
    }

    synchronized boolean hasBitmapWallpaper() {
        return enabled && backgroundMode != SurfaceOptions.COLOR && prepareBitmap(selected);
    }

    synchronized boolean supportsGlassSampling() {
        return hasBitmapWallpaper();
    }

    synchronized boolean pageWallpaperReady() {
        return hasCustomPageBackdrop();
    }

    synchronized String webViewBlurredWallpaperDataUri(View webView, boolean dim, int blurPct) {
        if (!hasBitmapWallpaper() || webView == null) {
            return "";
        }
        View root = webView.getRootView();
        int rootW = root != null ? root.getWidth() : 0;
        int rootH = root != null ? root.getHeight() : 0;
        if (rootW <= 0 || rootH <= 0) {
            return "";
        }
        int clampedBlur = Math.max(0, Math.min(200, blurPct));
        String key = selected + ":" + backgroundMode + ":" + (dim ? 1 : 0) + ":" + clampedBlur
                + ":" + rootW + "x" + rootH + ":" + surfaceColor() + ":"
                + System.identityHashCode(bitmap) + ":" + params().hashCode() + ":" + renderOptions.fills(scopeIndex);
        if (key.equals(cachedWebWallpaperKey) && cachedWebWallpaperUri != null) {
            return cachedWebWallpaperUri;
        }
        int w = Math.min(rootW, 270);
        int h = Math.max(1, Math.round((float) rootH * w / rootW));
        Bitmap snap = null;
        try {
            snap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(snap);
            if (!draw(c, new Rect(0, 0, w, h), null, false, dim, 255)) {
                return "";
            }
            if (clampedBlur > 0) {
                int radius = Math.max(1, Math.min(26, Math.round(7.5f * (clampedBlur / 100f) * (w / 270f))));
                boxBlurBitmap(snap, radius);
            }
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(24576);
            if (!snap.compress(Bitmap.CompressFormat.JPEG, 82, out)) {
                return "";
            }
            String uri = "data:image/jpeg;base64,"
                    + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP);
            cachedWebWallpaperKey = key;
            cachedWebWallpaperUri = uri;
            return uri;
        } catch (RuntimeException | OutOfMemoryError ignored) {
            return "";
        } finally {
            if (snap != null && !snap.isRecycled()) {
                snap.recycle();
            }
        }
    }

    private static void boxBlurBitmap(Bitmap bmp, int radius) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 1 || h <= 1 || radius <= 0) {
            return;
        }
        int[] src = new int[w * h];
        int[] tmp = new int[w * h];
        bmp.getPixels(src, 0, w, 0, 0, w, h);
        int span = radius * 2 + 1;
        for (int pass = 0; pass < 3; pass++) {
            for (int y = 0; y < h; y++) {
                int row = y * w;
                int sr = 0;
                int sg = 0;
                int sb = 0;
                for (int i = -radius; i <= radius; i++) {
                    int px = src[row + Math.max(0, Math.min(w - 1, i))];
                    sr += (px >> 16) & 0xff;
                    sg += (px >> 8) & 0xff;
                    sb += px & 0xff;
                }
                for (int x = 0; x < w; x++) {
                    tmp[row + x] = 0xff000000 | ((sr / span) << 16) | ((sg / span) << 8) | (sb / span);
                    int outPx = src[row + Math.max(0, x - radius)];
                    int inPx = src[row + Math.min(w - 1, x + radius + 1)];
                    sr += ((inPx >> 16) & 0xff) - ((outPx >> 16) & 0xff);
                    sg += ((inPx >> 8) & 0xff) - ((outPx >> 8) & 0xff);
                    sb += (inPx & 0xff) - (outPx & 0xff);
                }
            }
            for (int x = 0; x < w; x++) {
                int sr = 0;
                int sg = 0;
                int sb = 0;
                for (int i = -radius; i <= radius; i++) {
                    int px = tmp[Math.max(0, Math.min(h - 1, i)) * w + x];
                    sr += (px >> 16) & 0xff;
                    sg += (px >> 8) & 0xff;
                    sb += px & 0xff;
                }
                for (int y = 0; y < h; y++) {
                    src[y * w + x] = 0xff000000 | ((sr / span) << 16) | ((sg / span) << 8) | (sb / span);
                    int outPx = tmp[Math.max(0, y - radius) * w + x];
                    int inPx = tmp[Math.min(h - 1, y + radius + 1) * w + x];
                    sr += ((inPx >> 16) & 0xff) - ((outPx >> 16) & 0xff);
                    sg += ((inPx >> 8) & 0xff) - ((outPx >> 8) & 0xff);
                    sb += (inPx & 0xff) - (outPx & 0xff);
                }
            }
        }
        bmp.setPixels(src, 0, w, 0, 0, w, h);
    }

    static float[] webViewBackdropGeometry(View webView) {
        if (webView == null) {
            return new float[]{0f, 0f, 0f, 0f};
        }
        View root = webView.getRootView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) {
            return new float[]{0f, 0f, 0f, 0f};
        }
        float d = webView.getResources().getDisplayMetrics().density;
        if (d <= 0f) {
            d = 1f;
        }
        int[] rLoc = new int[2];
        int[] wLoc = new int[2];
        root.getLocationInWindow(rLoc);
        webView.getLocationInWindow(wLoc);
        return new float[]{
                (rLoc[0] - wLoc[0]) / d,
                (rLoc[1] - wLoc[1]) / d,
                root.getWidth() / d,
                root.getHeight() / d
        };
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, false);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, defaultWallpaper, null, 0f);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper, Drawable original, float glassDp) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, defaultWallpaper, original, glassDp,
                glassDp > 0f ? cardLayer : pageLayer);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper, Drawable original, float glassDp,
            PageLayer layer) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, defaultWallpaper, original, glassDp,
                layer, publish && glassDp == 0f);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper, Drawable original, float glassDp,
            PageLayer layer, boolean applyShadeTransparency) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, defaultWallpaper, original, glassDp,
                layer, applyShadeTransparency, null);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper, Drawable original, float glassDp,
            PageLayer layer, boolean applyShadeTransparency, View panel) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, defaultWallpaper, original, glassDp,
                layer, applyShadeTransparency, panel, false);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper, Drawable original, float glassDp,
            PageLayer layer, boolean applyShadeTransparency, View panel, boolean trackHorizontalTranslation) {
        return draw(canvas, bounds, view, includeScroll, dim, alpha, defaultWallpaper, original, glassDp,
                layer, applyShadeTransparency, panel, trackHorizontalTranslation, false);
    }

    private boolean draw(Canvas canvas, Rect bounds, View view, boolean includeScroll,
            boolean dim, int alpha, boolean defaultWallpaper, Drawable original, float glassDp,
            PageLayer layer, boolean applyShadeTransparency, View panel, boolean trackHorizontalTranslation,
            boolean preferBitmapBlur) {
        if (bounds.isEmpty() || alpha <= 0 || !enabled && !defaultWallpaper) {
            return false;
        }
        Rect destination = bounds;
        // Nested backgrounds show their slice of the same window-wide wallpaper.
        if (view != null) {
            View root = panel != null ? panel : view.getRootView();
            if (root.getWidth() > 0 && root.getHeight() > 0) {
                root.getLocationInWindow(rootLocation);
                view.getLocationInWindow(viewLocation);
                int translateX = 0;
                float scaleX = 1f;
                float scaleY = 1f;
                for (View node = view; node != null && node != root; ) {
                    if (panel == null) {
                        if (!trackHorizontalTranslation) {
                            translateX += Math.round(node.getTranslationX());
                        }
                    } else {
                        scaleX *= node.getScaleX();
                        scaleY *= node.getScaleY();
                    }
                    node = node.getParent() instanceof View parent ? parent : null;
                }
                int scrollX = includeScroll ? view.getScrollX() : 0;
                int scrollY = includeScroll ? view.getScrollY() : 0;
                if (panel != null && Math.abs(scaleX) > .01f && Math.abs(scaleY) > .01f
                        && (Math.abs(scaleX - 1f) > .001f || Math.abs(scaleY - 1f) > .001f)) {
                    int left = Math.round((rootLocation[0] - viewLocation[0]) / scaleX) + scrollX;
                    int top = Math.round((rootLocation[1] - viewLocation[1]) / scaleY) + scrollY;
                    int width = Math.round(root.getWidth() / scaleX);
                    int height = Math.round(root.getHeight() / scaleY);
                    viewport.set(left, top, left + width, top + height);
                } else {
                    int left = rootLocation[0] - (viewLocation[0] - translateX) + scrollX;
                    int top = rootLocation[1] - viewLocation[1] + scrollY;
                    viewport.set(left, top, left + root.getWidth(), top + root.getHeight());
                }
                destination = viewport;
            }
        }
        boolean panelOnly = defaultWallpaper && glassDp == 0f;
        boolean color = !panelOnly && backgroundMode == SurfaceOptions.COLOR;
        int variant = selected >= 0 ? selected : defaultWallpaper ? DEFAULT : -1;
        if (!color && !prepareBitmap(variant)) {
            return false;
        }
        SurfaceOptions.BackgroundParams params = panelOnly ? SurfaceOptions.BackgroundParams.STANDARD : params();
        float density = context.getResources().getDisplayMetrics().density;
        int effectiveTransparency = applyShadeTransparency ? params.transparency() : 0;
        int opacity = (100 - effectiveTransparency) * alpha / 100;
        int saved = canvas.save();
        try {
            canvas.clipRect(bounds);
            if (opacity > 0) {
                float radius = glassDp < 0f ? 0f
                        : density * Math.max(glassDp, MAX_LAYER_BLUR_DP * params.layerBlur() / 100f);
                int filterDim = WallpaperDim.filterDim(color, contrastBrightness, dim);
                if (color || !preferBitmapBlur) {
                    drawPageLayer(canvas, color ? bounds : destination, color, color ? pageColor(dim) : 0,
                            opacity, radius, filterDim, params, layer);
                } else if (radius > 0f) {
                    drawLensBlurredBitmap(canvas, destination, bounds, opacity, radius, filterDim, params, panel);
                } else {
                    drawLensSharpBitmap(canvas, destination, bounds, opacity, filterDim, params);
                }
            }
        } finally {
            canvas.restoreToCount(saved);
        }
        return true;
    }

    private void drawPageLayer(Canvas canvas, Rect destination, boolean color, int solid, int opacity,
            float radius, int dim, SurfaceOptions.BackgroundParams params, PageLayer cached) {
        paint.setColorFilter(colorFilter(params, dim));
        if (radius <= 0f || !canvas.isHardwareAccelerated() || color) {
            drawLayer(canvas, destination, color, solid, opacity);
            return;
        }
        int width = destination.width();
        int height = destination.height();
        PageLayerKey key = new PageLayerKey(bitmap, solid, width, height, radius,
                opacity, dim, params, renderOptions.fills(scopeIndex), phoneArt);
        if (!key.equals(cached.key) || cached.node == null || !cached.node.hasDisplayList()) {
            RenderNode layer = new RenderNode("Page backdrop");
            layer.setPosition(0, 0, width, height);
            layer.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
            Canvas recording = layer.beginRecording(width, height);
            try {
                drawLayer(recording, new Rect(0, 0, width, height), color, solid, opacity);
            } finally {
                layer.endRecording();
            }
            cached.node = layer;
            cached.key = key;
        }
        int save = canvas.save();
        canvas.translate(destination.left, destination.top);
        canvas.drawRenderNode(cached.node);
        canvas.restoreToCount(save);
    }

    SurfacePalette surfacePalette(boolean nightDim) {
        return SurfacePalette.resolve(surfaceColor(), nightDim, publish || protectWhiteText,
                MaterialParams.current());
    }

    private int pageColor(boolean dim) {
        int color = surfaceColor();
        boolean dark = publish || protectWhiteText || dim;
        return resolvePageColor(color, dark, dim);
    }

    static int resolvePageColor(int baseColor, boolean dark) {
        return resolvePageColor(baseColor, dark, dark);
    }

    static int resolvePageColor(int baseColor, boolean dark, boolean nightDim) {
        return SurfacePalette.resolvePageColor(baseColor, dark, nightDim);
    }

    private static float relativeLuminance(int rgb) {
        return 0.2126f * linearizeChannel(Color.red(rgb))
                + 0.7152f * linearizeChannel(Color.green(rgb))
                + 0.0722f * linearizeChannel(Color.blue(rgb));
    }

    private static float linearizeChannel(int channel) {
        float c = channel / 255f;
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4);
    }

    private void drawLayer(Canvas canvas, Rect destination, boolean color, int solid, int opacity) {
        paint.setColor(color ? solid : Color.WHITE);
        paint.setAlpha(opacity);
        if (color) {
            canvas.drawRect(destination, paint);
            return;
        }
        boolean horizontal = destination.width() > destination.height();
        if (horizontal) {
            if (displayedVariant == CUSTOM_WALLPAPER_VARIANT) {
                drawCentered(canvas, bitmap, destination);
            } else {
                boolean immersive = renderOptions.fills(scopeIndex);
                Bitmap fitted = immersive ? null : fittedWallpaper();
                if (fitted == null) {
                    landscape.draw(canvas, bitmap, destination, paint, immersive,
                            EYE_X[displayedVariant], EYE_Y[displayedVariant]);
                } else {
                    drawCentered(canvas, fitted, destination);
                }
            }
        } else {
            drawCentered(canvas, bitmap, destination);
        }
    }

    static ColorMatrix buildColorMatrix(int brightness, int contrast, int saturation, int dim) {
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(saturation / 100f);
        float contrastScale = contrast / 100f;
        float brightnessScale = brightness / 100f * dim / 255f;
        float factor = contrastScale * brightnessScale;
        float offset = (1f - contrastScale) * 127.5f * brightnessScale;
        matrix.postConcat(new ColorMatrix(new float[] {factor, 0, 0, 0, offset,
                0, factor, 0, 0, offset, 0, 0, factor, 0, offset, 0, 0, 0, 1, 0}));
        return matrix;
    }

    private ColorMatrixColorFilter colorFilter(SurfaceOptions.BackgroundParams params, int dim) {
        if (!params.equals(lastFilterParams) || dim != lastFilterDim) {
            pageFilter = new ColorMatrixColorFilter(
                    buildColorMatrix(params.brightness(), params.contrast(), params.saturation(), dim));
            lastFilterParams = params;
            lastFilterDim = dim;
        }
        return pageFilter;
    }

    static float lensBlurScale(float radiusPx) {
        return radiusPx < 8f ? 0.5f : 0.25f;
    }

    static int lensBoxBlurRadius(float radiusPx, float scale) {
        return Math.max(1, Math.round(radiusPx * scale - 0.5f));
    }

    static int[] lensBlurDimensions(int destW, int destH, float radiusPx) {
        int maxSide = Math.max(destW, destH);
        float maxLong = radiusPx < 8f ? 960f : 792f;
        float scale = lensBlurScale(radiusPx);
        float effectiveScale = maxSide > 0 ? Math.min(scale, maxLong / maxSide) : scale;
        return new int[]{
                Math.max(32, Math.round(destW * effectiveScale)),
                Math.max(32, Math.round(destH * effectiveScale))
        };
    }

    static void computeShaderTransform(int srcLeft, int srcTop, int srcW, int srcH,
            int destLeft, int destTop, int destW, int destH, float[] outScaleTranslate) {
        float sx = (float) destW / srcW;
        float sy = (float) destH / srcH;
        outScaleTranslate[0] = sx;
        outScaleTranslate[1] = sy;
        outScaleTranslate[2] = destLeft - srcLeft * sx;
        outScaleTranslate[3] = destTop - srcTop * sy;
    }

    private void drawLensShaderRect(Canvas canvas, Rect bounds, BitmapShader shader,
            int srcLeft, int srcTop, int srcW, int srcH, Rect destination,
            int opacity, int dim, SurfaceOptions.BackgroundParams params) {
        computeShaderTransform(srcLeft, srcTop, srcW, srcH,
                destination.left, destination.top, destination.width(), destination.height(),
                lensShaderTransform);
        lensShaderMatrix.setScale(lensShaderTransform[0], lensShaderTransform[1]);
        lensShaderMatrix.postTranslate(lensShaderTransform[2], lensShaderTransform[3]);
        shader.setLocalMatrix(lensShaderMatrix);
        lensShaderPaint.setShader(shader);
        lensShaderPaint.setColorFilter(colorFilter(params, dim));
        lensShaderPaint.setAlpha(opacity);
        try {
            canvas.drawRect(bounds, lensShaderPaint);
        } finally {
            lensShaderPaint.setShader(null);
        }
    }

    private void drawLensSharpBitmap(Canvas canvas, Rect destination, Rect bounds, int opacity,
            int dim, SurfaceOptions.BackgroundParams params) {
        int destW = destination.width();
        int destH = destination.height();
        if (destW <= 0 || destH <= 0 || bounds.isEmpty() || bitmap == null || bitmap.isRecycled()) {
            return;
        }
        Bitmap image = bitmap;
        boolean horizontal = destW > destH;
        if (horizontal && displayedVariant != CUSTOM_WALLPAPER_VARIANT) {
            boolean immersive = renderOptions.fills(scopeIndex);
            Bitmap fitted = immersive ? null : fittedWallpaper();
            if (fitted == null) {
                paint.setColorFilter(colorFilter(params, dim));
                drawLayer(canvas, destination, false, 0, opacity);
                return;
            }
            image = fitted;
        }
        if (image.isRecycled()) {
            return;
        }
        if (lensSharpBitmap != image || lensSharpShader == null) {
            lensSharpBitmap = image;
            lensSharpShader = new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        }
        int width = image.getWidth();
        int height = image.getHeight();
        float scale = Math.max((float) destW / width, (float) destH / height);
        int insetX = Math.max(0, (width - Math.round(destW / scale)) / 2);
        int insetY = Math.max(0, (height - Math.round(destH / scale)) / 2);
        int srcW = Math.max(1, width - insetX * 2);
        int srcH = Math.max(1, height - insetY * 2);
        drawLensShaderRect(canvas, bounds, lensSharpShader, insetX, insetY, srcW, srcH,
                destination, opacity, dim, params);
    }

    private void drawLensBlurredBitmap(Canvas canvas, Rect destination, Rect bounds, int opacity,
            float radius, int dim, SurfaceOptions.BackgroundParams params, View panel) {
        int w = destination.width();
        int h = destination.height();
        if (w <= 0 || h <= 0 || bounds.isEmpty() || bitmap == null || bitmap.isRecycled()) {
            return;
        }
        // Animate the sampling matrix, not the source texture. The panel's measured size
        // stays fixed even when the tile's inverse scale changes the local viewport.
        int sourceW = panel != null && panel.getWidth() > 0 ? panel.getWidth() : w;
        int sourceH = panel != null && panel.getHeight() > 0 ? panel.getHeight() : h;
        boolean fill = renderOptions.fills(scopeIndex);
        int generation = bitmap.getGenerationId();
        if (lensBlur != null && (lensBlur.source != bitmap || lensBlur.generation != generation
                || lensBlur.fill != fill)) {
            lensBlur = null;
            alternateLensBlur = null;
        }
        if (lensBlur == null || !lensBlur.matches(sourceW, sourceH, radius)) {
            LensBlur next = alternateLensBlur;
            if (next == null || !next.matches(sourceW, sourceH, radius)) {
                try {
                    int[] dims = lensBlurDimensions(sourceW, sourceH, radius);
                    int boxRadius = lensBoxBlurRadius(radius, (float) dims[0] / sourceW);
                    Bitmap snap = Bitmap.createBitmap(dims[0], dims[1], Bitmap.Config.ARGB_8888);
                    paint.setColorFilter(null);
                    drawLayer(new Canvas(snap), new Rect(0, 0, dims[0], dims[1]), false, 0, 255);
                    boxBlurBitmap(snap, boxRadius);
                    next = new LensBlur(bitmap, generation, sourceW, sourceH, radius, fill, snap,
                            new BitmapShader(snap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                } catch (OutOfMemoryError | RuntimeException unavailable) {
                    drawLensSharpBitmap(canvas, destination, bounds, opacity, dim, params);
                    return;
                }
            }
            // Keep only the two most recent sizes. Recorded display lists may still own evicted textures.
            alternateLensBlur = lensBlur;
            lensBlur = next;
        }
        drawLensShaderRect(canvas, bounds, lensBlur.shader, 0, 0, lensBlur.snap.getWidth(),
                lensBlur.snap.getHeight(), destination, opacity, dim, params);
    }

    private record LensBlur(Bitmap source, int generation, int width, int height, float radius,
            boolean fill, Bitmap snap, BitmapShader shader) {
        boolean matches(int w, int h, float blur) {
            return width == w && height == h && radius == blur && !snap.isRecycled();
        }
    }

    private record PageLayerKey(Bitmap bitmap, int color, int width, int height, float radius, int opacity,
            int dim, SurfaceOptions.BackgroundParams params, boolean fill, boolean phoneArt) {}

    private static final class PageLayer {
        private PageLayerKey key;
        private RenderNode node;
    }

    private void drawCentered(Canvas canvas, Bitmap image, Rect destination) {
        int width = image.getWidth();
        int height = image.getHeight();
        float scale = Math.max((float) destination.width() / width, (float) destination.height() / height);
        int insetX = Math.max(0, (width - Math.round(destination.width() / scale)) / 2);
        int insetY = Math.max(0, (height - Math.round(destination.height() / scale)) / 2);
        source.set(insetX, insetY, width - insetX, height - insetY);
        canvas.drawBitmap(image, source, destination, paint);
    }

    private Bitmap fittedWallpaper() {
        boolean showPhone = phoneArt;
        boolean followChibi = backgroundMode != SurfaceOptions.PRESET && chibiWallpaperFollow;
        int pVar = portraitVariant;
        if (fittedVariant == displayedVariant && fittedDecoded == decoded && fittedPhoneArt == showPhone
                && fittedChibiFollow == followChibi && fittedPortraitVariant == pVar) {
            return fittedWallpaper;
        }
        fittedWallpaper = null;
        fittedVariant = displayedVariant;
        fittedDecoded = decoded;
        fittedPhoneArt = showPhone;
        fittedChibiFollow = followChibi;
        fittedPortraitVariant = pVar;
        if (fittedVariant == DEFAULT) {
            return null;
        }
        if (decoded == PRESET_CHIBI_AURORA || decoded == PRESET_CHIBI_VIOLET) {
            fittedWallpaper = ChibiWallpaperFollow.build(
                    context, decoded == PRESET_CHIBI_AURORA ? 1 : 2, true, showPhone);
            if (fittedWallpaper != null) {
                return fittedWallpaper;
            }
        }
        if (fittedVariant == CHIBI && followChibi && (pVar == 1 || pVar == 2)) {
            fittedWallpaper = ChibiWallpaperFollow.build(context, pVar, true, showPhone);
            if (fittedWallpaper != null) {
                return fittedWallpaper;
            }
        }
        String[] landscapeAssets = showPhone ? LANDSCAPE_IMAGES : LANDSCAPE_NO_PHONE;
        try (InputStream input = openFittedWallpaper(landscapeAssets[fittedVariant])) {
            fittedWallpaper = BitmapFactory.decodeStream(input);
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException | OutOfMemoryError unavailable) {
            // A missing landscape asset leaves the original wallpaper available.
        }
        return fittedWallpaper;
    }

    private InputStream openFittedWallpaper(String name) throws PackageManager.NameNotFoundException, IOException {
        return ModuleAssets.open(context, name);
    }

    synchronized boolean settingsWallpaperReady() {
        return settingsScope && enabled && (backgroundMode == SurfaceOptions.COLOR || prepareBitmap(selected));
    }

    synchronized boolean isSettingsTheme() {
        refreshThemeConfig();
        return settingsScope && matchingScopeTheme;
    }

    private boolean prepareBitmap(int variant) {
        if (variant < 0) {
            return false;
        }
        if (variant == CUSTOM_WALLPAPER_VARIANT) {
            String customId = pageCustomWallpaperId;
            if (customId == null || customId.isEmpty()) {
                bitmap = null;
                decoded = -1;
                return false;
            }
            if (decoded == variant && customId.equals(decodedCustomWallpaperId) && bitmap != null) {
                customLoadRetryCount = 0;
                return true;
            }
            long now = SystemClock.uptimeMillis();
            if (decoded == variant && customId.equals(decodedCustomWallpaperId) && bitmap == null
                    && now < nextArchiveCheck) {
                return false;
            }
            nextArchiveCheck = now + 350;
            Bitmap loaded = CustomWallpaperStore.decodeBitmap(context, customId);
            if (loaded != null) {
                bitmap = loaded;
                displayedVariant = CUSTOM_WALLPAPER_VARIANT;
                contrastBrightness = protectWhiteText ? WallpaperDim.brightnessForWhiteText(loaded) : 255;
                decoded = variant;
                decodedCustomWallpaperId = customId;
                customLoadRetryCount = 0;
                return true;
            }
            if (customId.equals(decodedCustomWallpaperId) && bitmap != null && !bitmap.isRecycled()) {
                return true;
            }
            bitmap = null;
            decoded = variant;
            decodedCustomWallpaperId = customId;
            if (!customRetryPending && customLoadRetryCount < 4) {
                customLoadRetryCount++;
                customRetryPending = true;
                mainHandler.postDelayed(customRetryTask, 400L);
            }
            return false;
        }
        boolean showPhone = phoneArt;
        if (variant == PRESET_CHIBI_AURORA || variant == PRESET_CHIBI_VIOLET) {
            int preset = variant == PRESET_CHIBI_AURORA ? 4 : 5;
            if (decoded == variant && decodedPhoneArt == showPhone && decodedPresetWallpaper == preset && bitmap != null) {
                return true;
            }
            long now = SystemClock.uptimeMillis();
            if (decoded == variant && decodedPhoneArt == showPhone && decodedPresetWallpaper == preset
                    && bitmap == null && now < nextArchiveCheck) {
                return false;
            }
            nextArchiveCheck = now + 1000;
            bitmap = CustomWallpaperStore.decodePreset(context, preset, false, showPhone);
            displayedVariant = CHIBI;
            contrastBrightness = bitmap != null && protectWhiteText ? WallpaperDim.brightnessForWhiteText(bitmap) : 255;
            decoded = variant;
            decodedPhoneArt = showPhone;
            decodedPresetWallpaper = preset;
            return bitmap != null;
        }
        boolean followChibi = backgroundMode != SurfaceOptions.PRESET && chibiWallpaperFollow;
        int pVar = portraitVariant;
        long now = SystemClock.uptimeMillis();
        if (decoded == variant && decodedPhoneArt == showPhone && decodedChibiFollow == followChibi
                && decodedPortraitVariant == pVar && now < nextArchiveCheck) {
            return bitmap != null;
        }
        nextArchiveCheck = now + 1000;
        refreshThemeConfig();
        boolean explicitPreset = backgroundMode == SurfaceOptions.PRESET && variant >= 0 && variant < 4;
        if (!explicitPreset && (variant == DEFAULT ? !matchingScopeTheme : !matchingTheme || settingsScope && !matchingScopeTheme)) {
            bitmap = null;
            decoded = variant;
            decodedPhoneArt = showPhone;
            decodedChibiFollow = followChibi;
            decodedPortraitVariant = pVar;
            modified = -1;
            return false;
        }
        File appArchive = new File("/data/theme", themePackage());
        File archive = variant == DEFAULT ? appArchive : archive();
        long time = archive.lastModified();
        long length = archive.length();
        if (decoded != variant || decodedPhoneArt != showPhone || decodedChibiFollow != followChibi
                || decodedPortraitVariant != pVar || modified != time || size != length || bitmap == null) {
            String defaultImage = ThemeBackgrounds.DAY + "coui_window_background_selector.9.png";
            boolean alternate = variant != DEFAULT && (matchingTheme || explicitPreset);
            if (alternate && variant == CHIBI && followChibi && (pVar == 1 || pVar == 2)) {
                bitmap = ChibiWallpaperFollow.build(context, pVar, false, showPhone);
                if (bitmap == null) bitmap = CustomWallpaperStore.decodePreset(context, CHIBI, false, showPhone);
            } else if (explicitPreset) {
                bitmap = CustomWallpaperStore.decodePreset(context, variant, false, showPhone);
            } else {
                bitmap = !alternate ? read(appArchive, defaultImage)
                        : showPhone ? read(archive, IMAGES[variant]) : readNoPhonePortrait(variant, archive);
            }
            if (bitmap == null && settingsScope && alternate) {
                alternate = false;
                bitmap = read(appArchive, defaultImage);
            }
            displayedVariant = alternate ? variant : DEFAULT;
            contrastBrightness = bitmap != null && protectWhiteText && alternate
                    ? WallpaperDim.brightnessForWhiteText(bitmap) : 255;
            decoded = variant;
            decodedPhoneArt = showPhone;
            decodedChibiFollow = followChibi;
            decodedPortraitVariant = pVar;
            modified = time;
            size = length;
        }
        return bitmap != null;
    }

    private boolean noPhoneLoadLogged;

    private Bitmap readNoPhonePortrait(int variant, File archive) {
        if (variant >= 0 && variant < PORTRAIT_NO_PHONE.length) {
            try (InputStream input = openFittedWallpaper(PORTRAIT_NO_PHONE[variant])) {
                Bitmap decodedBitmap = BitmapFactory.decodeStream(input);
                if (decodedBitmap != null) {
                    return decodedBitmap;
                }
                if (!noPhoneLoadLogged) {
                    noPhoneLoadLogged = true;
                    Log.w("NotificationGlass", "decoded null for " + PORTRAIT_NO_PHONE[variant]
                            + " in " + context.getPackageName());
                }
            } catch (PackageManager.NameNotFoundException | IOException | RuntimeException | OutOfMemoryError error) {
                if (!noPhoneLoadLogged) {
                    noPhoneLoadLogged = true;
                    Log.w("NotificationGlass", "failed loading " + PORTRAIT_NO_PHONE[variant]
                            + " in " + context.getPackageName(), error);
                }
            }
        }
        return read(archive, IMAGES[variant]);
    }

    private synchronized boolean matchesTheme() {
        refreshThemeConfig();
        return matchingTheme;
    }

    private void refreshThemeConfig() {
        long time = CONFIG.lastModified();
        long length = CONFIG.length();
        if (time != configModified || length != configLength) {
            configModified = time;
            configLength = length;
            try {
                String config = new String(Files.readAllBytes(CONFIG.toPath()), StandardCharsets.UTF_8);
                JSONObject data = new JSONObject(config);
                matchingTheme = containsTheme(data.optJSONArray("lock"), null);
                matchingScopeTheme = containsTheme(data.optJSONArray("other"), themePackage());
            } catch (Exception unavailable) {
                matchingTheme = false;
                matchingScopeTheme = false;
            }
            decoded = -1;
            clockFrame = null;
        }
    }

    private static boolean containsTheme(JSONArray themes, String name) {
        for (int i = 0; themes != null && i < themes.length(); i++) {
            JSONObject item = themes.optJSONObject(i);
            if (item != null && ThemePreferences.CUSTOM_THEME_WHITELIST.contains(item.optString("fromPkg"))) {
                String entry = item.optString("name");
                if (name == null || entry.equals(name) || entry.startsWith(name + "_")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final long MIN_RELOAD_RETRY_MS = 1000L;

    private static Bitmap read(File file, String name) {
        try (ZipFile archive = new ZipFile(file)) {
            ZipEntry image = archive.getEntry(name);
            if (image == null) {
                return null;
            }
            try (InputStream input = archive.getInputStream(image)) {
                return BitmapFactory.decodeStream(input);
            }
        } catch (IOException | RuntimeException | OutOfMemoryError unavailable) {
            return null;
        }
    }

    private final class FollowingDrawable extends DrawableWrapper {
        private final boolean themed;
        private final BooleanSupplier dim;
        private final BooleanSupplier settingsActive;
        private int alpha = 255;

        private FollowingDrawable(Drawable original, boolean themed, BooleanSupplier dim,
                BooleanSupplier settingsActive) {
            super(original);
            this.themed = themed;
            this.dim = dim;
            this.settingsActive = settingsActive;
        }

        @Override
        public void draw(Canvas canvas) {
            if (!drawWithCallback(canvas) && getDrawable() != null) {
                super.draw(canvas);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            super.setAlpha(alpha);
            this.alpha = alpha;
        }

        private boolean drawWithCallback(Canvas canvas) {
            Drawable.Callback callback = getCallback();
            while (callback instanceof Drawable wrapper) {
                callback = wrapper.getCallback();
            }
            View view = callback instanceof View owner ? owner : null;
            boolean shouldDraw = enabled && (settingsActive == null || settingsActive.getAsBoolean());
            if (!shouldDraw) {
                return false;
            }
            synchronized (LockWallpaper.this) {
                return LockWallpaper.this.draw(canvas, getBounds(), view, false, dim.getAsBoolean(), alpha,
                        false, getDrawable(), 0f);
            }
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }
}
