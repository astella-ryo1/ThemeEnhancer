package io.github.notificationglass;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Display;
import android.view.Surface;
import android.view.View;

import java.util.ArrayList;
import java.util.WeakHashMap;

final class SliderLiquidController extends BroadcastReceiver implements SensorEventListener,
        DisplayManager.DisplayListener, Choreographer.FrameCallback, View.OnAttachStateChangeListener {
    private final ThemeBackgrounds backgrounds;
    private final ArrayList<SliderLiquidState> states = new ArrayList<>();
    private final WeakHashMap<View, Boolean> hidden = new WeakHashMap<>();
    private final SliderLiquidPhysics brightness = new SliderLiquidPhysics();
    private final SliderLiquidPhysics volume = new SliderLiquidPhysics();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Context app;
    private SensorManager sensors;
    private PowerManager power;
    private KeyguardManager keyguard;
    private DisplayManager displays;
    private Choreographer clock;
    private Sensor listening;
    private boolean visible = true, expanded = true, screenOff, running, posted, flat = true;
    private boolean hasBrightness, hasVolume, hasMirror;
    private int rotation;
    private float density, gx, gy;
    private long started, sample, flatSince;

    SliderLiquidController(ThemeBackgrounds theme) {
        backgrounds = theme;
    }

    void gate(int which, boolean value) {
        if (Looper.myLooper() != main.getLooper()) {
            main.post(() -> gate(which, value));
            return;
        }
        if ((which == 0 ? visible : expanded) == value) return;
        if (which == 0) visible = value;
        else expanded = value;
        if (!visible || !expanded) {
            stop();
            brightness.reset();
            volume.reset();
        }
        update();
        invalidateAll();
    }

    void visibility(View view, boolean shown) {
        if (shown) hidden.remove(view);
        else hidden.put(view, Boolean.TRUE);
        SliderLiquidState state = find(view);
        if (state != null) {
            state.aggregated = shown;
            update();
        }
        if (shown && backgrounds.sliderLiquidEffect()) view.invalidate();
    }

    private void observe(View view) {
        if (app != null) return;
        Context context = view.getContext().getApplicationContext();
        power = context.getSystemService(PowerManager.class);
        keyguard = context.getSystemService(KeyguardManager.class);
        sensors = context.getSystemService(SensorManager.class);
        displays = context.getSystemService(DisplayManager.class);
        clock = Choreographer.getInstance();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        displays.registerDisplayListener(this, main);
        try {
            context.registerReceiver(this, filter, null, main, Context.RECEIVER_NOT_EXPORTED);
            app = context;
            screenOff = !power.isInteractive();
        } catch (RuntimeException error) {
            displays.unregisterDisplayListener(this);
            throw error;
        }
    }

    private void release() {
        stop();
        if (app == null) return;
        try { displays.unregisterDisplayListener(this); } catch (RuntimeException ignored) {}
        try { app.unregisterReceiver(this); } catch (RuntimeException ignored) {}
        app = null;
    }

    private SliderLiquidState find(View view) {
        for (int i = states.size() - 1; i >= 0; i--) {
            SliderLiquidState s = states.get(i);
            if (s.view.get() == view) return s;
        }
        return null;
    }

    SliderLiquidState bind(View view, boolean light, boolean mirror, float progress) {
        if (!view.isAttachedToWindow() || hidden.containsKey(view)) return null;
        SliderLiquidState state = find(view);
        SliderLiquidPhysics physics = light ? brightness : volume;
        if (state != null && (state.physics != physics || state.mirror != mirror)) {
            remove(view);
            state = null;
        }
        if (state == null) {
            observe(view);
            state = new SliderLiquidState(view, physics, mirror);
            states.add(state);
            view.addOnAttachStateChangeListener(this);
        }
        update();
        if (!state.active || !running) return null;
        if (!light || mirror || !hasMirror) physics.fill(progress);
        schedule();
        return state;
    }

    void remove(View view) {
        SliderLiquidState state = find(view);
        if (state == null) return;
        state.watch(false);
        states.remove(state);
        view.removeOnAttachStateChangeListener(this);
        update();
    }

    void refresh() {
        if (Looper.myLooper() != main.getLooper()) {
            main.post(this::refresh);
            return;
        }
        release();
        brightness.reset();
        volume.reset();
        for (int i = 0; i < states.size(); i++) {
            View v = states.get(i).view.get();
            if (v != null) {
                states.get(i).watch(false);
                v.removeOnAttachStateChangeListener(this);
                v.invalidate();
            }
        }
        states.clear();
    }

    private void invalidateAll() {
        for (int i = 0; i < states.size(); i++) {
            View view = states.get(i).view.get();
            if (view != null) view.invalidate();
        }
    }

    private void update() {
        try {
            boolean enabled = visible && expanded && !screenOff && app != null
                    && backgrounds.sliderLiquidEffect() && backgrounds.tileLiquidGlass()
                    && power.isInteractive();
            hasBrightness = hasVolume = hasMirror = false;
            View first = null;
            for (int i = states.size() - 1; i >= 0; i--) {
                SliderLiquidState s = states.get(i);
                View v = s.view.get();
                if (v == null) {
                    states.remove(i);
                    continue;
                }
                s.active = enabled && s.exposed();
                s.watch(enabled && s.aggregated && !s.active);
                if (!s.active) continue;
                if (s.physics == brightness) hasBrightness = true;
                else hasVolume = true;
                hasMirror |= s.mirror;
                if (first == null || s.mirror) first = v;
            }
            if (states.isEmpty()) {
                release();
            } else if (first == null) {
                stop();
            } else {
                density = first.getResources().getDisplayMetrics().density;
                rotation = first.getDisplay().getRotation();
                if (!running) {
                    running = true;
                    started = SystemClock.elapsedRealtimeNanos();
                    sample = flatSince = 0;
                    flat = true;
                    if (!listen(Sensor.TYPE_GRAVITY) && !listen(Sensor.TYPE_ACCELEROMETER)) {
                        brightness.tilt(0, 0);
                        volume.tilt(0, 0);
                    }
                }
                schedule();
            }
        } catch (RuntimeException | LinkageError error) {
            stop();
        }
    }

    private boolean listen(int type) {
        if (sensors == null) return false;
        try {
            Sensor sensor = sensors.getDefaultSensor(type, false);
            if (sensor != null && sensors.registerListener(this, sensor, 20_000, 0, main)) {
                listening = sensor;
                return true;
            }
        } catch (RuntimeException ignored) {}
        return false;
    }

    private void stop() {
        running = false;
        if (listening != null) {
            listening = null;
            try { sensors.unregisterListener(this); } catch (RuntimeException ignored) {}
        }
        if (posted) {
            posted = false;
            clock.removeFrameCallback(this);
        }
    }

    private void schedule() {
        if (running && !posted && ((hasBrightness && brightness.awake) || (hasVolume && volume.awake))) {
            clock.postFrameCallback(this);
            posted = true;
        }
    }

    @Override public void doFrame(long time) {
        if (!posted) return;
        boolean light = hasBrightness && brightness.awake;
        boolean sound = hasVolume && volume.awake;
        update();
        posted = false;
        if (!running) return;
        if (light) brightness.step(time, density);
        if (sound) volume.step(time, density);
        for (int i = 0; i < states.size(); i++) {
            SliderLiquidState s = states.get(i);
            View v = s.view.get();
            if (s.active && v != null && (s.physics == brightness ? light : sound)) v.invalidate();
        }
        schedule();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        long now = event.timestamp;
        if (!running || event.sensor != listening || now < started || now <= sample) return;
        update();
        if (!running) return;
        float x = event.values[0], y = event.values[1];
        if (!Float.isFinite(x) || !Float.isFinite(y)) return;
        float k = sample != 0 && event.sensor.getType() == Sensor.TYPE_ACCELEROMETER
                ? (float) Math.exp((sample - now) / 180_000_000.0) : 0;
        sample = now;
        gx = gx * k + x * (1 - k);
        gy = gy * k + y * (1 - k);
        float rho = (float) Math.hypot(gx, gy) / SensorManager.GRAVITY_EARTH;
        if (rho < .12f) flat = true;
        else if (rho > .20f) flat = false;
        float angle = 0, shake = 0;
        if (flat) {
            if (flatSince == 0) flatSince = now;
            if (now - flatSince < 350_000_000L) return;
        } else {
            flatSince = 0;
            angle = (float) switch (rotation) {
                case Surface.ROTATION_90 -> Math.atan2(gy, gx);
                case Surface.ROTATION_180 -> Math.atan2(gx, -gy);
                case Surface.ROTATION_270 -> Math.atan2(-gy, -gx);
                default -> Math.atan2(-gx, gy);
            };
            shake = ((x - gx) * gy - (y - gy) * gx)
                    / (rho * SensorManager.GRAVITY_EARTH * SensorManager.GRAVITY_EARTH);
        }
        if (hasBrightness) brightness.tilt(angle, shake);
        if (hasVolume) volume.tilt(angle, shake);
        schedule();
    }

    @Override public void onReceive(Context context, Intent intent) {
        screenOff = Intent.ACTION_SCREEN_OFF.equals(intent.getAction());
        if (screenOff) {
            stop();
            brightness.reset();
            volume.reset();
        }
        update();
        invalidateAll();
    }

    @Override public void onDisplayChanged(int id) { update(); invalidateAll(); }
    @Override public void onDisplayRemoved(int id) { update(); }
    @Override public void onDisplayAdded(int id) {}
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    @Override public void onViewAttachedToWindow(View view) {}
    @Override public void onViewDetachedFromWindow(View view) { hidden.remove(view); remove(view); }
}
