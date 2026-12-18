package io.github.notificationglass;

import android.app.Activity;
import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class ScreenCaptureUnlock {
    private static final String ANDROID_PACKAGE = "android";
    private static final String SCREEN_RECORDER_PACKAGE = "com.oplus.screenrecorder";
    private static final long CACHE_MS = 500L;
    private static final int SURFACE_CONTROL_SECURE = 0x80;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final AtomicBoolean OBSERVERS_REGISTERED = new AtomicBoolean();
    private static final Set<Window> TRACKED_WINDOWS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<Activity> TRACKED_ACTIVITIES = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile String activePackage = "";
    private static volatile Context cachedContext;
    private static volatile long lastCheckedAt;
    private static volatile boolean cachedCaptureEnabled;
    private static volatile boolean cachedRecordEnabled;
    private static volatile boolean layoutParamsFieldsScanned;
    private static volatile Field privateFlagsField;
    private static volatile Field oplusFlagsField;
    private static volatile int privateSecureMask;
    private static volatile int oplusSecureMask;

    private ScreenCaptureUnlock() {
    }

    static void install(String packageName, ClassLoader classLoader) {
        if (packageName == null || !isSupportedPackage(packageName)) {
            return;
        }
        activePackage = packageName;
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        if (ANDROID_PACKAGE.equals(packageName)) {
            installSystemServerHooks(classLoader);
            return;
        }
        try {
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Window.class, "setFlags", int.class, int.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof Window window) {
                                trackWindow(window);
                                if (isAnyEnabled(window.getContext())) {
                                    param.args[0] = ((int) param.args[0]) & ~WindowManager.LayoutParams.FLAG_SECURE;
                                }
                            }
                        }
                    });
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Window.class, "setAttributes", WindowManager.LayoutParams.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof Window window
                                    && param.args[0] instanceof WindowManager.LayoutParams attrs) {
                                trackWindow(window);
                                if (isAnyEnabled(window.getContext())) {
                                    stripLayoutParams(attrs, isRecordProtectEnabled(window.getContext()));
                                }
                            }
                        }
                    });
            Class<?> wmGlobal = Class.forName("android.view.WindowManagerGlobal", false,
                    WindowManager.class.getClassLoader());
            XC_MethodHook stripLayoutParamsHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length >= 2
                            && param.args[0] instanceof View view
                            && param.args[1] instanceof WindowManager.LayoutParams attrs
                            && isAnyEnabled(view.getContext())) {
                        stripLayoutParams(attrs, isRecordProtectEnabled(view.getContext()));
                    }
                }
            };
            XposedBridge.hookAllMethods(wmGlobal, "addView", stripLayoutParamsHook);
            XposedBridge.hookAllMethods(wmGlobal, "updateViewLayout", stripLayoutParamsHook);
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(SurfaceView.class, "setSecure", boolean.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof SurfaceView view && isAnyEnabled(view.getContext())) {
                                param.args[0] = false;
                            }
                        }
                    });
            installSurfaceControlHooks();
            XC_MethodHook clearActivitySecure = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.thisObject instanceof Activity activity) {
                        trackActivity(activity);
                        clearIfEnabled(activity);
                    }
                }
            };
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Activity.class, "onCreate", Bundle.class), clearActivitySecure);
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Activity.class, "onResume"), clearActivitySecure);
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Activity.class, "onWindowFocusChanged", boolean.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!param.hasThrowable() && Boolean.TRUE.equals(param.args[0])
                                    && param.thisObject instanceof Activity activity) {
                                trackActivity(activity);
                                clearIfEnabled(activity);
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            INSTALLED.set(false);
            XposedBridge.log(unavailable);
        }
    }

    private static boolean isSupportedPackage(String packageName) {
        return ThemePreferences.modificationScopeIndex(packageName) >= 0
                || ANDROID_PACKAGE.equals(packageName)
                || SCREEN_RECORDER_PACKAGE.equals(packageName);
    }

    private static void installSystemServerHooks(ClassLoader classLoader) {
        ClassLoader loader = classLoader != null ? classLoader : ScreenCaptureUnlock.class.getClassLoader();
        try {
            Class<?> windowStateClass = Class.forName("com.android.server.wm.WindowState", false, loader);
            XposedBridge.hookAllMethods(windowStateClass, "isSecureLocked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (isRecordProtectEnabled(null)) {
                        param.setResult(false);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            Class<?> wmsClass = Class.forName("com.android.server.wm.WindowManagerService", false, loader);
            XposedBridge.hookAllMethods(wmsClass, "isSecureLocked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (isRecordProtectEnabled(null)) {
                        param.setResult(false);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            Class<?> displayContentClass = Class.forName("com.android.server.wm.DisplayContent", false, loader);
            XposedBridge.hookAllMethods(displayContentClass, "isSecureLocked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (isRecordProtectEnabled(null)) {
                        param.setResult(false);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        hookCaptureArgs(loader, "android.window.ScreenCapture$CaptureArgs$Builder");
        hookCaptureArgs(loader, "android.window.ScreenCapture$DisplayCaptureArgs$Builder");
        hookCaptureArgs(loader, "android.view.SurfaceControl$DisplayCaptureArgs$Builder");
        installSurfaceControlHooks();
    }

    private static void hookCaptureArgs(ClassLoader loader, String className) {
        try {
            Class<?> builderClass = Class.forName(className, false, loader);
            XposedBridge.hookAllMethods(builderClass, "setCaptureSecureLayers", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length >= 1 && param.args[0] instanceof Boolean
                            && isRecordProtectEnabled(null)) {
                        param.args[0] = true;
                    }
                }
            });
            XposedBridge.hookAllMethods(builderClass, "setSecure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length >= 1 && param.args[0] instanceof Boolean
                            && isRecordProtectEnabled(null)) {
                        param.args[0] = false;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void installSurfaceControlHooks() {
        try {
            ClassLoader loader = WindowManager.class.getClassLoader();
            Class<?> transactionClass = Class.forName("android.view.SurfaceControl$Transaction", false, loader);
            XposedBridge.hookAllMethods(transactionClass, "setSecure", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length >= 2 && param.args[1] instanceof Boolean
                            && isRecordProtectEnabled(null)) {
                        param.args[1] = false;
                    }
                }
            });
            XposedBridge.hookAllMethods(transactionClass, "setFlags", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length >= 3 && param.args[1] instanceof Integer flags
                            && isRecordProtectEnabled(null)) {
                        param.args[1] = flags & ~SURFACE_CONTROL_SECURE;
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // SurfaceControl$Transaction may differ on older or stripped ROMs.
        }
        try {
            ClassLoader loader = WindowManager.class.getClassLoader();
            Class<?> builderClass = Class.forName("android.view.SurfaceControl$Builder", false, loader);
            XposedBridge.hookAllMethods(builderClass, "setFlags", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length >= 2 && param.args[0] instanceof Integer flags
                            && isRecordProtectEnabled(null)) {
                        param.args[0] = flags & ~SURFACE_CONTROL_SECURE;
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // SurfaceControl$Builder may differ on older or stripped ROMs.
        }
    }

    private static void stripLayoutParams(WindowManager.LayoutParams attrs, boolean recordProtect) {
        attrs.flags &= ~WindowManager.LayoutParams.FLAG_SECURE;
        if (!recordProtect) {
            return;
        }
        ensureLayoutParamsFields();
        try {
            if (privateFlagsField != null && privateSecureMask != 0) {
                int current = privateFlagsField.getInt(attrs);
                if ((current & privateSecureMask) != 0) {
                    privateFlagsField.setInt(attrs, current & ~privateSecureMask);
                }
            }
        } catch (IllegalAccessException | RuntimeException ignored) {
        }
        try {
            if (oplusFlagsField != null && oplusSecureMask != 0) {
                int current = oplusFlagsField.getInt(attrs);
                if ((current & oplusSecureMask) != 0) {
                    oplusFlagsField.setInt(attrs, current & ~oplusSecureMask);
                }
            }
        } catch (IllegalAccessException | RuntimeException ignored) {
        }
    }

    private static void ensureLayoutParamsFields() {
        if (layoutParamsFieldsScanned) {
            return;
        }
        layoutParamsFieldsScanned = true;
        int pMask = 0;
        int oMask = 0;
        Class<?> current = WindowManager.LayoutParams.class;
        while (current != null && current != Object.class) {
            try {
                for (Field field : current.getDeclaredFields()) {
                    int mods = field.getModifiers();
                    if (Modifier.isStatic(mods)) {
                        if (field.getType() != int.class) {
                            continue;
                        }
                        String name = field.getName();
                        if ("FLAG_SECURE".equals(name)) {
                            continue;
                        }
                        boolean isSecureOrRecord = name.contains("SCREEN_RECORD")
                                || name.contains("DISABLE_SCREEN_CAPTURE")
                                || name.contains("NO_SCREEN_RECORD")
                                || (name.contains("PRIVATE_FLAG") && name.contains("SECURE"))
                                || (name.contains("OPLUS_FLAG") && (name.contains("SECURE")
                                        || name.contains("CAPTURE") || name.contains("RECORD")));
                        if (isSecureOrRecord) {
                            field.setAccessible(true);
                            int val = field.getInt(null);
                            if (name.contains("OPLUS_FLAG")) {
                                oMask |= val;
                            } else if (name.contains("PRIVATE_FLAG")) {
                                pMask |= val;
                            }
                        }
                    } else if ("privateFlags".equals(field.getName()) && privateFlagsField == null) {
                        field.setAccessible(true);
                        privateFlagsField = field;
                    } else if ("oplusFlags".equals(field.getName()) && oplusFlagsField == null) {
                        field.setAccessible(true);
                        oplusFlagsField = field;
                    }
                }
            } catch (IllegalAccessException | RuntimeException | LinkageError ignored) {
            }
            current = current.getSuperclass();
        }
        privateSecureMask = pMask;
        oplusSecureMask = oMask;
    }

    private static void trackWindow(Window window) {
        if (window != null) {
            synchronized (TRACKED_WINDOWS) {
                TRACKED_WINDOWS.add(window);
            }
        }
    }

    private static void trackActivity(Activity activity) {
        if (activity != null) {
            synchronized (TRACKED_ACTIVITIES) {
                TRACKED_ACTIVITIES.add(activity);
            }
        }
    }

    private static void clearIfEnabled(Activity activity) {
        Window window = activity.getWindow();
        if (window == null || !isAnyEnabled(activity)) {
            return;
        }
        trackWindow(window);
        stripWindow(window, isRecordProtectEnabled(activity));
    }

    private static void stripWindow(Window window, boolean recordProtect) {
        if (window == null) {
            return;
        }
        try {
            WindowManager.LayoutParams attrs = window.getAttributes();
            if (attrs != null) {
                if ((attrs.flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                }
                if (recordProtect) {
                    stripLayoutParams(attrs, true);
                }
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static void stripTrackedWindows() {
        boolean recordProtect = cachedRecordEnabled;
        if (!cachedCaptureEnabled && !recordProtect) {
            return;
        }
        synchronized (TRACKED_WINDOWS) {
            for (Window window : TRACKED_WINDOWS) {
                stripWindow(window, recordProtect);
            }
        }
        synchronized (TRACKED_ACTIVITIES) {
            for (Activity activity : TRACKED_ACTIVITIES) {
                if (activity != null && !activity.isDestroyed()) {
                    stripWindow(activity.getWindow(), recordProtect);
                }
            }
        }
    }

    private static boolean isAnyEnabled(Context context) {
        refreshState(context);
        return cachedCaptureEnabled || cachedRecordEnabled;
    }

    private static boolean isRecordProtectEnabled(Context context) {
        refreshState(context);
        return cachedRecordEnabled;
    }

    private static void refreshState(Context context) {
        Context resolved = resolveContext(context);
        if (resolved == null) {
            return;
        }
        registerObserversOnce(resolved);
        long now = SystemClock.uptimeMillis();
        if (now - lastCheckedAt < CACHE_MS) {
            return;
        }
        boolean effective = ThemePreferences.isModuleEffective(resolved);
        boolean inScope = ANDROID_PACKAGE.equals(activePackage)
                || SCREEN_RECORDER_PACKAGE.equals(activePackage)
                || ControlActivity.SYSTEM_UI.equals(activePackage)
                || ThemePreferences.packageEnabled(resolved, RenderOptions.read(resolved), activePackage);
        boolean active = effective && inScope;
        cachedCaptureEnabled = active && ThemePreferences.readDisableFlagSecure(resolved);
        cachedRecordEnabled = active && ThemePreferences.readDisableScreenRecordProtect(resolved);
        lastCheckedAt = now;
    }

    private static void registerObserversOnce(Context context) {
        if (context == null || !OBSERVERS_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        try {
            Handler handler = new Handler(Looper.getMainLooper());
            ContentObserver observer = new ContentObserver(handler) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    lastCheckedAt = 0L;
                    refreshState(context);
                    if (cachedCaptureEnabled || cachedRecordEnabled) {
                        stripTrackedWindows();
                    }
                }
            };
            context.getContentResolver().registerContentObserver(
                    ThemePreferences.disableScreenRecordProtectUri(), false, observer);
            context.getContentResolver().registerContentObserver(
                    ThemePreferences.disableFlagSecureUri(), false, observer);
            context.getContentResolver().registerContentObserver(
                    ThemePreferences.moduleUri(), false, observer);
        } catch (RuntimeException ignored) {
            OBSERVERS_REGISTERED.set(false);
        }
    }

    private static Context resolveContext(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            cachedContext = app != null ? app : context;
            return cachedContext;
        }
        if (cachedContext != null) {
            return cachedContext;
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context ctx) {
                cachedContext = ctx;
                return ctx;
            }
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Object sysCtx = at.getMethod("getSystemContext").invoke(thread);
                if (sysCtx instanceof Context ctx) {
                    cachedContext = ctx;
                    return ctx;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        return null;
    }
}
