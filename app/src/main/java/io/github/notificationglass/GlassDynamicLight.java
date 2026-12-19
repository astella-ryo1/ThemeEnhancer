package io.github.notificationglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Display;
import android.view.Surface;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

final class GlassDynamicLight {
    static final float DEFAULT_DIR_X = -0.65f;
    static final float DEFAULT_DIR_Y = -0.76f;

    private static final float MAX_TILT_DEG = 18f;
    private static final float DEADZONE_DEG = 0.8f;
    private static final float EMA_TAU_SEC = 0.075f;
    private static final float GYRO_DIR_WEIGHT_X = 1.45f;
    private static final float GYRO_DIR_WEIGHT_Y = 1.05f;
    private static final float TILT_OFFSET_SCALE = 0.48f;
    private static final float TILT_OFFSET_CLAMP = 0.68f;
    private static final float INVALIDATE_EPS = 0.0025f;
    private static final long DIURNAL_CACHE_MS = 10_000L;
    private static final long STALE_DRAW_MS = 1_500L;
    private static final long VISIBILITY_SWEEP_MS = 750L;
    private static final long PANEL_COLLAPSE_RECHECK_MS = 400L;
    private static final double TWILIGHT_HALF_HOURS = 25.0 / 60.0;

    private static final float MOON_TINT_R = 0.88f;
    private static final float MOON_TINT_G = 0.93f;
    private static final float MOON_TINT_B = 1.00f;
    private static final float TWILIGHT_TINT_R = 1.00f;
    private static final float TWILIGHT_TINT_G = 0.85f;
    private static final float TWILIGHT_TINT_B = 0.68f;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    // Keys are weakly held; entries and listeners hold only WeakReference<View>.
    private static final WeakHashMap<View, HostEntry> HOSTS = new WeakHashMap<>();
    private static final Rect VISIBLE_RECT = new Rect();

    private static Context appContext;
    private static SensorManager sensorManager;
    private static PowerManager powerManager;
    private static Choreographer choreographer;
    private static boolean sensorRegistered;
    private static boolean sensorUnavailable;
    private static boolean receiverRegistered;
    private static boolean frameScheduled;
    private static int activeVisibleCount;
    private static int currentRotation = Surface.ROTATION_0;

    private static volatile boolean gyroEnabled;
    private static volatile boolean paused;
    private static volatile boolean modulePaused;
    private static volatile boolean screenOff;
    private static volatile boolean dozing;

    private static boolean hasZeroPoint;
    private static final float[] QUAT_ZERO = new float[4];
    private static final float[] QUAT_CURR = new float[4];
    private static float gravZeroX;
    private static float gravZeroY;
    private static float gravZeroZ;
    private static long lastSensorNs;
    private static long lastSweepMs;

    private static volatile float smoothX;
    private static volatile float smoothY;
    private static volatile float rawTiltXDeg;
    private static volatile float rawTiltYDeg;
    private static float lastInvalidatedX;
    private static float lastInvalidatedY;

    private static volatile long diurnalLastWallMs = Long.MIN_VALUE;
    private static volatile float diurnalDirX = DEFAULT_DIR_X;
    private static volatile float diurnalDirY = DEFAULT_DIR_Y;
    private static volatile float diurnalTintR = 1f;
    private static volatile float diurnalTintG = 1f;
    private static volatile float diurnalTintB = 1f;
    private static volatile float diurnalIntensity = 1f;
    private static volatile String diurnalPhaseLabel = "正午晴光";

    private static final Runnable RECONCILE_TASK = GlassDynamicLight::reconcileOnMain;

