package io.github.notificationglass;

import android.app.KeyguardManager;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewParent;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class LockScreenGlass {
    private static final String LOCK = "com.oplus.systemui.notification.lockscreen.";
    private static final String MEDIA = "com.oplus.systemui.media.controls.ui.OplusMediaCarouselView";
    private static final String KEYGUARD_MEDIA_HOST =
            "com.android.systemui.statusbar.notification.stack.MediaContainerView";
    private static final int KEYGUARD = 1;
    private static final int SHADE_LOCKED = 2;

    private final BooleanSupplier enabled;
    private final BooleanSupplier themedLockWallpaper;
    private final IntSupplier lockIslandStyle;
    private final BooleanSupplier lockCardShift;
    private final WeakHashMap<View, Surface> surfaces = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> drawTargets = new WeakHashMap<>();
    private final WeakHashMap<View, Float> nativeTopPadding = new WeakHashMap<>();
    private final int[] stackLocation = new int[2];
    private final Rect bounds = new Rect();
    private int status = -1;
    private boolean dozing;
    private Boolean keyguardShowing;
    private KeyguardManager keyguard;
    private final LiveLockBackdrop backdrop = new LiveLockBackdrop(this::isLockedIncludingDoze, this::isDozing);
    private volatile Runnable onStateChanged;
    private Method updateTopPadding;
    private Method getTopPadding;

    LockScreenGlass(BooleanSupplier enabled, BooleanSupplier themedLockWallpaper,
            IntSupplier lockIslandStyle, BooleanSupplier lockCardShift) {
        this.enabled = enabled;
        this.themedLockWallpaper = themedLockWallpaper;
        this.lockIslandStyle = lockIslandStyle;
        this.lockCardShift = lockCardShift;
    }

    int lockStyle() {
        return lockIslandStyle.getAsInt();
    }

    boolean hasLockStyle() {
        return lockStyle() != ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT;
    }

    void initialize(KeyguardManager keyguard) {
        this.keyguard = keyguard;
        refresh();
    }

    boolean isLocked() {
        return !dozing && enabled.getAsBoolean()
                && (status == KEYGUARD || (status == SHADE_LOCKED || status < 0) && keyguardIsShowing());
    }

    boolean isLockScreen() {
        return status != SHADE_LOCKED && isLocked();
    }

    boolean isDozing() {
        return dozing;
    }

    boolean isLockedIncludingDoze() {
        return enabled.getAsBoolean()
                && (status == KEYGUARD || (status == SHADE_LOCKED || status < 0) && keyguardIsShowing());
    }

    boolean isLockScreenIncludingDoze() {
        return status != SHADE_LOCKED && enabled.getAsBoolean()
                && (status == KEYGUARD || (status < 0 && keyguardIsShowing()));
    }

    private boolean keyguardIsShowing() {
        return keyguardShowing != null ? keyguardShowing : keyguard != null && keyguard.isKeyguardLocked();
    }

    void track(View view) {
        drawTargets.putIfAbsent(view, Boolean.TRUE);
    }

    boolean drawFrostedBackdrop(Canvas canvas, View owner) {
        return backdrop.drawFrosted(canvas, owner);
    }

    boolean drawLiveBackdrop(Canvas canvas, View owner) {
        return backdrop.draw(canvas, owner);
    }

    Surface surface(View view, float radius, int alpha) {
        return surface(view, radius, alpha, ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS);
    }

    Surface surface(View view, float radius, int alpha, int styleMode) {
        track(view);
        Surface result = surfaces.computeIfAbsent(view, host -> new Surface(host, backdrop));
        result.setCornerRadius(radius);
        result.setAlpha(alpha);
        result.setStyleMode(styleMode);
        return result;
    }

    void setOnStateChanged(Runnable listener) {
        this.onStateChanged = listener;
    }

    void refresh() {
        if (!isLockedIncludingDoze()) {
            backdrop.stop();
        } else if (dozing) {
            backdrop.freezeForDoze();
        } else {
            backdrop.resumeFromDoze();
        }
        for (View view : List.copyOf(drawTargets.keySet())) {
            view.invalidate();
        }
        for (View stack : List.copyOf(nativeTopPadding.keySet())) {
            stack.post(() -> refreshTopPadding(stack));
        }
        Runnable listener = onStateChanged;
        if (listener != null) {
            listener.run();
        }
    }

    void installCardPosition(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> stack = GlassModule.load(loader,
                "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout");
        Method update = GlassModule.exact(stack, "updateTopPadding", float.class, boolean.class);
        Method current = GlassModule.exact(stack, "getTopPadding");
        GlassModule.addHook(hooks, update, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                float original = (Float) param.args[0];
                nativeTopPadding.put(view, original);
                param.args[0] = cardTopPadding(view, original);
            }
        });
        updateTopPadding = update;
        getTopPadding = current;
    }

    private float cardTopPadding(View stack, float original) {
        View root = stack.getRootView();
        int height = root.getHeight();
        if (!stack.isAttachedToWindow() || height <= root.getWidth()
                || original <= 0 || !isLockScreenIncludingDoze() || !themedLockWallpaper.getAsBoolean()
                || !lockCardShift.getAsBoolean()) {
            return original;
        }
        stack.getLocationInWindow(stackLocation);
        float top = stackLocation[1] + original;
        float shift = Math.max(0, height * .43f - top);
        // Let the stock stack algorithm budget the remaining height for alerts and the shelf.
        return original + Math.min(shift, height * .13f);
    }

    private void refreshTopPadding(View stack) {
        Float original = nativeTopPadding.get(stack);
        if (original == null || !stack.isAttachedToWindow() || updateTopPadding == null) {
            return;
        }
        try {
            if ((Integer) getTopPadding.invoke(stack) != (int) cardTopPadding(stack, original)) {
                updateTopPadding.invoke(stack, original, false);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    void installState(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> controller = GlassModule.load(loader, "com.android.systemui.statusbar.StatusBarStateControllerImpl");
        Method getState = GlassModule.exact(controller, "getState");
        Method isDozing = GlassModule.exact(controller, "isDozing");
        XC_MethodHook stateChanged = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    int next = (Integer) getState.invoke(param.thisObject);
                    boolean asleep = Boolean.TRUE.equals(isDozing.invoke(param.thisObject));
                    if (status != next || dozing != asleep) {
                        status = next;
                        dozing = asleep;
                        refresh();
                    }
                }
            }
        };
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(controller, "setState", int.class));
        GlassModule.addHook(hooks, GlassModule.exact(controller, "setState", int.class, boolean.class), stateChanged);
        GlassModule.addHook(hooks, GlassModule.exact(controller, "setIsDozing", boolean.class), stateChanged);
    }

    void installKeyguardState(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> controller = GlassModule.load(loader, "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl");
        Field showing = GlassModule.field(controller, "mShowing");
        GlassModule.addHook(hooks, GlassModule.exact(controller, "notifyKeyguardState", boolean.class, boolean.class),
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        if (!param.hasThrowable()) {
                            boolean next = showing.getBoolean(param.thisObject);
                            if (keyguardShowing == null || keyguardShowing != next) {
                                keyguardShowing = next;
                                refresh();
                            }
                        }
                    }
                });
    }

    void installCapsule(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> helper = GlassModule.load(loader, LOCK + "capsule.CapsuleBackgroundHelper");
        Field provider = GlassModule.field(helper, "pathProvider");
        Method clipRect = GlassModule.exact(provider.getType(), "getClipRect");
        Method clipPath = GlassModule.exact(provider.getType(), "getClipPath");
        Method draw = GlassModule.exact(helper, "drawCapsuleBg", View.class, Canvas.class);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(GlassModule.load(loader,
                LOCK + "capsule.CapsuleBackgroundView"), "onDraw", Canvas.class));
        GlassModule.addHook(hooks, draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View host = (View) param.args[0];
                track(host);
                if (!isLockedIncludingDoze() || !hasLockStyle()) {
                    return;
                }
                Object geometry = provider.get(param.thisObject);
                if (geometry == null || !(clipRect.invoke(geometry) instanceof Rect area) || area.isEmpty()
                        || !(clipPath.invoke(geometry) instanceof Path mask) || mask.isEmpty()) {
                    return;
                }
                Surface glass = surface(host, area.height() * .5f, 255, lockStyle());
                glass.setBounds(area);
                glass.draw((Canvas) param.args[1], mask);
                param.setResult(null);
            }
        });
    }

    void installMedia(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> media = GlassModule.load(loader, MEDIA);
        Method draw = GlassModule.exact(media, "onDraw", Canvas.class);
        Field scrolled = GlassModule.field(media, "bgScrollerAmount");
        GlassModule.deoptimizeIfAvailable(draw);
        GlassModule.addHook(hooks, draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View view = (View) param.thisObject;
                track(view);
                if (!usesMediaGlass(view) || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                ViewParent parent = view.getParent();
                int width = parent instanceof View viewport ? viewport.getWidth() : view.getWidth();
                if (width <= 0) {
                    return;
                }
                int left = Math.max(0, Math.min(scrolled.getInt(view), view.getWidth() - width));
                bounds.set(left, 0, Math.min(left + width, view.getWidth()), view.getHeight());
                Surface glass = surface(view, 21 * view.getResources().getDisplayMetrics().density, 255, lockStyle());
                glass.setBounds(bounds);
                glass.draw((Canvas) param.args[0]);
                // The original onDraw registers its own blur. The controls are drawn by dispatchDraw.
                param.setResult(null);
            }
        });
    }

    boolean usesMediaGlass(View view) {
        if (!MEDIA.equals(view.getClass().getName()) || !view.isAttachedToWindow()
                || !isLockedIncludingDoze() || !hasLockStyle()) {
            return false;
        }
        if (status != SHADE_LOCKED) {
            return true;
        }
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (KEYGUARD_MEDIA_HOST.equals(parent.getClass().getName())) {
                return true;
            }
        }
        return false;
    }

    private boolean insideLockMedia(View panel) {
        for (ViewParent parent = panel.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (usesMediaGlass(view)) {
                return true;
            }
        }
        return false;
    }

    void installMediaArtwork(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> layout = GlassModule.load(loader, "com.android.systemui.util.animation.TransitionLayout");
        Method getAlpha = GlassModule.exact(View.class, "getTransitionAlpha");
        Method setAlpha = GlassModule.exact(View.class, "setTransitionAlpha", float.class);
        WeakHashMap<View, Float> hiddenBackdrops = new WeakHashMap<>();
        GlassModule.addHook(hooks, GlassModule.exact(layout, "dispatchDraw", Canvas.class), new XC_MethodHook() {
            private int mediaControlsId;
            private int albumId;

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View panel = (View) param.thisObject;
                if (mediaControlsId == 0) {
                    mediaControlsId = panel.getResources().getIdentifier("qs_media_controls", "id", "com.android.systemui");
                    albumId = panel.getResources().getIdentifier("album_art", "id", "com.android.systemui");
                }
                if (mediaControlsId == 0 || panel.getId() != mediaControlsId || albumId == 0
                        || !(panel.findViewById(albumId) instanceof ImageView backdrop)) {
                    return;
                }
                track(panel);
                boolean hide = insideLockMedia(panel)
                        && panel.getWidth() > 0 && panel.getHeight() > 0
                        && backdrop.getWidth() >= panel.getWidth() * .85f
                        && backdrop.getHeight() >= panel.getHeight() * .85f;
                Float savedAlpha = hiddenBackdrops.get(backdrop);
                if (hide) {
                    float alpha = (Float) getAlpha.invoke(backdrop);
                    if (alpha != 0f) {
                        setAlpha.invoke(backdrop, 0f);
                    }
                    if (savedAlpha == null || alpha != 0f) {
                        hiddenBackdrops.put(backdrop, alpha);
                    }
                } else if (!hide && savedAlpha != null) {
                    setAlpha.invoke(backdrop, savedAlpha);
                    hiddenBackdrops.remove(backdrop);
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(layout, "onDetachedFromWindow"), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View panel = (View) param.thisObject;
                for (View backdrop : List.copyOf(hiddenBackdrops.keySet())) {
                    if (backdrop.getParent() == panel) {
                        setAlpha.invoke(backdrop, hiddenBackdrops.get(backdrop));
                        hiddenBackdrops.remove(backdrop);
                    }
                }
            }
        });
    }

    static final class Surface extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF edge = new RectF();
        private final Path clip = new Path();
        private final float[] glassCorners = new float[4];
        private final float density;
        private final WeakReference<View> host;
        private final LiveLockBackdrop backdrop;
        private float radius;
        private int alpha = 255;
        private int styleMode = ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS;
        private Shader tint;
        private Shader rim;

        Surface(View view) {
            this(view, null);
        }

        private Surface(View view, LiveLockBackdrop backdrop) {
            density = view.getResources().getDisplayMetrics().density;
            host = new WeakReference<>(view);
            this.backdrop = backdrop;
        }

        void setCornerRadius(float radius) {
            this.radius = radius;
        }

        int styleMode() {
            return styleMode;
        }

        void setStyleMode(int styleMode) {
            if (this.styleMode != styleMode) {
                this.styleMode = styleMode;
                invalidateSelf();
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            tint = bounds.isEmpty() || backdrop != null ? null : new LinearGradient(0, bounds.top, 0, bounds.bottom,
                    new int[]{0x14ffffff, 0x0c000000, 0x10000000, 0x14ffffff},
                    new float[]{0f, .24f, .76f, 1f}, Shader.TileMode.CLAMP);
            rim = bounds.isEmpty() ? null : new LinearGradient(0, bounds.top, 0, bounds.bottom,
                    new int[]{0xc2ffffff, 0x52ffffff, 0x28ffffff, 0x96ffffff},
                    new float[]{0f, .18f, .68f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(Canvas canvas) {
            draw(canvas, null);
        }

        void draw(Canvas canvas, Path mask) {
            draw(canvas, mask, 0f, 0f);
        }

        void draw(Canvas canvas, Path mask, float trimTop, float trimBottom) {
            draw(canvas, mask, trimTop, trimBottom, false);
        }

        void draw(Canvas canvas, Path mask, float trimTop, float trimBottom, boolean continuous) {
            Rect area = getBounds();
            if (area.isEmpty() || alpha == 0) {
                return;
            }
            float rounded = Math.min(radius, Math.min(area.width(), area.height()) * .5f);
            clip.rewind();
            edge.set(area);
            if (mask == null) {
                clip.addRoundRect(edge, rounded, rounded, Path.Direction.CW);
                mask = clip;
            }
            View view = host.get();
            if (view != null && !continuous) {
                boolean night = ThemeBackgrounds.systemNight(view.getResources());
                float[] uniformCorners = null;
                if (mask == clip) {
                    LiquidGlass.setUniformRadius(glassCorners, rounded);
                    uniformCorners = glassCorners;
                }
                if (styleMode == ThemePreferences.FLUID_CLOUD_STYLE_SYSTEM) {
                    int save = canvas.save();
                    try {
                        canvas.clipRect(area.left, area.top + trimTop, area.right, area.bottom - trimBottom);
                        if (backdrop != null) {
                            int bgSave = canvas.save();
                            try {
                                canvas.clipPath(mask);
                                backdrop.drawFrosted(canvas, view);
                            } finally {
                                canvas.restoreToCount(bgSave);
                            }
                        }
                        paint.setStyle(Paint.Style.FILL);
                        paint.setShader(null);
                        int frost = night ? 0x3414181F : 0x2A14181F;
                        paint.setColor(frost);
                        paint.setAlpha(((frost >>> 24) & 0xff) * alpha / 255);
                        canvas.drawPath(mask, paint);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                    return;
                }
                if (styleMode == ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS) {
                    int save = canvas.save();
                    try {
                        canvas.clipRect(area.left, area.top + trimTop, area.right, area.bottom - trimBottom);
                        boolean drawn = false;
                        if (backdrop != null) {
                            drawn = LiquidGlass.drawFlatGlassBackdrop(canvas, view, area, uniformCorners, mask, alpha,
                                    (recording, padded) -> backdrop.draw(recording, view));
                            if (!drawn) {
                                int fallbackSave = canvas.save();
                                try {
                                    canvas.clipPath(mask);
                                    backdrop.drawFrosted(canvas, view);
                                } finally {
                                    canvas.restoreToCount(fallbackSave);
                                }
                            }
                        }
                        paint.setStyle(Paint.Style.FILL);
                        paint.setShader(null);
                        int backing = night ? 0x20101826 : 0x28141E2E;
                        paint.setColor(backing);
                        paint.setAlpha(((backing >>> 24) & 0xff) * alpha / 255);
                        canvas.drawPath(mask, paint);
                        LiquidGlass.drawFlatGlassOverlay(canvas, view, area, uniformCorners, mask, alpha, false);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                    return;
                }
                LiquidGlass.setUniformRadius(glassCorners, rounded);
                int bodyTint = night ? 0x38101826 : 0x46141e2e;
                int save = canvas.save();
                try {
                    canvas.clipRect(area.left, area.top + trimTop, area.right, area.bottom - trimBottom);
                    boolean refracted = false;
                    if (backdrop != null) {
                        refracted = LiquidGlass.drawRefractedBackdrop(canvas, view, area, glassCorners,
                                mask, 9f, 20f, 22f, .34f, alpha,
                                (recording, padded) -> backdrop.draw(recording, view));
                        if (!refracted) {
                            int fallbackSave = canvas.save();
                            try {
                                canvas.clipPath(mask);
                                backdrop.draw(canvas, view);
                            } finally {
                                canvas.restoreToCount(fallbackSave);
                            }
                        }
                    }
                    LiquidGlass.drawSpecularOverlay(canvas, view, area, glassCorners, mask,
                            true, !refracted, alpha, bodyTint);
                } finally {
                    canvas.restoreToCount(save);
                }
                return;
            }
            int save = canvas.save();
            try {
                canvas.clipRect(area);
                canvas.clipPath(mask);
                paint.setStyle(Paint.Style.FILL);
                if (tint != null) {
                    paint.setShader(continuous ? null : tint);
                    paint.setColor(0x14FFFFFF);
                    paint.setAlpha(continuous ? 0x14 * alpha / 255 : alpha);
                    canvas.drawRect(edge, paint);
                } else if (backdrop != null && view != null) {
                    backdrop.draw(canvas, view);
                }
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.6f * density);
                paint.setShader(continuous ? null : rim);
                paint.setColor(0x52FFFFFF);
                paint.setAlpha(continuous ? 0x52 * alpha / 255 : alpha);
                if (continuous && trimTop > 0f) {
                    canvas.drawLine(area.left, area.top, area.left, area.top + trimTop, paint);
                    canvas.drawLine(area.right, area.top, area.right, area.top + trimTop, paint);
                }
                if (continuous && trimBottom > 0f) {
                    canvas.drawLine(area.left, area.bottom - trimBottom, area.left, area.bottom, paint);
                    canvas.drawLine(area.right, area.bottom - trimBottom, area.right, area.bottom, paint);
                }
                canvas.clipRect(area.left, area.top + trimTop, area.right, area.bottom - trimBottom);
                canvas.drawPath(mask, paint);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        @Override public void setAlpha(int alpha) { this.alpha = alpha; }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

}
