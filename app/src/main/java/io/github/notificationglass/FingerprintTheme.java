package io.github.notificationglass;

import android.content.Context;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.SystemClock;
import android.util.TypedValue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class FingerprintTheme {
    private static final String LOADER =
            "com.oplus.systemui.biometrics.finger.udfps.OnScreenFingerprintUiMech";
    private static final String SWITCH_HELPER =
            "com.oplus.systemui.biometrics.finger.udfps.OnScreenFpSwitchHelper";
    private static final String KEYGUARD_UTILS =
            "com.oplus.keyguard.utils.KeyguardUtils";
    private static final String KEYGUARD_UTILS_COMPANION =
            "com.oplus.keyguard.utils.KeyguardUtils$Companion";
    private static final String DARK_MODE_UTIL =
            "com.oplus.util.OplusDarkModeUtil";
    private static final String FRAME_LOADER =
            "com.oplus.systemui.keyguard.view.SyncLoadingDrawableDecorator";

    private static final String GLOBAL_ICON_NAME = "kgd_onscreen_fingerprint_global_icon";
    private static final String STOCK_ICON_NAME = "kgd_osfingerprint_icon";
    private static final String GLOBAL_FADE_IN = "kgd_fingerprint_fadein_global_";
    private static final String STOCK_FADE_IN = "kgd_osfingerprint_fadein_";
    private static final String GLOBAL_FADE_OUT = "kgd_fingerprint_fadeout_global_";
    private static final String STOCK_FADE_OUT = "kgd_osfingerprint_fadeout_";
    private static final String GLOBAL_PRESS_60 = "kgd_fingerprint_element_global_60fps_";
    private static final String STOCK_PRESS_60 = "kgd_fingerprint_element_60fps_";
    private static final String GLOBAL_PRESS_30 = "kgd_fingerprint_element_global_";
    private static final String STOCK_PRESS_30 = "kgd_fingerprint_element_";

    private static final String FRAME_SCOPE = "notificationglass.fpFrame";
    private static final String LOAD_SCOPE = "notificationglass.fpLoad";
    private static final String SAVED_CUSTOM_ICON = "notificationglass.fpSavedCustomIcon";
    private static final int STOCK_FADE_COUNT = 25;
    private static final int THEME_FADE_COUNT = 6;
    private static final int FRAME_MODE_NONE = 0;
    private static final int FRAME_MODE_THEME = 1;
    private static final int FRAME_MODE_SYSTEM = 2;
    private static final File ARCHIVE = new File("/data/theme/com.android.systemui");

    private final ThreadLocal<Integer> forcingThemeDepth = ThreadLocal.withInitial(() -> 0);
    private final ThreadLocal<Integer> decodingFrameMode = ThreadLocal.withInitial(() -> FRAME_MODE_NONE);
    private final ThreadLocal<Context> decodingCaller = new ThreadLocal<>();
    private final ThreadLocal<String> decodingEntryName = new ThreadLocal<>();
    private final Map<String, byte[]> frameCache = new HashMap<>();
    private volatile Method openNonAssetMethod;

    private volatile Boolean systemUiModState;
    private volatile Boolean themeStyleState;
    private volatile Boolean accentFollowState;
    private volatile int activeAccent = -1;
    private volatile int lastLoggedRecolorAccent = Integer.MIN_VALUE;
    private volatile Context context;
    private volatile WeakReference<Object> current = new WeakReference<>(null);
    private volatile WeakReference<Object> keyguardUtilsRef = new WeakReference<>(null);

    private Field listenerField;
    private Field ownerContextField;
    private Field opticalUiHandlerField;
    private Field switchHelperField;
    private Field isCustomFpIconField;
    private Field isFpGlobalThemeEnableField;
    private Method updateGlobalThemeFeatureMethod;
    private volatile Boolean originalFpGlobalThemeEnable;
    private Method reloadAnimMethod;
    private Method reloadForUiMode;

    private long modified = -1L;
    private long size = -1L;
    private long checkThemeAfter;
    private boolean archiveHasThemeFp;
    private Bitmap rawIcon;
    private byte[][] fadeIn;
    private byte[][] fadeOut;

    void attach(Context app) {
        context = app;
    }

    void setState(boolean systemUiMod, boolean themeStyle, boolean accentFollow, int accent) {
        int normalizedAccent = accent >= 0 ? (accent & 0xffffff) : -1;
        Boolean prevMod = systemUiModState;
        Boolean prevStyle = themeStyleState;
        Boolean prevFollow = accentFollowState;
        int prevAccent = activeAccent;

        systemUiModState = systemUiMod;
        themeStyleState = themeStyle;
        accentFollowState = accentFollow;
        activeAccent = normalizedAccent;

        boolean modChanged = !Boolean.valueOf(systemUiMod).equals(prevMod);
        boolean styleChanged = !Boolean.valueOf(themeStyle).equals(prevStyle);
        boolean accentChanged = !Boolean.valueOf(accentFollow).equals(prevFollow)
                || (accentFollow && normalizedAccent != prevAccent);

        if (modChanged || styleChanged || accentChanged) {
            if (accentChanged || styleChanged || modChanged) {
                lastLoggedRecolorAccent = Integer.MIN_VALUE;
            }
            XposedBridge.log("NotificationGlass: fingerprint state mod=" + systemUiMod
                    + " style=" + themeStyle
                    + " follow=" + accentFollow
                    + " accent=" + (normalizedAccent >= 0
                            ? String.format("#%06X", normalizedAccent) : "none")
                    + " owner=" + (current.get() != null));
        }

        if (modChanged || styleChanged) {
            syncKeyguardGlobalThemeFlag();
        }
        if (modChanged || styleChanged || (themeStyle && accentChanged)) {
            triggerReload();
        }
    }

    private void syncKeyguardGlobalThemeFlag() {
        Object utils = keyguardUtilsRef.get();
        Field flag = isFpGlobalThemeEnableField;
        if (utils == null || flag == null) {
            return;
        }
        if (!isSystemUiModActive(null)) {
            Method recompute = updateGlobalThemeFeatureMethod;
            if (recompute != null) {
                try {
                    recompute.invoke(utils);
                    XposedBridge.log("NotificationGlass: fingerprint global theme flag restored (recomputed="
                            + originalFpGlobalThemeEnable + ")");
                    return;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log("NotificationGlass: fingerprint global theme recompute failed, falling back");
                    XposedBridge.log(error);
                }
            }
            Boolean saved = originalFpGlobalThemeEnable;
            if (saved != null) {
                try {
                    flag.setBoolean(utils, saved);
                    XposedBridge.log("NotificationGlass: fingerprint global theme flag restored (saved="
                            + saved + ")");
                } catch (IllegalAccessException | RuntimeException ignored) {
                }
            }
            return;
        }
        try {
            if (originalFpGlobalThemeEnable == null) {
                originalFpGlobalThemeEnable = flag.getBoolean(utils);
            }
            boolean wantTheme = isThemeStyleActive(null) && hasThemeFingerprintAssets();
            flag.setBoolean(utils, wantTheme);
        } catch (IllegalAccessException | RuntimeException ignored) {
        }
    }

    private void triggerReload() {
        Object owner = current.get();
        if (owner == null) {
            return;
        }
        // Prefer posting loadAnimDrawables() directly onto opticalUiUpdateHandler so reloads
        // are not silently skipped by onUiModeChanged()'s isFingerprintUnlockPossible() guard.
        try {
            if (opticalUiHandlerField != null && reloadAnimMethod != null) {
                Object handlerObj = opticalUiHandlerField.get(owner);
                if (handlerObj instanceof Handler handler) {
                    handler.post(() -> invokeLoadAnimDrawables(owner));
                    return;
                }
            }
        } catch (IllegalAccessException | RuntimeException ignored) {
        }
        if (listenerField == null || reloadForUiMode == null) {
            return;
        }
        try {
            Object listener = listenerField.get(owner);
            if (listener != null) {
                reloadForUiMode.invoke(listener);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log("NotificationGlass: fingerprint redraw deferred");
        }
    }

    private void invokeLoadAnimDrawables(Object owner) {
        Method reload = reloadAnimMethod;
        if (owner == null || reload == null) {
            return;
        }
        try {
            reload.invoke(owner);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log("NotificationGlass: fingerprint loadAnimDrawables deferred");
        }
    }

    void install(ClassLoader loader) {
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> owner = GlassModule.load(loader, LOADER);
            Method load = GlassModule.exact(owner, "loadDrawableFromBitmap", Resources.class, int.class);
            Method choose = GlassModule.exact(owner, "getImMobileDrawable", Resources.class);
            Method getOptions = GlassModule.exact(owner, "getOptions", int.class);
            Method reload = GlassModule.exact(owner, "loadAnimDrawables");
            reloadAnimMethod = reload;
            listenerField = GlassModule.field(owner, "configurationListener");
            ownerContextField = GlassModule.field(owner, "context");
            opticalUiHandlerField = findOptionalField(owner, "opticalUiUpdateHandler");
            reloadForUiMode = GlassModule.exact(
                    GlassModule.load(loader, LOADER + "$configurationListener$1"), "onUiModeChanged");
            if (load.getReturnType() != Drawable.class) {
                throw new NoSuchMethodException(load.toString());
            }
            try {
                switchHelperField = GlassModule.field(owner, "switchHelper");
                Class<?> switchHelperClass = GlassModule.load(loader, SWITCH_HELPER);
                isCustomFpIconField = GlassModule.field(switchHelperClass, "isCustomFpIcon");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }

            // Capture OnScreenFingerprintUiMech immediately on construction as well.
            hooks.addAll(XposedBridge.hookAllConstructors(owner, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject != null && !param.hasThrowable()) {
                        current = new WeakReference<>(param.thisObject);
                    }
                }
            }));

            // Capture OnScreenFingerprintUiMech and enforce theme fingerprint mode during loadAnimDrawables().
            GlassModule.addHook(hooks, reload, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    current = new WeakReference<>(param.thisObject);
                    Context ownerApp = readOwnerContext(param.thisObject);
                    if (!isThemeStyleActive(ownerApp) || !hasThemeFingerprintAssets()) {
                        return;
                    }
                    forcingThemeDepth.set(forcingThemeDepth.get() + 1);
                    param.setObjectExtra(LOAD_SCOPE, Boolean.TRUE);
                    if (switchHelperField != null && isCustomFpIconField != null) {
                        try {
                            Object helper = switchHelperField.get(param.thisObject);
                            if (helper != null && isCustomFpIconField.getBoolean(helper)) {
                                isCustomFpIconField.setBoolean(helper, false);
                                param.setObjectExtra(SAVED_CUSTOM_ICON, helper);
                            }
                        } catch (IllegalAccessException | RuntimeException ignored) {
                        }
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object savedHelper = param.getObjectExtra(SAVED_CUSTOM_ICON);
                    if (savedHelper != null && isCustomFpIconField != null) {
                        try {
                            isCustomFpIconField.setBoolean(savedHelper, true);
                        } catch (IllegalAccessException | RuntimeException ignored) {
                        }
                    }
                    if (Boolean.TRUE.equals(param.getObjectExtra(LOAD_SCOPE))) {
                        int depth = forcingThemeDepth.get() - 1;
                        if (depth <= 0) {
                            forcingThemeDepth.remove();
                        } else {
                            forcingThemeDepth.set(depth);
                        }
                    }
                }
            });

            // Intercept idle fingerprint icon loading in both day & night when theme fingerprint style is ON.
            GlassModule.addHook(hooks, load, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.getResult() instanceof Drawable)
                            || !(param.args[0] instanceof Resources resources)
                            || !(param.args[1] instanceof Integer resId)) {
                        return;
                    }
                    try {
                        current = new WeakReference<>(param.thisObject);
                        Context ownerApp = readOwnerContext(param.thisObject);
                        if (!isSystemUiModActive(ownerApp)) {
                            return;
                        }
                        String entryName = normalizeEntryName(resources.getResourceEntryName(resId));
                        if (!GLOBAL_ICON_NAME.equals(entryName) && !STOCK_ICON_NAME.equals(entryName)) {
                            return;
                        }
                        if (isThemeStyleActive(ownerApp)) {
                            Bitmap image = readIcon(ownerApp);
                            if (image != null && !image.isRecycled()) {
                                param.setResult(new BitmapDrawable(resources, image));
                            }
                        } else {
                            Bitmap systemIcon = decodeSystemNonAssetBitmap(resources, resId);
                            if (systemIcon != null && !systemIcon.isRecycled()) {
                                param.setResult(new BitmapDrawable(resources, systemIcon));
                            }
                        }
                    } catch (RuntimeException | LinkageError unavailable) {
                        // Keep the original drawable when theme or preferences cannot be used.
                    }
                }
            });

            GlassModule.deoptimizeIfAvailable(choose);
            GlassModule.deoptimizeIfAvailable(getOptions);
            GlassModule.deoptimizeIfAvailable(reload);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook hook : hooks) {
                hook.unhook();
            }
            XposedBridge.log("NotificationGlass: fingerprint theme hook unavailable");
            XposedBridge.log(error);
            return;
        }
        installGlobalFeatureHooks(loader);
        installFrameHooks(loader);
        XposedBridge.log("NotificationGlass: fingerprint theme hooks installed");
    }

    private void installGlobalFeatureHooks(ClassLoader loader) {
        try {
            Class<?> keyguardUtils = GlassModule.load(loader, KEYGUARD_UTILS);
            isFpGlobalThemeEnableField = GlassModule.field(keyguardUtils, "isFpGlobalThemeEnable");
            Method updateGlobal = GlassModule.exact(keyguardUtils, "updateGlobalThemeFeature");
            updateGlobalThemeFeatureMethod = updateGlobal;
            XposedBridge.hookMethod(updateGlobal, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject == null) {
                        return;
                    }
                    keyguardUtilsRef = new WeakReference<>(param.thisObject);
                    try {
                        originalFpGlobalThemeEnable = isFpGlobalThemeEnableField.getBoolean(param.thisObject);
                    } catch (IllegalAccessException | RuntimeException ignored) {
                    }
                    if (!isSystemUiModActive(null)) {
                        return;
                    }
                    try {
                        boolean wantTheme = isThemeStyleActive(null) && hasThemeFingerprintAssets();
                        isFpGlobalThemeEnableField.setBoolean(param.thisObject, wantTheme);
                    } catch (IllegalAccessException | RuntimeException ignored) {
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: KeyguardUtils fingerprint feature hook unavailable");
            XposedBridge.log(error);
        }

        // Prevent halo / huanying water-ripple drawables from overriding theme animation when theme style is ON.
        try {
            Class<?> companion = GlassModule.load(loader, KEYGUARD_UTILS_COMPANION);
            Method getAnimPkg = GlassModule.exact(companion, "getEnableFingerprintAnimPkg", String.class);
            XposedBridge.hookMethod(getAnimPkg, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (isForcingThemeLoad()) {
                        param.setResult("");
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: KeyguardUtils$Companion anim pkg hook unavailable");
            XposedBridge.log(error);
        }

        // Keep global-theme branch active during night mode strictly inside loadAnimDrawables().
        try {
            Class<?> darkUtil = GlassModule.load(loader, DARK_MODE_UTIL);
            Method isNight = GlassModule.exact(darkUtil, "isNightMode", Context.class);
            XposedBridge.hookMethod(isNight, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (isForcingThemeLoad()) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: OplusDarkModeUtil night hook unavailable");
            XposedBridge.log(error);
        }
    }

    private void installFrameHooks(ClassLoader loader) {
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            Class<?> owner = GlassModule.load(loader, FRAME_LOADER);
            Class<?> item = GlassModule.load(loader, FRAME_LOADER + "$SyncLoadingDrawableItem");
            Class<?> bitmapObject = GlassModule.load(loader, FRAME_LOADER + "$BitmapObject");
            Method decode = GlassModule.exact(owner, "decodeBitmap", Bitmap.class, item);
            Method open = GlassModule.exact(Resources.class, "openRawResource", int.class);
            Constructor<?> bitmapObjectCtor = bitmapObject.getDeclaredConstructor(Bitmap.class, int.class);
            bitmapObjectCtor.setAccessible(true);
            Field callerContext = GlassModule.field(owner, "mContext");
            Field resourceId = GlassModule.field(item, "mResId");
            Field resNameField = findOptionalField(item, "mResName");

            GlassModule.addHook(hooks, decode, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    Context caller = (Context) callerContext.get(param.thisObject);
                    if (caller == null || !isSystemUiModActive(caller)) {
                        return;
                    }
                    boolean wantTheme = isThemeStyleActive(caller) && hasThemeFingerprintAssets();
                    int mode = wantTheme ? FRAME_MODE_THEME : FRAME_MODE_SYSTEM;
                    String entryName = null;
                    if (resNameField != null) {
                        Object raw = resNameField.get(param.args[1]);
                        if (raw instanceof String s && !s.isEmpty()) {
                            // SyncLoadingDrawableItem.<init> stores Resources.getResourceName(id)
                            // (e.g. "com.android.systemui:drawable/kgd_fingerprint_..."), so strip prefix.
                            entryName = normalizeEntryName(s);
                        }
                    }
                    if (entryName == null || entryName.isEmpty()) {
                        int id = resourceId.getInt(param.args[1]);
                        if (id <= 0) {
                            return;
                        }
                        try {
                            entryName = normalizeEntryName(caller.getResources().getResourceEntryName(id));
                        } catch (Resources.NotFoundException ignored) {
                            return;
                        }
                    }
                    if (!isFingerprintFrameName(entryName)) {
                        return;
                    }
                    int previousMode = decodingFrameMode.get();
                    param.setObjectExtra(FRAME_SCOPE, previousMode);
                    decodingFrameMode.set(mode);
                    decodingCaller.set(caller);
                    decodingEntryName.set(entryName);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object saved = param.getObjectExtra(FRAME_SCOPE);
                    if (saved instanceof Integer previousMode) {
                        if (previousMode == FRAME_MODE_NONE) {
                            decodingFrameMode.remove();
                            decodingCaller.remove();
                            decodingEntryName.remove();
                        } else {
                            decodingFrameMode.set(previousMode);
                        }
                    }
                }
            });

            GlassModule.addHook(hooks, open, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    int mode = decodingFrameMode.get();
                    if (mode == FRAME_MODE_NONE) {
                        return;
                    }
                    try {
                        Resources resources = (Resources) param.thisObject;
                        int resId = (int) param.args[0];
                        if (mode == FRAME_MODE_THEME) {
                            String name = normalizeEntryName(resources.getResourceEntryName(resId));
                            byte[] frame = readThemeFrameBytes(name);
                            if (frame != null) {
                                param.setResult(new ByteArrayInputStream(frame));
                            }
                        } else if (mode == FRAME_MODE_SYSTEM) {
                            InputStream systemStream = openSystemNonAssetStream(resources, resId);
                            if (systemStream != null) {
                                param.setResult(systemStream);
                            }
                        }
                    } catch (RuntimeException | LinkageError unavailable) {
                        // Firmware keeps its own frame when the theme or system asset cannot be opened.
                    }
                }
            });

            // Surgical per-frame hook: every decoded SyncLoadingDrawableDecorator frame (primary
            // and fallback paths) passes through BitmapObject.<init>(Bitmap, int) with a mutable
            // ARGB_8888 bitmap, avoiding global BitmapFactory.decodeResourceStream overhead.
            hooks.add(XposedBridge.hookMethod(bitmapObjectCtor, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (decodingFrameMode.get() != FRAME_MODE_THEME) {
                        return;
                    }
                    if (!(param.args[0] instanceof Bitmap bitmap) || bitmap.isRecycled()) {
                        return;
                    }
                    int accent = resolveAccentForRecolor(decodingCaller.get());
                    if (accent < 0) {
                        return;
                    }
                    Bitmap tinted = recolorBlueGlow(bitmap, accent, true);
                    if (tinted != null) {
                        if (tinted != bitmap) {
                            param.args[0] = tinted;
                        }
                        if (lastLoggedRecolorAccent != accent) {
                            lastLoggedRecolorAccent = accent;
                            XposedBridge.log("NotificationGlass: fingerprint frame recolored ("
                                    + decodingEntryName.get()
                                    + ", accent=" + String.format("#%06X", accent & 0xffffff) + ")");
                        }
                    }
                }
            }));

            GlassModule.deoptimizeIfAvailable(decode);
            for (Constructor<?> ctor : owner.getDeclaredConstructors()) {
                GlassModule.deoptimizeIfAvailable(ctor);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook hook : hooks) {
                hook.unhook();
            }
            XposedBridge.log("NotificationGlass: fingerprint frame hook unavailable");
            XposedBridge.log(error);
        }
    }

    private InputStream openSystemNonAssetStream(Resources resources, int resId) {
        if (resources == null || resId <= 0) {
            return null;
        }
        try {
            TypedValue value = new TypedValue();
            resources.getValue(resId, value, true);
            if (value.string == null || value.string.length() == 0) {
                return null;
            }
            Method method = openNonAssetMethod;
            if (method == null) {
                method = AssetManager.class.getMethod("openNonAsset", int.class, String.class, int.class);
                method.setAccessible(true);
                openNonAssetMethod = method;
            }
            Object result = method.invoke(resources.getAssets(),
                    value.assetCookie, value.string.toString(), AssetManager.ACCESS_STREAMING);
            return result instanceof InputStream stream ? stream : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private Bitmap decodeSystemNonAssetBitmap(Resources resources, int resId) {
        try (InputStream stream = openSystemNonAssetStream(resources, resId)) {
            if (stream == null) {
                return null;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeStream(stream, null, options);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private Context readOwnerContext(Object owner) {
        if (owner == null || ownerContextField == null) {
            return context;
        }
        try {
            Object ctx = ownerContextField.get(owner);
            return ctx instanceof Context c ? c : context;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return context;
        }
    }

    private boolean isForcingThemeLoad() {
        Integer depth = forcingThemeDepth.get();
        return depth != null && depth > 0;
    }

    private boolean isSystemUiModActive(Context caller) {
        Boolean chosen = systemUiModState;
        if (chosen != null) {
            return chosen;
        }
        Context app = caller != null ? caller : context;
        return app != null && ThemePreferences.modificationsEnabled(app);
    }

    private boolean isThemeStyleActive(Context caller) {
        if (!isSystemUiModActive(caller)) {
            return false;
        }
        Boolean chosen = themeStyleState;
        if (chosen != null) {
            return chosen;
        }
        Context app = caller != null ? caller : context;
        return app != null && ThemePreferences.readFingerprintThemeStyle(app);
    }

    private boolean isAccentFollowActive(Context caller) {
        Boolean chosen = accentFollowState;
        if (chosen != null) {
            return chosen;
        }
        Context app = caller != null ? caller : context;
        return app != null && ThemePreferences.readFingerprintAccentFollow(app);
    }

    private int resolveAccentForRecolor(Context caller) {
        if (!isThemeStyleActive(caller) || !isAccentFollowActive(caller)) {
            return -1;
        }
        int currentAccent = activeAccent;
        if (currentAccent >= 0 || accentFollowState != null) {
            return currentAccent;
        }
        // Cold-boot fallback before GlassModule.registerControls() publishes activeAccent.
        Context app = caller != null ? caller : context;
        if (app != null) {
            int resolved = LockWallpaper.resolveControlCenterAccent(app);
            if (resolved >= 0) {
                return resolved & 0xffffff;
            }
            int variant = LockWallpaper.readLockVariant(app, false);
            if (variant >= 0) {
                if (variant == 3) {
                    boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(app);
                    boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(app);
                    int portrait = LockWallpaper.readPortraitVariant(app);
                    if (!chibiEnabled || (chibiFollow && (portrait == 1 || portrait == 2))) {
                        variant = portrait;
                    }
                }
                return LockWallpaper.clothesColor(variant) & 0xffffff;
            }
        }
        return -1;
    }

    private static String normalizeEntryName(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        int slash = raw.lastIndexOf('/');
        String name = slash >= 0 ? raw.substring(slash + 1) : raw;
        if (name.endsWith(".png")) {
            name = name.substring(0, name.length() - 4);
        }
        return name;
    }

    private static boolean isFingerprintFrameName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        return name.startsWith(GLOBAL_FADE_IN)
                || name.startsWith(STOCK_FADE_IN)
                || name.startsWith(GLOBAL_FADE_OUT)
                || name.startsWith(STOCK_FADE_OUT)
                || name.startsWith(GLOBAL_PRESS_60)
                || name.startsWith(STOCK_PRESS_60)
                || name.startsWith(GLOBAL_PRESS_30)
                || name.startsWith(STOCK_PRESS_30);
    }

    private synchronized boolean hasThemeFingerprintAssets() {
        refreshAssetMetadata();
        return archiveHasThemeFp;
    }

    private synchronized Bitmap readIcon(Context caller) {
        refreshAssetMetadata();
        if (rawIcon == null || rawIcon.isRecycled()) {
            return null;
        }
        int accent = resolveAccentForRecolor(caller);
        if (accent < 0) {
            return rawIcon;
        }
        return recolorBlueGlow(rawIcon, accent, false);
    }

    private synchronized byte[] readThemeFrameBytes(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        refreshAssetMetadata();
        if (!archiveHasThemeFp) {
            return null;
        }
        if (name.startsWith(GLOBAL_FADE_IN) || name.startsWith(STOCK_FADE_IN)) {
            return readFadeFrame(name, true);
        }
        if (name.startsWith(GLOBAL_FADE_OUT) || name.startsWith(STOCK_FADE_OUT)) {
            return readFadeFrame(name, false);
        }
        if (name.startsWith(GLOBAL_PRESS_60) || name.startsWith(STOCK_PRESS_60)) {
            String suffix = name.startsWith(GLOBAL_PRESS_60)
                    ? name.substring(GLOBAL_PRESS_60.length())
                    : name.substring(STOCK_PRESS_60.length());
            return readNamedFrame(GLOBAL_PRESS_60 + suffix, STOCK_PRESS_60 + suffix);
        }
        if (name.startsWith(GLOBAL_PRESS_30) || name.startsWith(STOCK_PRESS_30)) {
            String suffix = name.startsWith(GLOBAL_PRESS_30)
                    ? name.substring(GLOBAL_PRESS_30.length())
                    : name.substring(STOCK_PRESS_30.length());
            return readNamedFrame(GLOBAL_PRESS_30 + suffix, STOCK_PRESS_30 + suffix);
        }
        return null;
    }

    private byte[] readFadeFrame(String name, boolean entering) {
        String globalPrefix = entering ? GLOBAL_FADE_IN : GLOBAL_FADE_OUT;
        String stockPrefix = entering ? STOCK_FADE_IN : STOCK_FADE_OUT;
        boolean isGlobal = name.startsWith(globalPrefix);
        String suffix = isGlobal ? name.substring(globalPrefix.length()) : name.substring(stockPrefix.length());
        int index;
        if ("delay".equals(suffix) && entering) {
            index = 0;
        } else {
            try {
                index = Integer.parseInt(suffix);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (index < 0) {
            return null;
        }
        byte[][] frames = entering ? fadeIn : fadeOut;
        if (frames == null || frames.length == 0) {
            return null;
        }
        int mapped;
        if (isGlobal) {
            mapped = Math.min(index, frames.length - 1);
        } else if (index < STOCK_FADE_COUNT) {
            mapped = Math.min(frames.length - 1,
                    Math.round(index * (frames.length - 1f) / (STOCK_FADE_COUNT - 1)));
        } else {
            mapped = frames.length - 1;
        }
        return frames[mapped];
    }

    private byte[] readNamedFrame(String primary, String fallback) {
        byte[] cached = frameCache.get(primary);
        if (cached != null) {
            return cached;
        }
        if (!ARCHIVE.isFile() || !ARCHIVE.canRead()) {
            return null;
        }
        try (ZipFile zip = new ZipFile(ARCHIVE)) {
            byte[] data = readEntryBytes(zip, "res/drawable-nodpi/" + primary + ".png");
            if (data == null && fallback != null && !fallback.equals(primary)) {
                data = readEntryBytes(zip, "res/drawable-nodpi/" + fallback + ".png");
            }
            if (data != null) {
                frameCache.put(primary, data);
                return data;
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return null;
    }

    synchronized void releaseArtwork() {
        modified = size = -1L;
        checkThemeAfter = 0L;
        rawIcon = null;
        fadeIn = fadeOut = null;
        archiveHasThemeFp = false;
        frameCache.clear();
    }

    private void refreshAssetMetadata() {
        long now = SystemClock.uptimeMillis();
        if (now < checkThemeAfter) {
            return;
        }
        checkThemeAfter = now + 500L;
        long updated = ARCHIVE.lastModified();
        long length = ARCHIVE.length();
        if (updated == modified && length == size) {
            return;
        }
        modified = updated;
        size = length;
        rawIcon = null;
        fadeIn = null;
        fadeOut = null;
        archiveHasThemeFp = false;
        frameCache.clear();
        if (!ARCHIVE.isFile() || !ARCHIVE.canRead()) {
            return;
        }
        try (ZipFile zip = new ZipFile(ARCHIVE)) {
            ZipEntry iconEntry = zip.getEntry("res/drawable-nodpi/" + GLOBAL_ICON_NAME + ".png");
            if (iconEntry == null) {
                iconEntry = zip.getEntry("res/drawable-nodpi/" + STOCK_ICON_NAME + ".png");
            }
            if (iconEntry != null) {
                try (InputStream input = zip.getInputStream(iconEntry)) {
                    rawIcon = BitmapFactory.decodeStream(input);
                    if (rawIcon != null) {
                        rawIcon.setDensity(Bitmap.DENSITY_NONE);
                    }
                }
            }
            fadeIn = readFrames(zip, GLOBAL_FADE_IN);
            if (fadeIn == null) {
                fadeIn = readFrames(zip, STOCK_FADE_IN);
            }
            fadeOut = readFrames(zip, GLOBAL_FADE_OUT);
            if (fadeOut == null) {
                fadeOut = readFrames(zip, STOCK_FADE_OUT);
            }
            boolean hasPress = zip.getEntry("res/drawable-nodpi/" + GLOBAL_PRESS_60 + "0.png") != null
                    || zip.getEntry("res/drawable-nodpi/" + STOCK_PRESS_60 + "0.png") != null
                    || zip.getEntry("res/drawable-nodpi/" + GLOBAL_PRESS_30 + "0.png") != null
                    || zip.getEntry("res/drawable-nodpi/" + STOCK_PRESS_30 + "0.png") != null;
            archiveHasThemeFp = rawIcon != null || fadeIn != null || fadeOut != null || hasPress;
        } catch (IOException | RuntimeException unavailable) {
            archiveHasThemeFp = false;
        }
    }

    private static byte[] readEntryBytes(ZipFile zip, String entryPath) throws IOException {
        ZipEntry entry = zip.getEntry(entryPath);
        if (entry == null || entry.getSize() <= 0 || entry.getSize() > 524288) {
            return null;
        }
        try (InputStream input = zip.getInputStream(entry)) {
            byte[] bytes = input.readNBytes((int) entry.getSize());
            return bytes.length == entry.getSize() ? bytes : null;
        }
    }

    private static byte[][] readFrames(ZipFile zip, String prefix) throws IOException {
        byte[][] frames = new byte[THEME_FADE_COUNT][];
        for (int i = 0; i < frames.length; i++) {
            byte[] data = readEntryBytes(zip, "res/drawable-nodpi/" + prefix + i + ".png");
            if (data == null) {
                return null;
            }
            frames[i] = data;
        }
        return frames;
    }

    /**
     * Shifts the hue and glow saturation of cyan-blue halo pixels (where B > R) in theme
     * fingerprint artwork to match activeAccent in HSL space while leaving neutral white
     * cat-ear outlines, rings, and sparkles crisp and untouched.
     */
    private static Bitmap recolorBlueGlow(Bitmap source, int accent, boolean allowInPlace) {
        if (source == null || source.isRecycled() || accent < 0) {
            return source;
        }
        int w = source.getWidth();
        int h = source.getHeight();
        if (w <= 0 || h <= 0) {
            return source;
        }
        float[] accHsl = new float[3];
        rgbToHsl((accent >>> 16) & 0xff, (accent >>> 8) & 0xff, accent & 0xff, accHsl);
        float accH = accHsl[0];
        float accS = ThemeColors.effectiveHslSaturation(accent, accHsl[1]);
        float accL = accHsl[2];
        if (accL < 0.03f) {
            return source;
        }
        float satScale;
        if (accS < 0.08f) {
            satScale = (accS / 0.08f) * 0.15f;
        } else if (accS < 0.30f) {
            satScale = 0.15f + ((accS - 0.08f) / 0.22f) * 0.45f;
        } else {
            satScale = Math.min(1.05f, 0.60f + ((accS - 0.30f) / 0.25f) * 0.40f);
        }
        float lShift = Math.max(-0.14f, Math.min(0f, (accL - 0.55f) * 0.42f));

        Bitmap target;
        if (allowInPlace && source.isMutable() && source.getConfig() == Bitmap.Config.ARGB_8888) {
            target = source;
        } else {
            try {
                target = source.copy(Bitmap.Config.ARGB_8888, true);
            } catch (RuntimeException | OutOfMemoryError error) {
                return source;
            }
            if (target == null) {
                return source;
            }
            target.setDensity(source.getDensity());
        }

        int[] pixels = new int[w * h];
        target.getPixels(pixels, 0, w, 0, 0, w, h);
        boolean modifiedAny = false;
        for (int i = 0; i < pixels.length; i++) {
            int px = pixels[i];
            int a = (px >>> 24) & 0xff;
            if (a == 0) {
                continue;
            }
            int r = (px >>> 16) & 0xff;
            int g = (px >>> 8) & 0xff;
            int b = px & 0xff;
            int chroma = b - r;
            if (chroma <= 4) {
                continue;
            }
            float glowW = chroma >= 20 ? 1f : (chroma - 4f) * (1f / 16f);

            float rf = r * (1f / 255f);
            float gf = g * (1f / 255f);
            float bf = b * (1f / 255f);
            float max = Math.max(rf, Math.max(gf, bf));
            float min = Math.min(rf, Math.min(gf, bf));
            float l = (max + min) * 0.5f;
            float d = max - min;
            if (d < 1e-5f) {
                continue;
            }
            float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            float origH;
            if (max == rf) {
                origH = ((gf - bf) / d + (gf < bf ? 6f : 0f)) * 60f;
            } else if (max == gf) {
                origH = ((bf - rf) / d + 2f) * 60f;
            } else {
                origH = ((rf - gf) / d + 4f) * 60f;
            }

            float delta = (origH - 220f) * (1f / 40f);
            if (delta < -1f) {
                delta = -1f;
            } else if (delta > 1f) {
                delta = 1f;
            }
            float newH = accH + delta * 10f;
            if (newH < 0f) {
                newH += 360f;
            } else if (newH >= 360f) {
                newH -= 360f;
            }

            float hlKeep = l > 0.88f ? Math.max(0f, Math.min(1f, (0.98f - l) * 10f)) : 1f;
            float newS = Math.max(0f, Math.min(1f, s * satScale * hlKeep));
            float lFade = l <= 0.72f ? 0f : (l >= 0.97f ? 1f : (l - 0.72f) * 4f);
            float newL = Math.max(0.08f, Math.min(1f, l + lShift * (1f - lFade)));

            int nr;
            int ng;
            int nb;
            if (newS < 1e-5f) {
                int v = clampByte(newL * 255f);
                nr = v;
                ng = v;
                nb = v;
            } else {
                float c = (1f - Math.abs(2f * newL - 1f)) * newS;
                float hp = newH * (1f / 60f);
                float x = c * (1f - Math.abs((hp % 2f) - 1f));
                float m = newL - c * 0.5f;
                float r1;
                float g1;
                float b1;
                if (hp < 1f) {
                    r1 = c;
                    g1 = x;
                    b1 = 0f;
                } else if (hp < 2f) {
                    r1 = x;
                    g1 = c;
                    b1 = 0f;
                } else if (hp < 3f) {
                    r1 = 0f;
                    g1 = c;
                    b1 = x;
                } else if (hp < 4f) {
                    r1 = 0f;
                    g1 = x;
                    b1 = c;
                } else if (hp < 5f) {
                    r1 = x;
                    g1 = 0f;
                    b1 = c;
                } else {
                    r1 = c;
                    g1 = 0f;
                    b1 = x;
                }
                nr = clampByte((r1 + m) * 255f);
                ng = clampByte((g1 + m) * 255f);
                nb = clampByte((b1 + m) * 255f);
            }
            if (glowW < 1f) {
                nr = clampByte(r + (nr - r) * glowW);
                ng = clampByte(g + (ng - g) * glowW);
                nb = clampByte(b + (nb - b) * glowW);
            }
            pixels[i] = (a << 24) | (nr << 16) | (ng << 8) | nb;
            modifiedAny = true;
        }
        if (modifiedAny) {
            target.setPixels(pixels, 0, w, 0, 0, w, h);
        } else if (target != source) {
            target.recycle();
            return source;
        }
        return target;
    }

    private static void rgbToHsl(int rInt, int gInt, int bInt, float[] out) {
        float r = rInt * (1f / 255f);
        float g = gInt * (1f / 255f);
        float b = bInt * (1f / 255f);
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        if (d < 1e-5f) {
            out[0] = 0f;
            out[1] = 0f;
            out[2] = l;
            return;
        }
        float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
        float h;
        if (max == r) {
            h = ((g - b) / d + (g < b ? 6f : 0f)) * 60f;
        } else if (max == g) {
            h = ((b - r) / d + 2f) * 60f;
        } else {
            h = ((r - g) / d + 4f) * 60f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    private static int clampByte(float value) {
        if (value <= 0f) {
            return 0;
        }
        if (value >= 255f) {
            return 255;
        }
        return Math.round(value);
    }

    private static Field findOptionalField(Class<?> cls, String name) {
        for (Class<?> cur = cls; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }
}
