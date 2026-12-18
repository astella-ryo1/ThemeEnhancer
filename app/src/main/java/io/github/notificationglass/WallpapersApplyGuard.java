package io.github.notificationglass;

import android.app.Activity;
import android.app.AndroidAppHelper;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Theme lock guard for ColorOS Wallpapers (com.oplus.wallpapers).
 *
 * When "启用锁定当前主题" is enabled on Home, editing and tapping Apply in Wallpapers
 * still persists the preset in InspirationTheme-db, while:
 * 1) Repository inUse hooks prevent the newly saved/edited preset from stealing inUse status;
 * 2) NormalWallpaperThemeApply.f is intercepted so external apply requests are blocked;
 * 3) Whitelist-based unlock package guards block unauthorized lockscreen/theme resets.
 */
final class WallpapersApplyGuard {
    static final String PACKAGE = "com.oplus.wallpapers";
    static final String UNLOCK_CHANGE_PKG = "oplus_customize_unlock_change_pkg";
    static final String SYSTEM_UI_PKG = "com.android.systemui";

    /** Extensible whitelist of unlock target packages permitted even while theme lock is active. */
    private static final Set<String> UNLOCK_TARGET_WHITELIST = Collections.emptySet();

    private static final String NORMAL_APPLY_CLASS =
            "com.oplus.wallpapers.apply.NormalWallpaperThemeApply";
    private static final String APPLY_DATA_INTERFACE =
            "com.oplus.wallpapers.apply.data.c";
    private static final String WALLPAPER_UTILS_CLASS =
            "com.oplus.wallpapers.core.data.utils.h1";
    private static final String THEME_REPO_IMPL_CLASS =
            "com.oplus.wallpapers.business.themeedit.template.InspirationThemeRepoImpl";
    private static final String THEME_DATA_CLASS =
            "com.oplus.wallpapers.core.data.model.themes.InspirationThemeData";
    private static final String THEME_PROVIDER_CLASS =
            "com.oplus.wallpapers.model.themes.InspirationThemeProvider";
    static final String HOME_ACTIVITY = "com.oplus.wallpapers.home.HomeActivity";
    static final String WARMUP = "io.github.themeenhancer.WARM_LOCK_STYLES";
    static final String OPEN_LOCK_EDIT = "io.github.themeenhancer.OPEN_LOCK_EDIT";
    static final String OPEN_LOCK_EDIT_ID = "io.github.themeenhancer.OPEN_LOCK_EDIT_ID";
    private static final String THEME_EDIT_ACTIVITY =
            "com.oplus.wallpapers.themes.edit.ThemeEditActivity";
    private static final String THEME_EDIT_ACTION = "com.oplus.wallpapers.action.THEME_EDIT";
    private static final String THEME_EDIT_SERVICE_CLASS =
            "com.oplus.wallpapers.core.ability.service.IThemeEditService";
    private static final String SERVICE_PROVIDER_CLASS =
            "com.oplus.wallpapers.core.ability.service.ServiceProvider";
    private static final String ASSETS_UTIL_CLASS =
            "com.oplus.wallpapers.core.data.utils.AssetsUtil";

    static final String PROVIDER_AUTHORITY = "com.oplus.wallpapers.InspirationThemeProvider";
    static final String METHOD_LIST_THEMES = "ng_theme_list";
    static final String METHOD_GET_THUMB = "ng_theme_thumb";
    static final String METHOD_APPLY_LOCK_STYLE = "ng_theme_apply";
    static final String METHOD_GET_DESKTOP_WALLPAPER = "ng_theme_desktop_wallpaper";
    static final String METHOD_APPLY_THEME_AOD = "ng_theme_apply_aod";
    static final String METHOD_APPLY_PANORAMIC_AOD = "ng_theme_apply_panoramic_aod";
    private static final String AOD_APPLY_SCENE_CLASS = "com.oplus.wallpapers.apply.scene.a";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Map<Integer, WallpaperSources> thumbnails = Collections.emptyMap();
    private static volatile long lastToastMs;
    private static volatile String lastToastText = "";

    private WallpapersApplyGuard() {}

