package io.github.notificationglass;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class FluidCloudGlass {
    private static final String PLUGIN_MANAGER =
            "com.oplus.systemui.statusbar.seeding.SeedlingPluginManager";
    private static final String SEEDLING_PLUGIN =
            "com.android.systemui.plugins.statusbar.SeedlingPlugin";
    private static final String CARD_BACKGROUND_VIEW =
            "com.oplus.systemui.plugins.seedling.card.ui.view.CardBackgroundView";
    private static final String CARD_GRADIENT_OVERLAY_VIEW =
            "com.oplus.systemui.plugins.seedling.card.ui.view.CardGradientOverlayView";
    private static final String CARD_VIEW =
            "com.oplus.systemui.plugins.seedling.card.ui.view.CardView";
    private static final String INSTANT_CONTAINER =
            "com.oplus.systemui.plugins.seedling.card.ui.view.InstantContainer";
    private static final String CAPSULE_VIEW =
            "com.oplus.systemui.plugins.seedling.capsule.ui.view.CapsuleView";
    private static final String MEDIA_BACKDROP_BLUR_VIEW =
            "com.oplus.systemui.plugins.shared.template.section.media.BackdropBlurView";
    private static final String OPLUS_VIEW_ROOT_MANAGER =
            "com.oplus.view.ViewRootManager";
    private static final String CLONE_CONTENT_VIEW =
            "com.oplus.systemui.statusbar.notification.customcard.popupmenu.CloneContentView";
    private static final String CLONE_ROUND_CLIP_VIEW =
            "com.oplus.systemui.statusbar.notification.customcard.popupmenu.OplusCustomViewRoundClipView";
    private static final float CARD_LENS_BLUR_DP = 3.0f;
    private static final float CARD_REFRACTION_HEIGHT_DP = 22f;
    private static final float CARD_REFRACTION_AMOUNT_DP = 26f;
    private static final float CARD_DISPERSION = 0.50f;

    private final IntSupplier unlockedStyle;
    private final IntSupplier lockedStyle;
    private final BooleanSupplier isLocked;
    private final LockScreenGlass lockGlass;
    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final HardwareBackdrop liveBlur = new HardwareBackdrop();
    private final LiveScreenBackdrop liveScreen = new LiveScreenBackdrop();
    private final WeakHashMap<ClassLoader, Boolean> hookedLoaders = new WeakHashMap<>();
    private final WeakHashMap<View, State> views = new WeakHashMap<>();
    private final WeakHashMap<View, CardOutlineState> cardOutlines = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> capsules = new WeakHashMap<>();
    private final WeakHashMap<View, SuppressedState> suppressedViews = new WeakHashMap<>();
    private final WeakHashMap<View, Drawable> savedOverlayBackgrounds = new WeakHashMap<>();
    private final WeakHashMap<View, RenderEffect> savedMediaBlurEffects = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> trackedCardViews = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> trackedInstantContainers = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> trackedCloneViews = new WeakHashMap<>();
    private final WeakHashMap<Class<?>, Field> viewRootManagerFields = new WeakHashMap<>();
    private final Rect bounds = new Rect();
    private final Outline probeOutline = new Outline();
    private final Path cardPath = new Path();
    private final float[] glassCorners = new float[4];
    private Field blurCornerField;
    private boolean blurCornerResolved;
    private Method setOplusBlurRadius;
    private Method getOplusBlurRadius;
    private Field oplusBlurRadiusField;
    private boolean blurRadiusGetterResolved;
    private Method setBackdropRenderEffect;
    private Method getGradientOverlay;

    FluidCloudGlass(IntSupplier unlockedStyle, IntSupplier lockedStyle,
            BooleanSupplier isLocked, LockScreenGlass lockGlass) {
        this.unlockedStyle = unlockedStyle;
        this.lockedStyle = lockedStyle;
        this.isLocked = isLocked;
        this.lockGlass = lockGlass;
        this.surfacePaint.setStyle(Paint.Style.FILL);
    }

    private int activeMode() {
        return isLocked.getAsBoolean() ? lockedStyle.getAsInt() : unlockedStyle.getAsInt();
    }

    private boolean interceptsCards() {
        int mode = activeMode();
        return mode == ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS
                || mode == ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS
                || (mode == ThemePreferences.FLUID_CLOUD_STYLE_SYSTEM && isLocked.getAsBoolean());
    }

    private boolean interceptsCapsule() {
        int mode = activeMode();
        return mode == ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS
                || mode == ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS
                || (mode == ThemePreferences.FLUID_CLOUD_STYLE_SYSTEM && isLocked.getAsBoolean());
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> manager = GlassModule.load(loader, PLUGIN_MANAGER);
        Class<?> pluginType = GlassModule.load(loader, SEEDLING_PLUGIN);
        Method connected = GlassModule.exact(manager, "onPluginConnectedImpl", pluginType, Context.class);
        GlassModule.addHook(hooks, connected, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || param.args.length == 0 || param.args[0] == null) {
                    return;
                }
                ClassLoader pluginLoader = param.args[0].getClass().getClassLoader();
                if (pluginLoader != null) {
                    installPluginHooks(pluginLoader);
                }
            }
        });
        installPopupCloneHooks(loader, hooks);
    }

    private void installPopupCloneHooks(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
        try {
            Class<?> cloneClass = GlassModule.load(loader, CLONE_CONTENT_VIEW);
            Method draw = GlassModule.exact(cloneClass, "draw", Canvas.class);
            GlassModule.addHook(hooks, draw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View view)) {
                        return;
                    }
                    if (!interceptsCards()) {
                        restoreSuppressedView(view);
                        if (view.getParent() instanceof View parent
                                && CLONE_ROUND_CLIP_VIEW.equals(parent.getClass().getName())) {
                            restoreSuppressedView(parent);
                        }
                        return;
                    }
                    trackedCloneViews.putIfAbsent(view, Boolean.TRUE);
                    stripViewBackground(view);
                    stripViewShadows(view);
                    if (view.getParent() instanceof View parent
                            && CLONE_ROUND_CLIP_VIEW.equals(parent.getClass().getName())) {
                        trackedCloneViews.putIfAbsent(parent, Boolean.TRUE);
                        stripViewBackground(parent);
                        stripViewShadows(parent);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private void installPluginHooks(ClassLoader pluginLoader) {
        synchronized (hookedLoaders) {
            if (hookedLoaders.containsKey(pluginLoader)) {
                return;
            }
            hookedLoaders.put(pluginLoader, Boolean.TRUE);
        }
        try {
            Class<?> bgClass = Class.forName(CARD_BACKGROUND_VIEW, false, pluginLoader);
            Method draw = GlassModule.exact(bgClass, "draw", Canvas.class);
            Method attach = GlassModule.exact(bgClass, "onAttachedToWindow");
            Method detach = GlassModule.exact(bgClass, "onDetachedFromWindow");
            Method configChanged = optionalMethod(bgClass, "onConfigurationChanged", Configuration.class);
            Method followAlpha = GlassModule.exact(bgClass, "setBlurRadiusFollowAlpha", float.class);
            Method blockState = optionalMethod(bgClass, "getBlockViewState");
            Method getBounds = optionalMethod(bgClass, "getBounds");
            Method setLtrb = optionalMethod(bgClass, "setLeftTopRightBottom", Rect.class);
            getGradientOverlay = optionalMethod(bgClass, "getGradientOverlayView");

            XposedBridge.hookMethod(attach, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof View view)) {
                        return;
                    }
                    State state = views.computeIfAbsent(view, ignored -> new State());
                    boolean active = interceptsCards();
                    syncOverlay(view, active);
                    if (active) {
                        cacheNativeCornerRadius(view, state);
                        disableNativeBlur(view, state);
                        stripCardBackground(view, state);
                        if (activeMode() == ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS) {
                            liveScreen.prepareForShow(view);
                        }
                        view.invalidate();
                    } else {
                        restoreCardBackground(view, state);
                        restoreNativeBlur(view, state.savedBlurRadius);
                        state.savedBlurRadius = -1;
                    }
                }
            });

            if (configChanged != null) {
                XposedBridge.hookMethod(configChanged, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || !(param.thisObject instanceof View view)) {
                            return;
                        }
                        if (interceptsCards()) {
                            State state = views.computeIfAbsent(view, ignored -> new State());
                            syncOverlay(view, true);
                            cacheNativeCornerRadius(view, state);
                            disableNativeBlur(view, state);
                            stripCardBackground(view, state);
                            view.invalidate();
                        } else {
                            State state = views.get(view);
                            if (state != null) {
                                restoreCardBackground(view, state);
                                restoreNativeBlur(view, state.savedBlurRadius);
                                state.savedBlurRadius = -1;
                            }
                            syncOverlay(view, false);
                        }
                    }
                });
            }

            XposedBridge.hookMethod(detach, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View view) {
                        liveBlur.removeBlur(view);
                        liveScreen.releaseTarget(view);
                    }
                }
            });

            XposedBridge.hookMethod(followAlpha, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof View view)) {
                        return;
                    }
                    State state = views.computeIfAbsent(view, ignored -> new State());
                    float raw = (Float) param.args[0];
                    state.followAlpha = Float.isFinite(raw) ? Math.max(0f, Math.min(1f, raw)) : 1f;
                    if (interceptsCards()) {
                        syncOverlay(view, true);
                        disableNativeBlur(view, state);
                        view.invalidate();
                    } else {
                        restoreCardBackground(view, state);
                        restoreNativeBlur(view, state.savedBlurRadius);
                        state.savedBlurRadius = -1;
                        syncOverlay(view, false);
                    }
                }
            });

            XposedBridge.hookMethod(draw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View view)) {
                        return;
                    }
                    State state = views.computeIfAbsent(view, ignored -> new State());
                    if (!interceptsCards()) {
                        liveBlur.removeBlur(view);
                        liveScreen.releaseTarget(view);
                        restoreCardBackground(view, state);
                        restoreNativeBlur(view, state.savedBlurRadius);
                        state.savedBlurRadius = -1;
                        syncOverlay(view, false);
                        syncCardViewOutline(view, 0f, false);
                        return;
                    }
                    applyPendingBounds(view, blockState, getBounds, setLtrb);
                    int width = view.getWidth();
                    int height = view.getHeight();
                    if (width <= 0 || height <= 0) {
                        liveBlur.removeBlur(view);
                        liveScreen.releaseTarget(view);
                        return;
                    }
                    Canvas canvas = (Canvas) param.args[0];
                    if (!canvas.isHardwareAccelerated()) {
                        param.setResult(null);
                        return;
                    }
                    syncOverlay(view, true);
                    cacheNativeCornerRadius(view, state);
                    disableNativeBlur(view, state);
                    stripCardBackground(view, state);
                    liveBlur.removeBlur(view);
                    int alpha = Math.max(0, Math.min(255, Math.round(255f * state.followAlpha)));
                    if (alpha <= 4) {
                        liveScreen.releaseTarget(view);
                        param.setResult(null);
                        return;
                    }
                    bounds.set(0, 0, width, height);
                    float density = view.getResources().getDisplayMetrics().density;
                    float corner = resolveCornerRadius(view, state, bounds, density);
                    syncCardViewOutline(view, corner, true);
                    boolean night = ThemeBackgrounds.systemNight(view.getResources());
                    int mode = activeMode();
                    LiquidGlass.setUniformRadius(glassCorners, corner);
                    cardPath.rewind();
                    cardPath.addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                            corner, corner, Path.Direction.CW);
                    if (mode == ThemePreferences.FLUID_CLOUD_STYLE_SYSTEM) {
                        liveScreen.releaseTarget(view);
                        drawLockedSystemFrost(canvas, view, bounds, cardPath, night, alpha);
                    } else if (mode == ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS) {
                        drawFlatGlassSurface(canvas, view, bounds, cardPath, night, alpha);
                    } else {
                        boolean refracted = drawFullCardLens(view, canvas, alpha);
                        int bodyTint = refracted
                                ? (night ? 0x18101826 : 0x1c101826)
                                : (night ? 0x24101826 : 0x28101826);
                        LiquidGlass.drawSpecularOverlay(canvas, view, bounds, glassCorners, cardPath,
                                true, !refracted, alpha, bodyTint);
                    }
                    param.setResult(null);
                }
            });
            XposedBridge.log("NotificationGlass: FluidCloudGlass hooks installed");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: FluidCloudGlass unavailable");
            XposedBridge.log(error);
        }
        installCapsuleHooks(pluginLoader);
        installReboundMaskHooks(pluginLoader);
    }

    private void installCapsuleHooks(ClassLoader pluginLoader) {
        try {
            Class<?> capsuleClass = Class.forName(CAPSULE_VIEW, false, pluginLoader);
            Method attach = GlassModule.exact(capsuleClass, "onAttachedToWindow");
            Method detach = GlassModule.exact(capsuleClass, "onDetachedFromWindow");
            Method onDraw = GlassModule.exact(capsuleClass, "onDraw", Canvas.class);
            Method setDrawableWidth = optionalMethod(capsuleClass, "setCapsuleDrawableWidth", int.class);

            if (setDrawableWidth != null) {
                XposedBridge.hookMethod(setDrawableWidth, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View view) {
                            syncCapsuleDrawables(view, interceptsCapsule());
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View view) {
                            syncCapsuleDrawables(view, interceptsCapsule());
                        }
                    }
                });
            }

            XposedBridge.hookMethod(attach, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof View view)) {
                        return;
                    }
                    capsules.put(view, Boolean.TRUE);
                    boolean active = interceptsCapsule();
                    syncCapsuleDrawables(view, active);
                    if (active) {
                        if (view.willNotDraw()) {
                            view.setWillNotDraw(false);
                        }
                        if (activeMode() == ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS) {
                            liveScreen.prepareAsync(view);
                        }
                        view.invalidate();
                    }
                }
            });

            XposedBridge.hookMethod(detach, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View view) {
                        liveBlur.removeBlur(view);
                        liveScreen.releaseTarget(view);
                    }
                }
            });

            XposedBridge.hookMethod(onDraw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View view)) {
                        return;
                    }
                    capsules.putIfAbsent(view, Boolean.TRUE);
                    boolean active = interceptsCapsule();
                    syncCapsuleDrawables(view, active);
                    if (!active) {
                        liveBlur.removeBlur(view);
                        liveScreen.releaseTarget(view);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof View view)
                            || !interceptsCapsule()) {
                        return;
                    }
                    Canvas canvas = (Canvas) param.args[0];
                    if (!canvas.isHardwareAccelerated()) {
                        return;
                    }
                    Drawable bg = view.getBackground();
                    Rect bgBounds = bg != null ? bg.getBounds() : null;
                    if (bgBounds != null && !bgBounds.isEmpty()) {
                        bounds.set(bgBounds);
                    } else {
                        bounds.set(0, 0, view.getWidth(), view.getHeight());
                    }
                    if (bounds.width() <= 0 || bounds.height() <= 0) {
                        return;
                    }
                    float corner = Math.min(bounds.width(), bounds.height()) * .5f;
                    boolean night = ThemeBackgrounds.systemNight(view.getResources());
                    int mode = activeMode();
                    liveBlur.removeBlur(view);
                    LiquidGlass.setUniformRadius(glassCorners, corner);
                    cardPath.rewind();
                    cardPath.addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                            corner, corner, Path.Direction.CW);
                    if (mode == ThemePreferences.FLUID_CLOUD_STYLE_SYSTEM) {
                        liveScreen.releaseTarget(view);
                        disableNativeBlur(view);
                        surfacePaint.setColor(0xFF000000);
                        surfacePaint.setAlpha(255);
                        canvas.drawPath(cardPath, surfacePaint);
                    } else if (mode == ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS) {
                        drawFlatGlassSurface(canvas, view, bounds, cardPath, night, 255);
                    } else {
                        boolean refracted = drawFullCardLens(view, canvas, 255);
                        int bodyTint = refracted
                                ? (night ? 0x18101826 : 0x1c101826)
                                : (night ? 0x24101826 : 0x28101826);
                        LiquidGlass.drawSpecularOverlay(canvas, view, bounds, glassCorners, cardPath,
                                true, !refracted, 255, bodyTint);
                    }
                }
            });
            XposedBridge.log("NotificationGlass: FluidCloudGlass capsule hooks installed");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: FluidCloudGlass capsule unavailable");
            XposedBridge.log(error);
        }
    }

    private void installReboundMaskHooks(ClassLoader pluginLoader) {
        try {
            Class<?> cardViewClass = Class.forName(CARD_VIEW, false, pluginLoader);
            Method dispatchDraw = optionalMethod(cardViewClass, "dispatchDraw", Canvas.class);
            if (dispatchDraw != null) {
                XposedBridge.hookMethod(dispatchDraw, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View view) {
                            trackedCardViews.putIfAbsent(view, Boolean.TRUE);
                            boolean active = interceptsCards();
                            if (active) {
                                suppressBlackForeground(view);
                            } else {
                                restoreSuppressedView(view);
                            }
                            syncMediaMasks(view, active);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (interceptsCards() && param.thisObject instanceof View view) {
                            suppressBlackForeground(view);
                        }
                    }
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: FluidCloudGlass CardView hook unavailable");
            XposedBridge.log(error);
        }
        try {
            Class<?> mediaBlurClass = Class.forName(MEDIA_BACKDROP_BLUR_VIEW, false, pluginLoader);
            setBackdropRenderEffect = optionalMethod(mediaBlurClass, "setBackgroundRenderEffect", RenderEffect.class);
            if (setBackdropRenderEffect != null) {
                XposedBridge.hookMethod(setBackdropRenderEffect, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (interceptsCards()) {
                            if (param.thisObject instanceof View view
                                    && param.args[0] instanceof RenderEffect effect) {
                                savedMediaBlurEffects.put(view, effect);
                            }
                            param.args[0] = null;
                        }
                    }
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        try {
            Class<?> instantClass = Class.forName(INSTANT_CONTAINER, false, pluginLoader);
            Method dispatchDraw = optionalMethod(instantClass, "dispatchDraw", Canvas.class);
            Method getInstantView = optionalMethod(instantClass, "getInstantView");
            Method getOldInstantView = optionalMethod(instantClass, "getOldInstantView");
            if (dispatchDraw != null) {
                XposedBridge.hookMethod(dispatchDraw, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!(param.thisObject instanceof View view)) {
                            return;
                        }
                        if (interceptsCards()) {
                            trackedInstantContainers.putIfAbsent(view, Boolean.TRUE);
                            SuppressedState suppressed = suppressedViews.computeIfAbsent(view, ignored -> new SuppressedState());
                            int prevBlur = disableNativeBlur(view);
                            if (prevBlur > 0 && suppressed.savedBlurRadius < 0) {
                                suppressed.savedBlurRadius = prevBlur;
                            }
                            stripViewBackground(view);
                            suppressInstantMasks(view, getInstantView, getOldInstantView);
                        } else {
                            restoreInstantMasks(view, getInstantView, getOldInstantView);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (interceptsCards() && param.thisObject instanceof View view) {
                            suppressInstantMasks(view, getInstantView, getOldInstantView);
                        }
                    }
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: FluidCloudGlass InstantContainer hook unavailable");
            XposedBridge.log(error);
        }
        try {
            Class<?> overlayClass = Class.forName(CARD_GRADIENT_OVERLAY_VIEW, false, pluginLoader);
            Method onSize = optionalMethod(overlayClass, "onSizeChanged", int.class, int.class, int.class, int.class);
            if (onSize != null) {
                XposedBridge.hookMethod(onSize, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (interceptsCards() && param.thisObject instanceof View view) {
                            hideGradientOverlay(view);
                        }
                    }
                });
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private void hideGradientOverlay(View view) {
        if (view == null) {
            return;
        }
        Drawable bg = view.getBackground();
        if (bg != null) {
            savedOverlayBackgrounds.putIfAbsent(view, bg);
            view.setBackground(null);
        }
        if (view.getAlpha() != 0f) {
            view.setAlpha(0f);
        }
        if (view.getVisibility() != View.GONE) {
            view.setVisibility(View.GONE);
        }
    }

    private void suppressInstantMasks(View container, Method getInstant, Method getOldInstant) {
        suppressBlackForeground(container);
        try {
            if (getInstant != null && getInstant.invoke(container) instanceof View child) {
                suppressBlackForeground(child);
            }
            if (getOldInstant != null && getOldInstant.invoke(container) instanceof View oldChild) {
                suppressBlackForeground(oldChild);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private void restoreInstantMasks(View container, Method getInstant, Method getOldInstant) {
        restoreSuppressedView(container);
        try {
            if (getInstant != null && getInstant.invoke(container) instanceof View child) {
                restoreSuppressedView(child);
            }
            if (getOldInstant != null && getOldInstant.invoke(container) instanceof View oldChild) {
                restoreSuppressedView(oldChild);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private void syncMediaMasks(View view, boolean hide) {
        if (view == null) {
            return;
        }
        String className = view.getClass().getName();
        if (CARD_GRADIENT_OVERLAY_VIEW.equals(className)) {
            if (hide) {
                hideGradientOverlay(view);
            } else {
                Drawable savedBg = savedOverlayBackgrounds.remove(view);
                if (savedBg != null && view.getBackground() == null) {
                    view.setBackground(savedBg);
                }
                if (view.getAlpha() != 1f) {
                    view.setAlpha(1f);
                }
                if (view.getVisibility() != View.VISIBLE) {
                    view.setVisibility(View.VISIBLE);
                }
            }
            return;
        }
        if (MEDIA_BACKDROP_BLUR_VIEW.equals(className)) {
            int targetVis = hide ? View.INVISIBLE : View.VISIBLE;
            if (view.getVisibility() != targetVis) {
                view.setVisibility(targetVis);
            }
            float targetAlpha = hide ? 0f : 1f;
            if (view.getAlpha() != targetAlpha) {
                view.setAlpha(targetAlpha);
            }
            if (setBackdropRenderEffect != null) {
                if (hide) {
                    try {
                        setBackdropRenderEffect.invoke(view, (Object) null);
                    } catch (ReflectiveOperationException | RuntimeException ignored) {
                    }
                } else {
                    RenderEffect savedEffect = savedMediaBlurEffects.remove(view);
                    if (savedEffect != null) {
                        try {
                            setBackdropRenderEffect.invoke(view, savedEffect);
                        } catch (ReflectiveOperationException | RuntimeException ignored) {
                        }
                    }
                }
            }
            return;
        }
        if ("overlay".equals(view.getTag())) {
            int targetVis = hide ? View.INVISIBLE : View.VISIBLE;
            if (view.getVisibility() != targetVis) {
                view.setVisibility(targetVis);
            }
            float targetAlpha = hide ? 0f : 1f;
            if (view.getAlpha() != targetAlpha) {
                view.setAlpha(targetAlpha);
            }
            return;
        }
        if (view instanceof ViewGroup group) {
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                syncMediaMasks(group.getChildAt(i), hide);
            }
        }
    }

    private void stripCardBackground(View view, State state) {
        Drawable bg = view.getBackground();
        if (bg != null) {
            if (!state.hasSavedBackground) {
                state.savedBackground = bg;
                state.hasSavedBackground = true;
            }
            view.setBackground(null);
        }
    }

    private static void restoreCardBackground(View view, State state) {
        if (state == null || !state.hasSavedBackground) {
            return;
        }
        if (view.getBackground() == null) {
            view.setBackground(state.savedBackground);
        }
        state.savedBackground = null;
        state.hasSavedBackground = false;
    }

    private void stripViewBackground(View view) {
        Drawable bg = view.getBackground();
        if (bg != null) {
            SuppressedState state = suppressedViews.computeIfAbsent(view, ignored -> new SuppressedState());
            if (!state.hasSavedBackground) {
                state.savedBackground = bg;
                state.hasSavedBackground = true;
            }
            view.setBackground(null);
        }
    }

    private void stripViewShadows(View view) {
        int spot = view.getOutlineSpotShadowColor();
        int ambient = view.getOutlineAmbientShadowColor();
        if (spot != 0 || ambient != 0) {
            SuppressedState state = suppressedViews.computeIfAbsent(view, ignored -> new SuppressedState());
            if (!state.hasSavedShadows) {
                state.savedSpotShadow = spot;
                state.savedAmbientShadow = ambient;
                state.hasSavedShadows = true;
            }
            if (spot != 0) {
                view.setOutlineSpotShadowColor(0);
            }
            if (ambient != 0) {
                view.setOutlineAmbientShadowColor(0);
            }
        }
    }

    private void suppressBlackForeground(View view) {
        if (view == null) {
            return;
        }
        Drawable fg = view.getForeground();
        if (fg != null && fg.getAlpha() != 0) {
            SuppressedState state = suppressedViews.computeIfAbsent(view, ignored -> new SuppressedState());
            if (!state.hasFgAlpha) {
                state.savedFgAlpha = fg.getAlpha();
                state.hasFgAlpha = true;
            }
            fg.mutate().setAlpha(0);
        }
        Drawable bg = view.getBackground();
        if (bg instanceof ColorDrawable && bg.getAlpha() != 0) {
            SuppressedState state = suppressedViews.computeIfAbsent(view, ignored -> new SuppressedState());
            if (!state.hasBgAlpha) {
                state.savedBgAlpha = bg.getAlpha();
                state.hasBgAlpha = true;
            }
            bg.setAlpha(0);
        }
        stripViewShadows(view);
    }

    private void restoreSuppressedView(View view) {
        if (view == null) {
            return;
        }
        SuppressedState state = suppressedViews.remove(view);
        if (state == null) {
            return;
        }
        if (state.hasFgAlpha) {
            Drawable fg = view.getForeground();
            if (fg != null) {
                fg.mutate().setAlpha(state.savedFgAlpha);
            }
        }
        if (state.hasSavedBackground) {
            if (view.getBackground() == null) {
                view.setBackground(state.savedBackground);
            }
        }
        if (state.hasBgAlpha) {
            Drawable bg = view.getBackground();
            if (bg instanceof ColorDrawable) {
                bg.setAlpha(state.savedBgAlpha);
            }
        }
        if (state.hasSavedShadows) {
            view.setOutlineSpotShadowColor(state.savedSpotShadow);
            view.setOutlineAmbientShadowColor(state.savedAmbientShadow);
        }
        if (state.savedBlurRadius > 0) {
            restoreNativeBlur(view, state.savedBlurRadius);
        }
        view.invalidate();
    }

    private void disableNativeBlur(View view, State state) {
        int prev = disableNativeBlur(view);
        if (state != null && prev > 0 && state.savedBlurRadius < 0) {
            state.savedBlurRadius = prev;
        }
    }

    private int disableNativeBlur(View view) {
        int previous = -1;
        try {
            Object manager = resolveViewRootManager(view);
            if (manager != null && setOplusBlurRadius != null) {
                previous = readBlurRadius(manager);
                setOplusBlurRadius.invoke(manager, 0);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return previous;
    }

    private void restoreNativeBlur(View view, int savedRadius) {
        if (savedRadius <= 0) {
            return;
        }
        try {
            Object manager = resolveViewRootManager(view);
            if (manager != null && setOplusBlurRadius != null) {
                setOplusBlurRadius.invoke(manager, savedRadius);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private Object resolveViewRootManager(View view) throws IllegalAccessException {
        Class<?> cls = view.getClass();
        Field field;
        if (viewRootManagerFields.containsKey(cls)) {
            field = viewRootManagerFields.get(cls);
        } else {
            field = null;
            for (Field candidate : cls.getDeclaredFields()) {
                if (OPLUS_VIEW_ROOT_MANAGER.equals(candidate.getType().getName())) {
                    candidate.setAccessible(true);
                    field = candidate;
                    if (setOplusBlurRadius == null) {
                        setOplusBlurRadius = optionalMethod(candidate.getType(), "setBlurRadius", int.class);
                    }
                    if (!blurRadiusGetterResolved) {
                        blurRadiusGetterResolved = true;
                        try {
                            getOplusBlurRadius = optionalMethod(candidate.getType(), "getBlurRadius");
                            if (getOplusBlurRadius == null) {
                                for (Field f : candidate.getType().getDeclaredFields()) {
                                    if (f.getType() == int.class && f.getName().toLowerCase(java.util.Locale.ROOT).contains("blurradius")) {
                                        f.setAccessible(true);
                                        oplusBlurRadiusField = f;
                                        break;
                                    }
                                }
                            }
                        } catch (RuntimeException ignored) {
                        }
                    }
                    break;
                }
            }
            viewRootManagerFields.put(cls, field);
        }
        return field != null ? field.get(view) : null;
    }

    private int readBlurRadius(Object manager) {
        try {
            if (getOplusBlurRadius != null && getOplusBlurRadius.invoke(manager) instanceof Integer value) {
                return value;
            }
            if (oplusBlurRadiusField != null) {
                return oplusBlurRadiusField.getInt(manager);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return -1;
    }

    void refresh() {
        boolean cardActive = interceptsCards();
        boolean capsuleActive = interceptsCapsule();
        if (!cardActive && !capsuleActive) {
            liveBlur.clear();
            liveScreen.clear();
        }
        for (View view : List.copyOf(views.keySet())) {
            if (!cardActive) {
                liveBlur.removeBlur(view);
                liveScreen.releaseTarget(view);
                State state = views.get(view);
                if (state != null) {
                    restoreCardBackground(view, state);
                    restoreNativeBlur(view, state.savedBlurRadius);
                    state.savedBlurRadius = -1;
                }
                syncCardViewOutline(view, 0f, false);
            }
            syncOverlay(view, cardActive);
            view.invalidate();
        }
        for (View view : List.copyOf(capsules.keySet())) {
            if (!capsuleActive) {
                liveBlur.removeBlur(view);
                liveScreen.releaseTarget(view);
            }
            syncCapsuleDrawables(view, capsuleActive);
            if (capsuleActive && view.willNotDraw()) {
                view.setWillNotDraw(false);
            }
            view.invalidate();
        }
        if (!cardActive) {
            for (View card : List.copyOf(trackedCardViews.keySet())) {
                restoreSuppressedView(card);
                syncMediaMasks(card, false);
                card.invalidate();
            }
            for (View container : List.copyOf(trackedInstantContainers.keySet())) {
                restoreSuppressedView(container);
            }
            for (View clone : List.copyOf(trackedCloneViews.keySet())) {
                restoreSuppressedView(clone);
            }
            for (View suppressed : List.copyOf(suppressedViews.keySet())) {
                restoreSuppressedView(suppressed);
            }
            savedOverlayBackgrounds.clear();
            savedMediaBlurEffects.clear();
        }
    }

    private static void syncCapsuleDrawables(View view, boolean hide) {
        int target = hide ? 0 : 255;
        Drawable bg = view.getBackground();
        if (bg != null && bg.getAlpha() != target) {
            bg.mutate().setAlpha(target);
        }
        Drawable fg = view.getForeground();
        if (fg != null && fg.getAlpha() != target) {
            fg.mutate().setAlpha(target);
        }
    }

    private void applyPendingBounds(View view, Method blockState, Method getBounds, Method setLtrb) {
        if (blockState == null || getBounds == null || setLtrb == null) {
            return;
        }
        try {
            if (Boolean.TRUE.equals(blockState.invoke(view))
                    && getBounds.invoke(view) instanceof Rect rect) {
                setLtrb.invoke(view, rect);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private void syncOverlay(View view, boolean hide) {
        Method getter = getGradientOverlay;
        if (getter == null) {
            return;
        }
        try {
            if (getter.invoke(view) instanceof View overlay) {
                float targetAlpha = hide ? 0f : 1f;
                if (overlay.getAlpha() != targetAlpha) {
                    overlay.setAlpha(targetAlpha);
                }
                int targetVis = hide ? View.INVISIBLE : View.VISIBLE;
                if (overlay.getVisibility() != targetVis) {
                    overlay.setVisibility(targetVis);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private void cacheNativeCornerRadius(View view, State state) {
        if (view == null || state == null) {
            return;
        }
        Drawable bg = view.getBackground();
        if (bg == null) {
            return;
        }
        if (!blurCornerResolved) {
            blurCornerResolved = true;
            blurCornerField = findFloatField(bg.getClass(), "mCornerRadiusTL", "mCornerRadius");
        }
        if (blurCornerField != null && blurCornerField.getDeclaringClass().isInstance(bg)) {
            try {
                float nativeRadius = blurCornerField.getFloat(bg);
                if (Float.isFinite(nativeRadius) && nativeRadius > 1f) {
                    state.nativeCornerRadius = nativeRadius;
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
    }

    private float resolveCornerRadius(View view, State state, Rect area, float density) {
        float maxRadius = Math.min(area.width(), area.height()) * .5f;
        if (state != null && Float.isFinite(state.nativeCornerRadius) && state.nativeCornerRadius > 1f) {
            return Math.min(adjustSmoothCornerRadius(state.nativeCornerRadius, density), maxRadius);
        }
        View cardView = findEnclosingCardView(view);
        if (cardView != null && cardView.getWidth() > 0 && cardView.getHeight() > 0) {
            CardOutlineState cs = cardOutlines.get(cardView);
            ViewOutlineProvider provider = cs != null && cs.originalProvider != null
                    ? cs.originalProvider
                    : cardView.getOutlineProvider();
            if (provider != null && provider != ViewOutlineProvider.BACKGROUND
                    && provider != ViewOutlineProvider.BOUNDS) {
                try {
                    probeOutline.setEmpty();
                    provider.getOutline(cardView, probeOutline);
                    float outlineRadius = probeOutline.getRadius();
                    if (Float.isFinite(outlineRadius) && outlineRadius > 1f) {
                        return Math.min(adjustSmoothCornerRadius(outlineRadius, density), maxRadius);
                    }
                } catch (RuntimeException ignored) {
                }
            }
        }
        return Math.min(maxRadius, 26f * density);
    }

    private static float adjustSmoothCornerRadius(float radiusPx, float density) {
        // ColorOS smoothG2 squircle (e.g. 39dp, weight=3) has its 45-deg corner at ~0.75x circular radius.
        if (radiusPx >= 32f * density) {
            return radiusPx * 0.75f;
        }
        return radiusPx;
    }

    private static View findEnclosingCardView(View view) {
        View current = view;
        for (int depth = 0; depth < 3 && current != null; depth++) {
            if (current.getParent() instanceof View parent) {
                if (CARD_VIEW.equals(parent.getClass().getName())) {
                    return parent;
                }
                current = parent;
            } else {
                break;
            }
        }
        return null;
    }

    private void syncCardViewOutline(View bgView, float corner, boolean active) {
        View cardView = findEnclosingCardView(bgView);
        if (cardView == null) {
            return;
        }
        if (!active) {
            CardOutlineState cs = cardOutlines.remove(cardView);
            if (cs != null && cs.originalProvider != null
                    && cardView.getOutlineProvider() == cs.glassProvider) {
                cardView.setOutlineProvider(cs.originalProvider);
                cardView.invalidateOutline();
            }
            return;
        }
        CardOutlineState cs = cardOutlines.get(cardView);
        if (cs == null) {
            cs = new CardOutlineState();
            cs.originalProvider = cardView.getOutlineProvider();
            final CardOutlineState stateRef = cs;
            cs.glassProvider = new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline outline) {
                    int l = 0;
                    int t = 0;
                    int r = v.getWidth();
                    int b = v.getHeight();
                    View bg = stateRef.bgView;
                    if (bg != null && bg.getParent() == v && bg.getWidth() > 0 && bg.getHeight() > 0) {
                        l = bg.getLeft();
                        t = bg.getTop();
                        r = bg.getRight();
                        b = bg.getBottom();
                    }
                    if (r > l && b > t) {
                        float maxR = Math.min(r - l, b - t) * .5f;
                        outline.setRoundRect(l, t, r, b, Math.min(stateRef.corner, maxR));
                    }
                }
            };
            cardOutlines.put(cardView, cs);
        }
        cs.bgView = bgView;
        boolean changed = Math.abs(cs.corner - corner) > 0.5f;
        cs.corner = corner;
        if (cardView.getOutlineProvider() != cs.glassProvider) {
            ViewOutlineProvider current = cardView.getOutlineProvider();
            if (current != null) {
                cs.originalProvider = current;
            }
            cardView.setOutlineProvider(cs.glassProvider);
            changed = true;
        }
        if (!cardView.getClipToOutline()) {
            cardView.setClipToOutline(true);
            changed = true;
        }
        if (changed) {
            cardView.invalidateOutline();
        }
    }

    private void drawLockedSystemFrost(Canvas canvas, View view, Rect area, Path mask,
            boolean night, int alpha) {
        int save = canvas.save();
        try {
            canvas.clipPath(mask);
            if (lockGlass != null) {
                lockGlass.drawFrostedBackdrop(canvas, view);
            }
            int frost = night ? 0x3414181F : 0x2A14181F;
            surfacePaint.setColor(frost);
            surfacePaint.setAlpha(((frost >>> 24) & 0xff) * alpha / 255);
            canvas.drawRect(area, surfacePaint);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void drawFlatGlassSurface(Canvas canvas, View view, Rect area, Path mask,
            boolean night, int alpha) {
        boolean locked = isLocked.getAsBoolean();
        boolean drawn = LiquidGlass.drawFlatGlassBackdrop(canvas, view, area, mask, alpha,
                (recording, padded) -> locked && lockGlass != null
                        ? lockGlass.drawLiveBackdrop(recording, view)
                        : liveScreen.drawLensBackdrop(recording, padded, view, 0, 0));
        if (!drawn && locked && lockGlass != null) {
            int fallbackSave = canvas.save();
            try {
                canvas.clipPath(mask);
                lockGlass.drawFrostedBackdrop(canvas, view);
            } finally {
                canvas.restoreToCount(fallbackSave);
            }
        }
        int backingSave = canvas.save();
        try {
            canvas.clipPath(mask);
            int backing = night ? 0x20101826 : 0x28141E2E;
            surfacePaint.setColor(backing);
            surfacePaint.setAlpha(((backing >>> 24) & 0xff) * alpha / 255);
            canvas.drawRect(area, surfacePaint);
        } finally {
            canvas.restoreToCount(backingSave);
        }
        LiquidGlass.drawFlatGlassOverlay(canvas, view, area, mask, alpha, false);
    }

    private boolean drawFullCardLens(View view, Canvas canvas, int alpha) {
        return LiquidGlass.drawRefractedBackdrop(canvas, view, bounds,
                glassCorners, cardPath, CARD_LENS_BLUR_DP,
                CARD_REFRACTION_HEIGHT_DP, CARD_REFRACTION_AMOUNT_DP, CARD_DISPERSION, alpha,
                (recording, padded) -> liveScreen.drawLensBackdrop(recording, padded, view, 0, 0));
    }

    private static Method optionalMethod(Class<?> type, String name, Class<?>... params) {
        try {
            return GlassModule.exact(type, name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static Field findFloatField(Class<?> type, String... names) {
        for (String name : names) {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                try {
                    Field field = current.getDeclaredField(name);
                    if (field.getType() == float.class) {
                        field.setAccessible(true);
                        return field;
                    }
                } catch (NoSuchFieldException ignored) {
                }
            }
        }
        return null;
    }

    private static final class State {
        float followAlpha = 1f;
        float nativeCornerRadius = 0f;
        boolean hasSavedBackground;
        Drawable savedBackground;
        int savedBlurRadius = -1;
    }

    private static final class SuppressedState {
        boolean hasFgAlpha;
        int savedFgAlpha;
        boolean hasBgAlpha;
        int savedBgAlpha;
        boolean hasSavedBackground;
        Drawable savedBackground;
        boolean hasSavedShadows;
        int savedSpotShadow;
        int savedAmbientShadow;
        int savedBlurRadius = -1;
    }

    private static final class CardOutlineState {
        ViewOutlineProvider originalProvider;
        ViewOutlineProvider glassProvider;
        View bgView;
        float corner;
    }
}
