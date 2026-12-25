package io.github.notificationglass;

import android.app.AndroidAppHelper;
import android.app.WallpaperManager;
import android.content.ContentResolver;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Theme lock guard for ColorOS Theme Store (com.heytap.themestore).
 *
 * Blocks direct wallpaper mutations (IOplusWallpaperManager / OplusWallpaperManager /
 * WallpaperManager) and protected wallpaper/unlock Settings.System writes while
 * LOCK_SYSTEM_APPLY_GUARD=1.
 */
final class ThemeStoreApplyGuard {
    static final String PACKAGE = "com.heytap.themestore";
    static final String SETTING_COLORFUL_LIVE_WALLPAPER = "colorful_change_live_wallpaper";
    static final String SETTING_CURRENT_WALLPAPER_NAME = "current_wallpaper_name";

    private static final String TOAST_BLOCKED = "当前主题已锁定，已拦截主题商店切换壁纸";
    private static final long TOAST_DEBOUNCE_MS = 3000L;
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    private static volatile Handler mainHandler;
    private static volatile long lastToastMs;
    private static volatile String lastToastText = "";
    private static volatile Field wallpaperManagerContextField;
    private static volatile boolean wallpaperManagerContextSearched;

    private ThemeStoreApplyGuard() {}

    static boolean isBlockedWallpaperCaller(String[] packages) {
        if (packages == null || packages.length == 0) {
            return false;
        }
        for (String pkg : packages) {
            if (PACKAGE.equals(pkg) || UxDesignApplyGuard.PACKAGE.equals(pkg)) {
                return true;
            }
        }
        return false;
    }

    static boolean isProtectedSystemSetting(String key) {
        return WallpapersApplyGuard.UNLOCK_CHANGE_PKG.equals(key)
                || SETTING_COLORFUL_LIVE_WALLPAPER.equals(key)
                || SETTING_CURRENT_WALLPAPER_NAME.equals(key);
    }

    static Object blockedReturnValue(Class<?> returnType) {
        if (returnType == boolean.class || returnType == Boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class || returnType == Integer.class) {
            return Integer.valueOf(0);
        }
        return null;
    }

