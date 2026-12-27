package io.github.notificationglass;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class NotificationOutline {
    private final HardwareBackdrop liveBlur = new HardwareBackdrop();
    private final LiveScreenBackdrop liveScreen = new LiveScreenBackdrop();
    private final BannerLiquidRim bannerRim = new BannerLiquidRim();
    private static final String ROW = "com.android.systemui.statusbar.notification.row.";
    private static final String GROUP_TINT = "notificationglass.groupTint";
    private static final String LOCK_GLASS = "notificationglass.lockGlass";
    private static final String IMMERSIVE_STACK =
            "com.oplus.systemui.notification.lockscreen.immersive.OplusImmersiveBgContainer";
    private static final String TILE_ART = "status_bar_qs_tile_bg_inactive";
    private static final int THEME_BLUE_SCRIM = 0xff224c8c;
    private static final int THEME_BLUE_PANEL = 0xff4b6ca1;
    private static final int LIGHT_BANNER = 0x73e5eefb;
    private static final int DARK_BANNER = 0x73182134;
    private static final int BANNER_HW_BLUR_DP = 7;
    private static final int BANNER_SOLID_BLUR_DP = 14;
    private static final int BANNER_FLAT_BLUR_DP = 14;
    private static final float SOLID_DARK_TEXT_LUMA_THRESHOLD = 0.28f;
    private static final float BANNER_FALLBACK_BLUR_DP = 2.5f;
    private static final float BANNER_FALLBACK_REFRACTION_HEIGHT_DP = 22f;
    private static final float BANNER_FALLBACK_REFRACTION_AMOUNT_DP = 26f;
    private static final float BANNER_FALLBACK_DISPERSION = 0.50f;

    private final Method onDraw;
    private final Method baseDraw;
    private final Method initBackground;
    private final Method actualHeight;
    private final Method isHeadsUp;
    private final Method getBackgroundExtension;
    private final Method getOplusStyle;
    private final Method calculateAndDrawIcon;
    private final Method rowEntry;
    private final Method entryNotification;
    private final Field rowBackground;
    private final Field onKeyguard;
    private final Field background;
    private final Field radii;
    private final Field clipTop;
    private final Field clipBottom;
    private final Field topOverlap;
    private final Field bottomOverlap;
    private final Field expanding;
    private final Class<?> rowClass;
    private final Class<?> stackClass;
    private final Class<?> bannerLayoutClass;
    private final Supplier<Style> style;
    private final BooleanSupplier ongoingGradient;
    private BooleanSupplier darkSolid = () -> false;
    private final DecorationArt art;
    private final LockScreenGlass lockGlass;
    private final Supplier<LockWallpaper> lockWallpaper;
    private final Rect shadeGlassBounds = new Rect();
    private final Rect bannerBlurBounds = new Rect();
    private final Rect ongoingSrc = new Rect();
    private final Rect ongoingDst = new Rect();
    private final RectF shadeGlassArea = new RectF();
    private final Path shadeGlassPath = new Path();
    private final float[] glassCorners = new float[4];
    private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ongoingBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final ThemeBackgrounds backgrounds;
    private final IntSupplier accent;
    private final WeakHashMap<Drawable, Boolean> groupDrawn = new WeakHashMap<>();
    private boolean loggedGroupDraw;
    private Class<?> childrenClass;
    private Class<?> groupOverlayClass;
    private Method groupClipBottom;
    private final WeakHashMap<View, BubbleDrawable> cards = new WeakHashMap<>();
    private final WeakHashMap<View, DecorationArt.Stamp> bannerStamps = new WeakHashMap<>();
    private Supplier<Style> bannerStyle = () -> Style.OFF;
    private IntSupplier bannerArt = () -> -1;
    private BannerBackdrop bannerBackdrop;
    private BannerText bannerText;
    private BannerText bannerDarkArt;
    private Bitmap tile;
    private Shader ongoingFill;
    private boolean preparedNight;
    private int preparedAccent = -1;
    private int cardFill = THEME_BLUE_PANEL;
    private Field customRowBackground;
    private Method getTempDrawable;
    private boolean nativeLockDrawing;

    NotificationOutline(ClassLoader loader, Supplier<Style> style, BooleanSupplier ongoingGradient,
            DecorationArt art, ThemeBackgrounds backgrounds, IntSupplier accent, LockScreenGlass lockGlass,
            Supplier<LockWallpaper> lockWallpaper)
            throws ReflectiveOperationException {
        this.style = style;
        this.ongoingGradient = ongoingGradient;
        this.art = art;
        this.backgrounds = backgrounds;
        this.accent = accent;
        this.lockGlass = lockGlass;
        this.lockWallpaper = lockWallpaper;
        Class<?> view = GlassModule.load(loader, ROW + "NotificationBackgroundView");
        Class<?> activatable = GlassModule.load(loader, ROW + "ActivatableNotificationView");
        rowClass = GlassModule.load(loader, ROW + "ExpandableNotificationRow");
        isHeadsUp = GlassModule.exact(rowClass, "isHeadsUpState");
        rowEntry = GlassModule.exact(rowClass, "getEntry");
        entryNotification = GlassModule.exact(rowEntry.getReturnType(), "getSbn");
        stackClass = GlassModule.load(loader,
                "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout");
        bannerLayoutClass = GlassModule.load(loader,
                "com.oplus.systemui.notification.headsup.windowframe.HeadsUpLayout");
        onDraw = GlassModule.exact(view, "onDraw", Canvas.class);
        baseDraw = GlassModule.exact(view, "draw", Canvas.class, Drawable.class);
        getBackgroundExtension = GlassModule.exact(view, "getExt");
        getOplusStyle = GlassModule.exact(getBackgroundExtension.getReturnType(), "getOplusStyle");
        calculateAndDrawIcon = GlassModule.exact(getBackgroundExtension.getReturnType(),
                "calculateAndDrawIcon", view, Canvas.class);
        initBackground = GlassModule.exact(activatable, "initBackground");
        actualHeight = GlassModule.exact(view, "getActualHeight");
        rowBackground = GlassModule.field(activatable, "mBackgroundNormal");
        onKeyguard = GlassModule.field(view, "mOnKeyguard");
        background = GlassModule.field(view, "mBackground");
        radii = GlassModule.field(view, "mCornerRadii");
        clipTop = GlassModule.field(view, "mClipTopAmount");
        clipBottom = GlassModule.field(view, "mClipBottomAmount");
        topOverlap = GlassModule.field(view, "mTopOverlap");
        bottomOverlap = GlassModule.field(view, "mBottomOverlap");
        expanding = GlassModule.field(view, "mExpandAnimationRunning");
    }

    void setBannerAppearance(Supplier<Style> bannerStyle, BannerBackdrop bannerBackdrop, BannerText bannerText,
            BannerText bannerDarkArt, IntSupplier bannerArt) {
        this.bannerStyle = bannerStyle;
        this.bannerBackdrop = bannerBackdrop;
        this.bannerText = bannerText;
        this.bannerDarkArt = bannerDarkArt;
        this.bannerArt = bannerArt;
    }

    void setDarkSolid(BooleanSupplier darkSolid) {
        this.darkSolid = darkSolid != null ? darkSolid : () -> false;
    }

    boolean usesDarkSolid() {
        return darkSolid.getAsBoolean();
    }

    interface BannerBackdrop {
        Drawable forView(Object layout, View background) throws ReflectiveOperationException;
    }

    interface BannerText {
        boolean isDark(View row) throws ReflectiveOperationException;
    }

    boolean prepare(Context context) {
        boolean dark = backgrounds.dark(context.getResources());
        preparedNight = dark;
        preparedAccent = accent.getAsInt();
        tile = null;
        ongoingFill = null;
        cardFill = ThemeColors.apply(dark ? ThemeBackgrounds.DARK_PANEL : panelFill(context), preparedAccent);
        Bitmap bitmap = backgrounds.image(TILE_ART, dark);
        if (bitmap == null || bitmap.getWidth() < 8 || bitmap.getHeight() < 8 || !bitmap.hasAlpha()
                || Color.alpha(bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2)) >= 224) {
            return false;
        }
        tile = bitmap;
        ongoingFill = backgrounds.ongoingCardGradient(dark);
        return true;
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, initBackground, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (rowClass.isInstance(param.thisObject)
                        && rowBackground.get(param.thisObject) instanceof View view) {
                    cards.putIfAbsent(view, null);
                }
            }
        });
        GlassModule.addHook(hooks, onDraw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = (View) param.thisObject;
                cards.putIfAbsent(view, null);
                Object layout = bannerLayout(view);
                if (usesLockGlass(view)) {
                    releaseBannerLiveBackdrop(view);
                    param.setObjectExtra(LOCK_GLASS, true);
                    if (!nativeLockDrawing) {
                        Canvas canvas = (Canvas) param.args[0];
                        drawLockBackground(view, canvas, null);
                        Object extension = getBackgroundExtension.invoke(view);
                        if (expanding.getBoolean(view) && extension != null
                                && Boolean.TRUE.equals(getOplusStyle.invoke(extension))) {
                            calculateAndDrawIcon.invoke(extension, view, canvas);
                        }
                        param.setResult(null);
                    }
                    return;
                }
                boolean shade = layout == null;
                if (shade && (lockGlass.isLockedIncludingDoze() || !isShadeCardBackground(view))) {
                    releaseBannerLiveBackdrop(view);
                    return;
                }
                Style current = shade ? style.get() : bannerStyle.get();
                Canvas canvas = (Canvas) param.args[0];
                if (current == Style.LIQUID_GLASS || current == Style.FLAT_GLASS) {
                    param.setResult(null);
                    return;
                }
                if (current == Style.COLOR) {
                    if (shade) {
                        releaseBannerLiveBackdrop(view);
                    } else {
                        releaseBannerRim(view);
                    }
                    drawShadeGlass(view, canvas, current, !shade);
                    if (!shade && bannerArt.getAsInt() >= 0) {
                        drawClipped(view, canvas, bannerStamp(view, (View) findCardRow(view)), true);
                    }
                    param.setResult(null);
                    return;
                }
                releaseBannerLiveBackdrop(view);
                if (shade && current == Style.GLASS) {
                    LockWallpaper follow = lockWallpaper.get();
                    if (follow != null && follow.enabled() && !hasNativeBlur(view)) {
                        param.setResult(null);
                    }
                    return;
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable() || Boolean.TRUE.equals(param.getObjectExtra(LOCK_GLASS))) {
                    return;
                }
                View view = (View) param.thisObject;
                Object layout = bannerLayout(view);
                Canvas canvas = (Canvas) param.args[0];
                if (layout == null) {
                    Style current = style.get();
                    if ((current == Style.GLASS || current == Style.LIQUID_GLASS
                            || current == Style.FLAT_GLASS)
                            && !lockGlass.isLockedIncludingDoze() && isShadeCardBackground(view)) {
                        drawShadeGlass(view, canvas, current, false);
                    }
                    return;
                }
                Style current = bannerStyle.get();
                if (current == Style.COLOR || current == Style.OFF && bannerArt.getAsInt() < 0) {
                    return;
                }
                if (current == Style.LIQUID_GLASS || current == Style.FLAT_GLASS) {
                    drawShadeGlass(view, canvas, current, true);
                }
                if (bannerArt.getAsInt() >= 0) {
                    Drawable nativeBackground = (Drawable) background.get(view);
                    DecorationArt.Stamp stamp = bannerStamp(view, (View) findCardRow(view));
                    boolean useNativeBounds = nativeBackground == null || nativeBackground.getBounds().isEmpty();
                    if (!useNativeBounds) {
                        stamp.setBounds(nativeBackground.getBounds());
                    }
                    drawClipped(view, canvas, stamp, useNativeBounds);
                }
            }
        });
        installGroupOverlay(hooks);
    }

    private void installGroupOverlay(List<XC_MethodHook.Unhook> hooks) {
        List<XC_MethodHook.Unhook> pending = new ArrayList<>();
        try {
            ClassLoader loader = onDraw.getDeclaringClass().getClassLoader();
            Class<?> group = GlassModule.load(loader,
                    "com.oplus.systemui.statusbar.notification.view.GroupOverlayContainerView");
            Class<?> autoBlur = GlassModule.load(loader,
                    "com.oplusos.systemui.common.blurability.drawable.AutoBlurDrawable");
            Class<?> clip = group.getSuperclass();
            Method path = GlassModule.exact(clip, "getRoundClipPath");
            Method topRadius = GlassModule.exact(clip, "getTopCornerRadius");
            Method bottomRadius = GlassModule.exact(clip, "getBottomCornerRadius");
            Field tint = GlassModule.field(group, "overlayMaskDrawer");
            Method draw = GlassModule.exact(autoBlur, "draw", Canvas.class);
            Method drawMasks = GlassModule.exact(group, "onDraw", Canvas.class);
            // flushBackground replaces this drawable repeatedly. Leave it installed so the
            // system can continue updating its proxy, clipping, visibility and animation.
            GlassModule.addHook(pending, draw, new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    Drawable background = (Drawable) param.thisObject;
                    if (!(background.getCallback() instanceof View view) || !group.isInstance(view)
                            || view.getBackground() != background) {
                        return;
                    }
                    groupDrawn.put(background, false);
                    cards.putIfAbsent(view, null);
                    Style current = style.get();
                    boolean locked = lockGlass.isLockedIncludingDoze();
                    if (!Style.isProgrammatic(current) || locked && (!lockGlass.hasLockStyle() || lockGlass.isDozing())) {
                        return;
                    }
                    Path mask = (Path) path.invoke(view);
                    if (mask == null || mask.isEmpty()) {
                        return;
                    }
                    float top = (float) topRadius.invoke(view);
                    float bottom = (float) bottomRadius.invoke(view);
                    if (drawGroupBackground(view, (Canvas) param.args[0], mask, top, bottom, locked, current)) {
                        groupDrawn.put(background, true);
                        if (!loggedGroupDraw) {
                            loggedGroupDraw = true;
                            XposedBridge.log("NotificationGlass: group overlay material=" + current + " locked=" + locked);
                        }
                        param.setResult(null);
                    }
                }
            });
            GlassModule.addHook(pending, drawMasks, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    View view = (View) param.thisObject;
                    if (!Boolean.TRUE.equals(groupDrawn.replace(view.getBackground(), false))) {
                        return;
                    }
                    // Low-Gaussian ROMs redraw a tinted copy of the original base here.
                    // Keep onDraw itself, the stack mask and the AOD mask intact.
                    Object drawer = tint.get(view);
                    if (drawer != null) {
                        param.setObjectExtra(GROUP_TINT, drawer);
                        tint.set(view, null);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    Object drawer = param.getObjectExtra(GROUP_TINT);
                    if (drawer != null && tint.get(param.thisObject) == null) {
                        tint.set(param.thisObject, drawer);
                    }
                }
            });
            installSolidGroupClipping(loader, group, pending);
            hooks.addAll(pending);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            pending.forEach(XC_MethodHook.Unhook::unhook);
            XposedBridge.log("NotificationGlass: group overlay unavailable: " + unavailable);
        }
    }

    private void installSolidGroupClipping(ClassLoader loader, Class<?> group, List<XC_MethodHook.Unhook> hooks) {
        try {
            Class<?> extension = GlassModule.load(loader,
                    "com.oplus.systemui.statusbar.notification.stack.OplusNotificationChildrenContainerOverlayExImpl");
            Field overlay = GlassModule.field(extension, "overlayContainer");
            Method progress = GlassModule.exact(extension, "onGroupExpansionProgressChange", float.class);
            Method bottom = GlassModule.exact(group.getSuperclass(), "getClipBottomAmount");
            Class<?> children = GlassModule.load(loader,
                    "com.android.systemui.statusbar.notification.stack.NotificationChildrenContainer");
            GlassModule.addHook(hooks, progress, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (style.get() != Style.COLOR || lockGlass.isLockedIncludingDoze()
                            || !(overlay.get(param.thisObject) instanceof View layer)
                            || !(layer.getParent() instanceof ViewGroup parent) || !children.isInstance(parent)) {
                        return;
                    }
                    // Translation and alpha can change without re-recording the background display lists.
                    layer.invalidate();
                    for (int i = 0; i < parent.getChildCount(); i++) {
                        View row = parent.getChildAt(i);
                        if (rowClass.isInstance(row) && rowBackground.get(row) instanceof View bg) {
                            bg.invalidate();
                        }
                    }
                }
            });
            groupClipBottom = bottom;
            groupOverlayClass = group;
            childrenClass = children;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log("NotificationGlass: solid group clipping unavailable: " + unavailable);
        }
    }

    private int solidGroupTop(View bg, int top) throws ReflectiveOperationException {
        if (childrenClass == null || !(bg.getParent() instanceof View row) || !rowClass.isInstance(row)
                || !(row.getParent() instanceof ViewGroup parent) || !childrenClass.isInstance(parent)) {
            return top;
        }
        View layer = null;
        for (int i = parent.getChildCount() - 1; i >= 0; i--) {
            View child = parent.getChildAt(i);
            if (groupOverlayClass.isInstance(child) && child.getVisibility() == View.VISIBLE) {
                layer = child;
                break;
            }
        }
        if (layer == null) {
            return top;
        }
        // The overlay shrinks to the first row before fading. Hand the fill to that row
        // during the fade, and only paint the exposed part of each subsequent row.
        float y = row.getY() + bg.getY();
        if (layer.getAlpha() >= 1f) {
            int height = layer.getMeasuredHeight() - (int) groupClipBottom.invoke(layer);
            top = Math.max(top, Math.round(layer.getY() + height - y));
        }
        for (int i = 0; i < parent.getChildCount(); i++) {
            View previous = parent.getChildAt(i);
            if (previous == row) {
                break;
            }
            if (rowClass.isInstance(previous) && previous.getVisibility() == View.VISIBLE
                    && previous.getAlpha() > 0f && rowBackground.get(previous) instanceof View other
                    && other.getVisibility() == View.VISIBLE && other.getAlpha() > 0f) {
                int bottom = Math.max(0, Math.max(clipBottom.getInt(other), bottomOverlap.getInt(other)));
                float edge = previous.getY() + other.getY() + (int) actualHeight.invoke(other) - bottom;
                top = Math.max(top, Math.round(edge - y));
            }
        }
        return top;
    }

    private boolean drawGroupBackground(View view, Canvas canvas, Path mask, float top, float bottom,
            boolean locked, Style current) {
        mask.computeBounds(shadeGlassArea, true);
        shadeGlassArea.roundOut(shadeGlassBounds);
        if (shadeGlassBounds.isEmpty() || !Float.isFinite(top) || !Float.isFinite(bottom)) {
            return false;
        }
        if (!locked && current == Style.COLOR && childrenClass != null
                && childrenClass.isInstance(view.getParent()) && view.getAlpha() < 1f) {
            return true;
        }
        int save = canvas.save();
        try {
            canvas.clipPath(mask);
            if (locked) {
                LockScreenGlass.Surface surface = lockGlass.surface(view, Math.max(top, bottom), 255,
                        lockGlass.lockStyle());
                surface.setBounds(shadeGlassBounds);
                surface.draw(canvas, mask);
            } else {
                shadeGlassPath.set(mask);
                glassCorners[0] = glassCorners[1] = top;
                glassCorners[2] = glassCorners[3] = bottom;
                drawProgrammaticSurface(view, canvas, current, false, false, 255, 0, 0, false);
            }
            return true;
        } finally {
            canvas.restoreToCount(save);
        }
    }

    void installLockBackground(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> custom = GlassModule.load(loader, "com.oplus.systemui.statusbar.notification.customcard.OplusCustomRow");
        Field customNormal = GlassModule.field(custom, "mBackgroundNormal");
        Class<?> ext = GlassModule.load(loader, "com.oplus.systemui.statusbar.notification.row.NotificationBackgroundViewExtImp");
        try {
            getTempDrawable = GlassModule.exact(ext, "getTempDrawable");
        } catch (NoSuchMethodException | SecurityException ignored) {
            // Some SystemUI variants have no temporary background drawable.
        }
        Class<?> baseExt = getBackgroundExtension.getReturnType();
        Method owner = GlassModule.exact(baseExt, "getBgView");
        Method listener = GlassModule.exact(baseExt, "getOnDrawListener");
        Method notifyDraw = GlassModule.exact(listener.getReturnType(), "invoke");
        Method nativeDraw = GlassModule.exact(ext, "draw", Canvas.class, Drawable.class);
        Method drawPress = GlassModule.exact(ext, "drawClickEffectIfNeed",
                int.class, int.class, int.class, int.class, Canvas.class);
        GlassModule.deoptimizeIfAvailable(onDraw);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(baseExt, "draw", Canvas.class, Drawable.class));
        GlassModule.addHook(hooks, baseDraw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = (View) param.thisObject;
                if (param.args[1] == background.get(view) && usesLockGlass(view)) {
                    drawLockBackground(view, (Canvas) param.args[0], null);
                    param.setResult(null);
                }
            }
        });
        GlassModule.addHook(hooks, nativeDraw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(owner.invoke(param.thisObject) instanceof View view) || !usesLockGlass(view)) {
                    return;
                }
                Object onDrawListener = listener.invoke(param.thisObject);
                if (onDrawListener != null) {
                    notifyDraw.invoke(onDrawListener);
                }
                Canvas canvas = (Canvas) param.args[0];
                drawLockBackground(view, canvas, tempDrawable(param.thisObject));
                drawPress.invoke(param.thisObject, view.getLeft(), 0, view.getRight(), actualHeight.invoke(view), canvas);
                param.setResult(null);
            }
        });
        customRowBackground = customNormal;
        nativeLockDrawing = true;
    }

    void installLockOverlay(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> overlay = GlassModule.load(loader, "com.oplus.systemui.notification.row.overlay.NotificationOverlayBackgroundView");
        Class<?> proxy = GlassModule.load(loader, "com.oplusos.systemui.common.blurability.ViewBlurProxy");
        Method owner = GlassModule.exact(proxy, "getView");
        Method supplier = GlassModule.exact(overlay, "getAuthorViewBlurProxyGetter");
        Method getProxy = GlassModule.exact(supplier.getReturnType(), "invoke");
        Method draw = GlassModule.exact(overlay, "onDraw", Canvas.class);
        GlassModule.deoptimizeIfAvailable(draw);
        GlassModule.addHook(hooks, draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View overlayView = (View) param.thisObject;
                lockGlass.track(overlayView);
                if (!lockGlass.isLockedIncludingDoze()) {
                    if (style.get() != Style.OFF) {
                        param.setResult(null);
                    }
                    return;
                }
                Object provider = supplier.invoke(overlayView);
                Object author = provider == null ? null : getProxy.invoke(provider);
                Object ownerView = author == null ? null : owner.invoke(author);
                if (ownerView instanceof View view
                        && (lockGlass.usesMediaGlass(view) || onDraw.getDeclaringClass().isInstance(view)
                            && usesLockGlass(view))) {
                    param.setResult(null);
                }
            }
        });
    }

    private void drawLockBackground(View view, Canvas canvas, Drawable temporary) throws ReflectiveOperationException {
        int alpha = backgroundAlpha(view, temporary);
        LockScreenGlass.Surface glass = lockGlass.surface(view, radius(view), alpha, lockGlass.lockStyle());
        drawClipped(view, canvas, glass, true);
        if (art.enabled() && view.getParent() instanceof View row && rowClass.isInstance(row)
                && (bannerLayout(view) != null || Boolean.TRUE.equals(isHeadsUp.invoke(row)))) {
            DecorationArt.Stamp stamp = bannerStamp(view, row);
            stamp.setAlpha(alpha);
            drawClipped(view, canvas, stamp, true);
        }
    }

    private float radius(View view) throws IllegalAccessException {
        float[] nativeRadii = (float[]) radii.get(view);
        return nativeRadii != null && nativeRadii.length > 0 && nativeRadii[0] > 0
                ? nativeRadii[0] : 18 * view.getResources().getDisplayMetrics().density;
    }

    private int bannerContrast(View row) throws ReflectiveOperationException {
        boolean darkText = row != null && bannerText != null ? bannerText.isDark(row)
                : !ThemeBackgrounds.systemNight(row == null ? Resources.getSystem() : row.getResources());
        return bannerContrast(darkText);
    }

    private int bannerContrast(boolean darkText) {
        return ThemeColors.apply(darkText ? LIGHT_BANNER : DARK_BANNER, accent.getAsInt());
    }

    boolean drawFullScreenSurface(View view, Canvas canvas, Style current, boolean darkText,
            boolean drawSurface) {
        if (current != Style.LIQUID_GLASS || view.getWidth() <= 0 || view.getHeight() <= 0) {
            releaseBannerRim(view);
        }
        if (current == Style.OFF || view.getWidth() <= 0 || view.getHeight() <= 0) {
            releaseBannerLiveBackdrop(view);
            return false;
        }
        float radius = Math.min(20f * view.getResources().getDisplayMetrics().density,
                view.getHeight() * 0.5f);
        int left = view.getScrollX();
        int top = view.getScrollY();
        shadeGlassBounds.set(left, top, left + view.getWidth(), top + view.getHeight());
        if (drawSurface) {
            shadeGlassArea.set(shadeGlassBounds);
            shadeGlassPath.rewind();
            shadeGlassPath.addRoundRect(shadeGlassArea, radius, radius, Path.Direction.CW);
            LiquidGlass.setUniformRadius(glassCorners, radius);
            drawProgrammaticSurface(view, canvas, current, true, darkText, 255, 0, 0, false);
        } else {
            liveBlur.removeBlur(view);
        }
        int artwork = bannerArt.getAsInt();
        if (artwork >= 0) {
            DecorationArt.Stamp stamp = bannerStamps.computeIfAbsent(view, ignored -> new DecorationArt.Stamp());
            stamp.setAlpha(255);
            stamp.setBounds(shadeGlassBounds);
            stamp.configure(art.bannerArtwork(artwork, ThemeBackgrounds.systemNight(view.getResources()), !darkText),
                    view.getResources().getDisplayMetrics().density, 60, 20, 12, false);
            stamp.draw(canvas);
        }
        return drawSurface;
    }

    private DecorationArt.Stamp bannerStamp(View view, View row) throws ReflectiveOperationException {
        DecorationArt.Stamp stamp = bannerStamps.computeIfAbsent(view, ignored -> new DecorationArt.Stamp());
        stamp.setAlpha(255);
        boolean darkBackdrop = row != null && (bannerDarkArt != null ? bannerDarkArt.isDark(row)
                : bannerText != null && !bannerText.isDark(row));
        DecorationArt.Artwork artwork = art.bannerArtwork(bannerArt.getAsInt(),
                ThemeBackgrounds.systemNight(view.getResources()), darkBackdrop);
        stamp.configure(artwork, view.getResources().getDisplayMetrics().density, 60, 20, 12, false);
        return stamp;
    }

    private boolean hasNativeBlur(View view) throws IllegalAccessException {
        return background.get(view) instanceof Drawable drawable
                && drawable.getClass().getName().endsWith(".MaskBlurDrawable");
    }

    private Drawable shadeTempDrawable(View view) {
        if (getTempDrawable == null) {
            return null;
        }
        try {
            return tempDrawable(getBackgroundExtension.invoke(view));
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private Drawable tempDrawable(Object extension) throws ReflectiveOperationException {
        return getTempDrawable != null && getTempDrawable.getDeclaringClass().isInstance(extension)
                && getTempDrawable.invoke(extension) instanceof Drawable drawable ? drawable : null;
    }

    private int backgroundAlpha(View view, Drawable temporary) throws IllegalAccessException {
        if (background.get(view) instanceof Drawable original) {
            return temporary == null ? original.getAlpha()
                    : Math.min(255, original.getAlpha() + temporary.getAlpha());
        }
        return temporary == null ? 255 : temporary.getAlpha();
    }

    private void drawShadeGlass(View view, Canvas canvas, Style current, boolean banner)
            throws ReflectiveOperationException {
        int width = view.getWidth();
        int height = (Integer) actualHeight.invoke(view);
        int top = Math.max(0, Math.max(clipTop.getInt(view), topOverlap.getInt(view)));
        int bottom = Math.max(0, Math.max(clipBottom.getInt(view), bottomOverlap.getInt(view)));
        if (!banner && current == Style.COLOR) {
            top = solidGroupTop(view, top);
        }
        int alpha = backgroundAlpha(view, banner ? null : shadeTempDrawable(view));
        if (width <= 0 || top >= height - bottom || alpha <= 0) {
            releaseBannerLiveBackdrop(view);
            return;
        }
        shadeGlassBounds.set(0, 0, width, height);
        shadeGlassArea.set(shadeGlassBounds);
        shadeGlassPath.rewind();
        if (radii.get(view) instanceof float[] nativeRadii && validCornerRadii(nativeRadii)) {
            shadeGlassPath.addRoundRect(shadeGlassArea, nativeRadii, Path.Direction.CW);
            if (current == Style.LIQUID_GLASS || current == Style.FLAT_GLASS) {
                glassCorners[0] = nativeRadii[0];
                glassCorners[1] = nativeRadii[2];
                glassCorners[2] = nativeRadii[4];
                glassCorners[3] = nativeRadii[6];
            }
        } else {
            float corner = radius(view);
            shadeGlassPath.addRoundRect(shadeGlassArea, corner, corner, Path.Direction.CW);
            LiquidGlass.setUniformRadius(glassCorners, corner);
        }
        View row = banner ? (View) findCardRow(view) : null;
        boolean darkText = banner && (row != null && bannerText != null
                ? bannerText.isDark(row) : !ThemeBackgrounds.systemNight(view.getResources()));
        // A stock fallback without a blur mask needs full backdrop coverage.
        boolean opaqueFallback = !banner && current == Style.GLASS && !hasNativeBlur(view);
        drawProgrammaticSurface(view, canvas, current, banner, darkText, alpha, top, bottom, opaqueFallback);
    }

    int notificationColor(View view) {
        return ThemeColors.apply(backgrounds.currentNight(view.getResources()) ? 0xff1e2a3d : 0xff2b4368,
                accent.getAsInt());
    }

    int solidCardColor(View view) {
        if (darkSolid.getAsBoolean()) {
            return notificationColor(view);
        }
        LockWallpaper follow = lockWallpaper.get();
        if (follow != null) {
            return follow.surfaceColor();
        }
        int color = accent.getAsInt();
        return color >= 0 ? color : RenderOptions.DEFAULT_COLOR;
    }

    static boolean solidFillPrefersDarkText(int bodyArgb, boolean darkBackdrop) {
        float a = ((bodyArgb >>> 24) & 0xff) / 255f;
        int bgR = darkBackdrop ? 0x24 : 0xf2;
        int bgG = darkBackdrop ? 0x28 : 0xf4;
        int bgB = darkBackdrop ? 0x30 : 0xf8;
        int r = Math.round(((bodyArgb >>> 16) & 0xff) * a + bgR * (1f - a));
        int g = Math.round(((bodyArgb >>> 8) & 0xff) * a + bgG * (1f - a));
        int b = Math.round((bodyArgb & 0xff) * a + bgB * (1f - a));
        float lum = 0.2126f * linearizeChannel(r)
                + 0.7152f * linearizeChannel(g)
                + 0.0722f * linearizeChannel(b);
        return lum >= SOLID_DARK_TEXT_LUMA_THRESHOLD;
    }

    private static float linearizeChannel(int value) {
        float c = Math.max(0f, Math.min(255f, value)) / 255f;
        return c <= 0.03928f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4);
    }

    boolean solidBannerPrefersDarkText(View view, boolean darkBackdrop) {
        MaterialParams mp = MaterialParams.current();
        int body = darkSolid.getAsBoolean()
                ? mp.applySolidArgb(notificationColor(view), 0xea)
                : mp.applySolidArgb(solidCardColor(view), 255);
        return solidFillPrefersDarkText(body, darkBackdrop);
    }

    private void drawProgrammaticSurface(View view, Canvas canvas, Style current, boolean banner,
            boolean darkText, int alpha, int top, int bottom, boolean opaqueFallback) {
        LockWallpaper follow = lockWallpaper.get();
        boolean night = ThemeBackgrounds.systemNight(view.getResources());
        boolean hasBackdrop = !banner && follow != null && follow.enabled()
                && follow.params().transparency() < 100;
        if (current == Style.GLASS && !banner && !hasBackdrop
                && !(opaqueFallback && follow != null && follow.enabled())) {
            return;
        }
        int save = canvas.save();
        try {
            canvas.clipRect(shadeGlassBounds.left, shadeGlassBounds.top + top,
                    shadeGlassBounds.right, shadeGlassBounds.bottom - bottom);
            if (current == Style.LIQUID_GLASS) {
                boolean hardware = false;
                boolean refracted = false;
                if (banner) {
                    bannerBlurBounds.set(shadeGlassBounds.left, shadeGlassBounds.top + top,
                            shadeGlassBounds.right, shadeGlassBounds.bottom - bottom);
                    hardware = liveBlur.drawHardwareBlur(view, canvas, bannerBlurBounds,
                            glassCorners, BANNER_HW_BLUR_DP, night, alpha);
                    boolean fallbackBlur = false;
                    if (!hardware && bannerBackdrop != null && canvas.isHardwareAccelerated()) {
                        Object layout = bannerLayout(view);
                        if (layout != null) {
                            try {
                                Drawable fallback = bannerBackdrop.forView(layout, view);
                                if (fallback != null) {
                                    drawClipped(view, canvas, fallback, true);
                                    fallbackBlur = true;
                                }
                            } catch (ReflectiveOperationException ignored) {
                                // The specular layer still supplies the fallback tint.
                            }
                        }
                    }
                    if (hardware || fallbackBlur) {
                        refracted = bannerRim.drawRim(canvas, view, shadeGlassBounds,
                                glassCorners, shadeGlassPath, alpha, liveScreen);
                    } else if (MaterialParams.current().glassRefraction() > 0) {
                        refracted = drawFullBannerLens(view, canvas, alpha);
                    } else {
                        releaseBannerRim(view);
                    }
                    int bodyTint = (hardware || fallbackBlur || refracted)
                            ? (darkText ? 0x1cf4f7fc : 0x18111826)
                            : (darkText ? 0x42f4f7fc : 0x38111826);
                    LiquidGlass.drawSpecularOverlay(canvas, view, shadeGlassBounds, glassCorners, shadeGlassPath,
                            !darkText, !(hardware || fallbackBlur || refracted), alpha, bodyTint);
                } else {
                    releaseBannerRim(view);
                    if (!hasBackdrop) {
                        hardware = liveBlur.drawHardwareBlur(view, canvas, shadeGlassBounds,
                                glassCorners, 16, night, alpha);
                    } else {
                        liveBlur.removeBlur(view);
                    }
                    if (!hardware && follow != null && follow.enabled()) {
                        follow.observeView(view);
                        refracted = LiquidGlass.drawRefractedBackdrop(canvas, view, shadeGlassBounds,
                                glassCorners, shadeGlassPath, 9f, 20f, 22f, .34f,
                                follow.shadeGlassOpacity(alpha),
                                (recording, padded) -> follow.drawPageLensBackdrop(recording, padded, view, night, 255, true));
                    }
                    LiquidGlass.drawSpecularOverlay(canvas, view, shadeGlassBounds, glassCorners, shadeGlassPath,
                            true, !refracted, alpha, 0x46101826);
                }
            } else if (current == Style.FLAT_GLASS) {
                releaseBannerRim(view);
                if (banner) {
                    bannerBlurBounds.set(shadeGlassBounds.left, shadeGlassBounds.top + top,
                            shadeGlassBounds.right, shadeGlassBounds.bottom - bottom);
                    boolean hardware = false;
                    if (MaterialParams.current().glassBlur() > 0) {
                        hardware = liveBlur.drawHardwareBlur(view, canvas, bannerBlurBounds,
                                glassCorners, BANNER_FLAT_BLUR_DP, night, alpha);
                        if (!hardware && bannerBackdrop != null && canvas.isHardwareAccelerated()) {
                            Object layout = bannerLayout(view);
                            if (layout != null) {
                                try {
                                    Drawable fallback = bannerBackdrop.forView(layout, view);
                                    if (fallback != null) {
                                        drawClipped(view, canvas, fallback, true);
                                        hardware = true;
                                    }
                                } catch (ReflectiveOperationException ignored) {
                                    // Adaptive frosted veil below keeps banner readable.
                                }
                            }
                        }
                    } else {
                        liveBlur.removeBlur(view);
                    }
                    int veil = darkText
                            ? (hardware ? 0x58f4f7fc : 0xbcf4f7fc)
                            : (hardware ? 0x3e121826 : 0xa8121826);
                    shadePaint.setShader(null);
                    shadePaint.setStyle(Paint.Style.FILL);
                    shadePaint.setColor(veil);
                    shadePaint.setAlpha(Color.alpha(veil) * alpha / 255);
                    canvas.drawPath(shadeGlassPath, shadePaint);
                } else if (!hasBackdrop && MaterialParams.current().glassBlur() > 0) {
                    liveBlur.drawHardwareBlur(view, canvas, shadeGlassBounds,
                            glassCorners, 16, night, alpha);
                } else {
                    liveBlur.removeBlur(view);
                    if (hasBackdrop) {
                        follow.observeView(view);
                        LiquidGlass.drawFlatGlassBackdrop(canvas, view, shadeGlassBounds, glassCorners, shadeGlassPath,
                                follow.shadeGlassOpacity(alpha),
                                (recording, padded) -> follow.drawPageLensBackdrop(recording, padded,
                                        view, night, 255, true));
                    }
                }
                LiquidGlass.drawFlatGlassOverlay(canvas, view, shadeGlassBounds, glassCorners, shadeGlassPath, alpha, false);
            } else {
                if (hasBackdrop && current != Style.COLOR) {
                    int bgSave = canvas.save();
                    try {
                        canvas.clipPath(shadeGlassPath);
                        LiquidGlass.trackPosition(view);
                        follow.observeView(view);
                        follow.drawShadeGlassBackdrop(canvas, shadeGlassBounds, view,
                                night, alpha, opaqueFallback);
                    } finally {
                        canvas.restoreToCount(bgSave);
                    }
                }
                float density = view.getResources().getDisplayMetrics().density;
                MaterialParams mp = MaterialParams.current();
                boolean useDarkSolid = darkSolid.getAsBoolean();
                boolean glassBannerBlur = false;
                int body;
                int rim;
                if (current == Style.COLOR) {
                    body = useDarkSolid ? mp.applySolidArgb(notificationColor(view), 0xea)
                            : mp.applySolidArgb(solidCardColor(view), 255);
                    rim = useDarkSolid
                            ? (mp.scaleBorderAlpha(banner ? 0x36 : 0x30) << 24) | 0x00ffffff
                            : (mp.scaleBorderAlpha(banner ? 0x2e : 0x28) << 24) | 0x00ffffff;
                    if (banner) {
                        if (Color.alpha(body) < 255) {
                            bannerBlurBounds.set(shadeGlassBounds.left, shadeGlassBounds.top + top,
                                    shadeGlassBounds.right, shadeGlassBounds.bottom - bottom);
                            boolean hardware = liveBlur.drawFixedHardwareBlur(view, canvas, bannerBlurBounds,
                                    glassCorners, BANNER_SOLID_BLUR_DP, alpha);
                            if (!hardware && bannerBackdrop != null && canvas.isHardwareAccelerated()) {
                                Object layout = bannerLayout(view);
                                if (layout != null) {
                                    try {
                                        Drawable fallback = bannerBackdrop.forView(layout, view);
                                        if (fallback != null) {
                                            drawClipped(view, canvas, fallback, true);
                                        }
                                    } catch (ReflectiveOperationException ignored) {
                                        // Solid tint still covers the banner.
                                    }
                                }
                            }
                        } else {
                            liveBlur.removeBlur(view);
                        }
                    }
                } else if (banner) {
                    bannerBlurBounds.set(shadeGlassBounds.left, shadeGlassBounds.top + top,
                            shadeGlassBounds.right, shadeGlassBounds.bottom - bottom);
                    glassBannerBlur = liveBlur.drawFixedHardwareBlur(view, canvas, bannerBlurBounds,
                            glassCorners, BANNER_FLAT_BLUR_DP, alpha);
                    body = darkText
                            ? (glassBannerBlur ? 0x6ef4f7fc : 0xeef4f7fc)
                            : (glassBannerBlur ? 0x5c141b28 : 0xe6141b28);
                    rim = darkText ? 0x48ffffff : 0x38ffffff;
                } else {
                    body = night ? 0x22000000 : 0x1affffff;
                    rim = 0x38ffffff;
                }
                shadePaint.setStyle(Paint.Style.FILL);
                Shader gradient = null;
                Bitmap ongoingGrad = null;
                Bitmap ongoingSnow = null;
                int ongoingAlpha = 0;
                if (current == Style.COLOR && !banner && ongoingGradient.getAsBoolean()) {
                    Object row = findCardRow(view);
                    try {
                        if (row != null && isOngoing(row)) {
                            ongoingAlpha = Math.max(0, Math.min(255, Math.max(Color.alpha(body), 208) * alpha / 255));
                            boolean ongoingNight = backgrounds.dark(view.getResources());
                            gradient = backgrounds.tileGradient(shadeGlassBounds.left, shadeGlassBounds.top,
                                    shadeGlassBounds.right, shadeGlassBounds.bottom,
                                    ongoingNight, ongoingAlpha);
                            ongoingGrad = backgrounds.ongoingGradientBitmap(ongoingNight);
                            ongoingSnow = backgrounds.ongoingSnowflakeBitmap(ongoingNight);
                        }
                    } catch (ReflectiveOperationException ignored) {
                    }
                }
                if (ongoingGrad != null && ongoingAlpha > 0
                        && ongoingGrad.getWidth() > 0 && ongoingGrad.getHeight() > 0
                        && shadeGlassBounds.width() > 0 && shadeGlassBounds.height() > 0) {
                    int gradSave = canvas.save();
                    try {
                        canvas.clipPath(shadeGlassPath);
                        ongoingSrc.set(0, 0, ongoingGrad.getWidth(), ongoingGrad.getHeight());
                        ongoingBitmapPaint.setAlpha(ongoingAlpha);
                        canvas.drawBitmap(ongoingGrad, ongoingSrc, shadeGlassBounds, ongoingBitmapPaint);
                    } finally {
                        canvas.restoreToCount(gradSave);
                    }
                } else if (gradient != null) {
                    shadePaint.setShader(gradient);
                    shadePaint.setAlpha(255);
                    canvas.drawPath(shadeGlassPath, shadePaint);
                    shadePaint.setShader(null);
                } else {
                    shadePaint.setShader(null);
                    shadePaint.setColor(body);
                    shadePaint.setAlpha(shadePaint.getAlpha() * alpha / 255);
                    canvas.drawPath(shadeGlassPath, shadePaint);
                }
                int ongoingOrnamentAlpha = mp.scaleGradientOrnamentAlpha(ongoingAlpha);
                if (ongoingSnow != null && ongoingOrnamentAlpha > 0) {
                    int bw = ongoingSnow.getWidth();
                    int bh = ongoingSnow.getHeight();
                    int cardW = shadeGlassBounds.width();
                    int cardH = shadeGlassBounds.height();
                    if (bw > 1 && bh > 0 && cardW > 0 && cardH > 0) {
                        int halfBw = bw / 2;
                        float targetH = Math.min(cardH, 76f * density);
                        float uniformScale = Math.min(targetH / bh, (cardW * 0.48f) / halfBw);
                        int dstW = Math.round(halfBw * uniformScale);
                        int dstH = Math.round(bh * uniformScale);
                        if (dstW > 0 && dstH > 0) {
                            int snowSave = canvas.save();
                            try {
                                canvas.clipPath(shadeGlassPath);
                                ongoingBitmapPaint.setAlpha(ongoingOrnamentAlpha);
                                // Left half anchored bottom-left at strict 1:1 aspect ratio.
                                ongoingSrc.set(0, 0, halfBw, bh);
                                ongoingDst.set(shadeGlassBounds.left, shadeGlassBounds.bottom - dstH,
                                        shadeGlassBounds.left + dstW, shadeGlassBounds.bottom);
                                canvas.drawBitmap(ongoingSnow, ongoingSrc, ongoingDst, ongoingBitmapPaint);
                                // Right half anchored top-right at strict 1:1 aspect ratio.
                                ongoingSrc.set(halfBw, 0, bw, bh);
                                ongoingDst.set(shadeGlassBounds.right - dstW, shadeGlassBounds.top,
                                        shadeGlassBounds.right, shadeGlassBounds.top + dstH);
                                canvas.drawBitmap(ongoingSnow, ongoingSrc, ongoingDst, ongoingBitmapPaint);
                            } finally {
                                canvas.restoreToCount(snowSave);
                            }
                        }
                    }
                }
                boolean ongoingGradientActive = (ongoingGrad != null && ongoingAlpha > 0) || gradient != null;
                int effectiveRim = ongoingGradientActive
                        ? (mp.scaleGradientGlowAlpha(0x38) << 24) | 0x00ffffff
                        : rim;
                if (effectiveRim != 0 && Color.alpha(effectiveRim) > 0) {
                    float stroke = (current == Style.COLOR ? 1f : .8f) * density;
                    float half = stroke * 0.5f;
                    shadePaint.setStyle(Paint.Style.STROKE);
                    shadePaint.setStrokeWidth(stroke);
                    shadePaint.setColor(effectiveRim);
                    shadePaint.setAlpha(shadePaint.getAlpha() * alpha / 255);
                    if (glassCorners[0] == glassCorners[1]
                            && glassCorners[0] == glassCorners[2]
                            && glassCorners[0] == glassCorners[3]) {
                        shadeGlassArea.inset(half, half);
                        float sr = Math.max(0f, glassCorners[0] - half);
                        canvas.drawRoundRect(shadeGlassArea, sr, sr, shadePaint);
                        shadeGlassArea.set(shadeGlassBounds);
                    } else {
                        int rimSave = canvas.save();
                        try {
                            canvas.clipPath(shadeGlassPath);
                            shadePaint.setStrokeWidth(stroke * 2f);
                            canvas.drawPath(shadeGlassPath, shadePaint);
                        } finally {
                            canvas.restoreToCount(rimSave);
                        }
                    }
                }
            }
        } finally {
            shadePaint.setShader(null);
            shadePaint.setStyle(Paint.Style.FILL);
            canvas.restoreToCount(save);
        }
    }

    private static boolean validCornerRadii(float[] values) {
        if (values.length != 8) {
            return false;
        }
        for (float value : values) {
            if (!Float.isFinite(value) || value < 0f) {
                return false;
            }
        }
        return true;
    }

    private void drawClipped(View view, Canvas canvas, Drawable card, boolean applyNativeBounds)
            throws ReflectiveOperationException {
        int top = Math.max(clipTop.getInt(view), topOverlap.getInt(view));
        int bottom = Math.max(clipBottom.getInt(view), bottomOverlap.getInt(view));
        int height = (Integer) actualHeight.invoke(view);
        boolean animate = expanding.getBoolean(view);
        if (!animate && top + bottom >= height) {
            return;
        }
        int save = canvas.save();
        try {
            if (animate || canvas.clipRect(0, top, view.getWidth(), height - bottom)) {
                if (applyNativeBounds) {
                    baseDraw.invoke(view, canvas, card);
                } else {
                    card.draw(canvas);
                }
            }
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private boolean drawFullBannerLens(View view, Canvas canvas, int alpha) {
        return LiquidGlass.drawRefractedBackdrop(canvas, view, shadeGlassBounds,
                glassCorners, shadeGlassPath, BANNER_FALLBACK_BLUR_DP,
                BANNER_FALLBACK_REFRACTION_HEIGHT_DP, BANNER_FALLBACK_REFRACTION_AMOUNT_DP,
                BANNER_FALLBACK_DISPERSION, alpha,
                (recording, padded) -> liveScreen.drawLensBackdrop(recording, padded, view, 0, 0));
    }

    void prepareBannerLiveBackdrop(View view) {
        if (view == null || bannerStyle.get() != Style.LIQUID_GLASS
                || lockGlass.isLockedIncludingDoze() || MaterialParams.current().glassRefraction() <= 0) {
            return;
        }
        View target = view;
        if (rowClass.isInstance(view)) {
            try {
                if (rowBackground.get(view) instanceof View bg && bg.isAttachedToWindow()) {
                    target = bg;
                }
            } catch (IllegalAccessException ignored) {
            }
        }
        liveScreen.prepareAsync(target);
    }

    private void releaseBannerRim(View view) {
        if (view != null) {
            liveScreen.releaseTarget(view);
            bannerRim.release(view);
        }
    }

    void releaseBannerLiveBackdrop(View view) {
        if (view != null) {
            liveBlur.removeBlur(view);
            liveScreen.releaseTarget(view);
            bannerRim.release(view);
        }
    }

    void refresh() {
        liveBlur.clear();
        liveScreen.clear();
        bannerRim.clear();
        for (View view : cards.keySet()) {
            view.invalidate();
        }
    }

    void deoptimizeCallers(Method deopt) throws ReflectiveOperationException {
        deopt.invoke(null, onDraw);
    }

    boolean usesLockGlassForRow(View row) throws IllegalAccessException {
        return rowClass.isInstance(row) && rowBackground.get(row) instanceof View view && usesLockGlass(view);
    }

    private boolean usesLockGlass(View view) throws IllegalAccessException {
        if (!lockGlass.isLockedIncludingDoze() || !lockGlass.hasLockStyle()
                || !(view.getParent() instanceof View row)) {
            return false;
        }
        boolean normal = rowClass.isInstance(row) && rowBackground.get(row) == view;
        boolean custom = isCustomRowBackground(view);
        return (normal || custom) && (onKeyguard.getBoolean(view) || bannerLayout(view) != null
                || lockGlass.isLockScreenIncludingDoze() && isInNotificationStack(row));
    }

    private boolean isShadeCardBackground(View view) {
        ViewParent parent = view.getParent();
        return parent != null && !parent.getClass().getName().endsWith("NotificationShelf")
                && !view.getClass().getName().endsWith("NotificationShelfBackgroundView")
                && isInShadeStack(view);
    }

    private boolean isCustomRowBackground(View view) throws IllegalAccessException {
        return customRowBackground != null && view.getParent() instanceof View row
                && customRowBackground.getDeclaringClass().isInstance(row) && customRowBackground.get(row) == view;
    }

    private boolean isInShadeStack(View view) {
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (stackClass.isInstance(parent)) {
                return true;
            }
            if (bannerLayoutClass.isInstance(parent)) {
                return false;
            }
        }
        return false;
    }

    private boolean isInNotificationStack(View row) {
        for (ViewParent parent = row.getParent(); parent != null; parent = parent.getParent()) {
            if (stackClass.isInstance(parent) || IMMERSIVE_STACK.equals(parent.getClass().getName())) {
                return true;
            }
        }
        return false;
    }

    private Object findCardRow(View view) {
        Object row = null;
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (row == null && rowClass.isInstance(parent)) {
                row = parent;
            } else if (row != null && (stackClass.isInstance(parent)
                    || bannerLayoutClass.isInstance(parent))) {
                return row;
            }
        }
        return null;
    }

    Object bannerLayout(View view) {
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (bannerLayoutClass.isInstance(parent)) {
                return parent;
            }
            if (stackClass.isInstance(parent)) {
                return null;
            }
        }
        return null;
    }

    private boolean isOngoing(Object row) throws ReflectiveOperationException {
        Object entry = rowEntry.invoke(row);
        return entry != null && entryNotification.invoke(entry) instanceof StatusBarNotification sbn
                && sbn.isOngoing();
    }

    boolean canStyleRow(Object row) throws ReflectiveOperationException {
        return tile != null && rowClass.isInstance(row) && rowBackground.get(row) instanceof View view
                && findCardRow(view) != null;
    }

    Drawable createClearAllBackground() {
        return tile != null ? new BubbleDrawable(tile, Color.TRANSPARENT, null) : null;
    }

    private static int panelFill(Context context) {
        int resource = context.getResources().getIdentifier(
                "notification_scrim_bg_mask_color", "color", ControlActivity.SYSTEM_UI);
        try {
            int tint = resource != 0 ? context.getColor(resource) : Color.TRANSPARENT;
            // The stock scrim sentinel and the theme tint are not the composited panel color.
            return tint == THEME_BLUE_SCRIM || tint == Color.BLACK || Color.alpha(tint) == 0
                    ? THEME_BLUE_PANEL : tint | 0xff000000;
        } catch (Resources.NotFoundException error) {
            return THEME_BLUE_PANEL;
        }
    }

    private static final class BubbleDrawable extends Drawable {
        private final Bitmap tile;
        private final Shader gradient;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Rect source = new Rect();
        private final Rect destination = new Rect();
        private final Path clip = new Path();
        private final int[] sourceX;
        private final int[] sourceY;
        private final int[] destX = new int[4];
        private final int[] destY = new int[4];
        private float radius = Float.MAX_VALUE;
        private Drawable backdrop;
        private DecorationArt.Stamp stamp;
        private boolean clearBanner;
        private int contrastColor;

        BubbleDrawable(Bitmap tile, int fillColor, Shader gradient) {
            this.tile = tile;
            this.gradient = gradient;
            fill.setColor(fillColor);
            sourceX = slices(tile.getWidth());
            sourceY = slices(tile.getHeight());
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int cap = Math.min(Math.round(radius), Math.min(bounds.width(), bounds.height()) / 2);
            if (backdrop != null) {
                backdrop.setBounds(bounds);
                backdrop.draw(canvas);
            }
            if (contrastColor != Color.TRANSPARENT) {
                int original = fill.getColor();
                fill.setColor(contrastColor);
                canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, cap, cap, fill);
                fill.setColor(original);
            } else if (!clearBanner && fill.getAlpha() != 0) {
                if (gradient != null) {
                    int layer = canvas.save();
                    clip.rewind();
                    clip.addRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                            cap, cap, Path.Direction.CW);
                    canvas.clipPath(clip);
                    canvas.translate(bounds.left, bounds.top);
                    canvas.scale(bounds.width(), bounds.height());
                    fill.setShader(gradient);
                    canvas.drawRect(0, 0, 1, 1, fill);
                    fill.setShader(null);
                    canvas.restoreToCount(layer);
                } else {
                    canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, cap, cap, fill);
                }
            }
            setSliceBounds(destX, bounds.left, bounds.right, cap);
            setSliceBounds(destY, bounds.top, bounds.bottom, cap);
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    if (clearBanner && row == 1 && col == 1) {
                        continue;
                    }
                    source.set(sourceX[col], sourceY[row], sourceX[col + 1], sourceY[row + 1]);
                    destination.set(destX[col], destY[row], destX[col + 1], destY[row + 1]);
                    if (!destination.isEmpty()) {
                        canvas.drawBitmap(tile, source, destination, paint);
                    }
                }
            }
            if (stamp != null) {
                stamp.setBounds(bounds);
                stamp.draw(canvas);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        private static int[] slices(int length) {
            int edge = length / 2 - 1;
            return new int[] {0, edge, length - edge, length};
        }

        private static void setSliceBounds(int[] cuts, int start, int end, int cap) {
            cuts[0] = start;
            cuts[1] = start + cap;
            cuts[2] = end - cap;
            cuts[3] = end;
        }
    }

}
