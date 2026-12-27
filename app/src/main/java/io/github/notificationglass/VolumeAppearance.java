package io.github.notificationglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Display;
import android.view.Surface;
import android.view.View;
import android.view.ViewParent;
import android.widget.ProgressBar;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_COLOR;
import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_DEFAULT;
import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_FLAT_GLASS;
import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_FLAT_LIQUID_GLASS;
import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_GLASS;
import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_GRADIENT;
import static io.github.notificationglass.ThemePreferences.VOLUME_STYLE_LIQUID_GLASS;

final class VolumeAppearance {
    private static final String VOLUME = "com.oplus.systemui.volume.";
    private static final String DIALOG = VOLUME + "view.OplusVolumeDialogView";
    private static final String SMALL_TILE = "status_bar_qs_tile_bg_inactive";
    private static final int THIN_TRACK = 1;

    private final ThemeBackgrounds backgrounds;
    private final DecorationArt art;
    private final IntSupplier volumeStyle;
    private final Supplier<LockWallpaper> wallpaper;
    private final Set<String> reportedErrors = new HashSet<>();
    private final WeakHashMap<View, Boolean> sliders = new WeakHashMap<>();
    private final WeakHashMap<View, Panel> panels = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> buttons = new WeakHashMap<>();
    private final Rect track = new Rect();
    private final Rect progress = new Rect();
    private final Rect window = new Rect();
    private final Rect buttonBounds = new Rect();
    private final Rect artSrc = new Rect();
    private final Rect shiftedPadded = new Rect();
    private final RectF roundedBounds = new RectF();
    private final float[] glassCorners = new float[4];
    private Field panelExpanded;
    private volatile Class<?> sliderClass;
    private volatile Class<?> accessoryClass;
    private volatile Class<?> settingsClass;
    private final HardwareBackdrop liveBlur = new HardwareBackdrop();
    private final HardwareBackdrop panelBackdropBlur = new HardwareBackdrop();
    private final ThreadLocal<Boolean> suppressPanelNativeBlur = new ThreadLocal<>();
    private volatile WeakReference<View> activePanelView = new WeakReference<>(null);
    private final LiveScreenBackdrop liveScreen = new LiveScreenBackdrop();
    private final VolumeLiquidEngine liquidEngine = new VolumeLiquidEngine();
    private final Path trackPath = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final DecorationArt.Stamp sliderArt = new DecorationArt.Stamp();
    private Resources resources;
    private int moreButtonId;
    private int appVolumeButtonId;
    private int captionsButtonId;
    private Drawable settingsIcon;

    VolumeAppearance(ThemeBackgrounds backgrounds, DecorationArt art, IntSupplier volumeStyle,
            Supplier<LockWallpaper> wallpaper) {
        this.backgrounds = backgrounds;
        this.art = art;
        this.volumeStyle = volumeStyle;
        this.wallpaper = wallpaper;
    }

    void initialize(Resources resources) {
        this.resources = resources;
        moreButtonId = resources.getIdentifier("more_row_stream_ll", "id", ControlActivity.SYSTEM_UI);
        appVolumeButtonId = resources.getIdentifier("app_adjust_volume_fl", "id", ControlActivity.SYSTEM_UI);
        captionsButtonId = resources.getIdentifier("odi_captions", "id", ControlActivity.SYSTEM_UI);
        int settingsIconId = resources.getIdentifier("systemui_icon_volume_settings_panel", "drawable",
                ControlActivity.SYSTEM_UI);
        if (settingsIconId != 0) {
            Drawable icon = resources.getDrawable(settingsIconId, null);
            if (icon != null) {
                settingsIcon = icon.mutate();
                settingsIcon.setTint(Color.WHITE);
            } else {
                settingsIcon = null;
            }
        } else {
            settingsIcon = null;
        }
    }

