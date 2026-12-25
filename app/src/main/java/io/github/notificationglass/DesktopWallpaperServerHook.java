package io.github.notificationglass;

import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.provider.Settings;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class DesktopWallpaperServerHook {
    private static final String ANDROID_PACKAGE = "android";
    private static final String WMS_CLASS = "com.android.server.wallpaper.WallpaperManagerService";
    private static final String SYSTEM_UI_PACKAGE = "com.android.systemui";
    private static final String MODULE_PACKAGE = "io.github.themeenhancer";
    private static final long BROADCAST_DEBOUNCE_MS = 180L;
    private static final long RECOVERY_BROADCAST_DELAY_MS = 1500L;
    private static final int MAX_PROVIDER_RETRY_BROADCASTS = 3;

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final AtomicBoolean OBSERVERS_REGISTERED = new AtomicBoolean();
    private static final AtomicInteger PROVIDER_RETRY_COUNT = new AtomicInteger();
    private static volatile Field contextField;
    private static volatile boolean contextFieldSearched;
    private static volatile Context cachedSystemContext;
    private static volatile Handler mainHandler;
    private static volatile Method pkgSettingGetName;
    private static volatile Field cprAppInfoField;
    private static volatile Field cprNameField;
    private static volatile Field enhanceServiceField;
    private static volatile boolean enhanceServiceFieldSearched;
    private static final Runnable BROADCAST_TASK = DesktopWallpaperServerHook::broadcastWallpaperChanged;

    private DesktopWallpaperServerHook() {
    }

    static void install(String packageName, ClassLoader classLoader) {
        if (!ANDROID_PACKAGE.equals(packageName) || classLoader == null) {
            return;
        }
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        try {
            Class<?> wmsClass = Class.forName(WMS_CLASS, false, classLoader);
            XC_MethodHook getWallpaperHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    handleGetWallpaper(param);
                }
            };
            XposedBridge.hookAllMethods(wmsClass, "getWallpaperWithFeature", getWallpaperHook);
            XposedBridge.hookAllMethods(wmsClass, "getWallpaper", getWallpaperHook);
            XposedBridge.hookAllMethods(wmsClass, "systemReady", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Context ctx = resolveContext(param.thisObject);
                    if (ctx != null) {
                        ensureObserversRegistered(ctx);
                    }
                }
            });
            XposedBridge.log("NotificationGlass: desktop wallpaper server hooks installed");
        } catch (ClassNotFoundException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: desktop wallpaper server hooks unavailable");
            XposedBridge.log(error);
        }
        installAppsFilterVisibility(classLoader);
        installAppStartupProviderAllowlist(classLoader);
        installThemeLockWallpaperGuard(classLoader);
    }

    private static void installThemeLockWallpaperGuard(ClassLoader classLoader) {
        int oplusEnhance = 0;
        int wmsCount = 0;
        XC_MethodHook guard = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                String methodName = param.method != null ? param.method.getName() : "unknown";
                if (!shouldBlockWallpaperMutation(param.thisObject, methodName, param.args)) {
                    return;
                }
                Class<?> returnType = param.method instanceof Method m ? m.getReturnType() : void.class;
                param.setResult(ThemeStoreApplyGuard.blockedReturnValue(returnType));
            }
        };
        try {
            Class<?> enhanceClass = Class.forName(
                    "com.android.server.wallpaper.OplusWallpaperManagerServiceEnhance", false, classLoader);
            String[] enhanceMethods = {
                    "setWallpaperComponent",
                    "rebindWallpaperComponent",
                    "setFoldWallpaperComponentChecked"
            };
            for (String name : enhanceMethods) {
                oplusEnhance += XposedBridge.hookAllMethods(enhanceClass, name, guard).size();
            }
        } catch (ClassNotFoundException ignored) {
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: OplusWallpaperManagerServiceEnhance guard failed");
            XposedBridge.log(error);
        }
        try {
            Class<?> wmsClass = Class.forName(WMS_CLASS, false, classLoader);
            String[] wmsMethods = {
                    "setWallpaper",
                    "setWallpaperComponent",
                    "setWallpaperComponentChecked",
                    "setWallpaperDescription",
                    "clearWallpaper"
            };
            for (String name : wmsMethods) {
                wmsCount += XposedBridge.hookAllMethods(wmsClass, name, guard).size();
            }
        } catch (ClassNotFoundException ignored) {
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: WallpaperManagerService theme lock guard failed");
            XposedBridge.log(error);
        }
        XposedBridge.log("NotificationGlass: theme lock wallpaper server guard installed (oplusEnhance="
                + oplusEnhance + ", wms=" + wmsCount + ")");
    }

    private static boolean shouldBlockWallpaperMutation(Object target, String methodName, Object[] args) {
        int callingUid = Binder.getCallingUid();
        if (callingUid <= 0 || callingUid == Process.SYSTEM_UID) {
            return false;
        }
        Context ctx = resolveWallpaperServiceContext(target);
        if (ctx == null) {
            return false;
        }
        long token = Binder.clearCallingIdentity();
        try {
            String[] pkgs = ctx.getPackageManager() == null
                    ? null : ctx.getPackageManager().getPackagesForUid(callingUid);
            if (!ThemeStoreApplyGuard.isBlockedWallpaperCaller(pkgs)) {
                return false;
            }
            if (!ThemePreferences.readModule(ctx).enabled()
                    || !ThemePreferences.readLockSystemApplyGuard(ctx)) {
                return false;
            }
            XposedBridge.log("NotificationGlass: DesktopWallpaperServerHook blocked " + methodName
                    + " from " + Arrays.toString(pkgs)
                    + " (uid=" + callingUid + ", args=" + ThemeStoreApplyGuard.formatArgs(args) + ")");
            return true;
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: DesktopWallpaperServerHook guard check failed: " + error);
            return false;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static Context resolveWallpaperServiceContext(Object target) {
        if (target != null
                && "com.android.server.wallpaper.OplusWallpaperManagerServiceEnhance"
                        .equals(target.getClass().getName())) {
            Field field = enhanceServiceField;
            if (!enhanceServiceFieldSearched) {
                enhanceServiceFieldSearched = true;
                field = findField(target.getClass(), "mService");
                enhanceServiceField = field;
            }
            if (field != null) {
                try {
                    Object wms = field.get(target);
                    Context ctx = resolveContext(wms);
                    if (ctx != null) {
                        return ctx;
                    }
                } catch (IllegalAccessException | RuntimeException ignored) {
                }
            }
        }
        Context ctx = resolveContext(target);
        return ctx != null ? ctx : cachedSystemContext;
    }

    private static void installAppStartupProviderAllowlist(ClassLoader classLoader) {
        try {
            Class<?> startupClass = Class.forName(
                    "com.android.server.am.OplusAppStartupManager", false, classLoader);
            Set<XC_MethodHook.Unhook> preventHooked = XposedBridge.hookAllMethods(startupClass,
                    "shouldPreventStartProvider", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (isTargetModuleProvider(param.args)) {
                                param.setResult(Boolean.FALSE);
                            }
                        }
                    });
            Set<XC_MethodHook.Unhook> allowHooked = XposedBridge.hookAllMethods(startupClass,
                    "isAllowStartFromProvider", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (isTargetModuleProvider(param.args)) {
                                param.setResult(Boolean.TRUE);
                            }
                        }
                    });
            XposedBridge.log("NotificationGlass: OplusAppStartupManager provider allowlist installed (prevent="
                    + preventHooked.size() + ", allow=" + allowHooked.size() + ")");
        } catch (ClassNotFoundException ignored) {
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: OplusAppStartupManager provider allowlist hook failed");
            XposedBridge.log(error);
        }
    }

    private static boolean isTargetModuleProvider(Object[] args) {
        if (args == null || args.length == 0) {
            return false;
        }
        try {
            for (Object arg : args) {
                if (arg == null) {
                    continue;
                }
                if (arg instanceof ApplicationInfo ai && MODULE_PACKAGE.equals(ai.packageName)) {
                    return true;
                }
                if (arg instanceof ComponentName cn && MODULE_PACKAGE.equals(cn.getPackageName())) {
                    return true;
                }
                if (arg.getClass().getName().endsWith(".ContentProviderRecord")) {
                    Field appInfoField = cprAppInfoField;
                    if (appInfoField == null || appInfoField.getDeclaringClass() != arg.getClass()) {
                        appInfoField = findField(arg.getClass(), "appInfo");
                        if (appInfoField != null) {
                            cprAppInfoField = appInfoField;
                        }
                    }
                    if (appInfoField != null && appInfoField.get(arg) instanceof ApplicationInfo ai
                            && MODULE_PACKAGE.equals(ai.packageName)) {
                        return true;
                    }
                    Field nameField = cprNameField;
                    if (nameField == null || nameField.getDeclaringClass() != arg.getClass()) {
                        nameField = findField(arg.getClass(), "name");
                        if (nameField != null) {
                            cprNameField = nameField;
                        }
                    }
                    if (nameField != null && nameField.get(arg) instanceof ComponentName cn
                            && MODULE_PACKAGE.equals(cn.getPackageName())) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Field field = cur.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static void installAppsFilterVisibility(ClassLoader classLoader) {
        String[] candidates = {
                "com.android.server.pm.AppsFilterBase",
                "com.android.server.pm.AppsFilterImpl",
                "com.android.server.apps.AppsFilterBase",
                "com.android.server.apps.AppsFilter"
        };
        boolean anyHooked = false;
        for (String name : candidates) {
            try {
                Class<?> filterClass = Class.forName(name, false, classLoader);
                Set<XC_MethodHook.Unhook> hooked = XposedBridge.hookAllMethods(filterClass,
                        "shouldFilterApplication", new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (isTargetModulePackage(param.args)) {
                                    param.setResult(Boolean.FALSE);
                                }
                            }
                        });
                Set<XC_MethodHook.Unhook> hookedInternal = XposedBridge.hookAllMethods(filterClass,
                        "shouldFilterApplicationInternal", new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (isTargetModulePackage(param.args)) {
                                    param.setResult(Boolean.FALSE);
                                }
                            }
                        });
                if (!hooked.isEmpty() || !hookedInternal.isEmpty()) {
                    anyHooked = true;
                    XposedBridge.log("NotificationGlass: apps filter visibility hook installed on " + name
                            + " (public=" + hooked.size() + ", internal=" + hookedInternal.size() + ")");
                    break;
                }
            } catch (ClassNotFoundException ignored) {
            } catch (RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: apps filter visibility hook failed on " + name);
                XposedBridge.log(error);
            }
        }
        try {
            Class<?> computerEngine = Class.forName("com.android.server.pm.ComputerEngine", false, classLoader);
            Set<XC_MethodHook.Unhook> computerHooked = XposedBridge.hookAllMethods(computerEngine,
                    "shouldFilterApplication", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (isTargetModulePackage(param.args)) {
                                param.setResult(Boolean.FALSE);
                            }
                        }
                    });
            if (!computerHooked.isEmpty()) {
                anyHooked = true;
                XposedBridge.log("NotificationGlass: ComputerEngine visibility hook installed ("
                        + computerHooked.size() + ")");
            }
        } catch (ClassNotFoundException ignored) {
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: ComputerEngine visibility hook failed");
            XposedBridge.log(error);
        }
        if (!anyHooked) {
            XposedBridge.log("NotificationGlass: apps filter visibility hook could not match any PMS class");
        }
    }

    private static boolean isTargetModulePackage(Object[] args) {
        if (args == null || args.length == 0) {
            return false;
        }
        int len = args.length;
        // AppsFilterBase.shouldFilterApplication(snapshot, callingUid, callingSetting, targetPkgSetting, userId)
        // or 4-arg (callingUid, callingSetting, targetPkgSetting, userId): targetPkgSetting is args[len - 2].
        if (len >= 4 && matchesModulePackage(args[len - 2])) {
            return true;
        }
        // ComputerEngine.shouldFilterApplication(PackageStateInternal ps, int callingUid, ComponentName, int userId)
        // or 3-arg (ps, callingUid, userId): target ps is args[0] (in AppsFilterBase args[0] is snapshot or Integer).
        return matchesModulePackage(args[0]);
    }

    private static boolean matchesModulePackage(Object candidate) {
        if (candidate == null) {
            return false;
        }
        if (candidate instanceof String pkg) {
            return MODULE_PACKAGE.equals(pkg);
        }
        try {
            Method getter = pkgSettingGetName;
            if (getter == null || !getter.getDeclaringClass().isInstance(candidate)) {
                getter = candidate.getClass().getMethod("getPackageName");
                pkgSettingGetName = getter;
            }
            return MODULE_PACKAGE.equals(getter.invoke(candidate));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private static void handleGetWallpaper(XC_MethodHook.MethodHookParam param) {
        if (param == null || param.hasThrowable()) {
            return;
        }
        Object result = param.getResult();
        if (!(result instanceof ParcelFileDescriptor originalPfd)) {
            return;
        }
        Object[] args = param.args;
        if (args == null || args.length == 0) {
            return;
        }
        String callingPkg = args[0] instanceof String s ? s : null;
        if (SYSTEM_UI_PACKAGE.equals(callingPkg)
                || ANDROID_PACKAGE.equals(callingPkg)
                || MODULE_PACKAGE.equals(callingPkg)) {
            return;
        }
        int which = extractWhichFlag(args);
        if ((which & WallpaperManager.FLAG_SYSTEM) == 0
                || (which & WallpaperManager.FLAG_LOCK) != 0) {
            return;
        }
        Context ctx = resolveContext(param.thisObject);
        if (ctx == null) {
            return;
        }
        ensureObserversRegistered(ctx);
        long token = Binder.clearCallingIdentity();
        try {
            if (!ThemePreferences.isModuleEffective(ctx)) {
                return;
            }
            int desktopMode = ThemePreferences.readDesktopBgMode(ctx);
            if (desktopMode == SurfaceOptions.DEFAULT) {
                return;
            }
            Uri replacementUri = resolveReplacementUri(ctx, desktopMode);
            if (replacementUri == null) {
                return;
            }
            ParcelFileDescriptor replacement = ctx.getContentResolver().openFileDescriptor(replacementUri, "r");
            if (replacement == null) {
                return;
            }
            PROVIDER_RETRY_COUNT.set(0);
            try {
                originalPfd.close();
            } catch (IOException ignored) {
            }
            param.setResult(replacement);
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: DesktopWallpaperServerHook open failed for "
                    + callingPkg + ": " + error);
            if (PROVIDER_RETRY_COUNT.incrementAndGet() <= MAX_PROVIDER_RETRY_BROADCASTS) {
                scheduleBroadcast(RECOVERY_BROADCAST_DELAY_MS);
            }
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static int extractWhichFlag(Object[] args) {
        for (int i = 1; i < args.length; i++) {
            if (args[i] instanceof Integer value) {
                return value;
            }
        }
        return 0;
    }

    private static Uri resolveReplacementUri(Context ctx, int desktopMode) {
        if (desktopMode == SurfaceOptions.CUSTOM) {
            String customId = ThemePreferences.readDesktopBgCustomId(ctx);
            if (customId == null || customId.isEmpty()) {
                return null;
            }
            return CustomWallpaperStore.imageUri(customId);
        }
        if (desktopMode == SurfaceOptions.PRESET) {
            int preset = ThemePreferences.readDesktopBgPreset(ctx);
            boolean phoneArt = ThemePreferences.readPhoneArt(ctx);
            return desktopPresetUri(preset, phoneArt);
        }
        if (desktopMode == SurfaceOptions.LOCK) {
            int lockVar = readLockVariant(ctx);
            int portraitVar = LockWallpaper.readPortraitVariant(ctx);
            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(ctx);
            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(ctx);
            int preset;
            if (lockVar == 3 && chibiEnabled) {
                preset = (chibiFollow && (portraitVar == 1 || portraitVar == 2))
                        ? (portraitVar == 1 ? 4 : 5) : 3;
            } else {
                preset = (lockVar >= 0 && lockVar < 3)
                        ? lockVar
                        : Math.max(0, Math.min(2, portraitVar));
            }
            boolean phoneArt = ThemePreferences.readPhoneArt(ctx);
            return desktopPresetUri(preset, phoneArt);
        }
        if (desktopMode == SurfaceOptions.COLOR) {
            int lockVar = readLockVariant(ctx);
            int portraitVar = LockWallpaper.readPortraitVariant(ctx);
            int argb = resolveDesktopSolidColor(ctx, portraitVar, lockVar) | 0xff000000;
            String hex = String.format(Locale.US, "%08x", argb);
            return new Uri.Builder()
                    .scheme("content")
                    .authority(CustomWallpaperStore.AUTHORITY)
                    .appendPath("desktop_color")
                    .appendPath(hex)
                    .build();
        }
        return null;
    }

    private static Uri desktopPresetUri(int presetIndex, boolean phoneArt) {
        return new Uri.Builder()
                .scheme("content")
                .authority(CustomWallpaperStore.AUTHORITY)
                .appendPath("desktop_preset")
                .appendPath(Integer.toString(presetIndex))
                .appendPath(phoneArt ? "1" : "0")
                .build();
    }

    private static int readLockVariant(Context ctx) {
        return LockWallpaper.readLockVariant(ctx, false);
    }

    private static int resolveDesktopSolidColor(Context ctx, int portraitVar, int lockVar) {
        boolean night = ThemeBackgrounds.systemNight(ctx.getResources())
                && Boolean.TRUE.equals(ThemePreferences.read(ctx));
        RenderOptions options = RenderOptions.read(ctx);
        int scope = ThemePreferences.modificationScopeIndex(DesktopWallpaperArt.PACKAGE);
        int follow = ThemePreferences.readLockFollow(ctx);
        int colorMode = options.effectiveMode(scope, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        int base;
        if (colorMode == RenderOptions.CUSTOM) {
            base = options.effectiveColor(scope);
        } else {
            int variant = lockVar >= 0 && lockVar < 3 ? lockVar : Math.max(0, Math.min(2, portraitVar));
            base = LockWallpaper.clothesColor(variant, night);
        }
        return LockWallpaper.resolvePageColor(base, night);
    }

    private static Context resolveContext(Object wms) {
        Context existing = cachedSystemContext;
        if (existing != null) {
            return existing;
        }
        if (wms != null) {
            Field field = contextField;
            if (!contextFieldSearched) {
                contextFieldSearched = true;
                Class<?> cur = wms.getClass();
                while (cur != null && field == null) {
                    try {
                        Field f = cur.getDeclaredField("mContext");
                        f.setAccessible(true);
                        field = f;
                    } catch (NoSuchFieldException ignored) {
                        cur = cur.getSuperclass();
                    }
                }
                contextField = field;
            }
            if (field != null) {
                try {
                    Object value = field.get(wms);
                    if (value instanceof Context ctx) {
                        cachedSystemContext = ctx;
                        return ctx;
                    }
                } catch (IllegalAccessException | RuntimeException ignored) {
                }
            }
        }
        try {
            Class<?> atClass = Class.forName("android.app.ActivityThread");
            Method currentAt = atClass.getMethod("currentActivityThread");
            Object at = currentAt.invoke(null);
            if (at != null) {
                Method getSysCtx = atClass.getMethod("getSystemContext");
                Object sysCtx = getSysCtx.invoke(at);
                if (sysCtx instanceof Context ctx) {
                    cachedSystemContext = ctx;
                    return ctx;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return null;
    }

    private static void ensureObserversRegistered(Context ctx) {
        if (ctx == null || !OBSERVERS_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        long token = Binder.clearCallingIdentity();
        try {
            Looper looper = Looper.getMainLooper();
            Handler handler = looper != null ? new Handler(looper) : null;
            mainHandler = handler;
            ContentObserver observer = new ContentObserver(handler) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    scheduleBroadcast();
                }
            };
            observe(ctx, ThemePreferences.desktopBgModeUri(), observer);
            observe(ctx, ThemePreferences.desktopBgPresetUri(), observer);
            observe(ctx, ThemePreferences.desktopBgCustomIdUri(), observer);
            observe(ctx, ThemePreferences.phoneArtUri(), observer);
            observe(ctx, ThemePreferences.chibiWallpaperEnabledUri(), observer);
            observe(ctx, ThemePreferences.chibiWallpaperFollowUri(), observer);
            observe(ctx, ThemePreferences.moduleUri(), observer);
            observe(ctx, ThemePreferences.scopesUri(), observer);
            observe(ctx, RenderOptions.uri(), observer);
            observe(ctx, Settings.Global.getUriFor("io.github.notificationglass.dark_theme"), observer);
            observe(ctx, LockWallpaper.lockVariantSystemUri(), observer);
            observe(ctx, Settings.Global.getUriFor(LockWallpaper.MIRROR), observer);
            observe(ctx, Settings.Global.getUriFor(LockWallpaper.PORTRAIT_MIRROR), observer);
            try {
                IntentFilter unlockFilter = new IntentFilter(Intent.ACTION_USER_UNLOCKED);
                ctx.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        PROVIDER_RETRY_COUNT.set(0);
                        scheduleBroadcast(RECOVERY_BROADCAST_DELAY_MS);
                    }
                }, unlockFilter, Context.RECEIVER_EXPORTED);
                IntentFilter pkgFilter = new IntentFilter();
                pkgFilter.addAction(Intent.ACTION_PACKAGE_REPLACED);
                pkgFilter.addAction(Intent.ACTION_PACKAGE_ADDED);
                pkgFilter.addDataScheme("package");
                ctx.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        Uri data = intent != null ? intent.getData() : null;
                        if (data != null && MODULE_PACKAGE.equals(data.getSchemeSpecificPart())) {
                            PROVIDER_RETRY_COUNT.set(0);
                            scheduleBroadcast(RECOVERY_BROADCAST_DELAY_MS);
                        }
                    }
                }, pkgFilter, Context.RECEIVER_EXPORTED);
            } catch (RuntimeException ignored) {
            }
        } catch (RuntimeException error) {
            OBSERVERS_REGISTERED.set(false);
            XposedBridge.log("NotificationGlass: DesktopWallpaperServerHook observer setup failed: " + error);
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static void observe(Context ctx, Uri uri, ContentObserver observer) {
        if (uri == null) {
            return;
        }
        try {
            ctx.getContentResolver().registerContentObserver(uri, false, observer);
        } catch (RuntimeException ignored) {
        }
    }

    private static void scheduleBroadcast() {
        scheduleBroadcast(BROADCAST_DEBOUNCE_MS);
    }

    private static void scheduleBroadcast(long delayMs) {
        Handler handler = mainHandler;
        if (handler != null) {
            handler.removeCallbacks(BROADCAST_TASK);
            handler.postDelayed(BROADCAST_TASK, Math.max(0L, delayMs));
        } else {
            broadcastWallpaperChanged();
        }
    }

    private static void broadcastWallpaperChanged() {
        Context ctx = cachedSystemContext;
        if (ctx == null) {
            return;
        }
        long token = Binder.clearCallingIdentity();
        try {
            ctx.sendBroadcast(new Intent(Intent.ACTION_WALLPAPER_CHANGED));
        } catch (RuntimeException error) {
            XposedBridge.log("NotificationGlass: DesktopWallpaperServerHook broadcast failed: " + error);
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }
}
