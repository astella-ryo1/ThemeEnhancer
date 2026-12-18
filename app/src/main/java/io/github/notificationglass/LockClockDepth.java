package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Use the actual moving UIEngine foreground as an alpha mask, without copying its RGB. */
final class LockClockDepth implements ViewTreeObserver.OnPreDrawListener {
    private static final String TIME = "com.oplus.keyguard.clock.digital.ui.view.ClockTimeView";
    private static final String FRAME = "com.oplus.keyguard.clock.digital.widget.MyCustomizedFrameLayout";
    private static final String SAVE = "notificationglass.clockLayer";
    private final WeakHashMap<Class<?>, Boolean> installed = new WeakHashMap<>();
    private final Sprite[] sprites = {new Sprite(), new Sprite(), new Sprite()};
    private final Matrix transform = new Matrix();
    private final Matrix last = new Matrix();
    private final Paint erase = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private WeakReference<View> root = new WeakReference<>(null);
    private WeakReference<View> time = new WeakReference<>(null);
    private WeakReference<View> frame = new WeakReference<>(null);
    private WeakReference<Bitmap> mask = new WeakReference<>(null);
    private final Rect bounds = new Rect();
    private final RectF digitBounds = new RectF();
    private final RectF spriteRect = new RectF();
    private final RectF mappedSprite = new RectF();
    private final Matrix childMatrix = new Matrix();
    private boolean overlapsDigits;
    private boolean enabled;
    private WeakReference<ViewTreeObserver> observer = new WeakReference<>(null);
    private int reportedMasks;

    private static final class Sprite {
        WeakReference<View> view = new WeakReference<>(null);
        WeakReference<Bitmap> bitmap = new WeakReference<>(null);
        final Rect bounds = new Rect();
        final RectF opaqueNorm = new RectF(0f, 0f, 1f, 1f);
    }

    LockClockDepth() {
        erase.setBlendMode(BlendMode.DST_OUT);
    }

    void capture(View view, String path, Bitmap bitmap, Rect rect) {
        int index;
        if (path.endsWith("bg/mA690f6bd.png")) index = 0;
        else if (path.endsWith("bg/mEc239ebm.png")) index = 1;
        else if (path.endsWith("bg/mCd39a883.png")) index = 2;
        else return;
        Sprite sprite = sprites[index];
        boolean bitmapChanged = sprite.bitmap.get() != bitmap;
        if (sprite.view.get() == view && !bitmapChanged && sprite.bounds.equals(rect)) return;
        sprite.view = new WeakReference<>(view);
        sprite.bitmap = new WeakReference<>(bitmap);
        sprite.bounds.set(rect);
        if (bitmapChanged) {
            computeOpaqueNorm(bitmap, sprite.opaqueNorm);
        }
        // The engine can first draw after the clock's pre-draw pass.
        View clock = root.get();
        if (enabled && clock != null) clock.postInvalidateOnAnimation();
    }