    void installSliders(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> slider = GlassModule.load(loader, VOLUME + "OplusVolumeSeekBar");
        Method draw = GlassModule.exact(slider, "drawActiveTrack", Canvas.class);
        Method getTrack = GlassModule.exact(slider, "copyBackgroundRect", Rect.class);
        Method getProgress = GlassModule.exact(slider, "copyProgressRect", Rect.class);
        Method getRadius = GlassModule.exact(slider, "getCurBackgroundRadius");
        Method getThickness = GlassModule.exact(slider, "getThickType");
        Method isExpanded = GlassModule.exact(slider, "isVolumePanelExpanded");
        Method nativeOnDraw = GlassModule.exact(slider.getSuperclass(), "onDraw", Canvas.class);
        Method inactive = findInactiveTrack(slider);
        GlassModule.deoptimizeIfAvailable(nativeOnDraw);
        if (inactive != null) {
            GlassModule.addHook(hooks, inactive, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (slider.isInstance(param.thisObject) && volumeStyle.getAsInt() != VOLUME_STYLE_DEFAULT) {
                        hideNativeTrack(param, (View) param.thisObject);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getObjectExtra("volumeTrackLayer") instanceof Integer saved
                            && param.args[0] instanceof Canvas canvas) {
                        canvas.restoreToCount(saved);
                    }
                }
            });
        }
        // ColorOS also ships a vertical seekbar that draws the inactive track inline in onDraw.
        GlassModule.addHook(hooks, inactive != null ? draw : nativeOnDraw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!slider.isInstance(param.thisObject)) {
                    return;
                }
                ProgressBar view = (ProgressBar) param.thisObject;
                sliders.putIfAbsent(view, true);
                int mode = volumeStyle.getAsInt();
                if (mode == VOLUME_STYLE_DEFAULT || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                if (hideNativeTrack(param, view)) {
                    param.setObjectExtra("volumeTrackStyle", mode);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.getObjectExtra("volumeTrackLayer") instanceof Integer saved)) {
                    return;
                }
                if (!(param.args[0] instanceof Canvas canvas)) {
                    return;
                }
                canvas.restoreToCount(saved);
                if (param.hasThrowable()) {
                    return;
                }
                ProgressBar view = (ProgressBar) param.thisObject;
                if (!(param.getObjectExtra("volumeTrackStyle") instanceof Integer mode)) {
                    return;
                }
                try {
                    getTrack.invoke(view, track);
                    if (track.isEmpty()) {
                        return;
                    }
                    getProgress.invoke(view, progress);
                    boolean expanded = Boolean.TRUE.equals(isExpanded.invoke(view));
                    boolean sideThin = Integer.valueOf(THIN_TRACK).equals(getThickness.invoke(view)) && !expanded;
                    Object rawRadius = getRadius.invoke(view);
                    float radius = rawRadius instanceof Float r && Float.isFinite(r) ? r : 0f;
                    drawSlider(view, canvas, radius, sideThin, expanded, mode);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    report("slider", error);
                }
            }
        });
        sliderClass = slider;
    }

    void installBackground(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        GlassModule.addHook(hooks,
                GlassModule.exact(View.class, "drawBackground", Canvas.class), new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Object target = param.thisObject;
                        if (target instanceof View panelView
                                && (activePanelView.get() == panelView
                                        || (panels.size() > 1 && panels.containsKey(panelView)))) {
                            if (ownsPanelBackdrop(wallpaper.get())) {
                                param.setResult(null);
                            }
                            return;
                        }
                        Class<?> slider = sliderClass;
                        if (slider != null && slider.isInstance(target)) {
                            if (volumeStyle.getAsInt() != VOLUME_STYLE_DEFAULT) {
                                param.setResult(null);
                            }
                            return;
                        }
                        Class<?> settings = settingsClass;
                        if (settings != null && settings.isInstance(target)) {
                            View view = (View) target;
                            int mode = volumeStyle.getAsInt();
                            buttons.putIfAbsent(view, true);
                            if (stylesSettingsButton(view, mode)
                                    && param.args != null && param.args.length > 0
                                    && param.args[0] instanceof Canvas canvas) {
                                int size = Math.min(view.getWidth(), view.getHeight());
                                centerButton(view, size);
                                if (mode == VOLUME_STYLE_GRADIENT) {
                                    Bitmap tile = settingsTile(view);
                                    if (tile == null) {
                                        return;
                                    }
                                    paint.setAlpha(view.isPressed() ? 227 : 255);
                                    canvas.drawBitmap(tile, null, buttonBounds, paint);
                                } else {
                                    drawButtonSurface(view, canvas, mode, size * .5f, true);
                                }
                                param.setResult(null);
                            }
                            return;
                        }
                        Class<?> accessory = accessoryClass;
                        if (accessory != null && accessory.isInstance(target)) {
                            View view = (View) target;
                            int mode = volumeStyle.getAsInt();
                            if (isStyledAccessory(view) && (mode == VOLUME_STYLE_COLOR || isGlassMode(mode))) {
                                param.setResult(null);
                            }
                        }
                    }
                });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
    }

    private static Method findInactiveTrack(Class<?> slider) {
        for (Class<?> type = slider; type != null; type = type.getSuperclass()) {
            try {
                return GlassModule.exact(type, "drawInactiveTrack", Canvas.class);
            } catch (NoSuchMethodException ignored) {
                // Continue looking in the superclass.
            }
        }
        return null;
    }

    private static boolean hideNativeTrack(XC_MethodHook.MethodHookParam param, View view) {
        if (!(param.args[0] instanceof Canvas canvas)) {
            return false;
        }
        int saved = canvas.saveLayerAlpha(0, 0, view.getWidth(), view.getHeight(), 0);
        param.setObjectExtra("volumeTrackLayer", saved);
        return true;
    }

    private static boolean isGlassMode(int mode) {
        return mode == VOLUME_STYLE_GLASS || mode == VOLUME_STYLE_LIQUID_GLASS || isFlatGlass(mode);
    }

    private static boolean isFlatGlass(int mode) {
        return mode == VOLUME_STYLE_FLAT_GLASS || mode == VOLUME_STYLE_FLAT_LIQUID_GLASS;
    }

    private static boolean isLiquidMode(int mode) {
        return mode == VOLUME_STYLE_LIQUID_GLASS || mode == VOLUME_STYLE_FLAT_LIQUID_GLASS;
    }

    private void drawSlider(ProgressBar view, Canvas canvas, float radius, boolean sideThin,
            boolean expanded, int mode) {
        float density = view.getResources().getDisplayMetrics().density;
        boolean thin = sideThin || track.width() < 20 * density;
        boolean night = backgrounds.currentNight(view.getResources());
        LockWallpaper follow = wallpaper.get();
        int accent = ThemeColors.accent(follow);
        int surfaceColor = follow == null ? RenderOptions.DEFAULT_COLOR : follow.surfaceColor();
        boolean glass = isGlassMode(mode);
        boolean flatGlass = isFlatGlass(mode);
        boolean liquid = isLiquidMode(mode);
        float limit = Math.min(track.width(), track.height()) * .5f;
        float corner = !Float.isFinite(radius) || radius <= 0 ? limit : Math.min(radius, limit);
        shapeGlassTrack(track, corner);
        LiquidGlass.setUniformRadius(glassCorners, corner);
        roundedBounds.set(track);
        boolean expandedGlass = false;
        boolean refracted = false;
        boolean active = view.getProgress() > view.getMin();
        boolean dimMuted = !active && backgrounds.muteVolumeDim();
        if (mode == VOLUME_STYLE_GRADIENT) {
            int save = canvas.save();
            try {
                canvas.clipPath(trackPath);
                Bitmap sliderTile = dimMuted
                        ? backgrounds.dimmedSliderBitmap(night)
                        : backgrounds.tileBitmap(ThemeBackgrounds.SLIDER, night);
                if (sliderTile != null && drawCenterCropped(canvas, sliderTile, track)) {
                    // Synced to control center slider artwork with 1:1 aspect ratio (no stretching).
                } else {
                    int gradient = canvas.save();
                    paint.setAlpha(255);
                    paint.setShader(backgrounds.sliderTrackGradient(night));
                    try {
                        canvas.translate(track.left, track.top);
                        canvas.scale(track.width(), track.height());
                        canvas.drawRect(0, 0, 1, 1, paint);
                    } finally {
                        paint.setShader(null);
                        canvas.restoreToCount(gradient);
                    }
                    if (dimMuted) {
                        paint.setColor(0x58000000);
                        canvas.drawRoundRect(roundedBounds, corner, corner, paint);
                    }
                }
            } finally {
                canvas.restoreToCount(save);
            }
        } else if (flatGlass) {
            View panel = findPanel(view);
            expandedGlass = expanded || isPanelExpanded(panel);
            drawFlatGlassBackdrop(view, canvas, track, corner, panel, expandedGlass, false, night, follow);
            if (dimMuted) {
                paint.setColor(0x36101826);
                canvas.drawRoundRect(roundedBounds, corner, corner, paint);
            }
        } else if (glass) {
            View panel = findPanel(view);
            expandedGlass = expanded || isPanelExpanded(panel);
            refracted = drawGlassBackdrop(view, canvas, track, corner, panel, expandedGlass, false, night, follow);
            if (!refracted) {
                paint.setColor(night ? 0x16101826 : 0x18eef4fc);
                canvas.drawRoundRect(roundedBounds, corner, corner, paint);
            } else if (expandedGlass) {
                paint.setColor(night ? 0x14101826 : 0x12e8f0fc);
                canvas.drawRoundRect(roundedBounds, corner, corner, paint);
            }
            if (dimMuted) {
                paint.setColor(refracted ? 0x2ee8eef8 : 0x36101826);
                canvas.drawRoundRect(roundedBounds, corner, corner, paint);
            }
        } else {
            MaterialParams mp = MaterialParams.current();
            paint.setColor(mp.applySolidArgb(
                    darken(surfaceColor, dimMuted ? (night ? .24f : .34f) : (night ? .42f : .55f)),
                    255));
            canvas.drawRoundRect(roundedBounds, corner, corner, paint);
        }
        int fillTop = Math.max(track.top, Math.min(track.bottom, progress.top));
        if (liquid) {
            float fraction = active && !progress.isEmpty() && fillTop < track.bottom && track.height() > 0
                    ? Math.max(0f, Math.min(1f, (track.bottom - fillTop) / (float) track.height()))
                    : 0f;
            int fillBase = boostGlassProgressColor(surfaceColor, night);
            int liquidTop = (lift(fillBase, night ? .26f : .14f) & 0x00ffffff)
                    | (night ? 0xf2000000 : 0xec000000);
            int liquidBottom = (darken(fillBase, night ? .82f : .72f) & 0x00ffffff)
                    | (night ? 0xdc000000 : 0xd4000000);
            liquidEngine.draw(view, canvas, track, corner, fraction, liquidTop, liquidBottom);
        } else if (active && !progress.isEmpty() && fillTop < track.bottom) {
            paint.setColor(switch (mode) {
                case VOLUME_STYLE_COLOR -> lift(MaterialParams.current().adjustSolidRgb(surfaceColor), .18f);
                case VOLUME_STYLE_GLASS, VOLUME_STYLE_FLAT_GLASS -> Color.WHITE;
                default -> ThemeColors.apply(night ? 0xff7c9be0 : 0xffc4d8ff, accent);
            });
            if (glass) {
                // Boost contrast & opacity under liquid glass so progress stays unmistakable
                // over both bright/dark wallpapers and live screen refraction.
                int fillBase = boostGlassProgressColor(surfaceColor, night);
                int liquidTop = (lift(fillBase, night ? .26f : .14f) & 0x00ffffff)
                        | (night ? 0xf2000000 : 0xec000000);
                int liquidBottom = (darken(fillBase, night ? .82f : .72f) & 0x00ffffff)
                        | (night ? 0xdc000000 : 0xd4000000);
                paint.setShader(new LinearGradient(0, fillTop, 0, track.bottom,
                        liquidTop, liquidBottom, Shader.TileMode.CLAMP));
            }
            int fillSave = canvas.save();
            try {
                canvas.clipRect(track.left, fillTop, track.right, track.bottom);
                canvas.drawRoundRect(roundedBounds, corner, corner, paint);
                paint.setShader(null);
                if (glass) {
                    // Crisp top meniscus highlight separating the active level from the glass track.
                    float edgeH = Math.max(1.5f * density, 2f);
                    paint.setColor(night ? 0x90ffffff : 0xb0ffffff);
                    canvas.clipRect(track.left, fillTop, track.right,
                            Math.min(track.bottom, fillTop + edgeH));
                    canvas.drawRoundRect(roundedBounds, corner, corner, paint);
                }
            } finally {
                paint.setShader(null);
                canvas.restoreToCount(fillSave);
            }
        }
        if (!thin && art.enabled()) {
            int artSave = canvas.save();
            try {
                canvas.clipPath(trackPath);
                sliderArt.setBounds(track);
                sliderArt.setAlpha(166);
                sliderArt.configurePanel(art.slider(false, active), .70f, .90f, 0, true);
                sliderArt.draw(canvas);
            } finally {
                canvas.restoreToCount(artSave);
            }
        }
        if (!glass && !flatGlass && !thin) {
            MaterialParams mp = MaterialParams.current();
            int strokeAlpha = mode == VOLUME_STYLE_COLOR
                    ? mp.scaleBorderAlpha(0x40)
                    : mp.scaleGradientGlowAlpha(0x55);
            if (strokeAlpha > 0) {
                float stroke = Math.max(1f, density);
                float half = stroke * 0.5f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor((strokeAlpha << 24) | 0x00ffffff);
                roundedBounds.inset(half, half);
                float sr = Math.max(0f, corner - half);
                try {
                    canvas.drawRoundRect(roundedBounds, sr, sr, paint);
                } finally {
                    paint.setStyle(Paint.Style.FILL);
                }
            }
        }
        if (flatGlass) {
            LiquidGlass.drawFlatGlassOverlay(canvas, view, track, glassCorners, trackPath, 255, false);
        } else if (glass) {
            int specularAlpha = refracted ? 84 : 110;
            LiquidGlass.drawSpecularOverlay(canvas, view, track, glassCorners, trackPath,
                    expandedGlass || night, !refracted, specularAlpha, 0);
        }
    }

    void installButtons(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> accessory = GlassModule.load(loader, VOLUME + "view.OplusVolumeSideAccessoryButton");
        Class<?> settings = GlassModule.load(loader, VOLUME + "view.OplusVolumeSettingsButton");
        GlassModule.addHook(hooks, GlassModule.exact(accessory, "dispatchDraw", Canvas.class), accessoryBackdrop());
        GlassModule.addHook(hooks, GlassModule.exact(settings, "onDraw", Canvas.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                Drawable icon = settingsIcon;
                if (icon != null && stylesSettingsButton(view, volumeStyle.getAsInt())
                        && param.args[0] instanceof Canvas canvas) {
                    int size = Math.min(Math.min(view.getWidth(), view.getHeight()),
                            Math.round(24 * view.getResources().getDisplayMetrics().density));
                    if (size > 0) {
                        centerButton(view, size);
                        icon.setBounds(buttonBounds);
                        icon.draw(canvas);
                    }
                    param.setResult(null);
                }
            }
        });
        accessoryClass = accessory;
        settingsClass = settings;
    }

    private boolean stylesSettingsButton(View view, int mode) {
        return mode != VOLUME_STYLE_DEFAULT && settingsIcon != null && view.getWidth() > 0 && view.getHeight() > 0
                && (mode != VOLUME_STYLE_GRADIENT || settingsTile(view) != null);
    }

    private Bitmap settingsTile(View view) {
        return backgrounds.tileBitmap(SMALL_TILE, backgrounds.dark(view.getResources()));
    }

    private boolean isStyledAccessory(View view) {
        int id = view.getId();
        return id > 0 && (id == moreButtonId || id == appVolumeButtonId || id == captionsButtonId);
    }

    private void centerButton(View view, int size) {
        int left = view.getScrollX() + (view.getWidth() - size) / 2;
        int top = view.getScrollY() + (view.getHeight() - size) / 2;
        buttonBounds.set(left, top, left + size, top + size);
    }

    private XC_MethodHook accessoryBackdrop() {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!isStyledAccessory(view)) {
                    return;
                }
                buttons.putIfAbsent(view, true);
                int mode = volumeStyle.getAsInt();
                if (mode == VOLUME_STYLE_DEFAULT || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                try {
                    if (param.args[0] instanceof Canvas canvas) {
                        drawAccessory(view, canvas, mode);
                    }
                } catch (RuntimeException | LinkageError error) {
                    report("button", error);
                }
            }
        };
    }

    private void drawAccessory(View view, Canvas canvas, int mode) {
        float radius = Math.min(view.getWidth(), view.getHeight()) * .30f;
        buttonBounds.set(view.getScrollX(), view.getScrollY(),
                view.getScrollX() + view.getWidth(), view.getScrollY() + view.getHeight());
        drawButtonSurface(view, canvas, mode, radius, false);
    }

    private void drawButtonSurface(View view, Canvas canvas, int mode, float radius, boolean settings) {
        LockWallpaper follow = wallpaper.get();
        boolean night = backgrounds.currentNight(view.getResources());
        if (isFlatGlass(mode)) {
            shapeGlassTrack(buttonBounds, radius);
            LiquidGlass.setUniformRadius(glassCorners, radius);
            View panel = findPanel(view);
            boolean expanded = settings || isPanelExpanded(panel);
            drawFlatGlassBackdrop(view, canvas, buttonBounds, radius, panel, expanded, settings, night, follow);
            LiquidGlass.drawFlatGlassOverlay(canvas, view, buttonBounds, glassCorners, trackPath, 255, view.isPressed());
            return;
        }
        if (isGlassMode(mode)) {
            shapeGlassTrack(buttonBounds, radius);
            View panel = findPanel(view);
            boolean expanded = settings || isPanelExpanded(panel);
            boolean refracted = drawGlassBackdrop(view, canvas, buttonBounds, radius, panel, expanded, settings, night,
                    follow);
            if (!refracted || settings) {
                roundedBounds.set(buttonBounds);
                paint.setColor(settings ? 0x22101826 : (night ? 0x16101826 : 0x18eef4fc));
                canvas.drawRoundRect(roundedBounds, radius, radius, paint);
            }
            int specularAlpha = settings ? 84 : (refracted ? 84 : 110);
            LiquidGlass.drawSpecularOverlay(canvas, view, buttonBounds, glassCorners, trackPath,
                    expanded || night, !refracted, specularAlpha, 0);
            return;
        }
        int color = mode == VOLUME_STYLE_COLOR
                ? MaterialParams.current().applySolidArgb(
                        darken(follow == null ? RenderOptions.DEFAULT_COLOR : follow.surfaceColor(), night ? .50f : .68f),
                        255)
                : ThemeColors.apply(night ? 0xff435774 : 0xffb1c5e2, ThemeColors.accent(follow));
        paint.setColor(color);
        if (view.isPressed()) {
            paint.setAlpha(paint.getAlpha() * 227 / 255);
        }
        roundedBounds.set(buttonBounds);
        canvas.drawRoundRect(roundedBounds, radius, radius, paint);
    }

    private boolean drawCenterCropped(Canvas canvas, Bitmap bitmap, Rect dst) {
        int bw = bitmap.getWidth();
        int bh = bitmap.getHeight();
        int tw = dst.width();
        int th = dst.height();
        if (bw <= 0 || bh <= 0 || tw <= 0 || th <= 0) {
            return false;
        }
        float srcAspect = (float) bw / bh;
        float dstAspect = (float) tw / th;
        int sx;
        int sy;
        int sw;
        int sh;
        if (srcAspect > dstAspect) {
            sh = bh;
            sw = Math.min(bw, Math.max(1, Math.round(bh * dstAspect)));
            sx = (bw - sw) / 2;
            sy = 0;
        } else {
            sw = bw;
            sh = Math.min(bh, Math.max(1, Math.round(bw / dstAspect)));
            sx = 0;
            sy = (bh - sh) / 2;
        }
        artSrc.set(sx, sy, sx + sw, sy + sh);
        paint.setAlpha(255);
        canvas.drawBitmap(bitmap, artSrc, dst, paint);
        return true;
    }

    private void shapeGlassTrack(Rect bounds, float radius) {
        trackPath.rewind();
        trackPath.addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                radius, radius, Path.Direction.CW);
    }

    private boolean ownsPanelBackdrop(LockWallpaper follow) {
        return volumeStyle.getAsInt() != VOLUME_STYLE_DEFAULT
                && follow != null && follow.pageWallpaperReady();
    }

    private void drawFlatGlassBackdrop(View view, Canvas canvas, Rect bounds, float corner, View panel,
            boolean expanded, boolean settings, boolean night, LockWallpaper follow) {
        LiquidGlass.setUniformRadius(glassCorners, corner);
        int offsetX = !settings && bounds.left == 0 ? view.getPaddingLeft() : 0;
        int offsetY = !settings && bounds.top == 0 ? view.getPaddingTop() : 0;
        if (!expanded && !settings) {
            liveBlur.removeBlur(view);
            LiquidGlass.trackPosition(view);
            if (LiquidGlass.drawFlatGlassBackdrop(canvas, view, bounds, glassCorners, trackPath, 255,
                    (recording, padded) -> liveScreen.drawLensBackdrop(recording, padded, view, offsetX, offsetY))) {
                return;
            }
        }
        if ((expanded || settings) && follow != null && follow.enabled()
                && follow.params().transparency() < 100) {
            liveBlur.removeBlur(view);
            liveScreen.releaseTarget(view);
            boolean dim = ThemeBackgrounds.systemNight(view.getResources());
            Panel state = panels.get(panel);
            int alpha = expanded
                    ? (state == null || !Float.isFinite(state.amount)
                            ? 255 : Math.max(0, Math.min(255, Math.round(255 * state.amount))))
                    : 255;
            LiquidGlass.drawFlatGlassBackdrop(canvas, view, bounds, glassCorners, trackPath, follow.shadeGlassOpacity(alpha),
                    (recording, padded) -> {
                        if (offsetX != 0 || offsetY != 0) {
                            int s = recording.save();
                            try {
                                recording.translate(-offsetX, -offsetY);
                                shiftedPadded.set(padded);
                                shiftedPadded.offset(offsetX, offsetY);
                                return follow.drawPanelLensBackdrop(recording, shiftedPadded, view, panel, dim, 255);
                            } finally {
                                recording.restoreToCount(s);
                            }
                        }
                        return follow.drawPanelLensBackdrop(recording, padded, view, panel, dim, 255);
                    });
            return;
        }
        if ((expanded || settings) && LiquidGlass.drawFlatGlassBackdrop(canvas, view, bounds, glassCorners, trackPath, 255,
                (recording, padded) -> liveScreen.drawLensBackdrop(recording, padded, view, offsetX, offsetY))) {
            liveBlur.removeBlur(view);
            return;
        }
        if (MaterialParams.current().glassBlur() > 0) {
            liveBlur.drawHardwareBlur(view, canvas, bounds, corner, settings ? 12 : 14, night, 255);
        } else {
            liveBlur.removeBlur(view);
        }
    }

    private boolean drawGlassBackdrop(View view, Canvas canvas, Rect bounds, float corner, View panel,
            boolean expanded, boolean settings, boolean night, LockWallpaper follow) {
        LiquidGlass.setUniformRadius(glassCorners, corner);
        int offsetX = !settings && bounds.left == 0 ? view.getPaddingLeft() : 0;
        int offsetY = !settings && bounds.top == 0 ? view.getPaddingTop() : 0;
        if (!expanded && !settings) {
            liveBlur.removeBlur(view);
            LiquidGlass.trackPosition(view);
            boolean liveRefracted = LiquidGlass.drawRefractedBackdrop(canvas, view, bounds, glassCorners, trackPath,
                    3.5f, 12f, 14f, .36f, 255,
                    (recording, padded) -> liveScreen.drawLensBackdrop(recording, padded, view, offsetX, offsetY));
            if (liveRefracted) {
                return true;
            }
        }
        if (follow != null && follow.enabled()
                && (!(expanded || settings) || follow.params().transparency() < 100)) {
            liveBlur.removeBlur(view);
            boolean dim = ThemeBackgrounds.systemNight(view.getResources());
            Panel state = panels.get(panel);
            int alpha = expanded
                    ? (state == null || !Float.isFinite(state.amount)
                            ? 255 : Math.max(0, Math.min(255, Math.round(255 * state.amount))))
                    : 255;
            int glassAlpha = (expanded || settings) ? follow.shadeGlassOpacity(alpha) : alpha;
            return LiquidGlass.drawRefractedBackdrop(canvas, view, bounds, glassCorners, trackPath,
                    settings ? 4f : 3.5f, settings ? 10f : 12f, settings ? 10f : 14f,
                    settings ? .32f : .36f, glassAlpha,
                    (recording, padded) -> {
                        if (offsetX != 0 || offsetY != 0) {
                            int s = recording.save();
                            try {
                                recording.translate(-offsetX, -offsetY);
                                shiftedPadded.set(padded);
                                shiftedPadded.offset(offsetX, offsetY);
                                return follow.drawPanelLensBackdrop(recording, shiftedPadded, view, panel, dim, 255);
                            } finally {
                                recording.restoreToCount(s);
                            }
                        }
                        return follow.drawPanelLensBackdrop(recording, padded, view, panel, dim, 255);
                    });
        }
        if (liveBlur.drawHardwareBlur(view, canvas, bounds, corner, bounds == track ? 14 : 12, night, 255)) {
            return false;
        }
        return false;
    }

    private static int boostGlassProgressColor(int baseColor, boolean night) {
        float[] hsv = new float[3];
        Color.colorToHSV(baseColor, hsv);
        if (hsv[1] >= 0.05f) {
            hsv[1] = Math.min(0.88f, Math.max(hsv[1] * 1.45f, night ? 0.42f : 0.48f));
        }
        hsv[2] = night
                ? Math.min(0.96f, Math.max(0.76f, hsv[2]))
                : Math.min(0.78f, Math.max(0.56f, hsv[2] * 0.78f));
        return Color.HSVToColor(hsv);
    }

    private static int lift(int color, float amount) {
        return Color.rgb(Math.round(Color.red(color) + (255 - Color.red(color)) * amount),
                Math.round(Color.green(color) + (255 - Color.green(color)) * amount),
                Math.round(Color.blue(color) + (255 - Color.blue(color)) * amount));
    }

    private static int darken(int color, float strength) {
        return Color.rgb(Math.round(Color.red(color) * strength), Math.round(Color.green(color) * strength),
                Math.round(Color.blue(color) * strength));
    }

    static final class DialogCompat {
        private DialogCompat() {
        }

        static Method resolveShow(Class<?> interactor) throws NoSuchMethodException {
            return GlassModule.exact(interactor, "showH", int.class, boolean.class);
        }

        static Object existingDialog(Field field, Object interactor, Class<?> dialog) throws IllegalAccessException {
            Object owner = field.get(interactor);
            return dialog.isInstance(owner) ? owner : null;
        }

        static float resolvePanelAmount(float trackedAmount, boolean expanded) {
            return !Float.isFinite(trackedAmount)
                    ? (expanded ? 1f : 0f)
                    : Math.max(0f, Math.min(1f, trackedAmount));
        }
    }

    void installDialog(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> dialog = GlassModule.load(loader, DIALOG);
        Class<?> rootClass = GlassModule.load(loader, "androidx.constraintlayout.widget.ConstraintLayout");
        Field dialogRoot = GlassModule.field(dialog, "mDialogView");
        Method interactor = GlassModule.exact(dialog, "getVolumeInteractor");
        Field expanded = GlassModule.field(interactor.getReturnType(), "mExpanded");
        panelExpanded = expanded;
        Method initialize = GlassModule.exact(dialog, "initDialog");
        Method dispatch = GlassModule.exact(rootClass, "dispatchDraw", Canvas.class);
        class Registration extends XC_MethodHook {
            void bind(Object owner, boolean showing) throws ReflectiveOperationException {
                if (owner == null || !(dialogRoot.get(owner) instanceof View view)) {
                    return;
                }
                activePanelView = new WeakReference<>(view);
                Panel panel = panels.computeIfAbsent(view, ignored -> new Panel());
                if (panel.owner.get() == null) {
                    panel.owner = new WeakReference<>(interactor.invoke(owner));
                }
                if (showing) {
                    panel.amount = Float.NaN;
                    panelBackdropBlur.removeBlur(view);
                    if (isGlassMode(volumeStyle.getAsInt())) {
                        liveScreen.prepareForShow(view);
                    }
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    bind(param.thisObject, !initialize.equals(param.method));
                }
            }
        }
        Registration register = new Registration();
        GlassModule.addHook(hooks, initialize, register);
        try {
            GlassModule.addHook(hooks, GlassModule.exact(dialog, "prepareForDialogShow"), register);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError missingPrepare) {
            // showH reuses an existing dialog when configuration has not changed.
            try {
                Class<?> type = interactor.getReturnType();
                Field existing = GlassModule.field(type, "mOplusVolumeDialogView");
                GlassModule.addHook(hooks, DialogCompat.resolveShow(type), new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                        register.bind(DialogCompat.existingDialog(existing, param.thisObject, dialog), true);
                    }
                });
                XposedBridge.log("NotificationGlass: volume panel registration via showH");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError missingShow) {
                XposedBridge.log("NotificationGlass: volume registration limited to initDialog: " + missingShow);
            }
        }
        try {
            Class<?> animHelper = GlassModule.load(loader, VOLUME + "utils.material.OplusVolumeAutoBlurAnimHelper");
            Class<?> autoBlurClass = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.drawable.AutoBlurDrawable");
            GlassModule.addHook(hooks, GlassModule.exact(animHelper, "applyBlurAmount",
                    autoBlurClass, float.class), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(suppressPanelNativeBlur.get())) {
                        param.args[1] = 0f;
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        try {
            Class<?> runtime = GlassModule.load(loader, VOLUME + "utils.material.VolumeBgBlurRuntime");
            Class<?> hostType = GlassModule.load(loader, DIALOG + "$initODICaptionsH$1");
            Field runtimeHost = GlassModule.field(runtime, "host");
            Field hostDialog = GlassModule.field(hostType, "this$0");
            Method panelAmount = GlassModule.exact(runtime, "setPanelAmount", float.class, boolean.class);
            GlassModule.addHook(hooks, panelAmount, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (ownsPanelBackdrop(wallpaper.get())) {
                        suppressPanelNativeBlur.set(Boolean.TRUE);
                        param.setObjectExtra("suppressVolumePanelBlur", Boolean.TRUE);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (Boolean.TRUE.equals(param.getObjectExtra("suppressVolumePanelBlur"))) {
                        suppressPanelNativeBlur.remove();
                    }
                    if (param.hasThrowable()) {
                        return;
                    }
                    Object host = runtimeHost.get(param.thisObject);
                    if (!hostType.isInstance(host)) {
                        return;
                    }
                    Object dialogOwner = hostDialog.get(host);
                    if (dialogOwner == null || !(dialogRoot.get(dialogOwner) instanceof View view)) {
                        return;
                    }
                    Panel panel = panels.get(view);
                    if (panel == null) {
                        register.bind(dialogOwner, false);
                        panel = panels.get(view);
                    }
                    if (panel == null || !(param.args[0] instanceof Float requested)) {
                        return;
                    }
                    float amount = Float.isFinite(requested) ? Math.max(0, Math.min(1, requested)) : 0;
                    if (amount <= 0f) {
                        panelBackdropBlur.removeBlur(view);
                    }
                    if (amount != panel.amount) {
                        panel.amount = amount;
                        if (volumeStyle.getAsInt() != VOLUME_STYLE_DEFAULT) {
                            view.invalidate();
                        }
                        if (isGlassMode(volumeStyle.getAsInt())) {
                            invalidatePanelChildren(view, sliders);
                            invalidatePanelChildren(view, buttons);
                        }
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        GlassModule.addHook(hooks, dispatch, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                Panel panel = panels.get(view);
                if (panel == null) {
                    return;
                }
                LockWallpaper follow = wallpaper.get();
                if (!ownsPanelBackdrop(follow)) {
                    panelBackdropBlur.removeBlur(view);
                    return;
                }
                try {
                    Object owner = panel.owner.get();
                    float amount = DialogCompat.resolvePanelAmount(
                            panel.amount, owner != null && expanded.getBoolean(owner));
                    follow.observeView(view);
                    int alpha = Math.round(255 * amount);
                    if (alpha > 0 && param.args[0] instanceof Canvas canvas) {
                        window.set(view.getScrollX(), view.getScrollY(),
                                view.getScrollX() + view.getWidth(), view.getScrollY() + view.getHeight());
                        SurfaceOptions.BackgroundParams params = follow.params();
                        int transparency = params.transparency();
                        int blurPct = params.backdropBlur();
                        if (transparency > 0 && blurPct > 0) {
                            panelBackdropBlur.drawBackdropBlur(view, canvas, window, blurPct, alpha);
                        } else {
                            panelBackdropBlur.removeBlur(view);
                        }
                        follow.drawPanel(canvas, window,
                                ThemeBackgrounds.systemNight(view.getResources()), alpha);
                    } else {
                        panelBackdropBlur.removeBlur(view);
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    panelBackdropBlur.removeBlur(view);
                    report("panel", error);
                }
            }
        });
    }

    private View findPanel(View view) {
        for (View current = view; current != null;
                current = current.getParent() instanceof View parent ? parent : null) {
            if (panels.containsKey(current)) {
                return current;
            }
        }
        return null;
    }

    private boolean isPanelExpanded(View panel) {
        Panel state = panels.get(panel);
        if (state == null) {
            return false;
        }
        Object owner = state.owner.get();
        try {
            return state.amount > 0f || owner != null && panelExpanded != null && panelExpanded.getBoolean(owner);
        } catch (ReflectiveOperationException | RuntimeException error) {
            report("expanded state", error);
            return false;
        }
    }

    private void invalidatePanelChildren(View panel, WeakHashMap<View, Boolean> children) {
        for (View child : children.keySet()) {
            if (findPanel(child) == panel) {
                child.invalidate();
            }
        }
    }

    void clearRegistrations() {
        sliderClass = null;
        settingsClass = null;
        accessoryClass = null;
        activePanelView.clear();
        List.copyOf(panels.keySet()).forEach(View::invalidate);
        panels.clear();
    }

    void refresh() {
        int mode = volumeStyle.getAsInt();
        if (!isGlassMode(mode)) {
            liveBlur.clear();
            liveScreen.clear();
        }
        if (!isLiquidMode(mode)) {
            liquidEngine.clear();
        }
        LockWallpaper follow = wallpaper.get();
        if (!ownsPanelBackdrop(follow)
                || follow.params().transparency() <= 0 || follow.params().backdropBlur() <= 0) {
            panelBackdropBlur.clear();
        }
        if (resources != null && (mode == VOLUME_STYLE_GRADIENT || mode == VOLUME_STYLE_COLOR)) {
            try {
                if (mode == VOLUME_STYLE_GRADIENT) {
                    backgrounds.tileBitmap(SMALL_TILE, backgrounds.dark(resources));
                }
                if (art.enabled()) {
                    art.slider(false, true);
                }
            } catch (RuntimeException | LinkageError error) {
                report("resources", error);
            }
        }
        List.copyOf(sliders.keySet()).forEach(View::invalidate);
        List.copyOf(panels.keySet()).forEach(View::invalidate);
        List.copyOf(buttons.keySet()).forEach(View::invalidate);
    }

    private void report(String part, Throwable error) {
        if (reportedErrors.add(part)) {
            XposedBridge.log("NotificationGlass: volume " + part + " drawing unavailable");
            XposedBridge.log(error);
        }
    }

    private static final class Panel {
        WeakReference<Object> owner = new WeakReference<>(null);
        float amount = Float.NaN;
    }

    private static final class VolumeLiquidState {
        final SliderLiquidPhysics physics = new SliderLiquidPhysics();
        final SliderLiquidRenderer renderer = new SliderLiquidRenderer();
    }

    private final class VolumeLiquidEngine extends BroadcastReceiver implements SensorEventListener,
            DisplayManager.DisplayListener, Choreographer.FrameCallback, View.OnAttachStateChangeListener {
        private final WeakHashMap<View, VolumeLiquidState> states = new WeakHashMap<>();
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Rect visRect = new Rect();
        private Context app;
        private SensorManager sensors;
        private PowerManager power;
        private DisplayManager displays;
        private Choreographer clock;
        private Sensor listening;
        private boolean screenOff, running, posted, flat = true;
        private int rotation;
        private float density = 3f, gx, gy;
        private long started, sample, flatSince;

        void draw(View view, Canvas canvas, Rect bounds, float radius, float fraction,
                int topColor, int bottomColor) {
            VolumeLiquidState state = states.get(view);
            if (state == null) {
                observe(view);
                state = new VolumeLiquidState();
                states.put(view, state);
                view.addOnAttachStateChangeListener(this);
            }
            state.physics.fill(fraction);
            update();
            state.renderer.drawCustom(view, canvas, bounds, radius, fraction, state.physics, topColor, bottomColor);
            schedule();
        }

        void clear() {
            if (Looper.myLooper() != main.getLooper()) {
                main.post(this::clear);
                return;
            }
            release();
            for (View v : List.copyOf(states.keySet())) {
                if (v != null) {
                    v.removeOnAttachStateChangeListener(this);
                }
            }
            states.clear();
        }

        private void observe(View view) {
            if (app != null) return;
            Context context = view.getContext().getApplicationContext();
            power = context.getSystemService(PowerManager.class);
            sensors = context.getSystemService(SensorManager.class);
            displays = context.getSystemService(DisplayManager.class);
            clock = Choreographer.getInstance();
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            if (displays != null) {
                displays.registerDisplayListener(this, main);
            }
            try {
                context.registerReceiver(this, filter, null, main, Context.RECEIVER_NOT_EXPORTED);
                app = context;
                screenOff = power != null && !power.isInteractive();
            } catch (RuntimeException error) {
                if (displays != null) {
                    displays.unregisterDisplayListener(this);
                }
                throw error;
            }
        }

        private void release() {
            stop();
            if (app == null) return;
            try {
                if (displays != null) displays.unregisterDisplayListener(this);
            } catch (RuntimeException ignored) {}
            try {
                app.unregisterReceiver(this);
            } catch (RuntimeException ignored) {}
            app = null;
        }

        private boolean exposed(View v) {
            if (v == null || !v.isAttachedToWindow() || !v.isShown()
                    || v.getWindowVisibility() != View.VISIBLE) return false;
            Display d = v.getDisplay();
            if (d == null || d.getState() != Display.STATE_ON) return false;
            float alpha = v.getAlpha();
            for (ViewParent parent = v.getParent(); parent instanceof View ancestor; parent = ancestor.getParent()) {
                alpha *= ancestor.getAlpha();
            }
            return alpha > .01f && v.getGlobalVisibleRect(visRect);
        }

        private void update() {
            try {
                boolean enabled = isLiquidMode(volumeStyle.getAsInt())
                        && !screenOff && app != null && (power == null || power.isInteractive());
                View first = null;
                if (enabled) {
                    for (View v : states.keySet()) {
                        if (exposed(v)) {
                            first = v;
                            break;
                        }
                    }
                }
                if (states.isEmpty()) {
                    release();
                } else if (first == null) {
                    stop();
                } else {
                    density = first.getResources().getDisplayMetrics().density;
                    Display d = first.getDisplay();
                    rotation = d != null ? d.getRotation() : Surface.ROTATION_0;
                    if (!running) {
                        running = true;
                        started = SystemClock.elapsedRealtimeNanos();
                        sample = flatSince = 0;
                        flat = true;
                        if (!listen(Sensor.TYPE_GRAVITY) && !listen(Sensor.TYPE_ACCELEROMETER)) {
                            for (VolumeLiquidState s : states.values()) {
                                s.physics.tilt(0, 0);
                            }
                        }
                    }
                    schedule();
                }
            } catch (RuntimeException | LinkageError error) {
                stop();
            }
        }

        private boolean listen(int type) {
            if (sensors == null) return false;
            try {
                Sensor sensor = sensors.getDefaultSensor(type, false);
                if (sensor != null && sensors.registerListener(this, sensor, 20_000, 0, main)) {
                    listening = sensor;
                    return true;
                }
            } catch (RuntimeException ignored) {}
            return false;
        }

        private void stop() {
            running = false;
            if (listening != null) {
                listening = null;
                try {
                    if (sensors != null) sensors.unregisterListener(this);
                } catch (RuntimeException ignored) {}
            }
            if (posted && clock != null) {
                posted = false;
                clock.removeFrameCallback(this);
            }
        }

        private boolean anyAwake() {
            for (Map.Entry<View, VolumeLiquidState> e : states.entrySet()) {
                if (e.getValue().physics.awake && exposed(e.getKey())) {
                    return true;
                }
            }
            return false;
        }

        private void schedule() {
            if (running && !posted && clock != null && anyAwake()) {
                clock.postFrameCallback(this);
                posted = true;
            }
        }

        @Override
        public void doFrame(long time) {
            if (!posted) return;
            posted = false;
            update();
            if (!running) return;
            for (Map.Entry<View, VolumeLiquidState> e : states.entrySet()) {
                View v = e.getKey();
                VolumeLiquidState s = e.getValue();
                if (s.physics.awake && exposed(v)) {
                    s.physics.step(time, density);
                    v.invalidate();
                }
            }
            schedule();
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.values.length < 2) return;
            long now = event.timestamp;
            if (!running || event.sensor != listening || now < started || now <= sample) return;
            update();
            if (!running) return;
            float x = event.values[0], y = event.values[1];
            if (!Float.isFinite(x) || !Float.isFinite(y)) return;
            float k = sample != 0 && event.sensor.getType() == Sensor.TYPE_ACCELEROMETER
                    ? (float) Math.exp((sample - now) / 180_000_000.0) : 0;
            sample = now;
            gx = gx * k + x * (1 - k);
            gy = gy * k + y * (1 - k);
            float rho = (float) Math.hypot(gx, gy) / SensorManager.GRAVITY_EARTH;
            if (rho < .12f) flat = true;
            else if (rho > .20f) flat = false;
            float angle = 0, shake = 0;
            if (flat) {
                if (flatSince == 0) flatSince = now;
                if (now - flatSince < 350_000_000L) return;
            } else {
                flatSince = 0;
                angle = (float) switch (rotation) {
                    case Surface.ROTATION_90 -> Math.atan2(gy, gx);
                    case Surface.ROTATION_180 -> Math.atan2(gx, -gy);
                    case Surface.ROTATION_270 -> Math.atan2(-gy, -gx);
                    default -> Math.atan2(-gx, gy);
                };
                shake = ((x - gx) * gy - (y - gy) * gx)
                        / (rho * SensorManager.GRAVITY_EARTH * SensorManager.GRAVITY_EARTH);
                if (!Float.isFinite(shake)) shake = 0f;
            }
            for (Map.Entry<View, VolumeLiquidState> e : states.entrySet()) {
                if (exposed(e.getKey())) {
                    e.getValue().physics.tilt(angle, shake);
                }
            }
            schedule();
        }

        @Override
        public void onReceive(Context context, Intent intent) {
            screenOff = Intent.ACTION_SCREEN_OFF.equals(intent.getAction());
            if (screenOff) {
                stop();
                for (VolumeLiquidState s : states.values()) {
                    s.physics.reset();
                }
            }
            update();
        }

        @Override public void onDisplayChanged(int id) { update(); }
        @Override public void onDisplayRemoved(int id) { update(); }
        @Override public void onDisplayAdded(int id) {}
        @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
        @Override public void onViewAttachedToWindow(View view) {}

        @Override
        public void onViewDetachedFromWindow(View view) {
            states.remove(view);
            view.removeOnAttachStateChangeListener(this);
            update();
        }
    }
}
