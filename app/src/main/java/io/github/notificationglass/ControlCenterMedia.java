package io.github.notificationglass;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;

final class ControlCenterMedia {
    private final Predicate<Resources> usesTheme;
    private final Predicate<Resources> managedTheme;
    private final BooleanSupplier useStock;
    private final Method updateColor;
    private final Method bindMedia;
    private final Method resetButtons;
    private final Method isPlaying;
    private final Method mediaController;
    private final Field titleColor;
    private final Field artistColor;
    private final Method setColor;
    private final Method getBackdrop;
    private final Method updateDrawable;
    private final Method attach;
    private final Method isEditMode;
    private final Method isSeparate;
    private final Field themeDrawable;
    private final Field panelTransitionDrawable;
    private final Method setDrawable;
    private final Class<?> transitionDrawableClass;
    private final Method setTransitionAlpha;
    private final ThemeBackgrounds backgrounds;
    private final DecorationArt art;
    private final BooleanSupplier artEnabled;
    private final Supplier<LockWallpaper> wallpaperSupplier;
    private final WeakHashMap<View, Boolean> playback = new WeakHashMap<>();
    private final WeakHashMap<View, DecorationArt.Stamp> stamps = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> replacedThemeDrawables = new WeakHashMap<>();

    ControlCenterMedia(ClassLoader loader, Predicate<Resources> usesTheme,
            Predicate<Resources> managedTheme, BooleanSupplier useStock, BooleanSupplier artEnabled,
            ThemeBackgrounds backgrounds, DecorationArt art,
            Supplier<LockWallpaper> wallpaperSupplier)
            throws ReflectiveOperationException {
        this.usesTheme = usesTheme;
        this.managedTheme = managedTheme;
        this.useStock = useStock;
        this.artEnabled = artEnabled;
        this.backgrounds = backgrounds;
        this.art = art;
        this.wallpaperSupplier = wallpaperSupplier;
        Class<?> panel = GlassModule.load(loader, "com.oplus.systemui.qs.media.OplusQsBaseMediaPanelView");
        Class<?> data = GlassModule.load(loader, "com.android.systemui.media.controls.shared.model.MediaData");
        updateColor = GlassModule.exact(panel, "updateColor");
        bindMedia = GlassModule.exact(panel, "bindMediaAction", data);
        Method resetBtnMethod = null;
        try {
            resetBtnMethod = GlassModule.exact(panel, "resetButtonEnableState", String.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        resetButtons = resetBtnMethod;
        isPlaying = GlassModule.exact(data, "isPlaying");
        mediaController = GlassModule.exact(panel, "getMediaController");
        titleColor = GlassModule.field(panel, "titleColorProperty");
        artistColor = GlassModule.field(panel, "textColorProperty");
        setColor = GlassModule.exact(titleColor.getType(), "set", int.class);
        getBackdrop = GlassModule.exact(panel, "getBg");
        updateDrawable = GlassModule.exact(panel, "onDrawableUpdate", boolean.class);
        attach = GlassModule.exact(panel, "onAttachedToWindow");
        isEditMode = GlassModule.exact(panel, "isEditMode");
        Class<?> tags = GlassModule.load(loader, "com.oplus.systemui.qs.base.res.util.ViewTagUtils");
        isSeparate = GlassModule.exact(tags, "getSepQSViewTag", View.class);
        themeDrawable = GlassModule.field(panel, "themeBgDrawable");
        Field transField = null;
        try {
            transField = GlassModule.field(panel, "transitionDrawable");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        panelTransitionDrawable = transField;
        setDrawable = GlassModule.exact(themeDrawable.getType(), "setDrawable", Drawable.class);
        Class<?> transitionCls = null;
        Method setTransAlpha = null;
        try {
            transitionCls = GlassModule.load(loader,
                    "com.oplus.systemui.qs.base.res.drawable.TileTransitionDrawable");
            setTransAlpha = GlassModule.exact(transitionCls, "setTransitionAlpha", int.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        transitionDrawableClass = transitionCls;
        setTransitionAlpha = setTransAlpha;
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, updateColor, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View panel = (View) param.thisObject;
                if (!param.hasThrowable() && Boolean.TRUE.equals(playback.get(panel))
                        && managedTheme.test(panel.getResources())) {
                    setColor.invoke(titleColor.get(panel), Color.WHITE);
                    setColor.invoke(artistColor.get(panel), Color.WHITE);
                }
            }
        });
        GlassModule.addHook(hooks, bindMedia, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    View panel = (View) param.thisObject;
                    Boolean playing = (Boolean) isPlaying.invoke(param.args[0]);
                    if (mediaController.invoke(panel) instanceof MediaController controller) {
                        PlaybackState state = controller.getPlaybackState();
                        if (state != null) {
                            playing = state.getState() == PlaybackState.STATE_PLAYING;
                        }
                    }
                    boolean active = Boolean.TRUE.equals(playing);
                    if (!Boolean.valueOf(active).equals(playback.put(panel, active))) {
                        refresh(panel);
                    }
                }
            }
        });
        if (resetButtons != null) {
            GlassModule.addHook(hooks, resetButtons, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (!param.hasThrowable()) {
                        View panel = (View) param.thisObject;
                        if (!Boolean.FALSE.equals(playback.put(panel, false))) {
                            refresh(panel);
                        }
                    }
                }
            });
        }
        GlassModule.addHook(hooks, attach, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    View panel = (View) param.thisObject;
                    playback.putIfAbsent(panel, false);
                    applyAppearance(panel);
                }
            }
        });
        GlassModule.addHook(hooks, updateDrawable, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    applyAppearance((View) param.thisObject);
                }
            }
        });
    }

    private void applyAppearance(View panel) throws ReflectiveOperationException {
        backgrounds.applyCornerOutline(panel);
        View backdropView = getBackdrop.invoke(panel) instanceof View v ? v : null;
        if (backdropView != null) {
            backgrounds.applyCornerOutline(backdropView);
        }
        boolean separateNonEdit = Boolean.TRUE.equals(isSeparate.invoke(null, panel))
                && Boolean.FALSE.equals(isEditMode.invoke(panel));
        Resources resources = panel.getResources();
        boolean themed = usesTheme.test(resources) && separateNonEdit;
        boolean active = Boolean.TRUE.equals(playback.get(panel));
        View glassTarget = backdropView != null ? backdropView : panel;

        Drawable transition = null;
        if (panelTransitionDrawable != null && transitionDrawableClass != null) {
            Object rawTransition = panelTransitionDrawable.get(panel);
            if (transitionDrawableClass.isInstance(rawTransition)) {
                transition = (Drawable) rawTransition;
            }
        }
        if (transition == null) {
            transition = findTransitionDrawable(glassTarget.getBackground(), 0);
        }
        if (transition == null && backdropView != null) {
            transition = findTransitionDrawable(panel.getBackground(), 0);
        }
        if (transition != null && setTransitionAlpha != null && separateNonEdit) {
            if (themed) {
                setTransitionAlpha.invoke(transition, 0);
            } else if (useStock.getAsBoolean()) {
                setTransitionAlpha.invoke(transition, 255);
            }
        }

        boolean managed = managedTheme.test(resources);
        boolean cornerReshape = !managed && artEnabled.getAsBoolean()
                && backgrounds.cornerRadiusDp() > 0 && backgrounds.isApplied()
                && !ThemeBackgrounds.systemNight(resources);
        if (themed && (managed || cornerReshape)) {
            String name = active ? ThemeBackgrounds.MEDIA_ACTIVE : ThemeBackgrounds.MEDIA_INACTIVE;
            Drawable drawable = managed
                    ? backgrounds.tileDrawable(resources, name, backgrounds.dark(resources))
                    : backgrounds.reshapedNativeDrawable(resources, name, false);
            if (drawable != null) {
                setDrawable.invoke(themeDrawable.get(panel), drawable);
                replacedThemeDrawables.put(panel, Boolean.TRUE);
            }
        } else if (themed && Boolean.TRUE.equals(replacedThemeDrawables.remove(panel))) {
            String name = active ? ThemeBackgrounds.MEDIA_ACTIVE : ThemeBackgrounds.MEDIA_INACTIVE;
            Bitmap raw = backgrounds.image(name, false);
            if (raw != null) {
                setDrawable.invoke(themeDrawable.get(panel), new BitmapDrawable(resources, raw));
            }
        }

        float density = resources.getDisplayMetrics().density;
        int unifiedDp = backgrounds.cornerRadiusDp();
        float explicitCornerPx = unifiedDp > 0 ? unifiedDp * density : 0f;
        boolean autoMeasure = unifiedDp <= 0;
        float fallbackCornerPx = 24f * density;
        backgrounds.syncTileGlow(glassTarget, artEnabled.getAsBoolean() && themed,
                explicitCornerPx, fallbackCornerPx, autoMeasure, null, backdropView != null);
        boolean backdropClearedForTransition = backdropView != null && backdropView.getBackground() == null;
        if (!backdropClearedForTransition) {
            LockWallpaper follow = wallpaperSupplier != null ? wallpaperSupplier.get() : null;
            backgrounds.syncTileLiquidGlass(glassTarget, artEnabled.getAsBoolean() && themed,
                    explicitCornerPx, fallbackCornerPx, autoMeasure, follow, false, 0f, null);
        }
        DecorationArt.Stamp stamp = stamps.get(panel);
        boolean showArt = themed && artEnabled.getAsBoolean() && art.enabled() && panel.isAttachedToWindow();
        if (showArt && stamp == null && getBackdrop.invoke(panel) instanceof View backdrop) {
            stamp = DecorationArt.addToBackdrop(backdrop, 153);
            stamps.put(panel, stamp);
        }
        if (stamp != null) {
            if (showArt) {
                stamp.configurePanel(art.tile(active), 0.80f, 0.65f, Math.round(6 * density), false);
            }
            stamp.setVisible(showArt, false);
        }
    }

    private Drawable findTransitionDrawable(Drawable drawable, int depth) {
        if (drawable == null || depth > 5 || transitionDrawableClass == null) {
            return null;
        }
        if (transitionDrawableClass.isInstance(drawable)) {
            return drawable;
        }
        if (drawable instanceof DrawableWrapper wrapper) {
            return findTransitionDrawable(wrapper.getDrawable(), depth + 1);
        }
        return null;
    }

    void syncPanel(View panel) {
        if (panel == null) {
            return;
        }
        try {
            applyAppearance(panel);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private void refresh(View panel) throws ReflectiveOperationException {
        updateColor.invoke(panel);
        updateDrawable.invoke(panel, true);
    }

    void refresh() throws ReflectiveOperationException {
        for (View panel : List.copyOf(playback.keySet())) {
            refresh(panel);
        }
    }
}
