package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XposedBridge;

final class LiveLockBackdrop {
    private static final String THEME_ENGINE =
            "com.oplus.systemui.keyguard.wallpaper.uiengine.KeyguardEngineContainer";
    private static final int FRAME_INTERVAL_MS = 48;
    private static final int THEME_FRAME_INTERVAL_MS = 8;
    private static final int FULL_FRAME_INTERVAL_MS = 75;
    private static final int FRESH_FRAME_MS = 240;
    private static final int TARGET_IDLE_MS = 850;
    private static final float BLUR_DP = 2.25f;
    private static final float THEME_SCALE = 0.5f;
    private static final float FROST_BLUR_DP = 22f;
    private static final float FROST_SCALE = 0.25f;

    private final BooleanSupplier enabled;
    private final BooleanSupplier dozing;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "NotificationGlass wallpaper");
        thread.setDaemon(true);
        return thread;
    });
    private final WeakHashMap<View, Long> targets = new WeakHashMap<>();
    private final Runnable tick = this::capture;
    private final Choreographer.FrameCallback vsyncTick = frameTimeNanos -> {
        vsyncScheduled = false;
        capture();
    };
    private final CaptureSource source = new CaptureSource();
    private final RenderNode node = new RenderNode("NotificationGlass live wallpaper");
    private final RenderNode themeNode = new RenderNode("NotificationGlass live theme");
    private final RenderNode frostNode = new RenderNode("NotificationGlass widget frost");
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final int[] rootPosition = new int[2];
    private final int[] viewPosition = new int[2];
    private final int[] themePosition = new int[2];
    private Frame frame;
    private Frame recorded;
    private Frame frostRecorded;
    private float recordedRadius;
    private float frostRadius = -1f;
    private View root;
    private View theme;
    private Method updateDisplayList;
    private long nextThemeSearch;
    private boolean themeRecorded;
    private boolean themeFrostRecorded;
    private boolean themeReadFailed;
    private long generation;
    private boolean capturePending;
    private boolean tickScheduled;
    private boolean vsyncScheduled;
    private boolean frozenForDoze;

    LiveLockBackdrop(BooleanSupplier enabled) {
        this(enabled, () -> false);
    }

    LiveLockBackdrop(BooleanSupplier enabled, BooleanSupplier dozing) {
        this.enabled = enabled;
        this.dozing = dozing;
        node.setAlpha(.90f);
        themeNode.setAlpha(.90f);
    }

    void freezeForDoze() {
        frozenForDoze = true;
        main.removeCallbacks(tick);
        tickScheduled = false;
        if (vsyncScheduled) {
            Choreographer.getInstance().removeFrameCallback(vsyncTick);
            vsyncScheduled = false;
        }
    }

    void resumeFromDoze() {
        if (!frozenForDoze) {
            return;
        }
        frozenForDoze = false;
        themeRecorded = false;
        themeFrostRecorded = false;
        nextThemeSearch = 0;
        if (root != null && !targets.isEmpty()) {
            schedule(0);
        }
    }

    private boolean isSleeping() {
        return frozenForDoze || dozing.getAsBoolean();
    }

    private boolean isInsideTheme(View owner) {
        if (theme == null) {
            return false;
        }
        for (ViewParent parent = owner.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view == theme) {
                return true;
            }
        }
        return false;
    }

    void stop() {
        frozenForDoze = false;
        if (root == null) {
            return;
        }
        generation++;
        main.removeCallbacks(tick);
        tickScheduled = false;
        if (vsyncScheduled) {
            Choreographer.getInstance().removeFrameCallback(vsyncTick);
            vsyncScheduled = false;
        }
        targets.clear();
        frame = null;
        recorded = null;
        frostRecorded = null;
        frostRadius = -1f;
        root = null;
        theme = null;
        nextThemeSearch = 0;
        themeRecorded = false;
        themeFrostRecorded = false;
        node.discardDisplayList();
        themeNode.discardDisplayList();
        frostNode.discardDisplayList();
        worker.execute(source::reset);
    }

    boolean draw(Canvas canvas, View owner) {
        if (!enabled.getAsBoolean() || !canvas.isHardwareAccelerated() || !owner.isAttachedToWindow()) {
            return false;
        }
        View window = owner.getRootView();
        if (window.getWidth() < 2 || window.getHeight() < 2 || window.getDisplay() == null) {
            return false;
        }
        if (root != window) {
            stop();
            root = window;
        }
        long now = SystemClock.uptimeMillis();
        targets.put(owner, now);
        boolean sleeping = isSleeping();
        if (!sleeping) {
            schedule(0);
        }
        window.getLocationInWindow(rootPosition);
        owner.getLocationInWindow(viewPosition);
        if (sleeping) {
            if (themeRecorded && themeNode.hasDisplayList() && !isInsideTheme(owner)) {
                return drawRecordedThemeNode(canvas, owner);
            }
            if (hasLiveTheme(now)) {
                return drawTheme(canvas, owner);
            }
        } else if (hasLiveTheme(now)) {
            return drawTheme(canvas, owner);
        }
        Frame current = frame;
        if (current == null || (!sleeping && now - current.capturedAt() > FRESH_FRAME_MS)) {
            return false;
        }
        Bitmap image = current.image();
        float radius = BLUR_DP * owner.getResources().getDisplayMetrics().density
                * image.getWidth() / window.getWidth();
        if (recorded != current || recordedRadius != radius) {
            int width = image.getWidth();
            int height = image.getHeight();
            node.setPosition(0, 0, width, height);
            Canvas recording = node.beginRecording(width, height);
            try {
                recording.drawBitmap(image, 0f, 0f, imagePaint);
            } finally {
                node.endRecording();
            }
            node.setRenderEffect(lightBlur(radius));
            recorded = current;
            recordedRadius = radius;
        }
        int save = canvas.save();
        try {
            canvas.translate(rootPosition[0] - viewPosition[0] + owner.getScrollX(),
                    rootPosition[1] - viewPosition[1] + owner.getScrollY());
            canvas.scale((float) window.getWidth() / image.getWidth(),
                    (float) window.getHeight() / image.getHeight());
            canvas.drawRenderNode(node);
        } finally {
            canvas.restoreToCount(save);
        }
        return true;
    }

    boolean drawFrosted(Canvas canvas, View owner) {
        if (!enabled.getAsBoolean() || !canvas.isHardwareAccelerated() || !owner.isAttachedToWindow()) {
            return false;
        }
        View window = owner.getRootView();
        if (window.getWidth() < 2 || window.getHeight() < 2 || window.getDisplay() == null) {
            return false;
        }
        if (root != window) {
            stop();
            root = window;
        }
        long now = SystemClock.uptimeMillis();
        targets.put(owner, now);
        boolean sleeping = isSleeping();
        if (!sleeping) {
            schedule(0);
        }
        window.getLocationInWindow(rootPosition);
        owner.getLocationInWindow(viewPosition);
        float density = owner.getResources().getDisplayMetrics().density;
        if (sleeping) {
            if (themeFrostRecorded && frostNode.hasDisplayList() && !isInsideTheme(owner)) {
                return drawRecordedFrostNode(canvas, owner);
            }
            if (hasLiveTheme(now)) {
                return drawThemeFrosted(canvas, owner, density);
            }
        } else if (hasLiveTheme(now)) {
            return drawThemeFrosted(canvas, owner, density);
        }
        Frame current = frame;
        if (current == null || (!sleeping && now - current.capturedAt() > FRESH_FRAME_MS)) {
            return false;
        }
        Bitmap image = current.image();
        int scaledW = Math.max(2, Math.round(window.getWidth() * FROST_SCALE));
        int scaledH = Math.max(2, Math.round(window.getHeight() * FROST_SCALE));
        float blurPx = Math.max(1f, FROST_BLUR_DP * density * FROST_SCALE);
        if (frostRecorded != current || frostRadius != blurPx) {
            frostNode.setPosition(0, 0, scaledW, scaledH);
            frostNode.setRenderEffect(lightBlur(blurPx));
            Canvas recording = frostNode.beginRecording(scaledW, scaledH);
            try {
                recording.scale((float) scaledW / image.getWidth(), (float) scaledH / image.getHeight());
                recording.drawBitmap(image, 0f, 0f, imagePaint);
            } finally {
                frostNode.endRecording();
            }
            frostRecorded = current;
            frostRadius = blurPx;
        }
        int save = canvas.save();
        try {
            canvas.translate(rootPosition[0] - viewPosition[0] + owner.getScrollX(),
                    rootPosition[1] - viewPosition[1] + owner.getScrollY());
            canvas.scale((float) window.getWidth() / scaledW, (float) window.getHeight() / scaledH);
            canvas.drawRenderNode(frostNode);
        } finally {
            canvas.restoreToCount(save);
        }
        return true;
    }

    private boolean hasLiveTheme(long now) {
        if (theme != null && (!theme.isShown() || !theme.isAttachedToWindow()
                || theme.getAlpha() <= 0.05f
                || theme.getWidth() < 2 || theme.getHeight() < 2)) {
            theme = null;
            themeRecorded = false;
            themeFrostRecorded = false;
            themeNode.discardDisplayList();
            frostNode.discardDisplayList();
            nextThemeSearch = 0;
        }
        if (theme == null && now >= nextThemeSearch) {
            nextThemeSearch = now + 650;
            theme = findLiveTheme(root);
        }
        return theme != null;
    }

    private static View findLiveTheme(View view) {
        if (!view.isShown() || view.getAlpha() <= 0.05f
                || view.getWidth() < 2 || view.getHeight() < 2) {
            return null;
        }
        if (view instanceof ViewGroup group) {
            if (THEME_ENGINE.equals(view.getClass().getName()) && group.getChildCount() > 0) {
                return group;
            }
            for (int index = 0; index < group.getChildCount(); index++) {
                View result = findLiveTheme(group.getChildAt(index));
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private boolean drawTheme(Canvas canvas, View owner) {
        if (themeReadFailed) {
            return false;
        }
        for (ViewParent parent = owner.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view == theme) {
                return false;
            }
        }
        if (!themeRecorded) {
            try {
                if (updateDisplayList == null) {
                    updateDisplayList = GlassModule.exact(View.class, "updateDisplayListIfDirty");
                }
                RenderNode sourceNode = (RenderNode) updateDisplayList.invoke(theme);
                if (sourceNode == null || !sourceNode.hasDisplayList()) {
                    return false;
                }
                theme.getLocationInWindow(themePosition);
                int width = Math.max(2, Math.round(root.getWidth() * THEME_SCALE));
                int height = Math.max(2, Math.round(root.getHeight() * THEME_SCALE));
                themeNode.setPosition(0, 0, width, height);
                themeNode.setRenderEffect(lightBlur(
                        BLUR_DP * owner.getResources().getDisplayMetrics().density * THEME_SCALE));
                Canvas recording = themeNode.beginRecording(width, height);
                try {
                    recording.scale(THEME_SCALE, THEME_SCALE);
                    recording.translate(themePosition[0] - rootPosition[0] - theme.getX(),
                            themePosition[1] - rootPosition[1] - theme.getY());
                    recording.drawRenderNode(sourceNode);
                } finally {
                    themeNode.endRecording();
                }
                themeRecorded = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                themeReadFailed = true;
                XposedBridge.log(error);
                return false;
            }
        }
        return drawRecordedThemeNode(canvas, owner);
    }

    private boolean drawRecordedThemeNode(Canvas canvas, View owner) {
        int save = canvas.save();
        try {
            canvas.translate(rootPosition[0] - viewPosition[0] + owner.getScrollX(),
                    rootPosition[1] - viewPosition[1] + owner.getScrollY());
            canvas.scale(1f / THEME_SCALE, 1f / THEME_SCALE);
            canvas.drawRenderNode(themeNode);
        } finally {
            canvas.restoreToCount(save);
        }
        return true;
    }

    private boolean drawThemeFrosted(Canvas canvas, View owner, float density) {
        if (themeReadFailed) {
            return false;
        }
        for (ViewParent parent = owner.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (view == theme) {
                return false;
            }
        }
        int scaledW = Math.max(2, Math.round(root.getWidth() * FROST_SCALE));
        int scaledH = Math.max(2, Math.round(root.getHeight() * FROST_SCALE));
        if (!themeFrostRecorded) {
            try {
                if (updateDisplayList == null) {
                    updateDisplayList = GlassModule.exact(View.class, "updateDisplayListIfDirty");
                }
                RenderNode sourceNode = (RenderNode) updateDisplayList.invoke(theme);
                if (sourceNode == null || !sourceNode.hasDisplayList()) {
                    return false;
                }
                theme.getLocationInWindow(themePosition);
                float blurPx = Math.max(1f, FROST_BLUR_DP * density * FROST_SCALE);
                frostNode.setPosition(0, 0, scaledW, scaledH);
                if (frostRadius != blurPx) {
                    frostNode.setRenderEffect(lightBlur(blurPx));
                    frostRadius = blurPx;
                }
                Canvas recording = frostNode.beginRecording(scaledW, scaledH);
                try {
                    recording.scale(FROST_SCALE, FROST_SCALE);
                    recording.translate(themePosition[0] - rootPosition[0] - theme.getX(),
                            themePosition[1] - rootPosition[1] - theme.getY());
                    recording.drawRenderNode(sourceNode);
                } finally {
                    frostNode.endRecording();
                }
                frostRecorded = null;
                themeFrostRecorded = true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                themeReadFailed = true;
                XposedBridge.log(error);
                return false;
            }
        }
        return drawRecordedFrostNode(canvas, owner);
    }

    private boolean drawRecordedFrostNode(Canvas canvas, View owner) {
        int scaledW = Math.max(2, Math.round(root.getWidth() * FROST_SCALE));
        int scaledH = Math.max(2, Math.round(root.getHeight() * FROST_SCALE));
        int save = canvas.save();
        try {
            canvas.translate(rootPosition[0] - viewPosition[0] + owner.getScrollX(),
                    rootPosition[1] - viewPosition[1] + owner.getScrollY());
            canvas.scale((float) root.getWidth() / scaledW, (float) root.getHeight() / scaledH);
            canvas.drawRenderNode(frostNode);
        } finally {
            canvas.restoreToCount(save);
        }
        return true;
    }

    private static RenderEffect lightBlur(float radius) {
        return RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
    }

    private void schedule(long delay) {
        if (!capturePending && !tickScheduled && !vsyncScheduled && root != null) {
            tickScheduled = true;
            main.postDelayed(tick, delay);
        }
    }

    private void scheduleVsync() {
        if (!capturePending && !tickScheduled && !vsyncScheduled && root != null) {
            vsyncScheduled = true;
            Choreographer.getInstance().postFrameCallback(vsyncTick);
        }
    }

    private void capture() {
        tickScheduled = false;
        if (isSleeping()) {
            return;
        }
        if (!enabled.getAsBoolean() || root == null || !root.isShown() || root.getDisplay() == null) {
            stop();
            return;
        }
        long now = SystemClock.uptimeMillis();
        Iterator<Map.Entry<View, Long>> entries = targets.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<View, Long> entry = entries.next();
            View view = entry.getKey();
            if (view == null || !view.isShown() || now - entry.getValue() > TARGET_IDLE_MS) {
                entries.remove();
            }
        }
        if (targets.isEmpty()) {
            stop();
            return;
        }
        if (hasLiveTheme(now)) {
            themeRecorded = false;
            themeFrostRecorded = false;
            for (View view : targets.keySet()) {
                view.invalidate();
            }
            scheduleVsync();
            return;
        }
        long request = generation;
        int display = root.getDisplay().getDisplayId();
        int width = root.getWidth();
        int height = root.getHeight();
        capturePending = true;
        worker.execute(() -> {
            Frame sampled = source.capture(display, width, height);
            main.post(() -> {
                capturePending = false;
                if (request != generation) {
                    if (!isSleeping()) {
                        schedule(0);
                    }
                    return;
                }
                Frame previous = frame;
                frame = sampled;
                if (sampled != null || previous != null) {
                    for (View view : targets.keySet()) {
                        view.invalidate();
                    }
                }
                if (isSleeping()) {
                    return;
                }
                long interval = sampled == null ? 180
                        : sampled.reduced() ? FRAME_INTERVAL_MS : FULL_FRAME_INTERVAL_MS;
                schedule(Math.max(0, interval - (SystemClock.uptimeMillis() - now)));
            });
        });
    }

    private record Frame(Bitmap image, long capturedAt, boolean reduced) {}

    private static final class CaptureSource {
        private Object wm;
        private Method screenshotWallpaper;
        private Method mirrorWallpaperSurface;
        private Method captureLayers;
        private Method asBitmap;
        private Method hardwareBuffer;
        private Method release;
        private Object mirror;
        private int mirrorDisplay = -1;
        private int mirrorWidth;
        private int mirrorHeight;
        private boolean triedMirror;
        private boolean verifiedMirror;
        private boolean verifiedScreenshot;
        private boolean unavailable;

        Frame capture(int display, int width, int height) {
            if (unavailable || width < 2 || height < 2) {
                return null;
            }
            try {
                if (wm == null) {
                    resolve();
                }
                if (display != mirrorDisplay || width != mirrorWidth || height != mirrorHeight) {
                    reset();
                    mirrorDisplay = display;
                    mirrorWidth = width;
                    mirrorHeight = height;
                }
                Bitmap reduced = captureMirror(display, width, height);
                if (reduced != null) {
                    return new Frame(reduced, SystemClock.uptimeMillis(), true);
                }
                // The window-manager fallback is scoped to the default display's wallpaper window.
                if (display != 0) {
                    return null;
                }
                Bitmap full = (Bitmap) screenshotWallpaper.invoke(wm);
                if (!sameShape(full, width, height) || !verifiedScreenshot && !hasWallpaperPixels(full)) {
                    return null;
                }
                verifiedScreenshot = true;
                return new Frame(full, SystemClock.uptimeMillis(), false);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                reset();
                unavailable = true;
                XposedBridge.log(error);
                return null;
            }
        }

        private Bitmap captureMirror(int display, int width, int height) {
            if (captureLayers == null || (triedMirror && mirror == null)) {
                return null;
            }
            try {
                if (mirror == null) {
                    triedMirror = true;
                    mirror = mirrorWallpaperSurface.invoke(wm, display);
                }
                Object buffer = mirror == null ? null
                        : captureLayers.invoke(null, mirror, new Rect(0, 0, width, height), .5f);
                Bitmap image = null;
                if (buffer != null) {
                    try (HardwareBuffer handle = (HardwareBuffer) hardwareBuffer.invoke(buffer)) {
                        image = (Bitmap) asBitmap.invoke(buffer);
                    }
                }
                if (sameShape(image, width, height) && (verifiedMirror || hasWallpaperPixels(image))) {
                    verifiedMirror = true;
                    return image;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                // Use the wallpaper window API when the mirror cannot be read.
            }
            releaseMirror();
            return null;
        }

        private void resolve() throws ReflectiveOperationException {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            Method windowManager = GlassModule.exact(global, "getWindowManagerService");
            wm = windowManager.invoke(null);
            if (wm == null) {
                throw new IllegalStateException("Wallpaper window manager unavailable");
            }
            Class<?> service = windowManager.getReturnType();
            screenshotWallpaper = GlassModule.exact(service, "screenshotWallpaper");
            try {
                mirrorWallpaperSurface = GlassModule.exact(service, "mirrorWallpaperSurface", int.class);
                Class<?> control = mirrorWallpaperSurface.getReturnType();
                release = GlassModule.exact(control, "release");
                Class<?> capture = Class.forName("android.window.ScreenCaptureInternal");
                Method layers = GlassModule.exact(capture, "captureLayers", control, Rect.class, float.class);
                asBitmap = GlassModule.exact(layers.getReturnType(), "asBitmap");
                hardwareBuffer = GlassModule.exact(layers.getReturnType(), "getHardwareBuffer");
                captureLayers = layers;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                captureLayers = null;
            }
        }

        private static boolean sameShape(Bitmap image, int width, int height) {
            return image != null && image.getWidth() > 1 && image.getHeight() > 1
                    && Math.abs((float) image.getWidth() / image.getHeight() - (float) width / height) < .04f;
        }

        private static boolean hasWallpaperPixels(Bitmap bitmap) {
            Bitmap readable = bitmap.getConfig() == Bitmap.Config.HARDWARE
                    ? bitmap.copy(Bitmap.Config.ARGB_8888, false) : bitmap;
            if (readable == null) {
                return false;
            }
            try {
                for (int y = 1; y < 4; y++) {
                    for (int x = 1; x < 4; x++) {
                        int pixel = readable.getPixel(x * readable.getWidth() / 4, y * readable.getHeight() / 4);
                        if ((pixel >>> 24) > 16 && (pixel & 0x00ffffff) != 0) {
                            return true;
                        }
                    }
                }
                return false;
            } finally {
                if (readable != bitmap) {
                    readable.recycle();
                }
            }
        }

        void reset() {
            releaseMirror();
            mirrorDisplay = -1;
            triedMirror = false;
            verifiedScreenshot = false;
        }

        private void releaseMirror() {
            if (mirror != null) {
                try {
                    release.invoke(mirror);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                }
            }
            mirror = null;
            verifiedMirror = false;
        }
    }
}
