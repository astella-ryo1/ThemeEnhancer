package io.github.notificationglass;

import android.app.AndroidAppHelper;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Theme lock guard for ColorOS UXDesign (com.oplus.uxdesign).
 *
 * Intercepts UxThemeService's applyBinder entry (task-type aware so font updates keep working),
 * plus file-layer fallback on UxThemeManager and Settings.System unlock package writes.
 */
final class UxDesignApplyGuard {
    static final String PACKAGE = "com.oplus.uxdesign";
    static final int TASK_TYPE_THEME_APPLY = 1;
    static final int TASK_TYPE_APPLYING_DIR = 2;
    static final int TASK_TYPE_FONT_UPDATE = 3;
    static final int TASK_TYPE_NO_APPLYING = 4;
    static final int TASK_TYPE_INTERACTIVE_DESK_APPLYING = 5;
    static final int RESULT_SUCCESS = 0;
    static final int RESULT_OTHER_EXCEPTION = -4;

    private static final String THEME_SERVICE_CLASS = "com.oplus.theme.UxThemeService";
    private static final String APPLY_CALLBACK_CLASS = "com.oplus.theme.IApplyCallback";
    private static final String THEME_MANAGER_CLASS = "com.oplus.theme.UxThemeManager";
    private static final String THEME_ROOT = "/data/theme";