    static void install(ClassLoader loader) {
        boolean primary = installPrimaryApplyHook(loader);
        boolean repoInUse = installRepoInUseHooks(loader);
        boolean resetUnlock = installResetUnlockHook(loader);
        boolean settingsPut = installSettingsPutGuard();
        boolean providerBridge = installProviderBridge(loader);
        if (providerBridge) {
            try {
                Method create = Class.forName(HOME_ACTIVITY, false, loader)
                        .getDeclaredMethod("onCreate", Bundle.class);
                XposedBridge.hookMethod(create, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Activity home = (Activity) param.thisObject;
                        if (param.hasThrowable() || home == null || home.getIntent() == null
                                || !"io.github.themeenhancer".equals(home.getCallingPackage())) {
                            return;
                        }
                        Intent intent = home.getIntent();
                        if (intent.getBooleanExtra(WARMUP, false)) {
                            home.setResult(Activity.RESULT_OK);
                            home.finish();
                        } else if (intent.getBooleanExtra(OPEN_LOCK_EDIT, false)) {
                            int targetId = intent.getIntExtra(OPEN_LOCK_EDIT_ID, -1);
                            openNativeLockEditor(loader, home, targetId);
                        }
                    }
                });
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
        }
        XposedBridge.log("NotificationGlass: WallpapersApplyGuard installed for " + PACKAGE
                + " (primary=" + primary + ", repoInUse=" + repoInUse
                + ", resetUnlock=" + resetUnlock + ", settingsPut=" + settingsPut
                + ", providerBridge=" + providerBridge + ")");
    }

    private static boolean isGuardActive(Context context) {
        if (context == null) {
            return false;
        }
        ThemePreferences.ModuleOptions module = ThemePreferences.readModule(context);
        return module.enabled() && ThemePreferences.readLockSystemApplyGuard(context);
    }

    static boolean isUnlockTargetAllowed(String currentPkg, String newPkg) {
        if (newPkg != null && newPkg.equals(currentPkg)) {
            return true;
        }
        return newPkg != null && UNLOCK_TARGET_WHITELIST.contains(newPkg);
    }

    private static Context resolveContext(Object candidate) {
        if (candidate instanceof Context ctx) {
            return ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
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

    private static void showToast(Context context, String message) {
        Context app = resolveContext(context);
        if (app == null || message == null || message.isEmpty()) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (message.equals(lastToastText) && now - lastToastMs < 2000L) {
            return;
        }
        lastToastText = message;
        lastToastMs = now;
        MAIN.post(() -> {
            try {
                Toast.makeText(app, message, Toast.LENGTH_LONG).show();
            } catch (RuntimeException ignored) {
            }
        });
    }

    private static boolean installPrimaryApplyHook(ClassLoader loader) {
        try {
            Class<?> normalApply = Class.forName(NORMAL_APPLY_CLASS, false, loader);
            Class<?> applyDataClass = Class.forName(APPLY_DATA_INTERFACE, false, loader);
            Class<?> continuationClass = Class.forName("kotlin.coroutines.Continuation", false, loader);

            Method applyTheme = normalApply.getDeclaredMethod(
                    "f", normalApply, applyDataClass, continuationClass);
            applyTheme.setAccessible(true);
            Method getContext = normalApply.getDeclaredMethod("g");
            getContext.setAccessible(true);

            XposedBridge.hookMethod(applyTheme, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Context ctx = null;
                    try {
                        ctx = resolveContext(getContext.invoke(param.args[0]));
                    } catch (Throwable ignored) {
                        ctx = resolveContext(null);
                    }
                    if (!isGuardActive(ctx)) {
                        return;
                    }
                    param.setResult(Boolean.TRUE);
                    showToast(ctx, "当前主题已锁定，已拦截主题切换（预设已保存）");
                    XposedBridge.log("NotificationGlass: WallpapersApplyGuard intercepted NormalWallpaperThemeApply.f (theme locked)");
                }
            });
            return true;
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: WallpapersApplyGuard primary hook unavailable");
            XposedBridge.log(error);
            return false;
        }
    }

    private static boolean installRepoInUseHooks(ClassLoader loader) {
        boolean hooked = false;
        try {
            Class<?> repoClass = Class.forName(THEME_REPO_IMPL_CLASS, false, loader);
            Class<?> themeDataClass = Class.forName(THEME_DATA_CLASS, false, loader);
            Class<?> themeDataArrayClass = java.lang.reflect.Array.newInstance(themeDataClass, 0).getClass();
            Class<?> continuationClass = Class.forName("kotlin.coroutines.Continuation", false, loader);
            Method setInUse = themeDataClass.getMethod("setInUse", boolean.class);

            try {
                Method addTheme = repoClass.getDeclaredMethod(
                        "addTheme", themeDataClass, boolean.class, continuationClass);
                addTheme.setAccessible(true);
                XposedBridge.hookMethod(addTheme, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Context ctx = resolveContext(null);
                        if (!isGuardActive(ctx)) {
                            return;
                        }
                        if (param.args[0] != null) {
                            try {
                                setInUse.invoke(param.args[0], Boolean.FALSE);
                            } catch (Throwable ignored) {
                            }
                        }
                        param.args[1] = Boolean.FALSE;
                        XposedBridge.log("NotificationGlass: WallpapersApplyGuard kept inUse=false on addTheme");
                    }
                });
                hooked = true;
            } catch (Throwable error) {
                XposedBridge.log(error);
            }

            try {
                Method updateTheme = repoClass.getDeclaredMethod(
                        "updateInspirationTheme", themeDataArrayClass, continuationClass);
                updateTheme.setAccessible(true);
                XposedBridge.hookMethod(updateTheme, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Context ctx = resolveContext(null);
                        if (!isGuardActive(ctx) || !(param.args[0] instanceof Object[] items)) {
                            return;
                        }
                        for (Object item : items) {
                            if (item != null) {
                                try {
                                    setInUse.invoke(item, Boolean.FALSE);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        XposedBridge.log("NotificationGlass: WallpapersApplyGuard kept inUse=false on updateInspirationTheme");
                    }
                });
                hooked = true;
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: WallpapersApplyGuard repo inUse hooks unavailable");
            XposedBridge.log(error);
        }
        return hooked;
    }

    private static boolean installResetUnlockHook(ClassLoader loader) {
        try {
            Class<?> utils = Class.forName(WALLPAPER_UTILS_CLASS, false, loader);
            Method resetUnlock = utils.getDeclaredMethod("s", Context.class);
            resetUnlock.setAccessible(true);
            XposedBridge.hookMethod(resetUnlock, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Context ctx = resolveContext(param.args[0]);
                    if (!isGuardActive(ctx)) {
                        return;
                    }
                    param.setResult(null);
                    showToast(ctx, "当前主题已锁定，已拦截锁屏重置");
                    XposedBridge.log("NotificationGlass: WallpapersApplyGuard blocked h1.s resetUnlockStyle");
                }
            });
            return true;
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: WallpapersApplyGuard h1.s hook unavailable");
            XposedBridge.log(error);
            return false;
        }
    }

    private static boolean installSettingsPutGuard() {
        XC_MethodHook guard = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!(param.args[1] instanceof String key) || !UNLOCK_CHANGE_PKG.equals(key)) {
                    return;
                }
                Context ctx = resolveContext(null);
                if (!isGuardActive(ctx)) {
                    return;
                }
                String newValue = param.args[2] instanceof String s ? s : null;
                String currentPkg = null;
                try {
                    currentPkg = Settings.System.getString(
                            ctx.getContentResolver(), UNLOCK_CHANGE_PKG);
                } catch (RuntimeException ignored) {
                }
                if (isUnlockTargetAllowed(currentPkg, newValue)) {
                    return;
                }
                param.setResult(Boolean.FALSE);
                showToast(ctx, "当前主题已锁定，已拦截底层主题切换");
                XposedBridge.log("NotificationGlass: WallpapersApplyGuard blocked Settings.System.putString("
                        + UNLOCK_CHANGE_PKG + "=" + newValue + ")");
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

    private static boolean installProviderBridge(ClassLoader loader) {
        try {
            Class<?> providerClass = Class.forName(THEME_PROVIDER_CLASS, false, loader);
            Method callMethod = providerClass.getDeclaredMethod(
                    "call", String.class, String.class, Bundle.class);
            callMethod.setAccessible(true);
            XposedBridge.hookMethod(callMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.args[0] instanceof String method)) {
                        return;
                    }
                    if (!METHOD_LIST_THEMES.equals(method)
                            && !METHOD_GET_THUMB.equals(method)
                            && !METHOD_APPLY_LOCK_STYLE.equals(method)
                            && !METHOD_GET_DESKTOP_WALLPAPER.equals(method)
                            && !METHOD_APPLY_THEME_AOD.equals(method)
                            && !METHOD_APPLY_PANORAMIC_AOD.equals(method)) {
                        return;
                    }
                    ContentProvider provider = (ContentProvider) param.thisObject;
                    if (!SYSTEM_UI_PKG.equals(provider.getCallingPackage())) {
                        param.setThrowable(new SecurityException("SystemUI only"));
                        return;
                    }
                    Context ctx = resolveContext(provider.getContext());
                    String arg = param.args[1] instanceof String s ? s : "";
                    Bundle result = handleProviderCall(loader, ctx, method, arg);
                    param.setResult(result);
                }
            });
            return true;
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: WallpapersApplyGuard provider bridge unavailable");
            XposedBridge.log(error);
            return false;
        }
    }

    private static Bundle handleProviderCall(ClassLoader loader, Context ctx, String method, String arg) {
        Bundle out = new Bundle();
        if (ctx == null) {
            out.putString("error", "壁纸服务上下文不可用");
            return out;
        }
        long token = Binder.clearCallingIdentity();
        try {
            if (METHOD_LIST_THEMES.equals(method)) {
                return buildThemesListBundle(loader, ctx);
            }
            boolean desktopPreview = METHOD_GET_THUMB.equals(method) && arg.startsWith("desktop:");
            int themeId = parseThemeId(desktopPreview ? arg.substring("desktop:".length()) : arg);
            if (themeId < 0) {
                out.putString("error", "无效的主题编号");
                return out;
            }
            if (METHOD_GET_THUMB.equals(method)) {
                WallpaperSources sources = thumbnails.get(themeId);
                if (sources == null) {
                    buildThemesListBundle(loader, ctx);
                    sources = thumbnails.get(themeId);
                }
                if (sources != null) {
                    for (WallpaperSource source : sources.ordered(ctx, desktopPreview, true)) {
                        byte[] bytes = sources.encode(loader, ctx, source, true);
                        if (bytes != null) {
                            out.putByteArray("thumb_bytes", bytes);
                            return out;
                        }
                    }
                }
                out.putString("error", "缩略图不可用");
                return out;
            }
            if (METHOD_APPLY_LOCK_STYLE.equals(method)) {
                // Re-read on click. A preset can be edited or deleted while the grid is open.
                for (Object item : queryAllThemesSync(loader, ctx)) {
                    if (item != null && themeId == themeIdOf(item)) {
                        String style = lockStyle(item);
                        if (style == null || style.isEmpty() || style.length() > 65536) {
                            out.putString("error", "预设锁屏配置为空或过大");
                            return out;
                        }
                        out.putString("style_data", style);
                        out.putInt("theme_id", themeId);
                        populateStyleExtras(loader, ctx, item, out);
                        populatePresetWallpaper(loader, ctx, item, themeId, out);
                        return out;
                    }
                }
                out.putString("error", "未找到对应的系统主题预设");
            }
            if (METHOD_GET_DESKTOP_WALLPAPER.equals(method)) {
                for (Object item : queryAllThemesSync(loader, ctx)) {
                    if (item != null && themeId == themeIdOf(item)) {
                        out.putInt("theme_id", themeId);
                        populateDesktopWallpaper(loader, ctx, item, themeId, out);
                        return out;
                    }
                }
                out.putString("error", "未找到对应的系统主题预设");
                return out;
            }
            if (METHOD_APPLY_THEME_AOD.equals(method) || METHOD_APPLY_PANORAMIC_AOD.equals(method)) {
                boolean panoramic = METHOD_APPLY_PANORAMIC_AOD.equals(method);
                for (Object item : queryAllThemesSync(loader, ctx)) {
                    if (item != null && themeId == themeIdOf(item)) {
                        if (panoramic) {
                            applyPanoramicAodOnly(loader, ctx, item);
                        } else {
                            applyThemeAodOnly(loader, ctx, item);
                        }
                        out.putBoolean("applied", true);
                        out.putInt("theme_id", themeId);
                        XposedBridge.log("NotificationGlass: WallpapersApplyGuard applied "
                                + (panoramic ? "panoramic" : "theme") + " AOD for id=" + themeId);
                        return out;
                    }
                }
                out.putString("error", "未找到对应的系统主题预设");
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: provider bridge call failed: " + method);
            XposedBridge.log(error);
            out.putString("error", error.getMessage() != null ? error.getMessage() : "壁纸服务调用失败");
        } finally {
            Binder.restoreCallingIdentity(token);
        }
        return out;
    }

    private static Bundle buildThemesListBundle(ClassLoader loader, Context ctx) throws Throwable {
        List<?> themes = queryAllThemesSync(loader, ctx);
        Bundle out = new Bundle();
        JSONArray array = new JSONArray();
        int inUseId = -1;
        Map<Integer, WallpaperSources> paths = new HashMap<>();
        if (themes != null && !themes.isEmpty()) {
            for (Object item : themes) {
                int id = themeIdOf(item);
                if (id < 0) continue;
                boolean inUse = Boolean.TRUE.equals(invokeOptional(item, "getInUse"));
                int rank = invokeOptional(item, "getRank") instanceof Number n ? n.intValue() : 0;
                long updateTime = invokeOptional(item, "getUpdateTime") instanceof Number n ? n.longValue() : 0;
                paths.put(id, new WallpaperSources(item, id));
                if (inUse && inUseId < 0) {
                    inUseId = id;
                }
                JSONObject obj = new JSONObject();
                obj.put("id", id);
                obj.put("rank", rank);
                obj.put("inUse", inUse);
                obj.put("updateTime", updateTime);
                obj.put("hasThumb", true); // A directory-only theme can still provide a preview.
                Object widget = invokeOptional(invokeOptional(item, "getInspirationTheme"), "getLockWidget");
                obj.put("style_key", SystemLockStyleBridge.styleKey(getOptionalString(widget, "getStyleData")));
                array.put(obj);
            }
        }
        thumbnails = paths;
        out.putString("themes_json", array.toString());
        out.putInt("in_use_id", inUseId);
        return out;
    }

    private static List<?> queryAllThemesSync(ClassLoader loader, Context ctx) throws Throwable {
        Class<?> repoClass = Class.forName(THEME_REPO_IMPL_CLASS, false, loader);
        Field companionField = repoClass.getField("Companion");
        Object companion = companionField.get(null);
        Method getInstance = companion.getClass().getMethod("a", Context.class);
        Object repo = getInstance.invoke(companion, ctx);

        Field daoField = repoClass.getDeclaredField("d");
        daoField.setAccessible(true);
        Object dao = daoField.get(repo);

        Class<?> continuationClass = Class.forName("kotlin.coroutines.Continuation", false, loader);
        Class<?> emptyCtxClass = Class.forName("kotlin.coroutines.EmptyCoroutineContext", false, loader);
        Object emptyCtx = emptyCtxClass.getField("INSTANCE").get(null);

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Object> resultRef = new AtomicReference<>();
        Object continuation = Proxy.newProxyInstance(loader, new Class<?>[]{continuationClass},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("getContext".equals(name)) {
                        return emptyCtx;
                    }
                    if ("resumeWith".equals(name)) {
                        resultRef.set(args != null && args.length > 0 ? args[0] : null);
                        latch.countDown();
                        return null;
                    }
                    return null;
                });

        Method getAllThemes = dao.getClass().getMethod("getAllThemes", continuationClass);
        Object immediate = getAllThemes.invoke(dao, continuation);
        if (immediate instanceof List<?> list) {
            return list;
        }
        if (latch.await(6, TimeUnit.SECONDS)) {
            Object value = resultRef.get();
            if (value instanceof List<?> list) {
                return list;
            }
        }
        throw new IllegalStateException("读取系统主题失败或超时");
    }

    private static void applyThemeAodOnly(ClassLoader loader, Context ctx, Object item) throws Throwable {
        Class<?> sceneClass = Class.forName(AOD_APPLY_SCENE_CLASS, false, loader);
        Class<?> themeDataClass = Class.forName(THEME_DATA_CLASS, false, loader);
        Object scene = sceneClass.getDeclaredConstructor().newInstance();
        Method applySync = sceneClass.getDeclaredMethod("b", Context.class, themeDataClass);
        applySync.setAccessible(true);
        applySync.invoke(scene, ctx, item);
    }

    private static void applyPanoramicAodOnly(ClassLoader loader, Context ctx, Object item) throws Throwable {
        Object aodStyle = null;
        Field aodTypeField = null;
        Integer originalType = null;
        try {
            Object theme = item.getClass().getMethod("getInspirationTheme").invoke(item);
            if (theme != null) {
                aodStyle = theme.getClass().getMethod("getAodStyle").invoke(theme);
                if (aodStyle != null) {
                    aodTypeField = aodStyle.getClass().getDeclaredField("aodType");
                    aodTypeField.setAccessible(true);
                    originalType = aodTypeField.getInt(aodStyle);
                    if (originalType != 2) {
                        aodTypeField.setInt(aodStyle, 2);
                    }
                }
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
        try {
            applyThemeAodOnly(loader, ctx, item);
        } finally {
            if (aodStyle != null && aodTypeField != null && originalType != null && originalType != 2) {
                try {
                    aodTypeField.setInt(aodStyle, originalType);
                } catch (Throwable ignored) {
                }
            }
        }
        ContentResolver cr = ctx.getContentResolver();
        Settings.Secure.putInt(cr, "Setting_AodState", 2);
        Settings.Secure.putInt(cr, "Setting_AodState_Local", 2);
        Settings.Secure.putInt(cr, "Setting_Aod_ShowWallpaper", 1);
        Settings.Secure.putInt(cr, "Origin_Setting_Aod_ShowWallpaper", 1);
    }

    private static String lockStyle(Object item) throws ReflectiveOperationException {
        Object theme = item.getClass().getMethod("getInspirationTheme").invoke(item);
        if (theme == null) return null;
        Object widget = theme.getClass().getMethod("getLockWidget").invoke(theme);
        return widget == null ? null : (String) widget.getClass().getMethod("getStyleData").invoke(widget);
    }

    private static void populateStyleExtras(ClassLoader loader, Context ctx, Object item, Bundle out) {
        try {
            Object theme = item.getClass().getMethod("getInspirationTheme").invoke(item);
            if (theme == null) {
                return;
            }
            Object lockWp = theme.getClass().getMethod("getLockWallpaperStyle").invoke(theme);
            if (lockWp == null) {
                return;
            }
            Class<?> lockWpClass = lockWp.getClass();
            boolean verticalDepth = Boolean.TRUE.equals(lockWpClass.getMethod("isVerticalShowDepth").invoke(lockWp));
            boolean horizontalDepth = Boolean.TRUE.equals(lockWpClass.getMethod("isHorizontalShowDepth").invoke(lockWp));
            boolean tiltBlur = Boolean.TRUE.equals(lockWpClass.getMethod("getTiltShiftBlurEnable").invoke(lockWp));
            Object blurParams = lockWpClass.getMethod("getBlurParams").invoke(lockWp);
            Object matrixObj = lockWpClass.getMethod("getLockWallpaperImageMatrix").invoke(lockWp);
            out.putBoolean("vertical_depth", verticalDepth);
            out.putBoolean("horizontal_depth", horizontalDepth);
            boolean blur = blurParams != null
                    && Boolean.TRUE.equals(blurParams.getClass().getMethod("isBlurEnable").invoke(blurParams));
            Method effectGetter = lockWpClass.getMethod("getEffectMaterial");
            Object effect = effectGetter.invoke(lockWp);
            Object companion = effectGetter.getReturnType().getField("Companion").get(null);
            Object none = companion.getClass().getMethod("getNoEffect").invoke(companion);
            boolean threeD = Boolean.TRUE.equals(lockWpClass.getMethod("isThreeDimenSwitchOn").invoke(lockWp));
            out.putBoolean("blur_or_filtered", tiltBlur || blur || threeD || (effect != null && !effect.equals(none)));
            if (matrixObj instanceof String matrix && !matrix.isEmpty()) {
                out.putString("lock_wallpaper_matrix", matrix);
            }
            Object bg = lockWpClass.getMethod("getBackgroundStyle").invoke(lockWp);
            if (bg != null) {
                Class<?> bgClass = bg.getClass();
                String coreWithSup = asNonEmptyString(bgClass.getMethod("getAiUnitCoreWallpaperWithSupplement").invoke(bg));
                String corePlain = asNonEmptyString(bgClass.getMethod("getAiUnitCoreWallpaper").invoke(bg));
                String aiCore = coreWithSup != null ? coreWithSup : corePlain;
                String sticky = asNonEmptyString(bgClass.getMethod("getFashionStickyUri").invoke(bg));
                String landSticky = asNonEmptyString(bgClass.getMethod("getLandFashionStickyUri").invoke(bg));
                if (aiCore != null) {
                    grantSystemUiRead(ctx, aiCore);
                    out.putString("ai_unit_core_uri", aiCore);
                }
                if (sticky != null) {
                    grantSystemUiRead(ctx, sticky);
                    out.putString("sticky_uri", sticky);
                }
                if (landSticky != null) {
                    grantSystemUiRead(ctx, landSticky);
                    out.putString("land_sticky_uri", landSticky);
                }
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static void populatePresetWallpaper(
            ClassLoader loader, Context ctx, Object item, int themeId, Bundle out) {
        // Real lock styles must never receive a preview with a baked-in clock.
        WallpaperSources sources = new WallpaperSources(item, themeId);
        String fallbackUri = null;
        for (WallpaperSource source : sources.ordered(ctx, false, false)) {
            byte[] jpeg = sources.encode(loader, ctx, source, false);
            if (jpeg != null) {
                out.putByteArray("preset_wallpaper_jpeg", jpeg);
                return;
            }
            if (fallbackUri == null && source.path().startsWith("content://")) {
                fallbackUri = source.path();
            }
        }
        if (fallbackUri != null) {
            grantSystemUiRead(ctx, fallbackUri);
            out.putString("preset_wallpaper_uri", fallbackUri);
        } else {
            XposedBridge.log("NotificationGlass: no clean lock wallpaper for theme=" + themeId);
        }
    }

    private static final Map<Class<?>, Map<String, java.lang.reflect.Member>> THEME_PROPERTIES =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static Map<String, java.lang.reflect.Member> themeProperties(Class<?> type) {
        return THEME_PROPERTIES.computeIfAbsent(type, cls -> {
            Map<String, java.lang.reflect.Member> properties = new HashMap<>();
            try {
                for (Method method : cls.getMethods()) {
                    if (method.getParameterCount() == 0 && method.getName().startsWith("get")
                            && !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                        properties.put(method.getName(), method);
                    }
                }
            } catch (LinkageError | SecurityException ignored) {}
            try {
                for (Field field : cls.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                    String name = field.getName();
                    properties.putIfAbsent("get" + Character.toUpperCase(name.charAt(0)) + name.substring(1), field);
                }
            } catch (LinkageError | SecurityException ignored) {}
            return properties;
        });
    }

    private static Object invokeOptional(Object target, String methodName) {
        if (target == null) return null;
        try {
            java.lang.reflect.Member member = themeProperties(target.getClass()).get(methodName);
            if (member instanceof Method getter) {
                if (!java.lang.reflect.Modifier.isPublic(getter.getDeclaringClass().getModifiers())) {
                    getter.setAccessible(true);
                }
                return getter.invoke(target);
            }
            if (member instanceof Field field) {
                field.setAccessible(true);
                return field.get(target);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        return null;
    }

    private static int themeIdOf(Object item) {
        for (String getter : new String[]{"getId", "getThemeId"}) {
            Object value = invokeOptional(item, getter);
            int id = value == null ? -1 : parseThemeId(value.toString());
            if (id >= 0) return id;
        }
        return -1;
    }

    private static void populateDesktopWallpaper(
            ClassLoader loader, Context ctx, Object item, int themeId, Bundle out) {
        WallpaperSources sources = new WallpaperSources(item, themeId);
        List<WallpaperSource> candidates = sources.ordered(ctx, true, false);
        for (WallpaperSource source : candidates) {
            byte[] jpeg = sources.encode(loader, ctx, source, false);
            if (jpeg != null) {
                out.putByteArray("desktop_wallpaper_jpeg", jpeg);
                return;
            }
        }
        XposedBridge.log("NotificationGlass: theme=" + themeId + " no decodable wallpaper, candidates="
                + candidates.size());
        out.putString("error", candidates.isEmpty() ? "该系统主题没有壁纸或缩略图"
                : "主题壁纸读取失败，所有候选图片均无法解码或压缩");
    }

    private enum ImageKind { DESKTOP, LOCK, THUMB }
    private record WallpaperSource(String path, ImageKind kind, int rank, boolean cropped,
            boolean explicit, long modified) {}

    // Keep paths, not ColorOS model objects or decoded bitmaps, between thumbnail calls.
    private static final class WallpaperSources {
        final int themeId;
        final Map<String, WallpaperSource> refs = new LinkedHashMap<>();
        final Set<String> otherPaths = new LinkedHashSet<>();
        final String desktopMatrix;
        final String lockMatrix;
        final Rect desktopCrop;
        final Rect lockCrop;

        WallpaperSources(Object item, int id) {
            themeId = id;
            Object theme = invokeOptional(item, "getInspirationTheme");
            List<Object> holders = new ArrayList<>();
            for (Object root : new Object[]{item, theme}) {
                if (root == null) continue;
                holders.add(root);
                for (String getter : new String[]{"getHomeWallpaperStyle", "getDesktopWallpaperStyle",
                        "getLockWallpaperStyle"}) {
                    Object style = invokeOptional(root, getter);
                    if (style == null) continue;
                    holders.add(style);
                    Object bg = invokeOptional(style, "getBackgroundStyle");
                    if (bg != null) holders.add(bg);
                }
            }
            desktopCrop = firstCrop(holders, true);
            lockCrop = firstCrop(holders, false);
            desktopMatrix = firstValue(holders, "getHomeWallpaperImageMatrix", "getDesktopWallpaperImageMatrix",
                    "getOtherHomeWallpaperImageMatrix", "getOtherDesktopWallpaperImageMatrix",
                    "getOtherDesktopWallpaperMatrix", "getHomeWallpaperMatrix", "getDesktopWallpaperMatrix");
            lockMatrix = firstValue(holders, "getLockWallpaperImageMatrix", "getOtherLockWallpaperImageMatrix");
            for (Object holder : holders) {
                fields(holder, ImageKind.DESKTOP, 1, "getHomeWallpaperCrop", "getDesktopWallpaperCrop");
                fields(holder, ImageKind.DESKTOP, 2, "getHomeWallpaper", "getDesktopWallpaper",
                        "getHomeWallpaperUri", "getDesktopWallpaperUri");
                fields(holder, ImageKind.DESKTOP, 3, "getHomeWallpaperCropWithSupplement",
                        "getDesktopWallpaperCropWithSupplement", "getDesktopWallpaperTemp");
                fields(holder, ImageKind.DESKTOP, 4, "getLivePhotoDesktopImage");
                fields(holder, ImageKind.LOCK, 1, "getLockWallpaperCrop");
                fields(holder, ImageKind.LOCK, 2, "getLockWallpaper", "getLockWallpaperUri");
                fields(holder, ImageKind.LOCK, 3, "getWithoutClockWallpaper");
                fields(holder, ImageKind.LOCK, 4, "getLockWallpaperCropWithSupplement");
                fields(holder, ImageKind.THUMB, 1, "getOriginThumbnail");
                fields(holder, ImageKind.THUMB, 2, "getHomeThumbnailWallpaper", "getHomeThumbnail");
                fields(holder, ImageKind.THUMB, 3, "getThumbnail");
                fields(holder, ImageKind.THUMB, 4, "getOutThumbnail");
                for (String getter : themeProperties(holder.getClass()).keySet()) {
                    String name = getter.toLowerCase(java.util.Locale.ROOT);
                    if (!name.contains("wallpaper") && !name.contains("thumbnail")
                            && !name.contains("livephoto") && !name.contains("background")) continue;
                    String path = getOptionalString(holder, getter);
                    if (path != null && path.contains("/") && !refs.containsKey(path)) otherPaths.add(path);
                }
            }
        }

        private void fields(Object holder, ImageKind kind, int rank, String... getters) {
            for (String getter : getters) {
                String path = getOptionalString(holder, getter);
                if (path == null) continue;
                otherPaths.add(path);
                String name = baseName(path);
                if (excludedImage(name)) continue;
                int thumbRank = thumbnailRank(name);
                if (thumbRank != Integer.MAX_VALUE || kind == ImageKind.THUMB) {
                    refs.putIfAbsent(path, new WallpaperSource(path, ImageKind.THUMB,
                            thumbRank == Integer.MAX_VALUE ? rank : thumbRank, true, true, 0));
                    continue;
                }
                if (isPreview(name)) continue;
                int known = kind == ImageKind.DESKTOP ? cleanDesktopWallpaperRank(name) : cleanLockWallpaperRank(name);
                if (known == Integer.MAX_VALUE && (cleanDesktopWallpaperRank(name) != Integer.MAX_VALUE
                        || cleanLockWallpaperRank(name) != Integer.MAX_VALUE)) continue;
                // Explicit wallpaper getters may use opaque filenames with no ColorOS prefix.
                refs.putIfAbsent(path, new WallpaperSource(path, kind,
                        known == Integer.MAX_VALUE ? rank : known, rank == 1 || known == 1, true, 0));
            }
        }

        List<WallpaperSource> ordered(Context ctx, boolean desktop, boolean preview) {
            Map<String, WallpaperSource> all = new LinkedHashMap<>(refs);
            Set<File> dirs = new LinkedHashSet<>();
            File own = themeResourceFile(ctx, String.valueOf(themeId));
            if (own != null) dirs.add(own);
            for (String path : otherPaths) {
                File dir = extractThemeResourceDir(ctx, path);
                if (dir != null) dirs.add(dir);
                addNamedSource(all, path, 0);
            }
            for (File dir : dirs) {
                scan(all, dir);
                File live = new File(dir, "live_photo");
                if (inside(dir, live)) scan(all, live);
            }
            List<WallpaperSource> result = new ArrayList<>();
            for (WallpaperSource source : all.values()) {
                if (desktop || source.kind() == ImageKind.LOCK || (preview && source.kind() == ImageKind.THUMB)) {
                    result.add(source);
                }
            }
            String timestamp = null;
            for (WallpaperSource source : refs.values()) {
                if (source.kind() == (desktop ? ImageKind.DESKTOP : ImageKind.LOCK)) {
                    timestamp = extractTrailingDigits(source.path());
                    if (timestamp != null) break;
                }
            }
            final String preferred = timestamp;
            result.sort(Comparator.comparingInt((WallpaperSource s) ->
                            !desktop && preview && s.kind() == ImageKind.THUMB ? -1 : s.kind().ordinal())
                    .thenComparingInt(s -> !desktop && preview && s.kind() == ImageKind.THUMB && s.rank() == 3
                            ? 0 : s.rank())
                    .thenComparing(s -> !s.explicit())
                    .thenComparing(s -> preferred != null && !preferred.equals(extractTrailingDigits(s.path())))
                    .thenComparing(Comparator.comparingLong(WallpaperSource::modified).reversed())
                    .thenComparing(WallpaperSource::path));
            return result;
        }

        private static void scan(Map<String, WallpaperSource> all, File dir) {
            File[] files = dir.listFiles();
            if (files == null) return;
            for (File file : files) {
                if (file.isFile() && file.length() > 0 && file.canRead() && inside(dir, file)) {
                    addNamedSource(all, file.getAbsolutePath(), file.lastModified());
                }
            }
        }

        private static void addNamedSource(Map<String, WallpaperSource> all, String path, long modified) {
            if (all.containsKey(path)) return;
            String name = baseName(path);
            int rank = cleanDesktopWallpaperRank(name);
            ImageKind kind = ImageKind.DESKTOP;
            if (rank == Integer.MAX_VALUE) {
                rank = cleanLockWallpaperRank(name);
                kind = ImageKind.LOCK;
            }
            if (rank == Integer.MAX_VALUE) {
                rank = thumbnailRank(name);
                kind = ImageKind.THUMB;
            }
            if (rank != Integer.MAX_VALUE) {
                all.put(path, new WallpaperSource(path, kind, rank, rank == 1 || kind == ImageKind.THUMB,
                        false, modified));
            }
        }

        byte[] encode(ClassLoader loader, Context ctx, WallpaperSource source, boolean preview) {
            String matrix = source.kind() == ImageKind.DESKTOP ? desktopMatrix : lockMatrix;
            try {
                Rect crop = source.kind() == ImageKind.DESKTOP ? desktopCrop : lockCrop;
                byte[] jpeg = encodePresetWallpaper(loader, ctx, source.path(), source.cropped() ? null : crop,
                        source.cropped() ? null : matrix, source.cropped(), preview);
                if (preview) return jpeg;
                if (jpeg != null) {
                    XposedBridge.log("NotificationGlass: theme=" + themeId + " source=" + source.kind()
                            + " rank=" + source.rank() + " file=" + baseName(source.path()));
                    return jpeg;
                }
            } catch (RuntimeException | OutOfMemoryError failure) {
                XposedBridge.log("NotificationGlass: wallpaper candidate failed: " + failure);
            }
            return null;
        }
    }

    private static String firstValue(List<Object> holders, String... getters) {
        for (String getter : getters) {
            for (Object holder : holders) {
                String value = getOptionalString(holder, getter);
                if (value != null) return value;
            }
        }
        return null;
    }

    private static String getOptionalString(Object target, String methodName) {
        Object value = invokeOptional(target, methodName);
        if (value instanceof Matrix matrix) {
            float[] values = new float[9];
            matrix.getValues(values);
            return java.util.Arrays.toString(values);
        }
        if (value instanceof android.net.Uri || value instanceof File) value = value.toString();
        return asNonEmptyString(value);
    }

    private static String baseName(String ref) {
        String path = ref.contains("://") ? android.net.Uri.parse(ref).getPath() : ref;
        if (path == null) return "";
        return path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
    }

    private static boolean inside(File parent, File child) {
        try {
            return child.getCanonicalPath().startsWith(parent.getCanonicalPath() + File.separator);
        } catch (java.io.IOException | SecurityException invalid) {
            return false;
        }
    }

    private static File themeResourceFile(Context ctx, String relative) {
        if (relative.isEmpty() || relative.contains("\\") || relative.indexOf('\0') >= 0) return null;
        String[] parts = relative.split("/");
        if (parts.length == 0 || !parts[0].matches("[0-9]+")) return null;
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return null;
        }
        File root = new File(ctx.getFilesDir(), "theme_resource");
        File dir = new File(root, parts[0]);
        File file = new File(root, relative);
        return inside(root, dir) && (parts.length == 1 || inside(dir, file)) ? file : null;
    }

    private static String themeRelativePath(String ref) {
        android.net.Uri uri = android.net.Uri.parse(ref);
        if ("content".equals(uri.getScheme())
                && !"com.oplus.wallpapers.fileProvider".equalsIgnoreCase(uri.getAuthority())) return null;
        String path = uri.getPath();
        if (path == null) return null;
        for (String marker : new String[]{"theme_path/", "theme_resource/"}) {
            int i = path.indexOf(marker);
            if (i >= 0 && (i == 0 || path.charAt(i - 1) == '/')) return path.substring(i + marker.length());
        }
        return null;
    }

    private static File extractThemeResourceDir(Context ctx, String ref) {
        String relative = themeRelativePath(ref);
        if (relative != null) {
            if (themeResourceFile(ctx, relative) == null) return null;
            return themeResourceFile(ctx, relative.split("/", 2)[0]);
        }
        // Older presets store an absolute file path alongside the other wallpaper files.
        String path = ref.startsWith("file://") ? android.net.Uri.parse(ref).getPath() : ref;
        if (path == null || !path.startsWith("/")) return null;
        File parent = new File(path).getParentFile();
        return parent != null && parent.isDirectory() && inside(ctx.getFilesDir(), parent) ? parent : null;
    }

    private static String extractTrailingDigits(String ref) {
        String name = baseName(ref);
        int end = name.lastIndexOf('.');
        if (end < 0) end = name.length();
        int start = end;
        while (start > 0 && Character.isDigit(name.charAt(start - 1))) start--;
        return end - start >= 10 ? name.substring(start, end) : null;
    }

    private static boolean excludedImage(String raw) {
        String name = raw.toLowerCase(java.util.Locale.ROOT);
        return name.isEmpty() || name.contains("aod_") || name.contains("ai_unit_core")
                || name.contains("foreground") || name.contains("matting") || name.contains("depth")
                || name.contains("mask") || name.contains("shadow") || name.startsWith("pad_")
                || name.contains("material") || name.contains("sticky") || name.contains("filelist")
                || name.endsWith(".mp4") || name.endsWith(".json");
    }

    private static boolean isPreview(String raw) {
        String name = raw.toLowerCase(java.util.Locale.ROOT);
        return name.contains("thumb") || name.contains("preview");
    }

    private static int thumbnailRank(String raw) {
        if (excludedImage(raw)) return Integer.MAX_VALUE;
        String name = raw.toLowerCase(java.util.Locale.ROOT);
        if (name.startsWith("origin_thumbnail")) return 1;
        if (name.startsWith("home_thumbnail_wallpaper")) return 2;
        if (name.startsWith("thumbnail")) return 3;
        if (name.startsWith("out_thumbnail")) return 4;
        return Integer.MAX_VALUE;
    }

    private static int cleanDesktopWallpaperRank(String rawName) {
        if (rawName == null || rawName.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        String name = rawName.toLowerCase(java.util.Locale.US);
        if (excludedImage(name) || isPreview(name) || name.contains("lockscreen_")
                || name.contains("without_clock")) return Integer.MAX_VALUE;
        if (name.startsWith("cropped_home_wallpaper")
                && !name.contains("supplement") && !name.contains("_temp_")) {
            return 1;
        }
        if ((name.startsWith("desktop_wallpaper") || name.startsWith("home_wallpaper"))
                && !name.contains("_temp_") && !name.contains("supplement")) {
            return 2;
        }
        if (name.startsWith("cropped_home_wallpaper") || name.startsWith("desktop_wallpaper")
                || name.startsWith("home_wallpaper")) {
            return 3;
        }
        if (name.startsWith("live_photo_desktop_image")) {
            return 4;
        }
        return Integer.MAX_VALUE;
    }

    private static int cleanLockWallpaperRank(String rawName) {
        if (rawName == null || rawName.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        String name = rawName.toLowerCase(java.util.Locale.US);
        if (excludedImage(name) || isPreview(name) || name.contains("desktop_")
                || name.contains("home_")) return Integer.MAX_VALUE;
        // ColorOS canonical pre-cropped static lockscreen wallpaper (exact match to preview framing).
        if (name.startsWith("cropped_lockscreen_wallpaper")
                && !name.contains("supplement") && !name.contains("_temp_")) {
            return 1;
        }
        // Raw lockscreen wallpaper (can be cropped with lockCropHints / lockWallpaperImageMatrix).
        if (name.startsWith("lockscreen_wallpaper")
                && !name.contains("_temp_") && !name.contains("supplement")) {
            return 2;
        }
        if (name.startsWith("without_clock_wallpaper")
                && !name.contains("_temp_") && !name.contains("supplement")) {
            return 3;
        }
        // Supplemented bleed variants only as fallback (carry extra margins for engine parallax).
        if (name.startsWith("cropped_lockscreen_wallpaper_with_supplement")
                && !name.contains("no_effect") && !name.contains("_temp_")) {
            return 4;
        }
        if (name.startsWith("cropped_lockscreen_wallpaper_with_supplement")) {
            return 5;
        }
        if (name.startsWith("lockscreen_wallpaper") || name.startsWith("cropped_lockscreen_wallpaper")
                || name.startsWith("without_clock_wallpaper") || name.startsWith("live_photo_lockscreen_image")
                || name.startsWith("live_photo_lock_image")) {
            return 6;
        }
        return Integer.MAX_VALUE;
    }

    private static int[] resolvePortraitDisplaySize(Context ctx) {
        int w = 1440;
        int h = 3168;
        if (ctx != null) {
            try {
                WindowManager wm = ctx.getSystemService(WindowManager.class);
                if (wm != null) {
                    Rect bounds = wm.getMaximumWindowMetrics().getBounds();
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        w = Math.min(bounds.width(), bounds.height());
                        h = Math.max(bounds.width(), bounds.height());
                        return new int[] {w, h};
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
                if (dm.widthPixels > 0 && dm.heightPixels > 0) {
                    w = Math.min(dm.widthPixels, dm.heightPixels);
                    h = Math.max(dm.widthPixels, dm.heightPixels);
                }
            } catch (Throwable ignored) {
            }
        }
        return new int[] {w, h};
    }

    private static Rect firstCrop(List<Object> holders, boolean desktop) {
        for (Object holder : holders) {
            Rect crop = extractPortraitCropRect(holder, desktop);
            if (crop != null) return crop;
        }
        return null;
    }

    private static Rect extractPortraitCropRect(Object item, boolean desktop) {
        if (item == null) {
            return null;
        }
        String mapMethod = desktop ? "getSystemCropHints" : "getLockCropHints";
        String jsonMethod = desktop ? "getSystemCropHintsJson" : "getLockCropHintsJson";
        try {
            Object rawMap = invokeOptional(item, mapMethod);
            if (rawMap instanceof Map<?, ?> map && !map.isEmpty()) {
                Rect portrait = null;
                Rect fallback = null;
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (!(entry.getValue() instanceof Rect rect) || rect.width() <= 0 || rect.height() <= 0) {
                        continue;
                    }
                    if (fallback == null) {
                        fallback = new Rect(rect);
                    }
                    if (entry.getKey() instanceof Point pt && pt.x < pt.y) {
                        portrait = new Rect(rect);
                        break;
                    }
                }
                if (portrait != null) {
                    return portrait;
                }
                if (fallback != null) {
                    return fallback;
                }
            }
        } catch (Throwable ignored) {
        }
        String json = getOptionalString(item, jsonMethod);
        if (json != null) {
            return parsePortraitCropHintsJson(json);
        }
        return null;
    }

    private static Rect parsePortraitCropHintsJson(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            Rect direct = parseCropRectObject(obj);
            if (direct != null) {
                return direct;
            }
            for (String key : new String[] {"portrait", "vertical", "phone", "lock"}) {
                Rect nested = parseCropRectObject(obj.optJSONObject(key));
                if (nested != null) {
                    return nested;
                }
            }
            java.util.Iterator<String> keys = obj.keys();
            Rect fallback = null;
            while (keys.hasNext()) {
                String k = keys.next();
                Rect r = parseCropRectObject(obj.optJSONObject(k));
                if (r == null) {
                    continue;
                }
                if (fallback == null) {
                    fallback = r;
                }
                if (r.width() < r.height()) {
                    return r;
                }
            }
            return fallback;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Rect parseCropRectObject(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        if (obj.has("left") && obj.has("top") && obj.has("right") && obj.has("bottom")) {
            int l = obj.optInt("left", -1);
            int t = obj.optInt("top", -1);
            int r = obj.optInt("right", -1);
            int b = obj.optInt("bottom", -1);
            if (r > l && b > t && l >= 0 && t >= 0) {
                return new Rect(l, t, r, b);
            }
        }
        return null;
    }

    private static Matrix parseValidPortraitMatrix(
            String rawMatrix, int origW, int origH, int dispW, int dispH) {
        if (rawMatrix == null || rawMatrix.isEmpty() || origW <= 0 || origH <= 0 || dispW <= 0 || dispH <= 0) {
            return null;
        }
        try {
            String segment = rawMatrix;
            // ColorOS MatrixUtil stores either JSON or comma-separated 9 floats (sometimes portrait;landscape).
            if (segment.startsWith("{")) {
                JSONObject obj = new JSONObject(segment);
                for (String key : new String[] {"portrait", "portraitMatrix", "vertical", "homeMatrix", "desktopMatrix", "lockMatrix", "matrix"}) {
                    String candidate = asNonEmptyString(obj.optString(key, ""));
                    if (candidate != null) {
                        segment = candidate;
                        break;
                    }
                }
            }
            float[] values = new float[9];
            int count = 0;
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("[-+]?(?:\\d+\\.\\d*|\\.\\d+|\\d+)(?:[eE][-+]?\\d+)?")
                    .matcher(segment);
            while (matcher.find() && count < 9) {
                float v = Float.parseFloat(matcher.group());
                if (!Float.isFinite(v)) {
                    return null;
                }
                values[count++] = v;
            }
            if (count < 9) {
                return null;
            }
            // Validate uniform non-degenerate affine matrix without extreme distortion.
            float sx = values[Matrix.MSCALE_X];
            float sy = values[Matrix.MSCALE_Y];
            float kx = values[Matrix.MSKEW_X];
            float ky = values[Matrix.MSKEW_Y];
            if (sx <= 0.05f || sy <= 0.05f || Math.abs(sx - sy) > 0.05f
                    || Math.abs(kx) > 0.02f || Math.abs(ky) > 0.02f) {
                return null;
            }
            Matrix m = new Matrix();
            m.setValues(values);
            RectF mapped = new RectF(0f, 0f, origW, origH);
            m.mapRect(mapped);
            // Only accept the matrix if the transformed wallpaper covers the portrait display viewport.
            float tolX = dispW * 0.03f;
            float tolY = dispH * 0.03f;
            if (mapped.left <= tolX && mapped.top <= tolY
                    && mapped.right >= dispW - tolX && mapped.bottom >= dispH - tolY) {
                return m;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Bitmap decodePresetSource(ClassLoader loader, Context ctx, String path, BitmapFactory.Options opts) {
        String relative = themeRelativePath(path);
        File file = relative == null ? null : themeResourceFile(ctx, relative);
        if (relative != null && file == null) return null;
        if (file == null && path.startsWith("file://")) {
            String local = android.net.Uri.parse(path).getPath();
            if (local != null) file = new File(local);
        } else if (file == null && path.startsWith("/")) {
            file = new File(path);
        }
        if (file != null) {
            try {
                if (file.isFile() && file.canRead()) {
                    Bitmap image = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
                    // Bounds-only decoding succeeds with a null Bitmap. Do not overwrite its dimensions.
                    if (image != null || (opts.inJustDecodeBounds && opts.outWidth > 0 && opts.outHeight > 0)) {
                        return image;
                    }
                }
            } catch (RuntimeException ignored) {
                // The original provider or AssetsUtil may still be able to decode this reference.
            }
        }
        return decodeThumbWithAssetsUtil(loader, ctx, path, opts);
    }

    private static byte[] encodePresetWallpaper(
            ClassLoader loader, Context ctx, String path, Rect cropHint, String matrixStr,
            boolean alreadyCropped, boolean preview) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        int[] disp = resolvePortraitDisplaySize(ctx);
        int dispW = disp[0];
        int dispH = disp[1];
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        decodePresetSource(loader, ctx, path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        int origW = bounds.outWidth;
        int origH = bounds.outHeight;
        if (cropHint != null && (cropHint.left < 0 || cropHint.top < 0
                || cropHint.right > origW || cropHint.bottom > origH)) cropHint = null;
        Matrix parsedMatrix = (!alreadyCropped && cropHint == null)
                ? parseValidPortraitMatrix(matrixStr, origW, origH, dispW, dispH) : null;

        float previewScale = preview ? Math.min(220f / dispW, 520f / dispH) : 1f;
        dispW = Math.max(1, Math.round(dispW * previewScale));
        dispH = Math.max(1, Math.round(dispH * previewScale));
        if (parsedMatrix != null && preview) parsedMatrix.postScale(previewScale, previewScale);
        // Keep enough resolution for crisp cropped/transformed portrait output without OOM.
        int targetDecodeW = cropHint != null ? Math.max(dispW * 2, origW / 2) : dispW;
        int targetDecodeH = cropHint != null ? Math.max(dispH * 2, origH / 2) : dispH;
        int sample = 1;
        while ((origW / (sample * 2)) >= targetDecodeW && (origH / (sample * 2)) >= targetDecodeH) {
            sample *= 2;
        }
        int maxEdge = preview ? 1152 : 4096;
        while (origW / sample > maxEdge || origH / sample > maxEdge) {
            sample *= 2;
        }
        while ((long) (origW / sample) * (origH / sample) > 8_000_000L) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        Bitmap bmp = null;
        for (int attempt = 0; attempt < 3 && bmp == null; attempt++) {
            opts.inSampleSize = sample;
            try {
                bmp = decodePresetSource(loader, ctx, path, opts);
            } catch (OutOfMemoryError exhausted) {
                XposedBridge.log("NotificationGlass: wallpaper memory pressure at sample=" + sample);
            }
            if (bmp == null && Math.max(origW, origH) / sample <= 512) break;
            sample *= 2;
        }
        if (bmp == null) {
            return null;
        }
        Bitmap processed = bmp;
        Bitmap scaled = null;
        String transformTag = alreadyCropped ? "precropped" : "raw";
        try {
            if (cropHint != null) {
                float sx = bmp.getWidth() / (float) origW;
                float sy = bmp.getHeight() / (float) origH;
                int left = Math.max(0, Math.min(bmp.getWidth() - 1, Math.round(cropHint.left * sx)));
                int top = Math.max(0, Math.min(bmp.getHeight() - 1, Math.round(cropHint.top * sy)));
                int right = Math.max(left + 1, Math.min(bmp.getWidth(), Math.round(cropHint.right * sx)));
                int bottom = Math.max(top + 1, Math.min(bmp.getHeight(), Math.round(cropHint.bottom * sy)));
                if (right - left >= 64 && bottom - top >= 64
                        && (left > 0 || top > 0 || right < bmp.getWidth() || bottom < bmp.getHeight())) {
                    processed = Bitmap.createBitmap(bmp, left, top, right - left, bottom - top);
                    transformTag = "cropHint(" + cropHint.left + "," + cropHint.top
                            + "," + cropHint.right + "," + cropHint.bottom + ")";
                }
            } else if (parsedMatrix != null) {
                Bitmap rendered = Bitmap.createBitmap(dispW, dispH, Bitmap.Config.ARGB_8888);
                processed = rendered;
                Canvas canvas = new Canvas(rendered);
                Matrix drawMatrix = new Matrix();
                drawMatrix.setScale(origW / (float) bmp.getWidth(), origH / (float) bmp.getHeight());
                drawMatrix.postConcat(parsedMatrix);
                Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
                canvas.drawBitmap(bmp, drawMatrix, paint);
                transformTag = "matrix";
            }

            scaled = processed;
            float scale = Math.min(dispW / (float) processed.getWidth(), dispH / (float) processed.getHeight());
            if (scale < 0.999f) {
                scaled = Bitmap.createScaledBitmap(
                        processed,
                        Math.max(1, Math.round(processed.getWidth() * scale)),
                        Math.max(1, Math.round(processed.getHeight() * scale)),
                        true);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            int limit = (preview ? 48 : 480) * 1024;
            int[] qualities = preview ? new int[]{78, 66, 54, 42, 30} : new int[]{90, 80, 70, 60, 54};
            int firstQuality = 0;
            while (true) {
                for (int i = firstQuality; i < qualities.length; i++) {
                    int quality = qualities[i];
                    baos.reset();
                    if (scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                            && baos.size() > 0 && baos.size() <= limit) {
                        if (preview) return baos.toByteArray();
                        XposedBridge.log("NotificationGlass: encoded preset wallpaper [" + transformTag
                                + "] orig=" + origW + "x" + origH + " sample=" + opts.inSampleSize
                                + " out=" + scaled.getWidth() + "x" + scaled.getHeight()
                                + " q=" + quality + " bytes=" + baos.size());
                        return baos.toByteArray();
                    }
                }
                // Once at the quality floor, shrink without repeating every larger encoding.
                firstQuality = qualities.length - 1;
                if (Math.max(scaled.getWidth(), scaled.getHeight()) <= 128) return null;
                int w = Math.max(1, Math.round(scaled.getWidth() * 0.85f));
                int h = Math.max(1, Math.round(scaled.getHeight() * 0.85f));
                Bitmap smaller = Bitmap.createScaledBitmap(processed, w, h, true);
                if (scaled != processed && scaled != bmp && scaled != smaller) scaled.recycle();
                scaled = smaller;
            }
        } finally {
            if (scaled != null && scaled != processed && scaled != bmp && !scaled.isRecycled()) {
                scaled.recycle();
            }
            if (processed != bmp && !processed.isRecycled()) {
                processed.recycle();
            }
            if (!bmp.isRecycled()) {
                bmp.recycle();
            }
        }
    }

    private static void openNativeLockEditor(ClassLoader loader, Activity home, int targetThemeId) {
        new Thread(() -> {
            Object matched = null;
            try {
                List<?> items = queryAllThemesSync(loader, home);
                Object inUseFallback = null;
                Object firstFallback = null;
                if (items != null) {
                    for (Object item : items) {
                        if (item == null) {
                            continue;
                        }
                        if (firstFallback == null) {
                            firstFallback = item;
                        }
                        int id = ((Number) item.getClass().getMethod("getId").invoke(item)).intValue();
                        boolean inUse = Boolean.TRUE.equals(item.getClass().getMethod("getInUse").invoke(item));
                        if (inUse && inUseFallback == null) {
                            inUseFallback = item;
                        }
                        if (targetThemeId >= 0 && id == targetThemeId) {
                            matched = item;
                            break;
                        }
                    }
                }
                if (matched == null) {
                    matched = inUseFallback != null ? inUseFallback : firstFallback;
                }
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
            Object chosen = matched;
            MAIN.post(() -> {
                if (home.isFinishing() || home.isDestroyed()) {
                    return;
                }
                if (!(chosen instanceof Parcelable parcelableTheme)) {
                    Toast.makeText(home.getApplicationContext(), "未找到可编辑的系统锁屏样式", Toast.LENGTH_SHORT).show();
                    home.setResult(Activity.RESULT_CANCELED);
                    home.finish();
                    return;
                }
                Bundle bundle = new Bundle();
                bundle.putParcelable("themeData", parcelableTheme);
                bundle.putBoolean("updateTheme", true);
                bundle.putInt("from_type", 3);
                bundle.putInt("entry", 11);
                boolean launched = tryLaunchThemeEdit(loader, home, bundle);
                if (!launched) {
                    Toast.makeText(home.getApplicationContext(), "打开系统锁屏编辑页失败", Toast.LENGTH_SHORT).show();
                    home.setResult(Activity.RESULT_CANCELED);
                } else {
                    home.setResult(Activity.RESULT_OK);
                }
                home.finish();
                home.overridePendingTransition(0, 0);
            });
        }, "ng-open-lock-edit").start();
    }

    private static boolean tryLaunchThemeEdit(ClassLoader loader, Activity home, Bundle bundle) {
        // 1. Official ColorOS companion entry: ThemeEditActivity.Companion.d(Context, Bundle, int)
        try {
            Class<?> editCls = Class.forName(THEME_EDIT_ACTIVITY, false, loader);
            Field companionField = editCls.getDeclaredField("Companion");
            companionField.setAccessible(true);
            Object companion = companionField.get(null);
            if (companion != null) {
                for (Method m : companion.getClass().getDeclaredMethods()) {
                    Class<?>[] pts = m.getParameterTypes();
                    if (pts.length == 3 && pts[0].isAssignableFrom(home.getClass())
                            && pts[1] == Bundle.class && pts[2] == int.class) {
                        m.setAccessible(true);
                        m.invoke(companion, home, bundle, 0);
                        XposedBridge.log("NotificationGlass: launched ThemeEditActivity via Companion." + m.getName());
                        return true;
                    }
                }
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: ThemeEditActivity.Companion launch fallback: " + error);
        }
        // 2. ServiceProvider.INSTANCE.getService(IThemeEditService.class).startEditActivity(home, bundle, 0)
        try {
            Class<?> spCls = Class.forName(SERVICE_PROVIDER_CLASS, false, loader);
            Class<?> svcIface = Class.forName(THEME_EDIT_SERVICE_CLASS, false, loader);
            Field instField = spCls.getDeclaredField("INSTANCE");
            instField.setAccessible(true);
            Object sp = instField.get(null);
            Object svc = spCls.getMethod("getService", Class.class).invoke(sp, svcIface);
            if (svc != null) {
                for (Method m : svc.getClass().getMethods()) {
                    Class<?>[] pts = m.getParameterTypes();
                    if ("startEditActivity".equals(m.getName()) && pts.length == 3
                            && pts[0].isAssignableFrom(home.getClass())
                            && pts[1] == Bundle.class && pts[2] == int.class) {
                        m.invoke(svc, home, bundle, 0);
                        XposedBridge.log("NotificationGlass: launched ThemeEditActivity via IThemeEditService");
                        return true;
                    }
                }
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: IThemeEditService launch fallback: " + error);
        }
        // 3. Direct in-process Intent to ThemeEditActivity (same process holds SECURITY permission).
        try {
            Intent editIntent = new Intent(THEME_EDIT_ACTION);
            editIntent.setClassName(home, THEME_EDIT_ACTIVITY);
            editIntent.putExtras(bundle);
            home.startActivity(editIntent);
            XposedBridge.log("NotificationGlass: launched ThemeEditActivity via direct Intent");
            return true;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        }
    }

    private static String asNonEmptyString(Object value) {
        if (value instanceof String str) {
            String trimmed = str.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }
        return null;
    }

    private static void grantSystemUiRead(Context ctx, String uriString) {
        if (ctx == null || uriString == null || !uriString.startsWith("content://")) {
            return;
        }
        try {
            ctx.grantUriPermission(SYSTEM_UI_PKG, android.net.Uri.parse(uriString),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static Bitmap decodeThumbWithAssetsUtil(
            ClassLoader loader, Context ctx, String path, BitmapFactory.Options opts) {
        if (path.startsWith("content://")) {
            try (InputStream stream = ctx.getContentResolver().openInputStream(android.net.Uri.parse(path))) {
                Bitmap image = BitmapFactory.decodeStream(stream, null, opts);
                if (image != null || (opts.inJustDecodeBounds && opts.outWidth > 0 && opts.outHeight > 0)) {
                    return image;
                }
            } catch (Exception ignored) {
            }
        }
        try {
            Class<?> assetsUtil = Class.forName(ASSETS_UTIL_CLASS, false, loader);
            Method decode = assetsUtil.getDeclaredMethod(
                    "l", Context.class, String.class, BitmapFactory.Options.class, boolean.class);
            decode.setAccessible(true);
            Object res = decode.invoke(null, ctx, path, opts, Boolean.FALSE);
            return res instanceof Bitmap bmp ? bmp : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int parseThemeId(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }
}
