package io.github.notificationglass;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class HeadsUpAppearance {
    private static final String NOTIFY = "com.oplus.systemui.notification.";
    private static final String ROW = "com.android.systemui.statusbar.notification.row.";
    private static final String MATERIAL = NOTIFY + "row.material.";
    private static final String BLUR = "com.oplusos.systemui.common.blurability.";

    private final Supplier<Style> style;
    private final BooleanSupplier stockContrast;
    private final NotificationOutline outline;
    private final Class<?> rowClass;
    private final Method rowBlurMode;
    private final Method rowColorMode;
    private final Method applyColorMode;
    private final Method colorTransition;
    private final Method statusBarDark;
    private final Field materialController;
    private final Field darkIconDispatcher;
    private final Method getLazy;
    private final Field darkIconIntensity;
    private final Method flowValue;
    private final ScrimCompat.AnimPredicate highGaussian;
    private final ScrimCompat.AnimPredicate middleGaussian;
    private final Method onBannerAdded;
    private final Method onMaterialChanged;
    private final Method getRow;
    private final Method getShowingLayout;
    private final Method getHeadsUpChild;
    private final Method isHeadsUp;
    private final Method baseBackgroundLayer;
    private final Method setBackgroundTint;
    private final Field backgroundTint;
    private final Method getManager;
    private final Method getMaterial;
    private final Method getBlurModeForRow;
    private final Method blurForHeadsUp;
    private final Method cancelBlur;
    private final Method proxyForView;
    private final Method requireProxy;
    private final Method refreshMotionMix;
    private final Method refreshMotionProgress;
    private final Method proxyConfig;
    private final MotionRadiusApi motionRadiusApi;
    private final Method proxyView;
    private final Method getBackend;
    private final Method getBlurDrawable;
    private final Method setBackend;
    private final Method applyConfig;
    private final Method getMix;
    private final Method setMix;
    private final Method resolveMix;
    private final Constructor<?> mixWrapper;
    private final Object params;
    private final Object emptyMixColor;
    private final Object lightBanner;
    private final Object darkBanner;
    private final Object normalLight;
    private final Object normalDark;
    private final Object motion;
    private final Field rowBackground;
    private final Map<Object, BannerMix> mixes = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<View, Boolean> darkTextFallback = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<View, Boolean> fullScreenDarkText = Collections.synchronizedMap(new WeakHashMap<>());
    private WeakReference<Object> currentLayout = new WeakReference<>(null);
    private WeakReference<View> trackedFullScreenBanner = new WeakReference<>(null);
    private int notificationTitleId;

    HeadsUpAppearance(ClassLoader loader, Supplier<Style> style, BooleanSupplier stockContrast,
            NotificationOutline outline)
            throws ReflectiveOperationException {
        this.style = style;
        this.stockContrast = stockContrast;
        this.outline = outline;
        rowClass = GlassModule.load(loader, ROW + "ExpandableNotificationRow");
        getShowingLayout = GlassModule.exact(rowClass, "getShowingLayout");
        getHeadsUpChild = GlassModule.exact(getShowingLayout.getReturnType(), "getHeadsUpChild");
        isHeadsUp = GlassModule.exact(rowClass, "isHeadsUpState");
        rowBackground = GlassModule.field(
                GlassModule.load(loader, ROW + "ActivatableNotificationView"), "mBackgroundNormal");
        Class<?> backgroundView = rowBackground.getType();
        baseBackgroundLayer = GlassModule.exact(backgroundView, "getBaseBackgroundLayer");
        setBackgroundTint = GlassModule.exact(backgroundView, "setTint", int.class);
        backgroundTint = GlassModule.field(backgroundView, "mTintColor");
        Class<?> controller = GlassModule.load(loader, MATERIAL + "NotificationMaterialColorModeController");
        rowBlurMode = GlassModule.exact(controller, "getMaterialBlurModeForRow", rowClass, boolean.class);
        rowColorMode = GlassModule.exact(controller, "getMaterialColorModeForRow", rowClass, boolean.class);
        statusBarDark = GlassModule.exact(controller, "getStatusBarDark");
        flowValue = GlassModule.exact(statusBarDark.getReturnType(), "getValue");
        darkIconDispatcher = GlassModule.field(controller, "sysuiDarkIconDispatcher");
        getLazy = GlassModule.exact(darkIconDispatcher.getType(), "get");
        darkIconIntensity = GlassModule.field(GlassModule.load(loader,
                "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl"), "mDarkIntensity");
        Class<?> colorEngine = GlassModule.load(loader, MATERIAL + "NotificationMaterialColorExImpl");
        materialController = GlassModule.field(colorEngine, "materialColorModeController");
        Class<?> modes = rowBlurMode.getReturnType();
        lightBanner = modes.getField("HEADS_UP_MATERIAL_LIGHT").get(null);
        darkBanner = modes.getField("HEADS_UP_MATERIAL_DARK").get(null);
        Class<?> colors = rowColorMode.getReturnType();
        normalLight = colors.getField("NORMAL_LIGHT").get(null);
        normalDark = colors.getField("NORMAL_DARK").get(null);
        Class<?> applier = GlassModule.load(loader, MATERIAL + "MaterialColorApplier");
        applyColorMode = GlassModule.exact(applier, "applyColorMode", Context.class, rowClass, colors);
        colorTransition = GlassModule.exact(applier, "applyColorTransition", Context.class,
                rowClass, colors, colors, float.class);
        Class<?> scrim = ScrimCompat.loadScrimClass(loader);
        highGaussian = ScrimCompat.resolveGaussianLevel(scrim, "isHighGaussianLevel", false);
        middleGaussian = ScrimCompat.resolveGaussianLevel(scrim, "isMiddleGaussianLevel", false);

        Class<?> layout = GlassModule.load(loader, NOTIFY + "headsup.windowframe.HeadsUpLayout");
        onBannerAdded = GlassModule.exact(layout, "onViewAddedInternal", View.class, String.class);
        onMaterialChanged = GlassModule.exact(layout, "onMaterialColorChanged", boolean.class);
        getRow = GlassModule.exact(layout, "getRow");
        getManager = GlassModule.exact(layout, "getBlurManager");
        getMaterial = GlassModule.exact(layout, "getNotificationMaterialColor");
        getBlurModeForRow = GlassModule.exact(getMaterial.getReturnType(), "getBlurModeForRow",
                rowClass, boolean.class);
        Class<?> manager = getManager.getReturnType();
        blurForHeadsUp = GlassModule.exact(manager, "blurForHeadsUp", View.class, boolean.class);
        cancelBlur = GlassModule.exact(manager, "cancelBlurForHeadsUp", View.class, boolean.class);
        proxyForView = GlassModule.exact(manager, "getBlurProxyForView", View.class);
        Class<?> cardType = GlassModule.load(loader, manager.getName() + "$CardType");
        requireProxy = GlassModule.exact(manager, "requireBlurProxyForView", View.class,
                cardType, float.class, modes);
        Class<?> proxy = proxyForView.getReturnType();
        refreshMotionMix = GlassModule.exact(manager, "refreshMotionMixConfig", proxy, modes);
        refreshMotionProgress = GlassModule.exact(manager, "refreshHeadsUpMotionMixByProgress",
                proxy, float.class);
        proxyConfig = GlassModule.exact(proxy, "getBlurConfig");
        proxyView = GlassModule.exact(proxy, "getView");
        getBackend = GlassModule.exact(proxy, "getBlurType");
        getBlurDrawable = GlassModule.exact(proxy, "getBlurDrawable", Drawable.class);
        setBackend = GlassModule.exact(proxy, "setBlurType", getBackend.getReturnType());
        applyConfig = GlassModule.exact(proxy, "applyBlurConfig");
        motion = GlassModule.load(loader, BLUR + "ViewBlurProxy$BlurType$BlurTypeMotion")
                .getField("INSTANCE").get(null);
        Class<?> config = proxyConfig.getReturnType();
        motionRadiusApi = MotionRadiusApi.resolve(config);
        getMix = GlassModule.exact(config, "getMotionBlurMixConfig");
        setMix = GlassModule.exact(config, "setMotionBlurMixConfig", getMix.getReturnType());
        Class<?> nativeParams = GlassModule.load(loader, NOTIFY + "blur.NotificationBlurMixColorParams");
        params = nativeParams.getField("INSTANCE").get(null);
        Class<?> mixColorClass = GlassModule.load(loader, BLUR + "MixColor");
        emptyMixColor = GlassModule.field(mixColorClass, "EMPTY").get(null);
        resolveMix = GlassModule.exact(nativeParams, "resolveHeadsUpMotionMixColor", float.class);
        mixWrapper = getMix.getReturnType().getConstructor(resolveMix.getReturnType());
    }

    void installThemeColors(IntSupplier accent) {
        Class<?> owner = resolveMix.getDeclaringClass();
        Class<?> mode = rowBlurMode.getReturnType();
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            XC_MethodHook tint = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (style.get() != Style.OFF && !param.hasThrowable()
                            && param.getResult() instanceof Integer original) {
                        param.setResult(ThemeColors.apply(original, accent.getAsInt()));
                    }
                }
            };
            for (String layer : List.of("Top", "Bottom")) {
                GlassModule.addHook(hooks, GlassModule.exact(owner,
                        "resolveHeadsUp" + layer + "LayerColor", mode), tint);
                GlassModule.addHook(hooks, GlassModule.exact(owner,
                        "resolveHeadsUpMotionMix" + layer + "LayerByProgress", float.class), tint);
            }
            GlassModule.deoptimizeIfAvailable(resolveMix);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            hooks.forEach(XC_MethodHook.Unhook::unhook);
            XposedBridge.log(unavailable);
        }
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, rowBlurMode, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (style.get() != Style.OFF && !param.hasThrowable()
                        && isBannerRequest(param) && param.args[0] instanceof View row
                        && canBlur(row.getContext()) && param.getResult() instanceof Enum<?> mode) {
                    if (mode.name().startsWith("NO_BLUR") || mode == lightBanner || mode == darkBanner) {
                        // ColorOS polarity: HEADS_UP_MATERIAL_DARK (progress=1f) is the light frosted
                        // backdrop for dark text ("04.黑色字体"); HEADS_UP_MATERIAL_LIGHT (progress=0f)
                        // is the dark frosted backdrop for white text ("01.白色字体").
                        param.setResult(prefersDarkText(row, param.thisObject) ? darkBanner : lightBanner);
                    }
                }
            }
        });
        GlassModule.addHook(hooks, rowColorMode, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable() || !usesStandardColors(param.getResult())
                        || !(param.args[0] instanceof View row)) {
                    return;
                }
                if (outline.usesLockGlassForRow(row)) {
                    param.setResult(normalDark);
                } else if (correctsText() && isBannerRequest(param)) {
                    param.setResult(bannerPalette(row, param.thisObject));
                }
            }
        });
        GlassModule.addHook(hooks, colorTransition, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(param.args[1] instanceof View row)
                        || !usesStandardColors(param.args[2]) || !usesStandardColors(param.args[3])) {
                    return;
                }
                if (outline.usesLockGlassForRow(row)) {
                    param.args[2] = normalDark;
                    param.args[3] = normalDark;
                    return;
                }
                Object layout = outline.bannerLayout(row);
                if (!correctsText() || layout == null) {
                    return;
                }
                Object palette = bannerPalette(row, controllerForLayout(layout));
                param.args[2] = palette;
                param.args[3] = palette;
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                invalidateBannerAfterColorChange(param);
            }
        });
        GlassModule.addHook(hooks, applyColorMode, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(param.args[1] instanceof View row) || !usesStandardColors(param.args[2])) {
                    return;
                }
                if (outline.usesLockGlassForRow(row)) {
                    param.args[2] = normalDark;
                    return;
                }
                Object layout = outline.bannerLayout(row);
                if (correctsText() && layout != null) {
                    param.args[2] = bannerPalette(row, controllerForLayout(layout));
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                invalidateBannerAfterColorChange(param);
            }
        });
        GlassModule.addHook(hooks, setBackgroundTint, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable() || !stockContrast.getAsBoolean()
                        || !(param.thisObject instanceof View background)
                        || !(background.getParent() instanceof View row) || !rowClass.isInstance(row)) {
                    return;
                }
                Object layout = outline.bannerLayout(background);
                if (layout != null) {
                    boolean darkText = stockUsesDarkText(row);
                    Boolean previous = darkTextFallback.put(row, darkText);
                    if (previous == null || previous != darkText) {
                        onMaterialChanged.invoke(layout, false);
                    }
                }
            }
        });
        GlassModule.addHook(hooks, onBannerAdded, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && rowClass.isInstance(param.args[0])
                        && param.args[0] instanceof View row) {
                    Object layout = param.thisObject;
                    currentLayout = new WeakReference<>(layout);
                    outline.prepareBannerLiveBackdrop(row);
                    if (correctsText() && isLightLandscape(row)) {
                        row.post(() -> refreshLandscapePalette(layout, row));
                    }
                }
            }
        });
        GlassModule.addHook(hooks, blurForHeadsUp, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (style.get() != Style.OFF && !param.hasThrowable()
                        && param.args[0] instanceof View background && rowClass.isInstance(background.getParent())
                        && canBlur(background.getContext())) {
                    adoptSystemBlur(param.thisObject, background);
                }
            }
        });
        GlassModule.addHook(hooks, requireProxy, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (style.get() != Style.OFF && !param.hasThrowable() && param.getResult() != null
                        && param.args[0] instanceof View background && outline.bannerLayout(background) != null
                        && rowClass.isInstance(background.getParent())
                        && getBackend.invoke(param.getResult()) != motion && canBlur(background.getContext())) {
                    blurForHeadsUp.invoke(param.thisObject, background, true);
                }
            }
        });
        GlassModule.addHook(hooks, refreshMotionMix, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object proxy = param.args[0];
                BannerMix mix = mixes.get(proxy);
                if (!param.hasThrowable() && mix != null && isStyledMotion(proxy)) {
                    Object mode = param.args[1];
                    if (mode == lightBanner || mode == darkBanner) {
                        updateMix(proxy, mode == darkBanner ? 1f : 0f);
                        return;
                    }
                    Object config = proxyConfig.invoke(proxy);
                    if (getMix.invoke(config) != mix.installed()) {
                        setMix.invoke(config, mix.installed());
                        applyConfig.invoke(proxy);
                    }
                }
            }
        });
        GlassModule.addHook(hooks, refreshMotionProgress, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object proxy = param.args[0];
                if (!param.hasThrowable() && mixes.containsKey(proxy) && isStyledMotion(proxy)) {
                    updateMix(proxy, (Float) param.args[1]);
                }
            }
        });
        GlassModule.addHook(hooks, cancelBlur, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.args[0] instanceof View background) {
                    outline.releaseBannerLiveBackdrop(background);
                }
                Object proxy = proxyForView.invoke(param.thisObject, param.args[0]);
                if (proxy != null) {
                    releaseMotion(proxy);
                }
            }
        });
    }

    void refresh() {
        try {
            View fullScreenBanner = trackedFullScreenBanner.get();
            if (fullScreenBanner != null) {
                fullScreenBanner.invalidate();
            }
            if (style.get() == Style.OFF) {
                List<Object> active;
                synchronized (mixes) {
                    active = new ArrayList<>(mixes.keySet());
                }
                for (Object proxy : active) {
                    releaseMotion(proxy);
                }
            }
            Object layout = currentLayout.get();
            Object row = layout != null ? getRow.invoke(layout) : null;
            if (row == null) {
                return;
            }
            if (rowBackground.get(row) instanceof View background && outline.bannerLayout(background) == layout) {
                Object manager = getManager.invoke(layout);
                if (manager != null) {
                    blurForHeadsUp.invoke(manager, background, true);
                }
                background.invalidate();
            }
            onMaterialChanged.invoke(layout, false);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    void installFullScreenBannerAppearance(ClassLoader loader, List<XC_MethodHook.Unhook> hooks,
            BooleanSupplier enabled) throws ReflectiveOperationException {
        String packageName = NOTIFY + "interruption.fullscreenbanner.";
        Class<?> controller = GlassModule.load(loader, packageName + "FullScreenBannerColorController");
        Class<?> banner = GlassModule.load(loader, packageName + "view.FullScreenBanner");
        Class<?> container = GlassModule.load(loader, packageName + "view.FullScreenBannerContainer");
        Method apply = GlassModule.exact(controller, "applyColorMode", banner, rowColorMode.getReturnType());
        Method progress = GlassModule.exact(controller, "dispatchProgress", float.class);
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        Field boundBanner = GlassModule.field(controller, "boundBanner");
        Field usesBlur = GlassModule.field(container, "mUseBlurBannerBg");
        Field fullScreenMaterialController = null;
        try {
            fullScreenMaterialController = GlassModule.field(controller, "materialColorModeController");
        } catch (NoSuchFieldException | SecurityException ignored) {
            // Fall back to system night mode if firmware renames the field.
        }
        final Field fsModeControllerField = fullScreenMaterialController;
        GlassModule.addHook(hooks, apply, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.args[0] instanceof View view && enabled.getAsBoolean()
                        && (style.get() != Style.OFF || stockContrast.getAsBoolean() || isLightLandscape(view))) {
                    trackedFullScreenBanner = new WeakReference<>(view);
                    if (style.get() == Style.LIQUID_GLASS) {
                        outline.prepareBannerLiveBackdrop(view);
                    }
                    boolean darkText = fullScreenPrefersDarkText(
                            view, param.thisObject, fsModeControllerField, usesBlur, container);
                    fullScreenDarkText.put(view, darkText);
                    param.args[1] = darkText ? normalLight : normalDark;
                }
            }
        });
        GlassModule.addHook(hooks, progress, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (boundBanner.get(param.thisObject) instanceof WeakReference<?> reference
                        && reference.get() instanceof View view && enabled.getAsBoolean()
                        && (style.get() != Style.OFF || stockContrast.getAsBoolean() || isLightLandscape(view))) {
                    boolean darkText = fullScreenPrefersDarkText(
                            view, param.thisObject, fsModeControllerField, usesBlur, container);
                    fullScreenDarkText.put(view, darkText);
                    param.args[0] = darkText ? 1f : 0f;
                }
            }
        });
        GlassModule.addHook(hooks, drawBackground, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (!banner.isInstance(param.thisObject) || !enabled.getAsBoolean()) {
                    return;
                }
                View view = (View) param.thisObject;
                Style current = style.get();
                if (current == Style.OFF || !container.isInstance(view.getParent())) {
                    return;
                }
                boolean parentUsesBlur = usesBlur.getBoolean(view.getParent());
                boolean darkText = Boolean.TRUE.equals(fullScreenDarkText.getOrDefault(view,
                        current == Style.COLOR
                                ? outline.solidBannerPrefersDarkText(view,
                                        ThemeBackgrounds.systemNight(view.getResources()))
                                : !ThemeBackgrounds.systemNight(view.getResources())));
                if (current == Style.GLASS && parentUsesBlur) {
                    param.setObjectExtra("fullScreenTint", current);
                    param.setObjectExtra("fullScreenDarkText", darkText);
                } else if (outline.drawFullScreenSurface(view, (Canvas) param.args[0], current, darkText, true)) {
                    param.setResult(null);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.getObjectExtra("fullScreenTint") instanceof Style current) {
                    View view = (View) param.thisObject;
                    boolean darkText = Boolean.TRUE.equals(param.getObjectExtra("fullScreenDarkText"));
                    outline.drawFullScreenSurface(view, (Canvas) param.args[0], current, darkText, false);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(controller, "bind", banner));
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(controller, "updateColor", banner));
        GlassModule.deoptimizeIfAvailable(progress);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
    }

    void deoptimizeCallers(Method deopt) throws ReflectiveOperationException {
        deopt.invoke(null, onBannerAdded);
        deopt.invoke(null, GlassModule.exact(onBannerAdded.getDeclaringClass(), "setHeadsUpBlur",
                rowClass, boolean.class));
        Class<?> colorEngine = materialController.getDeclaringClass();
        deopt.invoke(null, GlassModule.exact(colorEngine, "getColorModeForRow", rowClass));
        deopt.invoke(null, GlassModule.exact(colorEngine, "updateNotificationColorMode", rowClass));
    }

    private void adoptSystemBlur(Object manager, View background) throws ReflectiveOperationException {
        Object layout = outline.bannerLayout(background);
        Object proxy = proxyForView.invoke(manager, background);
        if (layout == null || proxy == null) {
            return;
        }
        Object material = getMaterial.invoke(layout);
        if (material == null) {
            return;
        }
        Object mode = getBlurModeForRow.invoke(material, background.getParent(), true);
        if (mode == lightBanner || mode == darkBanner) {
            updateMix(proxy, mode == darkBanner ? 1f : 0f);
            setBackend.invoke(proxy, motion);
            background.invalidate();
        }
    }

    private void updateMix(Object proxy, float progress) throws ReflectiveOperationException {
        if (!Float.isFinite(progress)) {
            return;
        }
        Object config = proxyConfig.invoke(proxy);
        BannerMix previous = mixes.get(proxy);
        Object currentMix = getMix.invoke(config);
        Object originalBackend = previous == null ? getBackend.invoke(proxy) : previous.originalBackend();
        boolean liquid = style.get() == Style.LIQUID_GLASS || style.get() == Style.FLAT_GLASS;
        Object nativeMix = liquid
                ? emptyMixColor
                : resolveMix.invoke(params, Math.max(0f, Math.min(1f, progress)));
        Object nextMix = mixWrapper.newInstance(nativeMix);
        boolean mixChanged = !nextMix.equals(currentMix);
        if (!liquid && !mixChanged && (previous == null || previous.radius() == null)) {
            mixes.putIfAbsent(proxy, new BannerMix(currentMix, currentMix, originalBackend, null));
            return;
        }
        if (mixChanged) {
            setMix.invoke(config, nextMix);
        }
        MotionRadius previousRadius = previous == null ? null : previous.radius();
        MotionRadius radius = liquid ? limitMotionRadius(proxy, config, previousRadius) : null;
        boolean radiusChanged = liquid ? radius != previousRadius && radius != null
                : restoreMotionRadius(config, previousRadius);
        mixes.put(proxy, new BannerMix(previous != null ? previous.original() : currentMix,
                mixChanged ? nextMix : currentMix, originalBackend, radius));
        if ((mixChanged || radiusChanged) && getBackend.invoke(proxy) == motion) {
            applyConfig.invoke(proxy);
        }
    }

    private MotionRadius limitMotionRadius(Object proxy, Object config, MotionRadius previous) {
        if (motionRadiusApi == null) {
            return null;
        }
        try {
            if (!(proxyView.invoke(proxy) instanceof View view)) {
                return previous;
            }
            int current = (Integer) motionRadiusApi.get().invoke(config);
            if (previous != null && previous.config().get() == config && current == previous.installed()) {
                return previous;
            }
            int limit = Math.max(1, Math.round(16f * view.getResources().getDisplayMetrics().density));
            if (current <= limit) {
                return null;
            }
            motionRadiusApi.set().invoke(config, limit);
            return new MotionRadius(new WeakReference<>(config), current, limit);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return previous;
        }
    }

    private boolean restoreMotionRadius(Object config, MotionRadius radius) {
        if (motionRadiusApi == null || radius == null || radius.config().get() != config) {
            return false;
        }
        try {
            if ((Integer) motionRadiusApi.get().invoke(config) == radius.installed()) {
                motionRadiusApi.set().invoke(config, radius.original());
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Keep the system configuration if this firmware rejects the radius update.
        }
        return false;
    }

    private void releaseMotion(Object proxy) throws ReflectiveOperationException {
        BannerMix mix = mixes.remove(proxy);
        if (mix != null) {
            Object config = proxyConfig.invoke(proxy);
            if (getMix.invoke(config) == mix.installed()) {
                setMix.invoke(config, mix.original());
            }
            restoreMotionRadius(config, mix.radius());
            if (getBackend.invoke(proxy) == motion && mix.originalBackend() != null) {
                setBackend.invoke(proxy, mix.originalBackend());
                if (mix.originalBackend() == motion) {
                    applyConfig.invoke(proxy);
                }
            }
        }
    }

    boolean usesDarkBannerText(View row) throws ReflectiveOperationException {
        if (outline.usesLockGlassForRow(row)) {
            return false;
        }
        if (style.get() == Style.COLOR) {
            Boolean cached = darkTextFallback.get(row);
            return cached != null ? cached
                    : outline.solidBannerPrefersDarkText(row, ThemeBackgrounds.systemNight(row.getResources()));
        }
        if (correctsText() && isLightLandscape(row)) {
            return bannerPalette(row, null) == normalLight;
        }
        Object layout = getShowingLayout.invoke(row);
        if (layout != null && getHeadsUpChild.invoke(layout) instanceof View banner) {
            View title = banner.findViewById(android.R.id.title);
            if (!(title instanceof TextView)) {
                if (notificationTitleId == 0) {
                    int id = banner.getResources().getIdentifier("notification_title", "id", ControlActivity.SYSTEM_UI);
                    notificationTitleId = id == 0 ? -1 : id;
                }
                title = notificationTitleId > 0 ? banner.findViewById(notificationTitleId) : null;
            }
            if (title instanceof TextView text && text.getVisibility() == View.VISIBLE) {
                return Color.luminance(text.getCurrentTextColor()) < 0.18f;
            }
        }
        return Boolean.TRUE.equals(darkTextFallback.get(row));
    }

    boolean usesDarkBannerArt(View row) throws ReflectiveOperationException {
        if (!usesDarkBannerText(row)) {
            return true;
        }
        if (stockContrast.getAsBoolean()) {
            Object layout = outline.bannerLayout(row);
            Object controller = layout != null ? controllerForLayout(layout) : null;
            if (controller != null) {
                return darkStatusBarBackground(controller);
            }
        }
        return false;
    }

    Drawable bannerBlurDrawable(Object layout, View background) throws ReflectiveOperationException {
        Object manager = getManager.invoke(layout);
        if (manager == null) {
            return null;
        }
        Object proxy = proxyForView.invoke(manager, background);
        if (proxy != null && getBackend.invoke(proxy) != motion
                && style.get() != Style.OFF && canBlur(background.getContext())) {
            adoptSystemBlur(manager, background);
        }
        return proxy != null && getBackend.invoke(proxy) == motion
                && getBlurDrawable.invoke(proxy, (Object) null) instanceof Drawable blur ? blur : null;
    }

    private boolean isStyledMotion(Object proxy) throws ReflectiveOperationException {
        return style.get() != Style.OFF && getBackend.invoke(proxy) == motion
                && proxyView.invoke(proxy) instanceof View view && outline.bannerLayout(view) != null;
    }

    private boolean correctsText() {
        return style.get() != Style.OFF || stockContrast.getAsBoolean();
    }

    private boolean isBannerRequest(XC_MethodHook.MethodHookParam param) throws ReflectiveOperationException {
        return param.args[0] instanceof View row
                && (Boolean.TRUE.equals(param.args[1]) || outline.bannerLayout(row) != null
                    || Boolean.TRUE.equals(isHeadsUp.invoke(row)));
    }

    private boolean canBlur(Context context) {
        if (highGaussian.method() == null && middleGaussian.method() == null) {
            return true;
        }
        return highGaussian.evaluate(context) || middleGaussian.evaluate(context);
    }

    private void invalidateBannerAfterColorChange(XC_MethodHook.MethodHookParam param)
            throws ReflectiveOperationException {
        if (!param.hasThrowable() && correctsText() && param.args[1] instanceof View row
                && outline.bannerLayout(row) != null && rowBackground.get(row) instanceof View background) {
            background.invalidate();
        }
    }

    private Object controllerForLayout(Object layout) throws ReflectiveOperationException {
        Object engine = getMaterial.invoke(layout);
        return materialController.getDeclaringClass().isInstance(engine) ? materialController.get(engine) : null;
    }

    private Object bannerPalette(View row, Object controller) throws ReflectiveOperationException {
        boolean darkText = stockContrast.getAsBoolean() ? stockUsesDarkText(row) : prefersDarkText(row, controller);
        darkTextFallback.put(row, darkText);
        return darkText ? normalLight : normalDark;
    }

    private void refreshLandscapePalette(Object layout, View row) {
        try {
            if (correctsText() && isLightLandscape(row) && getRow.invoke(layout) == row
                    && !outline.usesLockGlassForRow(row)) {
                onMaterialChanged.invoke(layout, false);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private boolean stockUsesDarkText(View row) throws ReflectiveOperationException {
        if (rowBackground.get(row) instanceof View background) {
            int color = backgroundTint.getInt(background);
            Object drawable = baseBackgroundLayer.invoke(background);
            if (drawable instanceof ColorDrawable solid) {
                color = solid.getColor();
            } else if (drawable instanceof GradientDrawable shape) {
                ColorStateList fill = shape.getColor();
                if (fill != null) {
                    color = fill.getColorForState(background.getDrawableState(), fill.getDefaultColor());
                }
            }
            if (Color.alpha(color) >= 192) {
                return Color.luminance(color) >= .18f;
            }
        }
        return !ThemeBackgrounds.systemNight(row.getResources());
    }

    private boolean fullScreenPrefersDarkText(View view, Object colorController,
            Field fsModeControllerField, Field usesBlur, Class<?> container)
            throws ReflectiveOperationException {
        Object modeController = null;
        if (fsModeControllerField != null && colorController != null) {
            Object lazy = fsModeControllerField.get(colorController);
            if (lazy != null) {
                modeController = getLazy.invoke(lazy);
            }
        }
        boolean darkBackdrop = !isLightLandscape(view) && (modeController != null
                ? darkStatusBarBackground(modeController)
                : ThemeBackgrounds.systemNight(view.getResources()));
        boolean parentUsesBlur = view.getParent() != null && container.isInstance(view.getParent())
                && usesBlur.getBoolean(view.getParent());
        Style current = style.get();
        if (current == Style.OFF) {
            // !bannerSync keeps stock banner surface while currentMaterialColor may still be MATERIAL.
            if (!parentUsesBlur) {
                return !ThemeBackgrounds.systemNight(view.getResources());
            }
            return !darkBackdrop;
        }
        if (current == Style.COLOR) {
            return outline.solidBannerPrefersDarkText(view, darkBackdrop);
        }
        if (isLightLandscape(view)) {
            return true;
        }
        return !darkBackdrop;
    }

    private boolean prefersDarkText(View row, Object controller) throws ReflectiveOperationException {
        if (style.get() == Style.COLOR) {
            boolean darkBackdrop = !isLightLandscape(row) && (controller != null
                    ? darkStatusBarBackground(controller)
                    : ThemeBackgrounds.systemNight(row.getResources()));
            return outline.solidBannerPrefersDarkText(row, darkBackdrop);
        }
        if (isLightLandscape(row)) {
            return true;
        }
        return controller != null ? !darkStatusBarBackground(controller)
                : darkTextFallback.getOrDefault(row, !ThemeBackgrounds.systemNight(row.getResources()));
    }

    private static boolean isLightLandscape(View row) {
        return isLandscape(row) && !ThemeBackgrounds.systemNight(row.getResources());
    }

    private static boolean isLandscape(View view) {
        return view.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private boolean darkStatusBarBackground(Object controller) throws ReflectiveOperationException {
        Object dispatcher = getLazy.invoke(darkIconDispatcher.get(controller));
        if (darkIconIntensity.getDeclaringClass().isInstance(dispatcher)) {
            // Match ColorOS's 0.5 threshold without waiting for its notification coroutine.
            return darkIconIntensity.getFloat(dispatcher) < 0.5f;
        }
        return Boolean.TRUE.equals(flowValue.invoke(statusBarDark.invoke(controller)));
    }


    private static boolean usesStandardColors(Object color) {
        return color instanceof Enum<?> mode && !"UNINITIATED".equals(mode.name());
    }

    private record BannerMix(Object original, Object installed, Object originalBackend, MotionRadius radius) {}

    private record MotionRadius(WeakReference<Object> config, int original, int installed) {}

    private record MotionRadiusApi(Method get, Method set) {
        static MotionRadiusApi resolve(Class<?> config) {
            try {
                return new MotionRadiusApi(GlassModule.exact(config, "getMotionBlurRadius"),
                        GlassModule.exact(config, "setMotionBlurRadius", int.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                return null;
            }
        }
    }
}
