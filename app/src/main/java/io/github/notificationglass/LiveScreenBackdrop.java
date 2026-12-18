package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Choreographer;
import android.view.Display;
import android.view.SurfaceControl;
import android.view.View;
import android.view.ViewParent;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;

import de.robv.android.xposed.XposedBridge;

final class LiveScreenBackdrop {
    private static final float CROP_CAPTURE_SCALE = 0.30f;
    private static final float FULL_CAPTURE_SCALE = 0.20f;
    private static final float BANNER_PREWARM_BAND_DP = 280f;
    private static final int CROP_ALIGN_PX = 16;
    private static final long IDLE_STOP_MS = 320L;
    private static final long SHOW_WAIT_MS = 28L;
    private static final long CAPTURE_TIMEOUT_MS = 250L;
    private static final long PREWARM_TTL_MS = 1200L;
    private static final long MAX_FRAME_AGE_MS = 1500L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(() -> {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY);
            } catch (RuntimeException ignored) {
            }
            task.run();
        }, "NotificationGlass live screen");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.setDaemon(true);
        return thread;
    });
    private final WeakHashMap<View, TargetState> targets = new WeakHashMap<>();
    private final ArrayList<View> activeScratch = new ArrayList<>();
    private final ArrayList<SurfaceControl> excludeScratch = new ArrayList<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint shaderPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix shaderMatrix = new Matrix();
    private final Rect dst = new Rect();
    private final Rect cropScratch = new Rect();
    private final Rect cachedCrop = new Rect();
    private final int[] location = new int[2];
    private final DisplayMetrics metrics = new DisplayMetrics();
    private final AtomicInteger generation = new AtomicInteger();
    private final Object argsLock = new Object();
    private final Choreographer.FrameCallback vsyncTick = frameTimeNanos -> {
        vsyncScheduled = false;
        captureAsync();
    };
    private final Runnable prewarmExpire = () -> {
        if (findActiveView(SystemClock.uptimeMillis()) == null) {
            dropIdleResources();
        }
    };
    private final View.OnAttachStateChangeListener targetLifecycle = new View.OnAttachStateChangeListener() {
        @Override
        public void onViewAttachedToWindow(View v) {
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            releaseTarget(v);
        }
    };

    private volatile Frame frame;
    private Bitmap shaderBitmap;
    private BitmapShader bitmapShader;
    private Runnable activeTimeout;
    private boolean capturePending;
    private boolean vsyncScheduled;
    private boolean hadActiveTargets;

    private volatile boolean resolved;
    private volatile boolean unavailable;
    private volatile boolean reportedError;
    private volatile boolean asyncCaptureDisabled;
    private volatile boolean asyncVerified;
    private volatile boolean usingAsyncCapture;
    private boolean viewRootResolved;

    private Object cachedArgs;
    private SurfaceControl[] cachedExcludes;
    private float cachedScale;

    private Object wm;
    private Method captureDisplay;
    private Constructor<?> argsBuilderCtor;
    private Method setFrameScale;
    private Method setSourceCrop;
    private Method setExcludeLayers;
    private Method buildArgs;
    private Constructor<?> asyncObjIntCtor;
    private Constructor<?> asyncConsumerCtor;
    private Method createSyncListener;
    private Method getBuffer;
    private Method asBitmap;
    private Method getHardwareBuffer;
    private Method getViewRootImpl;
    private Method getSurfaceControl;

    // Blocking brief pre-warm used by the side volume dialog so frame 0 opens already refracted.
    void prepareForShow(View panel) {
        prepareInternal(panel, true, false);
    }

    // Lightweight non-blocking pre-warm used by heads-up banners; never blocks the main thread.
    void prepareAsync(View view) {
        prepareInternal(view, false, true);
    }

    private void prepareInternal(View view, boolean waitForFirstFrame, boolean preferTopBannerBand) {
        if (view == null || unavailable || capturePending) {
            return;
        }
        int displayId = Display.DEFAULT_DISPLAY;
        int width;
        int height;
        Display display = view.getDisplay();
        if (display != null) {
            displayId = display.getDisplayId();
            display.getRealMetrics(metrics);
            width = metrics.widthPixels;
            height = metrics.heightPixels;
        } else {
            DisplayMetrics dm = view.getResources().getDisplayMetrics();
            width = dm.widthPixels;
            height = dm.heightPixels;
        }
        if (width < 2 || height < 2) {
            return;
        }
        Rect initialCrop = null;
        float density = view.getResources().getDisplayMetrics().density;
        if (view.isAttachedToWindow() && view.getWidth() > 0 && view.getHeight() > 0) {
            int pad = cropPaddingPx(view);
            view.getLocationOnScreen(location);
            cropScratch.set(location[0] - pad, location[1] - pad,
                    location[0] + view.getWidth() + pad, location[1] + view.getHeight() + pad);
            if (preferTopBannerBand) {
                int bandBottom = Math.min(height, Math.round(BANNER_PREWARM_BAND_DP * density));
                if (cropScratch.top < bandBottom) {
                    cropScratch.union(0, 0, width, bandBottom);
                }
            }
            if (cropScratch.intersect(0, 0, width, height) && !cropScratch.isEmpty()) {
                alignCrop(cropScratch, width, height);
                initialCrop = new Rect(cropScratch);
            }
        } else if (preferTopBannerBand) {
            int bandBottom = Math.min(height, Math.round(BANNER_PREWARM_BAND_DP * density));
            if (bandBottom >= 2) {
                cropScratch.set(0, 0, width, bandBottom);
                alignCrop(cropScratch, width, height);
                initialCrop = new Rect(cropScratch);
            }
        }
        SurfaceControl exclude = extractSurfaceControl(view, targets.get(view));
        SurfaceControl[] excludes = exclude != null && exclude.isValid()
                ? new SurfaceControl[]{exclude}
                : null;
        int taskGen = generation.get();
        CountDownLatch latch = waitForFirstFrame ? new CountDownLatch(1) : null;
        main.removeCallbacks(prewarmExpire);
        dispatchCapture(displayId, width, height, initialCrop, excludes, taskGen, latch, true);
        if (latch != null) {
            try {
                latch.await(SHOW_WAIT_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    boolean hasReadyFrame(View view) {
        if (view == null || unavailable) {
            return false;
        }
        Frame current = frame;
        return current != null && current.image != null && !current.image.isRecycled()
                && SystemClock.uptimeMillis() - current.capturedAt <= MAX_FRAME_AGE_MS
                && current.cropRight > current.cropLeft && current.cropBottom > current.cropTop;
    }

    void ensureTracking(View view) {
        if (view == null || unavailable || !view.isAttachedToWindow()
                || !view.isShown() || view.getWindowVisibility() != View.VISIBLE) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        main.removeCallbacks(prewarmExpire);
        TargetState state = targets.get(view);
        if (state == null) {
            state = new TargetState();
            targets.put(view, state);
            view.addOnAttachStateChangeListener(targetLifecycle);
            state.attachRegistered = true;
        } else if (!state.attachRegistered) {
            view.addOnAttachStateChangeListener(targetLifecycle);
            state.attachRegistered = true;
        }
        state.lastDrawnAt = now;
        hadActiveTargets = true;
        if (!capturePending && !vsyncScheduled) {
            scheduleVsync();
        }
    }

    boolean drawLensBackdrop(Canvas canvas, Rect padded, View view, int offsetX, int offsetY) {
        if (view == null || unavailable || padded.isEmpty() || !view.isAttachedToWindow()
                || !view.isShown() || view.getWindowVisibility() != View.VISIBLE) {
            if (view != null) {
                releaseTarget(view);
            }
            return false;
        }
        long now = SystemClock.uptimeMillis();
        main.removeCallbacks(prewarmExpire);
        TargetState state = targets.get(view);
        if (state == null) {
            state = new TargetState();
            targets.put(view, state);
            view.addOnAttachStateChangeListener(targetLifecycle);
            state.attachRegistered = true;
        } else if (!state.attachRegistered) {
            view.addOnAttachStateChangeListener(targetLifecycle);
            state.attachRegistered = true;
        }
        state.lastDrawnAt = now;
        hadActiveTargets = true;
        if (!capturePending && !vsyncScheduled) {
            scheduleVsync();
        }
        Frame current = frame;
        if (current == null || current.image == null || current.image.isRecycled()) {
            return false;
        }
        if (now - current.capturedAt > MAX_FRAME_AGE_MS) {
            return false;
        }
        if (current.cropRight <= current.cropLeft || current.cropBottom <= current.cropTop) {
            return false;
        }
        view.getLocationOnScreen(location);
        int left = view.getScrollX() - location[0] - offsetX;
        int top = view.getScrollY() - location[1] - offsetY;
        dst.set(left + current.cropLeft, top + current.cropTop,
                left + current.cropRight, top + current.cropBottom);
        if (canvas.isHardwareAccelerated()) {
            BitmapShader shader = obtainBitmapShader(current.image);
            int bmpW = current.image.getWidth();
            int bmpH = current.image.getHeight();
            if (shader != null && bmpW > 0 && bmpH > 0) {
                shaderMatrix.setScale(dst.width() / (float) bmpW, dst.height() / (float) bmpH);
                shaderMatrix.postTranslate(dst.left, dst.top);
                shader.setLocalMatrix(shaderMatrix);
                shaderPaint.setShader(shader);
                try {
                    canvas.drawRect(padded, shaderPaint);
                } finally {
                    shaderPaint.setShader(null);
                }
                return true;
            }
        }
        canvas.drawBitmap(current.image, null, dst, paint);
        return true;
    }

    void releaseTarget(View view) {
        if (view == null) {
            return;
        }
        TargetState removed = targets.remove(view);
        if (removed == null) {
            return;
        }
        if (removed.attachRegistered) {
            view.removeOnAttachStateChangeListener(targetLifecycle);
            removed.attachRegistered = false;
        }
        if (targets.isEmpty() || findActiveView(SystemClock.uptimeMillis()) == null) {
            generation.incrementAndGet();
            cancelPendingTimeout();
            capturePending = false;
            dropIdleResources();
        }
    }

    void clear() {
        generation.incrementAndGet();
        cancelPendingTimeout();
        main.removeCallbacks(prewarmExpire);
        cancelVsync();
        capturePending = false;
        hadActiveTargets = false;
        for (Map.Entry<View, TargetState> entry : new ArrayList<>(targets.entrySet())) {
            View v = entry.getKey();
            TargetState st = entry.getValue();
            if (v != null && st != null && st.attachRegistered) {
                v.removeOnAttachStateChangeListener(targetLifecycle);
                st.attachRegistered = false;
            }
        }
        targets.clear();
        activeScratch.clear();
        excludeScratch.clear();
        clearShaderCache();
        clearCaptureCache();
        frame = null;
    }

    private void dropIdleResources() {
        hadActiveTargets = false;
        main.removeCallbacks(prewarmExpire);
        cancelVsync();
        clearShaderCache();
        clearCaptureCache();
        frame = null;
    }

    private void scheduleVsync() {
        if (unavailable || capturePending || vsyncScheduled) {
            return;
        }
        vsyncScheduled = true;
        Choreographer.getInstance().postFrameCallback(vsyncTick);
    }

    private void cancelVsync() {
        if (vsyncScheduled) {
            Choreographer.getInstance().removeFrameCallback(vsyncTick);
            vsyncScheduled = false;
        }
    }

    private void cancelPendingTimeout() {
        if (activeTimeout != null) {
            main.removeCallbacks(activeTimeout);
            activeTimeout = null;
        }
    }

    private void captureAsync() {
        if (unavailable || capturePending) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        View live = findActiveView(now);
        if (live == null) {
            dropIdleResources();
            return;
        }
        SurfaceControl[] excludes = collectActiveExcludes();
        if (live.isShown() && (excludes == null || excludes.length == 0)) {
            // Window surface may still be attaching on frame 0; retry on next VSync.
            scheduleVsync();
            return;
        }
        Display display = live.getDisplay();
        int displayId = display != null ? display.getDisplayId() : Display.DEFAULT_DISPLAY;
        int width;
        int height;
        if (display != null) {
            display.getRealMetrics(metrics);
            width = metrics.widthPixels;
            height = metrics.heightPixels;
        } else {
            DisplayMetrics dm = live.getResources().getDisplayMetrics();
            width = dm.widthPixels;
            height = dm.heightPixels;
        }
        if (width < 2 || height < 2) {
            return;
        }
        Rect targetCrop = computeActiveCrop(width, height);
        if (targetCrop != null && targetCrop.isEmpty()) {
            scheduleVsync();
            return;
        }
        int taskGen = generation.get();
        dispatchCapture(displayId, width, height, targetCrop, excludes, taskGen, null, false);
    }

    private void dispatchCapture(int displayId, int displayW, int displayH, Rect sourceCrop,
            SurfaceControl[] excludes, int taskGen, CountDownLatch syncLatch, boolean fromPrewarm) {
        capturePending = true;
        final AtomicBoolean completed = new AtomicBoolean(false);
        final Runnable timeoutTask = new Runnable() {
            @Override
            public void run() {
                if (activeTimeout == this) {
                    activeTimeout = null;
                }
                if (taskGen != generation.get() || !completed.compareAndSet(false, true)) {
                    return;
                }
                if (usingAsyncCapture && !asyncVerified) {
                    asyncCaptureDisabled = true;
                }
                if (syncLatch != null) {
                    syncLatch.countDown();
                }
                onCaptureFinished(taskGen, null, fromPrewarm);
            }
        };
        cancelPendingTimeout();
        activeTimeout = timeoutTask;
        main.postDelayed(timeoutTask, CAPTURE_TIMEOUT_MS);

        worker.execute(() -> {
            if (taskGen != generation.get() || completed.get()) {
                if (completed.compareAndSet(false, true)) {
                    if (syncLatch != null) {
                        syncLatch.countDown();
                    }
                    postCompletion(taskGen, null, timeoutTask, fromPrewarm);
                }
                return;
            }
            startCaptureOnWorker(displayId, displayW, displayH, sourceCrop, excludes,
                    taskGen, completed, syncLatch, timeoutTask, fromPrewarm);
        });
    }

    private void startCaptureOnWorker(int displayId, int displayW, int displayH, Rect sourceCrop,
            SurfaceControl[] excludes, int taskGen, AtomicBoolean completed,
            CountDownLatch syncLatch, Runnable timeoutTask, boolean fromPrewarm) {
        if (unavailable) {
            finishCapture(taskGen, null, completed, syncLatch, timeoutTask, fromPrewarm);
            return;
        }
        try {
            if (!resolved) {
                resolve();
            }
            if (unavailable || wm == null || captureDisplay == null) {
                finishCapture(taskGen, null, completed, syncLatch, timeoutTask, fromPrewarm);
                return;
            }
            boolean useCrop = setSourceCrop != null && sourceCrop != null
                    && !sourceCrop.isEmpty()
                    && (sourceCrop.left > 0 || sourceCrop.top > 0
                        || sourceCrop.right < displayW || sourceCrop.bottom < displayH);
            float scale = useCrop ? CROP_CAPTURE_SCALE : FULL_CAPTURE_SCALE;
            int cropL = useCrop ? sourceCrop.left : 0;
            int cropT = useCrop ? sourceCrop.top : 0;
            int cropR = useCrop ? sourceCrop.right : displayW;
            int cropB = useCrop ? sourceCrop.bottom : displayH;

            Object args = obtainCaptureArgs(useCrop ? sourceCrop : null, scale, excludes);

            if (!asyncCaptureDisabled && (asyncObjIntCtor != null || asyncConsumerCtor != null)) {
                try {
                    Object listener = createAsyncListener(buffer -> {
                        if (taskGen != generation.get() || completed.get()) {
                            closeBuffer(buffer);
                            return;
                        }
                        Frame captured = bufferToFrame(buffer, cropL, cropT, cropR, cropB);
                        if (captured != null) {
                            asyncVerified = true;
                        }
                        finishCapture(taskGen, captured, completed, syncLatch, timeoutTask, fromPrewarm);
                    });
                    usingAsyncCapture = true;
                    captureDisplay.invoke(wm, displayId, args, listener);
                    return;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    asyncCaptureDisabled = true;
                    usingAsyncCapture = false;
                }
            }

            usingAsyncCapture = false;
            Object listener = createSyncListener.invoke(null);
            captureDisplay.invoke(wm, displayId, args, listener);
            Object buffer = getBuffer.invoke(listener);
            Frame captured;
            if (taskGen == generation.get() && !completed.get()) {
                captured = bufferToFrame(buffer, cropL, cropT, cropR, cropB);
            } else {
                closeBuffer(buffer);
                captured = null;
            }
            finishCapture(taskGen, captured, completed, syncLatch, timeoutTask, fromPrewarm);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unavailable = true;
            if (!reportedError) {
                reportedError = true;
                XposedBridge.log("NotificationGlass: live screen capture unavailable");
                XposedBridge.log(error);
            }
            finishCapture(taskGen, null, completed, syncLatch, timeoutTask, fromPrewarm);
        }
    }

    private Object createAsyncListener(Consumer<Object> onBuffer) throws ReflectiveOperationException {
        if (asyncObjIntCtor != null) {
            ObjIntConsumer<Object> callback = (buffer, status) -> {
                if (status != 0) {
                    closeBuffer(buffer);
                    onBuffer.accept(null);
                    return;
                }
                onBuffer.accept(buffer);
            };
            return asyncObjIntCtor.newInstance(callback);
        }
        return asyncConsumerCtor.newInstance(onBuffer);
    }

    private void finishCapture(int taskGen, Frame captured, AtomicBoolean completed,
            CountDownLatch syncLatch, Runnable timeoutTask, boolean fromPrewarm) {
        if (!completed.compareAndSet(false, true)) {
            return;
        }
        if (captured != null && taskGen == generation.get()) {
            frame = captured;
        }
        if (syncLatch != null) {
            syncLatch.countDown();
        }
        postCompletion(taskGen, captured, timeoutTask, fromPrewarm);
    }

    private void postCompletion(int taskGen, Frame captured, Runnable timeoutTask, boolean fromPrewarm) {
        Runnable deliver = () -> {
            if (activeTimeout == timeoutTask) {
                activeTimeout = null;
            }
            main.removeCallbacks(timeoutTask);
            onCaptureFinished(taskGen, captured, fromPrewarm);
        };
        if (!main.postAtFrontOfQueue(deliver)) {
            main.post(deliver);
        }
    }

    private void onCaptureFinished(int taskGen, Frame captured, boolean fromPrewarm) {
        if (taskGen != generation.get()) {
            return;
        }
        capturePending = false;
        boolean hasActive = findActiveView(SystemClock.uptimeMillis()) != null;
        if (captured != null) {
            if (hasActive) {
                invalidateActiveTargets();
            } else if (fromPrewarm) {
                main.removeCallbacks(prewarmExpire);
                main.postDelayed(prewarmExpire, PREWARM_TTL_MS);
            }
        }
        if (hasActive) {
            scheduleVsync();
        } else if (!fromPrewarm || captured == null) {
            if (hadActiveTargets) {
                dropIdleResources();
            } else {
                clearCaptureCache();
            }
        }
    }

    private Frame bufferToFrame(Object buffer, int cropL, int cropT, int cropR, int cropB) {
        if (buffer == null) {
            return null;
        }
        try {
            Bitmap image;
            try (HardwareBuffer handle = (HardwareBuffer) getHardwareBuffer.invoke(buffer)) {
                image = (Bitmap) asBitmap.invoke(buffer);
            }
            if (image == null || image.getWidth() < 2 || image.getHeight() < 2) {
                return null;
            }
            return new Frame(image, cropL, cropT, cropR, cropB, SystemClock.uptimeMillis());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private void closeBuffer(Object buffer) {
        if (buffer == null || getHardwareBuffer == null) {
            return;
        }
        try (HardwareBuffer ignored = (HardwareBuffer) getHardwareBuffer.invoke(buffer)) {
            // Released via try-with-resources to avoid GraphicBuffer leaks.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private BitmapShader obtainBitmapShader(Bitmap image) {
        if (image == null || image.isRecycled()) {
            return null;
        }
        if (shaderBitmap == image && bitmapShader != null) {
            return bitmapShader;
        }
        try {
            BitmapShader created = new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shaderBitmap = image;
            bitmapShader = created;
            return created;
        } catch (RuntimeException ignored) {
            clearShaderCache();
            return null;
        }
    }

    private void clearShaderCache() {
        shaderBitmap = null;
        bitmapShader = null;
        shaderPaint.setShader(null);
    }

    private Rect computeActiveCrop(int displayW, int displayH) {
        cropScratch.setEmpty();
        for (View v : targets.keySet()) {
            if (!isViewActive(v)) {
                continue;
            }
            int w = v.getWidth();
            int h = v.getHeight();
            if (w <= 0 || h <= 0) {
                continue;
            }
            int pad = cropPaddingPx(v);
            v.getLocationOnScreen(location);
            cropScratch.union(location[0] - pad, location[1] - pad,
                    location[0] + w + pad, location[1] + h + pad);
        }
        if (cropScratch.isEmpty()) {
            return null;
        }
        if (!cropScratch.intersect(0, 0, displayW, displayH) || cropScratch.isEmpty()) {
            return new Rect();
        }
        alignCrop(cropScratch, displayW, displayH);
        return new Rect(cropScratch);
    }

    private static void alignCrop(Rect crop, int displayW, int displayH) {
        int mask = CROP_ALIGN_PX - 1;
        crop.left = Math.max(0, crop.left & ~mask);
        crop.top = Math.max(0, crop.top & ~mask);
        crop.right = Math.min(displayW, (crop.right + mask) & ~mask);
        crop.bottom = Math.min(displayH, (crop.bottom + mask) & ~mask);
    }

    private static int cropPaddingPx(View view) {
        return Math.max(72, Math.round(44f * view.getResources().getDisplayMetrics().density));
    }

    private SurfaceControl[] collectActiveExcludes() {
        excludeScratch.clear();
        for (Map.Entry<View, TargetState> entry : targets.entrySet()) {
            View v = entry.getKey();
            if (!isViewActive(v)) {
                continue;
            }
            SurfaceControl sc = extractSurfaceControl(v, entry.getValue());
            if (sc != null && sc.isValid() && !containsIdentity(excludeScratch, sc)) {
                excludeScratch.add(sc);
            }
        }
        if (excludeScratch.isEmpty()) {
            return null;
        }
        SurfaceControl[] result = excludeScratch.toArray(new SurfaceControl[0]);
        excludeScratch.clear();
        return result;
    }

    private static boolean containsIdentity(ArrayList<SurfaceControl> list, SurfaceControl target) {
        for (int i = 0, size = list.size(); i < size; i++) {
            if (list.get(i) == target) {
                return true;
            }
        }
        return false;
    }

    private View findActiveView(long now) {
        View candidate = null;
        Iterator<Map.Entry<View, TargetState>> it = targets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, TargetState> entry = it.next();
            View v = entry.getKey();
            TargetState st = entry.getValue();
            if (v == null || st == null || !isViewActive(v) || now - st.lastDrawnAt > IDLE_STOP_MS) {
                if (v != null && st != null && st.attachRegistered) {
                    v.removeOnAttachStateChangeListener(targetLifecycle);
                    st.attachRegistered = false;
                }
                it.remove();
            } else if (candidate == null) {
                candidate = v;
            }
        }
        return candidate;
    }

    private static boolean isViewActive(View v) {
        return v != null && v.isAttachedToWindow() && v.isShown()
                && v.getWindowVisibility() == View.VISIBLE
                && effectiveAlpha(v) >= 0.01f;
    }

    private static float effectiveAlpha(View view) {
        float a = 1f;
        for (View cur = view; cur != null; ) {
            if (cur.getVisibility() != View.VISIBLE) {
                return 0f;
            }
            a *= cur.getAlpha();
            if (a < 0.01f) {
                return 0f;
            }
            ViewParent parent = cur.getParent();
            cur = parent instanceof View p ? p : null;
        }
        return a;
    }

    private void invalidateActiveTargets() {
        activeScratch.clear();
        activeScratch.addAll(targets.keySet());
        for (int i = 0, size = activeScratch.size(); i < size; i++) {
            View v = activeScratch.get(i);
            if (isViewActive(v)) {
                v.invalidate();
            }
        }
        activeScratch.clear();
    }

    private void resolveViewRootMethods() {
        if (viewRootResolved) {
            return;
        }
        viewRootResolved = true;
        try {
            getViewRootImpl = GlassModule.exact(View.class, "getViewRootImpl");
            getSurfaceControl = GlassModule.exact(getViewRootImpl.getReturnType(), "getSurfaceControl");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            getViewRootImpl = null;
            getSurfaceControl = null;
        }
    }

    private SurfaceControl extractSurfaceControl(View view, TargetState state) {
        if (view == null) {
            return null;
        }
        try {
            if (!viewRootResolved) {
                resolveViewRootMethods();
            }
            if (getViewRootImpl == null || getSurfaceControl == null) {
                return null;
            }
            Object root = getViewRootImpl.invoke(view);
            if (root == null) {
                if (state != null) {
                    state.viewRoot = null;
                    state.exclude = null;
                }
                return null;
            }
            if (state != null && state.viewRoot != null && state.viewRoot.get() == root
                    && state.exclude != null && state.exclude.isValid()) {
                return state.exclude;
            }
            Object sc = getSurfaceControl.invoke(root);
            if (sc instanceof SurfaceControl control && control.isValid()) {
                if (state != null) {
                    state.viewRoot = new WeakReference<>(root);
                    state.exclude = control;
                }
                return control;
            }
            if (state != null) {
                state.viewRoot = null;
                state.exclude = null;
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private void clearCaptureCache() {
        synchronized (argsLock) {
            cachedArgs = null;
            cachedExcludes = null;
            cachedCrop.setEmpty();
            cachedScale = 0f;
        }
    }

    private Object obtainCaptureArgs(Rect sourceCrop, float scale, SurfaceControl[] excludes)
            throws ReflectiveOperationException {
        SurfaceControl[] validExcludes = sanitizeExcludes(excludes);
        synchronized (argsLock) {
            boolean sameCrop = (sourceCrop == null && cachedCrop.isEmpty())
                    || (sourceCrop != null && sourceCrop.equals(cachedCrop));
            if (cachedArgs != null && sameCrop && cachedScale == scale
                    && sameExcludes(cachedExcludes, validExcludes)) {
                return cachedArgs;
            }
            Object builder = argsBuilderCtor.newInstance();
            setFrameScale.invoke(builder, scale);
            if (sourceCrop != null && setSourceCrop != null) {
                setSourceCrop.invoke(builder, sourceCrop);
            }
            if (validExcludes != null && setExcludeLayers != null) {
                setExcludeLayers.invoke(builder, (Object) validExcludes);
            }
            Object args = buildArgs.invoke(builder);
            if (sourceCrop != null) {
                cachedCrop.set(sourceCrop);
            } else {
                cachedCrop.setEmpty();
            }
            cachedScale = scale;
            cachedExcludes = validExcludes;
            cachedArgs = args;
            return args;
        }
    }

    private static SurfaceControl[] sanitizeExcludes(SurfaceControl[] excludes) {
        if (excludes == null || excludes.length == 0) {
            return null;
        }
        int valid = 0;
        for (SurfaceControl sc : excludes) {
            if (sc != null && sc.isValid()) {
                valid++;
            }
        }
        if (valid == 0) {
            return null;
        }
        if (valid == excludes.length) {
            return excludes;
        }
        SurfaceControl[] filtered = new SurfaceControl[valid];
        int index = 0;
        for (SurfaceControl sc : excludes) {
            if (sc != null && sc.isValid()) {
                filtered[index++] = sc;
            }
        }
        return filtered;
    }

    private static boolean sameExcludes(SurfaceControl[] a, SurfaceControl[] b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null || a.length != b.length) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return false;
            }
        }
        return true;
    }

    private synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Method getWm = GlassModule.exact(global, "getWindowManagerService");
            wm = getWm.invoke(null);
            if (wm == null) {
                unavailable = true;
                return;
            }
            Class<?> service = getWm.getReturnType();
            Class<?> captureCls = Class.forName("android.window.ScreenCaptureInternal");
            Class<?> argsCls = Class.forName("android.window.ScreenCaptureInternal$CaptureArgs");
            Class<?> builderCls = Class.forName("android.window.ScreenCaptureInternal$CaptureArgs$Builder");
            Class<?> listenerCls = Class.forName("android.window.ScreenCaptureInternal$ScreenCaptureListener");

            captureDisplay = GlassModule.exact(service, "captureDisplay", int.class, argsCls, listenerCls);
            argsBuilderCtor = builderCls.getDeclaredConstructor();
            argsBuilderCtor.setAccessible(true);
            setFrameScale = GlassModule.exact(builderCls, "setFrameScale", float.class);
            try {
                setSourceCrop = GlassModule.exact(builderCls, "setSourceCrop", Rect.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                setSourceCrop = null;
            }
            setExcludeLayers = GlassModule.exact(builderCls, "setExcludeLayers", SurfaceControl[].class);
            buildArgs = GlassModule.exact(builderCls, "build");
            try {
                asyncObjIntCtor = listenerCls.getDeclaredConstructor(ObjIntConsumer.class);
                asyncObjIntCtor.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                asyncObjIntCtor = null;
            }
            if (asyncObjIntCtor == null) {
                try {
                    asyncConsumerCtor = listenerCls.getDeclaredConstructor(Consumer.class);
                    asyncConsumerCtor.setAccessible(true);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                    asyncConsumerCtor = null;
                }
            }
            createSyncListener = GlassModule.exact(captureCls, "createSyncCaptureListener");
            getBuffer = GlassModule.exact(createSyncListener.getReturnType(), "getBuffer");
            asBitmap = GlassModule.exact(getBuffer.getReturnType(), "asBitmap");
            getHardwareBuffer = GlassModule.exact(getBuffer.getReturnType(), "getHardwareBuffer");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unavailable = true;
            if (!reportedError) {
                reportedError = true;
                XposedBridge.log("NotificationGlass: live screen capture resolve failed");
                XposedBridge.log(error);
            }
        }
    }

    private static final class TargetState {
        long lastDrawnAt;
        WeakReference<Object> viewRoot;
        SurfaceControl exclude;
        boolean attachRegistered;
    }

    private record Frame(Bitmap image, int cropLeft, int cropTop, int cropRight, int cropBottom, long capturedAt) {}
}
