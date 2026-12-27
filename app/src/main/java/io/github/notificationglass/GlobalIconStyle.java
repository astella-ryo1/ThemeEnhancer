package io.github.notificationglass;

import android.app.Application;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.PackageItemInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PaintFlagsDrawFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class GlobalIconStyle {
    static final String LAUNCHER_PACKAGE = "com.android.launcher";
    private static final String THEME_DIR_PREFIX = "/data/theme/";
    private static final Set<String> BACKDROP_NAMES = Set.of(
            "new_iphone_style_bg.png",
            "iphone_style_bg.png",
            "big_folder_bg.png",
            "folder_one_multiply_two_bg.png",
            "folder_two_multiply_one_bg.png",
            "ic_launcher_folder.png",
            "morph_bg_2x2.png",
            "morph_bg_2x1.png",
            "morph_bg_1x2.png"
    );
    private static final Set<String> FANCY_BG_NAMES = Set.of(
            "clock_day_bg.png",
            "day_festival.png"
    );
    private static final Set<String> SKIP_NAMES = Set.of(
            "iphone_style_fg.png",
            "clock_day_hour.png",
            "clock_day_minute.png",
            "clock_day_second.png"
    );

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final AtomicBoolean CACHE_CHECKED = new AtomicBoolean();
    private static final AtomicBoolean OBSERVERS_REGISTERED = new AtomicBoolean();
    private static final AtomicBoolean CONVERT_HOOKS_INSTALLED = new AtomicBoolean();
    private static final AtomicBoolean CARD_LOADER_HOOKED = new AtomicBoolean();
    private static final Set<ClassLoader> CARD_SERVICE_LOADERS = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private static final AtomicInteger TRANSFORM_LOGS = new AtomicInteger();
    private static final AtomicInteger BACKDROP_LOGS = new AtomicInteger();
    private static final AtomicLong REFRESH_SEQ = new AtomicLong();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final long LIVE_REFRESH_DEBOUNCE_MS = 120L;
    private static final ThreadLocal<Boolean> INTERNAL_READ = new ThreadLocal<>();
    private static final ThreadLocal<Integer> IN_MASK_BITMAP = new ThreadLocal<>();
    private static final ThreadLocal<Drawable> CURRENT_MASK_DRAWABLE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> IN_CONVERT_GUARD = new ThreadLocal<>();
    private static final Object BASE_BACKDROP_LOCK = new Object();
    private static final float ADAPTED_BG_DIFF_HI = 26f;
    private static final float ADAPTED_BG_DIFF_SPAN = 12f;
    private static final String ICON_STYLE_SIG_FILE = "ng_icon_style_sig.txt";
    private static final LruCache<String, byte[]> CACHE = new LruCache<>(128);
    private static volatile String hookedPackage = "";
    private static volatile ClassLoader launcherClassLoader;
    private static volatile String lastAppliedSig = "";
    private static volatile String lastProcessCacheSig = "";
    private static volatile String lastBackdropSig = "";
    private static volatile int[] baseBackdropPixels;
    private static volatile int baseBackdropWidth;
    private static volatile int baseBackdropHeight;
    private static volatile boolean baseBackdropLoadAttempted;
    private static volatile ThemeGradientOrnaments.BaseBackdropPlan baseBackdropPlan;
    private static volatile String lastCachePackFingerprint = "";
    private static volatile String lastConvertInitFingerprint = "";
    private static volatile String baseBackdropFingerprint = "";

    static boolean beginInternalRead() {
        boolean prev = Boolean.TRUE.equals(INTERNAL_READ.get());
        if (!prev) {
            INTERNAL_READ.set(Boolean.TRUE);
        }
        return prev;
    }

    static void endInternalRead(boolean prev) {
        if (!prev) {
            INTERNAL_READ.remove();
        }
    }

    private static void resetBaseBackdropState() {
        synchronized (BASE_BACKDROP_LOCK) {
            baseBackdropPixels = null;
            baseBackdropWidth = 0;
            baseBackdropHeight = 0;
            baseBackdropLoadAttempted = false;
            baseBackdropPlan = null;
            baseBackdropFingerprint = "";
            previewBackdropStamp = -1L;
        }
    }

    private GlobalIconStyle() {
    }

    static void install(String packageName) {
        if ("io.github.themeenhancer".equals(packageName)) {
            return;
        }
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        hookedPackage = packageName != null ? packageName : "";
        installProcessLifecycleHooks(hookedPackage);
        installThirdPartyScaleHook();
        installCardServiceLoaderHook();
        try {
            Method getInputStream = ZipFile.class.getDeclaredMethod("getInputStream", ZipEntry.class);
            XposedBridge.hookMethod(getInputStream, new ZipStreamHook());
            XposedBridge.log("NotificationGlass: global icon style ZipFile hook installed for " + packageName);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: global icon style hooks unavailable for " + packageName);
            XposedBridge.log(error);
        }
    }

    private static void installProcessLifecycleHooks(String packageName) {
        final boolean isLauncherPkg = LAUNCHER_PACKAGE.equals(packageName);
        try {
            if (isLauncherPkg) {
                Method attach = Application.class.getDeclaredMethod("attach", Context.class);
                attach.setAccessible(true);
                XposedBridge.hookMethod(attach, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || !(param.args[0] instanceof Context base)) {
                            return;
                        }
                        if (!LAUNCHER_PACKAGE.equals(base.getPackageName()) || !isMainLauncherProcess()) {
                            return;
                        }
                        launcherClassLoader = param.thisObject.getClass().getClassLoader();
                        invalidateLauncherIconDbIfStyleChanged(base);
                    }
                });
            }
            Method onCreate = Application.class.getDeclaredMethod("onCreate");
            onCreate.setAccessible(true);
            XposedBridge.hookMethod(onCreate, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof Application app)) {
                        return;
                    }
                    if (!packageName.equals(app.getPackageName())) {
                        return;
                    }
                    boolean mainLauncher = isLauncherPkg && isMainLauncherProcess();
                    if (mainLauncher) {
                        launcherClassLoader = app.getClass().getClassLoader();
                    }
                    lastProcessCacheSig = computeSignature(app);
                    registerProcessObservers(app, mainLauncher);
                    if (mainLauncher && !computeSignature(app).equals(lastAppliedSig)) {
                        scheduleLiveRefresh(app);
                    } else if (mainLauncher) {
                        // Ensure dynamically bound desktop widgets (e.g. Breeno Suggestions CardService)
                        // drop any stale cached icons after workspace inflation.
                        MAIN_HANDLER.postDelayed(() -> refreshCardServiceWidgets(app, launcherClassLoader), 1800L);
                    }
                }
            });
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static boolean isMainLauncherProcess() {
        try {
            String proc = Application.getProcessName();
            return proc == null || LAUNCHER_PACKAGE.equals(proc);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static final ThreadLocal<String> ICON_PACKAGE = new ThreadLocal<>();

    private static void pushIconPackage(XC_MethodHook.MethodHookParam param, String pkg) {
        if (pkg == null || pkg.isEmpty() || "android".equals(pkg)
                || LAUNCHER_PACKAGE.equals(pkg) || "com.android.systemui".equals(pkg)) return;
        if (ICON_PACKAGE.get() != null) return;
        param.setObjectExtra("ng_has_pkg_push", Boolean.TRUE);
        param.setObjectExtra("ng_previous_package", null);
        ICON_PACKAGE.set(pkg);
    }

    private static void popIconPackage(XC_MethodHook.MethodHookParam param) {
        if (!Boolean.TRUE.equals(param.getObjectExtra("ng_has_pkg_push"))) return;
        String previous = (String) param.getObjectExtra("ng_previous_package");
        if (previous == null) ICON_PACKAGE.remove();
        else ICON_PACKAGE.set(previous);
    }

    private static void installIconPackageHook() {
        XC_MethodHook stringArg1Hook = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length > 1 && param.args[1] instanceof String s) {
                    pushIconPackage(param, s);
                }
            }
            @Override protected void afterHookedMethod(MethodHookParam param) {
                popIconPackage(param);
            }
        };
        try {
            for (Method method : Class.forName("android.app.OplusThemeHelper").getDeclaredMethods()) {
                Class<?>[] types = method.getParameterTypes();
                if (method.getName().equals("getDrawable") && types.length >= 3
                        && types[1] == String.class && types[2] == int.class) {
                    XposedBridge.hookMethod(method, stringArg1Hook);
                }
            }
        } catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
            // Firmware without this helper keeps automatic detection.
        }
        try {
            for (Method method : Class.forName("android.app.OplusUXIconLoadHelper").getDeclaredMethods()) {
                Class<?>[] types = method.getParameterTypes();
                String name = method.getName();
                if ((name.equals("getDrawable") && types.length >= 4
                        && types[1] == String.class && types[2] == String.class && types[3] == int.class)
                        || (name.equals("loadOverlayResolverDrawable") && types.length >= 3
                        && types[1] == String.class && types[2] == int.class)) {
                    XposedBridge.hookMethod(method, stringArg1Hook);
                }
            }
        } catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
            // Firmware without UXIconLoadHelper keeps other package hooks.
        }
        try {
            for (Method method : Class.forName("android.app.ApplicationPackageManagerExtImpl").getDeclaredMethods()) {
                if (!method.getName().equals("interceptGetDrawableInLoadUnbadgedItemIcon")) continue;
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam param) {
                        String pkg = null;
                        if (param.args.length > 1 && param.args[1] instanceof PackageItemInfo item) {
                            pkg = item.packageName;
                        }
                        if ((pkg == null || pkg.isEmpty()) && param.args.length > 2
                                && param.args[2] instanceof ApplicationInfo ai) {
                            pkg = ai.packageName;
                        }
                        pushIconPackage(param, pkg);
                    }
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        popIconPackage(param);
                    }
                });
            }
        } catch (ClassNotFoundException | LinkageError | RuntimeException ignored) {
            // Firmware without ApplicationPackageManagerExtImpl keeps other package hooks.
        }
        try {
            Method loadUnbadged = PackageItemInfo.class.getDeclaredMethod("loadUnbadgedIcon", PackageManager.class);
            XposedBridge.hookMethod(loadUnbadged, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof PackageItemInfo item) {
                        pushIconPackage(param, item.packageName);
                    }
                }
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    popIconPackage(param);
                }
            });
        } catch (NoSuchMethodException | LinkageError | RuntimeException ignored) {
        }
        try {
            Method getIcon = LauncherActivityInfo.class.getDeclaredMethod("getIcon", int.class);
            XposedBridge.hookMethod(getIcon, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof LauncherActivityInfo info) {
                        ApplicationInfo ai = info.getApplicationInfo();
                        if (ai != null) pushIconPackage(param, ai.packageName);
                    }
                }
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    popIconPackage(param);
                }
            });
        } catch (NoSuchMethodException | LinkageError | RuntimeException ignored) {
        }
        try {
            Method getBadged = LauncherActivityInfo.class.getDeclaredMethod("getBadgedIcon", int.class);
            XposedBridge.hookMethod(getBadged, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof LauncherActivityInfo info) {
                        ApplicationInfo ai = info.getApplicationInfo();
                        if (ai != null) pushIconPackage(param, ai.packageName);
                    }
                }
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    popIconPackage(param);
                }
            });
        } catch (NoSuchMethodException | LinkageError | RuntimeException ignored) {
        }
        try {
            Method loadIcon = PackageItemInfo.class.getDeclaredMethod("loadIcon", PackageManager.class);
            XposedBridge.hookMethod(loadIcon, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof PackageItemInfo item) {
                        pushIconPackage(param, item.packageName);
                    }
                }
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    popIconPackage(param);
                }
            });
        } catch (NoSuchMethodException | LinkageError | RuntimeException ignored) {
        }
        try {
            Method pmGetDrawable = Class.forName("android.app.ApplicationPackageManager")
                    .getDeclaredMethod("getDrawable", String.class, int.class, ApplicationInfo.class);
            XposedBridge.hookMethod(pmGetDrawable, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length > 0 && param.args[0] instanceof String s) {
                        pushIconPackage(param, s);
                    }
                }
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    popIconPackage(param);
                }
            });
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError | RuntimeException ignored) {
        }
    }

    private static String resolvePackageFromResources(Resources res) {
        if (res == null) return null;
        try {
            Field implField = Resources.class.getDeclaredField("mResourcesImpl");
            implField.setAccessible(true);
            Object impl = implField.get(res);
            if (impl == null) return null;
            Field extField = impl.getClass().getDeclaredField("mResourcesImplExt");
            extField.setAccessible(true);
            Object ext = extField.get(impl);
            if (ext == null) return null;
            Method getPkg = ext.getClass().getMethod("getPackageName");
            Object name = getPkg.invoke(ext);
            if (name instanceof String s && !s.isEmpty()
                    && !"android".equals(s) && !LAUNCHER_PACKAGE.equals(s)
                    && !"com.android.systemui".equals(s)) {
                return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void installThirdPartyScaleHook() {
        if (!CONVERT_HOOKS_INSTALLED.compareAndSet(false, true)) {
            return;
        }
        try {
            installIconPackageHook();
            Class<?> convertIconCls = Class.forName("com.oplus.theme.OplusConvertIcon");
            Method convertIconBitmap = convertIconCls.getDeclaredMethod(
                    "convertIconBitmap", Drawable.class, Resources.class, boolean.class, boolean.class);
            convertIconBitmap.setAccessible(true);
            XposedBridge.hookMethod(convertIconBitmap, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(IN_CONVERT_GUARD.get())) {
                        return;
                    }
                    boolean isThirdPart = Boolean.TRUE.equals(param.args[2]);
                    boolean isCut = Boolean.TRUE.equals(param.args[3]);
                    Context guardCtx = currentApplication();
                    if (!isThirdPart || isCut || !(param.args[1] instanceof Resources res)
                            || guardCtx == null || !ThemePreferences.isModuleEffective(guardCtx)
                            || !currentIconPackProfile(guardCtx).supportsThirdPartyMatte()) {
                        return;
                    }
                    IN_CONVERT_GUARD.set(Boolean.TRUE);
                    try {
                        ensureConvertIconInitialized(convertIconCls, res);
                    } finally {
                        IN_CONVERT_GUARD.remove();
                    }
                }
            });

            Method maskBitmap = convertIconCls.getDeclaredMethod(
                    "maskBitmap", Drawable.class, Bitmap.class, Resources.class, Canvas.class);
            maskBitmap.setAccessible(true);
            XposedBridge.hookMethod(maskBitmap, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Integer depth = IN_MASK_BITMAP.get();
                    Context maskCtx = currentApplication();
                    if (maskCtx == null || !ThemePreferences.isModuleEffective(maskCtx)
                            || !currentIconPackProfile(maskCtx).supportsThirdPartyMatte()) {
                        return;
                    }
                    param.setObjectExtra("ng_mask_active", Boolean.TRUE);
                    IN_MASK_BITMAP.set(depth == null ? 1 : depth + 1);
                    param.setObjectExtra("ng_prev_drawable", CURRENT_MASK_DRAWABLE.get());
                    CURRENT_MASK_DRAWABLE.set(param.args[0] instanceof Drawable d ? d : null);
                    if (param.args[2] instanceof Resources res) {
                        ensureMaskBackdropDrawable(convertIconCls, res);
                        if (ICON_PACKAGE.get() == null) {
                            pushIconPackage(param, resolvePackageFromResources(res));
                        }
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    popIconPackage(param);
                    if (!Boolean.TRUE.equals(param.getObjectExtra("ng_mask_active"))) {
                        return;
                    }
                    Object prev = param.getObjectExtra("ng_prev_drawable");
                    if (prev instanceof Drawable d) {
                        CURRENT_MASK_DRAWABLE.set(d);
                    } else {
                        CURRENT_MASK_DRAWABLE.remove();
                    }
                    Integer depth = IN_MASK_BITMAP.get();
                    if (depth == null || depth <= 1) {
                        IN_MASK_BITMAP.remove();
                    } else {
                        IN_MASK_BITMAP.set(depth - 1);
                    }
                }
            });

            Class<?> maskUtilCls = Class.forName("com.oplus.theme.OplusMaskBitmapUtilities");
            Method scaleAndMask = maskUtilCls.getDeclaredMethod("scaleAndMaskBitmap", Bitmap.class);
            scaleAndMask.setAccessible(true);
            XposedBridge.hookMethod(scaleAndMask, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Integer depth = IN_MASK_BITMAP.get();
                    if (depth == null || depth <= 0) {
                        return;
                    }
                    if (!(param.args[0] instanceof Bitmap src) || src.isRecycled()) {
                        return;
                    }
                    Context ctx = currentApplication();
                    if (ctx == null || !ThemePreferences.isModuleEffective(ctx)) {
                        return;
                    }
                    if (!currentIconPackProfile(ctx).supportsThirdPartyMatte()) return;
                    if (!ThemePreferences.readThirdPartyIconRemoveBg(ctx)) return;
                    float scale = ThemePreferences.readThirdPartyIconScale(ctx);
                    String rules = ThemePreferences.iconRules(ctx);
                    String pkg = ICON_PACKAGE.get();
                    int mode = IconMatte.mode(rules, pkg);
                    int globalTint = ThemePreferences.readThirdPartyIconTint(ctx);
                    int effectMask = IconMatte.effectMask(rules, pkg, globalTint);
                    boolean explicitEffect = IconMatte.hasExplicitEffect(rules, pkg);
                    int style = (effectMask & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0
                            ? ThemePreferences.readIconStyle(ctx)
                            : ThemePreferences.ICON_STYLE_DEFAULT;
                    int accent = style == ThemePreferences.ICON_STYLE_DEFAULT ? -1 : resolveTileAccent(ctx);
                    int glossStrength = ThemePreferences.readThirdPartyIconGlossStrength(ctx);
                    int gradientStrength = ThemePreferences.readThirdPartyIconGradientStrength(ctx);
                    int gradientHue = ThemePreferences.readThirdPartyIconGradientHue(ctx);
                    PreparedIcon stripped = prepareThirdPartyIcon(src, CURRENT_MASK_DRAWABLE.get(), mode,
                            effectMask, style, accent,
                            glossStrength, gradientStrength, gradientHue);
                    if (stripped != null) {
                        param.setObjectExtra("ng_stripped_fg", stripped.bitmap());
                        param.setObjectExtra("ng_user_scale", scale);
                        param.setObjectExtra("ng_radius", ThemePreferences.readThirdPartyIconRadius(ctx));
                        param.setObjectExtra("ng_crop", stripped.fullFrame() ? 1f : ThemePreferences.readThirdPartyIconCrop(ctx));
                    } else if (explicitEffect && effectMask != ThemePreferences.THIRD_PARTY_ICON_TINT_OFF) {
                        param.setObjectExtra("ng_unstripped_effect", Boolean.TRUE);
                        param.setObjectExtra("ng_effect_mask", effectMask);
                        param.setObjectExtra("ng_effect_style", style);
                        param.setObjectExtra("ng_effect_accent", accent);
                        param.setObjectExtra("ng_gloss_strength", glossStrength);
                        param.setObjectExtra("ng_gradient_strength", gradientStrength);
                        param.setObjectExtra("ng_gradient_hue", gradientHue);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object strippedObj = param.getObjectExtra("ng_stripped_fg");
                    if (strippedObj instanceof Bitmap stripped) {
                        try {
                            if (param.getResult() instanceof Bitmap origOut && !origOut.isRecycled()) {
                                Object scaleObj = param.getObjectExtra("ng_user_scale");
                                float scale = scaleObj instanceof Float f ? f : 1f;
                                Bitmap normalized = renderNormalizedForeground(
                                        stripped, origOut.getWidth(), origOut.getHeight(),
                                        origOut.getDensity(), scale, (int) param.getObjectExtra("ng_radius"),
                                        (float) param.getObjectExtra("ng_crop"));
                                if (normalized != null) {
                                    param.setResult(normalized);
                                }
                            }
                        } finally {
                            if (!stripped.isRecycled()) {
                                stripped.recycle();
                            }
                        }
                    } else if (Boolean.TRUE.equals(param.getObjectExtra("ng_unstripped_effect"))) {
                        if (param.getResult() instanceof Bitmap origOut && !origOut.isRecycled()) {
                            Bitmap tinted = applyThirdPartyEffectMask(
                                    origOut,
                                    (int) param.getObjectExtra("ng_effect_mask"),
                                    (int) param.getObjectExtra("ng_effect_style"),
                                    (int) param.getObjectExtra("ng_effect_accent"),
                                    (int) param.getObjectExtra("ng_gloss_strength"),
                                    (int) param.getObjectExtra("ng_gradient_strength"),
                                    (int) param.getObjectExtra("ng_gradient_hue"),
                                    false);
                            if (tinted != null && tinted != origOut) {
                                param.setResult(tinted);
                            }
                        }
                    }
                }
            });
            XposedBridge.log("NotificationGlass: third-party icon guard & scale hooks installed for " + hookedPackage);
        } catch (Throwable error) {
            XposedBridge.log("NotificationGlass: third-party icon guard & scale hooks unavailable for " + hookedPackage);
            XposedBridge.log(error);
        }
    }

    private static void ensureConvertIconInitialized(Class<?> convertIconCls, Resources res) {
        try {
            Context ctx = currentApplication();
            String currentSig = ctx != null ? computeSignature(ctx) : "";
            Object bgType = getStaticField(convertIconCls, "sIconBgType");
            Object maskBmpObj = getStaticField(convertIconCls, "sMaskBitmap");
            boolean maskMissing = maskBmpObj == null
                    || (maskBmpObj instanceof Bitmap bmp && bmp.isRecycled());
            boolean bgTypeMissing = bgType == null || "NOTHING".equals(bgType.toString());
            IconPackPolicy.Profile profile = currentIconPackProfile(ctx);
            if (!profile.supportsThirdPartyMatte()) {
                return;
            }
            String bgTypeName = bgType != null ? bgType.toString() : "NOTHING";
            if ("COVER".equals(bgTypeName) || "SCALE".equals(bgTypeName)) {
                lastConvertInitFingerprint = profile.fingerprint;
                return;
            }
            boolean sigChanged = !currentSig.isEmpty() && !currentSig.equals(lastProcessCacheSig);
            if (!sigChanged && profile.fingerprint.equals(lastConvertInitFingerprint)) {
                return;
            }
            if (!maskMissing && !bgTypeMissing && !sigChanged) {
                return;
            }
            if (sigChanged && ctx != null) {
                refreshProcessIconCaches(ctx, true);
                return;
            }
            // Acquire OplusConvertIcon.class monitor first (matching initConvertIconForUser lock order).
            synchronized (convertIconCls) {
                bgType = getStaticField(convertIconCls, "sIconBgType");
                maskBmpObj = getStaticField(convertIconCls, "sMaskBitmap");
                maskMissing = maskBmpObj == null
                        || (maskBmpObj instanceof Bitmap bmp && bmp.isRecycled());
                bgTypeMissing = bgType == null || "NOTHING".equals(bgType.toString());
                if (!maskMissing && !bgTypeMissing) {
                    return;
                }
                IconPackPolicy.Profile lockedProfile = currentIconPackProfile(ctx);
                if (!lockedProfile.supportsThirdPartyMatte()) {
                    return;
                }
                int userId = getStaticIntField(convertIconCls, "mUserId", 0);
                String bgTypeLocked = bgType != null ? bgType.toString() : "NOTHING";
                if ("COVER".equals(bgTypeLocked) || "SCALE".equals(bgTypeLocked)) {
                    lastConvertInitFingerprint = lockedProfile.fingerprint;
                    return;
                }
                if (lockedProfile.fingerprint.equals(lastConvertInitFingerprint)) {
                    return;
                }
                setStaticField(convertIconCls, "sLastModified", -1L);
                setStaticField(convertIconCls, "sLastThemePrefix", null);
                Method initForUser = convertIconCls.getDeclaredMethod(
                        "initConvertIconForUser", Resources.class, int.class);
                initForUser.setAccessible(true);
                initForUser.invoke(null, res, userId);
                preloadMaskBackdropLocked(convertIconCls, res, userId, currentSig);
                lastConvertInitFingerprint = lockedProfile.fingerprint;
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    // Invoked inside OplusConvertIcon.maskBitmap(), which already holds sCanvas monitor.
    private static void ensureMaskBackdropDrawable(Class<?> convertIconCls, Resources res) {
        try {
            Context ctx = currentApplication();
            String currentSig = ctx != null ? computeSignature(ctx) : "";
            Object currentBg = getStaticField(convertIconCls, "sIconBackground");
            IconPackPolicy.Profile profile = currentIconPackProfile(ctx);
            if (!profile.supportsThirdPartyMatte()) {
                return;
            }
            if (currentBg instanceof Drawable && (currentSig.isEmpty() || currentSig.equals(lastBackdropSig))) {
                return;
            }
            String picName = getStaticField(convertIconCls, "sMaskBackgroundPic") instanceof String s && !s.isEmpty()
                    ? s : "new_iphone_style_bg.png";
            int userId = getStaticIntField(convertIconCls, "mUserId", 0);
            String resolvedPic = (!profile.backdropFileName().isEmpty()
                    && ("new_iphone_style_bg.png".equals(picName) || "icon_bg.png".equals(picName)))
                    ? profile.backdropFileName() : picName;
            Drawable loaded = loadLauncherThemeDrawable(convertIconCls.getClassLoader(), res, resolvedPic, userId);
            if (loaded != null) {
                setStaticField(convertIconCls, "sIconBackground", loaded);
                if (!currentSig.isEmpty()) {
                    lastBackdropSig = currentSig;
                }
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static void preloadMaskBackdropLocked(
            Class<?> convertIconCls, Resources res, int userId, String currentSig) {
        if (res == null) {
            return;
        }
        try {
            Object canvasLock = getStaticField(convertIconCls, "sCanvas");
            if (canvasLock == null) {
                return;
            }
            synchronized (canvasLock) {
                Object bgType = getStaticField(convertIconCls, "sIconBgType");
                IconPackPolicy.Profile profile = currentIconPackProfile(currentApplication());
                if (!profile.supportsThirdPartyMatte()) {
                    return;
                }
                if (bgType == null || !"MASK".equals(bgType.toString())) {
                    return;
                }
                String picName = getStaticField(convertIconCls, "sMaskBackgroundPic") instanceof String s && !s.isEmpty()
                        ? s : "new_iphone_style_bg.png";
                String resolvedPic = (!profile.backdropFileName().isEmpty()
                        && ("new_iphone_style_bg.png".equals(picName) || "icon_bg.png".equals(picName)))
                        ? profile.backdropFileName() : picName;
                Drawable loaded = loadLauncherThemeDrawable(convertIconCls.getClassLoader(), res, resolvedPic, userId);
                if (loaded != null) {
                    setStaticField(convertIconCls, "sIconBackground", loaded);
                    if (currentSig != null && !currentSig.isEmpty()) {
                        lastBackdropSig = currentSig;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Drawable loadLauncherThemeDrawable(
            ClassLoader cl, Resources res, String picName, int userId) {
        try {
            Class<?> thirdPartCls = Class.forName("com.oplus.theme.OplusThirdPartUtil", false, cl);
            Method getDrawable = thirdPartCls.getDeclaredMethod(
                    "getLauncherDrawableByNameForUser", Resources.class, String.class, int.class);
            getDrawable.setAccessible(true);
            Object result = getDrawable.invoke(null, res, picName, userId);
            return result instanceof Drawable d ? d : null;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return null;
        }
    }

    private record PreparedIcon(Bitmap bitmap, boolean fullFrame) {}

    // Returns non-null only when foreground extraction succeeds so stripped icons
    // use normalized layout scaling while unstripped icons stay on the native mask path.
    private static PreparedIcon prepareThirdPartyIcon(
            Bitmap src, Drawable original, int mode, int effectMask,
            int style, int accent,
            int glossStrength, int gradientStrength, int gradientHue) {
        if (mode == IconMatte.KEEP || src == null || src.isRecycled()) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (Math.min(w, h) < 8) return null;
        float ratio = Math.min(1f, 256f / Math.max(w, h));
        int width = Math.max(1, Math.round(w * ratio));
        int height = Math.max(1, Math.round(h * ratio));
        if (mode == IconMatte.AUTO && style == ThemePreferences.ICON_STYLE_GRADIENT
                && (effectMask & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0
                && gradientStrength > 0) {
            Bitmap art = fullArtworkLayer(original, width, height);
            if (art != null) {
                int[] px = new int[width * height];
                art.getPixels(px, 0, width, 0, 0, width, height);
                boolean fullFrame = IconMatte.renderArtwork(px, width, height, accent, gradientStrength, gradientHue,
                        (effectMask & ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS) != 0 ? glossStrength : 0);
                art.setPixels(px, 0, width, 0, 0, width, height);
                return new PreparedIcon(art, fullFrame);
            }
        }
        Bitmap sample = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sample);
        Rect bounds = new Rect(0, 0, width, height);
        if (original == null) {
            canvas.drawBitmap(src, null, bounds, new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            Rect previous = new Rect(original.getBounds());
            try {
                original.setBounds(bounds);
                original.draw(canvas);
            } catch (RuntimeException ignored) {
                sample.eraseColor(Color.TRANSPARENT);
                canvas.drawBitmap(src, null, bounds, new Paint(Paint.FILTER_BITMAP_FLAG));
            } finally {
                original.setBounds(previous);
            }
        }
        Bitmap mark = extractThirdPartyForeground(sample, original, mode);
        sample.recycle();
        if (mark == null) {
            return null;
        }
        if (effectMask != ThemePreferences.THIRD_PARTY_ICON_TINT_OFF) {
            mark = applyThirdPartyEffectMask(mark, effectMask, style, accent,
                    glossStrength, gradientStrength, gradientHue, true);
        }
        return new PreparedIcon(mark, false);
    }

    private static Bitmap applyThirdPartyEffectMask(Bitmap target, int effectMask, int style, int accent,
            int glossStrength, int gradientStrength, int gradientHue, boolean recycleSource) {
        if (target == null || target.isRecycled() || effectMask == ThemePreferences.THIRD_PARTY_ICON_TINT_OFF) {
            return target;
        }
        int active = IconMatte.activeEffects(effectMask, glossStrength, gradientStrength);
        boolean wantGradient = (active & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0;
        boolean wantGloss = (active & ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS) != 0;
        if (!wantGradient && !wantGloss) return target;
        int mw = target.getWidth(), mh = target.getHeight();
        int[] px = new int[mw * mh];
        target.getPixels(px, 0, mw, 0, 0, mw, mh);
        if (wantGradient) {
            IconMatte.applyStyleMaterial(px, mw, mh, style, accent,
                    gradientStrength, gradientHue, wantGloss ? glossStrength : 0);
        } else {
            IconMatte.applyFrostedMist(px, mw, mh, glossStrength);
        }
        Bitmap tinted = Bitmap.createBitmap(px, mw, mh, Bitmap.Config.ARGB_8888);
        tinted.setDensity(target.getDensity());
        if (recycleSource) {
            target.recycle();
        }
        return tinted;
    }

    private static Bitmap fullArtworkLayer(Drawable original, int width, int height) {
        if (!(original instanceof AdaptiveIconDrawable adaptive)) return null;
        Drawable layer = adaptive.getForeground();
        if (layer == null) return null;
        // Test at a fixed size so the launcher and the preview classify the same source alike.
        Bitmap probe = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888);
        Rect saved = new Rect(layer.getBounds());
        try {
            layer.setBounds(0, 0, 112, 112);
            layer.draw(new Canvas(probe));
            int[] pixels = new int[112 * 112];
            probe.getPixels(pixels, 0, 112, 0, 0, 112, 112);
            if (!IconMatte.fullArtwork(pixels, 112, 112)) return null;
            Bitmap full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            layer.setBounds(0, 0, width, height);
            layer.draw(new Canvas(full));
            return full;
        } catch (RuntimeException ignored) {
            return null;
        } finally {
            layer.setBounds(saved);
            probe.recycle();
        }
    }

    static boolean canAutoRemoveBackground(Drawable original) {
        return canExtract(original, IconMatte.AUTO);
    }

    static boolean canExtract(Drawable original, int mode) {
        if (original == null) return false;
        final int size = 240;
        Bitmap sample = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sample);
        Rect previous = new Rect(original.getBounds());
        try {
            original.setBounds(0, 0, size, size);
            original.draw(canvas);
            Bitmap result = extractThirdPartyForeground(sample, original, mode);
            if (result == null) return false;
            result.recycle();
            return true;
        } catch (RuntimeException ignored) {
            return false;
        } finally {
            original.setBounds(previous);
            if (!sample.isRecycled()) {
                sample.recycle();
            }
        }
    }

    private static Bitmap extractThirdPartyForeground(Bitmap src, Drawable original, int mode) {
        if (mode == IconMatte.KEEP || src == null || src.isRecycled()) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w < 8 || h < 8 || w > 512 || h > 512) return null;
        boolean force = mode == IconMatte.FORCE;
        // If the background carries artwork, analyse the composite instead of
        // dropping that layer. Some adaptive icons duplicate the mark in both.
        boolean composite = original instanceof AdaptiveIconDrawable adaptive && !force
                && adaptive.getBackground() != null && !isUniformBackgroundDrawable(adaptive.getBackground());
        Bitmap layer = composite ? null : tryExtractAdaptiveForeground(original, w, h);
        if (layer != null && !force) return layer;
        Bitmap input = layer == null ? src : layer;
        int[] pixels = new int[w * h];
        input.getPixels(pixels, 0, w, 0, 0, w, h);
        int[] mark = force && original instanceof AdaptiveIconDrawable
                ? IconMatte.enclosedGlyph(pixels, w, h) : null;
        if (mark == null) mark = IconMatte.separate(pixels, w, h);
        Bitmap result = mark == null ? null : Bitmap.createBitmap(mark, w, h, Bitmap.Config.ARGB_8888);
        if (result == null && force) result = tryStripFlatEdgeBackground(input);
        if (result == null && force) result = tryPeelInnerSolidContainer(input);
        if (result == null) return layer;
        if (layer != null) layer.recycle();
        return result;
    }

    static boolean canRemoveThirdPartyBackground(Bitmap sampleBmp, Drawable rawDrawable) {
        Bitmap stripped = extractThirdPartyForeground(sampleBmp, rawDrawable, IconMatte.AUTO);
        if (stripped != null) {
            if (!stripped.isRecycled()) {
                stripped.recycle();
            }
            return true;
        }
        return false;
    }

    static float scorePictorialIcon(Bitmap sampleBmp) {
        if (sampleBmp == null || sampleBmp.isRecycled()) {
            return 0f;
        }
        int w = sampleBmp.getWidth();
        int h = sampleBmp.getHeight();
        if (w < 8 || h < 8) {
            return 0f;
        }
        int[] px = new int[w * h];
        sampleBmp.getPixels(px, 0, w, 0, 0, w, h);
        boolean[] seen = new boolean[4096];
        boolean[] edgeSeen = new boolean[4096];
        int buckets = 0;
        int edgeBuckets = 0;
        int opaque = 0;
        int edgeOpaque = 0;
        int edgeTotal = 0;
        long gradSum = 0L;
        int gradCount = 0;
        int band = Math.max(2, Math.min(w, h) / 10);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            boolean onEdgeY = y < band || y >= h - band;
            for (int x = 0; x < w; x++) {
                boolean onEdge = onEdgeY || x < band || x >= w - band;
                if (onEdge) edgeTotal++;
                int c = px[row + x];
                if (((c >>> 24) & 0xff) < 200) continue;
                opaque++;
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;
                int key = ((r >>> 4) << 8) | ((g >>> 4) << 4) | (b >>> 4);
                if (!seen[key]) {
                    seen[key] = true;
                    buckets++;
                }
                if (onEdge) {
                    edgeOpaque++;
                    if (!edgeSeen[key]) {
                        edgeSeen[key] = true;
                        edgeBuckets++;
                    }
                }
                if (x + 1 < w) {
                    int n = px[row + x + 1];
                    if (((n >>> 24) & 0xff) >= 200) {
                        gradSum += maxChannelDiff(n, r, g, b);
                        gradCount++;
                    }
                }
                if (y + 1 < h) {
                    int n = px[row + w + x];
                    if (((n >>> 24) & 0xff) >= 200) {
                        gradSum += maxChannelDiff(n, r, g, b);
                        gradCount++;
                    }
                }
            }
        }
        if (opaque < w * h * 0.82f || edgeOpaque < edgeTotal * 0.82f || buckets < 20 || edgeBuckets < 8) {
            return 0f;
        }
        float meanGrad = gradCount > 0 ? (float) gradSum / gradCount : 0f;
        return buckets * 2.0f + edgeBuckets * 3.0f + meanGrad * 1.6f;
    }

    private static Bitmap tryExtractAdaptiveForeground(Drawable origDrawable, int w, int h) {
        if (!(origDrawable instanceof AdaptiveIconDrawable adaptive)) {
            return null;
        }
        Drawable fg = adaptive.getForeground();
        if (fg == null) {
            return null;
        }
        Bitmap fgBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(fgBmp);
        Rect prevBounds = new Rect(fg.getBounds());
        try {
            // Standard Android AdaptiveIcon full layer is 108dp for a 72dp viewport (1.5x).
            int padX = w / 4;
            int padY = h / 4;
            fg.setBounds(-padX, -padY, w + padX, h + padY);
            fg.draw(c);
        } catch (Throwable ignored) {
            fgBmp.recycle();
            return null;
        } finally {
            try {
                fg.setBounds(prevBounds);
            } catch (Throwable ignored) {
            }
        }
        int total = w * h;
        int[] px = new int[total];
        fgBmp.getPixels(px, 0, w, 0, 0, w, h);
        int nonTrans = 0;
        for (int p : px) {
            if (((p >>> 24) & 0xff) >= 24) {
                nonTrans++;
            }
        }
        float ratio = nonTrans / (float) total;
        if (ratio < 0.02f || ratio > 0.90f) {
            fgBmp.recycle();
            return null;
        }
        return fgBmp;
    }

    private static boolean isUniformBackgroundDrawable(Drawable bg) {
        final int s = 64;
        Bitmap sample = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(sample);
        Rect prevBounds = new Rect(bg.getBounds());
        try {
            bg.setBounds(0, 0, s, s);
            bg.draw(c);
        } catch (Throwable ignored) {
            sample.recycle();
            return false;
        } finally {
            try {
                bg.setBounds(prevBounds);
            } catch (Throwable ignored) {
            }
        }
        int[] px = new int[s * s];
        sample.getPixels(px, 0, s, 0, 0, s, s);
        sample.recycle();
        return IconMatte.plainLayer(px, s);
    }

    /**
     * Peels a full-size roughly-square/circular solid or smooth-gradient container
     * (e.g. Tieba blue square, Hupu red circle, Telegram/Steam colored circle)
     * while protecting non-square iconic shapes like YouTube's landscape play button
     * or Proton's envelope, and rejecting pictorial artwork.
     */
    private static Bitmap tryPeelInnerSolidContainer(Bitmap src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int total = w * h;
        if (total <= 0 || total > 512 * 512) {
            return null;
        }
        if (scorePictorialIcon(src) > 0f) {
            return null;
        }
        int[] pixels = new int[total];
        src.getPixels(pixels, 0, w, 0, 0, w, h);

        int minX = w, minY = h, maxX = -1, maxY = -1;
        int opaqueCount = 0;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if (((pixels[row + x] >>> 24) & 0xff) >= 24) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    opaqueCount++;
                }
            }
        }
        if (opaqueCount == 0 || maxX <= minX || maxY <= minY) {
            return null;
        }
        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        float aspect = bw / (float) bh;
        if (aspect < 0.85f || aspect > 1.18f) {
            return null;
        }
        if (Math.max(bw, bh) < Math.min(w, h) * 0.52f) {
            return null;
        }
        float fillRatio = opaqueCount / (float) (bw * bh);
        if (fillRatio < 0.72f) {
            return null;
        }

        // Collect boundary pixels of the opaque container and their inward samples.
        int[] rHist = new int[256];
        int[] gHist = new int[256];
        int[] bHist = new int[256];
        int maxRim = Math.min(total, (bw + bh) * 6);
        int[] rimIndices = new int[maxRim];
        int[] rimInwardIndices = new int[maxRim];
        int rimCount = 0;
        int rimOpaque = 0;
        int inset = Math.min(bw, bh) >= 96 ? 3 : 2;
        int midX = (minX + maxX) / 2;
        int midY = (minY + maxY) / 2;
        for (int y = minY; y <= maxY; y++) {
            int row = y * w;
            for (int x = minX; x <= maxX; x++) {
                int idx = row + x;
                int c = pixels[idx];
                if (((c >>> 24) & 0xff) < 200) continue;
                boolean onBoundary = x == minX || x == maxX || y == minY || y == maxY
                        || ((pixels[idx - 1] >>> 24) & 0xff) < 200
                        || ((pixels[idx + 1] >>> 24) & 0xff) < 200
                        || ((pixels[idx - w] >>> 24) & 0xff) < 200
                        || ((pixels[idx + w] >>> 24) & 0xff) < 200;
                if (!onBoundary) continue;
                int ix = x + (x < midX ? inset : -inset);
                int iy = y + (y < midY ? inset : -inset);
                ix = Math.max(minX, Math.min(maxX, ix));
                iy = Math.max(minY, Math.min(maxY, iy));
                int inIdx = iy * w + ix;
                int ic = pixels[inIdx];
                if (((ic >>> 24) & 0xff) >= 200) {
                    rHist[(ic >>> 16) & 0xff]++;
                    gHist[(ic >>> 8) & 0xff]++;
                    bHist[ic & 0xff]++;
                    rimOpaque++;
                }
                if (rimCount < maxRim) {
                    rimIndices[rimCount] = idx;
                    rimInwardIndices[rimCount] = inIdx;
                    rimCount++;
                }
            }
        }
        if (rimOpaque < 24 || rimCount < 24) {
            return null;
        }
        int mid = rimOpaque / 2;
        int mr = medianChannel(rHist, mid);
        int mg = medianChannel(gHist, mid);
        int mb = medianChannel(bHist, mid);

        // Verify the container rim is either uniform OR a smooth gradient (small local steps).
        int closeRim = 0;
        int smoothRim = 0;
        int smoothTotal = 0;
        for (int i = 0; i < rimCount; i++) {
            int inIdx = rimInwardIndices[i];
            int ic = pixels[inIdx];
            if (maxChannelDiff(ic, mr, mg, mb) <= 135) {
                closeRim++;
            }
            int ix = inIdx % w;
            int iy = inIdx / w;
            int nx = ix + (ix < midX ? 1 : -1);
            int ny = iy + (iy < midY ? 1 : -1);
            if (nx >= minX && nx <= maxX && ny >= minY && ny <= maxY) {
                int nc = pixels[ny * w + nx];
                if (((nc >>> 24) & 0xff) >= 200) {
                    smoothTotal++;
                    if (maxChannelDiff(ic, (nc >>> 16) & 0xff, (nc >>> 8) & 0xff, nc & 0xff) <= 18) {
                        smoothRim++;
                    }
                }
            }
        }
        if (closeRim < rimCount * 0.72f || (smoothTotal >= 16 && smoothRim < smoothTotal * 0.78f)) {
            return null;
        }

        // Smooth-gradient-aware BFS starting from the container rim and inward seeds.
        byte[] bgMask = new byte[total];
        int[] queue = new int[total];
        int head = 0;
        int tail = 0;
        final int maxDrift = 148;
        final int maxStep = 16;
        for (int i = 0; i < rimCount; i++) {
            int idx = rimIndices[i];
            int inIdx = rimInwardIndices[i];
            int ic = pixels[inIdx];
            if (((ic >>> 24) & 0xff) >= 200 && maxChannelDiff(ic, mr, mg, mb) <= maxDrift) {
                if (bgMask[idx] == 0) {
                    bgMask[idx] = 1;
                    queue[tail++] = idx;
                }
                if (bgMask[inIdx] == 0) {
                    bgMask[inIdx] = 1;
                    queue[tail++] = inIdx;
                }
            }
        }
        if (tail == 0) {
            return null;
        }
        while (head < tail) {
            int idx = queue[head++];
            int cur = pixels[idx];
            int cr = (cur >>> 16) & 0xff;
            int cg = (cur >>> 8) & 0xff;
            int cb = cur & 0xff;
            int x = idx % w;
            int y = idx / w;
            int[] neighbors = {
                    x > 0 ? idx - 1 : -1,
                    x + 1 < w ? idx + 1 : -1,
                    y > 0 ? idx - w : -1,
                    y + 1 < h ? idx + w : -1
            };
            for (int n : neighbors) {
                if (n < 0 || bgMask[n] != 0) continue;
                int nc = pixels[n];
                int na = (nc >>> 24) & 0xff;
                if (na < 200) {
                    bgMask[n] = 1;
                    queue[tail++] = n;
                    continue;
                }
                int drift = maxChannelDiff(nc, mr, mg, mb);
                int step = maxChannelDiff(nc, cr, cg, cb);
                if (drift <= 36 || (drift <= maxDrift && step <= maxStep)) {
                    bgMask[n] = 1;
                    queue[tail++] = n;
                }
            }
        }

        int remain = 0;
        int remainOpaque = 0;
        int rMinX = w, rMinY = h, rMaxX = -1, rMaxY = -1;
        int[] rrHist = new int[256];
        int[] rgHist = new int[256];
        int[] rbHist = new int[256];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                if (bgMask[idx] == 1) {
                    pixels[idx] = 0;
                    continue;
                }
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a < 16) continue;
                boolean touchesBg = (x > 0 && bgMask[idx - 1] == 1)
                        || (x + 1 < w && bgMask[idx + 1] == 1)
                        || (y > 0 && bgMask[idx - w] == 1)
                        || (y + 1 < h && bgMask[idx + w] == 1);
                if (touchesBg) {
                    int diff = maxChannelDiff(c, mr, mg, mb);
                    if (diff < 80) {
                        float keep = clamp01((diff - 24f) / 56f);
                        int newA = clampByte(Math.round(a * keep));
                        pixels[idx] = (newA << 24) | (c & 0x00ffffff);
                        a = newA;
                    }
                }
                if (a >= 24) remain++;
                if (a >= 200) {
                    remainOpaque++;
                    if (x < rMinX) rMinX = x;
                    if (x > rMaxX) rMaxX = x;
                    if (y < rMinY) rMinY = y;
                    if (y > rMaxY) rMaxY = y;
                    rrHist[(c >>> 16) & 0xff]++;
                    rgHist[(c >>> 8) & 0xff]++;
                    rbHist[c & 0xff]++;
                }
            }
        }
        float remainRatio = remain / (float) opaqueCount;
        if (remainRatio < 0.04f || remainRatio > 0.68f) {
            return null;
        }
        // Reject peeling iconic rings (e.g. Mi Fitness orange ring) where removing the outer
        // color leaves only a featureless solid single-color disk or square.
        if (remainOpaque > 16 && rMaxX > rMinX && rMaxY > rMinY) {
            int rbw = rMaxX - rMinX + 1;
            int rbh = rMaxY - rMinY + 1;
            float rAspect = rbw / (float) rbh;
            float rFill = remainOpaque / (float) (rbw * rbh);
            if (rAspect >= 0.85f && rAspect <= 1.18f && rFill >= 0.72f) {
                int rMid = remainOpaque / 2;
                int rmr = medianChannel(rrHist, rMid);
                int rmg = medianChannel(rgHist, rMid);
                int rmb = medianChannel(rbHist, rMid);
                int uniformRemain = 0;
                for (int y = rMinY; y <= rMaxY; y++) {
                    int row = y * w;
                    for (int x = rMinX; x <= rMaxX; x++) {
                        int c = pixels[row + x];
                        if (((c >>> 24) & 0xff) >= 200 && maxChannelDiff(c, rmr, rmg, rmb) <= 36) {
                            uniformRemain++;
                        }
                    }
                }
                if (uniformRemain >= remainOpaque * 0.85f) {
                    return null;
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap tryStripFlatEdgeBackground(Bitmap src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int total = w * h;
        if (total <= 0 || total > 512 * 512) {
            return null;
        }
        int edgeColor = sampleUniformOpaqueEdgeColor(src, w, h, 0.70f, 34);
        if (edgeColor == 0) {
            return null;
        }
        int er = (edgeColor >>> 16) & 0xff;
        int eg = (edgeColor >>> 8) & 0xff;
        int eb = edgeColor & 0xff;
        int[] pixels = new int[total];
        src.getPixels(pixels, 0, w, 0, 0, w, h);

        byte[] bgMask = new byte[total];
        int[] queue = new int[total];
        int head = 0;
        int tail = 0;
        final int hardTol = 38;
        final int softTol = 74;

        // Seed from outer border (inset=0) AND an inset ring so rounded-corner shadows or
        // thin anti-aliased outlines at the outer 1-2px edge don't block BFS from reaching
        // the solid/white background inside.
        int inset = Math.max(2, Math.min(w, h) / 14);
        int[] rings = inset * 2 < Math.min(w, h) ? new int[]{0, inset} : new int[]{0};
        for (int r : rings) {
            int x0 = r;
            int x1 = w - 1 - r;
            int y0 = r;
            int y1 = h - 1 - r;
            for (int x = x0; x <= x1; x++) {
                int top = y0 * w + x;
                if (bgMask[top] == 0 && isBgSeed(pixels[top], er, eg, eb, hardTol)) {
                    bgMask[top] = 1;
                    queue[tail++] = top;
                }
                int bot = y1 * w + x;
                if (bgMask[bot] == 0 && isBgSeed(pixels[bot], er, eg, eb, hardTol)) {
                    bgMask[bot] = 1;
                    queue[tail++] = bot;
                }
            }
            for (int y = y0 + 1; y < y1; y++) {
                int left = y * w + x0;
                if (bgMask[left] == 0 && isBgSeed(pixels[left], er, eg, eb, hardTol)) {
                    bgMask[left] = 1;
                    queue[tail++] = left;
                }
                int right = y * w + x1;
                if (bgMask[right] == 0 && isBgSeed(pixels[right], er, eg, eb, hardTol)) {
                    bgMask[right] = 1;
                    queue[tail++] = right;
                }
            }
        }
        if (tail == 0) {
            return null;
        }
        while (head < tail) {
            int idx = queue[head++];
            int x = idx % w;
            int y = idx / w;
            if (x > 0) {
                int n = idx - 1;
                if (bgMask[n] == 0 && isBgSeed(pixels[n], er, eg, eb, hardTol)) {
                    bgMask[n] = 1;
                    queue[tail++] = n;
                }
            }
            if (x + 1 < w) {
                int n = idx + 1;
                if (bgMask[n] == 0 && isBgSeed(pixels[n], er, eg, eb, hardTol)) {
                    bgMask[n] = 1;
                    queue[tail++] = n;
                }
            }
            if (y > 0) {
                int n = idx - w;
                if (bgMask[n] == 0 && isBgSeed(pixels[n], er, eg, eb, hardTol)) {
                    bgMask[n] = 1;
                    queue[tail++] = n;
                }
            }
            if (y + 1 < h) {
                int n = idx + w;
                if (bgMask[n] == 0 && isBgSeed(pixels[n], er, eg, eb, hardTol)) {
                    bgMask[n] = 1;
                    queue[tail++] = n;
                }
            }
        }

        int remain = 0;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                if (bgMask[idx] == 1) {
                    pixels[idx] = 0;
                    continue;
                }
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a < 16) {
                    continue;
                }
                boolean touchesBg = (x > 0 && bgMask[idx - 1] == 1)
                        || (x + 1 < w && bgMask[idx + 1] == 1)
                        || (y > 0 && bgMask[idx - w] == 1)
                        || (y + 1 < h && bgMask[idx + w] == 1);
                if (touchesBg) {
                    int diff = maxChannelDiff(c, er, eg, eb);
                    if (diff < softTol) {
                        float keep = clamp01((diff - hardTol * 0.6f) / (softTol - hardTol * 0.6f));
                        int newA = clampByte(Math.round(a * keep));
                        pixels[idx] = (newA << 24) | (c & 0x00ffffff);
                        if (newA >= 24) {
                            remain++;
                        }
                        continue;
                    }
                }
                if (a >= 24) {
                    remain++;
                }
            }
        }
        float remainRatio = remain / (float) total;
        if (remainRatio < 0.03f || remainRatio > 0.84f) {
            return null;
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }

    private static boolean isBgSeed(int c, int er, int eg, int eb, int tol) {
        int a = (c >>> 24) & 0xff;
        if (a < 24) {
            return true;
        }
        return maxChannelDiff(c, er, eg, eb) <= tol;
    }

    private static int maxChannelDiff(int c, int er, int eg, int eb) {
        int dr = Math.abs(((c >>> 16) & 0xff) - er);
        int dg = Math.abs(((c >>> 8) & 0xff) - eg);
        int db = Math.abs((c & 0xff) - eb);
        return Math.max(dr, Math.max(dg, db));
    }

    private static Bitmap renderNormalizedForeground(
            Bitmap fg, int targetW, int targetH, int density, float userScale, int radiusDelta, float crop) {
        int fw = fg.getWidth();
        int fh = fg.getHeight();
        int[] px = new int[fw * fh];
        fg.getPixels(px, 0, fw, 0, 0, fw, fh);
        int minX = fw, minY = fh, maxX = -1, maxY = -1;
        double lumaSum = 0d;
        int highSatCount = 0;
        int fgCount = 0;
        for (int y = 0; y < fh; y++) {
            int row = y * fw;
            for (int x = 0; x < fw; x++) {
                int c = px[row + x];
                int a = (c >>> 24) & 0xff;
                if (a < 24) {
                    continue;
                }
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;
                lumaSum += 0.2126 * r + 0.7152 * g + 0.0722 * b;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                if (mx > 0 && (mx - mn) / (float) mx >= 0.22f) {
                    highSatCount++;
                }
                fgCount++;
            }
        }
        if (fgCount == 0 || maxX < minX || maxY < minY) {
            return null;
        }
        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        float fillRatio = IconMatte.fillRatio(radiusDelta, userScale);
        float maxSide = Math.min(targetW, targetH) * fillRatio;
        float fit = maxSide / Math.max(bw, bh);
        float drawW = bw * fit;
        float drawH = bh * fit;
        float left = (targetW - drawW) * 0.5f;
        float top = (targetH - drawH) * 0.5f;

        Bitmap out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        out.setDensity(density);
        Canvas canvas = new Canvas(out);
        Rect srcRect = new Rect(minX, minY, maxX + 1, maxY + 1);
        RectF dstRect = new RectF(left, top, left + drawW, top + drawH);

        // Clip the fitted artwork, never the glass tile. Full crop preserves corner badges.
        if (crop < .999f) {
            float dx = drawW * (1f - crop) * .5f, dy = drawH * (1f - crop) * .5f;
            canvas.clipRect(left + dx, top + dy, left + drawW - dx, top + drawH - dy);
        }

        // Add subtle contact shadow (slightly stronger for near-white monochrome foregrounds).
        double avgLuma = lumaSum / fgCount;
        float satRatio = highSatCount / (float) fgCount;
        boolean paleMono = avgLuma > 232d && satRatio < 0.14f;
        int shadowAlpha = paleMono ? 0x52 : 0x26;
        try {
            Bitmap alphaMask = fg.extractAlpha();
            Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            shadowPaint.setColor(Color.argb(shadowAlpha, 12, 18, 32));
            float blur = Math.max(1.5f, Math.min(targetW, targetH) * (paleMono ? 0.030f : 0.020f));
            shadowPaint.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
            float dy = Math.max(1f, targetH * 0.014f);
            RectF shadowRect = new RectF(dstRect.left, dstRect.top + dy, dstRect.right, dstRect.bottom + dy);
            canvas.drawBitmap(alphaMask, srcRect, shadowRect, shadowPaint);
            alphaMask.recycle();
        } catch (Throwable ignored) {
        }

        Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(fg, srcRect, dstRect, drawPaint);
        return out;
    }

    private static int sampleUniformOpaqueEdgeColor(
            Bitmap src, int w, int h, float minUniformRatio, int maxDiffTol) {
        int[] rHist = new int[256];
        int[] gHist = new int[256];
        int[] bHist = new int[256];
        int inset = 0;
        int opaqueCount = collectBorderOpaqueSamples(src, w, h, 0, rHist, gHist, bHist);
        if (opaqueCount < 0) {
            inset = Math.max(4, Math.min(w, h) / 10);
            if (inset * 2 < Math.min(w, h)) {
                opaqueCount = collectBorderOpaqueSamples(src, w, h, inset, rHist, gHist, bHist);
            }
        }
        if (opaqueCount <= 0) {
            return 0;
        }
        int mid = opaqueCount / 2;
        int mr = medianChannel(rHist, mid);
        int mg = medianChannel(gHist, mid);
        int mb = medianChannel(bHist, mid);

        int x0 = inset;
        int x1 = w - 1 - inset;
        int y0 = inset;
        int y1 = h - 1 - inset;
        int step = Math.max(1, Math.min(w, h) / 48);
        int close = 0;
        for (int x = x0; x <= x1; x += step) {
            if (isCloseOpaque(src.getPixel(x, y0), mr, mg, mb, maxDiffTol)) close++;
            if (isCloseOpaque(src.getPixel(x, y1), mr, mg, mb, maxDiffTol)) close++;
        }
        for (int y = y0 + step; y < y1; y += step) {
            if (isCloseOpaque(src.getPixel(x0, y), mr, mg, mb, maxDiffTol)) close++;
            if (isCloseOpaque(src.getPixel(x1, y), mr, mg, mb, maxDiffTol)) close++;
        }
        return close >= opaqueCount * minUniformRatio ? Color.argb(255, mr, mg, mb) : 0;
    }

    private static boolean isCloseOpaque(int c, int mr, int mg, int mb, int tol) {
        return ((c >>> 24) & 0xff) >= 200 && maxChannelDiff(c, mr, mg, mb) <= tol;
    }

    private static int sampleOpaqueEdgeBackgroundColor(Bitmap src, int w, int h) {
        int[] rHist = new int[256];
        int[] gHist = new int[256];
        int[] bHist = new int[256];
        int opaqueCount = collectBorderOpaqueSamples(src, w, h, 0, rHist, gHist, bHist);
        if (opaqueCount < 0) {
            int inset = Math.max(4, Math.min(w, h) / 10);
            if (inset * 2 < Math.min(w, h)) {
                opaqueCount = collectBorderOpaqueSamples(src, w, h, inset, rHist, gHist, bHist);
            }
        }
        if (opaqueCount <= 0) {
            return 0;
        }
        int mid = opaqueCount / 2;
        return Color.argb(255,
                medianChannel(rHist, mid),
                medianChannel(gHist, mid),
                medianChannel(bHist, mid));
    }

    private static int collectBorderOpaqueSamples(
            Bitmap src, int w, int h, int inset, int[] rHist, int[] gHist, int[] bHist) {
        java.util.Arrays.fill(rHist, 0);
        java.util.Arrays.fill(gHist, 0);
        java.util.Arrays.fill(bHist, 0);
        int x0 = inset;
        int x1 = w - 1 - inset;
        int y0 = inset;
        int y1 = h - 1 - inset;
        if (x0 >= x1 || y0 >= y1) {
            return -1;
        }
        int step = Math.max(1, Math.min(w, h) / 48);
        int total = 0;
        int opaque = 0;
        for (int x = x0; x <= x1; x += step) {
            total += 2;
            opaque += recordOpaquePixel(src.getPixel(x, y0), rHist, gHist, bHist);
            opaque += recordOpaquePixel(src.getPixel(x, y1), rHist, gHist, bHist);
        }
        for (int y = y0 + step; y < y1; y += step) {
            total += 2;
            opaque += recordOpaquePixel(src.getPixel(x0, y), rHist, gHist, bHist);
            opaque += recordOpaquePixel(src.getPixel(x1, y), rHist, gHist, bHist);
        }
        float minRatio = inset == 0 ? 0.40f : 0.70f;
        return total > 0 && opaque >= total * minRatio ? opaque : -1;
    }

    private static int recordOpaquePixel(int c, int[] rHist, int[] gHist, int[] bHist) {
        if (((c >>> 24) & 0xff) < 200) {
            return 0;
        }
        rHist[(c >>> 16) & 0xff]++;
        gHist[(c >>> 8) & 0xff]++;
        bHist[c & 0xff]++;
        return 1;
    }

    private static int medianChannel(int[] hist, int mid) {
        int acc = 0;
        for (int i = 0; i < 256; i++) {
            acc += hist[i];
            if (acc > mid) {
                return i;
            }
        }
        return 0;
    }

    private static String computeSignature(Context ctx) {
        boolean effective = ThemePreferences.isModuleEffective(ctx);
        int style = effective ? ThemePreferences.readIconStyle(ctx) : ThemePreferences.ICON_STYLE_DEFAULT;
        int accent = style == ThemePreferences.ICON_STYLE_DEFAULT ? -1 : resolveTileAccent(ctx);
        int ornament = style == ThemePreferences.ICON_STYLE_GRADIENT
                ? LockWallpaper.resolveControlCenterOrnament(ctx)
                : ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        int radius = effective
                ? ThemePreferences.readThirdPartyIconRadius(ctx)
                : ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT;
        float crop = effective
                ? ThemePreferences.readThirdPartyIconCrop(ctx)
                : ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT;
        int cropPct = Math.round(crop * 100f);
        float scale = effective
                ? ThemePreferences.readThirdPartyIconScale(ctx)
                : ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT;
        int scalePct = Math.round(scale * 100f);
        boolean removeBg = effective && ThemePreferences.readThirdPartyIconRemoveBg(ctx);
        int tintMode = removeBg ? ThemePreferences.readThirdPartyIconTint(ctx) : ThemePreferences.THIRD_PARTY_ICON_TINT_OFF;
        int glossStrength = effective ? ThemePreferences.readThirdPartyIconGlossStrength(ctx)
                : ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT;
        int gradientStrength = effective ? ThemePreferences.readThirdPartyIconGradientStrength(ctx)
                : ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT;
        int gradientHue = effective ? ThemePreferences.readThirdPartyIconGradientHue(ctx)
                : ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT;

        MaterialParams mp = style == ThemePreferences.ICON_STYLE_GRADIENT
                ? MaterialParams.refresh(ctx)
                : MaterialParams.STANDARD;
        int gOrnament = style == ThemePreferences.ICON_STYLE_GRADIENT
                ? mp.gradientOrnament() : MaterialParams.DEFAULT_GRADIENT_ORNAMENT;
        int gContrast = style == ThemePreferences.ICON_STYLE_GRADIENT
                ? mp.gradientContrast() : MaterialParams.DEFAULT_GRADIENT_CONTRAST;
        int gSaturation = style == ThemePreferences.ICON_STYLE_GRADIENT
                ? mp.gradientSaturation() : MaterialParams.DEFAULT_GRADIENT_SATURATION;
        String globalSig = "|ge14:" + tintMode + ":" + glossStrength + ":" + gradientStrength + ":" + gradientHue;
        String tintSig = (style == ThemePreferences.ICON_STYLE_GRADIENT ? "|cs21:" : "|cs17:") + tintMode + ":" + glossStrength + ":" + gradientStrength + ":" + gradientHue;
        return "v15|" + style + "|" + accent + "|" + ornament + "|" + radius + "|" + cropPct + "|" + scalePct
                + "|" + gOrnament + "|" + gContrast + "|" + gSaturation + globalSig
                + (removeBg ? "|rb6:" + ThemePreferences.iconRules(ctx).hashCode() + tintSig : "")
                + "|ip1:" + currentIconPackProfile(ctx).signatureToken();
    }

    private static File signatureFile(Context ctx) {
        Context deCtx = ctx.createDeviceProtectedStorageContext();
        return new File(deCtx.getFilesDir(), ICON_STYLE_SIG_FILE);
    }

    private static String readSavedSignature(Context ctx) {
        File sigFile = signatureFile(ctx);
        if (!sigFile.isFile()) {
            return "";
        }
        try {
            return new String(Files.readAllBytes(sigFile.toPath()), StandardCharsets.UTF_8).trim();
        } catch (IOException ignored) {
            return "";
        }
    }

    private static void writeSavedSignature(Context ctx, String signature) {
        File sigFile = signatureFile(ctx);
        try {
            File parent = sigFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Files.write(sigFile.toPath(), signature.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    private static void invalidateLauncherIconDbIfStyleChanged(Context ctx) {
        if (ctx == null || !CACHE_CHECKED.compareAndSet(false, true)) {
            return;
        }
        try {
            String currentSig = computeSignature(ctx);
            String prevSig = readSavedSignature(ctx);
            lastAppliedSig = currentSig;
            if (currentSig.equals(prevSig)) {
                return;
            }
            Context deCtx = ctx.createDeviceProtectedStorageContext();
            boolean deleted = deCtx.deleteDatabase("app_icons.db");
            boolean deletedCe = ctx.deleteDatabase("app_icons.db");
            writeSavedSignature(ctx, currentSig);
            XposedBridge.log("NotificationGlass: GlobalIconStyle invalidated launcher app_icons.db ("
                    + prevSig + " -> " + currentSig + ", de=" + deleted + ", ce=" + deletedCe + ")");
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    static void ensureSystemUiObservers(Application app) {
        if (!OBSERVERS_REGISTERED.get()) {
            lastProcessCacheSig = computeSignature(app);
            registerProcessObservers(app, false);
        }
    }

    private static void registerProcessObservers(Application app, boolean isMainLauncher) {
        if (app == null || !OBSERVERS_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        Context appCtx = app.getApplicationContext();
        Context targetCtx = appCtx != null ? appCtx : app;
        ContentResolver resolver = targetCtx.getContentResolver();
        if (resolver == null) {
            return;
        }
        ContentObserver observer = new ContentObserver(MAIN_HANDLER) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                // Immediately flush in-process caches (ApplicationPackageManager.sIconCache,
                // OplusConvertIcon backdrop/mask, OplusThemeHelper) so non-desktop icons
                // (Recents, SystemUI, Settings, etc.) reflect the new style with zero lag.
                refreshProcessIconCaches(targetCtx, false);
                if (isMainLauncher) {
                    scheduleLiveRefresh(targetCtx);
                }
            }
        };
        observe(resolver, LockWallpaper.lockVariantSystemUri(), observer);
        observe(resolver, Settings.Global.getUriFor(LockWallpaper.MIRROR), observer);
        observe(resolver, Settings.Global.getUriFor(LockWallpaper.PORTRAIT_MIRROR), observer);
        observe(resolver, RenderOptions.uri(), observer);
        observe(resolver, ThemePreferences.lockFollowUri(), observer);
        observe(resolver, ThemePreferences.chibiWallpaperEnabledUri(), observer);
        observe(resolver, ThemePreferences.chibiWallpaperFollowUri(), observer);
        observe(resolver, ThemePreferences.iconStyleUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconRadiusUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconCropUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconScaleUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconRemoveBgUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconTintUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconGlossStrengthUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconGradientStrengthUri(), observer);
        observe(resolver, ThemePreferences.thirdPartyIconGradientHueUri(), observer);
        observe(resolver, ThemePreferences.iconRulesUri(), observer);
        observe(resolver, ThemePreferences.moduleUri(), observer);
        observe(resolver, ThemePreferences.scopesUri(), observer);
        observe(resolver, ThemePreferences.qsThemeUri(), observer);
        observe(resolver, MaterialParams.uri(), observer);
        observe(resolver, ThemePreferences.uxIconConfigUri(), observer);
        observe(resolver, ThemePreferences.iconPackNameUri(), observer);
        observe(resolver, ThemePreferences.themeUuidUri(), observer);
        observe(resolver, ThemePreferences.secureThemeUuidUri(), observer);
        observe(resolver, ThemePreferences.launcherThemeFlagUri(), observer);
        observe(resolver, ThemePreferences.uxIconConfigVersionUri(), observer);
        XposedBridge.log("NotificationGlass: GlobalIconStyle observers registered for "
                + targetCtx.getPackageName() + (isMainLauncher ? " (launcher)" : " (process)"));
    }

    static void refreshCurrentProcess(Context ctx) {
        if (ctx != null) {
            refreshProcessIconCaches(ctx, false);
        }
    }

    private static void refreshProcessIconCaches(Context ctx, boolean force) {
        IconPackDetector.invalidateCache();
        if (ctx == null) {
            return;
        }
        try {
            String nextSig = computeSignature(ctx);
            if (!force && nextSig.equals(lastProcessCacheSig)) {
                return;
            }
            String prevSig = lastProcessCacheSig;
            resetBaseBackdropState();
            lastConvertInitFingerprint = "";
            lastCachePackFingerprint = "";
            lastProcessCacheSig = nextSig;
            CACHE.evictAll();
            TRANSFORM_LOGS.set(0);
            BACKDROP_LOGS.set(0);
            ClassLoader cl = launcherClassLoader != null ? launcherClassLoader : ctx.getClassLoader();
            refreshOplusConvertIconCache(ctx, cl, nextSig);
            clearApplicationPackageManagerIconCache();
            resetOplusThemeHelper();
            clearCardServiceIconLoaderCaches(ctx, CARD_SERVICE_LOADERS);
            if (!LAUNCHER_PACKAGE.equals(hookedPackage)) {
                XposedBridge.log("NotificationGlass: GlobalIconStyle refreshed process caches for "
                        + hookedPackage + " (" + prevSig + " -> " + nextSig + ")");
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static void observe(ContentResolver resolver, Uri uri, ContentObserver observer) {
        if (uri == null) {
            return;
        }
        try {
            resolver.registerContentObserver(uri, false, observer);
        } catch (RuntimeException unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static void scheduleLiveRefresh(Context ctx) {
        long seq = REFRESH_SEQ.incrementAndGet();
        MAIN_HANDLER.postDelayed(() -> {
            if (seq == REFRESH_SEQ.get()) {
                applyLiveLauncherRefresh(ctx, seq);
            }
        }, LIVE_REFRESH_DEBOUNCE_MS);
    }

    private static void applyLiveLauncherRefresh(Context ctx, long seq) {
        IconPackDetector.invalidateCache();
        try {
            String nextSig = computeSignature(ctx);
            if (nextSig.equals(lastAppliedSig)) {
                return;
            }
            String prevSig = lastAppliedSig;
            resetBaseBackdropState();
            lastConvertInitFingerprint = "";
            lastCachePackFingerprint = "";
            lastAppliedSig = nextSig;
            lastProcessCacheSig = nextSig;
            CACHE.evictAll();
            TRANSFORM_LOGS.set(0);
            BACKDROP_LOGS.set(0);
            writeSavedSignature(ctx, nextSig);

            ClassLoader cl = launcherClassLoader != null ? launcherClassLoader : ctx.getClassLoader();
            refreshOplusConvertIconCache(ctx, cl, nextSig);
            clearApplicationPackageManagerIconCache();
            resetOplusThemeHelper();
            resetOplusUIEngineCache(cl);
            boolean reloaded = reloadLauncherAppState(cl);
            int immediateFolders = refreshLiveFolders(cl);
            int immediateWidgets = refreshCardServiceWidgets(ctx, cl);

            MAIN_HANDLER.postDelayed(() -> {
                if (seq == REFRESH_SEQ.get()) {
                    clearApplicationPackageManagerIconCache();
                    refreshLiveFolders(cl);
                    refreshCardServiceWidgets(ctx, cl);
                }
            }, 350L);
            MAIN_HANDLER.postDelayed(() -> {
                if (seq == REFRESH_SEQ.get()) {
                    refreshLiveFolders(cl);
                    refreshCardServiceWidgets(ctx, cl);
                }
            }, 900L);

            XposedBridge.log("NotificationGlass: GlobalIconStyle live-refreshed launcher ("
                    + prevSig + " -> " + nextSig + ", reloaded=" + reloaded
                    + ", folders=" + immediateFolders + ", widgetIcons=" + immediateWidgets + ")");
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    // Never null OplusConvertIcon.sMaskBitmap outside synchronized re-initialization:
    // convertIconBitmap() synchronizes on sCanvas and silently falls back to cutAndScaleBitmap()
    // (dropping new_iphone_style_bg.png completely) whenever sMaskBitmap == null!
    private static void refreshOplusConvertIconCache(Context ctx, ClassLoader cl, String nextSig) {
        try {
            Class<?> cls = Class.forName("com.oplus.theme.OplusConvertIcon", false, cl);
            Resources res = ctx != null ? ctx.getResources() : null;
            synchronized (cls) {
                Object canvasLock = getStaticField(cls, "sCanvas");
                if (canvasLock != null) {
                    synchronized (canvasLock) {
                        setStaticField(cls, "sIconBackground", null);
                        setStaticField(cls, "sIconForeground", null);
                        lastBackdropSig = "";
                    }
                } else {
                    setStaticField(cls, "sIconBackground", null);
                    setStaticField(cls, "sIconForeground", null);
                    lastBackdropSig = "";
                }
                setStaticField(cls, "sLastModified", -1L);
                setStaticField(cls, "sLastThemePrefix", null);
                if (res != null) {
                    int userId = getStaticIntField(cls, "mUserId", 0);
                    try {
                        Method initForUser = cls.getDeclaredMethod(
                                "initConvertIconForUser", Resources.class, int.class);
                        initForUser.setAccessible(true);
                        initForUser.invoke(null, res, userId);
                    } catch (Throwable initError) {
                        XposedBridge.log(initError);
                    }
                    preloadMaskBackdropLocked(cls, res, userId, nextSig);
                }
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static void clearApplicationPackageManagerIconCache() {
        try {
            Class<?> apmCls = Class.forName("android.app.ApplicationPackageManager");
            try {
                Method configChanged = apmCls.getDeclaredMethod("configurationChanged");
                configChanged.setAccessible(true);
                configChanged.invoke(null);
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Field syncField = apmCls.getDeclaredField("sSync");
                syncField.setAccessible(true);
                Object sync = syncField.get(null);
                Field iconCacheField = apmCls.getDeclaredField("sIconCache");
                iconCacheField.setAccessible(true);
                Object iconCache = iconCacheField.get(null);
                if (iconCache != null) {
                    Method clear = iconCache.getClass().getMethod("clear");
                    if (sync != null) {
                        synchronized (sync) {
                            clear.invoke(iconCache);
                        }
                    } else {
                        clear.invoke(iconCache);
                    }
                }
            } catch (ReflectiveOperationException ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    private static void resetOplusThemeHelper() {
        try {
            Class<?> helperCls = Class.forName("android.app.OplusThemeHelper");
            Method getInstance = helperCls.getDeclaredMethod("getInstance");
            getInstance.setAccessible(true);
            Object helper = getInstance.invoke(null);
            if (helper != null) {
                Field lastMod = findField(helperCls, "mLastModified");
                if (lastMod != null) {
                    lastMod.setLong(helper, -1L);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object getStaticField(Class<?> cls, String name) {
        try {
            Field field = cls.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static int getStaticIntField(Class<?> cls, String name, int fallback) {
        try {
            Field field = cls.getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(null);
        } catch (ReflectiveOperationException ignored) {
            return fallback;
        }
    }

    private static void setStaticField(Class<?> cls, String name, Object value) {
        try {
            Field field = cls.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, value);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static void resetOplusUIEngineCache(ClassLoader cl) {
        try {
            Class<?> uiEngineCls = Class.forName("com.android.launcher.theme.OplusUIEngine", false, cl);
            Method reset = uiEngineCls.getDeclaredMethod("resetAppsIconsCtrl");
            reset.setAccessible(true);
            reset.invoke(null);
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static boolean reloadLauncherAppState(ClassLoader cl) {
        try {
            Class<?> appStateCls = Class.forName("com.android.launcher3.LauncherAppState", false, cl);
            Method getInstanceNoCreate = appStateCls.getDeclaredMethod("getInstanceNoCreate");
            getInstanceNoCreate.setAccessible(true);
            Object appState = getInstanceNoCreate.invoke(null);
            if (appState == null) {
                return false;
            }
            try {
                Method reloadCompat = appStateCls.getDeclaredMethod("refreshAndReloadLauncherCompat", int.class);
                reloadCompat.setAccessible(true);
                Object result = reloadCompat.invoke(appState, 2);
                if (Boolean.TRUE.equals(result)) {
                    return true;
                }
            } catch (NoSuchMethodException ignored) {
            }
            Method forceClearAndReload = appStateCls.getDeclaredMethod("W", appStateCls);
            forceClearAndReload.setAccessible(true);
            forceClearAndReload.invoke(null, appState);
            return true;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        }
    }

    private static int refreshLiveFolders(ClassLoader cl) {
        int refreshed = 0;
        try {
            Class<?> launcherCls = Class.forName("com.android.launcher3.Launcher", false, cl);
            Field trackerField = launcherCls.getDeclaredField("ACTIVITY_TRACKER");
            trackerField.setAccessible(true);
            Object tracker = trackerField.get(null);
            if (tracker == null) {
                return 0;
            }
            Method getCreated = tracker.getClass().getDeclaredMethod("getCreatedActivity");
            getCreated.setAccessible(true);
            Object launcher = getCreated.invoke(tracker);
            if (launcher == null) {
                return 0;
            }
            Class<?> folderIconCls = Class.forName("com.android.launcher3.folder.FolderIcon", false, cl);
            Set<Object> folders = new LinkedHashSet<>();
            try {
                Method getHolder = launcherCls.getMethod("getFolderIconHolder");
                Object holder = getHolder.invoke(launcher);
                if (holder != null) {
                    Method getIcons = holder.getClass().getMethod("getFolderIcons");
                    if (getIcons.invoke(holder) instanceof Collection<?> items) {
                        for (Object item : items) {
                            if (folderIconCls.isInstance(item)) {
                                folders.add(item);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            collectViewsOfType(invokeView(launcher, launcherCls, "getWorkspace"), folderIconCls, folders);
            collectViewsOfType(invokeView(launcher, launcherCls, "getHotseat"), folderIconCls, folders);
            collectViewsOfType(invokeView(launcher, launcherCls, "getDragLayer"), folderIconCls, folders);

            Class<?> activityCtxCls = Class.forName("com.android.launcher3.views.ActivityContext", false, cl);
            Field mActivityField = findField(folderIconCls, "mActivity");
            Method getPreviewBg = findMethod(folderIconCls, "getPreviewBackground");
            Method initBgDrawable = null;
            Field mBgViewField = null;
            for (Object folderObj : folders) {
                try {
                    if (!(folderObj instanceof View folderView) || getPreviewBg == null) {
                        continue;
                    }
                    Object bg = getPreviewBg.invoke(folderObj);
                    if (bg == null) {
                        continue;
                    }
                    if (initBgDrawable == null) {
                        initBgDrawable = findMethod(bg.getClass(), "initBgDrawable",
                                Context.class, View.class, activityCtxCls);
                        mBgViewField = findField(bg.getClass(), "mBgView");
                    }
                    Object activityCtx = mActivityField != null ? mActivityField.get(folderObj) : null;
                    if (activityCtx == null && activityCtxCls.isInstance(launcher)) {
                        activityCtx = launcher;
                    }
                    if (initBgDrawable != null && activityCtx != null) {
                        initBgDrawable.invoke(bg, folderView.getContext(), folderView, activityCtx);
                        if (mBgViewField != null && mBgViewField.get(bg) instanceof View bgView) {
                            bgView.invalidate();
                        }
                        folderView.invalidate();
                        refreshed++;
                    }
                } catch (Throwable ignored) {
                }
            }
            invalidateView(invokeView(launcher, launcherCls, "getWorkspace"));
            invalidateView(invokeView(launcher, launcherCls, "getHotseat"));
            invalidateView(invokeView(launcher, launcherCls, "getDragLayer"));
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
        return refreshed;
    }

    private static void installCardServiceLoaderHook() {
        if (!CARD_LOADER_HOOKED.compareAndSet(false, true)) {
            return;
        }
        try {
            XposedBridge.hookAllConstructors(dalvik.system.BaseDexClassLoader.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof ClassLoader loader)) {
                        return;
                    }
                    String dexPath = param.args != null && param.args.length > 0 && param.args[0] instanceof String s
                            ? s : "";
                    if (dexPath.contains("CardService") || dexPath.contains("instant.card")
                            || loader.toString().contains("CardService")) {
                        CARD_SERVICE_LOADERS.add(loader);
                    }
                }
            });
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
    }

    private static int refreshCardServiceWidgets(Context ctx, ClassLoader launcherCl) {
        int refreshed = 0;
        Set<ClassLoader> discoveredLoaders = new LinkedHashSet<>();
        synchronized (CARD_SERVICE_LOADERS) {
            discoveredLoaders.addAll(CARD_SERVICE_LOADERS);
        }
        Set<ImageView> widgetIconViews = new LinkedHashSet<>();
        Set<View> widgetHosts = new LinkedHashSet<>();
        try {
            ClassLoader cl = launcherCl != null ? launcherCl : (ctx != null ? ctx.getClassLoader() : null);
            if (cl != null) {
                Class<?> launcherCls = Class.forName("com.android.launcher3.Launcher", false, cl);
                Field trackerField = launcherCls.getDeclaredField("ACTIVITY_TRACKER");
                trackerField.setAccessible(true);
                Object tracker = trackerField.get(null);
                if (tracker != null) {
                    Method getCreated = tracker.getClass().getDeclaredMethod("getCreatedActivity");
                    getCreated.setAccessible(true);
                    Object launcher = getCreated.invoke(tracker);
                    if (launcher != null) {
                        collectCardServiceIconViews(invokeView(launcher, launcherCls, "getWorkspace"),
                                cl, widgetIconViews, discoveredLoaders, widgetHosts);
                        collectCardServiceIconViews(invokeView(launcher, launcherCls, "getHotseat"),
                                cl, widgetIconViews, discoveredLoaders, widgetHosts);
                        collectCardServiceIconViews(invokeView(launcher, launcherCls, "getDragLayer"),
                                cl, widgetIconViews, discoveredLoaders, widgetHosts);
                    }
                }
            }
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
        for (ClassLoader loader : discoveredLoaders) {
            CARD_SERVICE_LOADERS.add(loader);
        }
        clearCardServiceIconLoaderCaches(ctx, discoveredLoaders);
        for (ImageView iconView : widgetIconViews) {
            if (reloadCardServiceIconView(iconView)) {
                refreshed++;
            }
        }
        for (View host : widgetHosts) {
            host.invalidate();
        }
        return refreshed;
    }

    private static void collectCardServiceIconViews(
            View root, ClassLoader launcherCl, Set<ImageView> outViews,
            Set<ClassLoader> outLoaders, Set<View> outHosts) {
        if (root == null) {
            return;
        }
        ClassLoader vcl = root.getClass().getClassLoader();
        boolean foreignLoader = vcl != null && vcl != launcherCl
                && vcl != View.class.getClassLoader()
                && vcl != GlobalIconStyle.class.getClassLoader();
        if (foreignLoader && isLikelyCardServiceClass(root.getClass())) {
            outLoaders.add(vcl);
        }
        if (root instanceof android.appwidget.AppWidgetHostView
                || root.getClass().getName().contains("CardDelegator")) {
            outHosts.add(root);
        }
        if (root instanceof ImageView iv && foreignLoader && hasAppIconUriField(iv)) {
            outViews.add(iv);
            outLoaders.add(vcl);
        }
        if (root instanceof ViewGroup group) {
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                collectCardServiceIconViews(group.getChildAt(i), launcherCl, outViews, outLoaders, outHosts);
            }
        }
    }

    private static boolean isLikelyCardServiceClass(Class<?> cls) {
        String name = cls.getName();
        return name.startsWith("a.a.a.v") || name.contains("instant.card") || name.contains("hapjs");
    }

    private static boolean hasAppIconUriField(ImageView view) {
        for (Class<?> cur = view.getClass(); cur != null && cur != ImageView.class && cur != Object.class;
                cur = cur.getSuperclass()) {
            for (Field f : cur.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == Uri.class) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(view);
                        if (val instanceof Uri uri && "appicon".equals(uri.getScheme())) {
                            return true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return false;
    }

    private static void clearCardServiceIconLoaderCaches(Context ctx, Collection<ClassLoader> loaders) {
        if (loaders == null || loaders.isEmpty()) {
            return;
        }
        android.content.res.Configuration cfg = ctx != null && ctx.getResources() != null
                ? ctx.getResources().getConfiguration() : null;
        Set<ClassLoader> snapshot;
        synchronized (CARD_SERVICE_LOADERS) {
            snapshot = new LinkedHashSet<>(loaders);
        }
        for (ClassLoader cardCl : snapshot) {
            if (cardCl == null) {
                continue;
            }
            try {
                Class<?> k3 = Class.forName("a.a.a.v110120.K3", false, cardCl);
                clearStaticMaps(k3);
                if (cfg != null) {
                    try {
                        Method reset = k3.getDeclaredMethod("a", android.content.res.Configuration.class, String.class);
                        reset.setAccessible(true);
                        reset.invoke(null, cfg, "NotificationGlass");
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            } catch (ClassNotFoundException ignored) {
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
        }
    }

    private static void clearStaticMaps(Class<?> cls) {
        for (Field f : cls.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                try {
                    f.setAccessible(true);
                    Object map = f.get(null);
                    if (map instanceof Map<?, ?> m) {
                        m.clear();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean reloadCardServiceIconView(ImageView view) {
        try {
            Class<?> cls = view.getClass();
            ClassLoader vcl = cls.getClassLoader();
            // Clear cached Callable load task (e.g. H3 b0) and mark image request dirty (boolean J).
            for (Class<?> cur = cls; cur != null && cur != ImageView.class && cur != Object.class;
                    cur = cur.getSuperclass()) {
                for (Field f : cur.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    Class<?> ft = f.getType();
                    if (Callable.class.isAssignableFrom(ft) && ft.getClassLoader() == vcl) {
                        try {
                            f.setAccessible(true);
                            f.set(view, null);
                        } catch (Throwable ignored) {
                        }
                    } else if (ft == boolean.class && "J".equals(f.getName())) {
                        try {
                            f.setAccessible(true);
                            f.setBoolean(view, true);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            Method reload = findMethod(cls, "t", String.class);
            if (reload != null) {
                reload.invoke(view, "NotificationGlass");
            }
            view.invalidate();
            return true;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        }
    }

    private static View invokeView(Object target, Class<?> cls, String methodName) {
        try {
            Method m = cls.getMethod(methodName);
            Object res = m.invoke(target);
            return res instanceof View v ? v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void invalidateView(View view) {
        if (view != null) {
            view.invalidate();
        }
    }

    private static void collectViewsOfType(View root, Class<?> targetCls, Set<Object> out) {
        if (root == null) {
            return;
        }
        if (targetCls.isInstance(root)) {
            out.add(root);
        }
        if (root instanceof ViewGroup group) {
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                collectViewsOfType(group.getChildAt(i), targetCls, out);
            }
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static void ensureBaseBackdropLoaded(IconPackPolicy.Profile profile) {
        if (profile == null || !profile.supportsZipStyle() || profile.backdropEntry.isEmpty()) {
            return;
        }
        String fp = profile.fingerprint;
        if (fp.equals(baseBackdropFingerprint) && (baseBackdropPixels != null || baseBackdropLoadAttempted)) {
            return;
        }
        synchronized (BASE_BACKDROP_LOCK) {
            if (!fp.equals(baseBackdropFingerprint)) {
                baseBackdropPixels = null;
                baseBackdropWidth = 0;
                baseBackdropHeight = 0;
                baseBackdropLoadAttempted = false;
                baseBackdropPlan = null;
                baseBackdropFingerprint = fp;
            } else if (baseBackdropPixels != null || baseBackdropLoadAttempted) {
                return;
            }
            File launcherThemeZip = new File("/data/theme/com.android.launcher");
            if (!launcherThemeZip.isFile() || !launcherThemeZip.canRead()) {
                baseBackdropLoadAttempted = true;
                return;
            }
            boolean prevInternal = beginInternalRead();
            try (ZipFile zf = new ZipFile(launcherThemeZip)) {
                ZipEntry entry = zf.getEntry(profile.backdropEntry);
                if (entry == null) {
                    entry = zf.getEntry("res/drawable-xxhdpi/new_iphone_style_bg.png");
                }
                if (entry == null) {
                    entry = zf.getEntry("res/drawable-xhdpi/new_iphone_style_bg.png");
                }
                if (entry == null) {
                    baseBackdropLoadAttempted = true;
                    return;
                }
                try (InputStream is = zf.getInputStream(entry)) {
                    Bitmap bmp = BitmapFactory.decodeStream(is);
                    if (bmp != null && bmp.getWidth() > 0 && bmp.getHeight() > 0) {
                        int w = bmp.getWidth();
                        int h = bmp.getHeight();
                        int[] px = new int[w * h];
                        bmp.getPixels(px, 0, w, 0, 0, w, h);
                        bmp.recycle();
                        baseBackdropPlan = null;
                        baseBackdropWidth = w;
                        baseBackdropHeight = h;
                        baseBackdropPixels = px;
                        baseBackdropLoadAttempted = true;
                    } else {
                        baseBackdropLoadAttempted = true;
                    }
                }
            } catch (Throwable ignored) {
                baseBackdropLoadAttempted = true;
            } finally {
                endInternalRead(prevInternal);
            }
        }
    }

    private static void ensureBaseBackdropLoaded() {
        ensureBaseBackdropLoaded(currentIconPackProfile(currentApplication()));
    }

    private static final class ZipStreamHook extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam param) {
            if (param.hasThrowable() || "io.github.themeenhancer".equals(hookedPackage) || Boolean.TRUE.equals(INTERNAL_READ.get())) {
                return;
            }
            if (!(param.thisObject instanceof ZipFile zipFile)
                    || !(param.args[0] instanceof ZipEntry entry)
                    || !(param.getResult() instanceof InputStream in)) {
                return;
            }
            String zipPath = zipFile.getName();
            if (zipPath == null || !zipPath.contains(THEME_DIR_PREFIX)) {
                return;
            }
            boolean isIconsZip = zipPath.endsWith("/icons");
            boolean isLauncherZip = zipPath.endsWith("/com.android.launcher");
            if (!isIconsZip && !isLauncherZip) {
                return;
            }
            String entryName = entry.getName();
            if (entryName == null || entryName.isEmpty()) {
                return;
            }
            String fileName = basename(entryName).toLowerCase(Locale.ROOT);
            if (!fileName.endsWith(".png") || fileName.endsWith(".9.png") || SKIP_NAMES.contains(fileName)) {
                return;
            }
            Context hookCtx = currentApplication();
            if (hookCtx == null || !ThemePreferences.isModuleEffective(hookCtx)) {
                return;
            }
            IconPackPolicy.Profile profile = currentIconPackProfile(hookCtx);
            if (!profile.supportsZipStyle()) {
                return;
            }
            String profileMaskFile = profile.maskFileName();
            if (isLauncherZip && ("new_iphone_style_mask.png".equals(fileName)
                    || (!profileMaskFile.isEmpty() && profileMaskFile.equals(fileName)))) {
                // Geometry is applied once to the fitted foreground, never to the native mask.
                return;
            }
            String profileBackdropFile = profile.backdropFileName();
            boolean isProfileBackdrop = !profileBackdropFile.isEmpty() && profileBackdropFile.equals(fileName);
            boolean isBackdrop = isProfileBackdrop || BACKDROP_NAMES.contains(fileName);
            boolean isFancyBg = isIconsZip && FANCY_BG_NAMES.contains(fileName);
            boolean isAppIcon = !isBackdrop && (isFancyBg
                    || (isIconsZip && entryName.startsWith("res/drawable")));
            if (!isBackdrop && !isAppIcon) {
                return;
            }
            Context ctx = hookCtx;
            int style = ThemePreferences.readIconStyle(ctx);
            boolean customOn = ThemePreferences.readThirdPartyIconRemoveBg(ctx);
            int globalTint = customOn ? ThemePreferences.readThirdPartyIconTint(ctx)
                    : ThemePreferences.THIRD_PARTY_ICON_TINT_OFF;
            boolean allowAdaptedGloss = style != ThemePreferences.ICON_STYLE_DEFAULT
                    || (globalTint & ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS) != 0;
            boolean allowAdaptedGrad = style != ThemePreferences.ICON_STYLE_DEFAULT
                    || (globalTint & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0;
            int glossStrength = (isAppIcon && allowAdaptedGloss)
                    ? ThemePreferences.readThirdPartyIconGlossStrength(ctx)
                    : 0;
            int gradientStrength = (isAppIcon && allowAdaptedGrad)
                    ? ThemePreferences.readThirdPartyIconGradientStrength(ctx)
                    : ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT;
            int gradientHue = (isAppIcon && allowAdaptedGrad)
                    ? ThemePreferences.readThirdPartyIconGradientHue(ctx)
                    : ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT;
            if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
                if (!isAppIcon || (glossStrength == 0 && gradientStrength == 100 && gradientHue == 0)) {
                    return;
                }
            }
            int accent = style == ThemePreferences.ICON_STYLE_DEFAULT ? -1 : resolveTileAccent(ctx);
            MaterialParams mp = style == ThemePreferences.ICON_STYLE_GRADIENT
                    ? MaterialParams.refresh(ctx)
                    : MaterialParams.STANDARD;
            int gOrnament = style == ThemePreferences.ICON_STYLE_GRADIENT
                    ? mp.gradientOrnament() : MaterialParams.DEFAULT_GRADIENT_ORNAMENT;
            int gContrast = style == ThemePreferences.ICON_STYLE_GRADIENT
                    ? mp.gradientContrast() : MaterialParams.DEFAULT_GRADIENT_CONTRAST;
            int gSaturation = style == ThemePreferences.ICON_STYLE_GRADIENT
                    ? mp.gradientSaturation() : MaterialParams.DEFAULT_GRADIENT_SATURATION;
            int ornament = style == ThemePreferences.ICON_STYLE_GRADIENT
                    ? LockWallpaper.resolveControlCenterOrnament(ctx)
                    : ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
            if (style == ThemePreferences.ICON_STYLE_GRADIENT && accent < 0
                    && ornament == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE
                    && gOrnament >= 100 && gContrast == 100 && gSaturation == 100
                    && (!isAppIcon || (glossStrength == 100 && gradientStrength == 100 && gradientHue == 0))) {
                return;
            }
            if (!profile.fingerprint.equals(lastCachePackFingerprint)) {
                CACHE.evictAll();
                lastCachePackFingerprint = profile.fingerprint;
            }
            String cacheKey = profile.signatureToken() + "|" + style + "|" + accent + "|" + ornament + "|" + gOrnament + "|" + gContrast
                    + "|" + gSaturation + "|" + glossStrength + "|" + gradientStrength + "|" + gradientHue
                    + "|" + (isLauncherZip ? "L:" : "I:") + fileName;
            byte[] cached = CACHE.get(cacheKey);
            if (cached != null) {
                closeQuietly(in);
                param.setResult(new ByteArrayInputStream(cached));
                return;
            }
            byte[] raw;
            try {
                raw = readAllBytes(in);
                closeQuietly(in);
            } catch (IOException | RuntimeException error) {
                XposedBridge.log(error);
                return;
            }
            if (raw.length == 0) {
                param.setResult(new ByteArrayInputStream(raw));
                return;
            }
            try {
                Bitmap decoded = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
                    param.setResult(new ByteArrayInputStream(raw));
                    return;
                }
                int w = decoded.getWidth();
                int h = decoded.getHeight();
                int[] pixels = new int[w * h];
                decoded.getPixels(pixels, 0, w, 0, 0, w, h);
                decoded.recycle();

                if (isProfileBackdrop && (baseBackdropPixels == null || !profile.fingerprint.equals(baseBackdropFingerprint))) {
                    synchronized (BASE_BACKDROP_LOCK) {
                        if (baseBackdropPixels == null || !profile.fingerprint.equals(baseBackdropFingerprint)) {
                            baseBackdropPlan = null;
                            baseBackdropFingerprint = profile.fingerprint;
                            baseBackdropWidth = w;
                            baseBackdropHeight = h;
                            baseBackdropPixels = pixels.clone();
                            baseBackdropLoadAttempted = true;
                        }
                    }
                } else if (isAppIcon || isBackdrop) {
                    ensureBaseBackdropLoaded(profile);
                }

                int[] original = isAppIcon && gradientHue % 360 != 0 && gradientStrength > 0 ? pixels.clone() : null;
                if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
                    if (isAppIcon && (gradientHue != 0 || gradientStrength != 100)) {
                        applyDefaultAdaptedIconColor(pixels, w, h, gradientStrength);
                    }
                } else if (style == ThemePreferences.ICON_STYLE_GRADIENT) {
                    if (profile.supportsCustomOrnaments() && (ornament != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE || gOrnament < 100)) {
                        if (isBackdrop || isFancyBg) {
                            ThemeGradientOrnaments.applyOrnamentStrengthOnPureSurface(
                                    pixels, w, h, ornament, gOrnament, "clock_day_bg.png".equals(fileName));
                        } else if (isAppIcon) {
                            ThemeGradientOrnaments.BaseBackdropPlan plan = ensureBaseBackdropPlan();
                            if (plan != null) {
                                ThemeGradientOrnaments.applyOrnamentStrengthOnAppIcon(
                                        pixels, w, h, plan, ornament, gOrnament);
                            }
                        }
                    }
                    if (accent >= 0 || gContrast != 100) {
                        int[] beforeTint = (isAppIcon && gradientStrength != 100) ? pixels.clone() : null;
                        applyTileTint(pixels, w, h, accent, isAppIcon, mp, profile.supportsCustomOrnaments());
                        if (beforeTint != null) {
                            blendStrengthPixels(beforeTint, pixels, gradientStrength);
                        }
                    }
                } else if (style == ThemePreferences.ICON_STYLE_GLASS) {
                    applyLiquidGlass(pixels, w, h, isAppIcon);
                    if (isAppIcon && accent >= 0 && profile.supportsCustomOrnaments()) {
                        int[] beforeTint = gradientStrength != 100 ? pixels.clone() : null;
                        applyIconInnerPinkGradientTint(pixels, w, h, accent);
                        if (beforeTint != null) {
                            blendStrengthPixels(beforeTint, pixels, gradientStrength);
                        }
                    }
                }
                if (original != null) shiftIconSubject(pixels, original, w, h, gradientHue);
                if (isAppIcon && glossStrength > 0) {
                    if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
                        applySubjectOnlyGloss(pixels, w, h, glossStrength);
                    } else {
                        IconMatte.applyGlossOverlay(pixels, w, h, glossStrength);
                    }
                }

                Bitmap outBmp = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
                ByteArrayOutputStream baos = new ByteArrayOutputStream(raw.length);
                boolean ok = outBmp.compress(Bitmap.CompressFormat.PNG, 100, baos);
                outBmp.recycle();
                byte[] encoded = ok ? baos.toByteArray() : raw;
                if (encoded.length == 0) {
                    encoded = raw;
                }
                if (encoded != raw) {
                    CACHE.put(cacheKey, encoded);
                }
                param.setResult(new ByteArrayInputStream(encoded));
                if (isBackdrop && BACKDROP_LOGS.incrementAndGet() <= 16) {
                    XposedBridge.log("NotificationGlass: GlobalIconStyle styled backdrop " + fileName
                            + " (style=" + style + ", " + w + "x" + h + ")");
                } else if (!isBackdrop && TRANSFORM_LOGS.incrementAndGet() <= 12) {
                    XposedBridge.log("NotificationGlass: GlobalIconStyle styled " + fileName
                            + " (style=" + style + ", appIcon=true, " + w + "x" + h + ")");
                }
            } catch (Throwable error) {
                // Never leave the already-closed/drained InputStream on param.result!
                param.setResult(new ByteArrayInputStream(raw));
                XposedBridge.log(error);
            }
        }
    }

    private static int sampleMaskOuterPixel(Bitmap mask, int w, int h) {
        if (mask == null || w <= 0 || h <= 0) {
            return 0;
        }
        int[] samples = {
                mask.getPixel(0, 0),
                mask.getPixel(w - 1, 0),
                mask.getPixel(0, h - 1),
                mask.getPixel(w - 1, h - 1)
        };
        int opaqueCount = 0;
        int chosen = 0;
        for (int p : samples) {
            if (Color.alpha(p) >= 128) {
                opaqueCount++;
                chosen = p;
            }
        }
        return opaqueCount >= 2 ? (chosen | 0xff000000) : 0;
    }

    private static boolean isCutoutMask(Bitmap mask) {
        if (mask == null || mask.isRecycled()) {
            return false;
        }
        int w = mask.getWidth();
        int h = mask.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        int outerA = Color.alpha(sampleMaskOuterPixel(mask, w, h));
        int centerA = Color.alpha(mask.getPixel(w / 2, h / 2));
        return outerA >= 128 && centerA < 128;
    }


    private static void closeQuietly(InputStream in) {
        if (in == null) {
            return;
        }
        try {
            in.close();
        } catch (IOException ignored) {
        }
    }

    private static int resolveTileAccent(Context ctx) {
        return LockWallpaper.resolveControlCenterAccent(ctx);
    }

    private static ThemeGradientOrnaments.BaseBackdropPlan ensureBaseBackdropPlan() {
        ThemeGradientOrnaments.BaseBackdropPlan plan = baseBackdropPlan;
        if (plan != null) {
            return plan;
        }
        int[] raw = baseBackdropPixels;
        int w = baseBackdropWidth;
        int h = baseBackdropHeight;
        if (raw == null || w <= 0 || h <= 0) {
            return null;
        }
        synchronized (BASE_BACKDROP_LOCK) {
            if (baseBackdropPlan == null && baseBackdropPixels != null) {
                baseBackdropPlan = ThemeGradientOrnaments.buildBaseBackdropPlan(
                        baseBackdropPixels, baseBackdropWidth, baseBackdropHeight);
            }
            return baseBackdropPlan;
        }
    }

    /**
     * Styles a blue-purple gradient theme lockscreen widget bitmap to follow Global Icon Style
     * (gradient synced with Control Center / lockscreen accent, or liquid glass) while preserving
     * gloss, white foreground text/icons, and (for composite sprites) mascots/glyphs, and swapping
     * corner snowflake ornaments according to the active theme variant.
     */
    static Bitmap styleLockWidgetBitmap(
            Bitmap src, int style, int accent, boolean compositeSprite, boolean hasNeutralRing) {
        return styleLockWidgetBitmap(src, style, accent, ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE,
                compositeSprite, hasNeutralRing);
    }

    static Bitmap styleLockWidgetBitmap(
            Bitmap src, int style, int accent, int ornament,
            boolean compositeSprite, boolean hasNeutralRing) {
        if (src == null || src.isRecycled() || src.getWidth() <= 0 || src.getHeight() <= 0) {
            return src;
        }
        if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
            return src;
        }
        if (style == ThemePreferences.ICON_STYLE_GRADIENT && accent < 0
                && ornament == ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
            return src;
        }
        Bitmap readable = src.getConfig() == Bitmap.Config.HARDWARE
                ? src.copy(Bitmap.Config.ARGB_8888, false)
                : src;
        if (readable == null) {
            return src;
        }
        int w = readable.getWidth();
        int h = readable.getHeight();
        int[] pixels = new int[w * h];
        try {
            readable.getPixels(pixels, 0, w, 0, 0, w, h);
        } finally {
            if (readable != src) {
                readable.recycle();
            }
        }
        if (style == ThemePreferences.ICON_STYLE_GRADIENT) {
            if (ornament != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE && compositeSprite) {
                ThemeGradientOrnaments.replaceOnCompositeLockWidget(pixels, w, h, ornament);
            }
            if (accent >= 0) {
                applyLockWidgetTileTint(pixels, w, h, accent, compositeSprite);
            }
        } else if (style == ThemePreferences.ICON_STYLE_GLASS) {
            applyLockWidgetLiquidGlass(pixels, w, h, compositeSprite, hasNeutralRing);
        } else {
            return src;
        }
        Bitmap out = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
        out.setDensity(src.getDensity());
        return out;
    }

    private static float bluePurpleHueWeight(float origH) {
        if (origH >= 175f && origH <= 285f) {
            return 1f;
        }
        if (origH >= 162f && origH < 175f) {
            return (origH - 162f) / 13f;
        }
        if (origH > 285f && origH <= 302f) {
            return (302f - origH) / 17f;
        }
        return 0f;
    }

    private static void applyLockWidgetTileTint(
            int[] pixels, int w, int h, int accent, boolean compositeSprite) {
        float[] accHsl = new float[3];
        rgbToHsl(Color.red(accent), Color.green(accent), Color.blue(accent), accHsl);
        boolean ultraPale = ThemeColors.isUltraPalePastel(accent);
        float accH = ThemeColors.resolveTileAccentHue(accHsl[0], ultraPale);
        float accS = ThemeColors.effectiveHslSaturation(accent, accHsl[1]);
        float baseSatScale = ThemeColors.computeTileBaseSatScale(accS, ultraPale);
        float[] hsl = new float[3];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            int a = (c >>> 24) & 0xff;
            if (a == 0) {
                continue;
            }
            int r = (c >>> 16) & 0xff;
            int g = (c >>> 8) & 0xff;
            int b = c & 0xff;
            rgbToHsl(r, g, b, hsl);
            float origH = hsl[0];
            float origS = hsl[1];
            float origL = hsl[2];
            if (origS < 0.06f) {
                continue;
            }
            float mask = compositeSprite ? bluePurpleHueWeight(origH) : 1f;
            if (mask <= 0.001f) {
                continue;
            }
            float highlightKeep = origL > 0.88f
                    ? Math.max(0f, Math.min(1f, (0.98f - origL) / 0.10f))
                    : 1f;
            float newH = ThemeColors.computeTileHue(accH, origH, ultraPale);
            float newS = Math.max(0f, Math.min(1f, origS * baseSatScale * highlightKeep));
            int recolored = hslToArgb(a, newH, newS, origL);
            float adjL = ThemeColors.computeTileLightness(r, g, b, recolored, origL, ultraPale);
            if (adjL != origL) {
                recolored = hslToArgb(a, newH, newS, adjL);
            }
            if (mask >= 0.999f) {
                pixels[i] = recolored;
            } else {
                int nr = (recolored >>> 16) & 0xff;
                int ng = (recolored >>> 8) & 0xff;
                int nb = recolored & 0xff;
                int fr = clampByte(Math.round(r + (nr - r) * mask));
                int fg = clampByte(Math.round(g + (ng - g) * mask));
                int fb = clampByte(Math.round(b + (nb - b) * mask));
                pixels[i] = (a << 24) | (fr << 16) | (fg << 8) | fb;
            }
        }
    }

    private static void applyLockWidgetLiquidGlass(
            int[] pixels, int w, int h, boolean compositeSprite, boolean hasNeutralRing) {
        int rimRadius = Math.max(2, Math.round(Math.min(w, h) * 0.026f));
        byte[] rimSolid = new byte[w * h];
        float[] bpMask = new float[w * h];
        float[] hsl = new float[3];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            int a = (c >>> 24) & 0xff;
            if (!hasNeutralRing && a > 170) {
                rimSolid[i] = 1;
            }
            if (a <= 12) {
                continue;
            }
            if (!compositeSprite && !hasNeutralRing) {
                bpMask[i] = 1f;
                continue;
            }
            int r = (c >>> 16) & 0xff;
            int g = (c >>> 8) & 0xff;
            int b = c & 0xff;
            rgbToHsl(r, g, b, hsl);
            if (hasNeutralRing) {
                // Inner conical gradient disk is colored (S >= 0.06); outer neutral grey ring has S ~ 0.
                float satW = clamp01((hsl[1] - 0.04f) / 0.08f);
                bpMask[i] = satW;
                if (a > 170 && satW > 0.35f) {
                    rimSolid[i] = 1;
                }
            } else {
                float hw = bluePurpleHueWeight(hsl[0]);
                if (hw > 0f && hsl[1] >= 0.06f) {
                    float satW = clamp01((hsl[1] - 0.05f) / 0.11f);
                    // Keep very dark eyes/glyph lines (L < 0.30) opaque on composite sprites.
                    float darkProtect = clamp01((hsl[2] - 0.28f) / 0.14f);
                    bpMask[i] = hw * satW * darkProtect;
                }
            }
        }
        float invW = w > 1 ? 1f / (w - 1) : 0f;
        float invH = h > 1 ? 1f / (h - 1) : 0f;
        float glassR = 236.0f;
        float glassG = 245.5f;
        float glassB = 255.0f;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float ny = y * invH * 2f - 1f;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                float shell = bpMask[idx];
                if (shell <= 0.001f) {
                    continue;
                }
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a == 0) {
                    continue;
                }
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;
                float nx = x * invW * 2f - 1f;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                float sat = mx > 0 ? (mx - mn) / (float) mx : 0f;
                float luma = 0.2126f * r + 0.7152f * g + 0.0722f * b;
                float spec = clamp01((luma - 202f) / 40f) * clamp01((0.26f - sat) / 0.16f);
                float sheen = clamp01(0.32f - 0.24f * (nx + ny));

                float rim = 0f;
                if (rimSolid[idx] == 1) {
                    boolean nearEdge = x < rimRadius || y < rimRadius || x >= w - rimRadius || y >= h - rimRadius
                            || rimSolid[idx - rimRadius] == 0 || rimSolid[idx + rimRadius] == 0
                            || rimSolid[idx - rimRadius * w] == 0 || rimSolid[idx + rimRadius * w] == 0;
                    if (nearEdge) {
                        rim = clamp01(0.68f - 0.36f * (nx + ny) + 0.26f * (nx * ny));
                        if (rim < 0.38f) {
                            rim = 0.38f;
                        }
                        rim *= clamp01((a - 140f) / 90f);
                    }
                }
                float targetA = Math.min(255f, a * clamp01(0.16f + 0.24f * sheen + 0.62f * spec) + 235f * rim);
                float wWhite = clamp01(spec * 0.85f + rim * 0.95f + sheen * 0.45f);
                float nr = glassR + (255f - glassR) * wWhite;
                float ng = glassG + (255f - glassG) * wWhite;
                float nb = glassB + (255f - glassB) * wWhite;

                int fr = clampByte(Math.round(r + (nr - r) * shell));
                int fg = clampByte(Math.round(g + (ng - g) * shell));
                int fb = clampByte(Math.round(b + (nb - b) * shell));
                int fa = clampByte(Math.round(a + (targetA - a) * shell));
                pixels[idx] = (fa << 24) | (fr << 16) | (fg << 8) | fb;
            }
        }
    }

    // Mirrors ThemeBackgrounds.tintNativeTile(): shifts only hue/saturation of the theme's
    // original two-tone blend to match Control Center tiles while preserving original gradient
    // direction, gloss, snowflakes, lightness, and alpha verbatim.
    private static void applyTileTint(int[] pixels, int w, int h, int accent, boolean isAppIcon) {
        applyTileTint(pixels, w, h, accent, isAppIcon, MaterialParams.current(), true);
    }

    private static void applyTileTint(
            int[] pixels, int w, int h, int accent, boolean isAppIcon, MaterialParams mp) {
        applyTileTint(pixels, w, h, accent, isAppIcon, mp, true);
    }

    private static void applyTileTint(
            int[] pixels, int w, int h, int accent, boolean isAppIcon, MaterialParams mp,
            boolean allowCustomInnerTint) {
        int[] base = (isAppIcon && baseBackdropPixels != null && baseBackdropWidth == w && baseBackdropHeight == h)
                ? baseBackdropPixels : null;
        boolean recolor = accent >= 0;
        boolean adjustContrast = mp != null && mp.hasGradientColorAdjust();
        boolean ultraPale = false;
        float accH = 0f;
        float baseSatScale = 1f;
        if (recolor) {
            float[] accHsl = new float[3];
            rgbToHsl(Color.red(accent), Color.green(accent), Color.blue(accent), accHsl);
            ultraPale = ThemeColors.isUltraPalePastel(accent);
            accH = ThemeColors.resolveTileAccentHue(accHsl[0], ultraPale);
            float accS = ThemeColors.effectiveHslSaturation(accent, accHsl[1]);
            baseSatScale = ThemeColors.computeTileBaseSatScale(accS, ultraPale);
        }

        float[] hsl = new float[3];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a == 0) {
                    continue;
                }
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;

                float mask = 1f;
                if (isAppIcon) {
                    float dx = (x - w * 0.5f) / (w * 0.5f);
                    float dy = (y - h * 0.5f) / (h * 0.5f);
                    float radial = (float) Math.sqrt(dx * dx + dy * dy);
                    float rimMask = clamp01((radial - 0.84f) / 0.10f);
                    if (base != null) {
                        int bc = base[idx];
                        int ba = (bc >>> 24) & 0xff;
                        if (ba < 16 && rimMask <= 0.001f) {
                            continue;
                        }
                        int diff = Math.max(Math.abs(r - ((bc >>> 16) & 0xff)),
                                Math.max(Math.abs(g - ((bc >>> 8) & 0xff)), Math.abs(b - (bc & 0xff))));
                        float bgMask = ba >= 16 ? clamp01((ADAPTED_BG_DIFF_HI - diff) / ADAPTED_BG_DIFF_SPAN) : 0f;
                        mask = Math.max(bgMask, rimMask);
                    } else {
                        mask = clamp01((radial - 0.48f) / 0.18f);
                    }
                    if (mask <= 0.001f) {
                        continue;
                    }
                }

                rgbToHsl(r, g, b, hsl);
                float origH = hsl[0];
                float origS = hsl[1];
                float origL = hsl[2];
                if (origS < 0.06f) {
                    continue;
                }
                float newH = origH;
                float newS = origS;
                float adjL = origL;
                if (recolor) {
                    float highlightKeep = origL > 0.88f
                            ? Math.max(0f, Math.min(1f, (0.98f - origL) / 0.10f))
                            : 1f;
                    newH = ThemeColors.computeTileHue(accH, origH, ultraPale);
                    newS = Math.max(0f, Math.min(1f, origS * baseSatScale * highlightKeep));
                    int tinted = hslToArgb(a, newH, newS, origL);
                    adjL = ThemeColors.computeTileLightness(r, g, b, tinted, origL, ultraPale);
                }
                if (adjustContrast) {
                    newS = mp.adjustGradientSaturation(newS);
                    adjL = mp.adjustGradientLightness(adjL);
                }
                int recolored = hslToArgb(a, newH, newS, adjL);
                if (mask >= 0.999f) {
                    pixels[idx] = recolored;
                } else {
                    int nr = (recolored >>> 16) & 0xff;
                    int ng = (recolored >>> 8) & 0xff;
                    int nb = recolored & 0xff;
                    int fr = clampByte(Math.round(r + (nr - r) * mask));
                    int fg = clampByte(Math.round(g + (ng - g) * mask));
                    int fb = clampByte(Math.round(b + (nb - b) * mask));
                    pixels[idx] = (a << 24) | (fr << 16) | (fg << 8) | fb;
                }
            }
        }
        if (isAppIcon && accent >= 0 && allowCustomInnerTint) {
            applyIconInnerPinkGradientTint(pixels, w, h, accent);
        }
    }

    /**
     * Recolors the custom icon pack's hardcoded pastel pink-white gradient inside app icons
     * (e.g. #FEE8FF / #FBE1FD / #F5E0FB mascot shading & accents) to follow the active
     * theme-color gradient while preserving pure whites, dark outlines/eyes, and brand logos.
     */
    private static void applyIconInnerPinkGradientTint(int[] pixels, int w, int h, int accent) {
        int[] base = (baseBackdropPixels != null && baseBackdropWidth == w && baseBackdropHeight == h)
                ? baseBackdropPixels : null;
        float[] accHsl = new float[3];
        rgbToHsl(Color.red(accent), Color.green(accent), Color.blue(accent), accHsl);
        boolean ultraPale = ThemeColors.isUltraPalePastel(accent);
        float accH = ThemeColors.resolveTileAccentHue(accHsl[0], ultraPale);
        float accS = ThemeColors.effectiveHslSaturation(accent, accHsl[1]);
        float satScale = accS < 0.08f ? (accS / 0.08f) * 0.15f
                : Math.min(1.05f, 0.35f + Math.min(1f, accS / 0.45f) * 0.65f);
        if (ultraPale) {
            satScale *= 0.90f;
        }

        float[] hsl = new float[3];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a < 16) {
                    continue;
                }
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;
                if (r <= g + 2 || b <= g) {
                    continue;
                }
                float bgKeep = 0f;
                if (base != null) {
                    int bc = base[idx];
                    int ba = (bc >>> 24) & 0xff;
                    if (ba >= 16) {
                        int diff = Math.max(Math.abs(r - ((bc >>> 16) & 0xff)),
                                Math.max(Math.abs(g - ((bc >>> 8) & 0xff)), Math.abs(b - (bc & 0xff))));
                        bgKeep = clamp01((ADAPTED_BG_DIFF_HI - diff) / ADAPTED_BG_DIFF_SPAN);
                    }
                }
                float innerWeight = 1f - bgKeep;
                if (innerWeight <= 0.01f) {
                    continue;
                }
                rgbToHsl(r, g, b, hsl);
                float origH = hsl[0];
                float origS = hsl[1];
                float origL = hsl[2];
                if (origS < 0.10f || origL < 0.68f) {
                    continue;
                }
                float hueW = pinkGradientHueWeight(origH, origL);
                if (hueW <= 0.001f) {
                    continue;
                }
                float lightW = clamp01((origL - 0.68f) / 0.12f);
                float satW = clamp01((origS - 0.10f) / 0.16f);
                float weight = innerWeight * hueW * lightW * satW;
                if (weight <= 0.005f) {
                    continue;
                }
                float delta = ultraPale
                        ? Math.max(-0.20f, Math.min(1f, (origH - 300f) / 36f))
                        : Math.max(-1f, Math.min(1f, (origH - 300f) / 36f));
                float newH = (accH + delta * (ultraPale ? 10f : 14f) + 360f) % 360f;
                float newS = Math.max(0f, Math.min(1f, origS * satScale));
                int recolored = hslToArgb(a, newH, newS, origL);
                float adjL = ThemeColors.computeTileLightness(r, g, b, recolored, origL, ultraPale);
                if (adjL != origL) {
                    recolored = hslToArgb(a, newH, newS, adjL);
                }
                int nr = (recolored >>> 16) & 0xff;
                int ng = (recolored >>> 8) & 0xff;
                int nb = recolored & 0xff;
                int fr = clampByte(Math.round(r + (nr - r) * weight));
                int fg = clampByte(Math.round(g + (ng - g) * weight));
                int fb = clampByte(Math.round(b + (nb - b) * weight));
                pixels[idx] = (a << 24) | (fr << 16) | (fg << 8) | fb;
            }
        }
    }

    private static float pinkGradientHueWeight(float h, float l) {
        if (h >= 274f && h <= 346f) {
            return 1f;
        }
        if (h >= 260f && h < 274f) {
            return (h - 260f) / 14f;
        }
        if (h > 346f && h <= 360f) {
            return (360f - h) / 14f;
        }
        if (h >= 0f && h <= 10f && l >= 0.84f) {
            return (10f - h) / 10f * clamp01((l - 0.84f) / 0.06f);
        }
        return 0f;
    }

    private static void rgbToHsl(int rInt, int gInt, int bInt, float[] out) {
        float r = rInt / 255f;
        float g = gInt / 255f;
        float b = bInt / 255f;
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

    private static int hslToArgb(int alpha, float h, float s, float l) {
        if (s < 1e-5f) {
            int v = clampByte(Math.round(l * 255f));
            return (alpha << 24) | (v << 16) | (v << 8) | v;
        }
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float hPrime = (h % 360f) / 60f;
        float x = c * (1f - Math.abs(hPrime % 2f - 1f));
        float m = l - c * 0.5f;
        float r1, g1, b1;
        if (hPrime < 1f) {
            r1 = c; g1 = x; b1 = 0f;
        } else if (hPrime < 2f) {
            r1 = x; g1 = c; b1 = 0f;
        } else if (hPrime < 3f) {
            r1 = 0f; g1 = c; b1 = x;
        } else if (hPrime < 4f) {
            r1 = 0f; g1 = x; b1 = c;
        } else if (hPrime < 5f) {
            r1 = x; g1 = 0f; b1 = c;
        } else {
            r1 = c; g1 = 0f; b1 = x;
        }
        int r = clampByte(Math.round((r1 + m) * 255f));
        int g = clampByte(Math.round((g1 + m) * 255f));
        int b = clampByte(Math.round((b1 + m) * 255f));
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    private static void applyLiquidGlass(int[] pixels, int w, int h, boolean isAppIcon) {
        int[] base = (isAppIcon && baseBackdropPixels != null && baseBackdropWidth == w && baseBackdropHeight == h)
                ? baseBackdropPixels : null;
        int refDim = (baseBackdropWidth > 0 && baseBackdropHeight > 0)
                ? Math.min(baseBackdropWidth, baseBackdropHeight)
                : 240;
        int rimRadius = Math.max(3, Math.round(Math.min(Math.min(w, h), refDim) * 0.026f));
        byte[] solid = new byte[w * h];
        for (int i = 0; i < pixels.length; i++) {
            solid[i] = ((pixels[i] >>> 24) & 0xff) > 24 ? (byte) 1 : (byte) 0;
        }
        float invW = w > 1 ? 1f / (w - 1) : 0f;
        float invH = h > 1 ? 1f / (h - 1) : 0f;
        float glassR = 236.0f;
        float glassG = 245.5f;
        float glassB = 255.0f;

        for (int y = 0; y < h; y++) {
            int row = y * w;
            float ny = y * invH * 2f - 1f;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a == 0) {
                    continue;
                }
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;

                float shell = 1f;
                if (isAppIcon) {
                    float dx = (x - w * 0.5f) / (w * 0.5f);
                    float dy = (y - h * 0.5f) / (h * 0.5f);
                    float radial = (float) Math.sqrt(dx * dx + dy * dy);
                    float rimMask = clamp01((radial - 0.84f) / 0.10f);
                    if (base != null) {
                        int bc = base[idx];
                        int ba = (bc >>> 24) & 0xff;
                        if (ba < 16 && rimMask <= 0.001f) {
                            continue;
                        }
                        int diff = Math.max(Math.abs(r - ((bc >>> 16) & 0xff)),
                                Math.max(Math.abs(g - ((bc >>> 8) & 0xff)), Math.abs(b - (bc & 0xff))));
                        float bgMask = ba >= 16 ? clamp01((ADAPTED_BG_DIFF_HI - diff) / ADAPTED_BG_DIFF_SPAN) : 0f;
                        shell = Math.max(bgMask, rimMask);
                    } else {
                        shell = clamp01((radial - 0.48f) / 0.18f);
                    }
                    if (shell <= 0.001f) {
                        continue;
                    }
                }

                float nx = x * invW * 2f - 1f;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                float sat = mx > 0 ? (mx - mn) / (float) mx : 0f;
                float luma = 0.2126f * r + 0.7152f * g + 0.0722f * b;
                float spec = clamp01((luma - 202f) / 40f) * clamp01((0.26f - sat) / 0.16f);
                float sheen = clamp01(0.32f - 0.24f * (nx + ny));

                float rim = 0f;
                if (solid[idx] == 1) {
                    boolean nearEdge = x < rimRadius || y < rimRadius || x >= w - rimRadius || y >= h - rimRadius
                            || solid[idx - rimRadius] == 0 || solid[idx + rimRadius] == 0
                            || solid[idx - rimRadius * w] == 0 || solid[idx + rimRadius * w] == 0;
                    if (nearEdge) {
                        rim = clamp01(0.68f - 0.36f * (nx + ny) + 0.26f * (nx * ny));
                        if (rim < 0.38f) {
                            rim = 0.38f;
                        }
                    }
                }

                float targetA = Math.min(255f, a * clamp01(0.16f + 0.24f * sheen + 0.62f * spec) + 235f * rim);
                float wWhite = clamp01(spec * 0.85f + rim * 0.95f + sheen * 0.45f);
                float nr = glassR + (255f - glassR) * wWhite;
                float ng = glassG + (255f - glassG) * wWhite;
                float nb = glassB + (255f - glassB) * wWhite;

                int fr = clampByte(Math.round(r + (nr - r) * shell));
                int fg = clampByte(Math.round(g + (ng - g) * shell));
                int fb = clampByte(Math.round(b + (nb - b) * shell));
                int fa = clampByte(Math.round(a + (targetA - a) * shell));
                pixels[idx] = (fa << 24) | (fr << 16) | (fg << 8) | fb;
            }
        }
    }

    private static byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static Context currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getDeclaredMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Context c) {
                return c;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return null;
    }

    private static String basename(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static int clampByte(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    static final class PreviewAssets {
        final Bitmap rawBackdrop;
        final Bitmap rawMask;
        final Bitmap rawSystemIcon;
        final String systemIconLabel;
        final long stamp;
        final String packFingerprint;
        final IconPackPolicy.Profile profile;

        PreviewAssets(Bitmap rawBackdrop, Bitmap rawMask, Bitmap rawSystemIcon,
                String systemIconLabel, long stamp, String packFingerprint, IconPackPolicy.Profile profile) {
            this.packFingerprint = packFingerprint != null ? packFingerprint : "";
            this.profile = profile;
            this.rawBackdrop = rawBackdrop;
            this.rawMask = rawMask;
            this.rawSystemIcon = rawSystemIcon;
            this.systemIconLabel = systemIconLabel;
            this.stamp = stamp;
        }
    }




    static long themeArchiveStamp() {
        File launcherZip = new File("/data/theme/com.android.launcher");
        File iconsZip = new File("/data/theme/icons");
        return (launcherZip.lastModified() * 31L) ^ iconsZip.lastModified()
                ^ (launcherZip.length() * 17L) ^ iconsZip.length();
    }

    static IconPackPolicy.Profile currentIconPackProfile(Context ctx) {
        return IconPackDetector.detect(ctx != null ? ctx : currentApplication());
    }

    static boolean hasThirdPartyMaskAsset(Context ctx) {
        return currentIconPackProfile(ctx).supportsThirdPartyMatte();
    }

    static boolean hasThirdPartyMaskAsset() {
        return hasThirdPartyMaskAsset(currentApplication());
    }

    static PreviewAssets loadPreviewAssets() {
        return loadPreviewAssets(currentApplication());
    }

    static PreviewAssets loadPreviewAssets(Context ctx) {
        IconPackPolicy.Profile profile = currentIconPackProfile(ctx);
        long stamp = themeArchiveStamp();
        if (!profile.supportsZipStyle()) {
            return new PreviewAssets(null, null, null, null, stamp, profile.fingerprint, profile);
        }
        Bitmap rawBackdrop = null;
        Bitmap rawMask = null;
        Bitmap rawSystemIcon = null;
        String systemLabel = null;
        boolean prevInternal = beginInternalRead();
        try {
            File launcherZip = new File("/data/theme/com.android.launcher");
            if (launcherZip.isFile() && launcherZip.canRead()) {
                try (ZipFile zf = new ZipFile(launcherZip)) {
                    rawBackdrop = !profile.backdropEntry.isEmpty()
                            ? decodeZipPng(zf, profile.backdropEntry)
                            : decodeZipPng(zf,
                            "res/drawable-xxhdpi/new_iphone_style_bg.png",
                            "res/drawable-xhdpi/new_iphone_style_bg.png",
                            "res/drawable-xxxhdpi/new_iphone_style_bg.png");
                    rawMask = !profile.maskEntry.isEmpty()
                            ? decodeZipPng(zf, profile.maskEntry)
                            : decodeZipPng(zf,
                            "res/drawable-xxhdpi/new_iphone_style_mask.png",
                            "res/drawable-xhdpi/new_iphone_style_mask.png",
                            "res/drawable-xxxhdpi/new_iphone_style_mask.png");
                } catch (Throwable ignored) {
                }
            }
            File iconsZip = new File("/data/theme/icons");
            if (iconsZip.isFile() && iconsZip.canRead()) {
                String[][] candidates = {
                        {"ic_launcher_weather.png", "天气"},
                        {"com.coloros.weather2.png", "天气"},
                        {"com.heytap.weather.png", "天气"},
                        {"ic_launcher_settings.png", "设置"},
                        {"com.android.settings.png", "设置"},
                        {"ic_launcher_gallery3d.png", "相册"},
                        {"com.coloros.gallery3d.png", "相册"},
                        {"ic_launcher_clock.png", "时钟"},
                        {"com.coloros.alarmclock.png", "时钟"},
                        {"ic_launcher_smsmms.png", "信息"},
                        {"com.android.mms.png", "信息"},
                        {"ic_launcher_contacts.png", "联系人"},
                        {"com.android.contacts.png", "联系人"}
                };
                String[] dirs = {"res/drawable-xxhdpi/", "res/drawable-xhdpi/", "res/drawable-xxxhdpi/"};
                try (ZipFile zf = new ZipFile(iconsZip)) {
                    outer:
                    for (String[] pair : candidates) {
                        for (String dir : dirs) {
                            Bitmap decoded = decodeZipPng(zf, dir + pair[0]);
                            if (decoded != null) {
                                rawSystemIcon = decoded;
                                systemLabel = pair[1];
                                break outer;
                            }
                        }
                    }
                    if (rawSystemIcon == null) {
                        Enumeration<? extends ZipEntry> entries = zf.entries();
                        String fallbackEntry = null;
                        while (entries.hasMoreElements()) {
                            ZipEntry e = entries.nextElement();
                            String ename = e.getName();
                            if (ename == null || !ename.startsWith("res/drawable")) {
                                continue;
                            }
                            String base = basename(ename).toLowerCase(Locale.ROOT);
                            if (!base.endsWith(".png") || base.endsWith(".9.png")
                                    || SKIP_NAMES.contains(base) || BACKDROP_NAMES.contains(base) || base.equals(profile.backdropFileName())) {
                                continue;
                            }
                            if (fallbackEntry == null) {
                                fallbackEntry = ename;
                            }
                            for (String[] pair : candidates) {
                                if (base.equals(pair[0])) {
                                    Bitmap decoded = decodeZipPng(zf, ename);
                                    if (decoded != null) {
                                        rawSystemIcon = decoded;
                                        systemLabel = pair[1];
                                        break;
                                    }
                                }
                            }
                            if (rawSystemIcon != null) {
                                break;
                            }
                        }
                        if (rawSystemIcon == null && fallbackEntry != null) {
                            rawSystemIcon = decodeZipPng(zf, fallbackEntry);
                            systemLabel = "系统应用";
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        } finally {
            endInternalRead(prevInternal);
        }
        return new PreviewAssets(rawBackdrop, rawMask, rawSystemIcon, systemLabel, stamp, profile.fingerprint, profile);
    }

    private static Bitmap decodeZipPng(ZipFile zf, String... entryNames) {
        for (String name : entryNames) {
            ZipEntry entry = zf.getEntry(name);
            if (entry == null) {
                continue;
            }
            try (InputStream is = zf.getInputStream(entry)) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null && bmp.getWidth() > 0 && bmp.getHeight() > 0) {
                    return bmp;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static volatile long previewBackdropStamp = -1L;

    private static void syncPreviewBaseBackdrop(PreviewAssets assets) {
        if (assets == null || (assets.profile != null && !assets.profile.supportsZipStyle())
                || assets.rawBackdrop == null || assets.rawBackdrop.isRecycled()) {
            return;
        }
        int bw = assets.rawBackdrop.getWidth();
        int bh = assets.rawBackdrop.getHeight();
        if (bw <= 0 || bh <= 0) {
            return;
        }
        if (baseBackdropPixels != null && baseBackdropWidth == bw && baseBackdropHeight == bh
                && previewBackdropStamp == assets.stamp
                && assets.packFingerprint.equals(baseBackdropFingerprint)) {
            return;
        }
        synchronized (BASE_BACKDROP_LOCK) {
            if (baseBackdropPixels != null && baseBackdropWidth == bw && baseBackdropHeight == bh
                    && previewBackdropStamp == assets.stamp
                    && assets.packFingerprint.equals(baseBackdropFingerprint)) {
                return;
            }
            int[] px = new int[bw * bh];
            assets.rawBackdrop.getPixels(px, 0, bw, 0, 0, bw, bh);
            baseBackdropPlan = null;
            baseBackdropFingerprint = assets.packFingerprint;
            baseBackdropWidth = bw;
            baseBackdropHeight = bh;
            baseBackdropPixels = px;
            baseBackdropLoadAttempted = true;
            previewBackdropStamp = assets.stamp;
        }
    }

    static Bitmap renderPreviewSystemIcon(Context ctx, PreviewAssets assets, int style) {
        return renderPreviewSystemIcon(ctx, assets, null, style,
                ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT);
    }

    static Bitmap renderPreviewSystemIcon(Context ctx, PreviewAssets assets, int style,
            int glossStrength, int gradientStrength, int gradientHue) {
        return renderPreviewSystemIcon(ctx, assets, null, style,
                glossStrength, gradientStrength, gradientHue);
    }

    static Bitmap renderPreviewSystemIcon(Context ctx, PreviewAssets assets, Bitmap fallbackIcon, int style,
            int glossStrength, int gradientStrength, int gradientHue) {
        int defaultTint = ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS
                | ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT;
        return renderPreviewSystemIcon(ctx, assets, fallbackIcon, style, defaultTint,
                glossStrength, gradientStrength, gradientHue);
    }

    static Bitmap renderPreviewSystemIcon(Context ctx, PreviewAssets assets, Bitmap fallbackIcon, int style,
            int adaptedTintMask, int glossStrength, int gradientStrength, int gradientHue) {
        Bitmap src = (assets != null && assets.rawSystemIcon != null && !assets.rawSystemIcon.isRecycled())
                ? assets.rawSystemIcon
                : fallbackIcon;
        if (src == null || src.isRecycled()) {
            return null;
        }
        IconPackPolicy.Profile profile = (assets != null && assets.profile != null)
                ? assets.profile : currentIconPackProfile(ctx);
        if (!profile.supportsZipStyle()) {
            return null;
        }
        boolean allowGloss = style != ThemePreferences.ICON_STYLE_DEFAULT
                || (adaptedTintMask & ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS) != 0;
        boolean allowGrad = style != ThemePreferences.ICON_STYLE_DEFAULT
                || (adaptedTintMask & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0;
        int effGloss = allowGloss ? glossStrength : 0;
        int effGradStrength = allowGrad ? gradientStrength : ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT;
        int effGradHue = allowGrad ? gradientHue : ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT;
        syncPreviewBaseBackdrop(assets);
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);
        int accent = ctx != null ? resolveTileAccent(ctx) : -1;
        int[] original = effGradHue % 360 != 0 && effGradStrength > 0 ? pixels.clone() : null;
        int ornament = (style == ThemePreferences.ICON_STYLE_GRADIENT && ctx != null)
                ? LockWallpaper.resolveControlCenterOrnament(ctx)
                : ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
            if (effGradHue != 0 || effGradStrength != 100) {
                applyDefaultAdaptedIconColor(pixels, w, h, effGradStrength);
            }
        } else if (style == ThemePreferences.ICON_STYLE_GRADIENT && accent >= 0) {
            if (profile.supportsCustomOrnaments() && ornament != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE && assets != null && assets.rawBackdrop != null
                    && !assets.rawBackdrop.isRecycled()) {
                int bw = assets.rawBackdrop.getWidth();
                int bh = assets.rawBackdrop.getHeight();
                int[] bgPx = new int[bw * bh];
                assets.rawBackdrop.getPixels(bgPx, 0, bw, 0, 0, bw, bh);
                ThemeGradientOrnaments.BaseBackdropPlan plan =
                        ThemeGradientOrnaments.buildBaseBackdropPlan(bgPx, bw, bh);
                if (plan != null) {
                    ThemeGradientOrnaments.replaceOnAppIcon(pixels, w, h, plan, ornament);
                }
            }
            int[] beforeTint = effGradStrength != 100 ? pixels.clone() : null;
            applyTileTint(pixels, w, h, accent, true, MaterialParams.current(), profile.supportsCustomOrnaments());
            if (beforeTint != null) {
                blendStrengthPixels(beforeTint, pixels, effGradStrength);
            }
        } else if (style == ThemePreferences.ICON_STYLE_GRADIENT) {
            if (effGradHue != 0 || effGradStrength != 100) {
                applyDefaultAdaptedIconColor(pixels, w, h, effGradStrength);
            }
        } else if (style == ThemePreferences.ICON_STYLE_GLASS) {
            applyLiquidGlass(pixels, w, h, true);
            if (accent >= 0 && profile.supportsCustomOrnaments()) {
                int[] beforeTint = effGradStrength != 100 ? pixels.clone() : null;
                applyIconInnerPinkGradientTint(pixels, w, h, accent);
                if (beforeTint != null) {
                    blendStrengthPixels(beforeTint, pixels, effGradStrength);
                }
            }
        }
        if (original != null) shiftIconSubject(pixels, original, w, h, effGradHue);
        if (effGloss > 0) {
            if (style == ThemePreferences.ICON_STYLE_DEFAULT) {
                applySubjectOnlyGloss(pixels, w, h, effGloss);
            } else {
                IconMatte.applyGlossOverlay(pixels, w, h, effGloss);
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }

    private static float computeAdaptedInnerWeight(
            int x, int y, int w, int h, int r, int g, int b, int[] base, int bw, int bh) {
        float dx = (x - w * 0.5f) / (w * 0.5f);
        float dy = (y - h * 0.5f) / (h * 0.5f);
        float radial = (float) Math.sqrt(dx * dx + dy * dy);
        float rimProtect = clamp01((radial - 0.80f) / 0.12f);
        if (rimProtect >= 0.999f) {
            return 0f;
        }
        float bgKeep = 0f;
        if (base != null && bw > 0 && bh > 0) {
            int bx = (bw == w) ? x : Math.min(bw - 1, x * bw / w);
            int by = (bh == h) ? y : Math.min(bh - 1, y * bh / h);
            int bc = base[by * bw + bx];
            int ba = (bc >>> 24) & 0xff;
            if (ba >= 16) {
                int diff = Math.max(Math.abs(r - ((bc >>> 16) & 0xff)),
                        Math.max(Math.abs(g - ((bc >>> 8) & 0xff)), Math.abs(b - (bc & 0xff))));
                bgKeep = clamp01((ADAPTED_BG_DIFF_HI - diff) / ADAPTED_BG_DIFF_SPAN);
            }
        } else {
            bgKeep = clamp01((radial - 0.56f) / 0.18f);
        }
        return (1f - bgKeep) * (1f - rimProtect);
    }

    private static void applySubjectOnlyGloss(int[] pixels, int w, int h, int glossStrength) {
        if (glossStrength <= 0 || pixels == null || w <= 0 || h <= 0) {
            return;
        }
        int[] base = baseBackdropPixels;
        int bw = baseBackdropWidth;
        int bh = baseBackdropHeight;
        int[] before = pixels.clone();
        IconMatte.applyGlossOverlay(pixels, w, h, glossStrength);
        int len = Math.min(pixels.length, w * h);
        for (int i = 0; i < len; i++) {
            int o = before[i];
            int a = (o >>> 24) & 0xff;
            if (a < 16) {
                continue;
            }
            int x = i % w;
            int y = i / w;
            int or = (o >>> 16) & 0xff, og = (o >>> 8) & 0xff, ob = o & 0xff;
            float iw = computeAdaptedInnerWeight(x, y, w, h, or, og, ob, base, bw, bh);
            if (iw <= 0.005f) {
                pixels[i] = o;
            } else if (iw < 0.995f) {
                int n = pixels[i];
                int nr = (n >>> 16) & 0xff, ng = (n >>> 8) & 0xff, nb = n & 0xff;
                int fr = clampByte(Math.round(or + (nr - or) * iw));
                int fg = clampByte(Math.round(og + (ng - og) * iw));
                int fb = clampByte(Math.round(ob + (nb - ob) * iw));
                pixels[i] = (a << 24) | (fr << 16) | (fg << 8) | fb;
            }
        }
    }

    private static void applyDefaultAdaptedIconColor(
            int[] pixels, int w, int h, int gradientStrength) {
        if (gradientStrength == 100) {
            return;
        }
        int[] base = baseBackdropPixels;
        int bw = baseBackdropWidth;
        int bh = baseBackdropHeight;
        float k = Math.max(0f, Math.min(1.5f, gradientStrength / 100f));
        float[] hsl = new float[3];
        int len = Math.min(pixels.length, w * h);
        for (int i = 0; i < len; i++) {
            int c = pixels[i];
            int a = (c >>> 24) & 0xff;
            if (a < 16) {
                continue;
            }
            int r = (c >>> 16) & 0xff;
            int g = (c >>> 8) & 0xff;
            int b = c & 0xff;
            int x = i % w;
            int y = i / w;
            float iw = computeAdaptedInnerWeight(x, y, w, h, r, g, b, base, bw, bh);
            if (iw <= 0.01f) {
                continue;
            }
            rgbToHsl(r, g, b, hsl);
            float origS = hsl[1];
            float origL = hsl[2];
            if (origS < 0.04f) {
                continue;
            }
            float effectiveK = (k > 1f && origL > 0.88f)
                    ? 1f + (k - 1f) * clamp01((0.98f - origL) / 0.10f)
                    : k;
            float newH = hsl[0];
            float newS = Math.max(0f, Math.min(1f, origS * effectiveK));
            int recolored = hslToArgb(a, newH, newS, origL);
            if (iw >= 0.995f) {
                pixels[i] = recolored;
            } else {
                int nr = (recolored >>> 16) & 0xff;
                int ng = (recolored >>> 8) & 0xff;
                int nb = recolored & 0xff;
                int fr = clampByte(Math.round(r + (nr - r) * iw));
                int fg = clampByte(Math.round(g + (ng - g) * iw));
                int fb = clampByte(Math.round(b + (nb - b) * iw));
                pixels[i] = (a << 24) | (fr << 16) | (fg << 8) | fb;
            }
        }
    }

    private static void shiftIconSubject(int[] pixels, int[] original, int w, int h, int hue) {
        int[] base = baseBackdropPixels;
        int bw = baseBackdropWidth, bh = baseBackdropHeight;
        if (base == null || bw <= 0 || bh <= 0 || base.length != bw * bh) return;
        for (int i = 0; i < pixels.length; i++) {
            int source = original[i];
            if ((source >>> 24) < 16) continue;
            int r = source >> 16 & 255, g = source >> 8 & 255, b = source & 255;
            float weight = computeAdaptedInnerWeight(i % w, i / w, w, h, r, g, b, base, bw, bh);
            if (weight > 0f) pixels[i] = IconMatte.shiftSubjectHue(pixels[i], hue, weight);
        }
    }

    private static void blendStrengthPixels(int[] basePx, int[] tintedPx, int strengthPct) {
        float k = Math.max(0f, Math.min(1.5f, strengthPct / 100f));
        for (int i = 0; i < tintedPx.length; i++) {
            int b = basePx[i];
            int t = tintedPx[i];
            int a = (t >>> 24) & 0xff;
            if (a == 0) {
                continue;
            }
            int br = (b >>> 16) & 0xff, bg = (b >>> 8) & 0xff, bb = b & 0xff;
            int tr = (t >>> 16) & 0xff, tg = (t >>> 8) & 0xff, tb = t & 0xff;
            int r = Math.max(0, Math.min(255, Math.round(br + (tr - br) * k)));
            int g = Math.max(0, Math.min(255, Math.round(bg + (tg - bg) * k)));
            int bl = Math.max(0, Math.min(255, Math.round(bb + (tb - bb) * k)));
            tintedPx[i] = (a << 24) | (r << 16) | (g << 8) | bl;
        }
    }

    private static final Pattern ALL_APPS_ICON_TAG = Pattern.compile("<icon\\b([^>]*)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALL_APPS_ATTR = Pattern.compile(
            "\\b(name|package)\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    static Set<String> loadAdaptedThemeIconNames() {
        return loadAdaptedThemeIconNames(currentApplication());
    }

    static Set<String> loadAdaptedThemeIconNames(Context ctx) {
        if (!currentIconPackProfile(ctx).supportsZipStyle()) {
            return new HashSet<>();
        }
        Set<String> names = new HashSet<>();
        File iconsZip = new File("/data/theme/icons");
        if (!iconsZip.isFile() || !iconsZip.canRead()) {
            return names;
        }
        boolean prevInternal = beginInternalRead();
        try (ZipFile zf = new ZipFile(iconsZip)) {
            Set<String> pngStems = new HashSet<>();
            ZipEntry allAppsEntry = null;
            Enumeration<? extends ZipEntry> entries = zf.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String entryName = e.getName();
                if (entryName == null) {
                    continue;
                }
                String base = basename(entryName).toLowerCase(Locale.ROOT);
                if (base.endsWith(".png")) {
                    String stem = base.substring(0, base.length() - 4);
                    pngStems.add(stem);
                    names.add(stem);
                } else if (allAppsEntry == null && "allapps.xml".equals(base)) {
                    allAppsEntry = e;
                }
            }
            if (allAppsEntry != null && !pngStems.isEmpty()) {
                try (InputStream in = zf.getInputStream(allAppsEntry)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int total = 0;
                    int read;
                    while ((read = in.read(buf)) > 0 && total < 4 * 1024 * 1024) {
                        int keep = Math.min(read, 4 * 1024 * 1024 - total);
                        out.write(buf, 0, keep);
                        total += keep;
                    }
                    String xml = out.toString(StandardCharsets.UTF_8.name());
                    parseAdaptedPackagesFromAllAppsXml(xml, pngStems, names);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            endInternalRead(prevInternal);
        }
        return names;
    }

    static void parseAdaptedPackagesFromAllAppsXml(String xml, Set<String> pngStems, Set<String> outNames) {
        if (xml == null || xml.isEmpty() || pngStems == null || pngStems.isEmpty() || outNames == null) {
            return;
        }
        Matcher tagMatcher = ALL_APPS_ICON_TAG.matcher(xml);
        while (tagMatcher.find()) {
            String attrs = tagMatcher.group(1);
            if (attrs == null || attrs.isEmpty()) {
                continue;
            }
            String iconName = null;
            String pkgName = null;
            Matcher attrMatcher = ALL_APPS_ATTR.matcher(attrs);
            while (attrMatcher.find()) {
                String key = attrMatcher.group(1);
                String val = attrMatcher.group(2);
                if ("name".equalsIgnoreCase(key)) {
                    iconName = val;
                } else if ("package".equalsIgnoreCase(key)) {
                    pkgName = val;
                }
            }
            if (iconName == null || pkgName == null) {
                continue;
            }
            String base = basename(iconName.trim()).toLowerCase(Locale.ROOT);
            String stem = base.endsWith(".png") ? base.substring(0, base.length() - 4) : base;
            if (!stem.isEmpty() && pngStems.contains(stem)) {
                String mapped = pkgName.trim().toLowerCase(Locale.ROOT);
                if (!mapped.isEmpty()) {
                    outNames.add(mapped);
                }
            }
        }
    }

    static boolean isAdaptedThemeTarget(Set<String> adaptedNames, String pkg, String activityName) {
        if (adaptedNames == null || adaptedNames.isEmpty()) {
            return false;
        }
        if (pkg != null && !pkg.isEmpty() && adaptedNames.contains(pkg.toLowerCase(Locale.ROOT))) {
            return true;
        }
        return activityName != null && !activityName.isEmpty()
                && adaptedNames.contains(activityName.toLowerCase(Locale.ROOT));
    }

    static Bitmap renderPreviewThirdPartyIcon(Context ctx, PreviewAssets assets, Bitmap rawAppIcon,
            Drawable rawAppDrawable, int style, int radiusDelta, float crop, float scale,
            boolean removeBg, int mode, int tintMode, boolean allowUnstrippedEffect,
            int glossStrength, int gradientStrength, int gradientHue) {
        if (assets == null || assets.rawBackdrop == null || assets.rawBackdrop.isRecycled()
                || assets.rawMask == null || assets.rawMask.isRecycled()
                || rawAppIcon == null || rawAppIcon.isRecycled()) {
            return null;
        }
        IconPackPolicy.Profile profile = assets.profile != null
                ? assets.profile : currentIconPackProfile(ctx);
        if (!profile.supportsThirdPartyMatte()) {
            return null;
        }
        int w = assets.rawBackdrop.getWidth();
        int h = assets.rawBackdrop.getHeight();
        int[] bgPx = new int[w * h];
        assets.rawBackdrop.getPixels(bgPx, 0, w, 0, 0, w, h);
        int accent = ctx != null ? resolveTileAccent(ctx) : -1;
        int ornament = (style == ThemePreferences.ICON_STYLE_GRADIENT && ctx != null)
                ? LockWallpaper.resolveControlCenterOrnament(ctx)
                : ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE;
        if (style == ThemePreferences.ICON_STYLE_GRADIENT && accent >= 0) {
            if (profile.supportsCustomOrnaments() && ornament != ThemeGradientOrnaments.ORNAMENT_SNOWFLAKE) {
                ThemeGradientOrnaments.replaceOnPureSurface(bgPx, w, h, ornament, false);
            }
            applyTileTint(bgPx, w, h, accent, false);
        } else if (style == ThemePreferences.ICON_STYLE_GLASS) {
            applyLiquidGlass(bgPx, w, h, false);
        }
        Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        result.setPixels(bgPx, 0, w, 0, 0, w, h);

        Bitmap sizedSrc = Bitmap.createScaledBitmap(rawAppIcon, w, h, true);
        Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (removeBg) {
            PreparedIcon prepared = prepareThirdPartyIcon(sizedSrc, rawAppDrawable, mode, tintMode,
                    style, accent, glossStrength, gradientStrength, gradientHue);
            if (prepared != null) {
                Bitmap mark = prepared.bitmap();
                if (sizedSrc != rawAppIcon) sizedSrc.recycle();
                int winW = Math.max(16, Math.round(w * .74f));
                int winH = Math.max(16, Math.round(h * .74f));
                Bitmap normalized = renderNormalizedForeground(mark, winW, winH, result.getDensity(),
                        scale, radiusDelta, prepared.fullFrame() ? 1f : crop);
                mark.recycle();
                if (normalized != null) {
                    int left = (w - winW) / 2, top = (h - winH) / 2;
                    new Canvas(result).drawBitmap(normalized, null,
                            new Rect(left, top, left + winW, top + winH), drawPaint);
                    normalized.recycle();
                }
                return result;
            }
        }
        int mw = assets.rawMask.getWidth(), mh = assets.rawMask.getHeight();
        Bitmap maskBmp = assets.rawMask;
        boolean cutoutMask = isCutoutMask(maskBmp);

        // Harden maskBmp alpha so semi-transparent theme masks never turn pictorial icons
        // (e.g. Cloud Genshin) into translucent ghosts on the non-stripped / KEEP path.
        int[] normMaskPx = new int[mw * mh];
        maskBmp.getPixels(normMaskPx, 0, mw, 0, 0, mw, mh);
        for (int y = 0; y < mh; y++) {
            int row = y * mw;
            for (int x = 0; x < mw; x++) {
                int c = normMaskPx[row + x];
                int a = (c >>> 24) & 0xff;
                int ha;
                if (a <= 112) {
                    ha = 0;
                } else if (a >= 144) {
                    ha = 255;
                } else {
                    ha = clampByte(Math.round((a - 112) * (255f / 32f)));
                }
                normMaskPx[row + x] = (ha << 24) | (c & 0x00ffffff);
            }
        }
        maskBmp = Bitmap.createBitmap(normMaskPx, mw, mh, Bitmap.Config.ARGB_8888);
        Bitmap fg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas fgCanvas = new Canvas(fg);
        fgCanvas.drawBitmap(sizedSrc, null, new Rect(0, 0, w, h), drawPaint);
        if (sizedSrc != rawAppIcon) sizedSrc.recycle();
        Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        maskPaint.setXfermode(new PorterDuffXfermode(
                cutoutMask ? PorterDuff.Mode.DST_OUT : PorterDuff.Mode.DST_IN));
        fgCanvas.drawBitmap(maskBmp, null, new Rect(0, 0, w, h), maskPaint);
        maskBmp.recycle();
        if (removeBg && allowUnstrippedEffect && tintMode != ThemePreferences.THIRD_PARTY_ICON_TINT_OFF) {
            fg = applyThirdPartyEffectMask(fg, tintMode, style, accent,
                    glossStrength, gradientStrength, gradientHue, true);
        }
        Canvas outCanvas = new Canvas(result);
        outCanvas.drawBitmap(fg, 0f, 0f, drawPaint);
        fg.recycle();
        return result;
    }
}
