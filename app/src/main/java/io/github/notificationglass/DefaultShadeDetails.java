package io.github.notificationglass;

import android.content.res.ColorStateList;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class DefaultShadeDetails {
    private final HardwareBackdrop liveBlur = new HardwareBackdrop();
    private static final String NOTIFY = "com.oplus.systemui.notification.";
    private static final String BLUR = "com.oplusos.systemui.common.blurability.";
    private static final String CLEAR_ALL_SIZE_NAME = "notification_panel_clear_all_icon_height";
    private static final ColorStateList WHITE_ICON = ColorStateList.valueOf(Color.WHITE);
    private final PanelTint panel;
    private final BooleanSupplier glassEnabled;
    private final Supplier<Style> buttonStyle;
    private final NotificationOutline outline;
    private final NotificationRowBlur rowBlur;
    private final Supplier<LockWallpaper> lockWallpaper;
    private final WeakHashMap<ImageView, ButtonState> buttons = new WeakHashMap<>();
    private final WeakHashMap<ImageView, ButtonState> settingsButtons = new WeakHashMap<>();
    private final WeakHashMap<Object, Boolean> simpleHeaders = new WeakHashMap<>();
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Method applyText;
    private final Method applyView;
    private final Method isHeadsUp;
    private final Object nativeLightText;
    private final Object nativeDarkText;
    private final Method clearAllUpdate;
    private final Method drawButton;
    private final Method acquireProxy;
    private final Method setBlurType;
    private final Method getConfig;
    private final Method setRadius;
    private final Method setCorner;
    private final Method createCorner;
    private final Method applyConfig;
    private final ScrimCompat.AnimPredicate wallpaperAnim;
    private final Field buttonField;
    private final Field managerField;
    private final Object clearAllType;
    private final Object staticBackend;
    private final Object wallpaperBackend;
    private final Object smoothRound;
    private final Constructor<?> maskDrawable;
    private final Method simpleHeaderRefreshSettings;
    private final Method simpleHeaderAttach;
    private final Field simpleHeaderSettingsButton;
    private final Field simpleHeaderLastKey;
    private final Field simpleHeaderBlurManagerDelegate;
    private final Method lazyGetValue;
    private WeakReference<Object> current = new WeakReference<>(null);

    DefaultShadeDetails(ClassLoader loader, BooleanSupplier glassEnabled, Supplier<Style> buttonStyle,
            PanelTint panel, NotificationOutline outline, NotificationRowBlur rowBlur,
            Supplier<LockWallpaper> lockWallpaper)
            throws ReflectiveOperationException {
        this.glassEnabled = glassEnabled;
        this.buttonStyle = buttonStyle;
        this.panel = panel;
        this.outline = outline;
        this.rowBlur = rowBlur;
        this.lockWallpaper = lockWallpaper;
        iconPaint.setColor(Color.WHITE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        Class<?> row = GlassModule.load(loader,
                "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow");
        Class<?> colorMode = GlassModule.load(loader, NOTIFY + "row.material.MaterialColorMode");
        Class<?> textWrapper = GlassModule.load(loader,
                NOTIFY + "row.material.wrapper.TextViewMaterialWrapper");
        applyText = GlassModule.exact(textWrapper, "applyMaterial", Context.class, TextView.class, row, colorMode);
        applyView = GlassModule.exact(textWrapper, "applyMaterial", Context.class, View.class, row, colorMode);
        isHeadsUp = GlassModule.exact(row, "isHeadsUpState");
        nativeLightText = colorMode.getField("NORMAL_DARK").get(null);
        nativeDarkText = colorMode.getField("NORMAL_LIGHT").get(null);
        Class<?> controller = GlassModule.load(loader, NOTIFY + "clearall.ClearAllController");
        Class<?> button = GlassModule.load(loader, NOTIFY + "clearall.OplusClearAllButton");
        Class<?> manager = GlassModule.load(loader, NOTIFY + "blur.ViewBlurManager");
        Class<?> cardType = GlassModule.load(loader, NOTIFY + "blur.ViewBlurManager$CardType");
        Class<?> proxy = GlassModule.load(loader, BLUR + "ViewBlurProxy");
        Class<?> config = GlassModule.load(loader, BLUR + "BlurConfig");
        Class<?> backend = GlassModule.load(loader, BLUR + "ViewBlurProxy$BlurType");
        Class<?> round = GlassModule.load(loader, NOTIFY + "base.radius.SmoothRoundEx");
        Class<?> corner = GlassModule.load(loader, "com.oplus.posteffect.params.CornerParams");
        Class<?> scrim = ScrimCompat.loadScrimClass(loader);
        clearAllUpdate = GlassModule.exact(controller, "updatePlatformBlurDrawable$default", controller);
        drawButton = GlassModule.exact(button, "onDraw", Canvas.class);
        buttonField = GlassModule.field(controller, "clearAll");
        managerField = GlassModule.field(controller, "viewBlurManager");
        acquireProxy = GlassModule.exact(manager, "requireBlurProxyForView", View.class, cardType);
        clearAllType = cardType.getField("CLEAR_ALL").get(null);
        setBlurType = GlassModule.exact(proxy, "setBlurType", backend);
        getConfig = GlassModule.exact(proxy, "getBlurConfig");
        applyConfig = GlassModule.exact(proxy, "applyBlurConfig");
        setRadius = GlassModule.exact(config, "setCornerRadius", float.class);
        setCorner = GlassModule.exact(config, "setGradientStrokeCornerParam", corner);
        createCorner = GlassModule.exact(round, "createDecoratorCornerParams", float.class);
        smoothRound = round.getField("INSTANCE").get(null);
        wallpaperAnim = ScrimCompat.resolveWallpaperAnimLevel(scrim);
        staticBackend = GlassModule.load(loader, BLUR + "ViewBlurProxy$BlurType$BlurTypePlatformStatic")
                .getField("INSTANCE").get(null);
        wallpaperBackend = GlassModule.load(loader, BLUR + "ViewBlurProxy$BlurType$BlurTypeBlendWallpaper")
                .getField("INSTANCE").get(null);
        maskDrawable = GlassModule.load(loader, BLUR + "drawable.MaskBlurDrawable")
                .getDeclaredConstructor(proxy, Drawable.class, int.class);
        maskDrawable.setAccessible(true);
        Method hdrRefresh = null;
        Method hdrAttach = null;
        Field hdrBtn = null;
        Field hdrLastKey = null;
        Field hdrBlurDelegate = null;
        Method lazyGet = null;
        try {
            Class<?> simpleHeader = GlassModule.load(loader, "com.oplus.systemui.separate.OplusQSSimpleHeader");
            hdrRefresh = GlassModule.exact(simpleHeader, "refreshSettingsButtonBackground");
            hdrBtn = GlassModule.field(simpleHeader, "settingsButton");
            try {
                hdrAttach = GlassModule.exact(simpleHeader, "onAttachedToWindow");
            } catch (NoSuchMethodException ignored) {
            }
            try {
                hdrLastKey = GlassModule.field(simpleHeader, "lastSettingsBgApplyKey");
            } catch (NoSuchFieldException ignored) {
            }
            try {
                hdrBlurDelegate = GlassModule.field(simpleHeader, "viewBlurManager$delegate");
                lazyGet = hdrBlurDelegate.getType().getMethod("getValue");
            } catch (NoSuchFieldException | NoSuchMethodException ignored) {
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        simpleHeaderRefreshSettings = hdrRefresh;
        simpleHeaderAttach = hdrAttach;
        simpleHeaderSettingsButton = hdrBtn;
        simpleHeaderLastKey = hdrLastKey;
        simpleHeaderBlurManagerDelegate = hdrBlurDelegate;
        lazyGetValue = lazyGet;
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, applyText, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(param.args[3] instanceof Enum<?> mode)) {
                    return;
                }
                if (param.args[2] instanceof View row && (outline.bannerLayout(row) != null
                        || Boolean.TRUE.equals(isHeadsUp.invoke(row)))) {
                    return;
                }
                Style style = buttonStyle.get();
                if ((glassEnabled.getAsBoolean() || style == Style.COLOR
                        || style == Style.LIQUID_GLASS || style == Style.FLAT_GLASS)
                        && panel.isCurrentUnlocked()
                        && param.args[2] instanceof View
                        && ("MATERIAL".equals(mode.name()) || "NORMAL_LIGHT".equals(mode.name()))) {
                    param.args[3] = nativeLightText;
                }
            }
        });
        GlassModule.addHook(hooks, clearAllUpdate, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object controller = param.args[0];
                if (current.get() != controller) {
                    current = new WeakReference<>(controller);
                }
                if (!param.hasThrowable() && buttonField.get(controller) instanceof ImageView button) {
                    syncButton(button, controller);
                }
            }
        });
        GlassModule.addHook(hooks, drawButton, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                syncButton((ImageView) param.thisObject, current.get());
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                ImageView button = (ImageView) param.thisObject;
                if (buttonStyle.get() != Style.OFF && button.getDrawable() == null
                        && buttons.containsKey(button)) {
                    drawFallbackIcon(button, (Canvas) param.args[0]);
                }
            }
        });
        if (simpleHeaderRefreshSettings != null && simpleHeaderSettingsButton != null) {
            XC_MethodHook headerHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (param.hasThrowable() || param.thisObject == null) {
                        return;
                    }
                    Object header = param.thisObject;
                    simpleHeaders.put(header, Boolean.TRUE);
                    if (simpleHeaderSettingsButton.get(header) instanceof ImageView btn) {
                        syncSettingsButton(btn, header);
                    }
                }
            };
            GlassModule.addHook(hooks, simpleHeaderRefreshSettings, headerHook);
            if (simpleHeaderAttach != null) {
                GlassModule.addHook(hooks, simpleHeaderAttach, headerHook);
            }
        }
    }

    void refresh() throws ReflectiveOperationException {
        Style currentStyle = buttonStyle.get();
        if (currentStyle != Style.LIQUID_GLASS && currentStyle != Style.FLAT_GLASS) liveBlur.clear();
        Object controller = current.get();
        if (controller != null) {
            clearAllUpdate.invoke(null, controller);
        }
        for (ImageView button : List.copyOf(buttons.keySet())) {
            syncButton(button, controller);
            button.invalidate();
        }
        if (simpleHeaderRefreshSettings != null && simpleHeaderSettingsButton != null) {
            boolean turningOff = buttonStyle.get() == Style.OFF;
            for (Object header : List.copyOf(simpleHeaders.keySet())) {
                if (header == null) {
                    continue;
                }
                try {
                    if (turningOff) {
                        if (simpleHeaderSettingsButton.get(header) instanceof ImageView btn) {
                            syncSettingsButton(btn, header);
                        }
                        if (simpleHeaderLastKey != null) {
                            simpleHeaderLastKey.set(header, null);
                        }
                        simpleHeaderRefreshSettings.invoke(header);
                    } else if (simpleHeaderSettingsButton.get(header) instanceof ImageView btn) {
                        syncSettingsButton(btn, header);
                        btn.invalidate();
                    }
                } catch (ReflectiveOperationException | RuntimeException error) {
                    XposedBridge.log(error);
                }
            }
            for (ImageView btn : List.copyOf(settingsButtons.keySet())) {
                if (btn != null) {
                    btn.invalidate();
                }
            }
        }
    }

    void deoptimizeCallers(Method deopt) throws ReflectiveOperationException {
        deopt.invoke(null, applyView);
    }

    private void syncButton(ImageView button, Object controller) {
        Style style = buttonStyle.get();
        if (style != Style.LIQUID_GLASS && style != Style.FLAT_GLASS) liveBlur.removeBlur(button);
        ButtonState state = buttons.get(button);
        if (style == Style.OFF) {
            if (state != null) {
                buttons.remove(button);
                if (button.getBackground() == state.moduleBackground.get()) {
                    button.setBackground(state.stockBackground);
                }
                if (button.getBackgroundTintList() == null) {
                    button.setBackgroundTintList(state.stockBackgroundTint);
                }
                if (WHITE_ICON.equals(button.getImageTintList())) {
                    button.setImageTintList(state.stockIconTint);
                }
                button.setClipToOutline(state.stockClip);
            }
            return;
        }
        Drawable nativeBackground = button.getBackground();
        if (state == null) {
            state = new ButtonState(button);
            buttons.put(button, state);
        } else if (nativeBackground != state.moduleBackground.get()) {
            state.stockBackground = nativeBackground;
            state.stockClip = button.getClipToOutline();
        }
        if (button.getBackgroundTintList() != null) {
            state.stockBackgroundTint = button.getBackgroundTintList();
            button.setBackgroundTintList(null);
        }
        if (!WHITE_ICON.equals(button.getImageTintList())) {
            state.stockIconTint = button.getImageTintList();
            button.setImageTintList(WHITE_ICON);
        }
        boolean canAttachGlass = style == Style.GLASS && controller != null
                && currentButtonIs(controller, button);
        if (state.style == style && nativeBackground == state.moduleBackground.get()
                && (!canAttachGlass || state.glassController.get() == controller)) {
            return;
        }
        Drawable fallback = fallbackBackground();
        Drawable styled = switch (style) {
            case COLOR, LIQUID_GLASS, FLAT_GLASS -> shadeGlassBackground(fallback, button, style);
            default -> null;
        };
        if (canAttachGlass) {
            try {
                styled = glassBackground(controller, button, fallback);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }
        Drawable replacement = styled != null ? styled
                : style == Style.GLASS ? shadeGlassBackground(fallback, button, style) : fallback;
        state.moduleBackground = new WeakReference<>(replacement);
        state.style = style;
        state.glassController = new WeakReference<>(canAttachGlass ? controller : null);
        button.setClipToOutline(false);
        button.setBackground(replacement);
    }

    private void syncSettingsButton(ImageView button, Object header) {
        Style style = buttonStyle.get();
        if (style != Style.LIQUID_GLASS && style != Style.FLAT_GLASS) liveBlur.removeBlur(button);
        ButtonState state = settingsButtons.get(button);
        if (style == Style.OFF) {
            if (state != null) {
                settingsButtons.remove(button);
                if (button.getBackground() == state.moduleBackground.get()) {
                    button.setBackground(state.stockBackground);
                }
                if (button.getBackgroundTintList() == null) {
                    button.setBackgroundTintList(state.stockBackgroundTint);
                }
                if (WHITE_ICON.equals(button.getImageTintList())) {
                    button.setImageTintList(state.stockIconTint);
                }
                button.setClipToOutline(state.stockClip);
            }
            return;
        }
        Drawable nativeBackground = button.getBackground();
        if (state == null) {
            state = new ButtonState(button);
            settingsButtons.put(button, state);
        } else if (nativeBackground != state.moduleBackground.get()) {
            state.stockBackground = nativeBackground;
            state.stockClip = button.getClipToOutline();
        }
        if (button.getBackgroundTintList() != null) {
            state.stockBackgroundTint = button.getBackgroundTintList();
            button.setBackgroundTintList(null);
        }
        if (!WHITE_ICON.equals(button.getImageTintList())) {
            state.stockIconTint = button.getImageTintList();
            button.setImageTintList(WHITE_ICON);
        }
        if (state.style == style && nativeBackground == state.moduleBackground.get()) {
            button.invalidate();
            return;
        }
        Drawable fallback = fallbackBackground();
        Drawable styled = switch (style) {
            case COLOR, LIQUID_GLASS, FLAT_GLASS -> shadeGlassBackground(fallback, button, style);
            default -> null;
        };
        if (style == Style.GLASS && header != null) {
            try {
                styled = glassSettingsBackground(header, button, fallback);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }
        Drawable replacement = styled != null ? styled
                : style == Style.GLASS ? shadeGlassBackground(fallback, button, style) : fallback;
        state.moduleBackground = new WeakReference<>(replacement);
        state.style = style;
        state.glassController = new WeakReference<>(header);
        button.setClipToOutline(false);
        button.setBackground(replacement);
    }

    private Drawable glassSettingsBackground(Object header, ImageView button, Drawable fallback)
            throws ReflectiveOperationException {
        if (simpleHeaderBlurManagerDelegate == null || lazyGetValue == null) {
            return null;
        }
        Object delegate = simpleHeaderBlurManagerDelegate.get(header);
        Object blurManager = delegate != null ? lazyGetValue.invoke(delegate) : null;
        if (blurManager == null) {
            return null;
        }
        Object proxy = acquireProxy.invoke(blurManager, button, clearAllType);
        if (proxy == null) {
            return null;
        }
        Object backend = wallpaperAnim.evaluate(null)
                ? wallpaperBackend : staticBackend;
        setBlurType.invoke(proxy, backend);
        Object config = getConfig.invoke(proxy);
        float radius = clearAllRadius(button, true);
        setRadius.invoke(config, radius);
        setCorner.invoke(config, createCorner.invoke(smoothRound, radius));
        applyConfig.invoke(proxy);
        Drawable drawable = (Drawable) maskDrawable.newInstance(proxy, fallback, Color.TRANSPARENT);
        rowBlur.trackClearAllProxy(proxy);
        return new InsetDrawable(shadeGlassBackground(drawable, button, Style.GLASS), 0);
    }

    private boolean currentButtonIs(Object controller, ImageView button) {
        try {
            return buttonField.get(controller) == button;
        } catch (IllegalAccessException error) {
            XposedBridge.log(error);
            return false;
        }
    }

    private Drawable glassBackground(Object controller, ImageView button, Drawable fallback)
            throws ReflectiveOperationException {
        Object proxy = acquireProxy.invoke(managerField.get(controller), button, clearAllType);
        if (proxy == null) {
            return null;
        }
        Object backend = wallpaperAnim.evaluate(null)
                ? wallpaperBackend : staticBackend;
        setBlurType.invoke(proxy, backend);
        Object config = getConfig.invoke(proxy);
        float radius = clearAllRadius(button, false);
        setRadius.invoke(config, radius);
        setCorner.invoke(config, createCorner.invoke(smoothRound, radius));
        applyConfig.invoke(proxy);
        Drawable drawable = (Drawable) maskDrawable.newInstance(proxy, fallback, Color.TRANSPARENT);
        rowBlur.trackClearAllProxy(proxy);
        // ClearAllController mutates an existing MaskBlurDrawable's fallback and mask in place.
        return new InsetDrawable(shadeGlassBackground(drawable, button, Style.GLASS), 0);
    }

    private static float clearAllRadius(ImageView button, boolean preferMeasured) {
        int dim = Math.min(button.getWidth(), button.getHeight());
        if (preferMeasured && dim > 0) {
            return dim / 2f;
        }
        int fallbackPx = dim > 0 ? dim
                : Math.round(48f * button.getResources().getDisplayMetrics().density);
        return ResourceIds.dimensionPixelSize(button.getResources(),
                ControlActivity.SYSTEM_UI, CLEAR_ALL_SIZE_NAME, fallbackPx) / 2f;
    }

    private Drawable shadeGlassBackground(Drawable drawable, ImageView button, Style style) {
        ShadeGlassBackdropDrawable backdrop = new ShadeGlassBackdropDrawable(drawable, button, style);
        LockWallpaper follow = lockWallpaper.get();
        if (follow != null) {
            follow.observeView(button);
            follow.track(backdrop);
        }
        return backdrop;
    }

    private final class ShadeGlassBackdropDrawable extends DrawableWrapper {
        private final WeakReference<ImageView> host;
        private final Style style;
        private final float[] glassCorners = new float[4];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF area = new RectF();
        private final Path shape = new Path();
        private int alpha;

        ShadeGlassBackdropDrawable(Drawable nativeBackground, ImageView button, Style style) {
            super(nativeBackground);
            this.style = style;
            host = new WeakReference<>(button);
            alpha = nativeBackground.getAlpha();
        }

        @Override
        public void draw(Canvas canvas) {
            if (style == Style.GLASS) {
                super.draw(canvas);
            }
            LockWallpaper follow = lockWallpaper.get();
            ImageView button = host.get();
            Rect bounds = getBounds();
            if (button == null || bounds.isEmpty() || alpha <= 0) {
                if (button != null) liveBlur.removeBlur(button);
                return;
            }
            area.set(bounds);
            float radius = Math.min(bounds.width(), bounds.height()) * .5f;
            shape.rewind();
            shape.addRoundRect(area, radius, radius, Path.Direction.CW);
            LiquidGlass.setUniformRadius(glassCorners, radius);
            if (style == Style.LIQUID_GLASS) {
                boolean hasBackdrop = follow != null && follow.enabled()
                        && follow.params().transparency() < 100;
                boolean hardware = false;
                if (!hasBackdrop) {
                    hardware = liveBlur.drawHardwareBlur(button, canvas, bounds, radius, 14,
                            ThemeBackgrounds.systemNight(button.getResources()), alpha);
                } else {
                    liveBlur.removeBlur(button);
                }
                boolean refracted = !hardware && follow != null && follow.enabled()
                        && LiquidGlass.drawRefractedBackdrop(canvas, button, bounds, glassCorners, shape,
                                7f, 20f, 22f, .34f, follow.shadeGlassOpacity(alpha),
                                (recording, padded) -> follow.drawPageLensBackdrop(recording, padded,
                                        button, ThemeBackgrounds.systemNight(button.getResources()), 255, true));
                LiquidGlass.drawSpecularOverlay(canvas, button, bounds, glassCorners, shape,
                        true, !refracted, alpha, 0x42101826);
            } else if (style == Style.FLAT_GLASS) {
                boolean hasBackdrop = follow != null && follow.enabled()
                        && follow.params().transparency() < 100;
                if (!hasBackdrop && MaterialParams.current().glassBlur() > 0) {
                    liveBlur.drawHardwareBlur(button, canvas, bounds, radius, 14,
                            ThemeBackgrounds.systemNight(button.getResources()), alpha);
                } else {
                    liveBlur.removeBlur(button);
                    if (hasBackdrop) {
                        boolean night = ThemeBackgrounds.systemNight(button.getResources());
                        LiquidGlass.drawFlatGlassBackdrop(canvas, button, bounds, glassCorners, shape,
                                follow.shadeGlassOpacity(alpha),
                                (recording, padded) -> follow.drawPageLensBackdrop(recording, padded,
                                        button, night, 255, true));
                    }
                }
                LiquidGlass.drawFlatGlassOverlay(canvas, button, bounds, glassCorners, shape, alpha, false);
            } else if (style != Style.COLOR && follow != null && follow.enabled()) {
                int save = canvas.save();
                try {
                    canvas.clipPath(shape);
                    follow.drawShadeGlassBackdrop(canvas, bounds, button,
                            ThemeBackgrounds.systemNight(button.getResources()), alpha);
                } finally {
                    canvas.restoreToCount(save);
                }
            }
            if (style == Style.COLOR) {
                paint.setStyle(Paint.Style.FILL);
                if (outline.usesDarkSolid()) {
                    paint.setColor(outline.notificationColor(button));
                    paint.setAlpha(alpha);
                    canvas.drawPath(shape, paint);
                    float stroke = button.getResources().getDisplayMetrics().density;
                    float half = stroke * 0.5f;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(stroke);
                    paint.setColor(0x30ffffff);
                    paint.setAlpha(0x30 * alpha / 255);
                    area.inset(half, half);
                    canvas.drawRoundRect(area, Math.max(0f, radius - half), Math.max(0f, radius - half), paint);
                    area.set(bounds);
                } else {
                    MaterialParams mp = MaterialParams.current();
                    int body = mp.applySolidArgb(outline.solidCardColor(button), 255);
                    paint.setColor(body);
                    paint.setAlpha(paint.getAlpha() * alpha / 255);
                    canvas.drawPath(shape, paint);
                    int borderAlpha = mp.scaleBorderAlpha(0x28);
                    if (borderAlpha > 0) {
                        float stroke = Math.max(1f, 0.5f * button.getResources().getDisplayMetrics().density);
                        float half = stroke * 0.5f;
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(stroke);
                        paint.setColor(0x00ffffff | (borderAlpha << 24));
                        paint.setAlpha(borderAlpha * alpha / 255);
                        area.inset(half, half);
                        canvas.drawRoundRect(area, Math.max(0f, radius - half), Math.max(0f, radius - half), paint);
                        area.set(bounds);
                    }
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            super.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public int getAlpha() { return alpha; }
        @Override public ConstantState getConstantState() { return null; }
    }

    private static Drawable fallbackBackground() {
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0x88405165);
        pill.setCornerRadius(1000f);
        return pill;
    }

    private void drawFallbackIcon(ImageView button, Canvas canvas) {
        float x = button.getWidth() / 2f;
        float y = button.getHeight() / 2f;
        float size = Math.min(x, y) * .32f;
        iconPaint.setStrokeWidth(Math.max(1f, size * .19f));
        canvas.drawLine(x - size, y - size, x + size, y + size, iconPaint);
        canvas.drawLine(x + size, y - size, x - size, y + size, iconPaint);
    }

    private static final class ButtonState {
        Drawable stockBackground;
        ColorStateList stockBackgroundTint;
        ColorStateList stockIconTint;
        boolean stockClip;
        WeakReference<Drawable> moduleBackground = new WeakReference<>(null);
        WeakReference<Object> glassController = new WeakReference<>(null);
        Style style;

        ButtonState(ImageView button) {
            stockBackground = button.getBackground();
            stockBackgroundTint = button.getBackgroundTintList();
            stockIconTint = button.getImageTintList();
            stockClip = button.getClipToOutline();
        }
    }
}
