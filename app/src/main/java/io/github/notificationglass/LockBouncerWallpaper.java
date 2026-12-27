package io.github.notificationglass;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.service.wallpaper.WallpaperService;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class LockBouncerWallpaper {
    private static final String BLUR_MANAGER = "com.oplus.systemui.wallpaperblur.WallpaperBlurManager";
    private static final String SECURITY_CONTAINER = "com.android.keyguard.KeyguardSecurityContainer";
    private static final String NUMBER_KEY = "com.coui.appcompat.passworddial.key.PasswordDialKeyView";
    private static final String IMAGE_WALLPAPER_ENGINE = "com.android.systemui.wallpapers.ImageWallpaper$CanvasEngine";
    private final Supplier<LockWallpaper> wallpaper;
    private final BooleanSupplier bgSyncEnabled;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refreshBackgrounds;
    private final ThreadLocal<Boolean> readingWallpaper = new ThreadLocal<>();
    private volatile WeakReference<Object> manager = new WeakReference<>(null);
    private Method refreshManager;
    private Method getGaussian;
    private Method blur;
    private Bitmap lastSource;
    private Bitmap lastBlur;
    private int lastRadius;
    private WeakReference<View> autoScrim = new WeakReference<>(null);
    private int bouncerContainerId;
    private WeakReference<View> bouncerContainer = new WeakReference<>(null);
    private WeakReference<View> bouncerHost = new WeakReference<>(null);
    private boolean reportedContainerFrame;
    private WeakReference<Object> autoController = new WeakReference<>(null);
    private WeakReference<Object> scrimExtension = new WeakReference<>(null);
    private boolean reportedAutoFrame;
    private Object reportedSettledState;
    private final Paint bouncerDim = new Paint();
    private final Paint wallpaperPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect wallpaperCrop = new Rect();
    private final Rect securityBounds = new Rect();
    private final Rect keyBounds = new Rect();
    private final RectF keyArea = new RectF();
    private final Path keyPath = new Path();
    private final float[] keyCorners = new float[4];
    private final WeakHashMap<View, Boolean> numberKeys = new WeakHashMap<>();
    private RenderNode autoWallpaper;
    private Bitmap autoSource;
    private Bitmap securitySource;
    private Bitmap securityBlur;
    private int securityRadius;
    private final Object lockImageLock = new Object();
    private WeakReference<Object> lockImageEngine = new WeakReference<>(null);
    private final Object desktopImageLock = new Object();
    private WeakReference<Object> desktopImageEngine = new WeakReference<>(null);
    private String desktopCacheKey;
    private Bitmap desktopImageFrame;
    private String desktopColorsKey;
    private WallpaperColors desktopWallpaperColors;
    private volatile String lastNotifiedDesktopColorsKey;
    private int desktopImageWidth;
    private int desktopImageHeight;
    private int desktopImageDisplayWidth;
    private int desktopImageDisplayHeight;
    private boolean reportedDesktopImageFrame;
    private volatile boolean desktopRetryScheduled;
    private volatile Context appContext;
    private volatile BooleanSupplier desktopWallpaperEnabled = () -> false;
    private Field engineSurfaceHolder;
    private Field engineDrawnField;
    private Method onSurfaceRedrawNeeded;
    private Method engineDrawFrame;
    private Method engineReloadSurfaceSize;
    private Method engineGetFlags;
    private Method engineDisplayContext;
    private Method engineNotifyColorsChanged;
    private Bitmap lockImageSource;
    private Bitmap lockImageFrame;
    private volatile Bitmap panoramicAodSnapshot;
    private int lockImageWidth;
    private int lockImageHeight;
    private int lockImageDisplayWidth;
    private int lockImageDisplayHeight;
    private boolean reportedLockImageFrame;
    private volatile float lockProcessY = 1f;
    private volatile float panelDragProgress;
    private volatile float bouncerHiddenProgress;
    private volatile float frontScrimAmount;
    private volatile boolean bouncerDragActive;
    private volatile boolean autoScrimDrawn;
    private boolean drivingFrontScrim;
    private boolean keptAliveForBouncer;
    private boolean suppressNextReset;
    private volatile BooleanSupplier useNativeLockWallpaper = () -> false;
    private volatile Supplier<Bitmap> nativePresetWallpaper;
    private volatile Supplier<Bitmap> activeThemeWallpaper;
    private volatile Runnable onBouncerStateChanged;
    private Method setScrimViewAlpha;
    private Object keyguardState;
    private Object bouncerState;
    private Object scrimmedBouncerState;

    LockBouncerWallpaper(Supplier<LockWallpaper> wallpaper, BooleanSupplier bgSyncEnabled) {
        this.wallpaper = wallpaper;
        this.bgSyncEnabled = bgSyncEnabled;
        bouncerDim.setColor(0x33000000);
    }

    private boolean isBgSyncEnabled() {
        if (!bgSyncEnabled.getAsBoolean()) {
            return false;
        }
        LockWallpaper follow = wallpaper.get();
        return follow != null && follow.bouncerFollows();
    }

    void setUseNativeLockWallpaper(BooleanSupplier useNative) {
        this.useNativeLockWallpaper = useNative != null ? useNative : () -> false;
    }

    void setNativePresetWallpaper(Supplier<Bitmap> preset) {
        this.nativePresetWallpaper = preset;
    }

    void setActiveThemeWallpaper(Supplier<Bitmap> activeTheme) {
        this.activeThemeWallpaper = activeTheme;
    }

    void setDesktopWallpaperEnabled(BooleanSupplier enabled) {
        this.desktopWallpaperEnabled = enabled != null ? enabled : () -> false;
    }

    void setPanoramicAodSnapshot(Bitmap snapshot) {
        synchronized (lockImageLock) {
            if (panoramicAodSnapshot == snapshot) {
                return;
            }
            panoramicAodSnapshot = snapshot;
            lockImageSource = null;
            lockImageFrame = null;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            refreshLockImageEngine();
        } else {
            main.post(this::refreshLockImageEngine);
        }
    }

    void releaseCachedFrame() {
        synchronized (lockImageLock) {
            lockImageSource = null;
            lockImageFrame = null;
        }
    }

    void clearPanoramicAodSnapshot() {
        boolean changed;
        synchronized (lockImageLock) {
            changed = panoramicAodSnapshot != null;
            if (changed) {
                panoramicAodSnapshot = null;
                lockImageSource = null;
                lockImageFrame = null;
            }
        }
        if (changed) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                refreshLockImageEngine();
            } else {
                main.post(this::refreshLockImageEngine);
            }
        }
    }

    void setOnBouncerStateChanged(Runnable listener) {
        this.onBouncerStateChanged = listener;
    }

    boolean isBouncerShowingOrDragging() {
        return bouncerDragActive || keptAliveForBouncer || frontScrimAmount > 0.05f;
    }

    private void notifyBouncerStateChanged() {
        Runnable listener = onBouncerStateChanged;
        if (listener != null) {
            listener.run();
        }
    }

    void initialize(Context context) {
        Context app = context.getApplicationContext();
        appContext = app != null ? app : context;
        bouncerContainerId = context.getResources()
                .getIdentifier("keyguard_bouncer_container", "id", "com.android.systemui");
    }

    void installContainer(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> security = GlassModule.load(loader, SECURITY_CONTAINER);
        Method drawChildren = GlassModule.exact(security, "dispatchDraw", Canvas.class);
        GlassModule.addHook(hooks, drawChildren, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (bouncerContainerId == 0 || !(view.getParent() instanceof View host)
                        || host.getId() != bouncerContainerId || !view.isShown()) {
                    return;
                }
                // This runs above the security container's own background and below its recreated controls.
                if (view != bouncerContainer.get()) {
                    bouncerContainer = new WeakReference<>(view);
                    reportedContainerFrame = false;
                }
                if (host != bouncerHost.get()) {
                    bouncerHost = new WeakReference<>(host);
                }
                if (!isBgSyncEnabled() || isAutoScrimActive() || view.getAlpha() <= 0.001f) {
                    return;
                }
                if (!drawBouncerBackdrop((Canvas) param.args[0], view)) {
                    return;
                }
                if (!reportedContainerFrame) {
                    reportedContainerFrame = true;
                    LockWallpaper follow = wallpaper.get();
                    Log.i("NotificationGlass", "Bouncer security wallpaper drawn, variant="
                            + (follow == null ? -1 : follow.bannerArtVariant()) + ", size="
                            + securityBounds.width() + "x" + securityBounds.height());
                }
            }
        });
    }

    void installNumericKeys(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> numberKey = GlassModule.load(loader, NUMBER_KEY);
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        GlassModule.addHook(hooks, drawBackground, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (bouncerContainerId != 0 && view.getId() == bouncerContainerId && view.isShown()) {
                    if (view != bouncerHost.get()) {
                        bouncerHost = new WeakReference<>(view);
                    }
                    if (!isBgSyncEnabled()) {
                        return;
                    }
                    View container = bouncerContainer.get();
                    if (isAutoScrimActive() || (autoScrim.get() != null
                            && (container == null || container.getAlpha() <= 0.001f))) {
                        param.setResult(null);
                        return;
                    }
                    boolean containerFading = container != null && container.isShown()
                            && container.getAlpha() < 0.99f;
                    if (!containerFading
                            && drawBouncerBackdrop((Canvas) param.args[0], view)) {
                        param.setResult(null);
                    }
                    return;
                }
                if (!numberKey.isInstance(view)) {
                    return;
                }
                if (!isBgSyncEnabled() || !insideBouncer(view)
                        || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                if (numberKeys.putIfAbsent(view, Boolean.TRUE) == null) {
                    Log.i("NotificationGlass", "Bouncer numeric key glass, view="
                            + Integer.toHexString(System.identityHashCode(view)));
                }
                keyBounds.set(0, 0, view.getWidth(), view.getHeight());
                keyArea.set(keyBounds);
                float radius = Math.min(keyBounds.width(), keyBounds.height()) * .5f;
                keyPath.rewind();
                keyPath.addRoundRect(keyArea, radius, radius, Path.Direction.CW);
                LiquidGlass.setUniformRadius(keyCorners, radius);
                LiquidGlass.drawSpecularOverlay((Canvas) param.args[0], view, keyBounds, keyCorners,
                        keyPath, true, false, 255, 0x2c101826);
                param.setResult(null);
            }
        });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw",
                Canvas.class, ViewGroup.class, long.class));
    }

    private boolean insideBouncer(View key) {
        if (bouncerContainerId == 0 || !key.isShown()) {
            return false;
        }
        for (ViewParent parent = key.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view.getId() == bouncerContainerId) {
                return true;
            }
        }
        return false;
    }

    private Bitmap drawBouncerSource() {
        if (useNativeLockWallpaper.getAsBoolean()) {
            Supplier<Bitmap> preset = nativePresetWallpaper;
            Bitmap nativeBitmap = preset == null ? null : preset.get();
            return nativeBitmap != null && !nativeBitmap.isRecycled() ? nativeBitmap : null;
        }
        Supplier<Bitmap> active = activeThemeWallpaper;
        Bitmap pageBitmap = active == null ? null : active.get();
        if (pageBitmap != null && !pageBitmap.isRecycled()) {
            return pageBitmap;
        }
        LockWallpaper follow = wallpaper.get();
        return follow == null ? null : follow.bouncerSource();
    }

    private boolean drawBouncerBackdrop(Canvas canvas, View view) {
        Bitmap image = drawBouncerSource();
        securityBounds.set(0, 0, view.getWidth(), view.getHeight());
        if (image == null || image.isRecycled() || securityBounds.isEmpty()) {
            return false;
        }
        Bitmap replacement = securityBlur(image, view);
        if (replacement != null && (canvas.isHardwareAccelerated()
                || replacement.getConfig() != Bitmap.Config.HARDWARE)) {
            centerCrop(replacement, securityBounds.width(), securityBounds.height(), wallpaperCrop);
            canvas.drawBitmap(replacement, wallpaperCrop, securityBounds, wallpaperPaint);
            bouncerDim.setAlpha(0x33);
            canvas.drawRect(securityBounds, bouncerDim);
            return true;
        }
        return drawThemedBackground(canvas, securityBounds, view, 1f);
    }

    private Bitmap securityBlur(Bitmap image, View view) {
        if (getGaussian == null || blur == null) {
            return null;
        }
        float scale = Math.max((float) view.getWidth() / image.getWidth(),
                (float) view.getHeight() / image.getHeight());
        int radius = Math.max(1, Math.round(14f * view.getResources().getDisplayMetrics().density / scale));
        if (image != securitySource || radius != securityRadius
                || securityBlur != null && securityBlur.isRecycled()) {
            securitySource = image;
            securityRadius = radius;
            securityBlur = null;
            try {
                Bitmap bitmap = blurred(image, radius);
                if (bitmap != null && !bitmap.isRecycled()) {
                    securityBlur = bitmap.copy(Bitmap.Config.ARGB_8888, false);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }
        return securityBlur;
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> managerClass = GlassModule.load(loader, BLUR_MANAGER);
        Class<?> worker = GlassModule.load(loader,
                BLUR_MANAGER + "$refreshCurrentWallpaperBlurDrawable$1$blurBitmap$1");
        Class<?> wallpaperManager = GlassModule.load(loader, "android.app.OplusWallpaperManager");
        Class<?> gaussian = GlassModule.load(loader, "com.oplus.launcher.graphic.GaussianBlur");
        refreshManager = BlurRefreshCompat.resolveRefreshMethod(managerClass);
        Method suspend = GlassModule.exact(worker, "invokeSuspend", Object.class);
        Method read = GlassModule.exact(wallpaperManager, "getBlurWallpaperBitmap", Context.class, int.class);
        getGaussian = GlassModule.exact(gaussian, "getInstance");
        blur = GlassModule.exact(gaussian, "generateGaussianBitmap",
                Bitmap.class, int.class, float.class, boolean.class);

        try {
            Field instanceField = managerClass.getDeclaredField("INSTANCE");
            instanceField.setAccessible(true);
            Object existing = instanceField.get(null);
            if (existing != null) {
                manager = new WeakReference<>(existing);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Fall back to constructor and method hooks.
        }
        hooks.addAll(XposedBridge.hookAllConstructors(managerClass, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.thisObject != null) {
                    manager = new WeakReference<>(param.thisObject);
                }
            }
        }));
        GlassModule.addHook(hooks, refreshManager, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                manager = new WeakReference<>(param.thisObject);
            }
        });
        GlassModule.addHook(hooks, suspend, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                readingWallpaper.set(true);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                readingWallpaper.remove();
            }
        });
        GlassModule.addHook(hooks, read, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                boolean insideBlurManager = Boolean.TRUE.equals(readingWallpaper.get());
                if (isBgSyncEnabled() && !useNativeLockWallpaper.getAsBoolean()) {
                    LockWallpaper source = wallpaper.get();
                    if (source != null && source.isThemedLockScreenActive()
                            && param.args[1] instanceof Integer radius && radius > 0) {
                        try {
                            Bitmap replacement = blurred(drawBouncerSource(), radius);
                            if (replacement != null) {
                                param.setResult(replacement);
                                return;
                            }
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                    if (insideBlurManager) {
                        return;
                    }
                }
                if (!insideBlurManager) {
                    return;
                }
                if (param.args[0] instanceof Context ctx
                        && param.args[1] instanceof Integer radius && radius > 0) {
                    Bitmap nativeLock = null;
                    Bitmap sourceBitmap = null;
                    if (useNativeLockWallpaper.getAsBoolean()) {
                        Supplier<Bitmap> preset = nativePresetWallpaper;
                        sourceBitmap = preset == null ? null : preset.get();
                    }
                    if (sourceBitmap == null || sourceBitmap.isRecycled()) {
                        nativeLock = readNativeLockWallpaper(ctx);
                        sourceBitmap = nativeLock;
                    }
                    if (sourceBitmap != null && !sourceBitmap.isRecycled()) {
                        try {
                            Bitmap replacement = blurred(sourceBitmap, radius);
                            if (replacement != null) {
                                param.setResult(replacement);
                            }
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        } finally {
                            if (nativeLock != null && !nativeLock.isRecycled()) {
                                nativeLock.recycle();
                            }
                        }
                    }
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(suspend);
    }

    void installAutoBlur(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        String phone = "com.android.systemui.statusbar.phone.";
        Class<?> controller = GlassModule.load(loader, phone + "ScrimController");
        Class<?> callback = GlassModule.load(loader, phone + "ScrimController$Callback");
        Class<?> states = GlassModule.load(loader, phone + "ScrimState");
        Class<?> extension = GlassModule.load(loader, "com.oplus.systemui.statusbar.phone.ScrimControllerExImp");
        Class<?> extensionBase = GlassModule.load(loader, phone + "ScrimControllerEx");
        Class<?> blurState = GlassModule.load(loader, "com.oplus.systemui.statusbar.phone.ScrimBlurStateUtilsExImpl");
        Class<?> scrim = GlassModule.load(loader, "com.android.systemui.scrim.ScrimView");
        Method getController = GlassModule.exact(extensionBase, "getScrimController");
        Field entering = GlassModule.field(extension, "isEnteringBouncer");
        Method front = GlassModule.exact(controller, "getScrimInFront");
        Method state = GlassModule.exact(controller, "getState");
        Method qsExpansion = GlassModule.exact(controller, "getQsExpansion");
        Method setRawPanelExpansion = GlassModule.exact(controller, "setRawPanelExpansionFraction", float.class);
        Method setBouncerHidden = GlassModule.exact(controller, "setBouncerHiddenFraction", float.class);
        Method drawable = GlassModule.exact(scrim, "getDrawable");
        setScrimViewAlpha = GlassModule.exact(scrim, "setViewAlpha", float.class);
        Object bouncer = states.getField("BOUNCER").get(null);
        Object scrimmedBouncer = states.getField("BOUNCER_SCRIMMED").get(null);
        Object keyguard = states.getField("KEYGUARD").get(null);
        keyguardState = keyguard;
        bouncerState = bouncer;
        scrimmedBouncerState = scrimmedBouncer;
        Method transition = GlassModule.exact(controller, "internalTransitionTo", callback, states);
        Method applyBlur = GlassModule.exact(extension, "handleGaussBlur", states, boolean.class, float.class);
        Method showBehind = GlassModule.exact(extension, "showBehindScrim$default", extension, float.class);
        Method setAmount = GlassModule.exact(blurState, "setFrontScrimBlurAmount", float.class, String.class);

        GlassModule.addHook(hooks, setRawPanelExpansion, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!isBgSyncEnabled()) {
                    clearGestureState();
                    return;
                }
                Object active = param.thisObject;
                if (active == null || !(param.args[0] instanceof Float raw) || Float.isNaN(raw)) {
                    return;
                }
                if (front.invoke(active) instanceof View frontView) {
                    attachAutoScrim(active, frontView);
                }
                Object current = state.invoke(active);
                float qs = qsExpansion.invoke(active) instanceof Float q ? q : 0f;
                if (qs > 0.001f || (current != keyguard && !isBouncer(current, bouncer, scrimmedBouncer))) {
                    panelDragProgress = 0f;
                } else {
                    panelDragProgress = clamp01(1f - clamp01(raw));
                }
                syncFrontScrimFromGesture(active, current, qs);
            }
        });
        GlassModule.addHook(hooks, setBouncerHidden, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!isBgSyncEnabled()) {
                    clearGestureState();
                    return;
                }
                Object active = param.thisObject;
                if (active == null || !(param.args[0] instanceof Float hidden) || Float.isNaN(hidden)) {
                    return;
                }
                if (front.invoke(active) instanceof View frontView) {
                    attachAutoScrim(active, frontView);
                }
                Object current = state.invoke(active);
                float qs = qsExpansion.invoke(active) instanceof Float q ? q : 0f;
                if (qs > 0.001f || (current != keyguard && !isBouncer(current, bouncer, scrimmedBouncer))) {
                    bouncerHiddenProgress = 0f;
                } else {
                    bouncerHiddenProgress = clamp01(1f - clamp01(hidden));
                }
                syncFrontScrimFromGesture(active, current, qs);
            }
        });
        GlassModule.addHook(hooks, applyBlur, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                scrimExtension = new WeakReference<>(param.thisObject);
                Object active = getController.invoke(param.thisObject);
                View frontView = active != null && front.invoke(active) instanceof View fv ? fv : null;
                if (frontView != null) {
                    attachAutoScrim(active, frontView);
                }
            }
        });
        GlassModule.addHook(hooks, setAmount, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                float amount = param.args[0] instanceof Float f ? clamp01(f) : 0f;
                String reason = String.valueOf(param.args[1]);
                Object owner = scrimExtension.get();
                Object active = owner == null ? null : getController.invoke(owner);
                View frontView = active != null && front.invoke(active) instanceof View fv ? fv : null;
                if (frontView != null) {
                    attachAutoScrim(active, frontView);
                }
                boolean wasActive = isBouncerShowingOrDragging();
                frontScrimAmount = amount;
                if (wasActive != isBouncerShowingOrDragging()) notifyBouncerStateChanged();
                if (isBgSyncEnabled() && bouncerDragActive
                        && !"clearFrontScrimWhenUnlock".equals(reason)) {
                    float dragAlpha = bouncerGestureProgress();
                    if (amount < dragAlpha) {
                        if (frontView != null) {
                            applyFrontScrimAlpha(frontView, dragAlpha);
                        }
                        param.setResult(null);
                        return;
                    }
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View frontView = autoScrim.get();
                if (isBgSyncEnabled() && frontView != null
                        && frontView.getAlpha() > 0.001f && !autoScrimDrawn) {
                    frontView.invalidate();
                }
            }
        });
        GlassModule.addHook(hooks, showBehind, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!isBgSyncEnabled()) {
                    return;
                }
                Object owner = param.args[0];
                if (owner == null || !(param.args[1] instanceof Float requested)) {
                    return;
                }
                Object active = getController.invoke(owner);
                Object current = active == null ? null : state.invoke(active);
                boolean dragging = entering.getBoolean(owner);
                if (!dragging && current != keyguard && !isBouncer(current, bouncer, scrimmedBouncer)) {
                    return;
                }
                float dragProgress = bouncerGestureProgress();
                float smooth = Math.max(dragProgress, frontScrimAmount);
                if (isBouncer(current, bouncer, scrimmedBouncer) && !dragging && dragProgress >= 0.98f) {
                    smooth = 1f;
                }
                if (requested > smooth) {
                    param.args[1] = smooth;
                }
            }
        });
        GlassModule.addHook(hooks, transition, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (front.invoke(param.thisObject) instanceof View view) {
                    attachAutoScrim(param.thisObject, view);
                }
                Object nextState = param.args[1];
                if (nextState != keyguard && !isBouncer(nextState, bouncer, scrimmedBouncer)) {
                    boolean wasActive = isBouncerShowingOrDragging();
                    panelDragProgress = 0f;
                    bouncerHiddenProgress = 0f;
                    bouncerDragActive = false;
                    drivingFrontScrim = false;
                    if (wasActive != isBouncerShowingOrDragging()) {
                        notifyBouncerStateChanged();
                    }
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(scrim, "onDraw", Canvas.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(param.thisObject instanceof View view)
                        || !(param.args[0] instanceof Canvas canvas) || !canvas.isHardwareAccelerated()) {
                    return;
                }
                if (view != autoScrim.get()) {
                    return;
                }
                if (!isBgSyncEnabled()) {
                    autoScrimDrawn = false;
                    return;
                }
                Object active = autoController.get();
                Object owner = scrimExtension.get();
                boolean dragging = owner != null && entering.getBoolean(owner);
                Object current = active == null ? null : state.invoke(active);
                boolean bouncerContext = dragging || bouncerDragActive || current == keyguard
                        || isBouncer(current, bouncer, scrimmedBouncer);
                if (!bouncerContext) {
                    return;
                }
                if (view.getAlpha() <= 0.001f) {
                    autoScrimDrawn = false;
                    param.setResult(null);
                    return;
                }
                Object stock = drawable.invoke(view);
                if (!(stock instanceof Drawable background)) {
                    autoScrimDrawn = false;
                    param.setResult(null);
                    return;
                }
                if (background.getAlpha() <= 0 && !bouncerDragActive) {
                    autoScrimDrawn = false;
                    param.setResult(null);
                    return;
                }
                if (drawAutoBackground(canvas, background, view)) {
                    autoScrimDrawn = true;
                    param.setResult(null);
                    if (!reportedAutoFrame) {
                        reportedAutoFrame = true;
                        Log.i("NotificationGlass", "Bouncer wallpaper first frame, dragging=" + dragging
                                + ", state=" + current);
                    }
                    if (!dragging && isBouncer(current, bouncer, scrimmedBouncer)
                            && current != reportedSettledState) {
                        reportedSettledState = current;
                        Log.i("NotificationGlass", "Bouncer wallpaper settled, state=" + current);
                    }
                } else {
                    autoScrimDrawn = false;
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(applyBlur);
        GlassModule.deoptimizeIfAvailable(setRawPanelExpansion);
        GlassModule.deoptimizeIfAvailable(setBouncerHidden);
    }

    void installKeyguardEngineTransition(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> engineCtrl = GlassModule.load(loader,
                "com.oplus.systemui.keyguard.wallpaper.uiengine.KeyguardEngineContainerController");
        Class<?> kgdCtrlClass = GlassModule.load(loader, "com.android.keyguard.base.OplusKeyguardCtrl");
        Field processYField = GlassModule.field(engineCtrl, "mCurrentProcessY");
        Field bouncerShowField = GlassModule.field(engineCtrl, "mBouncerShow");
        Field qsExpandedField = GlassModule.field(engineCtrl, "mIsQsExpanded");
        Field containerField = GlassModule.field(engineCtrl, "mKeyguardEngineContainer");
        Field keyguardCtrlField = GlassModule.field(engineCtrl, "mOplusKeyguard");
        Method isNeedShow = GlassModule.exact(engineCtrl, "isNeedShow$2");
        Method setProcessY = GlassModule.exact(engineCtrl, "setProcessY", float.class);
        Method setVisibility = GlassModule.exact(engineCtrl, "setVisibility", int.class);
        Method onVisibilityChange = GlassModule.exact(engineCtrl, "onVisibilityChange$1", boolean.class);
        Method showOrHide = GlassModule.exact(engineCtrl, "showOrHideOplusKeyguard$1");
        Method showKgd = GlassModule.exact(kgdCtrlClass, "show");
        Method hideKgd = GlassModule.exact(kgdCtrlClass, "hide");

        GlassModule.addHook(hooks, setVisibility, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object ctrl = param.thisObject;
                if (ctrl == null || !(param.args[0] instanceof Integer reqVis) || reqVis == View.VISIBLE) {
                    return;
                }
                if (!isBgSyncEnabled()) {
                    keptAliveForBouncer = false;
                    suppressNextReset = false;
                    return;
                }
                boolean bouncerShown = bouncerShowField.getBoolean(ctrl);
                if (!qsExpandedField.getBoolean(ctrl)
                        && (isBouncerTransitionHolding(bouncerShown, lockProcessY)
                                || (bouncerShown && wouldShowAtRest(ctrl, processYField,
                                        bouncerShowField, isNeedShow)))) {
                    param.args[0] = View.VISIBLE;
                }
            }
        });

        GlassModule.addHook(hooks, onVisibilityChange, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object ctrl = param.thisObject;
                if (ctrl == null || !(param.args[0] instanceof Boolean show)) {
                    return;
                }
                if (!isBgSyncEnabled()) {
                    keptAliveForBouncer = false;
                    suppressNextReset = false;
                    return;
                }
                if (show) {
                    if (suppressNextReset || keptAliveForBouncer) {
                        suppressNextReset = false;
                        param.setResult(null);
                    }
                    return;
                }
                boolean bouncerShown = bouncerShowField.getBoolean(ctrl);
                if (!qsExpandedField.getBoolean(ctrl)
                        && (isBouncerTransitionHolding(bouncerShown, lockProcessY)
                                || (bouncerShown && wouldShowAtRest(ctrl, processYField,
                                        bouncerShowField, isNeedShow)))) {
                    param.setResult(null);
                }
            }
        });

        GlassModule.addHook(hooks, setProcessY, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object ctrl = param.thisObject;
                if (ctrl == null) {
                    return;
                }
                float argPy = param.args[0] instanceof Float f ? f : processYField.getFloat(ctrl);
                float py = clamp01(argPy);
                lockProcessY = py;
                boolean bouncerShown = bouncerShowField.getBoolean(ctrl);
                boolean qsExpanded = qsExpandedField.getBoolean(ctrl);
                boolean follows = isBgSyncEnabled();
                if (!(containerField.get(ctrl) instanceof View container)) {
                    return;
                }
                if (useNativeLockWallpaper.getAsBoolean()) {
                    container.animate().cancel();
                    if (container.getAlpha() > 0.001f) {
                        container.setAlpha(0f);
                    }
                }
                if (!follows || qsExpanded || keyguardCtrlField.get(ctrl) == null
                        || (!bouncerShown && !bouncerDragActive && !keptAliveForBouncer)) {
                    return;
                }
                if (isBouncerTransitionHolding(bouncerShown, py)) {
                    container.animate().cancel();
                    if (container.getVisibility() != View.VISIBLE && keyguardCtrlField.get(ctrl) != null) {
                        setVisibility.invoke(ctrl, View.VISIBLE);
                    }
                    container.setAlpha(useNativeLockWallpaper.getAsBoolean() ? 0f : 1f);
                } else if (bouncerDragActive && bouncerGestureProgress() >= 0.98f && py <= 0.02f) {
                    container.animate().cancel();
                    container.setAlpha(0f);
                    if (wouldShowAtRest(ctrl, processYField, bouncerShowField, isNeedShow)) {
                        keptAliveForBouncer = true;
                    } else if (container.getVisibility() == View.VISIBLE) {
                        container.setVisibility(View.GONE);
                    }
                } else if (!bouncerShown && !bouncerDragActive) {
                    container.animate().cancel();
                    if (container.getVisibility() != View.VISIBLE && (boolean) isNeedShow.invoke(ctrl)) {
                        container.setVisibility(View.VISIBLE);
                    }
                    container.setAlpha(useNativeLockWallpaper.getAsBoolean() ? 0f : 1f);
                }
            }
        });

        GlassModule.addHook(hooks, showOrHide, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object ctrl = param.thisObject;
                if (ctrl == null) {
                    return;
                }
                Object kgd = keyguardCtrlField.get(ctrl);
                if (kgd == null || !(containerField.get(ctrl) instanceof View container)) {
                    return;
                }
                boolean nativeLockPage = useNativeLockWallpaper.getAsBoolean();
                if (nativeLockPage) {
                    container.animate().cancel();
                    if (container.getAlpha() > 0.001f) {
                        container.setAlpha(0f);
                    }
                }
                if (!isBgSyncEnabled()) {
                    keptAliveForBouncer = false;
                    suppressNextReset = false;
                    return;
                }
                // Preserve the native show/hide and OneShot path outside a bouncer transition.
                if (!bouncerShowField.getBoolean(ctrl) && !bouncerDragActive && !keptAliveForBouncer
                        && !nativeLockPage) {
                    return;
                }
                boolean needShow = (boolean) isNeedShow.invoke(ctrl);
                float py = clamp01(Math.min(lockProcessY, processYField.getFloat(ctrl)));
                boolean bouncerShown = bouncerShowField.getBoolean(ctrl);
                boolean qsExpanded = qsExpandedField.getBoolean(ctrl);
                float restAlpha = nativeLockPage ? 0f : 1f;
                if (needShow) {
                    boolean wasKeptAlive = keptAliveForBouncer;
                    keptAliveForBouncer = false;
                    if (wasKeptAlive) {
                        suppressNextReset = true;
                        notifyBouncerStateChanged();
                    } else {
                        if (nativeLockPage) {
                            container.animate().cancel();
                            container.setAlpha(0f);
                        }
                        showKgd.invoke(kgd);
                    }
                    if (nativeLockPage) {
                        container.animate().cancel();
                        container.setAlpha(0f);
                    }
                    if (container.getVisibility() != View.VISIBLE) {
                        container.setVisibility(View.VISIBLE);
                    }
                    if (nativeLockPage) {
                        container.animate().cancel();
                        container.setAlpha(0f);
                    } else if (Math.abs(container.getAlpha() - restAlpha) > 0.01f) {
                        container.animate().cancel();
                        container.animate().alpha(restAlpha).setDuration(200L).start();
                    }
                    param.setResult(null);
                    return;
                }
                if (!qsExpanded && wouldShowAtRest(ctrl, processYField, bouncerShowField, isNeedShow)) {
                    if (isBouncerTransitionHolding(bouncerShown, py)) {
                        if (nativeLockPage) {
                            container.animate().cancel();
                            container.setAlpha(0f);
                        }
                        if (!keptAliveForBouncer && container.getVisibility() != View.VISIBLE) {
                            showKgd.invoke(kgd);
                        }
                        if (container.getVisibility() != View.VISIBLE) {
                            setVisibility.invoke(ctrl, View.VISIBLE);
                        }
                        container.animate().cancel();
                        container.setAlpha(restAlpha);
                        param.setResult(null);
                        return;
                    }
                    if (bouncerShown) {
                        boolean changed = !keptAliveForBouncer;
                        keptAliveForBouncer = true;
                        if (changed) {
                            notifyBouncerStateChanged();
                        }
                        if (nativeLockPage) {
                            container.animate().cancel();
                            container.setAlpha(0f);
                        } else if (container.getAlpha() > 0.01f) {
                            container.animate().cancel();
                            container.animate().alpha(0f).setDuration(160L).start();
                        }
                        param.setResult(null);
                        return;
                    }
                    if (keptAliveForBouncer) {
                        suppressNextReset = true;
                        if (nativeLockPage) {
                            container.animate().cancel();
                            container.setAlpha(0f);
                        }
                        if (container.getVisibility() != View.VISIBLE) {
                            container.setVisibility(View.VISIBLE);
                        }
                        if (nativeLockPage) {
                            container.animate().cancel();
                            container.setAlpha(0f);
                        } else if (Math.abs(container.getAlpha() - restAlpha) > 0.01f) {
                            container.animate().cancel();
                            container.animate().alpha(restAlpha).setDuration(200L).start();
                        }
                        param.setResult(null);
                        return;
                    }
                }
                boolean wasKept = keptAliveForBouncer;
                keptAliveForBouncer = false;
                suppressNextReset = false;
                if (wasKept) {
                    notifyBouncerStateChanged();
                }
                if (qsExpanded && container.getAlpha() > 0.01f) {
                    container.animate().cancel();
                    container.animate().alpha(0f).setDuration(160L).withEndAction(() -> {
                        try {
                            if (!(boolean) isNeedShow.invoke(ctrl)) {
                                hideKgd.invoke(kgd);
                            }
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                        }
                    }).start();
                    param.setResult(null);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(setProcessY);
        GlassModule.deoptimizeIfAvailable(setVisibility);
        GlassModule.deoptimizeIfAvailable(onVisibilityChange);
    }

    void installImageWallpaper(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> engineClass = GlassModule.load(loader, IMAGE_WALLPAPER_ENGINE);
        Method getFlags = GlassModule.exact(WallpaperService.Engine.class, "getWallpaperFlags");
        Method drawFrame = GlassModule.exact(engineClass, "drawFrameOnCanvas", Bitmap.class);
        engineSurfaceHolder = GlassModule.field(engineClass, "mSurfaceHolder");
        onSurfaceRedrawNeeded = GlassModule.exact(engineClass, "onSurfaceRedrawNeeded", SurfaceHolder.class);
        engineDrawnField = findOptionalField(engineClass, "mDrawn");
        engineDrawFrame = findOptionalZeroArgMethod(engineClass, "drawFrame", "drawFrameInternal");
        engineGetFlags = getFlags;
        engineDisplayContext = findOptionalZeroArgMethod(engineClass, "getDisplayContext");
        try {
            engineReloadSurfaceSize = GlassModule.exact(engineClass, "reloadSurfaceSizeInner", int.class, int.class);
            GlassModule.addHook(hooks, engineReloadSurfaceSize, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    Object engine = param.thisObject;
                    if (engine == null) {
                        return;
                    }
                    int flags = (int) getFlags.invoke(engine);
                    // Only normalize surface dimensions on a dedicated lockscreen engine so home parallax is untouched.
                    if ((flags & WallpaperManager.FLAG_LOCK) == 0 || (flags & WallpaperManager.FLAG_SYSTEM) != 0) {
                        return;
                    }
                    Bitmap source = resolveLockImageSource();
                    if (source == null || source.isRecycled()) {
                        return;
                    }
                    int[] disp = resolveEngineDisplaySize(engine);
                    if (disp[0] <= 0 || disp[1] <= 0) {
                        return;
                    }
                    int reqW = (int) param.args[0];
                    int reqH = (int) param.args[1];
                    if (reqW <= 0 || reqH <= 0 || aspectMismatch(reqW, reqH, disp[0], disp[1])) {
                        param.args[0] = disp[0];
                        param.args[1] = disp[1];
                    }
                }
            });
        } catch (ReflectiveOperationException ignored) {
            engineReloadSurfaceSize = null;
        }

        XC_MethodHook captureEngine = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object engine = param.thisObject;
                if (engine == null) {
                    return;
                }
                try {
                    int flags = (int) getFlags.invoke(engine);
                    if ((flags & WallpaperManager.FLAG_LOCK) != 0 && engine != lockImageEngine.get()) {
                        lockImageEngine = new WeakReference<>(engine);
                        reportedLockImageFrame = false;
                    }
                    if ((flags & WallpaperManager.FLAG_SYSTEM) != 0 && engine != desktopImageEngine.get()) {
                        desktopImageEngine = new WeakReference<>(engine);
                        reportedDesktopImageFrame = false;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }
        };
        try {
            GlassModule.addHook(hooks, GlassModule.exact(engineClass, "onSurfaceCreated", SurfaceHolder.class), captureEngine);
        } catch (ReflectiveOperationException ignored) {
        }
        try {
            GlassModule.addHook(hooks, GlassModule.exact(engineClass, "onVisibilityChanged", boolean.class), captureEngine);
        } catch (ReflectiveOperationException ignored) {
        }
        engineNotifyColorsChanged = findOptionalZeroArgMethod(engineClass, "notifyColorsChanged");
        Method onComputeColors = findOptionalZeroArgMethod(engineClass, "onComputeColors");
        if (onComputeColors != null) {
            GlassModule.addHook(hooks, onComputeColors, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    Object engine = param.thisObject;
                    if (engine == null || !engineClass.isInstance(engine)) {
                        return;
                    }
                    int flags = (int) getFlags.invoke(engine);
                    if ((flags & WallpaperManager.FLAG_SYSTEM) == 0) {
                        return;
                    }
                    Context ctx = appContext;
                    if (ctx == null || !desktopWallpaperEnabled.getAsBoolean()) {
                        return;
                    }
                    if (ThemePreferences.readDesktopBgMode(ctx) == SurfaceOptions.DEFAULT) {
                        return;
                    }
                    WallpaperColors colors = resolveDesktopWallpaperColors(ctx);
                    if (colors != null) {
                        param.setResult(colors);
                    }
                }
            });
        }

        GlassModule.addHook(hooks, drawFrame, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object engine = param.thisObject;
                if (engine == null) {
                    return;
                }
                int flags = (int) getFlags.invoke(engine);
                boolean isLock = (flags & WallpaperManager.FLAG_LOCK) != 0;
                boolean isSystem = (flags & WallpaperManager.FLAG_SYSTEM) != 0;
                if (isLock && engine != lockImageEngine.get()) {
                    lockImageEngine = new WeakReference<>(engine);
                    reportedLockImageFrame = false;
                }
                if (isSystem && engine != desktopImageEngine.get()) {
                    desktopImageEngine = new WeakReference<>(engine);
                    reportedDesktopImageFrame = false;
                }
                if (isSystem && !isLock) {
                    if (!applyDesktopImageFrame(engine, flags, param)) {
                        scheduleDesktopImageRetry();
                    }
                    return;
                }
                if (isSystem && isLock) {
                    Bitmap snapshot = panoramicAodSnapshot;
                    Context ctx = appContext;
                    if ((snapshot == null || snapshot.isRecycled())
                            && desktopWallpaperEnabled.getAsBoolean()
                            && ctx != null
                            && ThemePreferences.readDesktopBgMode(ctx) != SurfaceOptions.DEFAULT) {
                        if (!applyDesktopImageFrame(engine, flags, param)) {
                            scheduleDesktopImageRetry();
                        }
                        return;
                    }
                }
                if (!isLock) {
                    return;
                }
                Bitmap source = resolveLockImageSource();
                boolean wantNativePreset = useNativeLockWallpaper.getAsBoolean();
                Bitmap snapshot = panoramicAodSnapshot;
                boolean usingPanoramicSnapshot = snapshot != null && !snapshot.isRecycled() && source == snapshot;
                if (source == null || source.isRecycled()) {
                    return;
                }
                SurfaceHolder holder = (SurfaceHolder) engineSurfaceHolder.get(engine);
                Rect frame = holder == null ? null : holder.getSurfaceFrame();
                if (frame == null || frame.isEmpty()) {
                    return;
                }
                int[] disp = resolveEngineDisplaySize(engine);
                Bitmap replacement = lockImageFrame(source, frame.width(), frame.height(), disp[0], disp[1]);
                if (replacement == null || replacement.isRecycled()) {
                    return;
                }
                param.args[0] = replacement;
                if (!reportedLockImageFrame) {
                    reportedLockImageFrame = true;
                    Log.i("NotificationGlass", "Lock ImageWallpaper frame replaced, size="
                            + frame.width() + "x" + frame.height()
                            + ", disp=" + disp[0] + "x" + disp[1]
                            + ", src=" + source.getWidth() + "x" + source.getHeight()
                            + ", flags=" + flags
                            + ", preset=" + wantNativePreset
                            + ", panoramicSnapshot=" + usingPanoramicSnapshot);
                }
            }
        });
    }

    private static Field findOptionalField(Class<?> cls, String name) {
        for (Class<?> cur = cls; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static Method findOptionalZeroArgMethod(Class<?> cls, String... names) {
        for (String name : names) {
            for (Class<?> cur = cls; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                try {
                    Method m = cur.getDeclaredMethod(name);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                }
            }
        }
        return null;
    }

    private Bitmap resolveLockImageSource() {
        Bitmap snapshot = panoramicAodSnapshot;
        if (snapshot != null && !snapshot.isRecycled()) {
            return snapshot;
        }
        if (useNativeLockWallpaper.getAsBoolean()) {
            Supplier<Bitmap> presetSupplier = nativePresetWallpaper;
            return presetSupplier == null ? null : presetSupplier.get();
        }
        if (isBgSyncEnabled()) {
            return drawBouncerSource();
        }
        return null;
    }

    private int[] resolveEngineDisplaySize(Object engine) {
        Context ctx = null;
        if (engine != null && engineDisplayContext != null) {
            try {
                Object value = engineDisplayContext.invoke(engine);
                if (value instanceof Context c) {
                    ctx = c;
                }
            } catch (Throwable ignored) {
            }
        }
        if (ctx != null) {
            try {
                WindowManager wm = ctx.getSystemService(WindowManager.class);
                if (wm != null) {
                    Rect bounds = wm.getMaximumWindowMetrics().getBounds();
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        return new int[] {
                                Math.min(bounds.width(), bounds.height()),
                                Math.max(bounds.width(), bounds.height())
                        };
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
                if (dm.widthPixels > 0 && dm.heightPixels > 0) {
                    return new int[] {
                            Math.min(dm.widthPixels, dm.heightPixels),
                            Math.max(dm.widthPixels, dm.heightPixels)
                    };
                }
            } catch (Throwable ignored) {
            }
        }
        return new int[] {0, 0};
    }

    private static boolean aspectMismatch(int w1, int h1, int w2, int h2) {
        if (w1 <= 0 || h1 <= 0 || w2 <= 0 || h2 <= 0) {
            return false;
        }
        float a1 = w1 / (float) h1;
        float a2 = w2 / (float) h2;
        return Math.abs(a1 - a2) / Math.max(a1, a2) > 0.025f;
    }

    private Bitmap lockImageFrame(Bitmap source, int width, int height, int displayW, int displayH) {
        synchronized (lockImageLock) {
            if (source == lockImageSource && width == lockImageWidth && height == lockImageHeight
                    && displayW == lockImageDisplayWidth && displayH == lockImageDisplayHeight
                    && lockImageFrame != null && !lockImageFrame.isRecycled()) {
                return lockImageFrame;
            }
            Bitmap frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(frame);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            // If the ImageWallpaper surface is wider than the portrait display (e.g. a wide parallax surface),
            // avoid center-cropping the portrait lockscreen source to the full wide surface (which zooms in ~2x!).
            // Instead fill outer margins smoothly and draw the exact display-aspect viewport centered at 1:1 scale.
            float displayAspect = (displayW > 0 && displayH > 0) ? (displayW / (float) displayH) : 0f;
            float frameAspect = width / (float) height;
            if (displayAspect > 0f && frameAspect > displayAspect * 1.04f) {
                Rect bgCrop = new Rect();
                centerCrop(source, width, height, bgCrop);
                canvas.drawBitmap(source, bgCrop, new Rect(0, 0, width, height), paint);
                int viewW = Math.max(1, Math.min(width, Math.round(height * displayAspect)));
                int left = (width - viewW) / 2;
                Rect viewCrop = new Rect();
                centerCrop(source, viewW, height, viewCrop);
                canvas.drawBitmap(source, viewCrop, new Rect(left, 0, left + viewW, height), paint);
            } else {
                Rect crop = new Rect();
                centerCrop(source, width, height, crop);
                canvas.drawBitmap(source, crop, new Rect(0, 0, width, height), paint);
            }
            if (!bgSyncEnabled.getAsBoolean()) return frame;
            lockImageSource = source;
            lockImageWidth = width;
            lockImageHeight = height;
            lockImageDisplayWidth = displayW;
            lockImageDisplayHeight = displayH;
            lockImageFrame = frame;
            return frame;
        }
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private float bouncerGestureProgress() {
        return clamp01(Math.max(panelDragProgress, bouncerHiddenProgress));
    }

    private static boolean wouldShowAtRest(Object ctrl, Field processYField,
            Field bouncerShowField, Method isNeedShow) throws ReflectiveOperationException {
        float savedPy = processYField.getFloat(ctrl);
        boolean savedBouncer = bouncerShowField.getBoolean(ctrl);
        try {
            processYField.setFloat(ctrl, 1f);
            bouncerShowField.setBoolean(ctrl, false);
            return (boolean) isNeedShow.invoke(ctrl);
        } finally {
            processYField.setFloat(ctrl, savedPy);
            bouncerShowField.setBoolean(ctrl, savedBouncer);
        }
    }

    private boolean isBouncerTransitionHolding(boolean bouncerShown, float py) {
        if (bouncerDragActive && bouncerGestureProgress() < 0.98f) {
            return true;
        }
        return keptAliveForBouncer && !bouncerShown && py > 0.02f && py < 0.995f;
    }

    private void applyFrontScrimAlpha(View frontView, float alpha) {
        float clamped = clamp01(alpha);
        if (clamped > 0.001f && frontView.getVisibility() != View.VISIBLE) {
            frontView.setVisibility(View.VISIBLE);
        }
        if (setScrimViewAlpha != null) {
            try {
                setScrimViewAlpha.invoke(frontView, clamped);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                frontView.setAlpha(clamped);
            }
        }
        if (Math.abs(frontView.getAlpha() - clamped) > 0.002f) {
            frontView.setAlpha(clamped);
        }
        frontView.invalidate();
    }

    private void clearGestureState() {
        panelDragProgress = 0f;
        bouncerHiddenProgress = 0f;
        bouncerDragActive = false;
        autoScrimDrawn = false;
        keptAliveForBouncer = false;
        suppressNextReset = false;
        if (drivingFrontScrim) {
            drivingFrontScrim = false;
            View frontView = autoScrim.get();
            if (frontView != null) {
                applyFrontScrimAlpha(frontView, frontScrimAmount);
            }
        }
    }

    private void syncFrontScrimFromGesture(Object controller, Object currentState, float qsExpansion) {
        if (!isBgSyncEnabled()) {
            clearGestureState();
            return;
        }
        boolean inLockOrBouncer = currentState == keyguardState
                || isBouncer(currentState, bouncerState, scrimmedBouncerState);
        float progress = bouncerGestureProgress();
        boolean prevDrag = bouncerDragActive;
        bouncerDragActive = inLockOrBouncer && qsExpansion <= 0.001f && progress > 0.005f;
        if (prevDrag != bouncerDragActive) {
            notifyBouncerStateChanged();
        }
        View frontView = autoScrim.get();
        if (frontView == null) {
            return;
        }
        if (bouncerDragActive) {
            drivingFrontScrim = true;
            float target = Math.max(progress, frontScrimAmount);
            if (frontView.getVisibility() != View.VISIBLE
                    || Math.abs(frontView.getAlpha() - target) > 0.002f || !autoScrimDrawn) {
                applyFrontScrimAlpha(frontView, target);
            }
        } else if (drivingFrontScrim) {
            drivingFrontScrim = false;
            if (qsExpansion <= 0.001f && frontScrimAmount <= 0.001f) {
                autoScrimDrawn = false;
                applyFrontScrimAlpha(frontView, 0f);
            }
        }
    }

    private static boolean isBouncer(Object state, Object bouncer, Object scrimmedBouncer) {
        return state == bouncer || state == scrimmedBouncer;
    }

    private void attachAutoScrim(Object controller, View view) {
        if (view != autoScrim.get() || controller != autoController.get()) {
            autoScrim = new WeakReference<>(view);
            autoController = new WeakReference<>(controller);
            autoScrimDrawn = false;
            reportedAutoFrame = false;
            reportedSettledState = null;
            reportedContainerFrame = false;
            view.invalidate();
            View container = bouncerContainer.get();
            if (container != null) {
                container.invalidate();
            }
        }
    }

    private boolean isAutoScrimActive() {
        View scrim = autoScrim.get();
        return autoScrimDrawn && scrim != null && scrim.isShown() && scrim.getAlpha() > 0.001f;
    }

    private boolean drawAutoBackground(Canvas canvas, Drawable background, View view) {
        Rect nativeBounds = background.getBounds();
        Rect bounds = nativeBounds.isEmpty() ? new Rect(0, 0, view.getWidth(), view.getHeight()) : nativeBounds;
        return drawThemedBackground(canvas, bounds, view, 1f);
    }

    private boolean drawThemedBackground(Canvas canvas, Rect bounds, View view, float alpha) {
        if (!canvas.isHardwareAccelerated() || bounds.isEmpty()) {
            return false;
        }
        Bitmap image = drawBouncerSource();
        if (image == null || image.isRecycled()) {
            return false;
        }
        boolean changed = image != autoSource || autoWallpaper == null || !autoWallpaper.hasDisplayList()
                || autoWallpaper.getWidth() != bounds.width() || autoWallpaper.getHeight() != bounds.height();
        if (changed) {
            int width = bounds.width();
            int height = bounds.height();
            RenderNode node = new RenderNode("Lock wallpaper blur");
            node.setPosition(0, 0, width, height);
            float radius = 28f * view.getResources().getDisplayMetrics().density;
            node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
            Canvas recording = node.beginRecording(width, height);
            try {
                centerCrop(image, width, height, wallpaperCrop);
                recording.drawBitmap(image, wallpaperCrop, new Rect(0, 0, width, height), wallpaperPaint);
            } finally {
                node.endRecording();
            }
            autoWallpaper = node;
            autoSource = image;
        }
        float clampedAlpha = Math.max(0f, Math.min(1f, alpha));
        autoWallpaper.setAlpha(clampedAlpha);
        int saved = canvas.save();
        try {
            canvas.clipRect(bounds);
            canvas.translate(bounds.left, bounds.top);
            canvas.drawRenderNode(autoWallpaper);
        } finally {
            canvas.restoreToCount(saved);
        }
        bouncerDim.setAlpha(Math.round(0x33 * clampedAlpha));
        canvas.drawRect(bounds, bouncerDim);
        return true;
    }

    private static void centerCrop(Bitmap image, int width, int height, Rect crop) {
        float scale = Math.max((float) width / image.getWidth(), (float) height / image.getHeight());
        int insetX = Math.round((image.getWidth() - width / scale) * .5f);
        int insetY = Math.round((image.getHeight() - height / scale) * .5f);
        crop.set(insetX, insetY, image.getWidth() - insetX, image.getHeight() - insetY);
    }

    void refresh() {
        main.removeCallbacks(update);
        main.post(update);
    }

    private void refreshBackgrounds() {
        if (!isBgSyncEnabled()) {
            clearGestureState();
        }
        LockWallpaper follow = wallpaper.get();
        if (follow != null) {
            follow.bouncerSource();
        }
        View scrim = autoScrim.get();
        if (scrim != null) {
            scrim.invalidate();
        }
        View host = bouncerHost.get();
        if (host != null) {
            host.invalidate();
        }
        View container = bouncerContainer.get();
        if (container != null) {
            container.invalidate();
        }
        for (View key : List.copyOf(numberKeys.keySet())) {
            key.invalidate();
        }
        refreshLockImageEngine();
        refreshDesktopImageEngine();
        refreshManager();
    }

    private void scheduleDesktopImageRetry() {
        Context ctx = appContext;
        if (ctx == null || !desktopWallpaperEnabled.getAsBoolean()
                || ThemePreferences.readDesktopBgMode(ctx) == SurfaceOptions.DEFAULT) {
            return;
        }
        if (desktopRetryScheduled) {
            return;
        }
        desktopRetryScheduled = true;
        main.postDelayed(() -> {
            desktopRetryScheduled = false;
            refreshDesktopImageEngine();
        }, 2000L);
    }

    private boolean applyDesktopImageFrame(Object engine, int flags, XC_MethodHook.MethodHookParam param)
            throws ReflectiveOperationException {
        Context ctx = appContext;
        if (ctx == null || !desktopWallpaperEnabled.getAsBoolean()) {
            return true;
        }
        int mode = ThemePreferences.readDesktopBgMode(ctx);
        if (mode == SurfaceOptions.DEFAULT) {
            return true;
        }
        SurfaceHolder holder = (SurfaceHolder) engineSurfaceHolder.get(engine);
        Rect frame = holder == null ? null : holder.getSurfaceFrame();
        if (frame == null || frame.isEmpty()) {
            return false;
        }
        int[] disp = resolveEngineDisplaySize(engine);
        Bitmap replacement = resolveDesktopImageFrame(ctx, frame.width(), frame.height(), disp[0], disp[1]);
        if (replacement == null || replacement.isRecycled()) {
            return false;
        }
        param.args[0] = replacement;
        String activeKey;
        synchronized (desktopImageLock) {
            activeKey = desktopCacheKey;
        }
        if (activeKey != null && !activeKey.equals(lastNotifiedDesktopColorsKey)) {
            lastNotifiedDesktopColorsKey = activeKey;
            main.post(() -> notifyDesktopColorsChanged(engine));
        }
        if (!reportedDesktopImageFrame) {
            reportedDesktopImageFrame = true;
            Log.i("NotificationGlass", "Desktop ImageWallpaper frame replaced, size="
                    + frame.width() + "x" + frame.height()
                    + ", disp=" + disp[0] + "x" + disp[1]
                    + ", flags=" + flags
                    + ", mode=" + mode);
        }
        return true;
    }

    private Bitmap resolveDesktopImageFrame(Context ctx, int width, int height, int displayW, int displayH) {
        int mode = ThemePreferences.readDesktopBgMode(ctx);
        if (mode == SurfaceOptions.DEFAULT) {
            synchronized (desktopImageLock) {
                desktopCacheKey = null;
                desktopImageFrame = null;
            }
            return null;
        }
        String key;
        int solidColor = 0;
        int presetIndex = -1;
        String customId = "";
        boolean phoneArt = ThemePreferences.readPhoneArt(ctx);
        if (mode == SurfaceOptions.COLOR) {
            solidColor = resolveDesktopSolidColor(ctx);
            key = "color:" + solidColor;
        } else if (mode == SurfaceOptions.LOCK) {
            int portraitVar = LockWallpaper.readPortraitVariant(ctx);
            int lockVar = readLockVariant(ctx);
            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(ctx);
            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(ctx);
            if (lockVar == 3 && chibiEnabled) {
                presetIndex = (chibiFollow && (portraitVar == 1 || portraitVar == 2))
                        ? (portraitVar == 1 ? 4 : 5) : 3;
            } else if (lockVar >= 0 && lockVar < 3) {
                presetIndex = lockVar;
            } else {
                presetIndex = (portraitVar >= 0 && portraitVar < 3) ? portraitVar : 0;
            }
            key = "lock:" + presetIndex + ":" + phoneArt;
        } else if (mode == SurfaceOptions.PRESET) {
            presetIndex = ThemePreferences.readDesktopBgPreset(ctx);
            key = "preset:" + presetIndex + ":" + phoneArt;
        } else if (mode == SurfaceOptions.CUSTOM) {
            customId = ThemePreferences.readDesktopBgCustomId(ctx);
            if (customId == null || customId.isEmpty()) {
                return null;
            }
            key = "custom:" + customId;
        } else {
            return null;
        }

        synchronized (desktopImageLock) {
            if (key.equals(desktopCacheKey) && width == desktopImageWidth && height == desktopImageHeight
                    && displayW == desktopImageDisplayWidth && displayH == desktopImageDisplayHeight
                    && desktopImageFrame != null && !desktopImageFrame.isRecycled()) {
                return desktopImageFrame;
            }
        }

        Bitmap frame;
        if (mode == SurfaceOptions.COLOR) {
            frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            frame.eraseColor(solidColor);
        } else {
            Bitmap source = mode == SurfaceOptions.CUSTOM
                    ? CustomWallpaperStore.decodeBitmap(ctx, customId)
                    : CustomWallpaperStore.decodePreset(ctx, presetIndex, false, phoneArt);
            if (source == null || source.isRecycled()) {
                return null;
            }
            try {
                frame = renderWallpaperFrame(source, width, height, displayW, displayH);
            } finally {
                if (!source.isRecycled()) {
                    source.recycle();
                }
            }
        }
        if (frame == null || frame.isRecycled()) {
            return null;
        }
        synchronized (desktopImageLock) {
            desktopCacheKey = key;
            desktopImageWidth = width;
            desktopImageHeight = height;
            desktopImageDisplayWidth = displayW;
            desktopImageDisplayHeight = displayH;
            desktopImageFrame = frame;
            return frame;
        }
    }

    private static Bitmap renderWallpaperFrame(Bitmap source, int width, int height, int displayW, int displayH) {
        Bitmap frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        float displayAspect = (displayW > 0 && displayH > 0) ? (displayW / (float) displayH) : 0f;
        float frameAspect = width / (float) height;
        if (displayAspect > 0f && frameAspect > displayAspect * 1.04f) {
            Rect bgCrop = new Rect();
            centerCrop(source, width, height, bgCrop);
            canvas.drawBitmap(source, bgCrop, new Rect(0, 0, width, height), paint);
            int viewW = Math.max(1, Math.min(width, Math.round(height * displayAspect)));
            int left = (width - viewW) / 2;
            Rect viewCrop = new Rect();
            centerCrop(source, viewW, height, viewCrop);
            canvas.drawBitmap(source, viewCrop, new Rect(left, 0, left + viewW, height), paint);
        } else {
            Rect crop = new Rect();
            centerCrop(source, width, height, crop);
            canvas.drawBitmap(source, crop, new Rect(0, 0, width, height), paint);
        }
        return frame;
    }

    private static int readLockVariant(Context ctx) {
        return LockWallpaper.readLockVariant(ctx, false);
    }

    private static int resolveDesktopSolidColor(Context ctx) {
        boolean night = ThemeBackgrounds.systemNight(ctx.getResources())
                && Boolean.TRUE.equals(ThemePreferences.read(ctx));
        RenderOptions options = RenderOptions.read(ctx);
        int scope = ThemePreferences.modificationScopeIndex(DesktopWallpaperArt.PACKAGE);
        int follow = ThemePreferences.readLockFollow(ctx);
        int colorMode = options.effectiveMode(scope, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        int base;
        if (colorMode == RenderOptions.CUSTOM) {
            base = options.effectiveColor(scope);
        } else {
            int lockVar = readLockVariant(ctx);
            int portraitVar = LockWallpaper.readPortraitVariant(ctx);
            int variant = lockVar >= 0 && lockVar < 3 ? lockVar : Math.max(0, Math.min(2, portraitVar));
            base = LockWallpaper.clothesColor(variant, night);
        }
        return LockWallpaper.resolvePageColor(base, night);
    }

    void refreshDesktopImageEngine() {
        synchronized (desktopImageLock) {
            desktopCacheKey = null;
            desktopImageFrame = null;
            desktopColorsKey = null;
            desktopWallpaperColors = null;
            lastNotifiedDesktopColorsKey = null;
            reportedDesktopImageFrame = false;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            redrawDesktopImageEngine();
        } else {
            main.post(this::redrawDesktopImageEngine);
        }
    }

    private WallpaperColors resolveDesktopWallpaperColors(Context ctx) {
        int mode = ThemePreferences.readDesktopBgMode(ctx);
        if (mode == SurfaceOptions.DEFAULT) {
            return null;
        }
        String key;
        int solidColor = 0;
        int presetIndex = -1;
        String customId = "";
        boolean phoneArt = ThemePreferences.readPhoneArt(ctx);
        if (mode == SurfaceOptions.COLOR) {
            solidColor = resolveDesktopSolidColor(ctx);
            key = "color:" + solidColor;
        } else if (mode == SurfaceOptions.LOCK) {
            int portraitVar = LockWallpaper.readPortraitVariant(ctx);
            int lockVar = readLockVariant(ctx);
            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(ctx);
            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(ctx);
            if (lockVar == 3 && chibiEnabled) {
                presetIndex = (chibiFollow && (portraitVar == 1 || portraitVar == 2))
                        ? (portraitVar == 1 ? 4 : 5) : 3;
            } else if (lockVar >= 0 && lockVar < 3) {
                presetIndex = lockVar;
            } else {
                presetIndex = (portraitVar >= 0 && portraitVar < 3) ? portraitVar : 0;
            }
            key = "lock:" + presetIndex + ":" + phoneArt;
        } else if (mode == SurfaceOptions.PRESET) {
            presetIndex = ThemePreferences.readDesktopBgPreset(ctx);
            key = "preset:" + presetIndex + ":" + phoneArt;
        } else if (mode == SurfaceOptions.CUSTOM) {
            customId = ThemePreferences.readDesktopBgCustomId(ctx);
            if (customId == null || customId.isEmpty()) {
                return null;
            }
            key = "custom:" + customId;
        } else {
            return null;
        }
        Bitmap cachedFrame = null;
        synchronized (desktopImageLock) {
            if (key.equals(desktopColorsKey) && desktopWallpaperColors != null) {
                return desktopWallpaperColors;
            }
            if (key.equals(desktopCacheKey) && desktopImageFrame != null && !desktopImageFrame.isRecycled()) {
                cachedFrame = desktopImageFrame;
            }
        }
        WallpaperColors computed = null;
        try {
            if (mode == SurfaceOptions.COLOR) {
                Color color = Color.valueOf(solidColor | 0xff000000);
                computed = new WallpaperColors(color, color, color);
            } else if (cachedFrame != null && !cachedFrame.isRecycled()) {
                computed = WallpaperColors.fromBitmap(cachedFrame);
            } else {
                Bitmap source = mode == SurfaceOptions.CUSTOM
                        ? CustomWallpaperStore.decodeBitmap(ctx, customId)
                        : CustomWallpaperStore.decodePreset(ctx, presetIndex, false, phoneArt);
                if (source != null && !source.isRecycled()) {
                    try {
                        computed = WallpaperColors.fromBitmap(source);
                    } finally {
                        if (!source.isRecycled()) {
                            source.recycle();
                        }
                    }
                }
            }
        } catch (RuntimeException error) {
            XposedBridge.log(error);
        }
        if (computed != null) {
            synchronized (desktopImageLock) {
                desktopColorsKey = key;
                desktopWallpaperColors = computed;
            }
        }
        return computed;
    }

    private void notifyDesktopColorsChanged(Object engine) {
        if (engine == null || engineNotifyColorsChanged == null) {
            return;
        }
        try {
            engineNotifyColorsChanged.invoke(engine);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private void redrawDesktopImageEngine() {
        Object engine = desktopImageEngine.get();
        if (engine == null || onSurfaceRedrawNeeded == null || engineSurfaceHolder == null) {
            return;
        }
        try {
            if (engineDrawnField != null) {
                engineDrawnField.setBoolean(engine, false);
            }
            SurfaceHolder holder = (SurfaceHolder) engineSurfaceHolder.get(engine);
            onSurfaceRedrawNeeded.invoke(engine, holder);
            if (engineDrawnField == null && engineDrawFrame != null) {
                engineDrawFrame.invoke(engine);
            }
            notifyDesktopColorsChanged(engine);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    void refreshLockImageEngine() {
        Object engine = lockImageEngine.get();
        if (engine == null || onSurfaceRedrawNeeded == null || engineSurfaceHolder == null) {
            return;
        }
        try {
            reportedLockImageFrame = false;
            if (engineDrawnField != null) {
                engineDrawnField.setBoolean(engine, false);
            }
            SurfaceHolder holder = (SurfaceHolder) engineSurfaceHolder.get(engine);
            if (engineReloadSurfaceSize != null && engineGetFlags != null && holder != null) {
                int flags = (int) engineGetFlags.invoke(engine);
                if ((flags & WallpaperManager.FLAG_LOCK) != 0 && (flags & WallpaperManager.FLAG_SYSTEM) == 0) {
                    Bitmap source = resolveLockImageSource();
                    Rect cur = holder.getSurfaceFrame();
                    int[] disp = resolveEngineDisplaySize(engine);
                    if (source != null && !source.isRecycled() && disp[0] > 0 && disp[1] > 0
                            && (cur == null || cur.isEmpty()
                                    || aspectMismatch(cur.width(), cur.height(), disp[0], disp[1]))) {
                        engineReloadSurfaceSize.invoke(engine, disp[0], disp[1]);
                    }
                }
            }
            onSurfaceRedrawNeeded.invoke(engine, holder);
            if (engineDrawnField == null && engineDrawFrame != null) {
                engineDrawFrame.invoke(engine);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    static final class BlurRefreshCompat {
        private BlurRefreshCompat() {
        }

        static Method resolveRefreshMethod(Class<?> managerClass) throws NoSuchMethodException {
            if (managerClass == null) {
                throw new NoSuchMethodException("refreshCurrentWallpaperBlurDrawable");
            }
            for (Class<?> current = managerClass; current != null; current = current.getSuperclass()) {
                try {
                    Method method = current.getDeclaredMethod("refreshCurrentWallpaperBlurDrawable", String.class);
                    method.setAccessible(true);
                    return method;
                } catch (NoSuchMethodException ignored) {
                }
            }
            for (Class<?> current = managerClass; current != null; current = current.getSuperclass()) {
                try {
                    Method method = current.getDeclaredMethod("refreshCurrentWallpaperBlurDrawable");
                    method.setAccessible(true);
                    return method;
                } catch (NoSuchMethodException ignored) {
                }
            }
            throw new NoSuchMethodException(managerClass.getName() + ".refreshCurrentWallpaperBlurDrawable");
        }

        static void invokeRefresh(Method method, Object target, String reason) throws ReflectiveOperationException {
            if (method == null || target == null) {
                return;
            }
            if (method.getParameterCount() == 0) {
                method.invoke(target);
            } else {
                method.invoke(target, reason);
            }
        }
    }

    private void refreshManager() {
        Object active = manager.get();
        if (active == null || refreshManager == null) {
            return;
        }
        try {
            // The native manager cancels an earlier request and updates its own blur drawables.
            BlurRefreshCompat.invokeRefresh(refreshManager, active, "lockWallpaperChanged");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private Bitmap readNativeLockWallpaper(Context ctx) {
        WallpaperManager wm = WallpaperManager.getInstance(ctx);
        if (wm == null) {
            return null;
        }
        try (ParcelFileDescriptor pfd = wm.getWallpaperFile(WallpaperManager.FLAG_LOCK)) {
            if (pfd == null) {
                return null;
            }
            return BitmapFactory.decodeFileDescriptor(pfd.getFileDescriptor());
        } catch (IOException | RuntimeException error) {
            XposedBridge.log(error);
            return null;
        }
    }

    private synchronized Bitmap blurred(Bitmap source, int radius) throws ReflectiveOperationException {
        if (source == null || radius <= 0) {
            lastSource = null;
            lastBlur = null;
            return null;
        }
        if (source == lastSource && radius == lastRadius && lastBlur != null && !lastBlur.isRecycled()) {
            return lastBlur;
        }
        // Match the wallpaper service's half-size source and native Gaussian API.
        Bitmap input = Bitmap.createScaledBitmap(source, Math.max(1, source.getWidth() / 2),
                Math.max(1, source.getHeight() / 2), true);
        Bitmap result = null;
        try {
            result = (Bitmap) blur.invoke(getGaussian.invoke(null), input, radius, 1f, false);
            lastSource = source;
            lastRadius = radius;
            lastBlur = result;
            return result;
        } finally {
            if (input != source && input != result && !input.isRecycled()) {
                input.recycle();
            }
        }
    }
}
