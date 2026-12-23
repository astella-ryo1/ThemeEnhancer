package io.github.notificationglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Message;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class PanelTint {
    private static final String PHONE = "com.android.systemui.statusbar.phone.";
    private static final int THEME_BLUE = 0xff224c8c;
    private final Method panelColor;
    private final Method behindTint;
    private final Method controller;
    private final Method state;
    private final Object unlocked;
    private final BooleanSupplier enabled;
    private final BooleanSupplier darkOutline;
    private final Method panelMix;
    private final Method stockMix;
    private final Method panelBlurRadius;
    private final Method updateMix;
    private final Method refreshBehind;
    private final Method lazyGet;
    private final Method motionMode;
    private final Method flowValue;
    private final Field context;
    private final Field platformManager;
    private final Field alphaWithBlurAmount;
    private final Constructor<?> blurMixSingle;
    private final Object emptyMixColor;
    private final Class<?> themeOverlay;
    private final Class<?> autoBlurDrawable;
    private Method setPlatformBlurMode;
    private Method forceStopMotionBlurRefresh;
    private Method handleTimeoutPauseBlur;
    private Object platformBlurModeStatic;
    private Object platformBlurModeAuto;
    private Object platformBlurModeMotion60;
    private WeakReference<Object> current = new WeakReference<>(null);
    private volatile Supplier<LockWallpaper> lockWallpaper;
    private volatile WeakReference<View> scrimBehindView = new WeakReference<>(null);
    private volatile WeakReference<View> scrimRootView = new WeakReference<>(null);
    private volatile WeakReference<View> brightnessMirrorView = new WeakReference<>(null);
    private volatile int scrimBackdropOpacity;
    private volatile float scrimMaxAlpha = 1f;
    private volatile float brightnessMirrorOverlay = 1f;
    private volatile boolean qsRootPanelFadeSeen;

    PanelTint(ClassLoader loader, BooleanSupplier enabled, BooleanSupplier darkOutline)
            throws ReflectiveOperationException {
        this.enabled = enabled;
        this.darkOutline = darkOutline;
        Class<?> ext = GlassModule.load(loader, "com.oplus.systemui.statusbar.phone.ScrimControllerExImp");
        Class<?> base = GlassModule.load(loader, PHONE + "ScrimControllerEx");
        Class<?> controllerClass = GlassModule.load(loader, PHONE + "ScrimController");
        Class<?> stateClass = GlassModule.load(loader, PHONE + "ScrimState");
        panelColor = GlassModule.exact(ext, "getNotificationScrimBgColor", Context.class);
        behindTint = GlassModule.exact(stateClass, "getBehindTint");
        controller = GlassModule.exact(base, "getScrimController");
        state = GlassModule.exact(controllerClass, "getState");
        unlocked = stateClass.getField("UNLOCKED").get(null);
        panelMix = GlassModule.exact(ext, "getPanelPlatformMixConfig");
        updateMix = GlassModule.exact(ext, "updateBehindMixConfig");
        refreshBehind = GlassModule.exact(ext, "refreshBehindDrawable");
        context = GlassModule.field(ext, "context");
        platformManager = GlassModule.field(ext, "platformBlurManager");
        Class<?> blurEx = GlassModule.load(loader,
                "com.oplusos.systemui.common.util.NotifiAndQsPlatformBlurExKt");
        stockMix = GlassModule.exact(blurEx,
                "panelPlatformMixConfig", Context.class, boolean.class, boolean.class);
        panelBlurRadius = GlassModule.exact(blurEx, "panelBlurRadius", Context.class);
        lazyGet = GlassModule.exact(GlassModule.load(loader, "dagger.Lazy"), "get");
        motionMode = GlassModule.exact(GlassModule.load(loader,
                "com.android.systemui.panelanimation.platformblur.PlatformBlurManager"),
                "getUseMotionBlur");
        flowValue = GlassModule.exact(GlassModule.load(loader, "kotlinx.coroutines.flow.StateFlow"),
                "getValue");
        themeOverlay = GlassModule.load(loader,
                "com.oplusos.systemui.common.blurability.BlurMixConfig$OverlayColor");
        Class<?> mixColorClass = GlassModule.load(loader, "com.oplusos.systemui.common.blurability.MixColor");
        emptyMixColor = GlassModule.field(mixColorClass, "EMPTY").get(null);
        Class<?> mixConfigBase = GlassModule.load(loader, "com.oplusos.systemui.common.blurability.BlurMixConfig");
        alphaWithBlurAmount = GlassModule.field(mixConfigBase, "alphaWithBlurAmount");
        blurMixSingle = GlassModule.load(loader,
                "com.oplusos.systemui.common.blurability.BlurMixConfig$BlurMixSingle")
                .getDeclaredConstructor(mixColorClass);
        blurMixSingle.setAccessible(true);
        autoBlurDrawable = GlassModule.load(loader,
                "com.oplusos.systemui.common.blurability.drawable.AutoBlurDrawable");
        try {
            Class<?> blurMgrImpl = GlassModule.load(loader,
                    "com.oplus.systemui.panelanimation.platformblur.PlatformBlurManagerImpl");
            Class<?> blurModeEnum = GlassModule.load(loader,
                    "com.android.systemui.panelanimation.platformblur.PlatformBlurManager$PlatformBlurMode");
            platformBlurModeStatic = blurModeEnum.getField("STATIC").get(null);
            platformBlurModeAuto = blurModeEnum.getField("AUTO").get(null);
            platformBlurModeMotion60 = blurModeEnum.getField("MOTION_60").get(null);
            setPlatformBlurMode = GlassModule.exact(blurMgrImpl, "setPlatformBlurMode", blurModeEnum);
            forceStopMotionBlurRefresh = GlassModule.exact(blurMgrImpl, "forceStopMotionBlurRefresh", boolean.class);
            handleTimeoutPauseBlur = GlassModule.exact(blurMgrImpl, "handleTimeoutPauseBlur", boolean.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            setPlatformBlurMode = null;
            forceStopMotionBlurRefresh = null;
            handleTimeoutPauseBlur = null;
            platformBlurModeStatic = null;
            platformBlurModeAuto = null;
            platformBlurModeMotion60 = null;
        }
    }

    private boolean wantsBackdropBlur() {
        Supplier<LockWallpaper> supplier = lockWallpaper;
        LockWallpaper follow = supplier == null ? null : supplier.get();
        if (follow == null || !follow.enabled() || !follow.pageWallpaperReady()) {
            return false;
        }
        SurfaceOptions.BackgroundParams params = follow.params();
        return params.transparency() > 0 && params.backdropBlur() > 0;
    }

    private void rememberOwner(Object scrim) {
        if (scrim != null && current.get() != scrim) {
            current = new WeakReference<>(scrim);
        }
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, panelColor, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                rememberOwner(param.thisObject);
                boolean dark = darkOutline.getAsBoolean();
                boolean light = isThemeBlue(param);
                if (param.hasThrowable() || (!dark && !light) || !isUnlocked(param.thisObject)) {
                    return;
                }
                if (dark) {
                    param.setResult(ThemeBackgrounds.DARK_PANEL);
                } else {
                    // The packaged shade resource uses opaque black for the platform mix path.
                    param.setResult(Color.BLACK);
                }
            }
        });
        GlassModule.addHook(hooks, updateMix, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                rememberOwner(param.thisObject);
            }
        });
        GlassModule.addHook(hooks, refreshBehind, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                rememberOwner(param.thisObject);
            }
        });
        GlassModule.addHook(hooks, behindTint, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.thisObject != unlocked || param.hasThrowable()) {
                    return;
                }
                if (darkOutline.getAsBoolean()) {
                    param.setResult(ThemeBackgrounds.DARK_PANEL);
                } else if (isThemeBlue(param)) {
                    param.setResult(Color.BLACK);
                }
            }
        });
        GlassModule.addHook(hooks, panelBlurRadius, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !(param.getResult() instanceof Integer stock)) {
                    return;
                }
                Supplier<LockWallpaper> supplier = lockWallpaper;
                LockWallpaper follow = supplier == null ? null : supplier.get();
                if (follow == null || !follow.enabled()) {
                    return;
                }
                SurfaceOptions.BackgroundParams params = follow.params();
                if (params.transparency() > 0 && params.backdropBlur() > 0) {
                    param.setResult(Math.max(1, Math.round(stock * params.backdropBlur() / 100f)));
                }
            }
        });
        GlassModule.addHook(hooks, panelMix, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object scrim = param.thisObject;
                rememberOwner(scrim);
                if (param.hasThrowable() || !isUnlocked(scrim)) {
                    return;
                }
                if (wantsBackdropBlur()) {
                    Object manager = lazyGet.invoke(platformManager.get(scrim));
                    boolean motion = Boolean.TRUE.equals(flowValue.invoke(motionMode.invoke(manager)));
                    Object clearBlur = blurMixSingle.newInstance(emptyMixColor);
                    alphaWithBlurAmount.setBoolean(clearBlur, motion);
                    param.setResult(clearBlur);
                    return;
                }
                if (enabled.getAsBoolean() && themeOverlay.isInstance(param.getResult())) {
                    Object manager = lazyGet.invoke(platformManager.get(scrim));
                    boolean motion = Boolean.TRUE.equals(flowValue.invoke(motionMode.invoke(manager)));
                    Context currentContext = (Context) context.get(scrim);
                    param.setResult(stockMix.invoke(null, currentContext, motion,
                            ThemeBackgrounds.systemNight(currentContext.getResources())));
                }
            }
        });
        if (setPlatformBlurMode != null && platformBlurModeMotion60 != null
                && (platformBlurModeStatic != null || platformBlurModeAuto != null)) {
            GlassModule.addHook(hooks, setPlatformBlurMode, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (wantsBackdropBlur()
                            && (param.args[0] == platformBlurModeStatic
                            || param.args[0] == platformBlurModeAuto)) {
                        param.args[0] = platformBlurModeMotion60;
                    }
                }
            });
        }
        if (forceStopMotionBlurRefresh != null) {
            GlassModule.addHook(hooks, forceStopMotionBlurRefresh, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (wantsBackdropBlur() && Boolean.TRUE.equals(param.args[0])) {
                        param.args[0] = false;
                    }
                }
            });
        }
        if (handleTimeoutPauseBlur != null) {
            GlassModule.addHook(hooks, handleTimeoutPauseBlur, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (wantsBackdropBlur() && Boolean.TRUE.equals(param.args[0])) {
                        param.args[0] = false;
                    }
                }
            });
        }
    }

    void deoptimizeCallers(Method deopt) throws ReflectiveOperationException {
        deopt.invoke(null, behindTint);
        deopt.invoke(null, updateMix);
    }

    void installLockWallpaper(ClassLoader loader, BooleanSupplier active, Supplier<LockWallpaper> wallpaper,
            Supplier<Style> notificationStyle, BooleanSupplier tileBlurStyle, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        this.lockWallpaper = wallpaper;
        Class<?> scrim = GlassModule.load(loader, "com.android.systemui.scrim.ScrimView");
        Method draw = GlassModule.exact(scrim, "onDraw", Canvas.class);
        Method drawable = GlassModule.exact(scrim, "getDrawable");
        Method alpha = GlassModule.exact(scrim, "getViewAlpha");
        Method behind = GlassModule.exact(controller.getReturnType(), "getScrimBehind");
        Method panelExpansion = GlassModule.exact(controller.getReturnType(), "getRawPanelExpansionFraction");
        Method qsExpansion = GlassModule.exact(controller.getReturnType(), "getQsExpansion");
        Method defaultAlpha = GlassModule.exact(controller.getReturnType(), "getDefaultScrimAlpha");
        GlassModule.addHook(hooks, draw, new XC_MethodHook() {
            private final Rect bounds = new Rect();
            private int lastBackdropBlur = -1;
            private boolean lastUseBackdropBlur;

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = (View) param.thisObject;
                if (drawWallpaper(param, view)) {
                    param.setResult(null);
                }
            }

            private boolean drawWallpaper(MethodHookParam param, View view) throws ReflectiveOperationException {
                LockWallpaper follow = wallpaper.get();
                Object owner = current.get();
                if (follow == null || owner == null || !active.getAsBoolean() || !isUnlocked(owner)) {
                    if (view == scrimBehindView.get()) {
                        scrimBackdropOpacity = 0;
                    }
                    return false;
                }
                Object scrimController = controller.invoke(owner);
                if (behind.invoke(scrimController) != view) {
                    return false;
                }
                scrimBehindView = new WeakReference<>(view);
                scrimRootView = new WeakReference<>(view.getRootView());
                follow.observeView(view);
                SurfaceOptions.BackgroundParams params = follow.params();
                boolean useBackdropBlur = follow.enabled()
                        && params.transparency() > 0 && params.backdropBlur() > 0;
                if (useBackdropBlur != lastUseBackdropBlur
                        || (useBackdropBlur && params.backdropBlur() != lastBackdropBlur)) {
                    lastUseBackdropBlur = useBackdropBlur;
                    lastBackdropBlur = params.backdropBlur();
                    try {
                        updateMix.invoke(owner);
                        if (useBackdropBlur && setPlatformBlurMode != null && platformBlurModeMotion60 != null) {
                            Object manager = lazyGet.invoke(platformManager.get(owner));
                            if (setPlatformBlurMode.getDeclaringClass().isInstance(manager)) {
                                setPlatformBlurMode.invoke(manager, platformBlurModeMotion60);
                            }
                        }
                    } catch (ReflectiveOperationException ignored) {
                    }
                }
                float rawAlpha = (float) alpha.invoke(view);
                float maxAlpha = (float) defaultAlpha.invoke(scrimController);
                if (maxAlpha > 0.01f) {
                    scrimMaxAlpha = maxAlpha;
                }
                float coverage = maxAlpha > 0.01f ? Math.min(1f, rawAlpha / maxAlpha) : rawAlpha;
                float exposure = Math.max((float) panelExpansion.invoke(scrimController),
                        (float) qsExpansion.invoke(scrimController));
                if (exposure > 0.005f) {
                    coverage = Math.max(coverage, Math.min(1f, exposure / .94f));
                }
                if (exposure >= 0.99f) {
                    coverage = 1f;
                }
                int opacity = Math.min(255, Math.round(255 * coverage));
                bounds.set(0, 0, view.getWidth(), view.getHeight());
                Drawable orig = (Drawable) drawable.invoke(view);
                if (opacity > 0 && useBackdropBlur
                        && autoBlurDrawable.isInstance(orig) && orig.getAlpha() > 0) {
                    orig.draw((Canvas) param.args[0]);
                }
                boolean drawn = follow.drawPageBackdrop((Canvas) param.args[0], bounds, view,
                        ThemeBackgrounds.systemNight(view.getResources()), opacity, orig);
                scrimBackdropOpacity = opacity;
                return drawn;
            }
        });
        installStockGlassBackdropHooks(loader, active, wallpaper, notificationStyle, tileBlurStyle, hooks);
        installBrightnessMirrorHooks(loader, active, wallpaper, tileBlurStyle, hooks);
    }

    private void installBrightnessMirrorHooks(ClassLoader loader, BooleanSupplier active,
            Supplier<LockWallpaper> wallpaper, BooleanSupplier tileBlurStyle,
            List<XC_MethodHook.Unhook> hooks) {
        try {
            Class<?> mirrorCls = GlassModule.load(loader,
                    "com.oplus.systemui.statusbar.policy.OplusBrightnessMirrorController");
            Field mirrorField = optionalField(mirrorCls, "mBrightnessMirror");
            if (mirrorField == null) {
                mirrorField = optionalField(mirrorCls.getSuperclass(), "mBrightnessMirror");
            }
            final Field containerField = mirrorField;
            Method setLocationAndSize = optionalMethod(mirrorCls, "setLocationAndSize", View.class);
            if (setLocationAndSize != null) {
                GlassModule.addHook(hooks, setLocationAndSize, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        View mirror = readMirrorView(param.thisObject, containerField);
                        if (mirror != null) {
                            brightnessMirrorView = new WeakReference<>(mirror);
                            invalidateTree(mirror);
                        }
                    }
                });
            }
            Method handleInvisible = optionalMethod(mirrorCls, "handleMirrorInvisible");
            if (handleInvisible != null) {
                GlassModule.addHook(hooks, handleInvisible, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        brightnessMirrorOverlay = 1f;
                    }
                });
            }
            Class<?> handlerCls = optionalClass(loader,
                    "com.oplus.systemui.statusbar.policy.OplusBrightnessMirrorController$alphaHandler$1");
            if (handlerCls != null) {
                Field outerField = optionalField(handlerCls, "this$0");
                Method handleMessage = optionalMethod(handlerCls, "handleMessage", Message.class);
                if (outerField != null && handleMessage != null) {
                    GlassModule.addHook(hooks, handleMessage, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            Object controllerObj = readFieldObject(param.thisObject, outerField);
                            View mirror = readMirrorView(controllerObj, containerField);
                            if (mirror != null) {
                                boolean wasVisible = mirror.getVisibility() == View.VISIBLE;
                                brightnessMirrorView = new WeakReference<>(mirror);
                                if (!wasVisible && param.args != null && param.args.length > 0
                                        && param.args[0] instanceof Message msg && msg.what == 0) {
                                    brightnessMirrorOverlay = 1f;
                                }
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object controllerObj = readFieldObject(param.thisObject, outerField);
                            View mirror = readMirrorView(controllerObj, containerField);
                            if (mirror != null) {
                                brightnessMirrorView = new WeakReference<>(mirror);
                                if (mirror.getVisibility() == View.VISIBLE) {
                                    invalidateTree(mirror);
                                }
                            }
                        }
                    });
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        try {
            Class<?> qsPanelAlphaCls = GlassModule.load(loader,
                    "com.oplus.systemui.plugins.qs.customize.view.viewholder.EditableBrightnessViewHolder$panelAlphaAnimator$1");
            hooks.addAll(XposedBridge.hookAllMethods(qsPanelAlphaCls, "accept", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length < 2 || !(param.args[1] instanceof Number num)) {
                        return;
                    }
                    qsRootPanelFadeSeen = true;
                    float frac = Math.max(0f, Math.min(1f, num.floatValue() / 255f));
                    updateMirrorOverlayAlpha(frac);
                }
            }));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        try {
            Class<?> npvCls = GlassModule.load(loader,
                    "com.android.systemui.shade.NotificationPanelView");
            Method setPanelAlpha = GlassModule.exact(npvCls, "setPanelAlphaInternal", float.class);
            GlassModule.addHook(hooks, setPanelAlpha, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (qsRootPanelFadeSeen || param.args == null || param.args.length < 1
                            || !(param.args[0] instanceof Number num)) {
                        return;
                    }
                    float frac = Math.max(0f, Math.min(1f, num.floatValue() / 255f));
                    updateMirrorOverlayAlpha(frac);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        try {
            Class<?> seekBarCls = GlassModule.load(loader,
                    "com.oplus.systemui.qs.base.seek.OplusQsVerticalSeekBar");
            Class<?> couiSeekBarCls = seekBarCls.getSuperclass();
            Field mixColorField = optionalField(seekBarCls, "isDrawingWithMixColor");
            Field clipRectField = optionalField(couiSeekBarCls, "mClipProgressRect");
            Field progressRectField = optionalField(couiSeekBarCls, "mProgressRect");
            Field curRadiusField = optionalField(couiSeekBarCls, "mCurProgressRadius");
            Method onDraw = GlassModule.exact(seekBarCls, "onDraw", Canvas.class);
            if (clipRectField != null && curRadiusField != null) {
                final RectF mirrorArea = new RectF();
                final Path mirrorShape = new Path();
                final Paint mirrorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                mirrorPaint.setStyle(Paint.Style.FILL);
                GlassModule.addHook(hooks, onDraw, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                        if (param.hasThrowable() || !tileBlurStyle.getAsBoolean() || !active.getAsBoolean()) {
                            return;
                        }
                        View seekBar = (View) param.thisObject;
                        View mirror = brightnessMirrorView.get();
                        if (mirror == null || mirror.getVisibility() != View.VISIBLE
                                || !isDescendantOf(seekBar, mirror)) {
                            return;
                        }
                        if (mixColorField != null && mixColorField.getBoolean(seekBar)) {
                            return;
                        }
                        LockWallpaper follow = wallpaper.get();
                        boolean useFollowBackdrop = follow != null && follow.enabled();
                        if (useFollowBackdrop && follow.params().transparency() >= 100) {
                            return;
                        }
                        int shadeOpacity = scrimBackdropOpacity;
                        float mirrorFactor = brightnessMirrorOverlay;
                        int alpha = Math.round(shadeOpacity * mirrorFactor);
                        if (alpha <= 0 || !isCurrentUnlocked()) {
                            return;
                        }
                        Object clipObj = clipRectField.get(seekBar);
                        if (!(clipObj instanceof Rect clipRect) || clipRect.isEmpty()) {
                            return;
                        }
                        Object progressObj = progressRectField != null ? progressRectField.get(seekBar) : null;
                        Rect progressRect = progressObj instanceof Rect r && !r.isEmpty() ? r : null;
                        float radius = curRadiusField.getFloat(seekBar);
                        float maxR = Math.min(clipRect.width(), clipRect.height()) * 0.5f;
                        float r = Float.isFinite(radius) && radius > 0f ? Math.min(radius, maxR) : maxR;
                        mirrorArea.set(clipRect);
                        mirrorShape.rewind();
                        mirrorShape.addRoundRect(mirrorArea, r, r, Path.Direction.CW);
                        Canvas canvas = (Canvas) param.args[0];
                        int save = canvas.save();
                        try {
                            canvas.clipPath(mirrorShape);
                            Object liquid = param.getObjectExtra("ng_slider_liquid");
                            if (liquid instanceof SliderLiquidRenderer renderer) {
                                renderer.excludeLiquid(canvas);
                            } else if (progressRect != null) {
                                canvas.clipOutRect(progressRect);
                            }
                            LiquidGlass.trackPosition(seekBar);
                            boolean night = ThemeBackgrounds.systemNight(seekBar.getResources());
                            int overlayAlpha = Math.max(1, alpha * 96 / 255);
                            if (useFollowBackdrop) {
                                follow.observeView(seekBar);
                                follow.drawShadeGlassBackdrop(canvas, clipRect, seekBar, night, overlayAlpha, false);
                            } else {
                                mirrorPaint.setColor(night ? ThemeBackgrounds.DARK_PANEL : THEME_BLUE);
                                mirrorPaint.setAlpha(overlayAlpha);
                                canvas.drawRect(clipRect, mirrorPaint);
                            }
                        } finally {
                            canvas.restoreToCount(save);
                        }
                    }
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private void updateMirrorOverlayAlpha(float frac) {
        if (Math.abs(frac - brightnessMirrorOverlay) > 0.002f) {
            brightnessMirrorOverlay = frac;
            View mirror = brightnessMirrorView.get();
            if (mirror != null && mirror.getVisibility() == View.VISIBLE) {
                invalidateTree(mirror);
            }
        }
    }

    private static Method optionalMethod(Class<?> type, String name, Class<?>... params) {
        if (type == null) {
            return null;
        }
        try {
            return GlassModule.exact(type, name, params);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Object readFieldObject(Object target, Field field) {
        if (target == null || field == null) {
            return null;
        }
        try {
            return field.get(target);
        } catch (IllegalAccessException | RuntimeException ignored) {
            return null;
        }
    }

    private static View readMirrorView(Object controllerObj, Field containerField) {
        if (controllerObj == null || containerField == null) {
            return null;
        }
        try {
            Object v = containerField.get(controllerObj);
            return v instanceof View view ? view : null;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return null;
        }
    }

    private static void invalidateTree(View view) {
        if (view == null) {
            return;
        }
        view.invalidate();
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                invalidateTree(group.getChildAt(i));
            }
        }
    }

    private static boolean isDescendantOf(View view, View ancestor) {
        if (view == null || ancestor == null) {
            return false;
        }
        if (view == ancestor) {
            return true;
        }
        ViewParent parent = view.getParent();
        while (parent instanceof View p) {
            if (p == ancestor) {
                return true;
            }
            parent = p.getParent();
        }
        return false;
    }

    private void installStockGlassBackdropHooks(ClassLoader loader, BooleanSupplier active,
            Supplier<LockWallpaper> wallpaper, Supplier<Style> notificationStyle,
            BooleanSupplier tileBlurStyle, List<XC_MethodHook.Unhook> hooks) {
        try {
            Class<?> maskBlurClass = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.drawable.MaskBlurDrawable");
            Class<?> proxyClass = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.ViewBlurProxy");
            Class<?> configClass = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.BlurConfig");
            Class<?> platformBlurClass = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.platformblur.PlatformBlurDrawable");
            Class<?> mixColorClass = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.MixColor");
            Class<?> mixShaderClass = optionalClass(loader,
                    "com.oplusos.systemui.common.blurability.MixColorWithShader");

            Method autoDraw = GlassModule.exact(autoBlurDrawable, "draw", Canvas.class);
            Method autoGetProxy = GlassModule.exact(autoBlurDrawable, "getViewBlurProxy");
            Method autoGetDefault = GlassModule.exact(autoBlurDrawable, "getDefaultDrawable");
            Field autoBlurColor = GlassModule.field(autoBlurDrawable, "blurColor");
            Method maskDraw = GlassModule.exact(maskBlurClass, "draw", Canvas.class);
            Method maskGetProxy = GlassModule.exact(maskBlurClass, "getViewBlurProxy");
            Method maskGetDrawable = GlassModule.exact(maskBlurClass, "getDrawable");
            Method maskGetDefault = GlassModule.exact(maskBlurClass, "getDefaultDrawable");
            Field maskColorField = GlassModule.field(maskBlurClass, "maskColor");
            Method proxyGetView = GlassModule.exact(proxyClass, "getView");
            Method proxyGetConfig = GlassModule.exact(proxyClass, "getBlurConfig");
            Method proxyGetBlurDrawable = GlassModule.exact(proxyClass, "getBlurDrawable", Drawable.class);
            Field proxyBlurEnabled = GlassModule.field(proxyClass, "blurEnabled");
            Field proxyBlurAmount = GlassModule.field(proxyClass, "blurAmount");
            Method configCornerRadius = GlassModule.exact(configClass, "getCornerRadius");
            Method configCornerArray = GlassModule.exact(configClass, "cornerRadiusFloatArray");
            Field configFullScreen = GlassModule.field(configClass, "isFullScreen");
            Field configFullOpacity = GlassModule.field(configClass, "platformBlurDrawableFullOpacity");
            Field configBlurColor = GlassModule.field(configClass, "blurColor");
            Field configBlurRadius = GlassModule.field(configClass, "blurRadius");
            Field configMotionBlurRadius = GlassModule.field(configClass, "motionBlurRadius");
            Field configPlatformMix = GlassModule.field(configClass, "platformMixConfig");
            Field configLtRadius = GlassModule.field(configClass, "leftTopCornerRadius");
            Field configRtRadius = GlassModule.field(configClass, "rightTopCornerRadius");
            Field configRbRadius = GlassModule.field(configClass, "rightBottomCornerRadius");
            Field configLbRadius = GlassModule.field(configClass, "leftBottomCornerRadius");
            Field configCornerParam = optionalField(configClass, "gradientStrokeCornerParam");
            Field configGradientStrokeLine = optionalField(configClass, "gradientStrokeLineParam");
            Field platformMaskColor = GlassModule.field(platformBlurClass, "blurMaskColor");
            Field platformMaskPaint = GlassModule.field(platformBlurClass, "maskPaint");
            Field platformCurrentMix = GlassModule.field(platformBlurClass, "currentBlurMixConfig");
            Field platformInnerBlur = optionalField(platformBlurClass, "blurDrawable");
            Class<?> baseDrawableClass = optionalClass(loader, "com.oplus.posteffect.drawable.BaseDrawable");
            Field baseDrawablePath = baseDrawableClass != null ? optionalField(baseDrawableClass, "drawablePath") : null;
            Field basePendingPath = baseDrawableClass != null ? optionalField(baseDrawableClass, "pendingDrawablePath") : null;
            Field mixTopColor = GlassModule.field(mixColorClass, "topLayerColor");
            Field mixBottomColor = GlassModule.field(mixColorClass, "bottomLayerColor");
            Field mixShaderTopColor = mixShaderClass != null ? optionalField(mixShaderClass, "topLayerColor") : null;
            Field mixShaderBottomColor = mixShaderClass != null ? optionalField(mixShaderClass, "bottomLayerColor") : null;
            final IdentityHashMap<Class<?>, Field[]> mixColorFieldsCache = new IdentityHashMap<>();

            final RectF area = new RectF();
            final RectF tmpPathBounds = new RectF();
            final Path shape = new Path();
            final Outline tmpOutline = new Outline();
            final Rect tmpOutlineRect = new Rect();
            final Paint backdropPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            backdropPaint.setStyle(Paint.Style.FILL);

            XC_MethodHook blurOverlayHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (param.hasThrowable() || !tileBlurStyle.getAsBoolean() || !active.getAsBoolean()) {
                        return;
                    }
                    LockWallpaper follow = wallpaper.get();
                    boolean useFollowBackdrop = follow != null && follow.enabled();
                    if (useFollowBackdrop && follow.params().transparency() >= 100) {
                        return;
                    }
                    int shadeOpacity = scrimBackdropOpacity;
                    if (shadeOpacity <= 0 || !isCurrentUnlocked()) {
                        return;
                    }
                    Drawable self = (Drawable) param.thisObject;
                    Canvas canvas = (Canvas) param.args[0];
                    boolean isAuto = autoBlurDrawable.isInstance(self);
                    Object proxy = isAuto ? autoGetProxy.invoke(self) : maskGetProxy.invoke(self);
                    if (proxy == null) {
                        return;
                    }
                    Object viewObj = proxyGetView.invoke(proxy);
                    if (!(viewObj instanceof View view) || !view.isAttachedToWindow()) {
                        return;
                    }
                    boolean isMirror = isDescendantOf(view, brightnessMirrorView.get());
                    if (!isMirror && (!proxyBlurEnabled.getBoolean(proxy)
                            || proxyBlurAmount.getFloat(proxy) <= 0.01f)) {
                        return;
                    }
                    Drawable fallback = (Drawable) (isAuto ? autoGetDefault.invoke(self) : maskGetDefault.invoke(self));
                    Drawable activeDrawable = isAuto
                            ? (Drawable) proxyGetBlurDrawable.invoke(proxy, fallback)
                            : (Drawable) maskGetDrawable.invoke(self);
                    if (!isMirror && (activeDrawable == null || activeDrawable == fallback)) {
                        return;
                    }
                    if (isAuto) {
                        if (isOpaqueOrBrightColor(autoBlurColor.getInt(self))) {
                            return;
                        }
                    } else if (isOpaqueOrBrightColor(maskColorField.getInt(self))) {
                        return;
                    }
                    if (activeDrawable != null && platformBlurClass.isInstance(activeDrawable)) {
                        int pMaskColor = platformMaskColor.getInt(activeDrawable);
                        Paint pMaskPaint = (Paint) platformMaskPaint.get(activeDrawable);
                        int pMaskAlpha = pMaskColor == 0 ? 0
                                : (pMaskPaint != null ? Math.min(Color.alpha(pMaskColor), pMaskPaint.getAlpha())
                                        : Color.alpha(pMaskColor));
                        int effectiveMaskColor = (pMaskColor & 0x00ffffff) | (pMaskAlpha << 24);
                        if (isOpaqueOrBrightColor(effectiveMaskColor)) {
                            return;
                        }
                        Object currentMix = platformCurrentMix.get(activeDrawable);
                        if (isOpaqueMixConfig(currentMix, themeOverlay, mixColorClass, mixShaderClass,
                                mixColorFieldsCache, mixTopColor, mixBottomColor,
                                mixShaderTopColor, mixShaderBottomColor)) {
                            return;
                        }
                    }
                    if (view.isSelected() || view.isActivated()) {
                        return;
                    }
                    View scrim = scrimBehindView.get();
                    View root = scrimRootView.get();
                    if (view == scrim || root == null || view.getRootView() != root) {
                        return;
                    }
                    String name = view.getClass().getName();
                    if (name.endsWith(".ScrimView")) {
                        return;
                    }
                    Style currentStyle = notificationStyle != null ? notificationStyle.get() : Style.OFF;
                    if (currentStyle != Style.OFF
                            && (name.endsWith(".NotificationBackgroundView")
                            || name.endsWith(".OplusClearAllButton"))) {
                        return;
                    }
                    Object config = proxyGetConfig.invoke(proxy);
                    if (config != null) {
                        if (configFullScreen.getBoolean(config) || configFullOpacity.getBoolean(config)) {
                            return;
                        }
                        if (!isMirror && configBlurRadius.getInt(config) <= 0
                                && configMotionBlurRadius.getInt(config) <= 0) {
                            return;
                        }
                        if (isOpaqueOrBrightColor(configBlurColor.getInt(config))) {
                            return;
                        }
                        if (isOpaqueMixConfig(configPlatformMix.get(config), themeOverlay, mixColorClass,
                                mixShaderClass, mixColorFieldsCache, mixTopColor, mixBottomColor,
                                mixShaderTopColor, mixShaderBottomColor)) {
                            return;
                        }
                    }
                    Rect bounds = self.getBounds();
                    float mirrorFactor = isMirror ? brightnessMirrorOverlay : 1f;
                    int alpha = Math.round(self.getAlpha() * (shadeOpacity / 255f) * mirrorFactor);
                    if (bounds.isEmpty() || alpha <= 0) {
                        return;
                    }
                    Path nativePath = resolveNativeBlurPath(activeDrawable, platformBlurClass,
                            platformInnerBlur, baseDrawablePath, basePendingPath, tmpPathBounds);
                    boolean hasShape = false;
                    if (nativePath != null) {
                        shape.set(nativePath);
                        if ((bounds.left != 0 || bounds.top != 0)
                                && Math.abs(tmpPathBounds.left) < 1f && Math.abs(tmpPathBounds.top) < 1f) {
                            shape.offset(bounds.left, bounds.top);
                        }
                        hasShape = true;
                    } else {
                        area.set(bounds);
                        float outlineRadius = resolveViewOutlineRadius(view, tmpOutline);
                        float strokeCornerRadius = resolveGradientStrokeCornerRadius(
                                config, configGradientStrokeLine, configCornerParam);
                        float[] radii = strokeCornerRadius > 0f ? null
                                : resolveRadii(config, configCornerArray, configLtRadius, configRtRadius,
                                        configRbRadius, configLbRadius);
                        float uniformRadius = strokeCornerRadius > 0f ? strokeCornerRadius
                                : (radii != null ? 0f : resolveUniformRadius(
                                        config, configCornerRadius, configCornerParam, view, fallback, bounds,
                                        tmpOutline, tmpOutlineRect));
                        if (outlineRadius > 0f) {
                            if (radii != null) {
                                boolean exceeded = false;
                                for (float v : radii) {
                                    if (v > outlineRadius * 1.05f) {
                                        exceeded = true;
                                        break;
                                    }
                                }
                                if (exceeded) {
                                    radii = null;
                                    uniformRadius = outlineRadius;
                                }
                            } else if (uniformRadius > outlineRadius * 1.05f) {
                                uniformRadius = outlineRadius;
                            }
                        }
                        if (radii == null && uniformRadius <= 0f
                                && (isMirror || Math.abs(bounds.width() - bounds.height()) <= 4)) {
                            float ratio = 0.5f;
                            if (isDeviceCardView(view)) {
                                float bmpRatio = ThemeBackgrounds.measureDrawableCornerRatio(fallback);
                                ratio = bmpRatio > 0f ? bmpRatio : (16f / 62f);
                            }
                            uniformRadius = Math.min(bounds.width(), bounds.height()) * ratio;
                        }
                        hasShape = radii != null || uniformRadius > 0f;
                        if (!hasShape) {
                            return;
                        }
                        shape.rewind();
                        if (radii != null) {
                            shape.addRoundRect(area, radii, Path.Direction.CW);
                        } else {
                            float maxR = Math.min(bounds.width(), bounds.height()) * 0.5f;
                            float r = Math.min(uniformRadius, maxR);
                            shape.addRoundRect(area, r, r, Path.Direction.CW);
                        }
                    }
                    int save = canvas.save();
                    try {
                        canvas.clipPath(shape);
                        LiquidGlass.trackPosition(view);
                        boolean night = ThemeBackgrounds.systemNight(view.getResources());
                        int overlayAlpha = Math.max(1, alpha * 96 / 255);
                        if (useFollowBackdrop) {
                            follow.observeView(view);
                            follow.drawShadeGlassBackdrop(canvas, bounds, view, night, overlayAlpha, false);
                        } else {
                            backdropPaint.setColor(night ? ThemeBackgrounds.DARK_PANEL : THEME_BLUE);
                            backdropPaint.setAlpha(overlayAlpha);
                            canvas.drawRect(bounds, backdropPaint);
                        }
                    } finally {
                        canvas.restoreToCount(save);
                    }
                }
            };
            GlassModule.addHook(hooks, autoDraw, blurOverlayHook);
            GlassModule.addHook(hooks, maskDraw, blurOverlayHook);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Leave native stock glass untouched if SystemUI blur classes differ.
        }
    }

    private static Path resolveNativeBlurPath(Drawable activeDrawable, Class<?> platformBlurClass,
            Field platformInnerBlur, Field baseDrawablePath, Field basePendingPath, RectF tmpBounds) {
        if (activeDrawable == null || !platformBlurClass.isInstance(activeDrawable) || platformInnerBlur == null) {
            return null;
        }
        try {
            Object inner = platformInnerBlur.get(activeDrawable);
            if (inner == null) {
                return null;
            }
            Path p = extractValidPath(inner, baseDrawablePath, tmpBounds);
            if (p != null) {
                return p;
            }
            return extractValidPath(inner, basePendingPath, tmpBounds);
        } catch (IllegalAccessException | RuntimeException ignored) {
            return null;
        }
    }

    private static Path extractValidPath(Object target, Field pathField, RectF tmpBounds)
            throws IllegalAccessException {
        if (pathField == null) {
            return null;
        }
        Object obj = pathField.get(target);
        if (!(obj instanceof Path path) || path.isEmpty()) {
            return null;
        }
        tmpBounds.setEmpty();
        path.computeBounds(tmpBounds, true);
        return tmpBounds.width() > 1f && tmpBounds.height() > 1f ? path : null;
    }

    private static Class<?> optionalClass(ClassLoader loader, String name) {
        try {
            return GlassModule.load(loader, name);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Field optionalField(Class<?> type, String name) {
        try {
            return GlassModule.field(type, name);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static float resolveGradientStrokeCornerRadius(Object config, Field strokeLineField, Field cornerParamField) {
        if (config == null || cornerParamField == null) {
            return 0f;
        }
        try {
            if (strokeLineField != null && strokeLineField.get(config) == null) {
                return 0f;
            }
            float pr = extractCornerParamRadius(cornerParamField.get(config));
            return Float.isFinite(pr) && pr > 0f ? pr : 0f;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return 0f;
        }
    }

    private static boolean isDeviceCardView(View view) {
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View p ? p : null) {
            if (cur.getClass().getName().startsWith("com.oplus.deviceplugin.sdk.ui.view.separatecardview.")) {
                return true;
            }
        }
        return false;
    }

    private static float resolveViewOutlineRadius(View view, Outline tmpOutline) {
        ViewOutlineProvider provider = view.getOutlineProvider();
        if (provider == null) {
            return 0f;
        }
        try {
            tmpOutline.setEmpty();
            provider.getOutline(view, tmpOutline);
            float r = tmpOutline.getRadius();
            return Float.isFinite(r) && r > 0f ? r : 0f;
        } catch (RuntimeException ignored) {
            return 0f;
        }
    }

    private static boolean isOpaqueOrBrightColor(int color) {
        int a = Color.alpha(color);
        if (a >= 215) {
            return true;
        }
        return a >= 110 && Color.red(color) >= 200 && Color.green(color) >= 200 && Color.blue(color) >= 200;
    }

    private static boolean isOpaqueMixConfig(Object mix, Class<?> overlayClass, Class<?> mixColorClass,
            Class<?> mixShaderClass, IdentityHashMap<Class<?>, Field[]> cache,
            Field topColor, Field bottomColor, Field shaderTopColor, Field shaderBottomColor)
            throws IllegalAccessException {
        if (mix == null) {
            return false;
        }
        if (overlayClass.isInstance(mix)) {
            return true;
        }
        Class<?> cls = mix.getClass();
        Field[] fields = cache.get(cls);
        if (fields == null) {
            List<Field> found = new ArrayList<>();
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    Class<?> type = f.getType();
                    String fieldName = f.getName().toLowerCase(java.util.Locale.ROOT);
                    if (mixColorClass.isAssignableFrom(type)
                            || (mixShaderClass != null && mixShaderClass.isAssignableFrom(type))
                            || (type.isArray() && (mixColorClass.isAssignableFrom(type.getComponentType())
                                    || (mixShaderClass != null && mixShaderClass.isAssignableFrom(type.getComponentType()))))
                            || Iterable.class.isAssignableFrom(type)
                            || (type == int.class && fieldName.contains("color") && !fieldName.contains("placeholder"))) {
                        f.setAccessible(true);
                        found.add(f);
                    }
                }
            }
            fields = found.toArray(new Field[0]);
            cache.put(cls, fields);
        }
        for (Field f : fields) {
            Object val = f.get(mix);
            if (val == null) {
                continue;
            }
            if (val instanceof Integer color) {
                if (isOpaqueOrBrightColor(color)) {
                    return true;
                }
            } else if (mixColorClass.isInstance(val)) {
                if (isOpaqueMixColor(val, topColor, bottomColor)) {
                    return true;
                }
            } else if (mixShaderClass != null && mixShaderClass.isInstance(val)) {
                if (isOpaqueMixColor(val, shaderTopColor, shaderBottomColor)) {
                    return true;
                }
            } else if (val instanceof Object[] arr) {
                for (Object item : arr) {
                    if (isOpaqueMixEntry(item, mixColorClass, mixShaderClass,
                            topColor, bottomColor, shaderTopColor, shaderBottomColor)) {
                        return true;
                    }
                }
            } else if (val instanceof Iterable<?> iterable) {
                for (Object item : iterable) {
                    if (isOpaqueMixEntry(item, mixColorClass, mixShaderClass,
                            topColor, bottomColor, shaderTopColor, shaderBottomColor)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isOpaqueMixEntry(Object item, Class<?> mixColorClass, Class<?> mixShaderClass,
            Field topColor, Field bottomColor, Field shaderTopColor, Field shaderBottomColor)
            throws IllegalAccessException {
        if (item == null) {
            return false;
        }
        if (mixColorClass.isInstance(item)) {
            return isOpaqueMixColor(item, topColor, bottomColor);
        }
        if (mixShaderClass != null && mixShaderClass.isInstance(item)) {
            return isOpaqueMixColor(item, shaderTopColor, shaderBottomColor);
        }
        return false;
    }

    private static boolean isOpaqueMixColor(Object mixColor, Field topColor, Field bottomColor)
            throws IllegalAccessException {
        if (mixColor == null || topColor == null || bottomColor == null) {
            return false;
        }
        return isOpaqueOrBrightColor(topColor.getInt(mixColor))
                || isOpaqueOrBrightColor(bottomColor.getInt(mixColor));
    }

    private static float[] resolveRadii(Object config, Method cornerArray, Field lt, Field rt, Field rb, Field lb)
            throws ReflectiveOperationException {
        if (config == null) {
            return null;
        }
        float[] radii = (float[]) cornerArray.invoke(config);
        if (validPositiveRadii(radii)) {
            return radii;
        }
        float flt = lt.getFloat(config);
        float frt = rt.getFloat(config);
        float frb = rb.getFloat(config);
        float flb = lb.getFloat(config);
        if (flt > 0f || frt > 0f || frb > 0f || flb > 0f) {
            float[] combined = new float[]{
                    Math.max(0f, flt), Math.max(0f, flt),
                    Math.max(0f, frt), Math.max(0f, frt),
                    Math.max(0f, frb), Math.max(0f, frb),
                    Math.max(0f, flb), Math.max(0f, flb)
            };
            if (validPositiveRadii(combined)) {
                return combined;
            }
        }
        return null;
    }

    private static float resolveUniformRadius(Object config, Method configCornerRadius, Field cornerParamField,
            View view, Drawable fallback, Rect bounds, Outline tmpOutline, Rect tmpRect)
            throws ReflectiveOperationException {
        if (config != null) {
            float r = (Float) configCornerRadius.invoke(config);
            if (Float.isFinite(r) && r > 0f) {
                return r;
            }
            if (cornerParamField != null) {
                Object param = cornerParamField.get(config);
                float pr = extractCornerParamRadius(param);
                if (Float.isFinite(pr) && pr > 0f) {
                    return pr;
                }
            }
        }
        ViewOutlineProvider provider = view.getOutlineProvider();
        if (provider != null && provider != ViewOutlineProvider.BACKGROUND) {
            try {
                tmpOutline.setEmpty();
                provider.getOutline(view, tmpOutline);
                float r = tmpOutline.getRadius();
                if (Float.isFinite(r) && r > 0f) {
                    return r;
                }
            } catch (RuntimeException ignored) {
            }
        }
        float drawableRadius = extractDrawableRadius(fallback, bounds, tmpOutline, 0);
        if (Float.isFinite(drawableRadius) && drawableRadius > 0f) {
            return drawableRadius;
        }
        if (provider == ViewOutlineProvider.BACKGROUND) {
            try {
                tmpOutline.setEmpty();
                provider.getOutline(view, tmpOutline);
                float r = tmpOutline.getRadius();
                if (Float.isFinite(r) && r > 0f) {
                    return r;
                }
            } catch (RuntimeException ignored) {
            }
        }
        return 0f;
    }

    private static float extractCornerParamRadius(Object param) {
        if (param == null) {
            return 0f;
        }
        try {
            Method m = param.getClass().getMethod("getRadius");
            Object val = m.invoke(param);
            if (val instanceof Number num) {
                return num.floatValue();
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        try {
            Field f = GlassModule.field(param.getClass(), "radius");
            Object val = f.get(param);
            if (val instanceof Number num) {
                return num.floatValue();
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return 0f;
    }

    private static float extractDrawableRadius(Drawable d, Rect bounds, Outline tmpOutline, int depth) {
        if (d == null || depth > 4) {
            return 0f;
        }
        if (d instanceof GradientDrawable gd) {
            if (gd.getShape() == GradientDrawable.OVAL) {
                return Math.min(bounds.width(), bounds.height()) * 0.5f;
            }
            float r = gd.getCornerRadius();
            if (Float.isFinite(r) && r > 0f) {
                return r;
            }
            float[] arr = gd.getCornerRadii();
            if (validPositiveRadii(arr)) {
                return arr[0];
            }
        }
        if (d instanceof DrawableWrapper wrapper) {
            float r = extractDrawableRadius(wrapper.getDrawable(), bounds, tmpOutline, depth + 1);
            if (r > 0f) {
                return r;
            }
        }
        if (d instanceof LayerDrawable layers) {
            for (int i = 0; i < layers.getNumberOfLayers(); i++) {
                float r = extractDrawableRadius(layers.getDrawable(i), bounds, tmpOutline, depth + 1);
                if (r > 0f) {
                    return r;
                }
            }
        }
        Drawable current = d.getCurrent();
        if (current != null && current != d) {
            float r = extractDrawableRadius(current, bounds, tmpOutline, depth + 1);
            if (r > 0f) {
                return r;
            }
        }
        try {
            tmpOutline.setEmpty();
            d.getOutline(tmpOutline);
            float r = tmpOutline.getRadius();
            if (Float.isFinite(r) && r > 0f) {
                return r;
            }
        } catch (RuntimeException ignored) {
        }
        return 0f;
    }

    private static boolean validPositiveRadii(float[] values) {
        if (values == null || values.length != 8) {
            return false;
        }
        boolean anyPositive = false;
        for (float value : values) {
            if (!Float.isFinite(value) || value < 0f) {
                return false;
            }
            if (value > 0f) {
                anyPositive = true;
            }
        }
        return anyPositive;
    }

    void refresh() throws ReflectiveOperationException {
        Object scrim = current.get();
        if (scrim != null && isUnlocked(scrim)) {
            updateMix.invoke(scrim);
        }
    }

    void refreshTheme() throws ReflectiveOperationException {
        Object scrim = current.get();
        if (scrim != null && isUnlocked(scrim)) {
            refreshBehind.invoke(scrim);
            updateMix.invoke(scrim);
        }
    }

    boolean isCurrentUnlocked() throws ReflectiveOperationException {
        Object scrim = current.get();
        return scrim != null && isUnlocked(scrim);
    }

    private boolean isUnlocked(Object scrim) throws ReflectiveOperationException {
        return state.invoke(controller.invoke(scrim)) == unlocked;
    }

    private boolean isThemeBlue(XC_MethodHook.MethodHookParam param) {
        return enabled.getAsBoolean() && !param.hasThrowable()
                && Integer.valueOf(THEME_BLUE).equals(param.getResult());
    }
}