    static String formatArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            Object arg = args[i];
            if (arg == null) {
                sb.append("null");
            } else {
                String text = String.valueOf(arg);
                if (text.length() > 96) {
                    sb.append(text, 0, 96).append("...");
                } else {
                    sb.append(text);
                }
            }
        }
        return sb.append(']').toString();
    }

    static void install(ClassLoader loader) {
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        boolean oplusProxy = installOplusWallpaperProxyHooks(loader);
        boolean oplusMgr = installOplusWallpaperManagerHooks(loader);
        boolean wpMgr = installWallpaperManagerHooks();
        boolean settingsPut = installSettingsPutGuard();
        XposedBridge.log("NotificationGlass: ThemeStoreApplyGuard installed for " + PACKAGE
                + " (oplusProxy=" + oplusProxy
                + ", oplusMgr=" + oplusMgr
                + ", wpMgr=" + wpMgr
                + ", settingsPut=" + settingsPut + ")");
    }

    private static boolean isGuardActive(Context context) {
        if (context == null) {
            return false;
        }
        ThemePreferences.ModuleOptions module = ThemePreferences.readModule(context);
        return module.enabled() && ThemePreferences.readLockSystemApplyGuard(context);
    }

    private static Context resolveContext(Object[] args, Object receiver) {
        if (receiver instanceof WallpaperManager wm) {
            Context fromWm = resolveWallpaperManagerContext(wm);
            if (fromWm != null) {
                return fromWm;
            }
        }
        if (args != null) {
            for (Object arg : args) {
                if (arg instanceof Context ctx) {
                    return ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
                }
            }
        }
        try {
            Context app = AndroidAppHelper.currentApplication();
            if (app != null) {
                return app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Context resolveWallpaperManagerContext(WallpaperManager wm) {
        Field field = wallpaperManagerContextField;
        if (!wallpaperManagerContextSearched) {
            wallpaperManagerContextSearched = true;
            for (Class<?> cur = wm.getClass(); cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                try {
                    Field f = cur.getDeclaredField("mContext");
                    f.setAccessible(true);
                    field = f;
                    break;
                } catch (NoSuchFieldException ignored) {
                }
            }
            wallpaperManagerContextField = field;
        }
        if (field != null) {
            try {
                if (field.get(wm) instanceof Context ctx) {
                    return ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
        return null;
    }

    private static Class<?> returnTypeOf(Member member) {
        return member instanceof Method m ? m.getReturnType() : void.class;
    }

    private static void showToast(Context context, String message) {
        Context app = resolveContext(null, context);
        if (app == null && context != null) {
            app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        }
        if (app == null || message == null || message.isEmpty()) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (message.equals(lastToastText) && now - lastToastMs < TOAST_DEBOUNCE_MS) {
            return;
        }
        lastToastText = message;
        lastToastMs = now;
        Handler handler = mainHandler;
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
            mainHandler = handler;
        }
        final Context toastCtx = app;
        handler.post(() -> {
            try {
                Toast.makeText(toastCtx, message, Toast.LENGTH_LONG).show();
            } catch (RuntimeException ignored) {
            }
        });
    }

    private static XC_MethodHook createBlockHook(String targetTag) {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Context ctx = resolveContext(param.args, param.thisObject);
                if (!isGuardActive(ctx)) {
                    return;
                }
                String methodName = param.method != null ? param.method.getName() : "unknown";
                XposedBridge.log("NotificationGlass: ThemeStoreApplyGuard blocked "
                        + targetTag + "." + methodName
                        + "(args=" + formatArgs(param.args) + ")");
                showToast(ctx, TOAST_BLOCKED);
                param.setResult(blockedReturnValue(returnTypeOf(param.method)));
            }
        };
    }

    private static boolean installOplusWallpaperProxyHooks(ClassLoader loader) {
        int hooked = 0;
        try {
            Class<?> proxyClass = Class.forName(
                    "android.app.IOplusWallpaperManager$Stub$Proxy", false, loader);
            XC_MethodHook hook = createBlockHook("IOplusWallpaperManager");
            String[] methods = {
                    "setWallpaperComponent",
                    "rebindWallpaperComponent",
                    "setFoldWallpaperComponentChecked"
            };
            for (String name : methods) {
                hooked += XposedBridge.hookAllMethods(proxyClass, name, hook).size();
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: ThemeStoreApplyGuard IOplusWallpaperManager proxy unavailable");
            XposedBridge.log(error);
        }
        return hooked > 0;
    }

    private static boolean installOplusWallpaperManagerHooks(ClassLoader loader) {
        int hooked = 0;
        try {
            Class<?> mgrClass = Class.forName("android.app.OplusWallpaperManager", false, loader);
            XC_MethodHook hook = createBlockHook("OplusWallpaperManager");
            String[] methods = {
                    "setWallpaperComponent",
                    "rebindWallpaperComponent"
            };
            for (String name : methods) {
                hooked += XposedBridge.hookAllMethods(mgrClass, name, hook).size();
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: ThemeStoreApplyGuard OplusWallpaperManager unavailable");
            XposedBridge.log(error);
        }
        return hooked > 0;
    }

    private static boolean installWallpaperManagerHooks() {
        int hooked = 0;
        try {
            XC_MethodHook hook = createBlockHook("WallpaperManager");
            String[] methods = {
                    "setBitmap",
                    "setStream",
                    "setResource",
                    "setWallpaperComponent",
                    "setWallpaperComponentWithFlags",
                    "setWallpaperComponentWithDescription",
                    "clear",
                    "clearWallpaper"
            };
            for (String name : methods) {
                hooked += XposedBridge.hookAllMethods(WallpaperManager.class, name, hook).size();
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: ThemeStoreApplyGuard WallpaperManager unavailable");
            XposedBridge.log(error);
        }
        return hooked > 0;
    }

    private static boolean installSettingsPutGuard() {
        XC_MethodHook guard = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!(param.args[1] instanceof String key) || !isProtectedSystemSetting(key)) {
                    return;
                }
                Context ctx = resolveContext(null, null);
                if (!isGuardActive(ctx)) {
                    return;
                }
                String newValue = param.args[2] instanceof String s ? s : null;
                if (WallpapersApplyGuard.UNLOCK_CHANGE_PKG.equals(key)) {
                    String currentPkg = null;
                    try {
                        currentPkg = Settings.System.getString(
                                ctx.getContentResolver(), WallpapersApplyGuard.UNLOCK_CHANGE_PKG);
                    } catch (RuntimeException ignored) {
                    }
                    if (WallpapersApplyGuard.isUnlockTargetAllowed(currentPkg, newValue)) {
                        return;
                    }
                }
                param.setResult(Boolean.FALSE);
                XposedBridge.log("NotificationGlass: ThemeStoreApplyGuard blocked Settings.System.putString("
                        + key + "=" + newValue + ")");
            }
        };
        boolean hooked = false;
        try {
            Method putString = Settings.System.class.getDeclaredMethod(
                    "putString", ContentResolver.class, String.class, String.class);
            XposedBridge.hookMethod(putString, guard);
            hooked = true;
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
        try {
            Method putStringForUser = Settings.System.class.getDeclaredMethod(
                    "putStringForUser", ContentResolver.class, String.class, String.class, int.class);
            XposedBridge.hookMethod(putStringForUser, guard);
            hooked = true;
        } catch (Throwable ignored) {
            // Optional hidden overload.
        }
        return hooked;
    }
}
