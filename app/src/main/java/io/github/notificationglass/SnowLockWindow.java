package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class SnowLockWindow {
    private static final String TAG = "ThemeEnhancerSnow";
    private static final String ENGINE = "com.oplus.uiengine.ctrl.EngineKeyguardCtrl";
    private static final Pattern SNOW = Pattern.compile("(?:^|/)snow_4s/img_([1-9][0-9]?)\\.png$");
    private static final Map<Class<?>, Boolean> INSTALLED = new WeakHashMap<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "ThemeEnhancer snow prefetch");
        thread.setDaemon(true);
        return thread;
    });

    private static final List<Runnable> UNLOCK_CLEANUPS = new CopyOnWriteArrayList<>();
    private static volatile boolean keyguardShowing = true;
    private SnowLockWindow() {}

    static void observe(ClassLoader hostLoader, BooleanSupplier enabled) throws ReflectiveOperationException {
        Class<?> state = Class.forName("com.android.systemui.statusbar.policy.KeyguardStateControllerImpl", false, hostLoader);
        Method notifyState = GlassModule.exact(state, "notifyKeyguardState", boolean.class, boolean.class);
        Class<?> host = Class.forName("com.android.keyguard.base.OplusKeyguardCtrl", false, hostLoader);
        Method setPlugin = GlassModule.exact(host, "setEnginePlugin", Object.class);
        XposedBridge.hookMethod(notifyState, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable()) return;
                keyguardShowing = (Boolean) param.args[0];
                if (!keyguardShowing) {
                    releaseWindows();
                }
            }
        });
        XposedBridge.hookMethod(setPlugin, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                releaseWindows();
                Object plugin = param.args[0];
                if (plugin == null) return;
                if (!ENGINE.equals(plugin.getClass().getName())) return;
                try {
                    install(plugin.getClass().getClassLoader(), enabled);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    Log.e(TAG, "engine hooks unavailable", error);
                }
            }
        });
        XposedBridge.log(TAG + ": host observer installed");
    }

    private static synchronized void install(ClassLoader loader, BooleanSupplier enabled) throws ReflectiveOperationException {
        Class<?> manager = Class.forName("variUIEngineProguard.b8.c", false, loader);
        if (INSTALLED.containsKey(manager)) return;
        Class<?> image = Class.forName("com.zplus.engine.lk_view.ImageElementView", false, loader);
        Class<?> item = Class.forName("variUIEngineProguard.b8.g", false, loader);
        Class<?> itemFactory = Class.forName("variUIEngineProguard.b8.h", false, loader);
        Method get = GlassModule.exact(manager, "o", String.class, float.class, int.class);
        Method decode = GlassModule.exact(manager, "l", String.class, float.class);
        Method pause = GlassModule.exact(manager, "y");
        Method resume = GlassModule.exact(manager, "t");
        Class<?> entry = Class.forName("variUIEngineProguard.b8.b", false, loader);
        Method metadata = GlassModule.exact(manager, "q", String.class, float.class, boolean.class);
        Method dimensions = GlassModule.exact(entry, "h", int.class, int.class);
        Method read = GlassModule.exact(entry, "a");
        Method write = GlassModule.exact(entry, "g", Bitmap.class);
        Method release = GlassModule.exact(entry, "e");
        Field scaleField = entry.getDeclaredField("b");
        Field restoreList = manager.getDeclaredField("p");
        Field pixelMap = manager.getDeclaredField("q");
        scaleField.setAccessible(true);
        restoreList.setAccessible(true);
        pixelMap.setAccessible(true);
        release.setAccessible(true);
        Field slots = manager.getDeclaredField("a");
        Field pathField = entry.getDeclaredField("a");
        slots.setAccessible(true);
        pathField.setAccessible(true);
        metadata.setAccessible(true);
        dimensions.setAccessible(true);
        read.setAccessible(true);
        if (!Map.class.isAssignableFrom(slots.getType())
                || !List.class.isAssignableFrom(restoreList.getType())
                || !Map.class.isAssignableFrom(pixelMap.getType())
                || pathField.getType() != String.class || scaleField.getType() != float.class
                || decode.getReturnType() != Bitmap.class || read.getReturnType() != Bitmap.class) {
            throw new NoSuchMethodException("Unsupported snow engine cache layout");
        }
        Map<Bitmap, Integer> ids = Collections.synchronizedMap(new WeakHashMap<>());
        Map<Bitmap, Window> firstFrames = Collections.synchronizedMap(new WeakHashMap<>());
        Method getSource = GlassModule.exact(image, "getSrc");
        Method draw = GlassModule.exact(image, "p", Canvas.class, Bitmap.class, Rect.class, Paint.class);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "draw", Canvas.class));
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(item, "c"));
        for (Constructor<?> constructor : item.getDeclaredConstructors()) {
            GlassModule.deoptimizeIfAvailable(constructor);
        }
        for (Method method : itemFactory.getDeclaredMethods()) {
            if (method.getName().equals("M")) GlassModule.deoptimizeIfAvailable(method);
        }

        Map<Object, Window> windows = new WeakHashMap<>();
        Runnable cleanup = () -> {
            int released = 0;
            synchronized (windows) {
                for (Window window : windows.values()) {
                    released += window.frames.cachedCount();
                    window.disable();
                }
                windows.clear();
                firstFrames.clear();
                ids.clear();
            }
            if (released > 0) XposedBridge.log(TAG + ": release frames=" + released + " window=0");
        };
        ArrayList<XC_MethodHook.Unhook> handles = new ArrayList<>();
        try {
            handles.add(XposedBridge.hookMethod(draw, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) throws Exception {
                    if (param.hasThrowable() || !(param.args[1] instanceof Bitmap bitmap)) return;
                    if (frame((String) getSource.invoke(param.thisObject)) == 0) return;
                    Integer index = ids.remove(bitmap);
                    int frame = index == null ? 0 : index;
                    Window first = firstFrames.remove(bitmap);
                    if (first != null && frame != 0 && keyguardShowing && enabled.getAsBoolean()
                            && first.available()) {
                        try {
                            first.start(frame, bitmap);
                            Object owner = first.owner.get();
                            if (owner != null) {
                                int released = 0;
                                synchronized (owner) {
                                    if (!first.available() || !keyguardShowing || !enabled.getAsBoolean()) return;
                                    Map<?, ?> entries = (Map<?, ?>) slots.get(owner);
                                    for (Object slot : entries.values()) {
                                        String path = (String) pathField.get(slot);
                                        if (frame(path) == 0 || !path.startsWith(first.prefix)
                                                || Float.compare(scaleField.getFloat(slot), first.scale) != 0) continue;
                                        if (read.invoke(slot) instanceof Bitmap) released++;
                                        release.invoke(slot);
                                        ((List<?>) restoreList.get(owner)).remove(slot);
                                        ((Map<?, ?>) pixelMap.get(owner)).remove(slot);
                                    }
                                }
                                XposedBridge.log(TAG + ": nativeRelease count=" + released);
                            }
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            first.disable();
                            Log.e(TAG, "snow startup unavailable", error);
                        }
                    }
                }
            }));
            handles.add(XposedBridge.hookMethod(write, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) throws Exception {
                    String path = (String) pathField.get(param.thisObject);
                    if (!enabled.getAsBoolean() || !keyguardShowing
                            || frame(path) == 0 || !(param.args[0] instanceof Bitmap bitmap)) return;
                    float scale = scaleField.getFloat(param.thisObject);
                    synchronized (windows) {
                        for (Window window : windows.values()) {
                            if (window.started && window.available()
                                    && path.startsWith(window.prefix)
                                    && Float.compare(scale, window.scale) == 0) {
                                dimensions.invoke(param.thisObject, bitmap.getWidth(), bitmap.getHeight());
                                param.setResult(null);
                                return;
                            }
                        }
                    }
                }
            }));
            handles.add(XposedBridge.hookMethod(pause, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    synchronized (windows) {
                        Window window = windows.get(param.thisObject);
                        if (window != null) window.frames.hold();
                    }
                }
            }));
            handles.add(XposedBridge.hookMethod(resume, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    synchronized (windows) {
                        Window window = windows.get(param.thisObject);
                        if (window != null && window.started && window.available()
                                && keyguardShowing && enabled.getAsBoolean()) window.frames.resume();
                    }
                }
            }));
            handles.add(XposedBridge.hookMethod(get, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    String path = (String) param.args[0];
                    int frame = frame(path);
                    if (frame == 0) return;
                    int mode = (Integer) param.args[2];
                    float scale = (Float) param.args[1];
                    if (!enabled.getAsBoolean() || !keyguardShowing || (mode != 1 && mode != 3 && mode != 4)
                            || Float.compare(scale, 4f / 3f) != 0) return;

                    String prefix = path.substring(0, path.lastIndexOf('_') + 1);
                    Window window;
                    synchronized (windows) {
                        window = windows.get(param.thisObject);
                        if (window == null) {
                            window = new Window(param.thisObject, decode, prefix, scale);
                            windows.put(param.thisObject, window);
                        }
                    }
                    if (!window.prefix.equals(prefix) || Float.compare(window.scale, scale) != 0
                            || !window.available()) return;

                    if (!window.started) {
                        if (mode == 4) param.setObjectExtra("snowStartupWindow", window);
                        return;
                    }

                    if (mode == 1 || mode == 3) {
                        try {
                            Object slot = metadata.invoke(param.thisObject, path, scale, true);
                            dimensions.invoke(slot, window.width, window.height);
                            param.setResult(null);
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                            window.disable();
                            Log.e(TAG, "snow metadata unavailable", e);
                        }
                    } else {
                        Bitmap ready = window.frames.request(frame);
                        if (ready != null && !ready.isRecycled()) {
                            param.setResult(ready);
                            return;
                        }

                        try {
                            Bitmap decoded = window.decode(frame);
                            if (decoded != null && !decoded.isRecycled()) {
                                window.frames.remember(frame, decoded);
                                param.setResult(decoded);
                            } else {
                                window.disable();
                            }
                        } catch (Exception error) {
                            window.disable();
                            Log.e(TAG, "window decode failed", error);
                        }
                    }
                }

                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.getResult() instanceof Bitmap bitmap)
                            || bitmap.isRecycled()) return;
                    if (param.getObjectExtra("snowStartupWindow") instanceof Window window
                            && !window.started && window.available()) {
                        ids.put(bitmap, frame((String) param.args[0]));
                        firstFrames.put(bitmap, window);
                    }
                }
            }));
        } catch (RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook handle : handles) handle.unhook();
            throw error;
        }
        UNLOCK_CLEANUPS.add(cleanup);
        INSTALLED.put(manager, true);
        XposedBridge.log(TAG + ": six-frame snow window installed");
    }

    static void releaseWindows() {
        for (Runnable cleanup : UNLOCK_CLEANUPS) cleanup.run();
    }

    private static int frame(String path) {
        if (path == null) return 0;
        Matcher matcher = SNOW.matcher(path);
        if (!matcher.find()) return 0;
        int value = Integer.parseInt(matcher.group(1));
        return value <= SnowFrameWindow.FRAME_COUNT ? value : 0;
    }

    private static final class Window {
        final String prefix;
        final float scale;
        final SnowFrameWindow<Bitmap> frames;
        private final WeakReference<Object> owner;
        private final Method decoder;
        volatile boolean started;
        volatile boolean disabled;
        int width;
        int height;

        synchronized void start(int frame, Bitmap bitmap) {
            if (started || disabled) return;
            width = bitmap.getWidth();
            height = bitmap.getHeight();
            frames.startWith(frame, bitmap);
            started = true;
            XposedBridge.log(TAG + ": windowStart frame=" + frame + " size=" + width + "x" + height);
        }

        Window(Object manager, Method decode, String prefix, float scale) {
            this.prefix = prefix;
            this.scale = scale;
            this.owner = new WeakReference<>(manager);
            this.decoder = decode;
            frames = new SnowFrameWindow<>(WORKER, this::decode);
        }

        boolean available() {
            return !disabled && frames.failure() == null;
        }

        synchronized void disable() {
            disabled = true;
            frames.close();
        }

        Bitmap decode(int frame) throws Exception {
            Object current = owner.get();
            if (current == null) throw new IllegalStateException("Engine released");
            try {
                return (Bitmap) XposedBridge.invokeOriginalMethod(decoder, current,
                        new Object[]{prefix + frame + ".png", scale});
            } catch (Exception error) {
                throw error;
            } catch (Throwable error) {
                throw new IllegalStateException("Snow decode failed", error);
            }
        }
    }
}
