package io.github.notificationglass;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewParent;
import android.widget.ProgressBar;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;

final class ControlCenterSliders {
    private static final String SEEK = "com.oplus.systemui.qs.base.seek.";
    private static final Paint WHITE_ICON_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    static {
        WHITE_ICON_PAINT.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
    }
    private final Class<?> containerClass;
    private final Class<?> brightnessIcon;
    private final Class<?> volumeIcon;
    private final Method draw;
    private final Method volumeIconDraw;
    private final Method updateTrackColor;
    private final Method getSlider;
    private final Method getToggle;
    private final Method getTrackBounds;
    private final Method setInactiveTrack;
    private final Method updateInactiveTrackBounds;
    private final Method getAutoMode;
    private final Method setAutoMode;
    private final Method setContainerCornerRadius;
    private final Method updateContainerCornerRadius;
    private final Method getSliderBgRadius;
    private final Method getSliderProgressRadius;
    private final Method updateVolume;
    private final Method updateVolumeAnimated;
    private final Method getLevel;
    private final Method getZenMuted;
    private final Field volumeState;
    private final Field inactiveThemeTrack;
    private final Field detailSlider;
    private final Field supportsMixColor;
    private final Predicate<Resources> usesTheme;
    private final Predicate<Resources> managedTheme;
    private final BooleanSupplier artEnabled;
    private final ThemeBackgrounds backgrounds;
    private final DecorationArt art;
    private final Supplier<LockWallpaper> wallpaperSupplier;
    private LiquidHooks liquidHooks;
    private final WeakHashMap<View, DecorationArt.Stamp> sliders = new WeakHashMap<>();
    private final Set<View> trackedSliders = Collections.newSetFromMap(new WeakHashMap<>());
    private final WeakHashMap<View, Boolean> sliderStates = new WeakHashMap<>();
    private final WeakHashMap<View, Drawable> originalTracks = new WeakHashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<Class<?>, List<Field>> progressColorFields =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<Class<?>, List<Field>> progressPaintFields =
            new java.util.concurrent.ConcurrentHashMap<>();