    private static final BroadcastReceiver SCREEN_RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                screenOff = true;
                stopSensorAndFrame();
            } else if (Intent.ACTION_SCREEN_ON.equals(action)
                    || Intent.ACTION_USER_PRESENT.equals(action)) {
                screenOff = false;
                reconcileOnMain();
            }
        }
    };

    private static final Choreographer.FrameCallback FRAME_CALLBACK = frameTimeNanos -> {
        frameScheduled = false;
        if (!sensorRegistered || !gyroEnabled || paused || modulePaused || screenOff || dozing) {
            return;
        }
        lastInvalidatedX = smoothX;
        lastInvalidatedY = smoothY;
        long now = SystemClock.uptimeMillis();
        List<View> toInvalidate = collectActiveViews(now);
        if (toInvalidate.isEmpty()) {
            stopSensorAndFrame();
            return;
        }
        for (int i = 0; i < toInvalidate.size(); i++) {
            View v = toInvalidate.get(i);
            HostEntry entry = HOSTS.get(v);
            if (entry != null && entry.pendingInvalidateSinceMs == 0L) {
                entry.pendingInvalidateSinceMs = now;
            }
            v.invalidate();
        }
    };

    private static final SensorEventListener SENSOR_LISTENER = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (!sensorRegistered || event == null || event.sensor == null || event.values == null) {
                return;
            }
            long nowMs = SystemClock.uptimeMillis();
            if (nowMs - lastSweepMs >= VISIBILITY_SWEEP_MS) {
                lastSweepMs = nowMs;
                reconcileOnMain();
                if (!sensorRegistered) {
                    return;
                }
            }
            int type = event.sensor.getType();
            if (type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
                handleRotationVector(event.values, event.timestamp);
            } else if (type == Sensor.TYPE_GRAVITY) {
                handleGravity(event.values, event.timestamp);
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private GlassDynamicLight() {
    }

    static final class Sample {
        float lightDirX = DEFAULT_DIR_X;
        float lightDirY = DEFAULT_DIR_Y;
        float tintR = 1f;
        float tintG = 1f;
        float tintB = 1f;
        float intensity = 1f;
        float tiltOffsetX;
        float tiltOffsetY;
        float dynamicAmount;
    }

    private static final class HostEntry {
        final WeakReference<View> viewRef;
        WeakReference<ViewTreeObserver> vtoRef;
        View.OnAttachStateChangeListener attachListener;
        ViewTreeObserver.OnWindowFocusChangeListener focusListener;
        long lastDrawMs;
        long pendingInvalidateSinceMs;
        boolean previewHost;

        HostEntry(View view) {
            this.viewRef = new WeakReference<>(view);
        }
    }

    static int activeHostCount() {
        return activeVisibleCount;
    }

    static void sample(MaterialParams params, Sample out) {
        if (out == null) {
            return;
        }
        MaterialParams mp = params != null ? params : MaterialParams.current();
        if (mp == null || !mp.hasDynamicGlassLight()) {
            out.lightDirX = DEFAULT_DIR_X;
            out.lightDirY = DEFAULT_DIR_Y;
            out.tintR = 1f;
            out.tintG = 1f;
            out.tintB = 1f;
            out.intensity = 1f;
            out.tiltOffsetX = 0f;
            out.tiltOffsetY = 0f;
            out.dynamicAmount = 0f;
            return;
        }
        out.dynamicAmount = 1f;

        float baseX;
        float baseY;
        if (mp.isGlassDiurnalLightEnabled()) {
            ensureDiurnalFresh(false);
            baseX = diurnalDirX;
            baseY = diurnalDirY;
            out.tintR = diurnalTintR;
            out.tintG = diurnalTintG;
            out.tintB = diurnalTintB;
            out.intensity = diurnalIntensity;
        } else {
            baseX = DEFAULT_DIR_X;
            baseY = DEFAULT_DIR_Y;
            out.tintR = 1f;
            out.tintG = 1f;
            out.tintB = 1f;
            out.intensity = 1f;
        }

        if (mp.isGlassGyroEnabled() && !paused && !modulePaused && !screenOff && !dozing) {
            float sens = mp.glassGyroSensitivity() / 100f;
            float sx = smoothX;
            float sy = smoothY;
            float cx = baseX + sx * GYRO_DIR_WEIGHT_X * sens;
            float cy = baseY + sy * GYRO_DIR_WEIGHT_Y * sens;
            float len = (float) Math.hypot(cx, cy);
            if (len > 0.05f) {
                out.lightDirX = cx / len;
                out.lightDirY = cy / len;
            } else {
                out.lightDirX = baseX;
                out.lightDirY = baseY;
            }
            out.tiltOffsetX = clamp(sx * TILT_OFFSET_SCALE * sens, -TILT_OFFSET_CLAMP, TILT_OFFSET_CLAMP);
            out.tiltOffsetY = clamp(sy * TILT_OFFSET_SCALE * sens, -TILT_OFFSET_CLAMP, TILT_OFFSET_CLAMP);
        } else {
            out.lightDirX = baseX;
            out.lightDirY = baseY;
            out.tiltOffsetX = 0f;
            out.tiltOffsetY = 0f;
        }
    }

    static void refreshDiurnal() {
        ensureDiurnalFresh(true);
    }

    static String diurnalPhaseLabel() {
        ensureDiurnalFresh(false);
        return diurnalPhaseLabel;
    }

    static String previewStatusText(MaterialParams params) {
        MaterialParams mp = params != null ? params : MaterialParams.current();
        if (mp == null || !mp.hasDynamicGlassLight()) {
            return "";
        }
        boolean diurnal = mp.isGlassDiurnalLightEnabled();
        boolean gyro = mp.isGlassGyroEnabled();
        if (diurnal) {
            ensureDiurnalFresh(false);
        }
        if (diurnal && gyro) {
            String gyroPart = formatGyroShortStatus();
            return diurnalPhaseLabel + " " + String.format(Locale.US, "%.2fx", diurnalIntensity)
                    + " · " + gyroPart;
        }
        if (diurnal) {
            return "自然光：" + diurnalPhaseLabel + " ("
                    + String.format(Locale.US, "%.2fx", diurnalIntensity) + ")";
        }
        return "陀螺仪流光：" + formatGyroDetailedStatus();
    }

    private static String formatGyroShortStatus() {
        if (sensorUnavailable) {
            return "无传感器";
        }
        if (!sensorRegistered) {
            return "陀螺仪待机";
        }
        int dx = Math.round(rawTiltXDeg);
        int dy = Math.round(rawTiltYDeg);
        if (Math.abs(rawTiltXDeg) < DEADZONE_DEG && Math.abs(rawTiltYDeg) < DEADZONE_DEG) {
            return "陀螺仪已居中";
        }
        return String.format(Locale.US, "倾角 %+d°/%+d°", dx, dy);
    }

    private static String formatGyroDetailedStatus() {
        if (sensorUnavailable) {
            return "设备无可用传感器";
        }
        if (!sensorRegistered) {
            return "待机中";
        }
        if (Math.abs(rawTiltXDeg) < DEADZONE_DEG && Math.abs(rawTiltYDeg) < DEADZONE_DEG) {
            return "已居中（倾斜手机预览）";
        }
        return String.format(Locale.US, "倾斜 %+d° / %+d°",
                Math.round(rawTiltXDeg), Math.round(rawTiltYDeg));
    }

    static void onHostDraw(View host, MaterialParams params) {
        if (host == null || !host.isAttachedToWindow()) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return;
        }
        captureContext(host.getContext());
        HostEntry entry = registerHostLocked(host, false);
        entry.lastDrawMs = SystemClock.uptimeMillis();
        entry.pendingInvalidateSinceMs = 0L;

        MaterialParams mp = params != null ? params : MaterialParams.current();
        boolean nextGyro = mp != null && mp.isGlassGyroEnabled();
        boolean gyroChanged = nextGyro != gyroEnabled;
        gyroEnabled = nextGyro;
        if (gyroChanged || (nextGyro && !sensorRegistered && !paused && !modulePaused && !screenOff && !dozing)) {
            reconcileOnMain();
        } else if (!nextGyro && sensorRegistered) {
            stopSensorAndFrame();
        }
    }

    static void onHostDetached(View host) {
        if (host == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            WeakReference<View> ref = new WeakReference<>(host);
            MAIN.post(() -> {
                View v = ref.get();
                if (v != null) {
                    onHostDetached(v);
                }
            });
            return;
        }
        removeHost(host);
        reconcileOnMain();
    }

    static void setPreviewHost(View host, boolean active) {
        if (host == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            WeakReference<View> ref = new WeakReference<>(host);
            MAIN.post(() -> {
                View v = ref.get();
                if (v != null) {
                    setPreviewHost(v, active);
                }
            });
            return;
        }
        if (active) {
            captureContext(host.getContext());
            HostEntry entry = registerHostLocked(host, true);
            entry.previewHost = true;
            entry.lastDrawMs = SystemClock.uptimeMillis();
            entry.pendingInvalidateSinceMs = 0L;
            ensureDiurnalFresh(true);
            reconcileOnMain();
        } else {
            removeHost(host);
            reconcileOnMain();
        }
    }

    static void onMaterialParamsChanged(Context context, MaterialParams params) {
        if (context != null) {
            captureContext(context);
        }
        MaterialParams mp = params != null ? params : MaterialParams.current();
        boolean nextGyro = mp != null && mp.isGlassGyroEnabled();
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> onMaterialParamsChangedOnMain(nextGyro, mp != null && mp.isGlassDiurnalLightEnabled()));
            return;
        }
        onMaterialParamsChangedOnMain(nextGyro, mp != null && mp.isGlassDiurnalLightEnabled());
    }

    private static void onMaterialParamsChangedOnMain(boolean nextGyro, boolean nextDiurnal) {
        gyroEnabled = nextGyro;
        if (nextDiurnal) {
            ensureDiurnalFresh(true);
        }
        if (!nextGyro) {
            stopSensorAndFrame();
            resetTiltState();
        }
        reconcileOnMain();
        invalidateTrackedHosts();
    }

    static void setPaused(boolean value) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> setPaused(value));
            return;
        }
        if (paused == value) {
            return;
        }
        paused = value;
        if (value) {
            stopSensorAndFrame();
            resetTiltState();
        } else {
            ensureDiurnalFresh(true);
            reconcileOnMain();
        }
    }

    static void setModulePaused(boolean value) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> setModulePaused(value));
            return;
        }
        if (modulePaused == value) {
            return;
        }
        modulePaused = value;
        if (value) {
            stopSensorAndFrame();
            resetTiltState();
        } else {
            reconcileOnMain();
        }
    }

    static void setScreenOff(boolean off) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> setScreenOff(off));
            return;
        }
        if (screenOff == off) {
            return;
        }
        screenOff = off;
        if (off) {
            stopSensorAndFrame();
            resetTiltState();
        } else {
            reconcileOnMain();
        }
    }

    static void setDozing(boolean value) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> setDozing(value));
            return;
        }
        if (dozing == value) {
            return;
        }
        dozing = value;
        if (value) {
            stopSensorAndFrame();
            resetTiltState();
        } else {
            reconcileOnMain();
        }
    }

    static void onPanelCollapsed() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(GlassDynamicLight::onPanelCollapsed);
            return;
        }
        reconcileOnMain();
        MAIN.removeCallbacks(RECONCILE_TASK);
        MAIN.postDelayed(RECONCILE_TASK, PANEL_COLLAPSE_RECHECK_MS);
    }

    static void onPanelExpanded() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(GlassDynamicLight::onPanelExpanded);
            return;
        }
        MAIN.removeCallbacks(RECONCILE_TASK);
        reconcileOnMain();
    }

    private static void captureContext(Context context) {
        if (appContext != null || context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        appContext = app != null ? app : context;
        try {
            sensorManager = appContext.getSystemService(SensorManager.class);
            powerManager = appContext.getSystemService(PowerManager.class);
        } catch (RuntimeException ignored) {
        }
    }

    private static HostEntry registerHostLocked(View host, boolean previewHost) {
        HostEntry existing = HOSTS.get(host);
        if (existing != null) {
            if (previewHost) {
                existing.previewHost = true;
            }
            return existing;
        }
        HostEntry entry = new HostEntry(host);
        entry.previewHost = previewHost;
        WeakReference<View> hostRef = entry.viewRef;
        View.OnAttachStateChangeListener attach = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                HostEntry tracked = HOSTS.get(v);
                if (tracked != null && tracked.focusListener != null) {
                    ViewTreeObserver prev = tracked.vtoRef != null ? tracked.vtoRef.get() : null;
                    if (prev == null || !prev.isAlive()) {
                        ViewTreeObserver next = v.getViewTreeObserver();
                        if (next != null && next.isAlive()) {
                            next.addOnWindowFocusChangeListener(tracked.focusListener);
                            tracked.vtoRef = new WeakReference<>(next);
                        }
                    }
                }
                reconcileOnMain();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                removeHost(v);
                reconcileOnMain();
            }
        };
        ViewTreeObserver.OnWindowFocusChangeListener focus = hasFocus -> {
            View v = hostRef.get();
            if (v == null || !v.isAttachedToWindow()) {
                if (v != null) {
                    removeHost(v);
                }
            }
            reconcileOnMain();
        };
        entry.attachListener = attach;
        entry.focusListener = focus;
        host.addOnAttachStateChangeListener(attach);
        ViewTreeObserver vto = host.getViewTreeObserver();
        if (vto != null && vto.isAlive()) {
            vto.addOnWindowFocusChangeListener(focus);
            entry.vtoRef = new WeakReference<>(vto);
        }
        HOSTS.put(host, entry);
        return entry;
    }

    private static void removeHost(View host) {
        HostEntry entry = HOSTS.remove(host);
        if (entry == null) {
            return;
        }
        detachListeners(host, entry);
    }

    private static void detachListeners(View host, HostEntry entry) {
        if (host != null && entry.attachListener != null) {
            try {
                host.removeOnAttachStateChangeListener(entry.attachListener);
            } catch (RuntimeException ignored) {
            }
        }
        if (entry.focusListener != null) {
            ViewTreeObserver trackedVto = entry.vtoRef != null ? entry.vtoRef.get() : null;
            if (trackedVto != null && trackedVto.isAlive()) {
                try {
                    trackedVto.removeOnWindowFocusChangeListener(entry.focusListener);
                } catch (RuntimeException ignored) {
                }
            }
            if (host != null) {
                ViewTreeObserver currentVto = host.getViewTreeObserver();
                if (currentVto != null && currentVto.isAlive() && currentVto != trackedVto) {
                    try {
                        currentVto.removeOnWindowFocusChangeListener(entry.focusListener);
                    } catch (RuntimeException ignored) {
                    }
                }
            }
        }
        entry.attachListener = null;
        entry.focusListener = null;
        entry.vtoRef = null;
    }

    private static List<View> collectActiveViews(long nowUptime) {
        List<View> active = new ArrayList<>();
        Iterator<Map.Entry<View, HostEntry>> it = HOSTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<View, HostEntry> pair = it.next();
            View v = pair.getKey();
            HostEntry entry = pair.getValue();
            if (v == null || entry == null) {
                it.remove();
                continue;
            }
            if (!v.isAttachedToWindow()) {
                if (!entry.previewHost) {
                    detachListeners(v, entry);
                    it.remove();
                }
                continue;
            }
            if (isHostActive(v, entry, nowUptime)) {
                active.add(v);
            }
        }
        activeVisibleCount = active.size();
        return active;
    }

    private static boolean isHostActive(View view, HostEntry entry, long nowUptime) {
        if (view.getWindowVisibility() != View.VISIBLE) {
            return false;
        }
        if (!isShownWithAlpha(view)) {
            return false;
        }
        if (!entry.previewHost) {
            if (view.getWidth() <= 0 || view.getHeight() <= 0) {
                return false;
            }
            if (!view.getGlobalVisibleRect(VISIBLE_RECT)) {
                return false;
            }
            if (entry.pendingInvalidateSinceMs > 0L
                    && (nowUptime - entry.pendingInvalidateSinceMs) > STALE_DRAW_MS) {
                return false;
            }
        }
        return true;
    }

    private static boolean isShownWithAlpha(View view) {
        View cur = view;
        while (cur != null) {
            if (cur.getVisibility() != View.VISIBLE || cur.getAlpha() <= 0.01f) {
                return false;
            }
            ViewParent parent = cur.getParent();
            cur = parent instanceof View parentView ? parentView : null;
        }
        return true;
    }

    private static void reconcileOnMain() {
        long now = SystemClock.uptimeMillis();
        List<View> active = collectActiveViews(now);
        boolean interactive;
        if (receiverRegistered) {
            interactive = !screenOff;
        } else {
            interactive = isInteractive();
            if (powerManager != null) {
                screenOff = !interactive;
            }
        }
        boolean shouldRun = gyroEnabled
                && !paused
                && !modulePaused
                && !screenOff
                && !dozing
                && interactive
                && !active.isEmpty();

        if (!shouldRun) {
            stopSensorAndFrame();
            if (!gyroEnabled || HOSTS.isEmpty()) {
                unregisterScreenReceiver();
            }
            return;
        }

        Display display = active.get(0).getDisplay();
        int rotation = display != null ? display.getRotation() : Surface.ROTATION_0;
        if (rotation != currentRotation) {
            currentRotation = rotation;
            hasZeroPoint = false;
        }

        registerScreenReceiver();
        if (!sensorRegistered && !sensorUnavailable) {
            startSensor();
        }
    }

    private static boolean isInteractive() {
        if (powerManager == null) {
            return true;
        }
        try {
            return powerManager.isInteractive();
        } catch (RuntimeException ignored) {
            return true;
        }
    }

    private static void registerScreenReceiver() {
        if (receiverRegistered || appContext == null) {
            return;
        }
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            appContext.registerReceiver(SCREEN_RECEIVER, filter, null, MAIN, Context.RECEIVER_NOT_EXPORTED);
            receiverRegistered = true;
            if (powerManager != null && !powerManager.isInteractive()) {
                screenOff = true;
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static void unregisterScreenReceiver() {
        if (!receiverRegistered || appContext == null) {
            return;
        }
        receiverRegistered = false;
        try {
            appContext.unregisterReceiver(SCREEN_RECEIVER);
        } catch (RuntimeException ignored) {
        }
    }

    private static void startSensor() {
        if (sensorRegistered || sensorManager == null) {
            return;
        }
        try {
            Sensor chosen = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (chosen == null) {
                chosen = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
            }
            if (chosen == null) {
                sensorUnavailable = true;
                return;
            }
            sensorUnavailable = false;
            hasZeroPoint = false;
            lastSensorNs = 0L;
            lastSweepMs = SystemClock.uptimeMillis();
            if (choreographer == null) {
                choreographer = Choreographer.getInstance();
            }
            boolean registered = sensorManager.registerListener(
                    SENSOR_LISTENER, chosen, SensorManager.SENSOR_DELAY_UI, MAIN);
            if (registered) {
                sensorRegistered = true;
                scheduleFrame();
            } else {
                sensorUnavailable = true;
            }
        } catch (RuntimeException ignored) {
            sensorUnavailable = true;
            stopSensorAndFrame();
        }
    }

    private static void stopSensorAndFrame() {
        if (sensorRegistered) {
            sensorRegistered = false;
            if (sensorManager != null) {
                try {
                    sensorManager.unregisterListener(SENSOR_LISTENER);
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (frameScheduled) {
            frameScheduled = false;
            if (choreographer != null) {
                try {
                    choreographer.removeFrameCallback(FRAME_CALLBACK);
                } catch (RuntimeException ignored) {
                }
            }
        }
        hasZeroPoint = false;
        lastSensorNs = 0L;
    }

    private static void resetTiltState() {
        smoothX = 0f;
        smoothY = 0f;
        rawTiltXDeg = 0f;
        rawTiltYDeg = 0f;
        lastInvalidatedX = 0f;
        lastInvalidatedY = 0f;
    }

    private static void invalidateTrackedHosts() {
        for (View v : new ArrayList<>(HOSTS.keySet())) {
            if (v != null && v.isAttachedToWindow() && v.getWindowVisibility() == View.VISIBLE) {
                v.invalidate();
            }
        }
    }

    private static void scheduleFrame() {
        if (frameScheduled || !sensorRegistered) {
            return;
        }
        if (choreographer == null) {
            choreographer = Choreographer.getInstance();
        }
        frameScheduled = true;
        choreographer.postFrameCallback(FRAME_CALLBACK);
    }

    private static void handleRotationVector(float[] values, long timestampNs) {
        if (values.length < 3) {
            return;
        }
        SensorManager.getQuaternionFromVector(QUAT_CURR, values);
        float norm = (float) Math.sqrt(
                QUAT_CURR[0] * QUAT_CURR[0]
                        + QUAT_CURR[1] * QUAT_CURR[1]
                        + QUAT_CURR[2] * QUAT_CURR[2]
                        + QUAT_CURR[3] * QUAT_CURR[3]);
        if (norm < 1e-5f) {
            return;
        }
        QUAT_CURR[0] /= norm;
        QUAT_CURR[1] /= norm;
        QUAT_CURR[2] /= norm;
        QUAT_CURR[3] /= norm;

        if (!hasZeroPoint) {
            System.arraycopy(QUAT_CURR, 0, QUAT_ZERO, 0, 4);
            hasZeroPoint = true;
            lastSensorNs = timestampNs;
            return;
        }

        // Relative rotation qRel = conjugate(qZero) * qCurr in the device's local frame,
        // avoiding gimbal lock regardless of sitting, flat, or lying posture.
        float w0 = QUAT_ZERO[0];
        float x0 = -QUAT_ZERO[1];
        float y0 = -QUAT_ZERO[2];
        float z0 = -QUAT_ZERO[3];
        float w1 = QUAT_CURR[0];
        float x1 = QUAT_CURR[1];
        float y1 = QUAT_CURR[2];
        float z1 = QUAT_CURR[3];

        float rw = w0 * w1 - x0 * x1 - y0 * y1 - z0 * z1;
        float rx = w0 * x1 + x0 * w1 + y0 * z1 - z0 * y1;
        float ry = w0 * y1 - x0 * z1 + y0 * w1 + z0 * x1;
        float rz = w0 * z1 + x0 * y1 - y0 * x1 + z0 * w1;
        if (rw < 0f) {
            rw = -rw;
            rx = -rx;
            ry = -ry;
            rz = -rz;
        }

        float sinHalf = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        float pitchRad = 0f;
        float rollRad = 0f;
        if (sinHalf > 1e-5f) {
            float angle = (float) (2.0 * Math.atan2(sinHalf, rw));
            pitchRad = angle * (rx / sinHalf);
            rollRad = angle * (ry / sinHalf);
        }
        applyTiltAngles(rollRad, pitchRad, timestampNs);
    }

    private static void handleGravity(float[] values, long timestampNs) {
        if (values.length < 3) {
            return;
        }
        float gx = values[0];
        float gy = values[1];
        float gz = values[2];
        float norm = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
        if (norm < 1e-4f) {
            return;
        }
        gx /= norm;
        gy /= norm;
        gz /= norm;

        if (!hasZeroPoint) {
            gravZeroX = gx;
            gravZeroY = gy;
            gravZeroZ = gz;
            hasZeroPoint = true;
            lastSensorNs = timestampNs;
            return;
        }

        // Cross product g x g0 gives device-local rotation axis scaled by sin(angle).
        float cx = gy * gravZeroZ - gz * gravZeroY;
        float cy = gz * gravZeroX - gx * gravZeroZ;
        float cz = gx * gravZeroY - gy * gravZeroX;
        float sinA = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        float cosA = clamp(gx * gravZeroX + gy * gravZeroY + gz * gravZeroZ, -1f, 1f);
        float pitchRad = 0f;
        float rollRad = 0f;
        if (sinA > 1e-5f) {
            float angle = (float) Math.atan2(sinA, cosA);
            pitchRad = angle * (cx / sinA);
            rollRad = angle * (cy / sinA);
        }
        applyTiltAngles(rollRad, pitchRad, timestampNs);
    }

    private static void applyTiltAngles(float rollRad, float pitchRad, long timestampNs) {
        float screenRoll;
        float screenPitch;
        switch (currentRotation) {
            case Surface.ROTATION_90 -> {
                screenRoll = pitchRad;
                screenPitch = -rollRad;
            }
            case Surface.ROTATION_180 -> {
                screenRoll = -rollRad;
                screenPitch = -pitchRad;
            }
            case Surface.ROTATION_270 -> {
                screenRoll = -pitchRad;
                screenPitch = rollRad;
            }
            default -> {
                screenRoll = rollRad;
                screenPitch = pitchRad;
            }
        }

        float tiltX = clamp((float) Math.toDegrees(-screenRoll), -MAX_TILT_DEG, MAX_TILT_DEG);
        float tiltY = clamp((float) Math.toDegrees(screenPitch), -MAX_TILT_DEG, MAX_TILT_DEG);
        rawTiltXDeg = tiltX;
        rawTiltYDeg = tiltY;

        float targetX = applyDeadzone(tiltX);
        float targetY = applyDeadzone(tiltY);

        float alpha = 0.22f;
        if (lastSensorNs > 0L && timestampNs > lastSensorNs) {
            float dtSec = clamp((timestampNs - lastSensorNs) * 1e-9f, 0.004f, 0.15f);
            alpha = (float) (1.0 - Math.exp(-dtSec / EMA_TAU_SEC));
        }
        lastSensorNs = timestampNs;

        float nextX = smoothX + (targetX - smoothX) * alpha;
        float nextY = smoothY + (targetY - smoothY) * alpha;
        if (targetX == 0f && Math.abs(nextX) < 0.002f) {
            nextX = 0f;
        }
        if (targetY == 0f && Math.abs(nextY) < 0.002f) {
            nextY = 0f;
        }
        smoothX = nextX;
        smoothY = nextY;

        if (Math.abs(nextX - lastInvalidatedX) > INVALIDATE_EPS
                || Math.abs(nextY - lastInvalidatedY) > INVALIDATE_EPS) {
            scheduleFrame();
        }
    }

    private static float applyDeadzone(float deg) {
        float abs = Math.abs(deg);
        if (abs <= DEADZONE_DEG) {
            return 0f;
        }
        float normalized = (abs - DEADZONE_DEG) / (MAX_TILT_DEG - DEADZONE_DEG);
        return Math.copySign(clamp(normalized, 0f, 1f), deg);
    }

    private static void ensureDiurnalFresh(boolean force) {
        long nowWall = System.currentTimeMillis();
        if (!force && diurnalLastWallMs != Long.MIN_VALUE
                && Math.abs(nowWall - diurnalLastWallMs) < DIURNAL_CACHE_MS) {
            return;
        }
        diurnalLastWallMs = nowWall;

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowWall);
        int doy = cal.get(Calendar.DAY_OF_YEAR);
        double hour = cal.get(Calendar.HOUR_OF_DAY)
                + cal.get(Calendar.MINUTE) / 60.0
                + cal.get(Calendar.SECOND) / 3600.0;

        // Seasonal mid-latitude sunrise/sunset curve with zero GPS/network/permissions.
        double season = Math.sin(2.0 * Math.PI * (doy - 81) / 365.0);
        double sunrise = 6.0 - 0.95 * season;
        double sunset = 18.2 + 1.05 * season;
        double solarNoon = 0.5 * (sunrise + sunset);

        double dawnStart = sunrise - TWILIGHT_HALF_HOURS;
        double dawnEnd = sunrise + TWILIGHT_HALF_HOURS;
        double duskStart = sunset - TWILIGHT_HALF_HOURS;
        double duskEnd = sunset + TWILIGHT_HALF_HOURS;

        double dayFrac = clampDouble((hour - sunrise) / Math.max(sunset - sunrise, 1.0), 0.0, 1.0);
        // Sun arcs smoothly top-right (36deg) -> top (90deg) -> top-left (144deg).
        double sunTheta = Math.toRadians(36.0 + 108.0 * dayFrac);
        float sunX = (float) Math.cos(sunTheta);
        float sunY = (float) -Math.sin(sunTheta);
        float noonFactor = (float) Math.sin(dayFrac * Math.PI);

        float dayTintR = 1.00f;
        float dayTintG = lerp(0.965f, 0.995f, noonFactor);
        float dayTintB = lerp(0.915f, 1.00f, noonFactor);
        float dayIntensity = 1.00f + 0.12f * noonFactor;

        double nightDuration = (24.0 - duskEnd) + dawnStart;
        double nightElapsed;
        if (hour >= duskEnd) {
            nightElapsed = hour - duskEnd;
        } else if (hour <= dawnStart) {
            nightElapsed = (24.0 - duskEnd) + hour;
        } else {
            nightElapsed = hour < solarNoon ? nightDuration : 0.0;
        }
        double nightFrac = clampDouble(nightElapsed / Math.max(nightDuration, 1.0), 0.0, 1.0);
        float moonX = (float) (0.16 * Math.cos(nightFrac * Math.PI));
        float moonY = -0.987f;
        float moonLen = (float) Math.hypot(moonX, moonY);
        moonX /= moonLen;
        moonY /= moonLen;
        float nightIntensity = 0.58f + 0.10f * (float) Math.sin(nightFrac * Math.PI);

        float dayWeight;
        float twilightWeight;
        String phase;
        if (hour >= dawnStart && hour <= dawnEnd) {
            float u = (float) ((hour - dawnStart) / (2.0 * TWILIGHT_HALF_HOURS));
            dayWeight = smoothstep(u);
            twilightWeight = (float) Math.sin(u * Math.PI);
            phase = "晨曦微光";
        } else if (hour > dawnEnd && hour < duskStart) {
            dayWeight = 1f;
            twilightWeight = 0f;
            if (hour < solarNoon - 1.5) {
                phase = "清晨日光";
            } else if (hour <= solarNoon + 1.5) {
                phase = "正午晴光";
            } else {
                phase = "午后斜阳";
            }
        } else if (hour >= duskStart && hour <= duskEnd) {
            float u = (float) ((hour - duskStart) / (2.0 * TWILIGHT_HALF_HOURS));
            dayWeight = 1f - smoothstep(u);
            twilightWeight = (float) Math.sin(u * Math.PI);
            phase = "黄昏暮光";
        } else {
            dayWeight = 0f;
            twilightWeight = 0f;
            phase = "夜间月光";
        }

        float dirX = lerp(moonX, sunX, dayWeight);
        float dirY = lerp(moonY, sunY, dayWeight);
        float dirLen = (float) Math.hypot(dirX, dirY);
        if (dirLen > 1e-4f) {
            dirX /= dirLen;
            dirY /= dirLen;
        } else {
            dirX = 0f;
            dirY = -1f;
        }

        float baseR = lerp(MOON_TINT_R, dayTintR, dayWeight);
        float baseG = lerp(MOON_TINT_G, dayTintG, dayWeight);
        float baseB = lerp(MOON_TINT_B, dayTintB, dayWeight);
        float twBlend = twilightWeight * 0.75f;

        diurnalDirX = dirX;
        diurnalDirY = dirY;
        diurnalTintR = lerp(baseR, TWILIGHT_TINT_R, twBlend);
        diurnalTintG = lerp(baseG, TWILIGHT_TINT_G, twBlend);
        diurnalTintB = lerp(baseB, TWILIGHT_TINT_B, twBlend);
        diurnalIntensity = lerp(nightIntensity, dayIntensity, dayWeight) + 0.06f * twilightWeight;
        diurnalPhaseLabel = phase;
    }

    private static float smoothstep(float t) {
        float x = clamp(t, 0f, 1f);
        return x * x * (3f - 2f * x);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
