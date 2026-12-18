package io.github.notificationglass;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.WeakHashMap;

final class HardwareBackdrop {
    private final WeakHashMap<View, Drawable> blurDrawables = new WeakHashMap<>();
    private final WeakHashMap<View, ViewTreeObserver.OnPreDrawListener> preDrawListeners = new WeakHashMap<>();
    private final View.OnAttachStateChangeListener blurLifecycle = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { removeBlur(view); }
    };
    private BlurMethods blurMethods;
    private boolean blurMethodsResolved;

    void clear() {
        for (View view : new ArrayList<>(blurDrawables.keySet())) {
            if (view != null) removeBlur(view);
        }
    }

    private static float effectiveAlpha(View view) {
        float a = 1f;
        for (View cur = view; cur != null; ) {
            if (cur.getVisibility() != View.VISIBLE) {
                return 0f;
            }
            a *= cur.getAlpha();
            if (a < 0.02f) {
                return 0f;
            }
            ViewParent parent = cur.getParent();
            cur = parent instanceof View p ? p : null;
        }
        return a;
    }

    boolean drawHardwareBlur(View view, Canvas canvas, Rect bounds, float corner, int blurDp,
            boolean night, int alpha) {
        return drawHardwareBlurInternal(view, canvas, bounds, corner, corner, corner, corner,
                false, blurDp, night, alpha);
    }

    boolean drawHardwareBlur(View view, Canvas canvas, Rect bounds, float[] corners, int blurDp,
            boolean night, int alpha) {
        if (corners == null || corners.length < 4) {
            return drawHardwareBlurInternal(view, canvas, bounds, 0f, 0f, 0f, 0f,
                    false, blurDp, night, alpha);
        }
        // corners order: [topLeft, topRight, bottomRight, bottomLeft] (matching LiquidGlass).
        float tl = corners[0];
        float tr = corners[1];
        float br = corners[2];
        float bl = corners[3];
        boolean perCorner = tl != tr || tl != br || tl != bl;
        return drawHardwareBlurInternal(view, canvas, bounds, tl, tr, bl, br,
                perCorner, blurDp, night, alpha);
    }

    private boolean drawHardwareBlurInternal(View view, Canvas canvas, Rect bounds,
            float tl, float tr, float bl, float br, boolean perCorner,
            int blurDp, boolean night, int alpha) {
        float effAlpha = effectiveAlpha(view);
        if (!canvas.isHardwareAccelerated() || !view.isAttachedToWindow() || !view.isShown()
                || view.getWindowVisibility() != View.VISIBLE
                || bounds.isEmpty() || alpha <= 0 || effAlpha < 0.02f) {
            removeBlur(view);
            return false;
        }
        try {
            WindowManager manager = view.getContext().getSystemService(WindowManager.class);
            if (manager == null || !manager.isCrossWindowBlurEnabled()) {
                removeBlur(view);
                return false;
            }
            if (!blurMethodsResolved) {
                blurMethodsResolved = true;
                blurMethods = BlurMethods.resolve();
            }
            if (blurMethods == null) {
                return false;
            }
            Drawable blur = blurDrawables.get(view);
            if (blur == null) {
                Object root = blurMethods.viewRoot().invoke(view);
                if (root == null || !(blurMethods.create().invoke(root) instanceof Drawable drawable)) {
                    return false;
                }
                blur = drawable;
                blur.setVisible(true, false);
                blurDrawables.put(view, blur);
                view.addOnAttachStateChangeListener(blurLifecycle);
                WeakReference<View> viewRef = new WeakReference<>(view);
                ViewTreeObserver.OnPreDrawListener listener = () -> {
                    View target = viewRef.get();
                    if (target == null) {
                        return true;
                    }
                    if (!target.isAttachedToWindow() || !target.isShown()
                            || target.getWindowVisibility() != View.VISIBLE
                            || effectiveAlpha(target) < 0.02f) {
                        removeBlur(target);
                    }
                    return true;
                };
                preDrawListeners.put(view, listener);
                view.getViewTreeObserver().addOnPreDrawListener(listener);
            }
            float density = view.getResources().getDisplayMetrics().density;
            int blurScale = MaterialParams.current().glassBlur();
            int basePx = blurScale <= 0 ? 0
                    : Math.max(Math.round(3f * density), Math.round(blurDp * density * blurScale / 100f));
            int radiusPx = Math.round(basePx * effAlpha);
            blurMethods.radius().invoke(blur, radiusPx);
            if (perCorner && blurMethods.corner4() != null) {
                // BackgroundBlurDrawable.setCornerRadius(tl, tr, bl, br).
                blurMethods.corner4().invoke(blur, tl, tr, bl, br);
            } else {
                blurMethods.corner().invoke(blur, tl);
            }
            blurMethods.color().invoke(blur, 0);
            blur.setAlpha(Math.round(alpha * effAlpha));
            blur.setBounds(bounds);
            blur.draw(canvas);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            removeBlur(view);
            return false;
        }
    }

    void removeBlur(View view) {
        Drawable blur = blurDrawables.remove(view);
        if (blur != null) {
            if (blurMethods != null) {
                try {
                    blurMethods.radius().invoke(blur, 0);
                    blurMethods.color().invoke(blur, 0);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                }
            }
            blur.setAlpha(0);
            blur.setBounds(0, 0, 0, 0);
            blur.setVisible(false, false);
            view.removeOnAttachStateChangeListener(blurLifecycle);
        }
        ViewTreeObserver.OnPreDrawListener listener = preDrawListeners.remove(view);
        if (listener != null) {
            ViewTreeObserver vto = view.getViewTreeObserver();
            if (vto != null && vto.isAlive()) {
                vto.removeOnPreDrawListener(listener);
            }
        }
    }

    private record BlurMethods(Method viewRoot, Method create, Method radius, Method corner,
            Method corner4, Method color) {
        static BlurMethods resolve() throws NoSuchMethodException {
            Method viewRoot = GlassModule.exact(View.class, "getViewRootImpl");
            Method create = GlassModule.exact(viewRoot.getReturnType(), "createBackgroundBlurDrawable");
            Class<?> drawable = create.getReturnType();
            Method corner4 = null;
            try {
                corner4 = GlassModule.exact(drawable, "setCornerRadius",
                        float.class, float.class, float.class, float.class);
            } catch (NoSuchMethodException | SecurityException ignored) {
            }
            return new BlurMethods(viewRoot, create, GlassModule.exact(drawable, "setBlurRadius", int.class),
                    GlassModule.exact(drawable, "setCornerRadius", float.class),
                    corner4,
                    GlassModule.exact(drawable, "setColor", int.class));
        }
    }
}