    private static void computeOpaqueNorm(Bitmap bitmap, RectF out) {
        out.set(0f, 0f, 1f, 1f);
        if (bitmap == null || bitmap.isRecycled() || bitmap.getConfig() == Bitmap.Config.HARDWARE) {
            return;
        }
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        int step = Math.max(1, Math.min(w, h) / 160);
        int minX = w;
        int minY = h;
        int maxX = -1;
        int maxY = -1;
        try {
            int[] row = new int[w];
            for (int y = 0; y < h; y += step) {
                bitmap.getPixels(row, 0, w, 0, y, w, 1);
                for (int x = 0; x < w; x += step) {
                    if ((row[x] >>> 24) > 24) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            return;
        }
        if (maxX >= minX && maxY >= minY) {
            out.set(
                    (float) minX / w,
                    (float) minY / h,
                    (float) Math.min(w, maxX + step) / w,
                    (float) Math.min(h, maxY + step) / h);
        }
    }

    void bind(View clock, boolean active) {
        ViewTreeObserver next = active && clock != null && clock.isAttachedToWindow()
                ? clock.getViewTreeObserver() : null;
        ViewTreeObserver old = observer.get();
        if (root.get() == clock && old == next && enabled == (next != null)) return;
        // A detached view can already return a different observer from the registered one.
        if (old != null && old.isAlive()) old.removeOnPreDrawListener(this);
        clearTarget();
        enabled = next != null;
        root = new WeakReference<>(clock);
        observer = new WeakReference<>(next);
        if (next != null) next.addOnPreDrawListener(this);
    }

    void reset() {
        for (Sprite sprite : sprites) {
            sprite.view.clear();
            sprite.bitmap.clear();
        }
        bind(null, false);
    }

    private void clearTarget() {
        View old = frame.get();
        frame.clear();
        time.clear();
        mask = new WeakReference<>(null);
        overlapsDigits = false;
        if (old != null) old.invalidate();
    }

    private void collectVisibleLeafBounds(View node, View target, RectF out) {
        if (node.getVisibility() != View.VISIBLE || node.getAlpha() <= 0.01f
                || node.getWidth() <= 0 || node.getHeight() <= 0) {
            return;
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectVisibleLeafBounds(group.getChildAt(i), target, out);
            }
            return;
        }
        childMatrix.reset();
        node.transformMatrixToGlobal(childMatrix);
        target.transformMatrixToLocal(childMatrix);
        spriteRect.set(0f, 0f, node.getWidth(), node.getHeight());
        childMatrix.mapRect(spriteRect);
        if (out.isEmpty()) {
            out.set(spriteRect);
        } else {
            out.union(spriteRect);
        }
    }

    private static View visibleTime(View v) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.01f) return null;
        if (TIME.equals(v.getClass().getName())) return v;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = visibleTime(group.getChildAt(i));
                if (match != null) return match;
            }
        }
        return null;
    }

    @Override public boolean onPreDraw() {
        View clock = root.get();
        if (!enabled || clock == null || !clock.isAttachedToWindow()) {
            bind(null, false);
            return true;
        }
        if (!clock.isShown()) {
            if (frame.get() != null) clearTarget();
            return true;
        }
        View digits = time.get();
        View target = frame.get();
        if (digits == null || !digits.isShown() || target == null || digits.getParent() != target) {
            clearTarget();
            digits = visibleTime(clock);
            if (digits == null || !(digits.getParent() instanceof View group)
                    || !FRAME.equals(group.getClass().getName()) || !install(group.getClass())) return true;
            target = group;
            time = new WeakReference<>(digits);
            frame = new WeakReference<>(target);
            target.invalidate();
        }
        // The visible sprite is authoritative even while Settings and the wallpaper mirror lag.
        for (Sprite sprite : sprites) {
            View image = sprite.view.get();
            Bitmap bitmap = sprite.bitmap.get();
            if (image == null || !image.isShown() || image.getAlpha() <= 0.01f
                    || image.getRootView() != clock.getRootView() || sprite.bounds.isEmpty()
                    || bitmap == null || bitmap.isRecycled()) continue;
            transform.reset();
            image.transformMatrixToGlobal(transform);
            target.transformMatrixToLocal(transform);
            int alpha = Math.round(Math.min(1f, image.getAlpha()) * 255);
            digitBounds.setEmpty();
            collectVisibleLeafBounds(digits, target, digitBounds);
            spriteRect.set(
                    sprite.bounds.left + sprite.bounds.width() * sprite.opaqueNorm.left,
                    sprite.bounds.top + sprite.bounds.height() * sprite.opaqueNorm.top,
                    sprite.bounds.left + sprite.bounds.width() * sprite.opaqueNorm.right,
                    sprite.bounds.top + sprite.bounds.height() * sprite.opaqueNorm.bottom);
            mappedSprite.set(spriteRect);
            transform.mapRect(mappedSprite);
            boolean nextOverlap = !digitBounds.isEmpty() && RectF.intersects(digitBounds, mappedSprite);
            if (mask.get() != bitmap || !last.equals(transform) || !bounds.equals(sprite.bounds)
                    || erase.getAlpha() != alpha || overlapsDigits != nextOverlap) {
                if (mask.get() != bitmap) mask = new WeakReference<>(bitmap);
                last.set(transform);
                bounds.set(sprite.bounds);
                erase.setAlpha(alpha);
                overlapsDigits = nextOverlap;
                target.invalidate();
            }
            return true;
        }
        if (mask.get() != null || overlapsDigits) {
            mask = new WeakReference<>(null);
            overlapsDigits = false;
            target.invalidate();
        }
        return true;
    }

    private boolean install(Class<?> type) {
        Boolean result = installed.get(type);
        if (result != null) return result;
        try {
            Method draw = GlassModule.exact(type, "dispatchDraw", Canvas.class);
            XC_MethodHook.Unhook handle = XposedBridge.hookMethod(draw, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject != frame.get() || !enabled || !overlapsDigits) return;
                    Bitmap bitmap = mask.get();
                    if (bitmap == null || bitmap.isRecycled()) return;
                    View view = (View) param.thisObject;
                    Canvas c = (Canvas) param.args[0];
                    // Only isolate digits into a translucent offscreen layer when the character actually overlaps them.
                    param.setObjectExtra(SAVE, c.saveLayerAlpha(0, 0, view.getWidth(), view.getHeight(), 190));
                }

                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.getObjectExtra(SAVE) instanceof Integer count)) return;
                    Canvas c = (Canvas) param.args[0];
                    try {
                        Bitmap bitmap = mask.get();
                        if (!param.hasThrowable() && bitmap != null && !bitmap.isRecycled()
                                && (c.isHardwareAccelerated() || bitmap.getConfig() != Bitmap.Config.HARDWARE)) {
                            c.concat(last);
                            c.drawBitmap(bitmap, null, bounds, erase);
                            for (int i = 0; i < sprites.length; i++) {
                                if ((reportedMasks & (1 << i)) == 0 && sprites[i].bitmap.get() == bitmap) {
                                    reportedMasks |= 1 << i;
                                    XposedBridge.log("NotificationGlass: digital clock mask drawn, variant=" + i);
                                }
                            }
                        }
                    } finally {
                        c.restoreToCount(count);
                    }
                }
            });
            if (handle == null) throw new IllegalStateException("Missing digit draw hook");
            installed.put(type, true);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            installed.put(type, false);
            XposedBridge.log(error);
            return false;
        }
    }
}
