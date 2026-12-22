package io.github.notificationglass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Replace OEM static/grey widget blur with native-style live frosted glass. */
final class LockWidgetBackdrop implements View.OnLayoutChangeListener, View.OnAttachStateChangeListener {
    private static final String CARD = "com.oplus.keyguard.style.widgets.container.view.InstantCardView";
    private final LockScreenGlass lockGlass;
    private final BooleanSupplier moduleEnabled;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<View, CardState> cards = new WeakHashMap<>();
    private final WeakHashMap<View, Drawable> strippedChildBackgrounds = new WeakHashMap<>();
    private final WeakHashMap<View, RenderEffect> strippedRenderEffects = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> pendingChildren = new WeakHashMap<>();
    private final ThreadLocal<Boolean> applying = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private Method renderEffectSetter;
    private boolean reported;

    LockWidgetBackdrop(LockScreenGlass lockGlass, BooleanSupplier moduleEnabled) {
        this.lockGlass = lockGlass;
        this.moduleEnabled = moduleEnabled;
    }

    private boolean isActive() {
        return moduleEnabled != null && moduleEnabled.getAsBoolean();
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        try {
            renderEffectSetter = GlassModule.exact(
                    GlassModule.load(loader, "com.oplus.view.OplusViewBackgroundRenderEffect"),
                    "setBackgroundRenderEffect", RenderEffect.class, View.class);
            GlassModule.addHook(hooks, renderEffectSetter, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isActive() || Boolean.TRUE.equals(applying.get()) || param.args[0] == null
                            || !(param.args[1] instanceof View view)) return;
                    View card = findCard(view);
                    if (card != null && isMainDisplay(card)) {
                        if (param.args[0] instanceof RenderEffect effect) {
                            strippedRenderEffects.put(view, effect);
                        }
                        param.args[0] = null;
                        scheduleCard(card);
                    }
                }
            });
        } catch (Throwable optionalError) {
            XposedBridge.log(optionalError);
        }

        Method setBg = GlassModule.exact(View.class, "setBackgroundDrawable", Drawable.class);
        GlassModule.addHook(hooks, setBg, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!isActive() || Boolean.TRUE.equals(applying.get()) || !(param.thisObject instanceof View view)) return;
                Drawable drawable = param.args[0] instanceof Drawable d ? d : null;
                if (drawable == null || !isOemBlurDrawable(drawable)) return;
                View card = findCard(view);
                if (card != null && isMainDisplay(card)) {
                    strippedChildBackgrounds.put(view, drawable);
                    param.args[0] = null;
                    scheduleCard(card);
                    return;
                }
                if (!view.isAttachedToWindow() && view.getClass().getName().startsWith("a.a.a.v")) {
                    if (pendingChildren.put(view, Boolean.TRUE) == null) {
                        view.addOnAttachStateChangeListener(LockWidgetBackdrop.this);
                    }
                }
            }
        });

        Method onAttached = GlassModule.exact(View.class, "onAttachedToWindow");
        GlassModule.addHook(hooks, onAttached, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !(param.thisObject instanceof View view)) return;
                if (CARD.equals(view.getClass().getName())) {
                    trackCard(view);
                }
            }
        });
    }

    private void scheduleCard(View card) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            trackCard(card);
        } else {
            main.post(() -> trackCard(card));
        }
    }

    private void trackCard(View card) {
        if (!isMainDisplay(card)) return;
        if (!cards.containsKey(card)) {
            cards.put(card, new CardState(new FrostedSurface(card, lockGlass, this::isActive)));
            lockGlass.track(card);
            card.addOnLayoutChangeListener(this);
            card.addOnAttachStateChangeListener(this);
        }
        if (!isActive()) {
            restoreCard(card);
            return;
        }
        applyCard(card);
        main.post(() -> applyCard(card));
    }

    private static View findCard(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View p ? p : null) {
            if (CARD.equals(v.getClass().getName())) return v;
        }
        return null;
    }

    private static boolean isMainDisplay(View view) {
        return view.getDisplay() != null && view.getDisplay().getDisplayId() == 0;
    }

    private static boolean isOemBlurDrawable(Drawable drawable) {
        if (drawable == null) return false;
        String name = drawable.getClass().getName();
        if (name.startsWith("com.oplus.posteffect.") || name.contains("BlurDrawable")) {
            return true;
        }
        if (drawable instanceof LayerDrawable layers) {
            for (int i = 0, n = layers.getNumberOfLayers(); i < n; i++) {
                if (isOemBlurDrawable(layers.getDrawable(i))) return true;
            }
        }
        return false;
    }

    void refresh() {
        Runnable task = () -> {
            boolean active = isActive();
            for (View card : cards.keySet().toArray(new View[0])) {
                if (active) {
                    applyCard(card);
                } else {
                    restoreCard(card);
                }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            main.post(task);
        }
    }

    private void applyCard(View card) {
        if (!isActive()) {
            restoreCard(card);
            return;
        }
        CardState state = cards.get(card);
        if (state == null || !card.isAttachedToWindow() || !isMainDisplay(card)) return;
        FrostedSurface surface = state.surface;
        applying.set(Boolean.TRUE);
        try {
            Drawable currentBg = card.getBackground();
            if (!state.savedOriginalBg && currentBg != surface) {
                state.originalBg = currentBg;
                state.savedOriginalBg = true;
            }
            int stripped = stripOemBlurSubtree(card, card);
            float radius = resolveCornerRadius(card);
            surface.setCornerRadius(radius);
            if (card.getBackground() != surface) {
                card.setBackground(surface);
            }
            card.invalidate();
            if (!reported && card.getWidth() > 0) {
                reported = true;
                android.util.Log.i("NotificationGlass", "InstantCard frosted glass applied, view="
                        + card.getWidth() + "x" + card.getHeight()
                        + " radius=" + radius + " stripped=" + stripped);
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        } finally {
            applying.set(Boolean.FALSE);
        }
    }

    private void restoreCard(View card) {
        CardState state = cards.get(card);
        if (state == null) return;
        applying.set(Boolean.TRUE);
        try {
            if (card.getBackground() == state.surface) {
                card.setBackground(state.savedOriginalBg ? state.originalBg : null);
            }
            state.savedOriginalBg = false;
            state.originalBg = null;
            restoreSubtree(card, card);
            card.invalidate();
        } catch (Throwable error) {
            XposedBridge.log(error);
        } finally {
            applying.set(Boolean.FALSE);
        }
    }

    private void restoreSubtree(View view, View cardRoot) {
        if (renderEffectSetter != null) {
            RenderEffect savedEffect = strippedRenderEffects.remove(view);
            if (savedEffect != null) {
                try {
                    XposedBridge.invokeOriginalMethod(renderEffectSetter, null, new Object[]{savedEffect, view});
                } catch (Throwable ignored) {
                }
            }
        }
        if (view != cardRoot) {
            Drawable savedBg = strippedChildBackgrounds.remove(view);
            if (savedBg != null && view.getBackground() == null) {
                view.setBackground(savedBg);
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, n = group.getChildCount(); i < n; i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    restoreSubtree(child, cardRoot);
                }
            }
        }
    }

    private int stripOemBlurSubtree(View view, View cardRoot) {
        int stripped = 0;
        if (renderEffectSetter != null) {
            try {
                XposedBridge.invokeOriginalMethod(renderEffectSetter, null, new Object[]{null, view});
            } catch (Throwable ignored) {
            }
        }
        Drawable bg = view.getBackground();
        if (view != cardRoot && isOemBlurDrawable(bg)) {
            strippedChildBackgrounds.putIfAbsent(view, bg);
            view.setBackground(null);
            stripped++;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, n = group.getChildCount(); i < n; i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    stripped += stripOemBlurSubtree(child, cardRoot);
                }
            }
        }
        return stripped;
    }

    private static float resolveCornerRadius(View view) {
        Outline outline = new Outline();
        if (view.getWidth() > 0 && view.getHeight() > 0 && view.getOutlineProvider() != null) {
            try {
                outline.setEmpty();
                view.getOutlineProvider().getOutline(view, outline);
                float r = outline.getRadius();
                if (r > 0f) return r;
            } catch (RuntimeException ignored) {
                // Fall through to default radius.
            }
        }
        return 22f * view.getResources().getDisplayMetrics().density;
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (pendingChildren.remove(view) != null) {
            view.removeOnAttachStateChangeListener(this);
            View card = findCard(view);
            if (card != null) {
                trackCard(card);
            }
            return;
        }
        if (CARD.equals(view.getClass().getName())) {
            applyCard(view);
            main.post(() -> applyCard(view));
        }
    }

    @Override public void onViewDetachedFromWindow(View view) {
        if (pendingChildren.remove(view) != null) {
            view.removeOnAttachStateChangeListener(this);
        }
    }

    @Override public void onLayoutChange(View view, int l, int t, int r, int b,
            int oldL, int oldT, int oldR, int oldB) {
        applyCard(view);
    }

    private static final class CardState {
        final FrostedSurface surface;
        boolean savedOriginalBg;
        Drawable originalBg;

        CardState(FrostedSurface surface) {
            this.surface = surface;
        }
    }

    /** Native ColorOS-style soft frosted blur backed by a shared 1/4-scale RenderNode. */
    private static final class FrostedSurface extends Drawable {
        private static final int FROST_TINT = 0x2614181F;

        private final WeakReference<View> host;
        private final LockScreenGlass lockGlass;
        private final BooleanSupplier active;
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float cornerRadius;
        private int alpha = 255;

        FrostedSurface(View host, LockScreenGlass lockGlass, BooleanSupplier active) {
            this.host = new WeakReference<>(host);
            this.lockGlass = lockGlass;
            this.active = active;
            this.tintPaint.setStyle(Paint.Style.FILL);
            this.tintPaint.setColor(FROST_TINT);
        }

        void setCornerRadius(float radius) {
            this.cornerRadius = radius;
        }

        @Override public void draw(Canvas canvas) {
            if (!active.getAsBoolean()) return;
            Rect area = getBounds();
            if (area.isEmpty() || alpha == 0) return;
            View view = host.get();
            if (view == null || !view.isAttachedToWindow()) return;

            float rounded = Math.min(cornerRadius, Math.min(area.width(), area.height()) * 0.5f);
            rect.set(area);
            clip.rewind();
            clip.addRoundRect(rect, rounded, rounded, Path.Direction.CW);

            int save = canvas.save();
            try {
                canvas.clipPath(clip);
                lockGlass.drawFrostedBackdrop(canvas, view);
                tintPaint.setAlpha((0x26 * alpha) / 255);
                canvas.drawRect(rect, tintPaint);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        @Override public void setAlpha(int alpha) { this.alpha = alpha; }
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