    private static final Pattern APPLY_TYPE_PATTERN =
            Pattern.compile("\"applyType\"\\s*:\\s*(-?\\d+)");
    private static final Pattern CUSTOM_THEME_PATH_PATTERN =
            Pattern.compile("\"customThemePath\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
    private static final Pattern FULL_PATHS_ARRAY_PATTERN =
            Pattern.compile("\"fullPaths\"\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern QUOTED_STRING_PATTERN =
            Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"");

    private static volatile Handler mainHandler;
    private static volatile long lastToastMs;
    private static volatile String lastToastText = "";

    private UxDesignApplyGuard() {}

    static void install(ClassLoader loader) {
        boolean applyBinder = installApplyBinderHook(loader);
        boolean themeFiles = installThemeManagerFileHooks(loader);
        boolean settingsPut = installSettingsPutGuard();
        XposedBridge.log("NotificationGlass: UxDesignApplyGuard installed for " + PACKAGE
                + " (applyBinder=" + applyBinder + ", themeFiles=" + themeFiles
                + ", settingsPut=" + settingsPut + ")");
    }

    static boolean isProtectedThemePath(String path) {
        if (path == null) {
            return false;
        }
        String trimmed = path.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        StringBuilder sb = new StringBuilder(trimmed.length());
        boolean prevSlash = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '/') {
                if (!prevSlash) {
                    sb.append(c);
                }
                prevSlash = true;
            } else {
                sb.append(c);
                prevSlash = false;
            }
        }
        while (sb.length() > 1 && sb.charAt(sb.length() - 1) == '/') {
            sb.setLength(sb.length() - 1);
        }
        String norm = sb.toString();
        return THEME_ROOT.equals(norm) || norm.startsWith(THEME_ROOT + "/");
    }

    static boolean containsProtectedThemePath(String baseDir, List<?> entries) {
        if (isProtectedThemePath(baseDir)) {
            return true;
        }
        if (entries == null || entries.isEmpty()) {
            return false;
        }
        for (Object item : entries) {
            if (item instanceof String entry) {
                if (isProtectedThemePath(entry)) {
                    return true;
                }
                if (baseDir != null && !baseDir.isBlank()
                        && isProtectedThemePath(baseDir + "/" + entry)) {
                    return true;
                }
            }
        }
        return false;
    }

    static int parseApplyType(String configJson) {
        if (configJson == null || configJson.isEmpty()) {
            return -1;
        }
        Matcher m = APPLY_TYPE_PATTERN.matcher(configJson);
        if (!m.find()) {
            return -1;
        }
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    static String parseCustomThemePath(String configJson) {
        if (configJson == null || configJson.isEmpty()) {
            return "";
        }
        Matcher m = CUSTOM_THEME_PATH_PATTERN.matcher(configJson);
        return m.find() ? unescapeJsonString(m.group(1)) : "";
    }

    static List<String> parseFullPaths(String configJson) {
        if (configJson == null || configJson.isEmpty()) {
            return null;
        }
        Matcher arrayMatcher = FULL_PATHS_ARRAY_PATTERN.matcher(configJson);
        if (!arrayMatcher.find()) {
            return null;
        }
        List<String> paths = new ArrayList<>();
        Matcher itemMatcher = QUOTED_STRING_PATTERN.matcher(arrayMatcher.group(1));
        while (itemMatcher.find()) {
            paths.add(unescapeJsonString(itemMatcher.group(1)));
        }
        return paths;
    }

    private static String unescapeJsonString(String raw) {
        if (raw == null || raw.indexOf('\\') < 0) {
            return raw == null ? "" : raw;
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(++i);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static boolean shouldInterceptApply(int taskType, String configJson, String resType) {
        if (taskType == TASK_TYPE_THEME_APPLY || taskType == TASK_TYPE_APPLYING_DIR) {
            return true;
        }
        if (taskType == TASK_TYPE_NO_APPLYING) {
            List<String> fullPaths = parseFullPaths(configJson);
            if (fullPaths == null || fullPaths.isEmpty()) {
                return true;
            }
            return containsProtectedThemePath(null, fullPaths);
        }
        return false;
    }

    static boolean isEmptyThemeResetConfig(String configJson) {
        if (configJson == null || configJson.isBlank()) {
            return false;
        }
        String[] sections = {"icons", "lock", "other", "wallpaper"};
        for (String key : sections) {
            int arrayStart = findJsonArrayStart(configJson, key);
            if (arrayStart < 0) {
                continue;
            }
            int arrayEnd = findMatchingBracket(configJson, arrayStart);
            if (arrayEnd < 0) {
                return false;
            }
            if (!configJson.substring(arrayStart + 1, arrayEnd).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static int findJsonArrayStart(String json, String key) {
        String token = "\"" + key + "\"";
        int idx = 0;
        int len = json.length();
        while (idx < len) {
            int found = json.indexOf(token, idx);
            if (found < 0) {
                return -1;
            }
            int p = found + token.length();
            while (p < len && Character.isWhitespace(json.charAt(p))) {
                p++;
            }
            if (p < len && json.charAt(p) == ':') {
                p++;
                while (p < len && Character.isWhitespace(json.charAt(p))) {
                    p++;
                }
                if (p < len && json.charAt(p) == '[') {
                    return p;
                }
            }
            idx = found + token.length();
        }
        return -1;
    }

    private static int findMatchingBracket(String json, int openIndex) {
        int depth = 0;
        boolean inString = false;
        int len = json.length();
        for (int i = openIndex; i < len; i++) {
            char c = json.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    static boolean isBackgroundResetRequest(boolean isTrialRecover,
            boolean isTrialEndAndRecoverDefault, boolean inspirationalThemeRecover,
            int applyType, String customThemePath, String configJson,
            String taskId, String uriString) {
        if (isTrialRecover || isTrialEndAndRecoverDefault || inspirationalThemeRecover) {
            return true;
        }
        if ("apply_recover_package_name".equals(taskId)) {
            return true;
        }
        if (uriString != null && (uriString.contains("sku_recover")
                || uriString.contains("resRecordConfig"))) {
            return true;
        }
        return applyType == 3
                && (customThemePath == null || customThemePath.isEmpty())
                && isEmptyThemeResetConfig(configJson);
    }

    private static boolean isGuardActive(Context context) {
        if (context == null) {
            return false;
        }
        ThemePreferences.ModuleOptions module = ThemePreferences.readModule(context);
        return module.enabled() && ThemePreferences.readLockSystemApplyGuard(context);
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

    private static String resolveCallingPackages(Context context, int uid) {
        if (context == null) {
            return "unknown";
        }
        try {
            PackageManager pm = context.getPackageManager();
            String[] pkgs = pm == null ? null : pm.getPackagesForUid(uid);
            if (pkgs != null && pkgs.length > 0) {
                return Arrays.toString(pkgs);
            }
        } catch (Throwable ignored) {
        }
        return "unknown";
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
        Handler handler = mainHandler;
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
            mainHandler = handler;
        }
        handler.post(() -> {
            try {
                Toast.makeText(app, message, Toast.LENGTH_LONG).show();
            } catch (RuntimeException ignored) {
            }
        });
    }

    private static boolean installApplyBinderHook(ClassLoader loader) {
        try {
            Class<?> serviceClass = Class.forName(THEME_SERVICE_CLASS, false, loader);
            Field applyBinderField = serviceClass.getDeclaredField("applyBinder");
            Class<?> binderClass = applyBinderField.getType();
            Field outerField = null;
            for (Field f : binderClass.getDeclaredFields()) {
                if (f.getType() == serviceClass) {
                    f.setAccessible(true);
                    outerField = f;
                    break;
                }
            }
            final Field outerServiceField = outerField;
            Class<?> callbackClass = Class.forName(APPLY_CALLBACK_CLASS, false, loader);
            Method onApplyResult = callbackClass.getDeclaredMethod("onApplyResult", int.class, Bundle.class);
            onApplyResult.setAccessible(true);
            Method applyMethod = binderClass.getDeclaredMethod("apply", Uri.class, Bundle.class, callbackClass);
            applyMethod.setAccessible(true);

            XposedBridge.hookMethod(applyMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    int callingUid = Binder.getCallingUid();
                    Object service = null;
                    if (outerServiceField != null && param.thisObject != null) {
                        try {
                            service = outerServiceField.get(param.thisObject);
                        } catch (IllegalAccessException | RuntimeException ignored) {
                        }
                    }
                    Context ctx = resolveContext(service);
                    if (!isGuardActive(ctx)) {
                        return;
                    }
                    Uri uri = param.args[0] instanceof Uri u ? u : null;
                    Bundle bundle = param.args[1] instanceof Bundle b ? b : null;
                    Object callback = param.args[2];

                    int taskType = bundle != null ? bundle.getInt("task_type", 0) : 0;
                    String taskId = bundle != null ? bundle.getString("task_id") : null;
                    String configJson = bundle != null ? bundle.getString("config") : null;
                    String resType = bundle != null ? bundle.getString("res_type") : null;
                    boolean isTrialRecover = bundle != null && bundle.getBoolean("isTrialRecover", false);
                    boolean isTrialEndAndRecoverDefault = bundle != null
                            && bundle.getBoolean("isTrialEndAndRecoverDefault", false);
                    boolean inspirationalThemeRecover = bundle != null
                            && bundle.getBoolean("inspirationalThemeRecover", false);

                    if (!shouldInterceptApply(taskType, configJson, resType)) {
                        return;
                    }

                    int applyType = parseApplyType(configJson);
                    String customThemePath = parseCustomThemePath(configJson);
                    String caller = resolveCallingPackages(ctx, callingUid);
                    boolean silentReset = isBackgroundResetRequest(
                            isTrialRecover, isTrialEndAndRecoverDefault, inspirationalThemeRecover,
                            applyType, customThemePath, configJson, taskId,
                            uri == null ? null : uri.toString());
                    int resultCode = silentReset ? RESULT_SUCCESS : RESULT_OTHER_EXCEPTION;

                    XposedBridge.log("NotificationGlass: UxDesignApplyGuard intercepted UxThemeService.apply"
                            + " (caller=" + caller + ", uid=" + callingUid
                            + ", taskType=" + taskType + ", applyType=" + applyType
                            + ", taskId=" + taskId + ", resType=" + resType
                            + ", trialRecover=" + isTrialRecover
                            + ", trialEndDefault=" + isTrialEndAndRecoverDefault
                            + ", inspRecover=" + inspirationalThemeRecover
                            + ", silentReset=" + silentReset
                            + ", resultCode=" + resultCode
                            + ", uri=" + uri + ")");

                    if (callback != null) {
                        Bundle out = new Bundle();
                        if (taskId != null) {
                            out.putString("task_id", taskId);
                        }
                        try {
                            onApplyResult.invoke(callback, resultCode, out);
                        } catch (Throwable callbackError) {
                            XposedBridge.log("NotificationGlass: UxDesignApplyGuard callback failed: "
                                    + callbackError);
                        }
                    }
                    if (!silentReset) {
                        showToast(ctx, "当前主题已锁定，已拦截主题切换（请在 ColorTE 解锁）");
                    }
                    param.setResult(null);
                }
            });
            return true;
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: UxDesignApplyGuard applyBinder hook unavailable");
            XposedBridge.log(error);
            return false;
        }
    }

    private static boolean installThemeManagerFileHooks(ClassLoader loader) {
        boolean hooked = false;
        try {
            Class<?> managerClass = Class.forName(THEME_MANAGER_CLASS, false, loader);
            try {
                Method deleteRetain = managerClass.getDeclaredMethod(
                        "deleteFileWithRetain", String.class, ArrayList.class);
                deleteRetain.setAccessible(true);
                XposedBridge.hookMethod(deleteRetain, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!(param.args[0] instanceof String dir) || !isProtectedThemePath(dir)) {
                            return;
                        }
                        Context ctx = resolveContext(null);
                        if (!isGuardActive(ctx)) {
                            return;
                        }
                        XposedBridge.log("NotificationGlass: UxDesignApplyGuard blocked"
                                + " UxThemeManager.deleteFileWithRetain(" + dir + ")");
                        showToast(ctx, "当前主题已锁定，已拦截主题文件重置");
                        param.setResult(Boolean.FALSE);
                    }
                });
                hooked = true;
            } catch (Throwable error) {
                XposedBridge.log("NotificationGlass: UxDesignApplyGuard deleteFileWithRetain unavailable");
                XposedBridge.log(error);
            }
            try {
                Method deleteSpecified = managerClass.getDeclaredMethod(
                        "deleteSpecifiedFiles", String.class, List.class);
                deleteSpecified.setAccessible(true);
                XposedBridge.hookMethod(deleteSpecified, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        String dir = param.args[0] instanceof String s ? s : null;
                        List<?> entries = param.args[1] instanceof List<?> l ? l : null;
                        if (!containsProtectedThemePath(dir, entries)) {
                            return;
                        }
                        Context ctx = resolveContext(null);
                        if (!isGuardActive(ctx)) {
                            return;
                        }
                        XposedBridge.log("NotificationGlass: UxDesignApplyGuard blocked"
                                + " UxThemeManager.deleteSpecifiedFiles(" + dir + ")");
                        showToast(ctx, "当前主题已锁定，已拦截主题文件重置");
                        param.setResult(Boolean.FALSE);
                    }
                });
                hooked = true;
            } catch (Throwable error) {
                XposedBridge.log("NotificationGlass: UxDesignApplyGuard deleteSpecifiedFiles unavailable");
                XposedBridge.log(error);
            }
            try {
                Method copyDir = managerClass.getDeclaredMethod(
                        "copyDirectory", String.class, String.class);
                copyDir.setAccessible(true);
                XposedBridge.hookMethod(copyDir, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!(param.args[1] instanceof String dst) || !isProtectedThemePath(dst)) {
                            return;
                        }
                        Context ctx = resolveContext(null);
                        if (!isGuardActive(ctx)) {
                            return;
                        }
                        XposedBridge.log("NotificationGlass: UxDesignApplyGuard blocked"
                                + " UxThemeManager.copyDirectory(dst=" + dst + ")");
                        showToast(ctx, "当前主题已锁定，已拦截主题文件重置");
                        param.setResult(Boolean.FALSE);
                    }
                });
                hooked = true;
            } catch (Throwable error) {
                XposedBridge.log("NotificationGlass: UxDesignApplyGuard copyDirectory unavailable");
                XposedBridge.log(error);
            }
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: UxDesignApplyGuard UxThemeManager unavailable");
            XposedBridge.log(error);
        }
        return hooked;
    }

    private static boolean installSettingsPutGuard() {
        XC_MethodHook guard = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!(param.args[1] instanceof String key)
                        || !WallpapersApplyGuard.UNLOCK_CHANGE_PKG.equals(key)) {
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
                            ctx.getContentResolver(), WallpapersApplyGuard.UNLOCK_CHANGE_PKG);
                } catch (RuntimeException ignored) {
                }
                if (WallpapersApplyGuard.isUnlockTargetAllowed(currentPkg, newValue)) {
                    return;
                }
                param.setResult(Boolean.FALSE);
                showToast(ctx, "当前主题已锁定，已拦截锁屏主题重置");
                XposedBridge.log("NotificationGlass: UxDesignApplyGuard blocked Settings.System.putString("
                        + WallpapersApplyGuard.UNLOCK_CHANGE_PKG + "=" + newValue + ")");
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