    ControlCenterSliders(ClassLoader loader, Predicate<Resources> usesTheme,
            Predicate<Resources> managedTheme, BooleanSupplier artEnabled,
            ThemeBackgrounds backgrounds, DecorationArt art,
            Supplier<LockWallpaper> wallpaperSupplier)
            throws ReflectiveOperationException {
        this.usesTheme = usesTheme;
        this.managedTheme = managedTheme;
        this.artEnabled = artEnabled;
        this.backgrounds = backgrounds;
        this.art = art;
        this.wallpaperSupplier = wallpaperSupplier;
        containerClass = GlassModule.load(loader, SEEK + "OplusQsBaseToggleSliderLayout");
        brightnessIcon = GlassModule.load(loader, SEEK + "ClipBrightnessView");
        volumeIcon = GlassModule.load(loader, SEEK + "OplusQsVolumeIconView");
        Class<?> slider = GlassModule.load(loader, SEEK + "OplusQsVerticalSeekBar");
        Class<?> volume = GlassModule.load(loader, "com.android.systemui.plugins.qs.QSVolume$VolumeState");
        draw = GlassModule.exact(slider, "onDraw", Canvas.class);
        volumeIconDraw = findOnDraw(volumeIcon);
        updateTrackColor = GlassModule.exact(slider, "updateColor", boolean.class, boolean.class);
        getSlider = GlassModule.exact(containerClass, "getSlider");
        getToggle = GlassModule.exact(containerClass, "getToggleView");
        getTrackBounds = GlassModule.exact(slider, "getBackgroundRect");
        setInactiveTrack = GlassModule.exact(slider.getSuperclass(), "setInactiveTrackDrawable", Drawable.class);
        updateInactiveTrackBounds = GlassModule.exact(slider, "setInactiveDrawableBounds", Drawable.class);
        getAutoMode = GlassModule.exact(brightnessIcon, "getAutoMode");
        setAutoMode = GlassModule.exact(brightnessIcon, "setAutoMode", boolean.class);
        setContainerCornerRadius = findMethod(containerClass, "setCornerRadius", float.class);
        updateContainerCornerRadius = findMethod(containerClass, "updateCornerRadius");
        getSliderBgRadius = findMethod(slider, "getBackgroundRadius");
        getSliderProgressRadius = findMethodPrefix(slider, "getCurProgressRadius");
        updateVolume = GlassModule.exact(volumeIcon, "updateIconState", volume);
        updateVolumeAnimated = GlassModule.exact(volumeIcon, "updateIconState", volume, boolean.class);
        getLevel = GlassModule.exact(volume, "getLevel");
        getZenMuted = GlassModule.exact(volume, "getZenMuted");
        volumeState = GlassModule.field(volumeIcon, "qsVolumeState");
        inactiveThemeTrack = GlassModule.field(slider, "inactiveThemeDrawable");
        detailSlider = GlassModule.field(slider, "isDetailToggle");
        supportsMixColor = GlassModule.field(slider, "isSupportMixColor");
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, updateTrackColor, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    applyTrackDrawable((View) param.thisObject, null);
                }
            }
        });
        GlassModule.addHook(hooks, updateInactiveTrackBounds, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable() && param.thisObject instanceof View slider
                        && param.args[0] instanceof Drawable drawable) {
                    fitInactiveTrackBounds(slider, drawable);
                }
            }
        });
        GlassModule.addHook(hooks, draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.thisObject instanceof View slider) {
                    boolean detail = detailSlider.getBoolean(slider);
                    if (!detail) {
                        if (trackedSliders.add(slider)) {
                            syncSliderGlow(slider, container(slider));
                        }
                    }
                    Object raw = inactiveThemeTrack.get(slider);
                    if (raw instanceof Drawable drawable) {
                        fitInactiveTrackBounds(slider, drawable);
                    }
                    if (!detail && backgrounds.tileLiquidGlass() && artEnabled.getAsBoolean()
                            && usesTheme.test(slider.getResources())
                            && slider.getWidth() > 0 && slider.getHeight() > 0
                            && param.args[0] instanceof Canvas canvas) {
                        int layer = canvas.saveLayerAlpha(0, 0, slider.getWidth(), slider.getHeight(), 196);
                        param.setObjectExtra("ng_slider_glass_layer", layer);
                    }
                    if (liquidHooks != null) liquidHooks.begin(param, slider);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (liquidHooks != null) liquidHooks.finish(param);
                Object saved = param.getObjectExtra("ng_slider_glass_layer");
                if (saved instanceof Integer count && param.args[0] instanceof Canvas canvas) {
                    canvas.restoreToCount(count);
                }
                if (!param.hasThrowable()) {
                    drawBackdrop((ProgressBar) param.thisObject, (Canvas) param.args[0]);
                }
            }
        });
        XC_MethodHook stateChanged = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable()) {
                    return;
                }
                View iconView = (View) param.thisObject;
                iconView.invalidate();
                View parent = container(iconView);
                if (parent != null && getSlider.invoke(parent) instanceof View slider) {
                    applyTrackDrawable(slider, null);
                    slider.invalidate();
                }
            }
        };
        GlassModule.addHook(hooks, setAutoMode, stateChanged);
        GlassModule.addHook(hooks, updateVolume, stateChanged);
        GlassModule.addHook(hooks, updateVolumeAnimated, stateChanged);
        if (setContainerCornerRadius != null) {
            GlassModule.addHook(hooks, setContainerCornerRadius, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View view && backgrounds.cornerRadiusDp() > 0
                            && artEnabled.getAsBoolean() && usesTheme.test(view.getResources())) {
                        float r = sliderCornerPx(view);
                        if (r > 0f) {
                            param.args[0] = r;
                        }
                    }
                }
            });
        }
        XC_MethodHook sliderRadiusHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable() && param.thisObject instanceof View slider
                        && !detailSlider.getBoolean(slider)
                        && backgrounds.cornerRadiusDp() > 0 && artEnabled.getAsBoolean()
                        && usesTheme.test(slider.getResources())) {
                    float r = sliderCornerPx(slider);
                    if (r > 0f) {
                        param.setResult(r);
                    }
                }
            }
        };
        if (getSliderBgRadius != null) {
            GlassModule.addHook(hooks, getSliderBgRadius, sliderRadiusHook);
        }
        if (getSliderProgressRadius != null) {
            GlassModule.addHook(hooks, getSliderProgressRadius, sliderRadiusHook);
        }
        if (volumeIconDraw != null) {
            GlassModule.addHook(hooks, volumeIconDraw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!volumeIcon.isInstance(param.thisObject)) {
                        return;
                    }
                    View view = (View) param.thisObject;
                    if (!backgrounds.dark(view.getResources()) || !isVolumeActive(view)) {
                        return;
                    }
                    Canvas canvas = (Canvas) param.args[0];
                    int w = view.getWidth();
                    int h = view.getHeight();
                    if (w > 0 && h > 0) {
                        param.setObjectExtra("ng_vol_layer",
                                canvas.saveLayer(0, 0, w, h, WHITE_ICON_PAINT));
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object saved = param.getObjectExtra("ng_vol_layer");
                    if (saved instanceof Integer count) {
                        ((Canvas) param.args[0]).restoreToCount(count);
                    }
                }
            });
        }
        try {
            liquidHooks = new LiquidHooks();
            liquidHooks.install(hooks);
        } catch (RuntimeException | LinkageError ignored) {}
    }

    private final class LiquidHooks {
        private final Class<?> sliderType = draw.getDeclaringClass();
        private final Class<?> base = sliderType.getSuperclass();
        private final SliderLiquidController controller = new SliderLiquidController(backgrounds);
        private final Field scale = optional(base, "mScale");
        private final Field bounds = optional(base, "mClipProgressRect");
        private final Field radius = optional(base, "mCurProgressRadius");
        private final Field show = optional(base, "mShowProgress");
        private final Field thumb = optional(base, "mShowThumb");
        private final Field text = optional(base, "mShowText");
        private final Field stroke = optional(sliderType, "showBackgroundStroke");
        private final Object[] noArgs = new Object[0];
        private final ThreadLocal<ArrayDeque<XC_MethodHook.MethodHookParam>> scopes = new ThreadLocal<>();

        private XC_MethodHook.MethodHookParam currentScope() {
            ArrayDeque<XC_MethodHook.MethodHookParam> stack = scopes.get();
            return stack == null ? null : stack.peek();
        }

        private Field optional(Class<?> owner, String name) {
            try {
                return GlassModule.field(owner, name);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError absent) {
                return null;
            }
        }

        void install(List<XC_MethodHook.Unhook> hooks) {
            if (bounds == null || show == null || radius == null) return;
            gate(hooks, "com.oplus.systemui.qs.OplusQSImpl", "setQsVisible", 0);
            gate(hooks, "com.android.systemui.qs.deprecated.QSImpl", "setExpanded", 1);
            gate(hooks, sliderType.getName(), "onVisibilityAggregated", 2);
            active(hooks, base, "drawActiveTrack");
            active(hooks, sliderType, "drawActiveMixColorTrack");
        }

        private void gate(List<XC_MethodHook.Unhook> hooks, String type, String name, int kind) {
            try {
                Class<?> owner = GlassModule.load(sliderType.getClassLoader(), type);
                Method method = GlassModule.exact(owner, name, boolean.class);
                GlassModule.addHook(hooks, method, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            boolean value = !param.hasThrowable() && Boolean.TRUE.equals(param.args[0]);
                            if (kind == 2) controller.visibility((View) param.thisObject, value);
                            else controller.gate(kind, value);
                        } catch (RuntimeException | LinkageError ignored) {
                            controller.refresh();
                        }
                    }
                });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        }

        private void active(List<XC_MethodHook.Unhook> hooks, Class<?> owner, String name) {
            try {
                Method method = GlassModule.exact(owner, name, Canvas.class);
                GlassModule.addHook(hooks, method, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) {
                        MethodHookParam scope = currentScope();
                        if (scope == null || scope.thisObject != param.thisObject
                                || !sliderType.isInstance(param.thisObject)
                                || !(param.thisObject instanceof ProgressBar view)
                                || !(param.args[0] instanceof Canvas canvas)) return;
                        try {
                            if (render(scope, view, canvas)) {
                                param.setResult(null);
                            }
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                            restore(scope);
                            controller.remove(view);
                        }
                    }
                });
                GlassModule.deoptimizeIfAvailable(GlassModule.exact(owner, "onDraw", Canvas.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        }

        void begin(XC_MethodHook.MethodHookParam param, View view) {
            if (backgrounds.sliderLiquidEffect() && param.getObjectExtra("ng_slider_glass_layer") != null) {
                ArrayDeque<XC_MethodHook.MethodHookParam> stack = scopes.get();
                if (stack == null) {
                    stack = new ArrayDeque<>();
                    scopes.set(stack);
                }
                stack.push(param);

            } else {
                controller.remove(view);
            }
        }

        void finish(XC_MethodHook.MethodHookParam param) {
            ArrayDeque<XC_MethodHook.MethodHookParam> stack = scopes.get();
            if (stack == null || !stack.contains(param)) return;
            while (!stack.isEmpty()) {
                XC_MethodHook.MethodHookParam top = stack.pop();
                restore(top);
                if (top == param) {
                    break;
                }
            }
            if (stack.isEmpty()) {
                scopes.remove();
            }


            if (param.getObjectExtra("ng_slider_liquid") == null && param.getObjectExtra("ng_liquid_idle") == null
                    && param.thisObject instanceof View view) {
                controller.remove(view);
            }
        }

        private void restore(XC_MethodHook.MethodHookParam param) {
            if (stroke != null && Boolean.TRUE.equals(param.getObjectExtra("ng_liquid_stroke"))) {
                try {
                    stroke.setBoolean(param.thisObject, true);
                } catch (ReflectiveOperationException | RuntimeException ignored) {}
            }
        }

        private boolean render(XC_MethodHook.MethodHookParam scope, ProgressBar view, Canvas canvas) throws ReflectiveOperationException {
            if (!show.getBoolean(view) || (thumb != null && thumb.getBoolean(view))
                    || (text != null && text.getBoolean(view))
                    || !(bounds.get(view) instanceof Rect rect) || rect.isEmpty()) return false;
            View parent = container(view);
            if (parent == null || getSlider.invoke(parent, noArgs) != view) return false;
            Object icon = getToggle.invoke(parent, noArgs);
            boolean light = brightnessIcon.isInstance(icon);
            if (!light && !volumeIcon.isInstance(icon)) return false;
            boolean mirror = false, qs = false;
            for (ViewParent p = parent.getParent(); p != null; p = p.getParent()) {
                String name = p.getClass().getName();
                if (name.endsWith(".BrightnessMirrorContainer")) mirror = true;
                if (name.endsWith(".OplusQsBrightnessVolumeLayout") || name.endsWith(".OplusQSRootView")) qs = true;
            }
            if (mirror ? !light : !qs) return false;
            float fraction = scale == null || scale.getType() != float.class ? Float.NaN : scale.getFloat(view);
            if (!Float.isFinite(fraction)) {
                float min = view.getMin(), max = view.getMax();
                if (max <= min) return false;
                fraction = (view.getProgress() - min) / (max - min);
            }
            fraction = Math.max(0, Math.min(1, fraction));
            float r = backgrounds.cornerRadiusDp() > 0 ? sliderCornerPx(view) : radius.getFloat(view);
            if (!Float.isFinite(r) || r < 0) return false;
            r = Math.min(r, Math.min(rect.width(), rect.height()) * .5f);
            SliderLiquidState state = controller.bind(view, light, mirror, fraction);
            if (state == null) {
                scope.setObjectExtra("ng_liquid_idle", Boolean.TRUE);
                return false;
            }
            if (stroke != null && stroke.getBoolean(view)) {
                scope.setObjectExtra("ng_liquid_stroke", Boolean.TRUE);
                stroke.setBoolean(view, false);
            }
            state.renderer.draw(view, canvas, rect, r, fraction, state.physics, backgrounds);
            scope.setObjectExtra("ng_slider_liquid", state.renderer);
            return true;
        }
    }

    private boolean isVolumeActive(View icon) {
        try {
            View parent = container(icon);
            ProgressBar slider = parent != null && getSlider.invoke(parent) instanceof ProgressBar pb
                    ? pb : null;
            return volumeOn(icon, slider);
        } catch (ReflectiveOperationException ignored) {
            return true;
        }
    }

    private static Method findOnDraw(Class<?> type) {
        for (Class<?> cur = type; cur != null && cur != View.class; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getDeclaredMethod("onDraw", Canvas.class);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // continue up hierarchy
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // continue
            }
        }
        return null;
    }

    private static Method findMethodPrefix(Class<?> type, String prefix) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            for (Method m : cur.getDeclaredMethods()) {
                if (m.getName().startsWith(prefix) && m.getParameterCount() == 0) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        return null;
    }

    private float sliderCornerPx(View view) {
        int dp = backgrounds.cornerRadiusDp();
        if (dp <= 0) {
            return 0f;
        }
        float px = dp * view.getResources().getDisplayMetrics().density;
        int w = view.getWidth();
        int h = view.getHeight();
        return (w > 0 && h > 0) ? Math.min(px, Math.min(w, h) * 0.5f) : px;
    }

    private void fitInactiveTrackBounds(View slider, Drawable drawable) throws ReflectiveOperationException {
        if (detailSlider.getBoolean(slider)) {
            return;
        }
        Resources resources = slider.getResources();
        boolean managed = managedTheme.test(resources);
        boolean cornerReshape = !managed && artEnabled.getAsBoolean()
                && backgrounds.cornerRadiusDp() > 0 && backgrounds.isApplied()
                && !ThemeBackgrounds.systemNight(resources) && usesTheme.test(resources);
        boolean dimIndicator = usesTheme.test(resources)
                && (backgrounds.autoBrightnessDim() || backgrounds.muteVolumeDim());
        if (!managed && !cornerReshape && !dimIndicator) {
            return;
        }
        Rect rect = (Rect) getTrackBounds.invoke(slider);
        if (rect != null && !rect.isEmpty()) {
            if (!rect.equals(drawable.getBounds())) {
                drawable.setBounds(rect);
            }
            return;
        }
        int w = slider.getWidth();
        int h = slider.getHeight();
        if (w > 0 && h > 0) {
            Rect cur = drawable.getBounds();
            if (cur.left != 0 || cur.top != 0 || cur.right != w || cur.bottom != h) {
                drawable.setBounds(0, 0, w, h);
            }
        }
    }

    private void syncSliderCorner(View slider, View parentContainer) {
        try {
            if (parentContainer != null) {
                if (backgrounds.cornerRadiusDp() > 0 && artEnabled.getAsBoolean()
                        && usesTheme.test(parentContainer.getResources())
                        && setContainerCornerRadius != null) {
                    setContainerCornerRadius.invoke(parentContainer, sliderCornerPx(parentContainer));
                } else if (updateContainerCornerRadius != null) {
                    updateContainerCornerRadius.invoke(parentContainer);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // fallback to outline clipping
        }
    }

    private void drawBackdrop(ProgressBar slider, Canvas canvas) throws ReflectiveOperationException {
        if (detailSlider.getBoolean(slider) || !usesTheme.test(slider.getResources())) {
            return;
        }
        View parent = container(slider);
        Object icon = parent == null ? null : getToggle.invoke(parent);
        boolean brightness = brightnessIcon.isInstance(icon);
        if (!brightness && !volumeIcon.isInstance(icon)) {
            return;
        }
        boolean active = brightness ? Boolean.TRUE.equals(getAutoMode.invoke(icon))
                : volumeOn(icon, slider);
        if (!Boolean.valueOf(active).equals(sliderStates.get(slider))) {
            applyTrackDrawable(slider, active);
        }
        Rect bounds = (Rect) getTrackBounds.invoke(slider);
        if (bounds.isEmpty()) {
            return;
        }
        DecorationArt.Stamp stamp = sliders.computeIfAbsent(slider, ignored -> new DecorationArt.Stamp());
        if (artEnabled.getAsBoolean()) {
            stamp.setBounds(bounds);
            stamp.setAlpha(166);
            stamp.configurePanel(art.slider(brightness, active), 0.70f, 0.90f, 0, true);
            stamp.draw(canvas);
        }
    }

    private void applyTrackDrawable(View slider, Boolean knownActive) throws ReflectiveOperationException {
        if (!detailSlider.getBoolean(slider)) {
            trackedSliders.add(slider);
            backgrounds.applyCornerOutline(slider);
            View parentContainer = container(slider);
            if (parentContainer != null) {
                backgrounds.applyCornerOutline(parentContainer);
            }
            syncSliderCorner(slider, parentContainer);
            syncSliderGlow(slider, parentContainer);
        }
        Resources resources = slider.getResources();
        if (detailSlider.getBoolean(slider)) {
            return;
        }
        boolean managed = managedTheme.test(resources);
        boolean cornerReshape = !managed && artEnabled.getAsBoolean()
                && backgrounds.cornerRadiusDp() > 0 && backgrounds.isApplied()
                && !ThemeBackgrounds.systemNight(resources) && usesTheme.test(resources);
        View parent = container(slider);
        Object icon = parent == null ? null : getToggle.invoke(parent);
        boolean isBrightness = brightnessIcon.isInstance(icon);
        boolean isVolume = volumeIcon.isInstance(icon);
        boolean active;
        if (knownActive != null) {
            active = knownActive;
        } else if (isBrightness) {
            active = Boolean.TRUE.equals(getAutoMode.invoke(icon));
        } else if (isVolume) {
            active = volumeOn(icon, slider instanceof ProgressBar pb ? pb : null);
        } else {
            active = true;
        }
        boolean shouldDim = !active && usesTheme.test(resources)
                && ((isBrightness && backgrounds.autoBrightnessDim())
                        || (isVolume && backgrounds.muteVolumeDim()));
        if (!managed && !cornerReshape && !shouldDim) {
            if (originalTracks.containsKey(slider)) {
                Drawable original = originalTracks.remove(slider);
                inactiveThemeTrack.set(slider, original);
                setInactiveTrack.invoke(slider, original);
                if (original != null) {
                    updateInactiveTrackBounds.invoke(slider, original);
                }
            }
            sliderStates.put(slider, active);
            return;
        }
        boolean dark = backgrounds.dark(resources);
        Drawable drawable;
        if (shouldDim) {
            drawable = backgrounds.dimmedSliderDrawable(resources, dark);
        } else if (managed) {
            drawable = backgrounds.tileDrawable(resources, ThemeBackgrounds.SLIDER, dark);
        } else {
            drawable = backgrounds.reshapedNativeDrawable(resources, ThemeBackgrounds.SLIDER, false);
        }
        if (drawable != null) {
            if (!originalTracks.containsKey(slider)) {
                originalTracks.put(slider, (Drawable) inactiveThemeTrack.get(slider));
            }
            sliderStates.put(slider, active);
            inactiveThemeTrack.set(slider, drawable);
            setInactiveTrack.invoke(slider, drawable);
            updateInactiveTrackBounds.invoke(slider, drawable);
        }
        syncActiveProgressColor(slider);
    }

    private void syncActiveProgressColor(View slider) {
        if (slider == null) {
            return;
        }
        int accent = backgrounds.accentColor();
        if (accent < 0 || !usesTheme.test(slider.getResources())) {
            return;
        }
        if (slider instanceof ProgressBar pb) {
            ColorStateList tint = pb.getProgressTintList();
            if (tint != null) {
                int def = tint.getDefaultColor();
                if (Color.alpha(def) >= 48 && ThemeColors.isBlue(def)) {
                    int recolored = ThemeColors.apply(def, accent);
                    if (recolored != def) {
                        pb.setProgressTintList(ColorStateList.valueOf(recolored));
                    }
                }
            }
            recolorSliderDrawable(pb.getProgressDrawable(), accent);
        }
        Resources sliderRes = slider.getResources();
        Class<?> cls = slider.getClass();
        List<Field> intFields = progressColorFields.computeIfAbsent(cls, ControlCenterSliders::findProgressIntFields);
        for (Field f : intFields) {
            try {
                int color = f.getInt(slider);
                if (isResourceId(sliderRes, color)) {
                    continue;
                }
                if (Color.alpha(color) >= 64 && ThemeColors.isBlue(color)) {
                    int recolored = ThemeColors.apply(color, accent);
                    if (recolored != color) {
                        f.setInt(slider, recolored);
                    }
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
        List<Field> pFields = progressPaintFields.computeIfAbsent(cls, ControlCenterSliders::findProgressPaintFields);
        for (Field f : pFields) {
            try {
                if (f.get(slider) instanceof Paint paint) {
                    int color = paint.getColor();
                    if (Color.alpha(color) >= 64 && ThemeColors.isBlue(color)) {
                        int recolored = ThemeColors.apply(color, accent);
                        if (recolored != color) {
                            paint.setColor(recolored);
                        }
                    }
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
    }

    private static boolean isResourceId(Resources res, int value) {
        int pkg = value >>> 24;
        if (pkg == 0x7f || pkg == 0x01 || pkg == 0x02) {
            return true;
        }
        if (res != null && pkg > 0 && pkg < 0x80) {
            try {
                res.getResourceTypeName(value);
                return true;
            } catch (Resources.NotFoundException ignored) {
                return false;
            }
        }
        return false;
    }

    private static List<Field> findProgressIntFields(Class<?> cls) {
        List<Field> result = new java.util.ArrayList<>();
        for (Class<?> cur = cls; cur != null && cur != View.class && cur != Object.class; cur = cur.getSuperclass()) {
            for (Field f : cur.getDeclaredFields()) {
                int mods = f.getModifiers();
                if (f.getType() != int.class
                        || java.lang.reflect.Modifier.isStatic(mods)
                        || java.lang.reflect.Modifier.isFinal(mods)) {
                    continue;
                }
                String n = f.getName().toLowerCase(java.util.Locale.ROOT);
                if (n.contains("color") && (n.contains("progress") || n.contains("active") || n.contains("seek")
                        || n.contains("theme") || n.contains("mix"))
                        && !n.contains("inactive") && !n.contains("icon") && !n.contains("text")
                        && !n.contains("res") && !n.contains("id") && !n.contains("attr")
                        && !n.contains("style") && !n.contains("index") && !n.contains("mode")
                        && !n.contains("state") && !n.contains("flag") && !n.contains("type")) {
                    f.setAccessible(true);
                    result.add(f);
                }
            }
        }
        return result;
    }

    private static List<Field> findProgressPaintFields(Class<?> cls) {
        List<Field> result = new java.util.ArrayList<>();
        for (Class<?> cur = cls; cur != null && cur != View.class && cur != Object.class; cur = cur.getSuperclass()) {
            for (Field f : cur.getDeclaredFields()) {
                if (!Paint.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                String n = f.getName().toLowerCase(java.util.Locale.ROOT);
                if ((n.contains("progress") || n.contains("active") || n.contains("seek"))
                        && !n.contains("inactive") && !n.contains("bg") && !n.contains("background")) {
                    f.setAccessible(true);
                    result.add(f);
                }
            }
        }
        return result;
    }

    private static void recolorSliderDrawable(Drawable drawable, int accent) {
        if (drawable == null) {
            return;
        }
        if (drawable instanceof DrawableWrapper wrapper) {
            recolorSliderDrawable(wrapper.getDrawable(), accent);
            return;
        }
        if (drawable instanceof LayerDrawable layers) {
            for (int i = 0; i < layers.getNumberOfLayers(); i++) {
                recolorSliderDrawable(layers.getDrawable(i), accent);
            }
            return;
        }
        if (drawable instanceof ColorDrawable cd) {
            int color = cd.getColor();
            if (Color.alpha(color) >= 48 && ThemeColors.isBlue(color)) {
                int recolored = ThemeColors.apply(color, accent);
                if (recolored != color) {
                    cd.mutate();
                    cd.setColor(recolored);
                }
            }
        } else if (drawable instanceof GradientDrawable gd) {
            ColorStateList solid = gd.getColor();
            if (solid != null) {
                int color = solid.getDefaultColor();
                if (Color.alpha(color) >= 48 && ThemeColors.isBlue(color)) {
                    int recolored = ThemeColors.apply(color, accent);
                    if (recolored != color) {
                        gd.mutate();
                        gd.setColor(recolored);
                    }
                }
            }
        }
    }

    private boolean volumeOn(Object icon, ProgressBar slider) throws ReflectiveOperationException {
        Object state = volumeState.get(icon);
        return state == null ? (slider != null && slider.getProgress() > 0)
                : !Boolean.TRUE.equals(getZenMuted.invoke(state)) && (Integer) getLevel.invoke(state) > 0;
    }

    private View container(View view) {
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (containerClass.isInstance(parent)) {
                return (View) parent;
            }
        }
        return null;
    }

    private void syncSliderGlow(View slider, View parentContainer) {
        View target = parentContainer != null ? parentContainer : slider;
        float cornerPx = sliderCornerPx(target);
        if (cornerPx <= 0f && getSliderBgRadius != null) {
            try {
                if (getSliderBgRadius.invoke(slider) instanceof Number radius && radius.floatValue() > 0f) {
                    cornerPx = radius.floatValue();
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall back to default slider corner radius
            }
        }
        if (cornerPx <= 0f) {
            int w = target.getWidth();
            int h = target.getHeight();
            cornerPx = (w > 0 && h > 0) ? Math.min(w, h) * 0.5f
                    : 22f * target.getResources().getDisplayMetrics().density;
        }
        boolean show = artEnabled.getAsBoolean() && usesTheme.test(target.getResources());
        backgrounds.syncTileGlow(target, show, cornerPx, backgrounds.tileLiquidGlass() ? 0.90f : 0.60f);
        LockWallpaper follow = wallpaperSupplier != null ? wallpaperSupplier.get() : null;
        backgrounds.syncTileLiquidGlass(target, show, cornerPx, follow, false, true);
    }

    void refresh() throws ReflectiveOperationException {
        if (liquidHooks != null) liquidHooks.controller.refresh();
        sliderStates.clear();
        Set<View> allSliders = new HashSet<>(trackedSliders);
        allSliders.addAll(sliders.keySet());
        for (View slider : allSliders) {
            if (slider.isAttachedToWindow()) {
                if (!detailSlider.getBoolean(slider)) {
                    backgrounds.applyCornerOutline(slider);
                    View parentContainer = container(slider);
                    if (parentContainer != null) {
                        backgrounds.applyCornerOutline(parentContainer);
                    }
                    syncSliderCorner(slider, parentContainer);
                    syncSliderGlow(slider, parentContainer);
                }
                try {
                    updateTrackColor.invoke(slider, supportsMixColor.getBoolean(slider), false);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
                slider.invalidate();
            }
        }
    }
}
