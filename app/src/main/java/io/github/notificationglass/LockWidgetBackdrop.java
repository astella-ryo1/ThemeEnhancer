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

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Replace OEM static/grey widget blur with native-style live frosted glass. */
final class LockWidgetBackdrop implements View.OnLayoutChangeListener, View.OnAttachStateChangeListener {
    private static final String CARD = "com.oplus.keyguard.style.widgets.container.view.InstantCardView";
    private final LockScreenGlass lockGlass;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<View, FrostedSurface> cards = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> pendingChildren = new WeakHashMap<>();
    private final ThreadLocal<Boolean> applying = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private Method renderEffectSetter;
    private boolean reported;

    LockWidgetBackdrop(LockScreenGlass lockGlass) {
        this.lockGlass = lockGlass;
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        try {
            renderEffectSetter = GlassModule.exact(
                    GlassModule.load(loader, "com.oplus.view.OplusViewBackgroundRenderEffect"),
                    "setBackgroundRenderEffect", RenderEffect.class, View.class);
            GlassModule.addHook(hooks, renderEffectSetter, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(applying.get()) || param.args[0] == null
                            || !(param.args[1] instanceof View view)) return;
                    View card = findCard(view);
                    if (card != null && isMainDisplay(card)) {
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
                if (Boolean.TRUE.equals(applying.get()) || !(param.thisObject instanceof View view)) return;
                Drawable drawable = param.args[0] instanceof Drawable d ? d : null;
                if (drawable == null || !isOemBlurDrawable(drawable)) return;
                View card = findCard(view);
                if (card != null && isMainDisplay(card)) {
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
            cards.put(card, new FrostedSurface(card, lockGlass));
            lockGlass.track(card);
            card.addOnLayoutChangeListener(this);
            card.addOnAttachStateChangeListener(this);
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
        for (View card : cards.keySet().toArray(new View[0])) {
            applyCard(card);
        }
    }

    private void applyCard(View card) {
        FrostedSurface surface = cards.get(card);
        if (surface == null || !card.isAttachedToWindow() || !isMainDisplay(card)) return;
        applying.set(Boolean.TRUE);
        try {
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

    /** Native ColorOS-style soft frosted blur backed by a shared 1/4-scale RenderNode. */
    private static final class FrostedSurface extends Drawable {
        private static final int FROST_TINT = 0x2614181F;

        private final WeakReference<View> host;
        private final LockScreenGlass lockGlass;
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float cornerRadius;
        private int alpha = 255;

        FrostedSurface(View host, LockScreenGlass lockGlass) {
            this.host = new WeakReference<>(host);
            this.lockGlass = lockGlass;
            this.tintPaint.setStyle(Paint.Style.FILL);
            this.tintPaint.setColor(FROST_TINT);
        }

        void setCornerRadius(float radius) {
            this.cornerRadius = radius;
        }

        @Override public void draw(Canvas canvas) {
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
