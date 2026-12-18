package io.github.notificationglass;

import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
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
    private final Method updateColor;
    private final Method bindMedia;
    private final Method reset;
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
    private final Method setDrawable;
    private final ThemeBackgrounds backgrounds;
    private final DecorationArt art;
    private final BooleanSupplier artEnabled;
    private final Supplier<LockWallpaper> wallpaperSupplier;
    private final WeakHashMap<View, Boolean> playback = new WeakHashMap<>();
    private final WeakHashMap<View, DecorationArt.Stamp> stamps = new WeakHashMap<>();

    ControlCenterMedia(ClassLoader loader, Predicate<Resources> usesTheme,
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
        Class<?> panel = GlassModule.load(loader, "com.oplus.systemui.qs.media.OplusQsBaseMediaPanelView");
        Class<?> data = GlassModule.load(loader, "com.android.systemui.media.controls.shared.model.MediaData");
        updateColor = GlassModule.exact(panel, "updateColor");
        bindMedia = GlassModule.exact(panel, "bindMediaAction", data);
        reset = GlassModule.exact(panel, "resetView");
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
        setDrawable = GlassModule.exact(themeDrawable.getType(), "setDrawable", Drawable.class);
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
        GlassModule.addHook(hooks, reset, new XC_MethodHook() {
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
        boolean themed = usesTheme.test(panel.getResources()) && separateNonEdit;
        float density = panel.getResources().getDisplayMetrics().density;
        int unifiedDp = backgrounds.cornerRadiusDp();
        float glowCornerPx = (unifiedDp > 0 ? unifiedDp : 24f) * density;
        View glassTarget = backdropView != null ? backdropView : panel;
        backgrounds.syncTileGlow(glassTarget, artEnabled.getAsBoolean() && themed, glowCornerPx);
        LockWallpaper follow = wallpaperSupplier != null ? wallpaperSupplier.get() : null;
        backgrounds.syncTileLiquidGlass(glassTarget, artEnabled.getAsBoolean() && themed,
                glowCornerPx, follow, false);
        boolean active = Boolean.TRUE.equals(playback.get(panel));
        Resources resources = panel.getResources();
        if (themed && managedTheme.test(resources)) {
            String name = active ? ThemeBackgrounds.MEDIA_ACTIVE : ThemeBackgrounds.MEDIA_INACTIVE;
            Drawable drawable = backgrounds.tileDrawable(resources, name, backgrounds.dark(resources));
            if (drawable != null) {
                setDrawable.invoke(themeDrawable.get(panel), drawable);
            }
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
