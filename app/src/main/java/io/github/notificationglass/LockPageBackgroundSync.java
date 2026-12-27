package io.github.notificationglass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.LruCache;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class LockPageBackgroundSync {
    private static final String ENGINE = "com.oplus.uiengine.ctrl.EngineKeyguardCtrl";
    private static final String ENGINE_VIEW = "com.zplus.engine.lk_view.EngineView";
    private static final String SUPPORT_PICTORIAL_BUTTON = "com.zplus.engine.lk_command.q";
    private static final String HORIZONTAL_SWIPE_REFRESH_VIEW = "com.zplus.engine.lk_view.HorizontalSwipeRefreshView";
    private static final String STYLE_CLOCK_CLASS = "com.oplus.systemui.keyguard.view.CustomOplusKeyguardStyleClock";
    private static final String CLOCK_SIZE_WRAPPER_CLASS =
            "com.oplus.systemui.keyguard.clockstyle.KeyguardClockSizeChangeWrapper";
    private static final String PERSONALITY_DATA_STATE_KEY = "keyguard_style_personality_data_state";
    private static final long APPLY_GUARD_WINDOW_MS = 8000L;
    private static final String UIENGINE_VAR = "variUIEngineProguard.g7.f";
    private static final String UIENGINE_VAR_STORE = "variUIEngineProguard.g7.j";
    private static final String UIENGINE_FRAME_ROOT = "variUIEngineProguard.c7.w1";
    private static final String EXTERNAL_COMMANDS_CLASS = "com.zplus.engine.lk_command.a";
    private static final String COMMAND_TRIGGER_CLASS = "com.zplus.engine.lk_command.b";
    private static final String COMMAND_CLASS = "com.zplus.engine.lk_command.e";
    private static final String COMMAND_RUNNABLE_CLASS = "com.zplus.engine.lk_command.e$b";
    private static final String VAR_ELEMENT_CLASS = "variUIEngineProguard.c7.o2";
    private static final String BASE_ANIMATION_CLASS = "com.zplus.engine.lk_animation.b";
    private static final String VAR_ANIMATION_CLASS = "com.zplus.engine.lk_animation.j";
    private static final String VAR_KEYFRAME_CLASS = "com.zplus.engine.lk_animation.j$a";
    private static final String ENGINE_WAKEFULNESS_OBSERVER =
            "com.oplus.systemui.keyguard.wallpaper.uiengine.KeyguardEngineContainerController$mWakefulnessObserver$1";
    private static final String ENGINE_SCREEN_OBSERVER =
            "com.oplus.systemui.keyguard.wallpaper.uiengine.KeyguardEngineContainerController$mScreenObserver$1";
    private static final String DYNAMIC_VAR_NAME = "_dt";
    private static final String WALLPAPER_VAR_NAME = "_bz";
    private static final String SCREEN_ID_VAR_NAME = "mScreenId";
    private static final String SCREEN_ID_DIR_VAR_NAME = "mScreenId_S";
    private static final String BUTTON_VISIBLE_VAR_NAME = "bv";
    private static final String NOTICE_DOWN_VAR_NAME = "noticeDown";
    private static final String CHARGE_STATE_VAR_NAME = "mChargeState";
    private static final String COUNT_DATE_SET_VAR_NAME = "CountDateSet";
    private static final String SCALE_VAR_NAME = "_s";
    private static final Set<String> TRACKED_VARS = Set.of(
            DYNAMIC_VAR_NAME, WALLPAPER_VAR_NAME, SCREEN_ID_VAR_NAME, SCREEN_ID_DIR_VAR_NAME,
            BUTTON_VISIBLE_VAR_NAME, NOTICE_DOWN_VAR_NAME, CHARGE_STATE_VAR_NAME,
            COUNT_DATE_SET_VAR_NAME, SCALE_VAR_NAME);
    private static final float TAP_SLOP_PX = 24f;
    private static final long TAP_MAX_DURATION_MS = 350L;
    private static final float CYCLIC_SWIPE_MIN_DX_PX = 120f;
    private static final long PAGE_SWITCH_DURATION_MS = 260L;
    private static final long WALLPAPER_CROSSFADE_DURATION_MS = 280L;
    private static final Interpolator PAGE_SWITCH_INTERPOLATOR =
            new PathInterpolator(0.25f, 0.1f, 0.25f, 1.0f);
    private static final long WATCHDOG_TIMEOUT_MS = 5000L;
    private static final long WATCHDOG_POLL_MS = 500L;
    private static final String SECONDARY_BACKGROUND = "bz_w.jpg";
    private static final String MUSIC_DISC_ASSET = "Dv5pcpCs.png";
    private static final String CARD_MUSIC_DISC_ASSET = "SKKG25V7.png";
    private static final Set<String> MAIN_BG_LAYER_NAMES = Set.of(
            "mB7ef5d18.png", "m55421171.png", "mCd39a883.png",
            "m1351cdcm.png", "mEc239ebm.png", "m8f500069.png",
            "m2644f29m.png", "mA690f6bd.png", "m7ad43273.png"
    );
    private static final Set<String> WIDGET_STYLE_PURE_ASSETS = Set.of(
            "Q85HIbgM.png",
            "6qDMO91J.png",
            "PrKLnxwk.png",
            "2g4pcrGu.png",
            "spNCPPmj.png",
            "87DxTXaj.png",
            "zknOESkV.png",
            "EDQGKsZT.png",
            "OYv3aezR.png",
            "suJcDFGa.png"
    );
    private static final Set<String> WIDGET_STYLE_COMPOSITE_ASSETS = Set.of(
            "4IBuE2wJ.png",
            "JTV4DlXB.png",
            "2eGoGyHC.png",
            "jvnJaT8c.png",
            "noNLEpjG.png",
            "OcyDMoeQ.png"
    );
    private static final Set<String> WIDGET_STYLE_NEUTRAL_RING_ASSETS = Set.of(
            "XRNAYXtR.png"
    );
    private static final Set<String> WIDGET_STYLE_SNOWFLAKE_ASSETS = Set.of(
            "UMj9otW2.png",
            "cfKFEuvK.png",
            "eiLvXB9j.png",
            "Epv5BtKL.png",
            "DHrXKhrN.png",
            "FpUQD73e.png",
            "GfmBdChM.png",
            "2p50ggfA.png",
            "rVvKnv5v.png",
            "f0JMz6ct.png",
            "nmOM2xuu.png",
            "j5g9gZCa.png"
    );
    private static final String WIDGET_STYLE_PROGRESS_DIR = "ZOE5VdXB/";
    private static final Map<String, String> CARD_NO_PHONE_ASSETS = Map.of(
            "uCscZEoM.png", "lock-card/no-phone/uCscZEoM.png",
            "m9qRqrqv.png", "lock-card/no-phone/m9qRqrqv.png",
            "cnBthd0W.png", "lock-card/no-phone/cnBthd0W.png",
            "SKKG25V7.png", "lock-card/no-phone/SKKG25V7.png"
    );
    static final String[] SYNC_ASSETS = {
        "wallpaper/lock-page-bg/bz_w_0.jpg",
        "wallpaper/lock-page-bg/bz_w_1.jpg",
        "wallpaper/lock-page-bg/bz_w_2.jpg"
    };

    private final BooleanSupplier enabled;
    private final IntSupplier portraitVariant;
    private final BooleanSupplier effectEnabled;
    private final BooleanSupplier phoneArtEnabled;
    private final IntSupplier wallpaperEffect;
    private final IntSupplier lockVariant;
    private final IntSupplier blankTapPagesMask;
    private final BooleanSupplier highRefreshRateEnabled;
    private final BooleanSupplier cyclicSwipeEnabled;
    private final BooleanSupplier customPageEnabled;
    private final BooleanSupplier customPageBgSyncEnabled;
    private WeakReference<Object> frameRootRef = new WeakReference<>(null);
    private Field frameIntervalField;
    private Field frameRateField;
    private Field frameVarStoreField;
    private Method frameVarPutMethod;
    private volatile long lastRequestedFps = 60L;
    private final Supplier<int[]> pageOrder;
    private final BooleanSupplier lockScreenVisible;
    private final BooleanSupplier lockDozing;
    private final BooleanSupplier lockScreenOrDozing;
    private final BooleanSupplier panoramicAodActive;
    private final BooleanSupplier lockEntryAnimationEnabled;
    private final BooleanSupplier bouncerActive;
    private final Runnable onCustomPageStateChanged;
    private final Consumer<Bitmap> onPanoramicSnapshotChanged;
    private final ThreadLocal<Integer> externalResumeDepth = ThreadLocal.withInitial(() -> 0);
    private final ThreadLocal<Integer> externalPauseDepth = ThreadLocal.withInitial(() -> 0);
    private final Set<Object> externalResumeCommands = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private final Set<Object> externalPauseCommands = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private volatile boolean sleepingForEffects;
    private volatile Runnable onSleepStateChanged;
    private volatile BooleanSupplier themeChargingEnabled = () -> true;
    private volatile BooleanSupplier themeChargingVisible = () -> false;
    private volatile Runnable onChargingTapDismiss;
    private volatile Runnable onDisplayWallpaperChanged;
    private volatile Bitmap capturedCardWallpaper;
    private volatile Bitmap fallbackCardWallpaper;
    private volatile boolean fallbackCardWallpaperTried;
    private boolean trackingChargeTap;
    private boolean chargeTapMoved;
    private float chargeTapDownX;
    private float chargeTapDownY;
    private long chargeTapDownTime;
    private Bitmap panoramicSnapshot;
    private boolean panoramicSnapshotActive;
    private final Runnable clearPanoramicSnapshotRunnable = this::clearPanoramicSnapshotNow;
    private volatile WeakReference<Object> engineController = new WeakReference<>(null);
    private Method needShow;
    private Field loaded;
    private boolean clockOverridden;
    private boolean containerHidden;
    private volatile boolean engineLoaded;
    private long engineMissingSince;
    private final WallpaperEffectRenderer effectRenderer = new WallpaperEffectRenderer();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Class<?>, Boolean> hooks = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> views = new WeakHashMap<>();
    private final Map<String, WeakHashMap<Object, Boolean>> trackedVars = new HashMap<>();
    private final WeakHashMap<Object, String> trackedVarNames = new WeakHashMap<>();
    private volatile WeakReference<View> styleClockView = new WeakReference<>(null);
    private volatile WeakReference<View> engineContainerView = new WeakReference<>(null);
    private volatile WeakReference<Object> clockSizeWrapperRef = new WeakReference<>(null);
    private volatile Method invokeClockSizeChangeMethod;
    private volatile String lastThirdPartyUnlockPkg;
    private volatile long lastPersonalityUpdateMs;
    private volatile boolean restoringUnlockPkg;
    private volatile int pluginContainerId;
    private volatile WeakReference<Object> clockController = new WeakReference<>(null);
    private Method refreshClockVisibility;
    private volatile boolean customPageActive;
    private volatile boolean suppressNativePageFlip;
    private long unhealthySinceMs;
    private boolean watchdogScheduled;
    private volatile boolean watchdogTriggered;
    private final Runnable watchdogRunnable = () -> {
        watchdogScheduled = false;
        checkLockPageWatchdog();
    };
    private volatile Method varGetter;
    private volatile Method varSetter;
    private boolean trackingTap;
    private boolean tapMoved;
    private float tapDownX;
    private float tapDownY;
    private long tapDownTime;
    private int tapDownBz = -1;
    private int tapDownScreenId = -1;
    private boolean trackingSwipe;
    private boolean swipeMultiTouch;
    private float swipeDownX;
    private float swipeDownY;
    private volatile Context context;
    private final LockClockDepth depth = new LockClockDepth();
    private final java.util.concurrent.ExecutorService pageWorker =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "NG lock page"));
    private record Background(int variant, int width, int height) {}
    private static volatile java.util.concurrent.atomic.AtomicReferenceArray<Bitmap> syncedRaw;
    private volatile boolean needNoPhone;
    private final Map<String, Bitmap> cardNoPhoneRaw = new HashMap<>();
    private final Map<String, Bitmap> cardNoPhoneScaled = new HashMap<>();
    private final Map<String, String> cardNoPhoneRequested = new HashMap<>();
    private Background requested;
    private Background cached;
    private Bitmap cachedBitmap;
    private ValueAnimator pageFade;
    private float systemFraction;
    private float containerFadeAlpha = 1f;
    private int gestureGeneration;
    private Runnable pendingFlip;
    private float dragUiAlpha = 1f;
    private float dragSlidePx;
    private boolean dragOnCustomPage;
    private ValueAnimator dragFade;
    private final Runnable reconcilePage = this::enforceAllowedPage;
    private BooleanSupplier widgetStyleFollowEnabled = () -> false;
    private IntSupplier widgetIconStyle = () -> ThemePreferences.ICON_STYLE_DEFAULT;
    private IntSupplier widgetAccent = () -> -1;
    private IntSupplier widgetOrnament = () -> ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
    private BooleanSupplier chibiFollowEnabled = () -> false;
    private final LruCache<String, Bitmap> styledWidgetCache = new LruCache<>(64);
    private final LruCache<String, Bitmap> musicDiscCache = new LruCache<>(16);
    private final Set<String> musicDiscInFlight = Collections.synchronizedSet(new java.util.HashSet<>());
    private final Map<String, MusicDiscMask> musicDiscMasks = new HashMap<>();
    private volatile Bitmap lastMusicDiscBitmap;
    private final LruCache<String, Bitmap> cardMusicDiscCache = new LruCache<>(16);
    private final Set<String> cardMusicDiscInFlight = Collections.synchronizedSet(new java.util.HashSet<>());
    private volatile Bitmap lastCardMusicDiscBitmap;
    private record MusicDiscMask(int width, int height, int left, int top, int right, int bottom, byte[] alpha) {}
    private final WeakHashMap<View, Boolean> mainBgGroups = new WeakHashMap<>();
    private volatile boolean drawChildHookInstalled;
    private volatile WeakReference<View> engineViewRef = new WeakReference<>(null);
    private volatile WeakReference<Bitmap> lastCardWallpaperRef = new WeakReference<>(null);
    private int lastRenderedScreenId = -1;
    private ValueAnimator wallpaperCrossfade;
    private float wallpaperCrossfadeProgress = 1f;
    private int crossfadeToScreenId = -1;
    private Bitmap crossfadeOutgoingBitmap;
    private final Paint crossfadePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect crossfadeSrcRect = new Rect();
    private final RectF crossfadeDstRectF = new RectF();
    private final Matrix crossfadeMatrix = new Matrix();

    void setWidgetStyleFollow(
            BooleanSupplier followEnabled, IntSupplier iconStyle, IntSupplier accent, IntSupplier ornament) {
        this.widgetStyleFollowEnabled = followEnabled != null ? followEnabled : () -> false;
        this.widgetIconStyle = iconStyle != null ? iconStyle : () -> ThemePreferences.ICON_STYLE_DEFAULT;
        this.widgetAccent = accent != null ? accent : () -> -1;
        this.widgetOrnament = ornament != null ? ornament : () -> ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
    }

    void setChibiFollowEnabled(BooleanSupplier supplier) {
        this.chibiFollowEnabled = supplier != null ? supplier : () -> false;
    }

    void clearMusicDiscCache() {
        musicDiscCache.evictAll();
        lastMusicDiscBitmap = null;
        cardMusicDiscCache.evictAll();
        lastCardMusicDiscBitmap = null;
    }

    void clearStyledWidgetCache() {
        styledWidgetCache.evictAll();
        clearMusicDiscCache();
    }

    private void finishPendingFlip() {
        Runnable flip = pendingFlip;
        if (flip == null) return;
        main.removeCallbacks(flip);
        pendingFlip = null;
        flip.run();
    }

    LockPageBackgroundSync(BooleanSupplier enabled, IntSupplier portraitVariant,
            BooleanSupplier effectEnabled, BooleanSupplier phoneArtEnabled,
            IntSupplier wallpaperEffect, IntSupplier lockVariant,
            IntSupplier blankTapPagesMask, BooleanSupplier highRefreshRateEnabled,
            BooleanSupplier cyclicSwipeEnabled, BooleanSupplier customPageEnabled,
            BooleanSupplier customPageBgSyncEnabled, Supplier<int[]> pageOrder,
            BooleanSupplier lockScreenVisible, BooleanSupplier lockDozing,
            BooleanSupplier lockScreenOrDozing, BooleanSupplier panoramicAodActive,
            BooleanSupplier lockEntryAnimationEnabled, BooleanSupplier bouncerActive,
            Runnable onCustomPageStateChanged, Consumer<Bitmap> onPanoramicSnapshotChanged) {
        this.enabled = enabled;
        this.portraitVariant = portraitVariant;
        this.effectEnabled = effectEnabled;
        this.phoneArtEnabled = phoneArtEnabled;
        this.wallpaperEffect = wallpaperEffect;
        this.lockVariant = lockVariant;
        this.blankTapPagesMask = blankTapPagesMask;
        this.highRefreshRateEnabled = highRefreshRateEnabled;
        this.cyclicSwipeEnabled = cyclicSwipeEnabled;
        this.customPageEnabled = customPageEnabled;
        this.customPageBgSyncEnabled = customPageBgSyncEnabled;
        this.pageOrder = pageOrder;
        this.lockScreenVisible = lockScreenVisible;
        this.lockDozing = lockDozing;
        this.lockScreenOrDozing = lockScreenOrDozing;
        this.panoramicAodActive = panoramicAodActive;
        this.lockEntryAnimationEnabled = lockEntryAnimationEnabled;
        this.bouncerActive = bouncerActive;
        this.onCustomPageStateChanged = onCustomPageStateChanged;
        this.onPanoramicSnapshotChanged = onPanoramicSnapshotChanged;
    }

    void initialize(Context app) {
        this.context = app;
        if (app != null) {
            pluginContainerId = app.getResources()
                    .getIdentifier("keyguard_plugin_container", "id", "com.android.systemui");
            customPageActive = ThemePreferences.readLockCustomPageActive(app);
            IntentFilter screenFilter = new IntentFilter();
            screenFilter.addAction(Intent.ACTION_SCREEN_ON);
            screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
            sleepingForEffects = !isDeviceInteractive();
            try {
                app.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context receiverContext, Intent intent) {
                        String action = intent == null ? null : intent.getAction();
                        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                            setSleepingForEffects(true);
                            if (!panoramicSnapshotActive) {
                                capturePanoramicSnapshotIfNeeded("actionScreenOff");
                            }
                        } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                            setSleepingForEffects(false);
                            onScreenWakingUp();
                        }
                        syncCustomPageViews();
                    }
                }, screenFilter);
            } catch (RuntimeException ignored) {
                // Best-effort screen state sync for lockscreen watchdog.
            }
            installUnlockPkgGuard(app);
            updateAssetState(effectEnabled.getAsBoolean());
        }
        syncCustomPageViews();
    }

    synchronized void updateAssetState(boolean active) {
        Context app = context;
        if (!active) {
            needNoPhone = false;
            // In-flight workers can only publish into the retired array.
            syncedRaw = null;
            requested = cached = null;
            cachedBitmap = null;
            capturedCardWallpaper = fallbackCardWallpaper = null;
            fallbackCardWallpaperTried = false;
            lastCardWallpaperRef.clear();
            clearStyledWidgetCache();
            synchronized (musicDiscMasks) {
                musicDiscMasks.clear();
            }
            clearCardAssets();
            return;
        }
        if (app == null) return;
        boolean warmBackgrounds = syncedRaw == null;
        if (warmBackgrounds) {
            syncedRaw = new java.util.concurrent.atomic.AtomicReferenceArray<>(SYNC_ASSETS.length);
        }
        boolean hadNoPhone = needNoPhone;
        needNoPhone = !phoneArtEnabled.getAsBoolean();
        if (!needNoPhone && hadNoPhone) clearCardAssets();
        if (!warmBackgrounds && (!needNoPhone || hadNoPhone)) return;
        var batch = syncedRaw;
        pageWorker.execute(() -> {
            if (warmBackgrounds) {
                for (int i = 0; i < SYNC_ASSETS.length; i++) {
                    if (batch != syncedRaw) return;
                    if (prepareAsset(app, i) != null) main.post(this::refreshViews);
                }
            }
            for (Map.Entry<String, String> entry : CARD_NO_PHONE_ASSETS.entrySet()) {
                if (batch != syncedRaw || !needNoPhone) return;
                Bitmap loaded = loadModuleBitmap(app, entry.getValue());
                if (loaded != null) {
                    synchronized (this) {
                        if (batch != syncedRaw || !needNoPhone) return;
                        cardNoPhoneRaw.put(entry.getKey(), loaded);
                    }
                    main.post(this::refreshViews);
                }
            }
        });
    }

    private void clearCardAssets() {
        cardNoPhoneRaw.clear();
        cardNoPhoneScaled.clear();
        cardNoPhoneRequested.clear();
    }

    private static Bitmap loadModuleBitmap(Context app, String assetPath) {
        if (app == null || assetPath == null) return null;
        try (InputStream in = GlassModule.openModuleAsset(app, assetPath)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException error) {
            XposedBridge.log(error);
            return null;
        }
    }

    static Bitmap cachedAsset(int variant) {
        if (variant < 0 || variant >= SYNC_ASSETS.length) return null;
        var batch = syncedRaw;
        Bitmap image = batch == null ? null : batch.get(variant);
        return image == null || image.isRecycled() ? null : image;
    }

    // Only called by pageWorker and styleWorker. Readers never wait for a decode.
    static synchronized Bitmap prepareAsset(Context app, int variant) {
        var batch = syncedRaw;
        if (batch == null || variant < 0 || variant >= batch.length()) return null;
        Bitmap image = batch.get(variant);
        if (image == null || image.isRecycled()) {
            image = loadAsset(app, variant);
            if (image != null) batch.set(variant, image);
        }
        return batch == syncedRaw ? image : null;
    }

    private void installUnlockPkgGuard(Context app) {
        try {
            String initial = Settings.System.getString(
                    app.getContentResolver(), WallpapersApplyGuard.UNLOCK_CHANGE_PKG);
            if (initial != null && !initial.isEmpty()) {
                lastThirdPartyUnlockPkg = initial;
            }
            Uri unlockUri = Settings.System.getUriFor(WallpapersApplyGuard.UNLOCK_CHANGE_PKG);
            Uri personalityUri = Settings.System.getUriFor(PERSONALITY_DATA_STATE_KEY);
            ContentObserver observer = new ContentObserver(main) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    handleUnlockGuardChange(app, uri);
                }
            };
            if (unlockUri != null) {
                app.getContentResolver().registerContentObserver(unlockUri, false, observer);
            }
            if (personalityUri != null) {
                app.getContentResolver().registerContentObserver(personalityUri, false, observer);
            }
        } catch (RuntimeException error) {
            XposedBridge.log(error);
        }
    }

    private void handleUnlockGuardChange(Context app, Uri uri) {
        if (app == null) {
            return;
        }
        String lastSegment = uri == null ? null : uri.getLastPathSegment();
        if (PERSONALITY_DATA_STATE_KEY.equals(lastSegment)) {
            lastPersonalityUpdateMs = SystemClock.uptimeMillis();
            return;
        }
        if (restoringUnlockPkg) {
            return;
        }
        String current;
        try {
            current = Settings.System.getString(
                    app.getContentResolver(), WallpapersApplyGuard.UNLOCK_CHANGE_PKG);
        } catch (RuntimeException ignored) {
            return;
        }
        boolean lockGuardActive = effectEnabled.getAsBoolean()
                && ThemePreferences.readLockSystemApplyGuard(app);
        if (!lockGuardActive) {
            if (current != null && !current.isEmpty()) {
                lastThirdPartyUnlockPkg = current;
            }
            return;
        }
        String saved = lastThirdPartyUnlockPkg;
        if (saved == null || saved.isEmpty()) {
            if (current != null && !current.isEmpty()) {
                lastThirdPartyUnlockPkg = current;
            }
            return;
        }
        if (WallpapersApplyGuard.isUnlockTargetAllowed(saved, current)) {
            if (current != null && !current.isEmpty()) {
                lastThirdPartyUnlockPkg = current;
            }
            return;
        }
        long ageMs = SystemClock.uptimeMillis() - lastPersonalityUpdateMs;
        if (lastPersonalityUpdateMs > 0L && ageMs <= APPLY_GUARD_WINDOW_MS) {
            restoringUnlockPkg = true;
            try {
                Settings.System.putString(
                        app.getContentResolver(), WallpapersApplyGuard.UNLOCK_CHANGE_PKG, saved);
                XposedBridge.log("NotificationGlass: SystemUI fallback guard restored "
                        + WallpapersApplyGuard.UNLOCK_CHANGE_PKG + "=" + saved);
                Toast.makeText(app,
                        "当前主题已锁定，已恢复锁屏主题",
                        Toast.LENGTH_LONG).show();
            } catch (RuntimeException error) {
                XposedBridge.log(error);
            } finally {
                main.postDelayed(() -> restoringUnlockPkg = false, 800L);
            }
        }
    }

    private int[] activePages() {
        int[] pages = pageOrder != null ? pageOrder.get() : null;
        return (pages != null && pages.length > 0) ? pages : new int[]{ThemePreferences.LOCK_PAGE_PORTRAIT};
    }

    private static int indexOfPage(int[] pages, int pageId) {
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] == pageId) {
                return i;
            }
        }
        return -1;
    }

    private boolean isDefaultTwoPageOrder(int[] pages) {
        return pages.length == 2
                && pages[0] == ThemePreferences.LOCK_PAGE_CARD
                && pages[1] == ThemePreferences.LOCK_PAGE_PORTRAIT;
    }

    private boolean shouldManageHorizontalSwipe() {
        if (!effectEnabled.getAsBoolean()) {
            return false;
        }
        int[] pages = activePages();
        return cyclicSwipeEnabled.getAsBoolean()
                || isCustomPageFeatureEnabled()
                || !isDefaultTwoPageOrder(pages);
    }

    boolean isCustomPageFeatureEnabled() {
        return customPageEnabled.getAsBoolean()
                && indexOfPage(activePages(), ThemePreferences.LOCK_PAGE_SYSTEM) >= 0;
    }

    boolean isCustomPageActive() {
        return engineLoaded && !watchdogTriggered && isCustomPageFeatureEnabled() && customPageActive;
    }

    boolean shouldUseNativeLockWallpaper() {
        boolean customVisible = isCustomPageActive()
                || (pageFade != null && engineLoaded && !watchdogTriggered && isCustomPageFeatureEnabled());
        return customVisible && !enabled.getAsBoolean();
    }

    boolean usesEngineForeground() {
        return engineLoaded && isCustomPageFeatureEnabled() && enabled.getAsBoolean();
    }

    private boolean isBlankTapAllowedForCurrentPage() {
        int page;
        if (isCustomPageActive()) {
            page = ThemePreferences.LOCK_PAGE_SYSTEM;
        } else {
            int screenId = readTrackedVarInt(SCREEN_ID_VAR_NAME, 0);
            page = screenId == 1 ? ThemePreferences.LOCK_PAGE_CARD : ThemePreferences.LOCK_PAGE_PORTRAIT;
        }
        if (page != ThemePreferences.LOCK_PAGE_PORTRAIT && !enabled.getAsBoolean()) {
            return false;
        }
        return (blankTapPagesMask.getAsInt() & (1 << page)) != 0;
    }

    private boolean shouldShowCustomClock() {
        boolean visible = panoramicAodActive.getAsBoolean()
                ? lockScreenOrDozing.getAsBoolean()
                : lockScreenVisible.getAsBoolean();
        return (isCustomPageActive() || pageFade != null) && visible
                && !bouncerActive.getAsBoolean();
    }

    void setOnSleepStateChanged(Runnable listener) {
        this.onSleepStateChanged = listener;
    }

    void setChargingControls(BooleanSupplier chargingEnabled, BooleanSupplier chargingVisible,
            Runnable onTapDismiss) {
        this.themeChargingEnabled = chargingEnabled != null ? chargingEnabled : () -> true;
        this.themeChargingVisible = chargingVisible != null ? chargingVisible : () -> false;
        this.onChargingTapDismiss = onTapDismiss;
    }

    void setOnDisplayWallpaperChanged(Runnable listener) {
        this.onDisplayWallpaperChanged = listener;
    }

    void notifyThemeChargingToggled(boolean enabledNow) {
        if (!enabledNow) {
            setTrackedVar(CHARGE_STATE_VAR_NAME, "0");
        }
        refreshViews();
    }

    private void notifyDisplayWallpaperChanged() {
        Runnable listener = onDisplayWallpaperChanged;
        if (listener != null) {
            listener.run();
        }
    }

    private boolean isCardPageActive() {
        int screenId = readTrackedVarInt(SCREEN_ID_VAR_NAME, -1);
        if (screenId == 1) {
            return true;
        }
        if (screenId == 0) {
            return false;
        }
        return lastRenderedScreenId == 1;
    }

    Bitmap currentThemeBouncerWallpaper(int fallbackPortraitVariant) {
        if (syncedRaw == null) return null;
        if (!isCustomPageActive() && isCardPageActive() && !enabled.getAsBoolean()) {
            Bitmap card = readCardOriginalWallpaper();
            if (card != null && !card.isRecycled()) {
                return card;
            }
        }
        int liveBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
        int variant = (liveBz >= 0 && liveBz < SYNC_ASSETS.length) ? liveBz : fallbackPortraitVariant;
        return cachedAsset(variant);
    }

    private Bitmap readCardOriginalWallpaper() {
        Bitmap captured = capturedCardWallpaper;
        if (captured != null && !captured.isRecycled()) {
            return captured;
        }
        if (!enabled.getAsBoolean()) {
            Bitmap last = lastCardWallpaperRef.get();
            if (last != null && !last.isRecycled()) {
                return last;
            }
        }
        Bitmap fallback = fallbackCardWallpaper;
        if (fallback != null && !fallback.isRecycled()) {
            return fallback;
        }
        if (fallbackCardWallpaperTried) {
            return null;
        }
        fallbackCardWallpaperTried = true;
        File archive = LockWallpaper.archive();
        if (!archive.isFile() || !archive.canRead()) {
            return null;
        }
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry entry = zip.getEntry("advance/assets/" + SECONDARY_BACKGROUND);
            if (entry != null) {
                try (InputStream input = zip.getInputStream(entry)) {
                    Bitmap decoded = BitmapFactory.decodeStream(input);
                    if (decoded != null && !decoded.isRecycled()) {
                        fallbackCardWallpaper = decoded;
                        return decoded;
                    }
                }
            }
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            XposedBridge.log(error);
        }
        return null;
    }

    boolean isSuppressedForSleep() {
        return isWallpaperEffectSuppressedForSleep();
    }

    private void notifySleepStateChanged() {
        Runnable listener = onSleepStateChanged;
        if (listener != null) {
            listener.run();
        }
    }

    private void setSleepingForEffects(boolean sleeping) {
        if (sleepingForEffects == sleeping) {
            return;
        }
        sleepingForEffects = sleeping;
        notifySleepStateChanged();
        refreshViews();
    }

    private boolean isWallpaperEffectSuppressedForSleep() {
        return sleepingForEffects || lockDozing.getAsBoolean() || !isDeviceInteractive();
    }

    private void onScreenWakingUp() {
        if (!panoramicSnapshotActive) {
            return;
        }
        // When entry animation is ON, clear the static pre-sleep snapshot right away so it
        // never ghosts behind the animating portrait/clock; when OFF, keep a brief overlap.
        if (lockEntryAnimationEnabled.getAsBoolean()) {
            clearPanoramicSnapshotNow();
        } else {
            scheduleClearPanoramicSnapshot();
        }
    }

    private void capturePanoramicSnapshotIfNeeded(String reason) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> capturePanoramicSnapshotIfNeeded(reason));
            return;
        }
        if (!panoramicAodActive.getAsBoolean()
                || isCustomPageActive()
                || !lockScreenOrDozing.getAsBoolean()
                || bouncerActive.getAsBoolean()) {
            clearPanoramicSnapshotNow();
            return;
        }
        View container = engineContainerView.get();
        if (container == null || !container.isAttachedToWindow()
                || container.getVisibility() != View.VISIBLE
                || container.getAlpha() <= 0.05f) {
            return;
        }
        int width = container.getWidth();
        int height = container.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        main.removeCallbacks(clearPanoramicSnapshotRunnable);
        // Hide dynamic wallpaper effects and charging animations before drawing the static AOD frame.
        sleepingForEffects = true;
        notifySleepStateChanged();
        try {
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.BLACK);
            container.draw(canvas);
            panoramicSnapshot = bitmap;
            panoramicSnapshotActive = true;
            if (onPanoramicSnapshotChanged != null) {
                onPanoramicSnapshotChanged.accept(bitmap);
            }
            XposedBridge.log("NotificationGlass: captured panoramic AOD frame ("
                    + width + "x" + height + ", reason=" + reason + ")");
        } catch (RuntimeException | OutOfMemoryError error) {
            XposedBridge.log(error);
        }
    }

    private void scheduleClearPanoramicSnapshot() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(this::scheduleClearPanoramicSnapshot);
            return;
        }
        if (!panoramicSnapshotActive) {
            return;
        }
        main.removeCallbacks(clearPanoramicSnapshotRunnable);
        main.postDelayed(clearPanoramicSnapshotRunnable, 220L);
    }

    private void clearPanoramicSnapshotNow() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(this::clearPanoramicSnapshotNow);
            return;
        }
        main.removeCallbacks(clearPanoramicSnapshotRunnable);
        if (!panoramicSnapshotActive && panoramicSnapshot == null) {
            return;
        }
        panoramicSnapshotActive = false;
        panoramicSnapshot = null;
        if (onPanoramicSnapshotChanged != null) {
            onPanoramicSnapshotChanged.accept(null);
        }
    }

    private float resolvePageSlideDistancePx(View reference) {
        int width = reference != null && reference.getWidth() > 0 ? reference.getWidth() : 1080;
        return Math.min(84f, width * 0.075f);
    }

    private void finishDrag(boolean animate) {
        if (dragFade != null) dragFade.cancel();
        dragFade = null;
        boolean onCustom = dragOnCustomPage;
        View clock = styleClockView.get();
        if (!animate || (dragUiAlpha >= 0.999f && Math.abs(dragSlidePx) <= 0.5f)
                || !ValueAnimator.areAnimatorsEnabled()) {
            boolean changed = dragUiAlpha != 1f || dragSlidePx != 0f;
            dragUiAlpha = 1f;
            dragSlidePx = 0f;
            dragOnCustomPage = false;
            if (changed) {
                if (onCustom && clock != null && pageFade == null) {
                    clock.setTransitionAlpha(1f);
                    clock.setTranslationX(0f);
                }
                refreshViews();
            }
            return;
        }
        float startAlpha = dragUiAlpha;
        float startTx = dragSlidePx;
        ValueAnimator fade = ValueAnimator.ofFloat(0f, 1f);
        dragFade = fade;
        fade.setDuration(180L);
        fade.setInterpolator(PAGE_SWITCH_INTERPOLATOR);
        fade.addUpdateListener(a -> {
            if (dragFade != a) return;
            float p = (float) a.getAnimatedValue();
            dragUiAlpha = startAlpha + (1f - startAlpha) * p;
            dragSlidePx = startTx * (1f - p);
            if (onCustom && clock != null && pageFade == null) {
                clock.setTransitionAlpha(dragUiAlpha);
                clock.setTranslationX(dragSlidePx);
            } else {
                refreshViews();
            }
        });
        fade.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (dragFade == animation) {
                    dragFade = null;
                    dragUiAlpha = 1f;
                    dragSlidePx = 0f;
                    dragOnCustomPage = false;
                    if (onCustom && clock != null && pageFade == null) {
                        clock.setTransitionAlpha(1f);
                        clock.setTranslationX(0f);
                    }
                    refreshViews();
                }
            }
        });
        fade.start();
    }

    private void stopFade() {
        stopWallpaperCrossfade();
        ValueAnimator old = pageFade;
        pageFade = null;
        if (old != null) {
            old.cancel();
            View clock = styleClockView.get();
            if (clock != null) {
                clock.setTransitionAlpha(1f);
                clock.setTranslationX(0f);
            }
        }
    }

    private void stopWallpaperCrossfade() {
        ValueAnimator old = wallpaperCrossfade;
        wallpaperCrossfade = null;
        crossfadeOutgoingBitmap = null;
        crossfadeToScreenId = -1;
        wallpaperCrossfadeProgress = 1f;
        if (old != null) {
            old.cancel();
        }
    }

    private void startWallpaperCrossfade(int fromScreenId, int toScreenId, Bitmap outgoing) {
        if (fromScreenId == toScreenId || outgoing == null || outgoing.isRecycled()) {
            return;
        }
        if (pageFade != null || isCustomPageActive() || !lockScreenVisible.getAsBoolean()
                || bouncerActive.getAsBoolean() || !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        stopWallpaperCrossfade();
        crossfadeOutgoingBitmap = outgoing;
        crossfadeToScreenId = toScreenId;
        wallpaperCrossfadeProgress = 0f;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        wallpaperCrossfade = anim;
        anim.setDuration(WALLPAPER_CROSSFADE_DURATION_MS);
        anim.setInterpolator(PAGE_SWITCH_INTERPOLATOR);
        anim.addUpdateListener(a -> {
            if (wallpaperCrossfade != a) return;
            wallpaperCrossfadeProgress = (float) a.getAnimatedValue();
            invalidateCrossfadeTargets();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (wallpaperCrossfade != animation) return;
                wallpaperCrossfade = null;
                crossfadeOutgoingBitmap = null;
                crossfadeToScreenId = -1;
                wallpaperCrossfadeProgress = 1f;
                invalidateCrossfadeTargets();
            }
        });
        anim.start();
        invalidateCrossfadeTargets();
    }

    private void invalidateCrossfadeTargets() {
        refreshViews();
        View ev = engineViewRef.get();
        if (ev != null) {
            ev.postInvalidateOnAnimation();
        }
        View container = engineContainerView.get();
        if (container != null) {
            container.postInvalidateOnAnimation();
        }
    }

    private static void centerCropRect(Bitmap image, float dstW, float dstH, Rect out) {
        int imgW = image.getWidth();
        int imgH = image.getHeight();
        if (imgW <= 0 || imgH <= 0 || dstW <= 0f || dstH <= 0f) {
            out.set(0, 0, Math.max(0, imgW), Math.max(0, imgH));
            return;
        }
        float scale = Math.max(dstW / imgW, dstH / imgH);
        int insetX = Math.max(0, Math.round((imgW - dstW / scale) * 0.5f));
        int insetY = Math.max(0, Math.round((imgH - dstH / scale) * 0.5f));
        out.set(insetX, insetY, Math.max(insetX + 1, imgW - insetX), Math.max(insetY + 1, imgH - insetY));
    }

    private void ensureMainBgGroupDrawChildHook() {
        if (drawChildHookInstalled) {
            return;
        }
        synchronized (this) {
            if (drawChildHookInstalled) {
                return;
            }
            try {
                Method drawChild = GlassModule.exact(
                        ViewGroup.class, "drawChild", Canvas.class, View.class, long.class);
                XposedBridge.hookMethod(drawChild, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (wallpaperCrossfade == null || crossfadeToScreenId != 0
                                || !(param.args[1] instanceof View child)
                                || !mainBgGroups.containsKey(child)
                                || child.getVisibility() != View.VISIBLE
                                || child.getAlpha() <= 0.01f) {
                            return;
                        }
                        Bitmap out = crossfadeOutgoingBitmap;
                        if (out == null || out.isRecycled()
                                || !(param.args[0] instanceof Canvas canvas)
                                || !(param.thisObject instanceof View parentGroup)) {
                            return;
                        }
                        int alpha = Math.round(255f * (1f - wallpaperCrossfadeProgress));
                        if (alpha <= 0) {
                            return;
                        }
                        View ev = engineViewRef.get();
                        if (ev != null && ev.getWidth() > 0 && ev.getHeight() > 0) {
                            crossfadeMatrix.reset();
                            ev.transformMatrixToGlobal(crossfadeMatrix);
                            parentGroup.transformMatrixToLocal(crossfadeMatrix);
                            crossfadeDstRectF.set(0f, 0f, ev.getWidth(), ev.getHeight());
                            crossfadeMatrix.mapRect(crossfadeDstRectF);
                        } else if (parentGroup.getWidth() > 0 && parentGroup.getHeight() > 0) {
                            crossfadeDstRectF.set(0f, 0f, parentGroup.getWidth(), parentGroup.getHeight());
                        } else {
                            return;
                        }
                        if (crossfadeDstRectF.isEmpty()) {
                            return;
                        }
                        centerCropRect(out, crossfadeDstRectF.width(), crossfadeDstRectF.height(), crossfadeSrcRect);
                        crossfadePaint.setAlpha(alpha);
                        canvas.drawBitmap(out, crossfadeSrcRect, crossfadeDstRectF, crossfadePaint);
                    }
                });
                drawChildHookInstalled = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }
    }

    private void setCustomPageActive(boolean active, boolean swipe) {
        setCustomPageActive(active, swipe, 0);
    }

    private void setCustomPageActive(boolean active, boolean swipe, int swipeDir) {
        boolean wasActive = isCustomPageActive();
        watchdogTriggered = false;
        cancelWatchdog();
        if (customPageActive == active && wasActive == active) return;
        boolean redrawWallpaperBefore = shouldUseNativeLockWallpaper();
        boolean unsynced = !enabled.getAsBoolean();
        float currentDragAlpha = dragUiAlpha;
        float currentDragTx = dragSlidePx;
        boolean draggedFromCustom = dragOnCustomPage;
        if (dragFade != null) {
            dragFade.cancel();
            dragFade = null;
        }
        dragUiAlpha = 1f;
        dragSlidePx = 0f;
        dragOnCustomPage = false;
        float from = pageFade == null ? (wasActive ? 1f : 0f) : systemFraction;
        if (!unsynced) {
            if (swipe && !wasActive && active && !draggedFromCustom && currentDragAlpha < 0.999f) {
                from = Math.max(from, Math.min(1f, 1f - currentDragAlpha));
            } else if (swipe && wasActive && !active && draggedFromCustom && currentDragAlpha < 0.999f) {
                from = Math.min(from, Math.max(0f, currentDragAlpha));
            }
        }
        stopFade();
        if (active) {
            clearPanoramicSnapshotNow();
        }
        customPageActive = active;
        Context app = context;
        if (app != null) pageWorker.execute(() -> ThemePreferences.writeLockCustomPageActive(app, active));
        View clock = styleClockView.get();
        View container = engineContainerView.get();
        boolean canAnimate = swipe && lockScreenVisible.getAsBoolean()
                && !bouncerActive.getAsBoolean() && ValueAnimator.areAnimatorsEnabled()
                && ((clock != null && clock.isAttachedToWindow())
                || (container != null && container.isAttachedToWindow()));
        boolean animating = false;
        boolean primedWallpaperSync = false;
        if (canAnimate) {
            animating = true;
            systemFraction = from;
            float target = active ? 1f : 0f;
            float shiftPx = resolvePageSlideDistancePx(container != null ? container : clock);
            float startTx;
            float endTx;
            if (active) {
                startTx = swipeDir != 0 ? (-swipeDir * shiftPx * (1f - from)) : 0f;
                endTx = 0f;
            } else {
                startTx = draggedFromCustom ? currentDragTx : 0f;
                endTx = swipeDir != 0 ? (swipeDir * shiftPx) : 0f;
            }
            final float startFraction = from;
            float span = target - startFraction;
            float containerStartAlpha = unsynced
                    ? (container != null ? container.getAlpha() : (wasActive ? 0f : 1f))
                    : (active ? (draggedFromCustom ? 0f : currentDragAlpha) : 0f);
            float containerEndAlpha = active ? 0f : 1f;
            containerFadeAlpha = containerStartAlpha;
            long baseDuration = unsynced ? WALLPAPER_CROSSFADE_DURATION_MS : PAGE_SWITCH_DURATION_MS;
            ValueAnimator fade = ValueAnimator.ofFloat(startFraction, target);
            pageFade = fade;
            fade.setDuration(Math.max(120L, Math.round(baseDuration * Math.abs(span))));
            fade.setInterpolator(PAGE_SWITCH_INTERPOLATOR);
            if (clock != null) {
                clock.setTransitionAlpha(startFraction);
                clock.setTranslationX(startTx);
            }
            if (container != null && unsynced) {
                containerHidden = false;
                container.setAlpha(containerFadeAlpha);
            }
            fade.addUpdateListener(a -> {
                if (pageFade != a) return;
                systemFraction = (float) a.getAnimatedValue();
                float progress = Math.abs(span) > 0.0001f ? (systemFraction - startFraction) / span : 1f;
                containerFadeAlpha = containerStartAlpha + (containerEndAlpha - containerStartAlpha) * progress;
                if (clock != null) {
                    clock.setTransitionAlpha(systemFraction);
                    clock.setTranslationX(startTx + (endTx - startTx) * progress);
                }
                if (container != null && !enabled.getAsBoolean()) {
                    containerHidden = false;
                    container.setAlpha(containerFadeAlpha);
                } else {
                    refreshViews();
                }
            });
            fade.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (pageFade != animation) return;
                    pageFade = null;
                    if (clock != null) {
                        clock.setTranslationX(0f);
                    }
                    syncCustomPageViews();
                    if (clock != null) {
                        clock.setTransitionAlpha(1f);
                    }
                    if (onCustomPageStateChanged != null) {
                        main.post(onCustomPageStateChanged);
                    }
                }
            });
            if (active && unsynced && onCustomPageStateChanged != null) {
                // Prime ImageWallpaper synchronously with the preset wallpaper BEFORE dropping
                // KeyguardEngineContainer alpha, then start the cross-fade on the next frame so
                // SurfaceFlinger has already latched the underlying preset wallpaper buffer.
                onCustomPageStateChanged.run();
                primedWallpaperSync = true;
                if (container != null && container.isAttachedToWindow()) {
                    container.postOnAnimation(() -> {
                        if (pageFade == fade) {
                            fade.start();
                        }
                    });
                } else {
                    fade.start();
                }
            } else {
                fade.start();
            }
        }
        syncCustomPageViews();
        refreshPluginClockSize();
        boolean redrawWallpaperNow = shouldUseNativeLockWallpaper();
        if (!primedWallpaperSync && (!animating || redrawWallpaperBefore != redrawWallpaperNow)
                && onCustomPageStateChanged != null) {
            main.post(onCustomPageStateChanged);
        }
    }

    private void enforceAllowedPage() {
        if (!engineLoaded || !effectEnabled.getAsBoolean()) {
            return;
        }
        int[] pages = activePages();
        if (!isCustomPageFeatureEnabled() && customPageActive) {
            customPageActive = false;
            Context app = context;
            if (app != null) {
                ThemePreferences.writeLockCustomPageActive(app, false);
            }
        }
        int curScreenId = readTrackedVarInt(SCREEN_ID_VAR_NAME, -1);
        if (curScreenId < 0) {
            return;
        }
        int currentPage = (curScreenId == 0 && isCustomPageActive())
                ? ThemePreferences.LOCK_PAGE_SYSTEM
                : (curScreenId == 1 ? ThemePreferences.LOCK_PAGE_CARD : ThemePreferences.LOCK_PAGE_PORTRAIT);
        if (indexOfPage(pages, currentPage) >= 0) {
            return;
        }
        int fallbackPage = pages[0];
        int targetScreenId = fallbackPage == ThemePreferences.LOCK_PAGE_CARD ? 1 : 0;
        if (targetScreenId != curScreenId) {
            setTrackedVar(SCREEN_ID_VAR_NAME, String.valueOf(targetScreenId));
        }
        setCustomPageActive(fallbackPage == ThemePreferences.LOCK_PAGE_SYSTEM, false);
    }

    void onSettingsChanged() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(this::onSettingsChanged);
            return;
        }
        gestureGeneration++;
        finishDrag(false);
        stopFade();
        watchdogTriggered = false;
        unhealthySinceMs = 0L;
        if (!panoramicAodActive.getAsBoolean()) {
            clearPanoramicSnapshotNow();
        }
        enforceAllowedPage();
        syncCustomPageViews();
        refreshPluginClockSize();
        if (onCustomPageStateChanged != null) {
            onCustomPageStateChanged.run();
        }
    }

    private void refreshPluginClockSize() {
        Object wrapper = clockSizeWrapperRef.get();
        Method invoke = invokeClockSizeChangeMethod;
        if (wrapper == null || invoke == null) {
            return;
        }
        try {
            invoke.invoke(wrapper);
        } catch (Throwable ignored) {
        }
    }

    void syncCustomPageViews() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(this::syncCustomPageViews);
            return;
        }
        if (sleepingForEffects && !lockDozing.getAsBoolean() && isDeviceInteractive()) {
            sleepingForEffects = false;
        }
        if (panoramicSnapshotActive && (!panoramicAodActive.getAsBoolean()
                || isCustomPageActive()
                || bouncerActive.getAsBoolean()
                || !lockScreenOrDozing.getAsBoolean())) {
            clearPanoramicSnapshotNow();
        }
        if ((pageFade != null || wallpaperCrossfade != null || dragFade != null || dragUiAlpha < 0.999f
                || Math.abs(dragSlidePx) > 0.5f)
                && (!lockScreenVisible.getAsBoolean()
                || bouncerActive.getAsBoolean() || !isDeviceInteractive())) {
            finishDrag(false);
            stopFade();
        }
        boolean show = shouldShowCustomClock();
        depth.bind(styleClockView.get(), show && usesEngineForeground());
        Object controller = clockController.get();
        if (controller != null && show != clockOverridden) {
            try {
                // Kotlin default mask 3 reads the real status-bar and keyguard fading state.
                refreshClockVisibility.invoke(null, controller, 0, false, "NotificationGlass.page", 3);
            } catch (ReflectiveOperationException | RuntimeException error) {
                XposedBridge.log(error);
            }
        }
        View container = engineContainerView.get();
        if (container != null) {
            if (pageFade != null && !enabled.getAsBoolean()) {
                containerHidden = false;
                container.animate().cancel();
                container.setAlpha(containerFadeAlpha);
            } else {
                // Keep KeyguardEngineContainer hidden whenever the unsynced system lockscreen page
                // is active, including throughout bouncer entry/exit so theme wallpaper never flashes.
                boolean hide = shouldUseNativeLockWallpaper();
                float restAlpha = hide ? 0f : 1f;
                if (hide != containerHidden || Math.abs(container.getAlpha() - restAlpha) > 0.01f) {
                    containerHidden = hide;
                    container.animate().cancel();
                    container.setAlpha(restAlpha);
                }
            }
        }
        refreshViews();
        checkLockPageWatchdog();
    }

    private boolean isDeviceInteractive() {
        Context app = context;
        if (app == null) {
            return false;
        }
        PowerManager pm = app.getSystemService(PowerManager.class);
        return pm == null || pm.isInteractive();
    }

    private static boolean isViewRendered(View view) {
        if (view == null || !view.isAttachedToWindow() || !view.isShown()
                || view.getAlpha() <= 0.05f || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        if (view instanceof ViewGroup group && group.getChildCount() == 0) {
            return false;
        }
        return true;
    }

    private boolean engineShouldBeVisible() {
        Object controller = engineController.get();
        View container = engineContainerView.get();
        if (controller == null || container == null || !container.isAttachedToWindow()
                || !container.isLaidOut() || container.getWidth() <= 0 || container.getHeight() <= 0
                || container.getWindowVisibility() != View.VISIBLE) {
            return false;
        }
        try {
            // Native predicate excludes QS, going-away, screen off, user switch and bouncer.
            return loaded.getBoolean(controller) && Boolean.TRUE.equals(needShow.invoke(controller));
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return false;
        }
    }

    private void cancelWatchdog() {
        unhealthySinceMs = 0L;
        if (watchdogScheduled) {
            main.removeCallbacks(watchdogRunnable);
            watchdogScheduled = false;
        }
    }

    private void checkLockPageWatchdog() {
        if (!effectEnabled.getAsBoolean() || !lockScreenVisible.getAsBoolean() || !isDeviceInteractive()) {
            cancelWatchdog();
            watchdogTriggered = false;
            return;
        }
        if (pageFade != null || !isCustomPageActive() || bouncerActive.getAsBoolean() || !engineShouldBeVisible()
                || isViewRendered(styleClockView.get())) {
            cancelWatchdog();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (unhealthySinceMs == 0L) {
            unhealthySinceMs = now;
        }
        if (now - unhealthySinceMs >= WATCHDOG_TIMEOUT_MS) {
            cancelWatchdog();
            watchdogTriggered = true;
            // Reveal the underlying UIEngine page for this lock session only.
            XposedBridge.log("NotificationGlass: clock blank for 5s, restoring UIEngine page");
            syncCustomPageViews();
            refreshPluginClockSize();
            if (onCustomPageStateChanged != null) onCustomPageStateChanged.run();
            return;
        }
        if (!watchdogScheduled) {
            watchdogScheduled = true;
            main.postDelayed(watchdogRunnable, WATCHDOG_POLL_MS);
        }
    }

    void refreshViews() {
        synchronized (this) {
            views.keySet().forEach(View::postInvalidateOnAnimation);
        }
    }

    void setLockDynamicEnabled(boolean enabled) {
        String value = enabled ? "1.0" : "0.0";
        main.post(() -> {
            setTrackedVar(DYNAMIC_VAR_NAME, value);
            refreshViews();
        });
    }

    // Never invoke UIEngine while holding the lock its constructor/getter hooks acquire.
    private Object[] variables(String name) {
        synchronized (trackedVars) {
            WeakHashMap<Object, Boolean> vars = trackedVars.get(name);
            return vars == null ? new Object[0] : vars.keySet().toArray();
        }
    }

    private void setTrackedVar(String name, String value) {
        Method setter = varSetter;
        if (setter == null) return;
        for (Object var : variables(name)) {
            if (var == null) continue;
            try {
                setter.invoke(var, value);
            } catch (ReflectiveOperationException | RuntimeException error) {
                XposedBridge.log(error);
            }
        }
    }

    private float readTrackedVarFloat(String name, float fallback) {
        Method getter = varGetter;
        if (getter == null) return fallback;
        for (Object var : variables(name)) {
            if (var == null) continue;
            try {
                if (getter.invoke(var) instanceof Number value) return value.floatValue();
            } catch (ReflectiveOperationException | RuntimeException error) {
                XposedBridge.log(error);
            }
        }
        return fallback;
    }

    private int readTrackedVarInt(String name, int fallback) {
        float value = readTrackedVarFloat(name, Float.NaN);
        return Float.isNaN(value) ? fallback : Math.round(value);
    }

    static Bitmap loadAsset(Context app, int variant) {
        if (app == null || variant < 0 || variant >= SYNC_ASSETS.length) {
            return null;
        }
        try (InputStream input = GlassModule.openModuleAsset(app, SYNC_ASSETS[variant])) {
            return BitmapFactory.decodeStream(input);
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException | OutOfMemoryError error) {
            XposedBridge.log(error);
            return null;
        }
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> installed) throws ReflectiveOperationException {
        Class<?> host = Class.forName("com.android.keyguard.base.OplusKeyguardCtrl", false, loader);
        XC_MethodHook.Unhook handle = XposedBridge.hookMethod(GlassModule.exact(host, "setEnginePlugin", Object.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Object plugin = param.args[0];
                        if (plugin != null && ENGINE.equals(plugin.getClass().getName())) {
                            try {
                                installEngine(plugin.getClass().getClassLoader());
                            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                                XposedBridge.log(error);
                            }
                        }
                    }
                });
        if (handle == null) {
            throw new IllegalStateException("Could not install LockPageBackgroundSync");
        }
        installed.add(handle);
        installCustomStyleClockHook(loader, installed);
        installClockSizeHook(loader, installed);
        observeEngine(loader, installed);
    }

    private void observeEngine(ClassLoader loader, List<XC_MethodHook.Unhook> installed) {
        try {
            Class<?> type = GlassModule.load(loader,
                    "com.oplus.systemui.keyguard.wallpaper.uiengine.KeyguardEngineContainerController");
            Field container = GlassModule.field(type, "mKeyguardEngineContainer");
            loaded = GlassModule.field(type, "mLoadOplusKeyguardSuccess");
            needShow = GlassModule.exact(type, "isNeedShow$2");
            GlassModule.addHook(installed, GlassModule.exact(type, "removeOplusKeyguard$1"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (engineController.get() == param.thisObject) resetEngine();
                }
            });
            // Never override default-keyguard or OneShot capability checks: inflate$1 uses
            // isThirdThemeWithSmoothTransition to decide whether to skip UIEngine entirely.
            GlassModule.addHook(installed, GlassModule.exact(type, "inflate$1"), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (param.hasThrowable() || !(container.get(param.thisObject) instanceof View view)) return;
                    if (engineController.get() != param.thisObject) {
                        engineController = new WeakReference<>(param.thisObject);
                        view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                            if (engineContainerView.get() == v) checkLockPageWatchdog();
                        });
                    }
                    if (engineContainerView.get() != view) containerHidden = false;
                    engineContainerView = new WeakReference<>(view);
                    boolean ready = loaded.getBoolean(param.thisObject);
                    engineLoaded = ready;
                    long now = SystemClock.uptimeMillis();
                    if (!ready && engineMissingSince == 0L) engineMissingSince = now;
                    XposedBridge.log("NotificationGlass: UIEngine loaded=" + ready
                            + (ready && engineMissingSince != 0L ? ", unavailableMs=" + (now - engineMissingSince) : ""));
                    if (ready) engineMissingSince = 0L;
                    if (!ready) {
                        resetEngine();
                    } else {
                        main.removeCallbacks(reconcilePage);
                        view.post(reconcilePage);
                    }
                    view.post(LockPageBackgroundSync.this::syncCustomPageViews);
                }
            });
            try {
                Class<?> wakeObserver = GlassModule.load(loader, ENGINE_WAKEFULNESS_OBSERVER);
                GlassModule.addHook(installed, GlassModule.exact(wakeObserver, "onStartedGoingToSleep"),
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                setSleepingForEffects(true);
                                capturePanoramicSnapshotIfNeeded("goingToSleep");
                            }
                        });
                GlassModule.addHook(installed, GlassModule.exact(wakeObserver, "onFinishedWakingUp"),
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                setSleepingForEffects(false);
                                onScreenWakingUp();
                            }
                        });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError optionalError) {
                XposedBridge.log(optionalError);
            }
            try {
                Class<?> screenObserver = GlassModule.load(loader, ENGINE_SCREEN_OBSERVER);
                GlassModule.addHook(installed, GlassModule.exact(screenObserver, "onScreenTurningOff"),
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                setSleepingForEffects(true);
                                if (!panoramicSnapshotActive) {
                                    capturePanoramicSnapshotIfNeeded("screenTurningOff");
                                }
                            }
                        });
                GlassModule.addHook(installed, GlassModule.exact(screenObserver, "onScreenTurningOn"),
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                setSleepingForEffects(false);
                                onScreenWakingUp();
                            }
                        });
                GlassModule.addHook(installed, GlassModule.exact(screenObserver, "onScreenTurnedOn"),
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                setSleepingForEffects(false);
                                onScreenWakingUp();
                            }
                        });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError optionalError) {
                XposedBridge.log(optionalError);
            }
            try {
                GlassModule.addHook(installed, GlassModule.exact(type, "showOrHideOplusKeyguard$1"),
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (panoramicSnapshotActive || !panoramicAodActive.getAsBoolean()
                                        || isCustomPageActive() || !lockScreenOrDozing.getAsBoolean()
                                        || bouncerActive.getAsBoolean()) {
                                    return;
                                }
                                try {
                                    if (!Boolean.TRUE.equals(needShow.invoke(param.thisObject))) {
                                        capturePanoramicSnapshotIfNeeded("beforeHide");
                                    }
                                } catch (ReflectiveOperationException | RuntimeException ignored) {
                                }
                            }
                        });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError optionalError) {
                XposedBridge.log(optionalError);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private void resetEngine() {
        engineLoaded = false;
        gestureGeneration++;
        finishDrag(false);
        stopFade();
        cancelWatchdog();
        clearPanoramicSnapshotNow();
        depth.reset();
        suppressNativePageFlip = trackingTap = trackingSwipe = false;
        main.removeCallbacks(reconcilePage);
        externalResumeCommands.clear();
        externalPauseCommands.clear();
        synchronized (trackedVars) {
            trackedVars.clear();
            trackedVarNames.clear();
        }
    }

    private void installClockSizeHook(ClassLoader loader, List<XC_MethodHook.Unhook> installed) {
        try {
            Class<?> wrapperClass = GlassModule.load(loader, CLOCK_SIZE_WRAPPER_CLASS);
            Field currentSizeField = wrapperClass.getDeclaredField("currentClockSize");
            currentSizeField.setAccessible(true);
            Field suppressSmallField = wrapperClass.getDeclaredField("suppressSmallSizeDeliver");
            suppressSmallField.setAccessible(true);
            try {
                Method invokeChange = wrapperClass.getDeclaredMethod("invokeClockSizeChangeFunction");
                invokeChange.setAccessible(true);
                invokeClockSizeChangeMethod = invokeChange;
            } catch (NoSuchMethodException ignored) {
                // Optional refresh method.
            }
            GlassModule.addHook(installed, GlassModule.exact(wrapperClass, "pluginClockSize", boolean.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object wrapper = param.thisObject;
                            if (wrapper != null && clockSizeWrapperRef.get() != wrapper) {
                                clockSizeWrapperRef = new WeakReference<>(wrapper);
                            }
                            if (param.hasThrowable() || !isCustomPageActive()) {
                                return;
                            }
                            Object result = param.getResult();
                            if (!(result instanceof Integer size) || size != 2) {
                                return;
                            }
                            try {
                                Object clockSize = currentSizeField.get(wrapper);
                                if (!(clockSize instanceof Enum<?> clockEnum)) {
                                    return;
                                }
                                String name = clockEnum.name();
                                if ("LARGE".equals(name)) {
                                    param.setResult(1);
                                } else if ("SMALL".equals(name)) {
                                    boolean suppressSmall = suppressSmallField.getBoolean(wrapper);
                                    param.setResult(suppressSmall ? 1 : 0);
                                }
                            } catch (IllegalAccessException ignored) {
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private void captureStyleClock(View view) {
        if (view == null) {
            return;
        }
        if (styleClockView.get() != view) {
            stopFade();
            styleClockView = new WeakReference<>(view);
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (styleClockView.get() == v) checkLockPageWatchdog();
            });
        }
        if (pluginContainerId == 0) {
            pluginContainerId = view.getResources()
                    .getIdentifier("keyguard_plugin_container", "id", "com.android.systemui");
        }
        if (pluginContainerId != 0 && view.getParent() instanceof View parent) {
            View container = parent.findViewById(pluginContainerId);
            if (container != null && engineContainerView.get() != container) {
                containerHidden = false;
                engineContainerView = new WeakReference<>(container);
            }
        }
    }

    private void installCustomStyleClockHook(ClassLoader loader, List<XC_MethodHook.Unhook> installed) {
        try {
            Class<?> clockClass = GlassModule.load(loader, STYLE_CLOCK_CLASS);
            GlassModule.addHook(installed, GlassModule.exact(clockClass, "onAttachedToWindow"),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof View view) {
                                captureStyleClock(view);
                                syncCustomPageViews();
                            }
                        }
                    });
            Class<?> type = GlassModule.load(loader,
                    "com.oplus.systemui.keyguard.clockstyle.KeyguardStyleClockControllerImpl");
            Field clock = GlassModule.field(type, "keyguardStyleClock");
            refreshClockVisibility = GlassModule.exact(type, "setKeyguardStyleClockVisibility$default",
                    type, int.class, boolean.class, String.class, int.class);
            deoptimize(refreshClockVisibility);
            GlassModule.addHook(installed, GlassModule.exact(type, "setKeyguardStyleClockVisibility",
                    int.class, boolean.class, String.class, boolean.class), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (clockController.get() != param.thisObject) {
                        clockController = new WeakReference<>(param.thisObject);
                    }
                    // Only opt this clock into native rendering. Leave engine selection,
                    // occlusion, fading, shade and OneShot eligibility to SystemUI.
                    clockOverridden = shouldShowCustomClock();
                    if (clockOverridden) param.args[3] = true;
                }
            });
            GlassModule.addHook(installed, GlassModule.exact(type, "onInit"), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (param.hasThrowable() || !(clock.get(param.thisObject) instanceof View view)) return;
                    clockController = new WeakReference<>(param.thisObject);
                    captureStyleClock(view);
                    view.post(LockPageBackgroundSync.this::syncCustomPageViews);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private static void deoptimize(Member caller) {
        try {
            XposedBridge.class.getMethod("deoptimizeMethod", Member.class).invoke(null, caller);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            // Best-effort caller deoptimization.
        }
    }

    private synchronized void installEngine(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> image = Class.forName("com.zplus.engine.lk_view.ImageElementView", false, loader);
        if (hooks.containsKey(image)) {
            return;
        }
        Method source = GlassModule.exact(image, "getSrc");
        Method draw = GlassModule.exact(image, "p", Canvas.class, Bitmap.class, Rect.class, Paint.class);
        deoptimize(GlassModule.exact(image, "draw", Canvas.class));
        try {
            deoptimize(GlassModule.exact(image, "q", Canvas.class));
        } catch (NoSuchMethodException ignored) {
            // Optional secondary caller.
        }
        XC_MethodHook.Unhook handle = XposedBridge.hookMethod(draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.thisObject instanceof View view && source.invoke(view) instanceof String path
                        && param.args[1] instanceof Bitmap original && !original.isRecycled()) {
                    render(view, path, original, param);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (wallpaperCrossfade == null || crossfadeToScreenId != 1
                        || !(param.thisObject instanceof View view)
                        || !(source.invoke(view) instanceof String path)) {
                    return;
                }
                String name = path.substring(path.lastIndexOf('/') + 1);
                if (!SECONDARY_BACKGROUND.equals(name)) {
                    return;
                }
                Bitmap out = crossfadeOutgoingBitmap;
                Bitmap drawn = param.args[1] instanceof Bitmap b ? b : null;
                if (out == null || out.isRecycled() || out == drawn
                        || !(param.args[0] instanceof Canvas canvas)
                        || !(param.args[2] instanceof Rect bounds) || bounds.isEmpty()) {
                    return;
                }
                int alpha = Math.round(255f * (1f - wallpaperCrossfadeProgress));
                if (alpha <= 0) {
                    return;
                }
                centerCropRect(out, bounds.width(), bounds.height(), crossfadeSrcRect);
                crossfadePaint.setAlpha(alpha);
                canvas.drawBitmap(out, crossfadeSrcRect, bounds, crossfadePaint);
            }
        });
        if (handle == null) {
            throw new IllegalStateException("Could not install LockPageBackgroundSync drawing hook");
        }
        hooks.put(image, Boolean.TRUE);
        installDynamicVarHook(loader);
        installBlankTapHook(loader);
        installCyclicSwipeHook(loader);
        installHighRefreshRateHook(loader);
        installEntryAnimationHook(loader);
    }

    private void installEntryAnimationHook(ClassLoader loader) {
        try {
            Class<?> extCmdClass = Class.forName(EXTERNAL_COMMANDS_CLASS, false, loader);
            if (hooks.containsKey(extCmdClass)) {
                return;
            }
            Field mCommandsField = GlassModule.field(extCmdClass, "mCommands");
            Method onExternalCommand = GlassModule.exact(extCmdClass, "onExternalCommand", String.class, boolean.class);
            Class<?> triggerClass = Class.forName(COMMAND_TRIGGER_CLASS, false, loader);
            Field triggerActionField = GlassModule.field(triggerClass, "j");
            Field triggerCmdsField = GlassModule.field(triggerClass, "b");
            Class<?> cmdClass = Class.forName(COMMAND_CLASS, false, loader);
            Field cmdPropertyField = GlassModule.field(cmdClass, "e");
            Class<?> runnableClass = Class.forName(COMMAND_RUNNABLE_CLASS, false, loader);
            Field runnableCmdField = GlassModule.field(runnableClass, "a");
            Method runnableRun = GlassModule.exact(runnableClass, "run");
            Class<?> varElementClass = Class.forName(VAR_ELEMENT_CLASS, false, loader);
            Field varAnimsField = GlassModule.field(varElementClass, "q");
            Method onAnimTrigger = GlassModule.exact(varElementClass, "onAnimationTrigge", String.class);
            Class<?> baseAnimClass = Class.forName(BASE_ANIMATION_CLASS, false, loader);
            Method animStop = GlassModule.exact(baseAnimClass, "t");
            Class<?> varAnimClass = Class.forName(VAR_ANIMATION_CLASS, false, loader);
            Field varAnimFramesField = GlassModule.field(varAnimClass, "u");
            Method varAnimDuration = GlassModule.exact(varAnimClass, "h");
            Method varAnimSeek = GlassModule.exact(varAnimClass, "j", long.class);
            Class<?> keyframeClass = Class.forName(VAR_KEYFRAME_CLASS, false, loader);
            Field keyframeTimeField = GlassModule.field(keyframeClass, "b");

            XposedBridge.hookMethod(onExternalCommand, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.args[0] instanceof String action)) {
                        return;
                    }
                    boolean isResume = "resume".equalsIgnoreCase(action);
                    boolean isPause = "pause".equalsIgnoreCase(action);
                    if (!isResume && !isPause) {
                        return;
                    }
                    if (isResume) {
                        externalResumeDepth.set(externalResumeDepth.get() + 1);
                        param.setObjectExtra("ng_resume_pushed", Boolean.TRUE);
                    } else {
                        externalPauseDepth.set(externalPauseDepth.get() + 1);
                        param.setObjectExtra("ng_pause_pushed", Boolean.TRUE);
                    }
                    try {
                        Object rawTriggers = mCommandsField.get(param.thisObject);
                        if (rawTriggers instanceof List<?> triggers) {
                            for (Object trigger : triggers) {
                                if (trigger == null) {
                                    continue;
                                }
                                Object rawAction = triggerActionField.get(trigger);
                                if (!(rawAction instanceof String trigAction)) {
                                    continue;
                                }
                                boolean trigResume = "resume".equalsIgnoreCase(trigAction);
                                boolean trigPause = "pause".equalsIgnoreCase(trigAction);
                                if (!trigResume && !trigPause) {
                                    continue;
                                }
                                Object rawCmds = triggerCmdsField.get(trigger);
                                if (rawCmds instanceof List<?> cmds) {
                                    for (Object cmd : cmds) {
                                        if (cmd != null && "animation".equals(cmdPropertyField.get(cmd))) {
                                            if (trigResume) {
                                                externalResumeCommands.add(cmd);
                                            }
                                            if (trigPause) {
                                                externalPauseCommands.add(cmd);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } catch (ReflectiveOperationException | RuntimeException error) {
                        XposedBridge.log(error);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(param.getObjectExtra("ng_resume_pushed"))) {
                        externalResumeDepth.set(Math.max(0, externalResumeDepth.get() - 1));
                    }
                    if (Boolean.TRUE.equals(param.getObjectExtra("ng_pause_pushed"))) {
                        externalPauseDepth.set(Math.max(0, externalPauseDepth.get() - 1));
                    }
                }
            });

            XposedBridge.hookMethod(runnableRun, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object cmd = runnableCmdField.get(param.thisObject);
                        if (cmd == null) {
                            return;
                        }
                        if (externalResumeCommands.contains(cmd)) {
                            externalResumeDepth.set(externalResumeDepth.get() + 1);
                            param.setObjectExtra("ng_resume_pushed", Boolean.TRUE);
                        }
                        if (externalPauseCommands.contains(cmd)) {
                            externalPauseDepth.set(externalPauseDepth.get() + 1);
                            param.setObjectExtra("ng_pause_pushed", Boolean.TRUE);
                        }
                    } catch (ReflectiveOperationException | RuntimeException ignored) {
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(param.getObjectExtra("ng_resume_pushed"))) {
                        externalResumeDepth.set(Math.max(0, externalResumeDepth.get() - 1));
                    }
                    if (Boolean.TRUE.equals(param.getObjectExtra("ng_pause_pushed"))) {
                        externalPauseDepth.set(Math.max(0, externalPauseDepth.get() - 1));
                    }
                }
            });

            XposedBridge.hookMethod(onAnimTrigger, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    boolean inResume = externalResumeDepth.get() > 0;
                    boolean inPause = externalPauseDepth.get() > 0;
                    if (!inResume && !inPause) {
                        return;
                    }
                    boolean entryAnimEnabled = lockEntryAnimationEnabled.getAsBoolean();
                    // Keep portrait/clock/widgets intact on sleep (pause) whenever Panoramic AOD is active,
                    // even if entry animation is ON; on wake (resume), only suppress when entry animation is OFF.
                    boolean suppress = !entryAnimEnabled || (inPause && panoramicAodActive.getAsBoolean());
                    if (!suppress) {
                        return;
                    }
                    try {
                        synchronized (param.thisObject) {
                            Object rawAnims = varAnimsField.get(param.thisObject);
                            if (rawAnims instanceof List<?> anims) {
                                for (Object anim : anims) {
                                    if (anim == null) {
                                        continue;
                                    }
                                    animStop.invoke(anim);
                                    if (varAnimClass.isInstance(anim)) {
                                        long endTime = resolveVarAnimEndTime(
                                                anim, varAnimFramesField, keyframeTimeField, varAnimDuration);
                                        varAnimSeek.invoke(anim, endTime);
                                    }
                                }
                            }
                        }
                        param.setResult(null);
                    } catch (ReflectiveOperationException | RuntimeException error) {
                        XposedBridge.log(error);
                    }
                }
            });
            hooks.put(extCmdClass, Boolean.TRUE);
            XposedBridge.log("NotificationGlass: installed theme lockscreen entry animation hook");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private static long resolveVarAnimEndTime(Object varAnim, Field framesField,
            Field keyframeTimeField, Method durationMethod) throws ReflectiveOperationException {
        Object rawFrames = framesField.get(varAnim);
        if (rawFrames instanceof List<?> frames && !frames.isEmpty()) {
            Object last = frames.get(frames.size() - 1);
            if (last != null) {
                long t = keyframeTimeField.getLong(last);
                if (t >= 0L) {
                    return t;
                }
            }
        }
        Object dur = durationMethod.invoke(varAnim);
        return dur instanceof Long d && d >= 0L ? d : 0L;
    }

    private void installHighRefreshRateHook(ClassLoader loader) {
        try {
            Class<?> rootClass = Class.forName(UIENGINE_FRAME_ROOT, false, loader);
            if (hooks.containsKey(rootClass)) {
                return;
            }
            Method setFps = GlassModule.exact(rootClass, "U0", long.class);
            frameIntervalField = GlassModule.field(rootClass, "x");
            frameRateField = GlassModule.field(rootClass, "d0");
            frameVarStoreField = GlassModule.field(rootClass, "c");
            Class<?> varStoreClass = Class.forName(UIENGINE_VAR_STORE, false, loader);
            frameVarPutMethod = GlassModule.exact(varStoreClass, "v", String.class, String.class);
            XposedBridge.hookMethod(setFps, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject == null || !(param.args[0] instanceof Long requested)) {
                        return;
                    }
                    frameRootRef = new WeakReference<>(param.thisObject);
                    if (requested > 0L) {
                        lastRequestedFps = Math.min(60L, requested);
                    }
                    if (requested >= 30L && highRefreshRateEnabled.getAsBoolean()) {
                        applyFrameRateToRoot(param.thisObject, resolveDisplayRefreshRate());
                    }
                }
            });
            hooks.put(rootClass, Boolean.TRUE);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    void applyHighRefreshRate() {
        main.post(() -> {
            Object root = frameRootRef.get();
            if (root == null) {
                return;
            }
            long target = highRefreshRateEnabled.getAsBoolean()
                    ? resolveDisplayRefreshRate()
                    : Math.max(30L, Math.min(60L, lastRequestedFps));
            applyFrameRateToRoot(root, target);
        });
    }

    private long resolveDisplayRefreshRate() {
        float hz = 60f;
        View view = engineContainerView.get();
        Display display = view != null ? view.getDisplay() : null;
        if (display == null && context != null) {
            try {
                display = context.getDisplay();
            } catch (RuntimeException ignored) {
            }
        }
        if (display != null) {
            hz = display.getRefreshRate();
        }
        return Math.max(60L, Math.min(144L, Math.round(hz)));
    }

    private void applyFrameRateToRoot(Object root, long fps) {
        if (root == null || fps <= 0L || frameIntervalField == null || frameRateField == null) {
            return;
        }
        try {
            long interval = Math.max(1L, 1000L / fps);
            frameIntervalField.setLong(root, interval);
            frameRateField.setLong(root, fps);
            if (frameVarStoreField != null && frameVarPutMethod != null) {
                Object store = frameVarStoreField.get(root);
                if (store != null) {
                    frameVarPutMethod.invoke(store, "frame_rate", String.valueOf(fps));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private void installDynamicVarHook(ClassLoader loader) {
        try {
            Class<?> varClass = Class.forName(UIENGINE_VAR, false, loader);
            if (hooks.containsKey(varClass)) {
                return;
            }
            Class<?> storeClass = Class.forName(UIENGINE_VAR_STORE, false, loader);
            Constructor<?> ctor = varClass.getDeclaredConstructor(storeClass, String.class);
            ctor.setAccessible(true);
            Method getter = varClass.getDeclaredMethod("f");
            getter.setAccessible(true);
            Method setter = varClass.getDeclaredMethod("q", String.class);
            setter.setAccessible(true);
            varGetter = getter;
            varSetter = setter;
            XC_MethodHook.Unhook hook = XposedBridge.hookMethod(ctor, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.thisObject != null
                            && param.args[1] instanceof String name
                            && TRACKED_VARS.contains(name)) {
                        synchronized (trackedVars) {
                            trackedVars.computeIfAbsent(name, ignored -> new WeakHashMap<>())
                                    .put(param.thisObject, Boolean.TRUE);
                            trackedVarNames.put(param.thisObject, name);
                        }
                        if (SCREEN_ID_VAR_NAME.equals(name)) {
                            main.removeCallbacks(reconcilePage);
                            main.post(reconcilePage);
                        }
                    }
                }
            });
            XposedBridge.hookMethod(getter, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    String name;
                    synchronized (trackedVars) {
                        name = trackedVarNames.get(param.thisObject);
                    }
                    if (name == null) {
                        return;
                    }
                    boolean forceZero = (SCREEN_ID_DIR_VAR_NAME.equals(name) && suppressNativePageFlip)
                            || (BUTTON_VISIBLE_VAR_NAME.equals(name) && isCustomPageActive())
                            || (CHARGE_STATE_VAR_NAME.equals(name) && !themeChargingEnabled.getAsBoolean());
                    if (!forceZero) {
                        return;
                    }
                    Object result = param.getResult();
                    if (result instanceof Double) {
                        param.setResult(0.0d);
                    } else if (result instanceof Float) {
                        param.setResult(0.0f);
                    } else if (result instanceof Integer) {
                        param.setResult(0);
                    }
                }
            });
            if (hook != null) {
                hooks.put(varClass, Boolean.TRUE);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private void installBlankTapHook(ClassLoader loader) {
        try {
            Class<?> engineView = Class.forName(ENGINE_VIEW, false, loader);
            if (hooks.containsKey(engineView)) {
                return;
            }
            Method dispatch = GlassModule.exact(engineView, "dispatchTouchEvent", MotionEvent.class);
            XC_MethodHook.Unhook hook = XposedBridge.hookMethod(dispatch, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.args[0] instanceof MotionEvent event)) {
                        return;
                    }
                    int action = event.getActionMasked();
                    boolean nativeOnly = shouldUseNativeLockWallpaper();
                    if (action == MotionEvent.ACTION_DOWN) {
                        // A second swipe can start before the previous 160 ms correction.
                        finishPendingFlip();
                        gestureGeneration++;
                        finishDrag(false);
                        suppressNativePageFlip = false;
                        trackingTap = false;
                        tapMoved = false;
                        trackingChargeTap = false;
                        chargeTapMoved = false;
                        trackingSwipe = false;
                        swipeMultiTouch = false;
                        if (event.getPointerCount() != 1) {
                            if (nativeOnly) param.setResult(Boolean.TRUE);
                            return;
                        }
                        if (themeChargingVisible.getAsBoolean()
                                || (themeChargingEnabled.getAsBoolean()
                                        && readTrackedVarInt(CHARGE_STATE_VAR_NAME, 0) != 0)) {
                            chargeTapDownX = event.getX();
                            chargeTapDownY = event.getY();
                            chargeTapDownTime = event.getEventTime();
                            trackingChargeTap = true;
                        }
                        if (shouldManageHorizontalSwipe()) {
                            swipeDownX = event.getX();
                            swipeDownY = event.getY();
                            trackingSwipe = true;
                        }
                        if (nativeOnly) {
                            // Unsynced system lockscreen page: consume touch so hidden UIEngine
                            // tap buttons never switch _bz, while still tracking horizontal swipes.
                            param.setResult(Boolean.TRUE);
                            return;
                        }
                        if (!isBlankTapAllowedForCurrentPage()) {
                            return;
                        }
                        if (readTrackedVarInt(NOTICE_DOWN_VAR_NAME, 0) != 0
                                || readTrackedVarInt(CHARGE_STATE_VAR_NAME, 0) != 0
                                || readTrackedVarInt(COUNT_DATE_SET_VAR_NAME, 0) != 0) {
                            return;
                        }
                        tapDownX = event.getX();
                        tapDownY = event.getY();
                        tapDownTime = event.getEventTime();
                        tapDownBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
                        tapDownScreenId = readTrackedVarInt(SCREEN_ID_VAR_NAME, -1);
                        trackingTap = true;
                    } else if (action == MotionEvent.ACTION_MOVE) {
                        if (event.getPointerCount() > 1) {
                            swipeMultiTouch = true;
                            trackingSwipe = false;
                        }
                        // Symmetric horizontal drag feedback on both theme pages and the system lockscreen page.
                        if (trackingSwipe && param.thisObject instanceof View host
                                && pageFade == null && ValueAnimator.areAnimatorsEnabled()) {
                            float signedDx = event.getX() - swipeDownX;
                            float dx = Math.abs(signedDx);
                            float dy = Math.abs(event.getY() - swipeDownY);
                            if (dx > TAP_SLOP_PX && dx > dy && host.getWidth() > 0) {
                                float nextAlpha = 1f - Math.min(0.55f, dx / (host.getWidth() * 0.6f));
                                if (isCustomPageActive()) {
                                    dragOnCustomPage = true;
                                    float maxDragTx = resolvePageSlideDistancePx(host) * 0.65f;
                                    float nextTx = Math.max(-maxDragTx, Math.min(maxDragTx, signedDx * 0.16f));
                                    if (Math.abs(nextAlpha - dragUiAlpha) > 0.005f
                                            || Math.abs(nextTx - dragSlidePx) > 0.5f) {
                                        dragUiAlpha = nextAlpha;
                                        dragSlidePx = nextTx;
                                        View clock = styleClockView.get();
                                        if (clock != null) {
                                            clock.setTransitionAlpha(dragUiAlpha);
                                            clock.setTranslationX(dragSlidePx);
                                        }
                                    }
                                } else if (enabled.getAsBoolean()) {
                                    dragOnCustomPage = false;
                                    if (Math.abs(nextAlpha - dragUiAlpha) > 0.005f) {
                                        dragUiAlpha = nextAlpha;
                                        refreshViews();
                                    }
                                }
                            } else if (dragUiAlpha < 0.999f || Math.abs(dragSlidePx) > 0.5f) {
                                finishDrag(false);
                            }
                        }
                        if (trackingChargeTap && (event.getPointerCount() > 1
                                || Math.abs(event.getX() - chargeTapDownX) > TAP_SLOP_PX
                                || Math.abs(event.getY() - chargeTapDownY) > TAP_SLOP_PX)) {
                            chargeTapMoved = true;
                        }
                        if (trackingTap && (event.getPointerCount() > 1
                                || Math.abs(event.getX() - tapDownX) > TAP_SLOP_PX
                                || Math.abs(event.getY() - tapDownY) > TAP_SLOP_PX)) {
                            tapMoved = true;
                        }
                        if (nativeOnly) {
                            param.setResult(Boolean.TRUE);
                        }
                    } else if (action == MotionEvent.ACTION_CANCEL
                            || action == MotionEvent.ACTION_POINTER_DOWN) {
                        finishDrag(true);
                        trackingTap = false;
                        trackingChargeTap = false;
                        chargeTapMoved = false;
                        trackingSwipe = false;
                        swipeMultiTouch = true;
                        if (nativeOnly) {
                            param.setResult(Boolean.TRUE);
                        }
                    } else if (action == MotionEvent.ACTION_UP) {
                        boolean wasChargeTap = trackingChargeTap && !chargeTapMoved;
                        trackingChargeTap = false;
                        chargeTapMoved = false;
                        if (wasChargeTap) {
                            long chargeDt = event.getEventTime() - chargeTapDownTime;
                            if (chargeDt >= 0L && chargeDt <= TAP_MAX_DURATION_MS
                                    && Math.abs(event.getX() - chargeTapDownX) <= TAP_SLOP_PX
                                    && Math.abs(event.getY() - chargeTapDownY) <= TAP_SLOP_PX) {
                                setTrackedVar(CHARGE_STATE_VAR_NAME, "0");
                                Runnable dismiss = onChargingTapDismiss;
                                if (dismiss != null) {
                                    dismiss.run();
                                }
                                trackingTap = false;
                                tapMoved = false;
                            }
                        }
                        boolean switchedToCustom = false;
                        suppressNativePageFlip = false;
                        boolean wasSwipe = trackingSwipe && !swipeMultiTouch;
                        trackingSwipe = false;
                        swipeMultiTouch = false;
                        // On the custom system lockscreen page, UIEngine's noticeDown/CountDateSet
                        // overlays are hidden; never let stale UIEngine state or charging block
                        // horizontal page switching.
                        boolean uiOverlayBlocking = !isCustomPageActive()
                                && (readTrackedVarInt(NOTICE_DOWN_VAR_NAME, 0) != 0
                                        || readTrackedVarInt(COUNT_DATE_SET_VAR_NAME, 0) != 0);
                        if (wasSwipe && shouldManageHorizontalSwipe() && !uiOverlayBlocking) {
                            float dx = event.getX() - swipeDownX;
                            float dy = event.getY() - swipeDownY;
                            if (Math.abs(dx) >= CYCLIC_SWIPE_MIN_DX_PX && Math.abs(dx) > Math.abs(dy)) {
                                int[] pages = activePages();
                                if (pages.length <= 1) {
                                    suppressNativePageFlip = true;
                                    setTrackedVar(SCREEN_ID_DIR_VAR_NAME, "0.0");
                                    enforceAllowedPage();
                                } else {
                                    int curScreenId = readTrackedVarInt(SCREEN_ID_VAR_NAME, 0);
                                    int currentPage = (curScreenId == 0 && isCustomPageActive())
                                            ? ThemePreferences.LOCK_PAGE_SYSTEM
                                            : (curScreenId == 1 ? ThemePreferences.LOCK_PAGE_CARD
                                                    : ThemePreferences.LOCK_PAGE_PORTRAIT);
                                    int idx = indexOfPage(pages, currentPage);
                                    if (idx < 0) {
                                        idx = 0;
                                    }
                                    boolean cyclic = cyclicSwipeEnabled.getAsBoolean();
                                    int nextIdx;
                                    if (dx < 0) {
                                        nextIdx = cyclic ? (idx + 1) % pages.length
                                                : Math.min(pages.length - 1, idx + 1);
                                    } else {
                                        nextIdx = cyclic ? (idx - 1 + pages.length) % pages.length
                                                : Math.max(0, idx - 1);
                                    }
                                    int nextPage = pages[nextIdx];
                                    int targetScreenId = nextPage == ThemePreferences.LOCK_PAGE_CARD ? 1 : 0;
                                    if (targetScreenId == curScreenId) {
                                        // Share portrait screen (mScreenId == 0) or clamp at boundary without replaying entrance animations.
                                        suppressNativePageFlip = true;
                                        setTrackedVar(SCREEN_ID_DIR_VAR_NAME, "0.0");
                                    } else {
                                        setTrackedVar(SCREEN_ID_DIR_VAR_NAME, "1.0");
                                    }
                                    boolean nextCustom = nextPage == ThemePreferences.LOCK_PAGE_SYSTEM;
                                    boolean wasCustom = isCustomPageActive();
                                    switchedToCustom = nextCustom != wasCustom;
                                    int swipeDir = dx < 0f ? -1 : 1;
                                    if (!switchedToCustom && !wasCustom && targetScreenId != curScreenId) {
                                        Bitmap outgoing = resolveOutgoingThemeWallpaper(curScreenId);
                                        lastRenderedScreenId = targetScreenId;
                                        startWallpaperCrossfade(curScreenId, targetScreenId, outgoing);
                                        notifyDisplayWallpaperChanged();
                                    }
                                    if (nativeOnly && !nextCustom && targetScreenId != curScreenId) {
                                        // Update underlying theme page while engine container is still alpha=0
                                        // so the reverse fade-in never flashes the wrong page first.
                                        lastRenderedScreenId = targetScreenId;
                                        setTrackedVar(SCREEN_ID_VAR_NAME, String.valueOf(targetScreenId));
                                        refreshViews();
                                        notifyDisplayWallpaperChanged();
                                    }
                                    setCustomPageActive(nextCustom, true, swipeDir);
                                    if (!nativeOnly) {
                                        // Theme XML toggles mScreenId from an UP trigger. Reconcile a
                                        // missed or late toggle once, never across a new gesture/engine.
                                        int generation = gestureGeneration;
                                        pendingFlip = () -> {
                                            pendingFlip = null;
                                            if (generation != gestureGeneration || !engineLoaded
                                                    || !lockScreenVisible.getAsBoolean() || bouncerActive.getAsBoolean()
                                                    || !shouldManageHorizontalSwipe()) return;
                                            int actual = readTrackedVarInt(SCREEN_ID_VAR_NAME, -1);
                                            if (actual >= 0 && actual != targetScreenId) {
                                                setTrackedVar(SCREEN_ID_VAR_NAME, String.valueOf(targetScreenId));
                                                refreshViews();
                                            }
                                        };
                                        main.postDelayed(pendingFlip, 160L);
                                    }
                                }
                            }
                        }
                        if (!switchedToCustom) {
                            finishDrag(true);
                        }
                        if (nativeOnly) {
                            param.setResult(Boolean.TRUE);
                        }
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View view)
                            || !(param.args[0] instanceof MotionEvent event)) {
                        return;
                    }
                    if (event.getActionMasked() != MotionEvent.ACTION_UP) {
                        return;
                    }
                    suppressNativePageFlip = false;
                    boolean wasTracking = trackingTap;
                    boolean moved = tapMoved;
                    trackingTap = false;
                    tapMoved = false;
                    if (!wasTracking || moved || !isBlankTapAllowedForCurrentPage()) {
                        return;
                    }
                    if (shouldUseNativeLockWallpaper()) {
                        return;
                    }
                    long duration = event.getEventTime() - tapDownTime;
                    if (duration < 0L || duration > TAP_MAX_DURATION_MS
                            || Math.abs(event.getX() - tapDownX) > TAP_SLOP_PX
                            || Math.abs(event.getY() - tapDownY) > TAP_SLOP_PX) {
                        return;
                    }
                    if (readTrackedVarInt(NOTICE_DOWN_VAR_NAME, 0) != 0
                            || readTrackedVarInt(CHARGE_STATE_VAR_NAME, 0) != 0
                            || readTrackedVarInt(COUNT_DATE_SET_VAR_NAME, 0) != 0) {
                        return;
                    }
                    int currentScreenId = readTrackedVarInt(SCREEN_ID_VAR_NAME, tapDownScreenId);
                    if (tapDownScreenId >= 0 && currentScreenId != tapDownScreenId) {
                        return;
                    }
                    int currentBz = readTrackedVarInt(WALLPAPER_VAR_NAME, tapDownBz);
                    // Native <Button> on mScreenId==0 already switched _bz during dispatchTouchEvent.
                    if (tapDownBz >= 0 && currentBz != tapDownBz) {
                        return;
                    }
                    float width = view.getWidth();
                    float height = view.getHeight();
                    if (width <= 0f || height <= 0f) {
                        return;
                    }
                    float scale = readTrackedVarFloat(SCALE_VAR_NAME, width / 1080f);
                    if (scale <= 0f) {
                        scale = width / 1080f;
                    }
                    if (isInteractiveHit(width, height, scale, currentScreenId, isCustomPageActive(),
                            event.getX(), event.getY())) {
                        return;
                    }
                    int baseBz = currentBz >= 0 ? currentBz : Math.max(0, portraitVariant.getAsInt());
                    int nextBz = (baseBz + 1) % 3;
                    setTrackedVar(WALLPAPER_VAR_NAME, String.valueOf(nextBz));
                    if (currentScreenId != 0) {
                        Context app = context;
                        if (app != null) {
                            pageWorker.execute(() -> {
                                try {
                                    Settings.Global.putInt(app.getContentResolver(), LockWallpaper.PORTRAIT_MIRROR, nextBz);
                                } catch (RuntimeException error) {
                                    XposedBridge.log(error);
                                }
                            });
                        }
                        refreshViews();
                    }
                }
            });
            if (hook != null) {
                hooks.put(engineView, Boolean.TRUE);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private void installCyclicSwipeHook(ClassLoader loader) {
        try {
            Class<?> pictorialButton = Class.forName(SUPPORT_PICTORIAL_BUTTON, false, loader);
            if (!hooks.containsKey(pictorialButton)) {
                Method onTouchUp = GlassModule.exact(pictorialButton, "onTouchUp", float.class, float.class);
                XC_MethodHook.Unhook hook = XposedBridge.hookMethod(onTouchUp, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (cyclicSwipeEnabled.getAsBoolean()) {
                            param.setResult(null);
                        }
                    }
                });
                if (hook != null) {
                    hooks.put(pictorialButton, Boolean.TRUE);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
        try {
            Class<?> refreshView = Class.forName(HORIZONTAL_SWIPE_REFRESH_VIEW, false, loader);
            if (!hooks.containsKey(refreshView)) {
                Method onTouch = GlassModule.exact(refreshView, "l", MotionEvent.class);
                XC_MethodHook.Unhook hook = XposedBridge.hookMethod(onTouch, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (cyclicSwipeEnabled.getAsBoolean()) {
                            param.setResult(null);
                        }
                    }
                });
                if (hook != null) {
                    hooks.put(refreshView, Boolean.TRUE);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private static boolean isInteractiveHit(float w, float h, float s, int screenId,
            boolean customPage, float x, float y) {
        // Bottom-left and bottom-right system shortcut corners on all lockscreen pages
        float cornerW = 220f * s;
        float cornerH = 190f * s;
        if (y >= h - cornerH && (x <= cornerW || x >= w - cornerW)) {
            return true;
        }
        if (customPage) {
            return false;
        }
        float ox = (w - 1080f * s) * 0.5f;
        float oy = (h - 2640f * s) * 0.5f;
        float pad = 12f * s;
        if (screenId == 0) {
            // Clock double-tap (_dt), left 3 app icons, bottom-right music controls
            return inRect(x, y, ox + 40f * s, oy + 415f * s, ox + 585f * s, oy + 615f * s, pad)
                    || inRect(x, y, ox + 63f * s, oy + 1033f * s, ox + 185f * s, oy + 1573f * s, pad)
                    || inRect(x, y, ox + 636f * s, oy + 2093f * s, ox + 1056f * s, oy + 2255f * s, pad);
        }
        if (screenId == 1) {
            // Right tag double-tap (_dt), calendar, WeChat/Theme icons, countdown, weather,
            // WeChat quick actions, NetEase Music card/icon, drink counter +/-
            return inRect(x, y, ox + 700f * s, oy + 805f * s, ox + 1010f * s, oy + 910f * s, pad)
                    || inRect(x, y, ox + 458f * s, oy + 907f * s, ox + 1000f * s, oy + 1095f * s, pad)
                    || inRect(x, y, ox + 578f * s, oy + 1207f * s, ox + 1024f * s, oy + 1405f * s, pad)
                    || inRect(x, y, ox + 227f * s, oy + 1376f * s, ox + 520f * s, oy + 1669f * s, pad)
                    || inRect(x, y, ox + 573f * s, oy + 1469f * s, ox + 1031f * s, oy + 1667f * s, pad)
                    || inRect(x, y, ox + 780f * s, oy + 1736f * s, ox + 1056f * s, oy + 1888f * s, pad)
                    || inRect(x, y, ox + 44f * s, oy + 1690f * s, ox + 490f * s, oy + 2202f * s, pad)
                    || inRect(x, y, ox + 787f * s, oy + 2123f * s, ox + 1002f * s, oy + 2203f * s, pad);
        }
        return false;
    }

    private static boolean inRect(float x, float y, float left, float top, float right, float bottom, float pad) {
        return x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad;
    }

    private static boolean isThemeUiOverlayPath(String path) {
        if (path == null) {
            return false;
        }
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (SECONDARY_BACKGROUND.equals(name)) {
            return false;
        }
        return path.startsWith("assets/") || path.contains("/assets/");
    }

    private void render(View view, String path, Bitmap original,
            XC_MethodHook.MethodHookParam param) {
        if (param.args[2] instanceof Rect bounds) depth.capture(view, path, original, bounds);
        if (isThemeUiOverlayPath(path)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            if (pageFade != null) {
                if (enabled.getAsBoolean()) {
                    Paint paint = param.args[3] instanceof Paint src ? new Paint(src) : new Paint();
                    paint.setAlpha(Math.round(paint.getAlpha() * containerFadeAlpha));
                    param.args[3] = paint;
                }
            } else if (isCustomPageActive()) {
                param.setResult(null);
                return;
            } else if (!dragOnCustomPage && dragUiAlpha < 0.999f) {
                Paint paint = param.args[3] instanceof Paint src ? new Paint(src) : new Paint();
                paint.setAlpha(Math.round(paint.getAlpha() * dragUiAlpha));
                param.args[3] = paint;
            }
        }
        if (WallpaperEffectRenderer.isLockSnowPath(path)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            if (!effectEnabled.getAsBoolean()) {
                return;
            }
            if (isWallpaperEffectSuppressedForSleep()) {
                param.setResult(null);
                return;
            }
            int activeLock = lockVariant.getAsInt();
            int activePortrait = portraitVariant.getAsInt();
            int effect = WallpaperEffectRenderer.resolveEffect(
                    wallpaperEffect.getAsInt(), activeLock, activePortrait);
            if (effect == WallpaperEffectRenderer.EFFECT_SNOW) {
                return;
            }
            param.setResult(null);
            if (param.args[0] instanceof Canvas canvas
                    && param.args[2] instanceof Rect bounds) {
                int paletteVariant = WallpaperEffectRenderer.resolvePaletteVariant(activeLock, activePortrait);
                effectRenderer.draw(canvas, bounds, effect, paletteVariant, activeLock == 3);
                view.postInvalidateOnAnimation();
            }
            return;
        }
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (MAIN_BG_LAYER_NAMES.contains(name)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            trackMainBgHierarchy(view);
            boolean screenChanged = lastRenderedScreenId != 0;
            if (lastRenderedScreenId == 1 && pageFade == null && !isCustomPageActive()
                    && wallpaperCrossfade == null) {
                startWallpaperCrossfade(1, 0, resolveOutgoingThemeWallpaper(1));
            }
            lastRenderedScreenId = 0;
            if (screenChanged) {
                notifyDisplayWallpaperChanged();
            }
            return;
        }
        if (MUSIC_DISC_ASSET.equals(name)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            if (effectEnabled.getAsBoolean()) {
                Bitmap disc = maybeBuildMusicDiscBitmap(original);
                if (disc != null && !disc.isRecycled()) {
                    param.args[1] = disc;
                }
            }
            return;
        }
        if (CARD_MUSIC_DISC_ASSET.equals(name)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            if (effectEnabled.getAsBoolean()) {
                if (enabled.getAsBoolean()) {
                    Bitmap cardDisc = maybeBuildCardMusicDiscBitmap(original);
                    if (cardDisc != null && !cardDisc.isRecycled()) {
                        param.args[1] = cardDisc;
                        return;
                    }
                }
                if (!phoneArtEnabled.getAsBoolean()) {
                    int width = original.getWidth();
                    int height = original.getHeight();
                    if (width > 0 && height > 0) {
                        Bitmap replacement = loadCardNoPhoneSprite(name, width, height);
                        if (replacement != null && !replacement.isRecycled()) {
                            param.args[1] = replacement;
                        }
                    }
                }
            }
            return;
        }
        if (CARD_NO_PHONE_ASSETS.containsKey(name)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            if (effectEnabled.getAsBoolean() && !phoneArtEnabled.getAsBoolean()) {
                int width = original.getWidth();
                int height = original.getHeight();
                if (width > 0 && height > 0) {
                    Bitmap replacement = loadCardNoPhoneSprite(name, width, height);
                    if (replacement != null && !replacement.isRecycled()) {
                        param.args[1] = replacement;
                    }
                }
            }
            return;
        }
        if (isStyledWidgetAsset(path, name)) {
            synchronized (this) { views.put(view, Boolean.TRUE); }
            Bitmap styled = maybeStyleWidgetBitmap(path, name, original);
            if (styled != null && styled != original && !styled.isRecycled()) {
                param.args[1] = styled;
            }
            return;
        }
        if (!SECONDARY_BACKGROUND.equals(name)) {
            return;
        }
        synchronized (this) { views.put(view, Boolean.TRUE); }
        trackEngineViewAncestor(view);
        if (syncedRaw != null) capturedCardWallpaper = original;
        boolean screenChanged = lastRenderedScreenId != 1;
        if (lastRenderedScreenId == 0 && pageFade == null && !isCustomPageActive()
                && wallpaperCrossfade == null) {
            startWallpaperCrossfade(0, 1, resolveOutgoingThemeWallpaper(0));
        }
        lastRenderedScreenId = 1;
        if (screenChanged) {
            notifyDisplayWallpaperChanged();
        }
        if (!enabled.getAsBoolean()) {
            lastCardWallpaperRef = new WeakReference<>(original);
            return;
        }
        int liveBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
        int variant = (liveBz >= 0 && liveBz < SYNC_ASSETS.length) ? liveBz : portraitVariant.getAsInt();
        if (variant < 0 || variant >= SYNC_ASSETS.length) {
            lastCardWallpaperRef = new WeakReference<>(original);
            return;
        }
        int width = original.getWidth();
        int height = original.getHeight();
        if (width <= 0 || height <= 0) {
            lastCardWallpaperRef = new WeakReference<>(original);
            return;
        }
        Bitmap replacement = loadSyncedBackground(variant, width, height);
        if (replacement != null && !replacement.isRecycled()) {
            param.args[1] = replacement;
            lastCardWallpaperRef = new WeakReference<>(replacement);
        } else {
            lastCardWallpaperRef = new WeakReference<>(original);
        }
    }

    private Bitmap resolveOutgoingThemeWallpaper(int fromScreenId) {
        if (fromScreenId == 0) {
            int liveBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
            int variant = (liveBz >= 0 && liveBz < SYNC_ASSETS.length) ? liveBz : portraitVariant.getAsInt();
            return cachedAsset(variant);
        }
        if (fromScreenId == 1) {
            Bitmap cardBg = lastCardWallpaperRef.get();
            if (cardBg != null && !cardBg.isRecycled()) {
                return cardBg;
            }
            if (enabled.getAsBoolean()) {
                int liveBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
                int variant = (liveBz >= 0 && liveBz < SYNC_ASSETS.length) ? liveBz : portraitVariant.getAsInt();
                return cachedAsset(variant);
            }
        }
        return null;
    }

    private void trackMainBgHierarchy(View bgImageView) {
        if (bgImageView.getParent() instanceof View bgGroup) {
            mainBgGroups.put(bgGroup, Boolean.TRUE);
            ensureMainBgGroupDrawChildHook();
        }
        trackEngineViewAncestor(bgImageView);
    }

    private void trackEngineViewAncestor(View view) {
        View existing = engineViewRef.get();
        if (existing != null && existing.isAttachedToWindow()) {
            return;
        }
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View p ? p : null) {
            if (ENGINE_VIEW.equals(cur.getClass().getName())) {
                engineViewRef = new WeakReference<>(cur);
                return;
            }
        }
    }

    private static boolean isStyledWidgetAsset(String path, String name) {
        return WIDGET_STYLE_PURE_ASSETS.contains(name)
                || WIDGET_STYLE_COMPOSITE_ASSETS.contains(name)
                || WIDGET_STYLE_NEUTRAL_RING_ASSETS.contains(name)
                || WIDGET_STYLE_SNOWFLAKE_ASSETS.contains(name)
                || (path != null && path.contains(WIDGET_STYLE_PROGRESS_DIR) && name.endsWith(".png"));
    }

    private Bitmap maybeStyleWidgetBitmap(String path, String name, Bitmap original) {
        if (!widgetStyleFollowEnabled.getAsBoolean()) {
            return original;
        }
        int style = widgetIconStyle.getAsInt();
        if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
            return original;
        }
        int ornament = style == ThemePreferences.ICON_STYLE_GRADIENT
                ? widgetOrnament.getAsInt()
                : ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        if (WIDGET_STYLE_SNOWFLAKE_ASSETS.contains(name)) {
            if (style != ThemePreferences.ICON_STYLE_GRADIENT
                    || ornament == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
                return original;
            }
            int w = original.getWidth();
            int h = original.getHeight();
            if (w <= 0 || h <= 0) {
                return original;
            }
            String cacheKey = "snow|" + path + "|" + System.identityHashCode(original)
                    + "|" + w + "x" + h + "|" + ornament;
            Bitmap cachedBmp = styledWidgetCache.get(cacheKey);
            if (cachedBmp != null && !cachedBmp.isRecycled()) {
                return cachedBmp;
            }
            Bitmap replaced = ThemeGradientOrnaments.replaceOnSingleSnowflakeSprite(original, ornament);
            if (replaced != null && replaced != original && !replaced.isRecycled()) {
                styledWidgetCache.put(cacheKey, replaced);
                return replaced;
            }
            return original;
        }
        int accent = style == ThemePreferences.ICON_STYLE_GRADIENT ? widgetAccent.getAsInt() : -1;
        if (style == ThemePreferences.ICON_STYLE_GRADIENT && accent < 0
                && ornament == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
            return original;
        }
        int w = original.getWidth();
        int h = original.getHeight();
        if (w <= 0 || h <= 0) {
            return original;
        }
        String cacheKey = path + "|" + System.identityHashCode(original) + "|" + w + "x" + h
                + "|" + style + "|" + accent + "|" + ornament;
        Bitmap cachedBmp = styledWidgetCache.get(cacheKey);
        if (cachedBmp != null && !cachedBmp.isRecycled()) {
            return cachedBmp;
        }
        boolean composite = WIDGET_STYLE_COMPOSITE_ASSETS.contains(name);
        boolean neutralRing = WIDGET_STYLE_NEUTRAL_RING_ASSETS.contains(name);
        Bitmap styled = GlobalIconStyle.styleLockWidgetBitmap(
                original, style, accent, ornament, composite, neutralRing);
        if (styled != null && styled != original && !styled.isRecycled()) {
            styledWidgetCache.put(cacheKey, styled);
            return styled;
        }
        return original;
    }

    private Bitmap maybeBuildMusicDiscBitmap(Bitmap original) {
        if (original == null || original.isRecycled()) {
            return null;
        }
        int w = original.getWidth();
        int h = original.getHeight();
        if (w <= 0 || h <= 0) {
            return null;
        }
        int activeLock = lockVariant.getAsInt();
        int liveBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
        int pVar = portraitVariant.getAsInt();
        if (pVar < 0 || pVar > 2) {
            pVar = 0;
        }
        boolean showPhone = phoneArtEnabled.getAsBoolean();
        boolean chibiFollow = activeLock == 3 && chibiFollowEnabled.getAsBoolean() && (pVar == 1 || pVar == 2);
        int variant;
        if (activeLock == 3) {
            variant = 3;
        } else if (liveBz >= 0 && liveBz < LockWallpaper.IMAGES.length) {
            variant = liveBz;
        } else if (activeLock >= 0 && activeLock < LockWallpaper.IMAGES.length) {
            variant = activeLock;
        } else {
            variant = pVar;
        }
        if (variant == 2 && showPhone && !chibiFollow) {
            return null;
        }
        String key = variant + "|" + (chibiFollow ? pVar : -1) + "|" + showPhone + "|" + w + "x" + h;
        Bitmap cachedDisc = musicDiscCache.get(key);
        if (cachedDisc != null && !cachedDisc.isRecycled()) {
            lastMusicDiscBitmap = cachedDisc;
            return cachedDisc;
        }
        Context app = context;
        if (app == null) {
            return null;
        }
        MusicDiscMask mask = extractMusicDiscMask(original, w, h);
        if (mask == null) {
            return null;
        }
        if (musicDiscInFlight.add(key)) {
            final int targetVariant = variant;
            final int targetFollow = pVar;
            final boolean targetChibiFollow = chibiFollow;
            final boolean targetShowPhone = showPhone;
            var batch = syncedRaw;
            final int density = original.getDensity();
            pageWorker.execute(() -> {
                try {
                    if (batch == null || batch != syncedRaw) return;
                    Bitmap built = composeMusicDiscBitmap(
                            app, targetVariant, targetFollow, targetChibiFollow, targetShowPhone, mask, density);
                    if (built != null && !built.isRecycled()) {
                        synchronized (LockPageBackgroundSync.this) {
                            if (batch != syncedRaw) return;
                            musicDiscCache.put(key, built);
                            lastMusicDiscBitmap = built;
                        }
                        main.post(this::refreshViews);
                    }
                } catch (Throwable error) {
                    XposedBridge.log(error);
                } finally {
                    musicDiscInFlight.remove(key);
                }
            });
        }
        Bitmap fallback = lastMusicDiscBitmap;
        return (fallback != null && !fallback.isRecycled()
                && fallback.getWidth() == w && fallback.getHeight() == h) ? fallback : null;
    }

    private Bitmap maybeBuildCardMusicDiscBitmap(Bitmap original) {
        if (original == null || original.isRecycled()) {
            return null;
        }
        int w = original.getWidth();
        int h = original.getHeight();
        if (w <= 0 || h <= 0) {
            return null;
        }
        int activeLock = lockVariant.getAsInt();
        int liveBz = readTrackedVarInt(WALLPAPER_VAR_NAME, -1);
        int pVar = portraitVariant.getAsInt();
        if (pVar < 0 || pVar > 2) {
            pVar = 0;
        }
        boolean showPhone = phoneArtEnabled.getAsBoolean();
        boolean chibiFollow = activeLock == 3 && chibiFollowEnabled.getAsBoolean() && (pVar == 1 || pVar == 2);
        int variant;
        if (liveBz >= 0 && liveBz < SYNC_ASSETS.length) {
            variant = liveBz;
        } else if (activeLock == 3) {
            variant = chibiFollow ? pVar : 3;
        } else if (activeLock >= 0 && activeLock < LockWallpaper.IMAGES.length) {
            variant = activeLock;
        } else {
            variant = pVar;
        }
        String key = "card|" + variant + "|" + (chibiFollow ? pVar : -1) + "|" + showPhone + "|" + w + "x" + h;
        Bitmap cachedDisc = cardMusicDiscCache.get(key);
        if (cachedDisc != null && !cachedDisc.isRecycled()) {
            lastCardMusicDiscBitmap = cachedDisc;
            return cachedDisc;
        }
        Context app = context;
        if (app == null) {
            return null;
        }
        MusicDiscMask mask = extractMusicDiscMask(original, w, h);
        if (mask == null) {
            return null;
        }
        if (cardMusicDiscInFlight.add(key)) {
            final int targetVariant = variant;
            final int targetFollow = pVar;
            final boolean targetChibiFollow = chibiFollow && targetVariant == 3;
            final boolean targetShowPhone = showPhone;
            var batch = syncedRaw;
            final int density = original.getDensity();
            pageWorker.execute(() -> {
                try {
                    if (batch == null || batch != syncedRaw) return;
                    Bitmap built = composeMusicDiscBitmap(
                            app, targetVariant, targetFollow, targetChibiFollow, targetShowPhone, mask, density);
                    if (built != null && !built.isRecycled()) {
                        synchronized (LockPageBackgroundSync.this) {
                            if (batch != syncedRaw) return;
                            cardMusicDiscCache.put(key, built);
                            lastCardMusicDiscBitmap = built;
                        }
                        main.post(this::refreshViews);
                    }
                } catch (Throwable error) {
                    XposedBridge.log(error);
                } finally {
                    cardMusicDiscInFlight.remove(key);
                }
            });
        }
        Bitmap fallback = lastCardMusicDiscBitmap;
        return (fallback != null && !fallback.isRecycled()
                && fallback.getWidth() == w && fallback.getHeight() == h) ? fallback : null;
    }

    private MusicDiscMask extractMusicDiscMask(Bitmap original, int w, int h) {
        String maskKey = w + "x" + h;
        synchronized (musicDiscMasks) {
            MusicDiscMask existing = musicDiscMasks.get(maskKey);
            if (existing != null) {
                return existing;
            }
        }
        Bitmap readable = original.getConfig() == Bitmap.Config.HARDWARE
                ? original.copy(Bitmap.Config.ARGB_8888, false) : original;
        if (readable == null || readable.isRecycled()) {
            return null;
        }
        try {
            int[] px = new int[w * h];
            readable.getPixels(px, 0, w, 0, 0, w, h);
            byte[] alpha = new byte[w * h];
            int minX = w, minY = h, maxX = -1, maxY = -1;
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    int a = (px[row + x] >>> 24) & 0xff;
                    alpha[row + x] = (byte) a;
                    if (a >= 128) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            if (maxX <= minX || maxY <= minY) {
                minX = 0; minY = 0; maxX = w - 1; maxY = h - 1;
            }
            MusicDiscMask created = new MusicDiscMask(w, h, minX, minY, maxX + 1, maxY + 1, alpha);
            synchronized (musicDiscMasks) {
                musicDiscMasks.put(maskKey, created);
            }
            return created;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return null;
        } finally {
            if (readable != original) {
                readable.recycle();
            }
        }
    }

    private static Bitmap loadPortraitSourceForDisc(
            Context app, int variant, int portraitVar, boolean chibiFollow, boolean showPhone) {
        if (chibiFollow && (portraitVar == 1 || portraitVar == 2)) {
            Bitmap followed = ChibiWallpaperFollow.build(app, portraitVar, false, showPhone);
            if (followed != null && !followed.isRecycled()) {
                return followed;
            }
        }
        int idx = (variant >= 0 && variant < LockWallpaper.IMAGES.length) ? variant : 0;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 1;
        opts.inScaled = false;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        if (showPhone) {
            Bitmap fromArchive = decodeZipPortrait(LockWallpaper.IMAGES[idx], opts);
            if (fromArchive != null) {
                return fromArchive;
            }
        }
        Bitmap fromAssets = loadModuleBitmapWithOptions(app, LockWallpaper.PORTRAIT_NO_PHONE[idx], opts);
        if (fromAssets != null) {
            return fromAssets;
        }
        return decodeZipPortrait(LockWallpaper.IMAGES[idx], opts);
    }

    private static Bitmap decodeZipPortrait(String entryName, BitmapFactory.Options opts) {
        File archive = LockWallpaper.archive();
        if (!archive.isFile() || !archive.canRead()) {
            return null;
        }
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry != null) {
                try (InputStream in = zip.getInputStream(entry)) {
                    return BitmapFactory.decodeStream(in, null, opts);
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return null;
    }

    private static Bitmap loadModuleBitmapWithOptions(Context app, String assetPath, BitmapFactory.Options opts) {
        if (app == null || assetPath == null) {
            return null;
        }
        try (InputStream in = GlassModule.openModuleAsset(app, assetPath)) {
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException error) {
            XposedBridge.log(error);
            return null;
        }
    }

    private static Bitmap composeMusicDiscBitmap(
            Context app, int variant, int portraitVar, boolean chibiFollow,
            boolean showPhone, MusicDiscMask mask, int density) {
        Bitmap src = loadPortraitSourceForDisc(app, variant, portraitVar, chibiFollow, showPhone);
        if (src == null || src.isRecycled()) {
            return null;
        }
        try {
            int sw = src.getWidth();
            int sh = src.getHeight();
            if (sw <= 0 || sh <= 0) {
                return null;
            }
            float cropRatio = variant == 3 ? 0.88f : 0.90f;
            float centerYRatio = variant == 3 ? 0.57f : 0.42f;
            int cropSize = Math.max(1, Math.min(sw, Math.min(sh, Math.round(sw * cropRatio))));
            int left = Math.max(0, Math.min(sw - cropSize, (sw - cropSize) / 2));
            int top = Math.max(0, Math.min(sh - cropSize, Math.round(sh * centerYRatio) - cropSize / 2));
            Rect srcRect = new Rect(left, top, left + cropSize, top + cropSize);

            int pad = 2;
            Rect dstRect = new Rect(
                    Math.max(0, mask.left - pad),
                    Math.max(0, mask.top - pad),
                    Math.min(mask.width, mask.right + pad),
                    Math.min(mask.height, mask.bottom + pad));
            Bitmap out = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888);
            if (density > 0) {
                out.setDensity(density);
            }
            Canvas canvas = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            canvas.drawBitmap(src, srcRect, dstRect, paint);

            // Subtle upper-left specular rim matching the original glossy badge disc.
            float cx = (mask.left + mask.right) * 0.5f;
            float cy = (mask.top + mask.bottom) * 0.5f;
            float radius = Math.min(mask.right - mask.left, mask.bottom - mask.top) * 0.5f;
            Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1.2f, radius * 0.032f));
            rimPaint.setColor(0x48ffffff);
            canvas.drawCircle(cx, cy, Math.max(1f, radius - rimPaint.getStrokeWidth() * 0.5f), rimPaint);

            int[] outPx = new int[mask.width * mask.height];
            out.getPixels(outPx, 0, mask.width, 0, 0, mask.width, mask.height);
            byte[] alpha = mask.alpha;
            for (int i = 0; i < outPx.length; i++) {
                int a = alpha[i] & 0xff;
                outPx[i] = a == 0 ? 0 : ((a << 24) | (outPx[i] & 0x00ffffff));
            }
            out.setPixels(outPx, 0, mask.width, 0, 0, mask.width, mask.height);
            return out;
        } finally {
            src.recycle();
        }
    }

    private synchronized Bitmap loadSyncedBackground(int variant, int targetWidth, int targetHeight) {
        Background key = new Background(variant, targetWidth, targetHeight);
        if (key.equals(cached) && cachedBitmap != null && !cachedBitmap.isRecycled()) return cachedBitmap;
        Bitmap raw = cachedAsset(variant);
        if (raw == null || raw.isRecycled()) return null;
        if (raw.getWidth() == targetWidth && raw.getHeight() == targetHeight) {
            cached = key;
            cachedBitmap = raw;
            return raw;
        }
        if (!key.equals(requested)) {
            requested = key;
            final Bitmap source = raw;
            pageWorker.execute(() -> {
                synchronized (LockPageBackgroundSync.this) {
                    if (requested != key) return;
                }
                Bitmap scaled = null;
                try {
                    if (!source.isRecycled()) {
                        scaled = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true);
                    }
                } catch (RuntimeException | OutOfMemoryError error) {
                    XposedBridge.log(error);
                }
                Bitmap result = scaled;
                main.post(() -> {
                    synchronized (LockPageBackgroundSync.this) {
                        if (requested != key || result == null) return;
                        cached = key;
                        cachedBitmap = result;
                    }
                    refreshViews();
                });
            });
        }
        // Return the unscaled synced asset immediately so the first frame never flashes the original bz_w.jpg.
        return raw;
    }

    private synchronized Bitmap loadCardNoPhoneSprite(String name, int targetWidth, int targetHeight) {
        if (!needNoPhone) return null;
        String key = name + ":" + targetWidth + "x" + targetHeight;
        Bitmap scaled = cardNoPhoneScaled.get(key);
        if (scaled != null && !scaled.isRecycled()) {
            return scaled;
        }
        Bitmap raw = cardNoPhoneRaw.get(name);
        if (raw == null || raw.isRecycled()) {
            Context app = context;
            String assetPath = CARD_NO_PHONE_ASSETS.get(name);
            if (app != null && assetPath != null && !key.equals(cardNoPhoneRequested.get(name))) {
                cardNoPhoneRequested.put(name, key);
                pageWorker.execute(() -> {
                    synchronized (LockPageBackgroundSync.this) {
                        if (cardNoPhoneRequested.get(name) != key) return;
                    }
                    Bitmap decoded = loadModuleBitmap(app, assetPath);
                    if (decoded == null) return;
                    Bitmap prepared = (decoded.getWidth() == targetWidth && decoded.getHeight() == targetHeight)
                            ? decoded
                            : Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true);
                    main.post(() -> {
                        synchronized (LockPageBackgroundSync.this) {
                            if (cardNoPhoneRequested.get(name) != key) return;
                            cardNoPhoneRaw.put(name, decoded);
                            if (prepared != null && !prepared.isRecycled()) {
                                cardNoPhoneScaled.put(key, prepared);
                            }
                        }
                        refreshViews();
                    });
                });
            }
            return null;
        }
        if (raw.getWidth() == targetWidth && raw.getHeight() == targetHeight) {
            cardNoPhoneScaled.put(key, raw);
            return raw;
        }
        if (!key.equals(cardNoPhoneRequested.get(name))) {
            cardNoPhoneRequested.put(name, key);
            final Bitmap source = raw;
            pageWorker.execute(() -> {
                synchronized (LockPageBackgroundSync.this) {
                    if (cardNoPhoneRequested.get(name) != key) return;
                }
                Bitmap resized = null;
                try {
                    if (!source.isRecycled()) {
                        resized = Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true);
                    }
                } catch (RuntimeException | OutOfMemoryError error) {
                    XposedBridge.log(error);
                }
                Bitmap result = resized;
                main.post(() -> {
                    synchronized (LockPageBackgroundSync.this) {
                        if (cardNoPhoneRequested.get(name) != key || result == null || result.isRecycled()) return;
                        cardNoPhoneScaled.put(key, result);
                    }
                    refreshViews();
                });
            });
        }
        return raw;
    }
}
