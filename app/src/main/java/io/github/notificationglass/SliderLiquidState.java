package io.github.notificationglass;

import android.graphics.Rect;
import android.view.Display;
import android.view.View;
import android.view.ViewParent;

import java.lang.ref.WeakReference;

final class SliderLiquidState implements android.view.ViewTreeObserver.OnPreDrawListener {
    final WeakReference<View> view;
    final SliderLiquidPhysics physics;
    final SliderLiquidRenderer renderer = new SliderLiquidRenderer();
    private final Rect visible = new Rect();
    final boolean mirror;
    boolean aggregated = true;
    boolean active;
    private boolean watching;

    void watch(boolean enable) {
        View v = view.get();
        if (v == null || enable == watching) return;
        android.view.ViewTreeObserver observer = v.getViewTreeObserver();
        if (!observer.isAlive()) return;
        if (enable) observer.addOnPreDrawListener(this);
        else observer.removeOnPreDrawListener(this);
        watching = enable;
    }

    @Override public boolean onPreDraw() {
        View v = view.get();
        if (watching && v != null && !active && exposed()) v.invalidate();
        return true;
    }

    SliderLiquidState(View slider, SliderLiquidPhysics motion, boolean inMirror) {
        view = new WeakReference<>(slider);
        physics = motion;
        mirror = inMirror;
    }

    boolean exposed() {
        View v = view.get();
        if (!aggregated || v == null || !v.isAttachedToWindow() || !v.isShown()
                || v.getWindowVisibility() != View.VISIBLE) return false;
        Display d = v.getDisplay();
        if (d == null || d.getState() != Display.STATE_ON) return false;
        float alpha = v.getAlpha();
        for (ViewParent parent = v.getParent(); parent instanceof View ancestor; parent = ancestor.getParent()) {
            alpha *= ancestor.getAlpha();
        }
        return alpha > .01f && v.getGlobalVisibleRect(visible);
    }
}
