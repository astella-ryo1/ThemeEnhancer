package io.github.notificationglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.SurfaceControl;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XposedBridge;

final class HardwareBackdrop {
    private static final int DEFAULT_OPLUS_PANEL_BLUR_RADIUS = 250;
    private static final float FALLBACK_MAX_BACKDROP_BLUR_DP = 24f;

    private final WeakHashMap<View, Drawable> blurDrawables = new WeakHashMap<>();
    private final WeakHashMap<View, OplusBlurEntry> oplusBlurs = new WeakHashMap<>();
    private final WeakHashMap<View, ViewTreeObserver.OnPreDrawListener> preDrawListeners = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> attachedListeners = new WeakHashMap<>();
    private final View.OnAttachStateChangeListener blurLifecycle = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { removeBlur(view); }
    };
    private BlurMethods blurMethods;
    private boolean blurMethodsResolved;
    private OplusBlurMethods oplusBlurMethods;
    private boolean oplusBlurMethodsResolved;
    private int cachedStockPanelBlurRadius = -1;

    void clear() {
        Set<View> views = new HashSet<>(blurDrawables.keySet());
        views.addAll(oplusBlurs.keySet());
        for (View view : new ArrayList<>(views)) {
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

    boolean drawFixedHardwareBlur(View view, Canvas canvas, Rect bounds, float[] corners,
            int blurDp, int alpha) {
        float effAlpha = effectiveAlpha(view);
        if (!canvas.isHardwareAccelerated() || !view.isAttachedToWindow() || !view.isShown()
                || view.getWindowVisibility() != View.VISIBLE
                || bounds.isEmpty() || alpha <= 0 || effAlpha < 0.02f || blurDp <= 0) {
            removeBlur(view);
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        int basePx = Math.max(Math.round(3f * density), Math.round(blurDp * density));
        int radiusPx = Math.round(basePx * effAlpha);
        if (radiusPx <= 0) {
            removeBlur(view);
            return false;
        }
        if (corners == null || corners.length < 4) {
            return drawHardwareBlurWithRadius(view, canvas, bounds, 0f, 0f, 0f, 0f,
                    false, radiusPx, alpha, effAlpha);
        }
        float tl = corners[0];
        float tr = corners[1];
        float br = corners[2];
        float bl = corners[3];
        boolean perCorner = tl != tr || tl != br || tl != bl;
        return drawHardwareBlurWithRadius(view, canvas, bounds, tl, tr, bl, br,
                perCorner, radiusPx, alpha, effAlpha);
    }

    boolean drawBackdropBlur(View view, Canvas canvas, Rect bounds, int blurPct, int alpha) {
        float effAlpha = effectiveAlpha(view);
        if (!canvas.isHardwareAccelerated() || !view.isAttachedToWindow() || !view.isShown()
                || view.getWindowVisibility() != View.VISIBLE
                || bounds.isEmpty() || alpha <= 0 || effAlpha < 0.02f || blurPct <= 0) {
            removeBlur(view);
            return false;
        }
        if (drawOplusBackdropBlur(view, canvas, bounds, blurPct, alpha, effAlpha)) {
            return true;
        }
        removeOplusBlur(view);
        float density = view.getResources().getDisplayMetrics().density;
        int baseRadiusPx = Math.max(1, Math.round(FALLBACK_MAX_BACKDROP_BLUR_DP * density * blurPct / 100f));
        int radiusPx = Math.round(baseRadiusPx * effAlpha * (alpha / 255f));
        if (radiusPx <= 0) {
            removeBlur(view);
            return false;
        }
        return drawHardwareBlurWithRadius(view, canvas, bounds, 0f, 0f, 0f, 0f,
                false, radiusPx, alpha, effAlpha);
    }

    private boolean drawOplusBackdropBlur(View view, Canvas canvas, Rect bounds,
            int blurPct, int alpha, float effAlpha) {
        try {
            if (!oplusBlurMethodsResolved) {
                oplusBlurMethodsResolved = true;
                oplusBlurMethods = OplusBlurMethods.resolve(view.getContext().getClassLoader());
            }
            OplusBlurMethods methods = oplusBlurMethods;
            if (methods == null) {
                return false;
            }
            Object viewRoot = methods.viewRoot().invoke(view);
            if (viewRoot == null) {
                removeOplusBlur(view);
                return false;
            }
            Object rawSc = methods.surfaceControl().invoke(viewRoot);
            if (!(rawSc instanceof SurfaceControl sc) || !sc.isValid()) {
                removeOplusBlur(view);
                return false;
            }
            Context appCtx = view.getContext().getApplicationContext();
            if (appCtx == null) {
                appCtx = view.getContext();
            }
            int stockRadius = stockPanelBlurRadius(appCtx, methods);
            int targetRadius = Math.round(stockRadius * (blurPct / 100f) * effAlpha * (alpha / 255f));
            if (alpha == 255 && effAlpha >= 0.99f) {
                targetRadius = Math.max(1, targetRadius);
            }
            if (targetRadius <= 0) {
                removeBlur(view);
                return false;
            }
            OplusBlurEntry entry = oplusBlurs.get(view);
            if (entry != null && entry.surfaceControl != sc) {
                removeOplusBlur(view);
                entry = null;
            }
            if (entry == null) {
                Drawable drawable = (Drawable) methods.blurDrawableCtor().newInstance(appCtx, sc);
                if (methods.setPosThreshold() != null) {
                    try {
                        methods.setPosThreshold().invoke(drawable, 4);
                    } catch (ReflectiveOperationException | RuntimeException ignored) {
                    }
                }
                drawable.setVisible(true, false);
                WeakReference<View> targetRef = new WeakReference<>(view);
                drawable.setCallback(new Drawable.Callback() {
                    @Override
                    public void invalidateDrawable(Drawable who) {
                        View target = targetRef.get();
                        if (target != null) {
                            target.invalidate();
                        }
                    }

                    @Override
                    public void scheduleDrawable(Drawable who, Runnable what, long when) {
                        View target = targetRef.get();
                        if (target != null) {
                            target.scheduleDrawable(who, what, when);
                        }
                    }

                    @Override
                    public void unscheduleDrawable(Drawable who, Runnable what) {
                        View target = targetRef.get();
                        if (target != null) {
                            target.unscheduleDrawable(who, what);
                        }
                    }
                });
                entry = new OplusBlurEntry(drawable, sc);
                oplusBlurs.put(view, entry);
                ensureLifecycleListeners(view);
            }
            if (entry.lastRadius != targetRadius) {
                Object param = methods.blurParamCtor().newInstance(0, 63);
                methods.setBlurRadius().invoke(param, targetRadius);
                methods.setBlurParamsSync().invoke(entry.drawable, param);
                entry.lastRadius = targetRadius;
            }
            if (blurDrawables.containsKey(view)) {
                removeAospBlur(view);
            }
            entry.drawable.setAlpha(Math.round(alpha * effAlpha));
            entry.drawable.setBounds(bounds);
            entry.drawable.draw(canvas);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            removeOplusBlur(view);
            return false;
        }
    }

    private int stockPanelBlurRadius(Context context, OplusBlurMethods methods) {
        if (cachedStockPanelBlurRadius > 0) {
            return cachedStockPanelBlurRadius;
        }
        int resolved = DEFAULT_OPLUS_PANEL_BLUR_RADIUS;
        if (methods.panelBlurRadius() != null) {
            try {
                Object raw = XposedBridge.invokeOriginalMethod(
                        methods.panelBlurRadius(), null, new Object[]{context});
                if (raw instanceof Integer value && value > 0) {
                    resolved = value;
                }
            } catch (Throwable ignored) {
                resolved = DEFAULT_OPLUS_PANEL_BLUR_RADIUS;
            }
        }
        cachedStockPanelBlurRadius = resolved;
        return resolved;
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
        float density = view.getResources().getDisplayMetrics().density;
        int blurScale = MaterialParams.current().glassBlur();
        int basePx = blurScale <= 0 ? 0
                : Math.max(Math.round(3f * density), Math.round(blurDp * density * blurScale / 100f));
        int radiusPx = Math.round(basePx * effAlpha);
        return drawHardwareBlurWithRadius(view, canvas, bounds, tl, tr, bl, br,
                perCorner, radiusPx, alpha, effAlpha);
    }

    private boolean drawHardwareBlurWithRadius(View view, Canvas canvas, Rect bounds,
            float tl, float tr, float bl, float br, boolean perCorner,
            int radiusPx, int alpha, float effAlpha) {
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
                ensureLifecycleListeners(view);
            }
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

    private void ensureLifecycleListeners(View view) {
        if (!attachedListeners.containsKey(view)) {
            attachedListeners.put(view, Boolean.TRUE);
            view.addOnAttachStateChangeListener(blurLifecycle);
        }
        if (!preDrawListeners.containsKey(view)) {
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
    }

    private void removeAospBlur(View view) {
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
        }
    }

    private void removeOplusBlur(View view) {
        OplusBlurEntry entry = oplusBlurs.remove(view);
        if (entry != null) {
            if (oplusBlurMethods != null) {
                try {
                    oplusBlurMethods.removeBlurDrawable().invoke(entry.drawable, true);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                }
            }
            entry.drawable.setCallback(null);
            entry.drawable.setAlpha(0);
            entry.drawable.setBounds(0, 0, 0, 0);
            entry.drawable.setVisible(false, false);
        }
    }

    void removeBlur(View view) {
        removeAospBlur(view);
        removeOplusBlur(view);
        if (attachedListeners.remove(view) != null) {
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

    private static final class OplusBlurEntry {
        final Drawable drawable;
        final SurfaceControl surfaceControl;
        int lastRadius = -1;

        OplusBlurEntry(Drawable drawable, SurfaceControl surfaceControl) {
            this.drawable = drawable;
            this.surfaceControl = surfaceControl;
        }
    }

    private record OplusBlurMethods(Method viewRoot, Method surfaceControl,
            Constructor<?> blurDrawableCtor, Method setPosThreshold,
            Constructor<?> blurParamCtor, Method setBlurRadius,
            Method setBlurParamsSync, Method removeBlurDrawable,
            Method panelBlurRadius) {
        static OplusBlurMethods resolve(ClassLoader loader) {
            try {
                Method viewRoot = GlassModule.exact(View.class, "getViewRootImpl");
                Method surfaceControl = GlassModule.exact(viewRoot.getReturnType(), "getSurfaceControl");
                Class<?> blurDrawableCls = GlassModule.load(loader, "com.oplus.posteffect.BlurDrawable");
                Constructor<?> blurDrawableCtor = blurDrawableCls.getDeclaredConstructor(
                        Context.class, SurfaceControl.class);
                blurDrawableCtor.setAccessible(true);
                Method setPosThreshold = null;
                try {
                    setPosThreshold = blurDrawableCls.getMethod("setPositionDrawThresholdPx", int.class);
                } catch (NoSuchMethodException | SecurityException ignored) {
                }
                Class<?> blurParamCls = GlassModule.load(loader, "com.oplus.posteffect.BlurParam");
                Constructor<?> blurParamCtor = blurParamCls.getDeclaredConstructor(int.class, int.class);
                blurParamCtor.setAccessible(true);
                Method setBlurRadius = blurParamCls.getMethod("setBlurRadius", int.class);
                Method setBlurParamsSync = blurDrawableCls.getMethod("setBlurParamsSync", blurParamCls);
                Method removeBlurDrawable = blurDrawableCls.getMethod("removeBlurDrawable", boolean.class);
                Method panelBlurRadius = null;
                try {
                    Class<?> blurEx = GlassModule.load(loader,
                            "com.oplusos.systemui.common.util.NotifiAndQsPlatformBlurExKt");
                    panelBlurRadius = GlassModule.exact(blurEx, "panelBlurRadius", Context.class);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                }
                return new OplusBlurMethods(viewRoot, surfaceControl, blurDrawableCtor, setPosThreshold,
                        blurParamCtor, setBlurRadius, setBlurParamsSync, removeBlurDrawable, panelBlurRadius);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                return null;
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
