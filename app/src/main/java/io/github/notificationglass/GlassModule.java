package io.github.notificationglass;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ContentProviderClient;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public final class GlassModule implements IXposedHookLoadPackage, IXposedHookZygoteInit {
    private static final String CONTROLLER =
            "com.oplus.systemui.notification.row.material.NotificationMaterialColorModeController";
    private static final String SUPPORT =
            "com.oplus.systemui.notification.row.material.NotificationMaterialColorExImpl$Companion";
    private static final String THEME_FLAG = "status_bar_qs_icon_bg_drawable_global_theme";
    private static final int SHADE = 0;
    static volatile String modulePath;
    static volatile String loadedModulePath;

    @Override
    public void initZygote(StartupParam startupParam) {
        modulePath = startupParam.modulePath;
        loadedModulePath = startupParam.modulePath;
        ModuleAssets.modulePath = startupParam.modulePath;
    }

    static InputStream openModuleAsset(Context context, String name)
            throws PackageManager.NameNotFoundException, IOException {
        if (ModuleAssets.modulePath == null && modulePath != null) {
            ModuleAssets.modulePath = modulePath;
        }
        InputStream in = ModuleAssets.open(context, name);
        if (ModuleAssets.modulePath != null) {
            modulePath = ModuleAssets.modulePath;
        }
        return in;
    }

    private static InputStream openZipAsset(String apkPath, String name) throws IOException {
        ZipFile zip = new ZipFile(apkPath);
        try {
            ZipEntry entry = zip.getEntry("assets/" + name);
            if (entry != null) {
                return new FilterInputStream(zip.getInputStream(entry)) {
                    @Override
                    public void close() throws IOException {
                        try {
                            super.close();
                        } finally {
                            zip.close();
                        }
                    }
                };
            }
            zip.close();
            return null;
        } catch (IOException | RuntimeException error) {
            try {
                zip.close();
            } catch (IOException ignored) {
            }
            throw error;
        }
    }

    private interface ThrowableAction {
        void run() throws ReflectiveOperationException;
    }

    private static void runIsolated(String tag, ThrowableAction action) {
        try {
            action.run();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: " + tag + " unavailable");
            XposedBridge.log(error);
        }
    }

    static boolean isProgrammaticStyle(Style style) {
        return Style.isProgrammatic(style);
    }

    @Override
    public void handleLoadPackage(LoadPackageParam param) {
        if (ControlActivity.SYSTEM_UI.equals(param.packageName)
                && ControlActivity.SYSTEM_UI.equals(param.processName)
                && !ThemePreferences.isTestedDeviceBuild(Build.MODEL, Build.DISPLAY)) {
            XposedBridge.log("NotificationGlass: running on untested device/build "
                    + Build.MODEL + " / " + Build.DISPLAY
                    + " (tested on " + ThemePreferences.TESTED_BUILD_DISPLAY + ")");
        }
        try {
            if (!ControlActivity.SYSTEM_UI.equals(param.packageName)
                    && SystemUiCrashGuard.shouldTripHost(param)) {
                return;
            }
            runIsolated("ScreenCaptureUnlock (" + param.packageName + ")",
                    () -> ScreenCaptureUnlock.install(param.packageName, param.classLoader));
            runIsolated("DesktopWallpaperServerHook (" + param.packageName + ")",
                    () -> DesktopWallpaperServerHook.install(param.packageName, param.classLoader));
            runIsolated("GlobalIconStyle (" + param.packageName + ")",
                    () -> GlobalIconStyle.install(param.packageName));
            if (ControlActivity.SYSTEM_UI.equals(param.packageName)
                    && ControlActivity.SYSTEM_UI.equals(param.processName)) {
                Method startup = SystemUiStartup.resolve(param.classLoader);
                XposedBridge.log("NotificationGlass: SystemUI startup via "
                        + startup.getDeclaringClass().getName() + "." + startup.getName());
                runIsolated("ScopeRestarter", () -> ScopeRestarter.install(startup));
                if (!SystemUiCrashGuard.shouldTrip(param, startup)) {
                    new Hooks(param.classLoader, startup).install();
                    RuntimeLogStore.logSystemUi(param.appInfo, "SystemUI",
                            "Hooks installed for " + param.packageName);
                }
            } else if (AppThemeBackgrounds.supports(param.packageName)
                    && (param.packageName.equals(param.processName) || (param.processName != null
                        && param.processName.startsWith(param.packageName + ":")))) {
                AppThemeBackgrounds.install(param.packageName, param.classLoader);
            } else if (PhoneSettingsBackgrounds.PACKAGE.equals(param.packageName)
                    && PhoneSettingsBackgrounds.PACKAGE.equals(param.processName)) {
                PhoneSettingsBackgrounds.install(param.classLoader);
            } else if (SubSettingsBackgrounds.supports(param.packageName)
                    && (param.packageName.equals(param.processName) || (param.processName != null
                        && param.processName.startsWith(param.packageName + ":")))) {
                SubSettingsBackgrounds.install(param.packageName, param.classLoader);
            } else if (DesktopWallpaperArt.PACKAGE.equals(param.packageName)) {
                runIsolated("DesktopWallpaperArt",
                        () -> DesktopWallpaperArt.install(param.classLoader));
                runIsolated("DesktopCardArt",
                        () -> DesktopCardArt.install(param.classLoader));
            } else if (GlobalIconStyle.LAUNCHER_PACKAGE.equals(param.packageName)
                    && GlobalIconStyle.LAUNCHER_PACKAGE.equals(param.processName)) {
                DesktopCardArt.installForLauncher(param.classLoader);
            } else if (WallpapersApplyGuard.PACKAGE.equals(param.packageName)) {
                WallpapersApplyGuard.install(param.classLoader);
            } else if (UxDesignApplyGuard.PACKAGE.equals(param.packageName)
                    && UxDesignApplyGuard.PACKAGE.equals(param.processName)) {
                UxDesignApplyGuard.install(param.classLoader);
            } else if (ThemeStoreApplyGuard.PACKAGE.equals(param.packageName)) {
                ThemeStoreApplyGuard.install(param.classLoader);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: hooks unavailable for " + param.packageName);
            XposedBridge.log(error);
            if (ControlActivity.SYSTEM_UI.equals(param.packageName)) {
                RuntimeLogStore.logSystemUiError(param.appInfo, "SystemUI",
                        "Hooks unavailable for " + param.packageName, error);
            }
        }
    }

    private static final class Hooks {
        private static final String ACTIVE_CALL = "notificationGlass.activeCall";
        private final Method applicationCreate;
        private Method support;
        private Method blurUpdate;
        private Method colorUpdate;
        private Method gaussianDisabled;
        private final ScrimCompat.AnimPredicate animLevel;
        private Method powerObserver;
        private Field powerState;
        private Method blurMode;
        private Method colorMode;
        private Method flowValue;
        private NotificationRowBlur rowBlur;
        private PanelTint panelTint;
        private NotificationOutline outline;
        private HeadsUpAppearance headsUp;
        private HeadsUpContrast bannerContrast;
        private DefaultShadeDetails shadeDetails;
        private final AtomicBoolean controlsRegistered = new AtomicBoolean();
        private final DecorationArt decoration = new DecorationArt();
        private final FingerprintTheme fingerprintTheme = new FingerprintTheme();
        private final ThemeBackgrounds backgrounds = new ThemeBackgrounds();
        private volatile int fluidCloudStyle = ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT;
        private volatile int lockIslandStyle = ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT;
        private volatile boolean lockCardShift = true;
        private final LockScreenGlass lockGlass = new LockScreenGlass(this::systemUiModificationsEnabled,
                this::hasThemedLockWallpaper,
                () -> systemUiModificationsEnabled() ? lockIslandStyle : ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                () -> lockCardShift);
        private final FluidCloudGlass fluidCloud = new FluidCloudGlass(
                () -> systemUiModificationsEnabled() ? fluidCloudStyle : ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                () -> systemUiModificationsEnabled() ? lockIslandStyle : ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                lockGlass::isLockedIncludingDoze,
                lockGlass);
        private final LockScreenShortcuts lockShortcuts = new LockScreenShortcuts(lockGlass);
        private volatile boolean lockThemeChargingEnabled = true;
        private volatile boolean chibiCharge;
        private final LockScreenCharging lockCharging = new LockScreenCharging(this::chargingArtVariant,
                () -> chibiCharge,
                () -> lockGlass.isLockScreen() && hasThemedLockWallpaper()
                        && (chibiCharge || (this.lockFollow & ThemePreferences.FOLLOW_CHARGING) != 0),
                () -> !systemUiModificationsEnabled() || lockThemeChargingEnabled,
                () -> !systemUiModificationsEnabled() || this.phoneArtEnabled,
                () -> systemUiModificationsEnabled() && lockThemeChargingEnabled
                        && hasThemedLockWallpaper() && lockGlass.isLockScreenIncludingDoze(),
                this::isLockChargingSuppressedForSleep);
        private final VolumeAppearance volume;
        private final List<XC_MethodHook.Unhook> volumeHooks = new ArrayList<>();
        private boolean volumeHooksInstalled;
        private final ShutdownAppearance shutdownAppearance;
        private final SideGestureAppearance sideGestureAppearance;
        private volatile int volumeStyle = ThemePreferences.VOLUME_STYLE_GRADIENT;
        private volatile int powerSliderStyle = ThemePreferences.POWER_SLIDER_GLASS;
        private ControlCenterTheme controlCenterTheme;
        private final ClassLoader loader;
        private final ThreadLocal<Boolean> notificationCall = new ThreadLocal<>();
        private final ThreadLocal<Object[]> pendingBlur = new ThreadLocal<>();
        private volatile Context context;
        private int themeFlag;
        private volatile Style activeStyle = Style.OFF;
        private volatile ThemePreferences.ModuleOptions moduleOptions = new ThemePreferences.ModuleOptions(false, Style.GLASS);
        private volatile boolean systemUiScopeEnabled = true;
        private boolean artworkEnabled;
        private volatile boolean awaitingShade;
        private final AtomicBoolean shadeApplyPosted = new AtomicBoolean();
        private volatile LockWallpaper lockWallpaper;
        private volatile boolean lockPageBgSyncEnabled;
        private volatile int lockBlankTapPages = ThemePreferences.LOCK_BLANK_TAP_ALL;
        private volatile boolean lockHighRefreshRate;
        private volatile boolean lockCyclicSwipe = true;
        private volatile boolean lockCustomPage = true;
        private volatile boolean lockPanoramicAod;
        private volatile boolean lockEntryAnimation = true;
        private volatile boolean lockWidgetStyleFollow;
        private volatile int iconStyleMode = ThemePreferences.ICON_STYLE_DEFAULT;
        private volatile boolean lockCustomPageBgSync = true;
        private volatile int[] lockPageOrder = ThemePreferences.parseLockPageOrder(
                ThemePreferences.DEFAULT_LOCK_PAGE_ORDER, true);
        private volatile int wallpaperEffectMode = ThemePreferences.WALLPAPER_EFFECT_DEFAULT;
        private volatile boolean phoneArtEnabled = true;
        private final LockBouncerWallpaper lockBouncer = new LockBouncerWallpaper(
                () -> lockWallpaper,
                this::systemUiModificationsEnabled);
        private final LockPageBackgroundSync lockPageBgSync = new LockPageBackgroundSync(
                () -> systemUiModificationsEnabled() && lockPageBgSyncEnabled,
                () -> lockWallpaper == null ? 0 : lockWallpaper.portraitVariant(),
                this::systemUiModificationsEnabled,
                () -> phoneArtEnabled,
                () -> wallpaperEffectMode,
                () -> lockWallpaper == null ? 0 : lockWallpaper.bannerArtVariant(),
                () -> systemUiModificationsEnabled() ? lockBlankTapPages : 0,
                () -> systemUiModificationsEnabled() && lockHighRefreshRate,
                () -> systemUiModificationsEnabled() && lockCyclicSwipe,
                () -> systemUiModificationsEnabled() && lockCustomPage,
                () -> lockPageBgSyncEnabled,
                () -> lockPageOrder,
                lockGlass::isLockScreen,
                lockGlass::isDozing,
                lockGlass::isLockScreenIncludingDoze,
                () -> shouldEnablePanoramicAod(context),
                () -> !systemUiModificationsEnabled() || lockEntryAnimation,
                lockBouncer::isBouncerShowingOrDragging,
                this::onLockCustomPageStateChanged,
                snapshot -> {
                    if (snapshot != null) {
                        lockBouncer.setPanoramicAodSnapshot(snapshot);
                    } else {
                        lockBouncer.clearPanoramicAodSnapshot();
                    }
                });
        private final LockSignature lockSignature = new LockSignature(this::showLockSignature);
        private volatile boolean standaloneArtwork = true;
        private final LockArtwork lockArtwork = new LockArtwork(LockArtworkOwner.MAIN_PACKAGE,
                this::customLockArtworkEnabled, this::hasThemedLockWallpaper, lockSignature::refresh);
        private boolean themeInGlass = true;
        private boolean ongoingGradient;
        private boolean notificationDarkSolid;
        private boolean darkTheme;
        private boolean characterArtEnabled = true;
        private boolean autoBrightnessDimEnabled;
        private boolean muteVolumeDimEnabled;
        private boolean largeTileGlowEnabled;
        private volatile boolean tileLiquidGlassEnabled;
        private volatile boolean sliderLiquidEffectEnabled;
        private volatile boolean tileBlurStyleEnabled;
        private int qsCornerRadiusDp;
        private boolean fingerprintThemeEnabled = true;
        private boolean fingerprintThemeStyleEnabled = true;
        private boolean fingerprintAccentFollowEnabled;
        private volatile boolean bannerSync = true;
        private volatile int lockFollow = ThemePreferences.FOLLOW_ALL;
        private boolean nightRefreshPosted;
        private volatile boolean materialHooksInstalled;
        private volatile MaterialInputs latestInputs;
        private Style pendingRestore = Style.OFF;

        Hooks(ClassLoader loader, Method startup) throws ReflectiveOperationException {
            this.loader = loader;
            applicationCreate = startup;
            try {
                Class<?> controller = load(loader, CONTROLLER);
                Method s = exact(load(loader, SUPPORT), "isSupported", Context.class);
                Method bu = exact(controller, "access$updateBlurMode", controller,
                        int.class, boolean.class, boolean.class, boolean.class, boolean.class);
                Method cu = exact(controller, "access$updateMaterialColorMode", controller,
                        int.class, boolean.class, boolean.class, boolean.class);
                Method bm = exact(controller, "getBlurMode");
                Method cm = exact(controller, "getCurrentMaterialColorMode");
                Method fv = exact(load(loader, "kotlinx.coroutines.flow.StateFlow"), "getValue");
                support = s;
                blurUpdate = bu;
                colorUpdate = cu;
                blurMode = bm;
                colorMode = cm;
                flowValue = fv;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional shade material controller unavailable");
                XposedBridge.log(error);
            }
            try {
                gaussianDisabled = exact(load(loader, "com.oplus.systemui.blur.GaussBlurUtils"),
                        "isGaussBlurDisabled");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional GaussBlurUtils unavailable");
                XposedBridge.log(error);
            }
            animLevel = ScrimCompat.resolveMiddleOrHighAnimLevel(ScrimCompat.loadScrimClass(loader));
            try {
                Class<?> observer = load(loader,
                        "com.oplus.systemui.qs.observer.SuperPowerSaveSettingsObserver");
                Method po = exact(observer, "getInstance");
                Field ps = observer.getDeclaredField("isSuperPowerSaveState");
                ps.setAccessible(true);
                powerObserver = po;
                powerState = ps;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional SuperPowerSaveSettingsObserver unavailable");
                XposedBridge.log(error);
            }
            try {
                rowBlur = new NotificationRowBlur(loader,
                        () -> activeStyle == Style.GLASS && canUseGlass(context));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional NotificationRowBlur unavailable");
                XposedBridge.log(error);
            }
            try {
                panelTint = new PanelTint(loader,
                        () -> (activeStyle == Style.GLASS
                                || ((activeStyle == Style.COLOR || activeStyle == Style.LIQUID_GLASS
                                        || activeStyle == Style.FLAT_GLASS) && !themeInGlass))
                                && canUseGlass(context),
                        () -> activeStyle == Style.COLOR && themeInGlass && isDarkTheme(context));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional PanelTint unavailable");
                XposedBridge.log(error);
            }
            try {
                outline = new NotificationOutline(loader, this::currentShadeStyle,
                        () -> ongoingGradient && activeStyle == Style.COLOR, decoration, backgrounds,
                        () -> ThemeColors.accent(lockWallpaper), lockGlass, () -> lockWallpaper);
                outline.setDarkSolid(() -> notificationDarkSolid);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional NotificationOutline unavailable");
                XposedBridge.log(error);
            }
            if (outline != null) {
                try {
                    headsUp = new HeadsUpAppearance(loader, this::currentBannerStyle,
                            () -> !bannerSync && activeStyle != Style.OFF, outline);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    headsUp = null;
                    XposedBridge.log("NotificationGlass: optional HeadsUpAppearance unavailable");
                    XposedBridge.log(error);
                }
            }
            volume = new VolumeAppearance(backgrounds, decoration, this::currentVolumeStyle, () -> lockWallpaper);
            shutdownAppearance = new ShutdownAppearance(this::systemUiModificationsEnabled,
                    () -> powerSliderStyle, () -> lockWallpaper);
            sideGestureAppearance = new SideGestureAppearance(this::systemUiModificationsEnabled,
                    () -> characterArtEnabled, () -> phoneArtEnabled, () -> lockWallpaper);
            if (panelTint != null && outline != null && rowBlur != null) {
                try {
                    shadeDetails = new DefaultShadeDetails(loader,
                            () -> activeStyle == Style.GLASS && canUseGlass(context),
                            this::currentShadeStyle, panelTint, outline, rowBlur, () -> lockWallpaper);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log("NotificationGlass: optional DefaultShadeDetails unavailable");
                    XposedBridge.log(error);
                }
            }
        }

        void install() {
            runIsolated("SnowLockWindow", () -> SnowLockWindow.observe(loader, this::systemUiModificationsEnabled));
            List<XC_MethodHook.Unhook> installed = new ArrayList<>();
            addHook(installed, applicationCreate, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Context app = SystemUiStartup.application(param.thisObject, param.args);
                    if (app != null) {
                        safeInit("initializeWallpaper(before)", () -> initializeWallpaper(app));
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    android.app.Application app = SystemUiStartup.application(param.thisObject, param.args);
                    if (!param.hasThrowable() && app != null) {
                        registerControls(app);
                        safeInit("SystemUI icon observers", () -> GlobalIconStyle.ensureSystemUiObservers(app));
                    }
                }
            });
            if (support != null && blurUpdate != null && colorUpdate != null) {
                materialHooksInstalled = installOptional(installed, (l, hooks) -> {
                    addHook(hooks, support, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!Boolean.TRUE.equals(notificationCall.get())
                                    || param.hasThrowable() || !Boolean.FALSE.equals(param.getResult())) {
                                return;
                            }
                            if (canApplyStyle(activeStyle, (Context) param.args[0])) {
                                param.setResult(true);
                            }
                        }
                    });
                    addHook(hooks, blurUpdate, updateHook(true));
                    addHook(hooks, colorUpdate, updateHook(false));
                });
            }
            if (!materialHooksInstalled) {
                latestInputs = null;
                XposedBridge.log("NotificationGlass: material hooks unavailable, using self-drawn presets only");
            }
            runIsolated("ThemeColors (SystemUI)",
                    () -> ThemeColors.install(ControlActivity.SYSTEM_UI, () -> lockWallpaper));
            if (rowBlur != null) {
                installOptional(installed, (l, hooks) -> rowBlur.install(hooks));
            }
            if (panelTint != null) {
                installOptional(installed, (l, hooks) -> panelTint.install(hooks));
            }
            if (outline != null) {
                installOptional(installed, (l, hooks) -> outline.install(hooks));
            }
            if (headsUp != null && installOptional(installed, (l, hooks) -> headsUp.install(hooks))) {
                outline.setBannerAppearance(this::currentBannerStyle, headsUp::bannerBlurDrawable,
                        headsUp::usesDarkBannerText, headsUp::usesDarkBannerArt, this::currentBannerArt);
                installOptional(installed, (l, hooks) ->
                        headsUp.installFullScreenBannerAppearance(l, hooks,
                                () -> systemUiModificationsEnabled() && activeStyle != Style.OFF));
            } else {
                headsUp = null;
                installBannerContrast(installed);
            }
            if (shadeDetails != null) {
                installOptional(installed, (l, hooks) -> shadeDetails.install(hooks));
            }
            installControlCenterTheme(installed);
            installOptional(installed, lockGlass::installState);
            installOptional(installed, lockGlass::installKeyguardState);
            if (outline != null) {
                installOptional(installed, outline::installLockBackground);
            }
            installOptional(installed, lockGlass::installCapsule);
            installOptional(installed, lockGlass::installMedia);
            installOptional(installed, lockGlass::installMediaArtwork);
            installOptional(installed, lockGlass::installCardPosition);
            installOptional(installed, fluidCloud::install);
            installOptional(installed, lockBouncer::install);
            installOptional(installed, lockBouncer::installContainer);
            installOptional(installed, lockBouncer::installNumericKeys);
            installOptional(installed, lockBouncer::installAutoBlur);
            installOptional(installed, lockBouncer::installKeyguardEngineTransition);
            installOptional(installed, lockBouncer::installImageWallpaper);
            installOptional(installed, (l, hooks) -> hooks.add(lockArtwork.install(l)));
            installOptional(installed, lockPageBgSync::install);
            installOptional(installed, lockStyles::install);
            installOptional(installed, lockSignature::installLegacy);
            installOptional(installed, lockSignature::installModern);
            installOptional(installed, lockShortcuts::installSelectionVisibility);
            installOptional(installed, lockShortcuts::installSlotDeduplication);
            installOptional(installed, lockShortcuts::installTouch);
            installOptional(installed, lockShortcuts::installThemeEntrance);
            installOptional(installed, lockShortcuts::installAppearance);
            installOptional(installed, lockCharging::install);
            if (outline != null) {
                installOptional(installed, outline::installLockOverlay);
            }
            installOptional(installed, shutdownAppearance::install);
            installOptional(installed, sideGestureAppearance::install);
            installOptional(installed, this::installDynamicLightPanelHooks);
            deoptimizeCallers();
            safeInit("fingerprintTheme.install", () -> fingerprintTheme.install(loader));
            if (panelTint != null) {
                installOptional(installed, (l, hooks) ->
                        panelTint.installLockWallpaper(l, this::systemUiModificationsEnabled,
                                () -> lockWallpaper, () -> activeStyle,
                                () -> tileBlurStyleEnabled && activeStyle != Style.OFF && !themeInGlass,
                                hooks));
            }
            if (headsUp != null) {
                safeInit("headsUp.installThemeColors",
                        () -> headsUp.installThemeColors(() -> ThemeColors.accent(lockWallpaper)));
            }
        }

        private void installControlCenterTheme(List<XC_MethodHook.Unhook> installed) {
            List<XC_MethodHook.Unhook> optional = new ArrayList<>();
            try {
                ControlCenterTheme candidate = new ControlCenterTheme(loader, decoration,
                        this::systemUiModificationsEnabled, backgrounds, this::onSystemUiModeChanged);
                candidate.setWallpaperSupplier(() -> lockWallpaper);
                candidate.install(loader, optional);
                installed.addAll(optional);
                controlCenterTheme = candidate;
                XposedBridge.log("NotificationGlass: control center theme installed");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                for (XC_MethodHook.Unhook hook : optional) {
                    hook.unhook();
                }
                XposedBridge.log(error);
            }
        }

        private void installDynamicLightPanelHooks(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
            String[][] targets = {
                    {"com.oplus.systemui.qs.OplusQSImpl", "setQsVisible"},
                    {"com.android.systemui.qs.deprecated.QSImpl", "setExpanded"}
            };
            for (String[] target : targets) {
                try {
                    Class<?> owner = load(loader, target[0]);
                    Method method = exact(owner, target[1], boolean.class);
                    addHook(hooks, method, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.hasThrowable()) {
                                return;
                            }
                            if (Boolean.FALSE.equals(param.args[0])) {
                                GlassDynamicLight.onPanelCollapsed();
                            } else if (Boolean.TRUE.equals(param.args[0])) {
                                GlassDynamicLight.onPanelExpanded();
                            }
                        }
                    });
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                }
            }
        }

        private void installBannerContrast(List<XC_MethodHook.Unhook> installed) {
            try {
                HeadsUpContrast contrast = new HeadsUpContrast(loader, () ->
                        activeStyle != Style.OFF && systemUiModificationsEnabled() && !lockGlass.isLockedIncludingDoze());
                if (installOptional(installed, (l, hooks) -> contrast.install(hooks))) {
                    bannerContrast = contrast;
                    boolean rowMode = installOptional(installed, contrast::installRowMode);
                    boolean refresh = contrast.canRefresh()
                            && installOptional(installed, contrast::installRefresh);
                    boolean tint = refresh && installOptional(installed, contrast::installTint);
                    XposedBridge.log("NotificationGlass: native banner contrast installed, rowMode="
                            + rowMode + ", refresh=" + refresh + ", tint=" + tint);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: keeping native banner colors: " + error);
            }
        }

        private boolean installOptional(List<XC_MethodHook.Unhook> installed, OptionalAppearance appearance) {
            List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
            try {
                appearance.install(loader, hooks);
                installed.addAll(hooks);
                return !hooks.isEmpty();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                hooks.forEach(XC_MethodHook.Unhook::unhook);
                XposedBridge.log(unavailable);
                return false;
            }
        }

        private interface OptionalAppearance {
            void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException;
        }

        private XC_MethodHook updateHook(boolean blur) {
            return new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (blur) {
                        pendingBlur.set(param.args.clone());
                    } else {
                        Object[] blurArgs = pendingBlur.get();
                        pendingBlur.remove();
                        latestInputs = matchingInputs(blurArgs, param.args);
                    }
                    Style style = activeStyle;
                    if ((!blur || style == Style.GLASS)
                            && isSupportedShade(param.args, style) && canApplyStyle(style, context)) {
                        param.setObjectExtra(ACTIVE_CALL, Boolean.TRUE.equals(notificationCall.get()));
                        notificationCall.set(true);
                        param.args[blur ? 3 : 4] = false;
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object previous = param.getObjectExtra(ACTIVE_CALL);
                    if (Boolean.TRUE.equals(previous)) {
                        notificationCall.set(true);
                    } else if (previous != null) {
                        notificationCall.remove();
                    }
                    if (!blur && !param.hasThrowable()) {
                        applyWhenShadeReady();
                    }
                }
            };
        }

        private static void safeInit(String tag, Runnable action) {
            try {
                action.run();
            } catch (Throwable error) {
                XposedBridge.log("NotificationGlass: init failed for " + tag);
                XposedBridge.log(error);
            }
        }

        private void refreshOutline() {
            if (outline != null) {
                outline.refresh();
            }
        }

        private void refreshHeadsUp() {
            if (headsUp != null) {
                headsUp.refresh();
            } else if (bannerContrast != null) {
                bannerContrast.refresh();
            }
        }

        private void refreshPanelTint() throws ReflectiveOperationException {
            if (panelTint != null) {
                panelTint.refresh();
            }
        }

        private void refreshPanelTintTheme() throws ReflectiveOperationException {
            if (panelTint != null) {
                panelTint.refreshTheme();
            }
        }

        private void refreshRowBlur() throws ReflectiveOperationException {
            if (rowBlur != null) {
                rowBlur.refresh();
            }
        }

        private void refreshShadeDetails() throws ReflectiveOperationException {
            if (shadeDetails != null) {
                shadeDetails.refresh();
            }
        }

        private void registerControls(Context app) {
            if (!controlsRegistered.compareAndSet(false, true)) {
                return;
            }
            boolean receiverRegistered = false;
            try {
                themeFlag = app.getResources().getIdentifier(
                        THEME_FLAG, "bool", ControlActivity.SYSTEM_UI);
                context = app;
                moduleOptions = ThemePreferences.readModule(app);
                systemUiScopeEnabled = ThemePreferences.packageEnabled(app, RenderOptions.read(app),
                        ControlActivity.SYSTEM_UI);
                artworkEnabled = systemUiModificationsEnabled();
                backgrounds.setModuleEnabled(artworkEnabled);
                lockCharging.setArtworkEnabled(artworkEnabled);
                awaitingShade = systemUiModificationsEnabled();
                themeInGlass = !Boolean.FALSE.equals(ThemePreferences.readNotificationOption(app, ControlActivity.QS_THEME));
                ongoingGradient = Boolean.TRUE.equals(ThemePreferences.readNotificationOption(
                        app, ControlActivity.ONGOING_SNOWFLAKES));
                notificationDarkSolid = Boolean.TRUE.equals(ThemePreferences.readNotificationOption(
                        app, ControlActivity.NOTIFICATION_DARK_SOLID));
                volumeStyle = ThemePreferences.readVolumeStyle(app);
                powerSliderStyle = ThemePreferences.readPowerSliderStyle(app);
                qsCornerRadiusDp = ThemePreferences.readQsCornerRadius(app);
                darkTheme = Boolean.TRUE.equals(ThemePreferences.read(app));
                fingerprintThemeEnabled = ThemePreferences.readFingerprintTheme(app);
                fingerprintThemeStyleEnabled = ThemePreferences.readFingerprintThemeStyle(app);
                fingerprintAccentFollowEnabled = ThemePreferences.readFingerprintAccentFollow(app);
                bannerSync = ThemePreferences.readBannerSync(app);
                fluidCloudStyle = ThemePreferences.readFluidCloudStyle(app);
                lockIslandStyle = ThemePreferences.readLockIslandStyle(app);
                lockCardShift = ThemePreferences.readLockCardShift(app);
                lockBlankTapPages = ThemePreferences.readLockBlankTapPages(app);
                lockHighRefreshRate = ThemePreferences.readLockHighRefreshRate(app);
                lockCyclicSwipe = ThemePreferences.readLockCyclicSwipe(app);
                lockCustomPage = ThemePreferences.readLockCustomPage(app);
                lockPanoramicAod = ThemePreferences.readLockPanoramicAod(app);
                lockEntryAnimation = ThemePreferences.readLockEntryAnimation(app);
                lockWidgetStyleFollow = ThemePreferences.readLockWidgetStyleFollow(app);
                iconStyleMode = ThemePreferences.readIconStyle(app);
                lockPageBgSyncEnabled = ThemePreferences.readLockPageBgSync(app);
                lockCustomPageBgSync = lockPageBgSyncEnabled;
                lockPageOrder = ThemePreferences.parseLockPageOrder(
                        ThemePreferences.readLockPageOrder(app), lockCustomPage);
                wallpaperEffectMode = ThemePreferences.readWallpaperEffect(app);
                lockFollow = ThemePreferences.readLockFollow(app);
                lockThemeChargingEnabled = ThemePreferences.readLockThemeCharging(app);
                chibiCharge = ThemePreferences.readChibiCharge(app);
                characterArtEnabled = ThemePreferences.readCharacterArt(app);
                autoBrightnessDimEnabled = ThemePreferences.readAutoBrightnessDim(app);
                muteVolumeDimEnabled = ThemePreferences.readMuteVolumeDim(app);
                largeTileGlowEnabled = ThemePreferences.readLargeTileGlow(app);
                tileLiquidGlassEnabled = ThemePreferences.readTileLiquidGlass(app);
                sliderLiquidEffectEnabled = ThemePreferences.readSliderLiquidEffect(app);
                tileBlurStyleEnabled = ThemePreferences.readTileBlurStyle(app);
                phoneArtEnabled = ThemePreferences.readPhoneArt(app);

                // Register control receiver before subsystem initializers so ControlActivity always communicates.
                try {
                    app.registerReceiver(new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context receiverContext, Intent intent) {
                            if (!ControlActivity.CONTROL.equals(intent.getAction())) {
                                return;
                            }
                            if (isOrderedBroadcast() && (intent.hasExtra(ControlActivity.SHORTCUT_SIDE)
                                    || intent.hasExtra(ControlActivity.SHORTCUT_QUERY))) {
                                respondToShortcut(goAsync(), intent, receiverContext);
                                return;
                            }
                            if (isOrderedBroadcast() && intent.hasExtra(ControlActivity.SYSTEM_LOCK_STYLE_ACTION)) {
                                respondToSystemLockStyle(goAsync(), intent, receiverContext);
                                return;
                            }
                            if (isOrderedBroadcast() && intent.hasExtra(ControlActivity.APPLY_BUILTIN_THEME_PATH)) {
                                respondToBuiltInThemeApply(goAsync(), intent, receiverContext);
                                return;
                            }
                            String status = handleControl(intent);
                            if (isOrderedBroadcast()) {
                                if (intent.hasExtra(ControlActivity.IMPORT_SHORTCUT_START)
                                        || intent.hasExtra(ControlActivity.IMPORT_SHORTCUT_END)
                                        || intent.getBooleanExtra(ControlActivity.RESET_DEFAULTS, false)) {
                                    respondToImportShortcuts(goAsync(), intent, receiverContext, status);
                                    return;
                                }
                                setResult(Activity.RESULT_OK, status, null);
                            }
                        }
                    }, new IntentFilter(ControlActivity.CONTROL), ControlActivity.PERMISSION, null,
                            Context.RECEIVER_EXPORTED);
                    receiverRegistered = true;
                    XposedBridge.log("NotificationGlass: SystemUI control receiver registered");
                } catch (Throwable error) {
                    XposedBridge.log("NotificationGlass: failed to register control receiver");
                    XposedBridge.log(error);
                }

                safeInit("volume.initialize", () -> volume.initialize(app.getResources()));
                safeInit("initializeWallpaper", () -> initializeWallpaper(app));
                safeInit("GlassDynamicLight", () -> {
                    GlassDynamicLight.setModulePaused(!systemUiModificationsEnabled());
                    GlassDynamicLight.onMaterialParamsChanged(app, MaterialParams.current());
                });
                safeInit("lockPageBgSync", () -> {
                    lockBouncer.setUseNativeLockWallpaper(lockPageBgSync::shouldUseNativeLockWallpaper);
                    lockBouncer.setNativePresetWallpaper(() -> lockStyles.presetWallpaper(app));
                    lockBouncer.setActiveThemeWallpaper(() -> lockPageBgSync.currentThemeBouncerWallpaper(
                            lockWallpaper == null ? 0 : lockWallpaper.portraitVariant()));
                    lockBouncer.setDesktopWallpaperEnabled(this::systemUiModificationsEnabled);
                    lockBouncer.setOnBouncerStateChanged(lockPageBgSync::syncCustomPageViews);
                    lockGlass.setOnStateChanged(() -> {
                        fluidCloud.refresh();
                        lockShortcuts.refreshAppearance();
                        lockPageBgSync.syncCustomPageViews();
                        lockCharging.onSleepStateChanged();
                        GlassDynamicLight.setDozing(lockGlass.isDozing());
                    });
                    lockPageBgSync.setOnSleepStateChanged(lockCharging::onSleepStateChanged);
                    lockPageBgSync.setOnDisplayWallpaperChanged(lockBouncer::refresh);
                    lockPageBgSync.setChargingControls(
                            () -> !systemUiModificationsEnabled() || lockThemeChargingEnabled,
                            lockCharging::isThemeChargingVisible,
                            lockCharging::dismissForTap);
                    lockPageBgSync.setWidgetStyleFollow(
                            () -> systemUiModificationsEnabled() && lockWidgetStyleFollow,
                            () -> iconStyleMode,
                            () -> LockWallpaper.resolveControlCenterAccent(app),
                            () -> lockWallpaper != null
                                    ? lockWallpaper.ornamentType()
                                    : LockWallpaper.resolveControlCenterOrnament(app));
                    lockPageBgSync.setChibiFollowEnabled(
                            () -> ThemePreferences.readChibiWallpaperFollow(app));
                    lockPageBgSync.initialize(app);
                });
                safeInit("panoramicAod", () -> {
                    registerSystemAodObserver(app);
                    schedulePanoramicAodSync();
                });
                safeInit("syncControlCenterModifiers", this::syncControlCenterModifiers);
                safeInit("decoration.setPhoneArt", () -> decoration.setPhoneArt(phoneArtEnabled));
                safeInit("lockGlass.initialize", () -> {
                    lockGlass.initialize(app.getSystemService(KeyguardManager.class));
                    refreshLockShortcuts();
                });
                safeInit("backgrounds.setFollowNightMode", () -> backgrounds.setFollowNightMode(darkTheme));
                safeInit("fingerprintTheme.attach", () -> {
                    fingerprintTheme.attach(app);
                    syncFingerprintThemeState();
                });
                safeInit("decoration.initialize", () -> decoration.initialize(app));
                safeInit("lockCharging.initialize", () -> lockCharging.initialize(app));
                safeInit("lockArtwork.initialize", () -> {
                    LockArtworkOwner.watchStandalone(app, installed -> {
                        standaloneArtwork = installed;
                        lockArtwork.refreshViews();
                    });
                    lockArtwork.initialize(app);
                });
                if (controlCenterTheme != null) {
                    safeInit("controlCenterTheme.initialize",
                            () -> controlCenterTheme.initialize(app.getResources()));
                }
                safeInit("backgrounds.updateNightMode", () ->
                        backgrounds.updateNightMode(app.getResources().getConfiguration().uiMode
                                & Configuration.UI_MODE_NIGHT_MASK));
                safeInit("refreshVolumeStyle", this::refreshVolumeStyle);
                safeInit("componentCallbacks", () -> app.registerComponentCallbacks(new ComponentCallbacks() {
                    @Override
                    public void onConfigurationChanged(Configuration configuration) {
                        onSystemUiModeChanged(configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK);
                    }

                    @Override
                    public void onLowMemory() {}
                }));
                safeInit("screenFilterReceiver", () -> {
                    IntentFilter screenFilter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
                    screenFilter.addAction(Intent.ACTION_SCREEN_ON);
                    app.registerReceiver(new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context receiverContext, Intent intent) {
                            if (intent == null) {
                                return;
                            }
                            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                                GlassDynamicLight.setScreenOff(true);
                            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                                GlassDynamicLight.setScreenOff(false);
                            }
                        }
                    }, screenFilter, Context.RECEIVER_NOT_EXPORTED);
                });
                safeInit("applyWhenShadeReady", this::applyWhenShadeReady);
            } catch (Throwable error) {
                if (!receiverRegistered) {
                    context = null;
                }
                XposedBridge.log(error);
            }
        }

        private static void finishPendingOnce(BroadcastReceiver.PendingResult pending, AtomicBoolean finished) {
            if (pending != null && finished.compareAndSet(false, true)) {
                pending.finish();
            }
        }

        private static java.util.concurrent.Executor safeStyleExecutor(
                java.util.concurrent.ExecutorService delegate,
                BroadcastReceiver.PendingResult pending, AtomicBoolean finished) {
            return task -> {
                try {
                    delegate.execute(task);
                } catch (Throwable error) {
                    XposedBridge.log(error);
                    if (finished.compareAndSet(false, true)) {
                        pending.setResult(Activity.RESULT_CANCELED, "系统锁屏样式读取或应用确认失败", null);
                        pending.finish();
                    }
                }
            };
        }

        private void respondToShortcut(BroadcastReceiver.PendingResult pending, Intent intent, Context app) {
            if (pending == null) {
                return;
            }
            AtomicBoolean finished = new AtomicBoolean(false);
            try {
            new Thread(() -> {
                try {
                    boolean change = intent.hasExtra(ControlActivity.SHORTCUT_SIDE);
                    int side = intent.getIntExtra(ControlActivity.SHORTCUT_SIDE, -1);
                    String action = intent.getStringExtra(ControlActivity.SHORTCUT_ACTION);
                    boolean accepted = !change || (action != null && systemUiModificationsEnabled()
                            && ThemePreferences.readLockShortcuts(app)
                            && LockScreenShortcuts.writeSelection(loader, app, side, action));
                    Bundle selections = LockScreenShortcuts.readSelection(loader, app);
                    if (change && accepted) {
                        String key = side == 0 ? ControlActivity.SHORTCUT_START_VALUE
                                : ControlActivity.SHORTCUT_END_VALUE;
                        // The stock store enqueues the write before its selection flow refreshes.
                        for (int retry = 0; retry < 5 && action != null && !action.equals(selections.getString(key)); retry++) {
                            Thread.sleep(80);
                            selections = LockScreenShortcuts.readSelection(loader, app);
                        }
                        accepted = action != null && action.equals(selections.getString(key));
                    }
                    selections.putInt(ControlActivity.FRAMEWORK_API, XposedBridge.getXposedVersion());
                    if (loadedModulePath != null) {
                        selections.putString(ControlActivity.MODULE_PATH, loadedModulePath);
                    }
                    selections.putInt(ControlActivity.INVALID_SCOPES, invalidScopeMask(app));
                    selections.putBoolean(ControlActivity.CUSTOM_THEME_ACTIVE,
                            ThemePreferences.isCustomThemeApplied(app));
                    pending.setResult(Activity.RESULT_OK,
                            accepted ? (change ? "已保存。从锁屏按钮向屏幕内侧滑动即可启动。" : status())
                                    : "未能保存锁屏快捷入口。",
                            selections);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    pending.setResult(Activity.RESULT_CANCELED, "锁屏快捷入口保存中断。", null);
                } catch (Throwable error) {
                    XposedBridge.log(error);
                    Bundle response = new Bundle();
                    response.putInt(ControlActivity.FRAMEWORK_API, XposedBridge.getXposedVersion());
                    if (loadedModulePath != null) {
                        response.putString(ControlActivity.MODULE_PATH, loadedModulePath);
                    }
                    response.putInt(ControlActivity.INVALID_SCOPES, invalidScopeMask(app));
                    response.putBoolean(ControlActivity.CUSTOM_THEME_ACTIVE,
                            ThemePreferences.isCustomThemeApplied(app));
                    pending.setResult(Activity.RESULT_CANCELED, "当前系统无法读取锁屏快捷入口。", response);
                } finally {
                    finishPendingOnce(pending, finished);
                }
            }, "NotificationGlass shortcuts").start();
            } catch (Throwable error) {
                XposedBridge.log(error);
                if (finished.compareAndSet(false, true)) {
                    pending.setResult(Activity.RESULT_CANCELED, "当前系统无法读取锁屏快捷入口。", null);
                    pending.finish();
                }
            }
        }

        private void respondToImportShortcuts(
                BroadcastReceiver.PendingResult pending, Intent intent, Context app, String status) {
            if (pending == null) {
                return;
            }
            AtomicBoolean finished = new AtomicBoolean(false);
            try {
            new Thread(() -> {
                Bundle extras = null;
                try {
                    boolean resetDefaults = intent.getBooleanExtra(ControlActivity.RESET_DEFAULTS, false);
                    String importStart = ConfigBackupPolicy.normalizeShortcutAction(
                            resetDefaults ? "flashlight"
                                    : intent.getStringExtra(ControlActivity.IMPORT_SHORTCUT_START),
                            LockScreenShortcuts.ACTIONS);
                    String importEnd = ConfigBackupPolicy.normalizeShortcutAction(
                            resetDefaults ? "camera"
                                    : intent.getStringExtra(ControlActivity.IMPORT_SHORTCUT_END),
                            LockScreenShortcuts.ACTIONS);
                    boolean wroteStart = false;
                    boolean wroteEnd = false;
                    if (resetDefaults || (systemUiModificationsEnabled() && ThemePreferences.readLockShortcuts(app))) {
                        if (!importStart.isEmpty()) {
                            try {
                                wroteStart = LockScreenShortcuts.writeSelection(loader, app, 0, importStart);
                            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                                XposedBridge.log(error);
                            }
                        }
                        if (!importEnd.isEmpty()) {
                            try {
                                wroteEnd = LockScreenShortcuts.writeSelection(loader, app, 1, importEnd);
                            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                                XposedBridge.log(error);
                            }
                        }
                    }
                    extras = LockScreenShortcuts.readSelection(loader, app);
                    // The stock store enqueues the write before its selection flow refreshes.
                    for (int retry = 0; retry < 5; retry++) {
                        boolean startReady = !wroteStart
                                || importStart.equals(extras.getString(ControlActivity.SHORTCUT_START_VALUE));
                        boolean endReady = !wroteEnd
                                || importEnd.equals(extras.getString(ControlActivity.SHORTCUT_END_VALUE));
                        if (startReady && endReady) {
                            break;
                        }
                        Thread.sleep(80);
                        extras = LockScreenShortcuts.readSelection(loader, app);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (Throwable error) {
                    XposedBridge.log(error);
                } finally {
                    if (finished.compareAndSet(false, true)) {
                        pending.setResult(Activity.RESULT_OK, status, extras);
                        pending.finish();
                    }
                }
            }, "NotificationGlass import shortcuts").start();
            } catch (Throwable error) {
                XposedBridge.log(error);
                if (finished.compareAndSet(false, true)) {
                    pending.setResult(Activity.RESULT_OK, status, null);
                    pending.finish();
                }
            }
        }

        private void respondToBuiltInThemeApply(
                BroadcastReceiver.PendingResult pending, Intent intent, Context app) {
            if (pending == null) {
                return;
            }
            AtomicBoolean finished = new AtomicBoolean(false);
            try {
            new Thread(() -> {
                Bundle response = new Bundle();
                try {
                    if (intent.hasExtra(ControlActivity.LOCK_SYSTEM_APPLY_GUARD)) {
                        Context prefContext = context != null ? context : app;
                        ThemePreferences.writeLockSystemApplyGuard(prefContext,
                                intent.getBooleanExtra(ControlActivity.LOCK_SYSTEM_APPLY_GUARD, false));
                    }
                    String themePath = intent.getStringExtra(ControlActivity.APPLY_BUILTIN_THEME_PATH);
                    boolean directStarted = false;
                    if (themePath != null && !themePath.isEmpty()) {
                        try {
                            Intent applyIntent = BuiltInThemeStore.buildDirectApplyIntent(themePath);
                            directStarted = app.startService(applyIntent) != null;
                        } catch (Throwable error) {
                            XposedBridge.log(error);
                            response.putString(ControlActivity.BUILTIN_THEME_ERROR,
                                    error.getClass().getSimpleName() + ": " + error.getMessage());
                        }
                    }
                    response.putBoolean(ControlActivity.BUILTIN_THEME_DIRECT_STARTED, directStarted);
                    response.putBoolean(ControlActivity.CUSTOM_THEME_ACTIVE,
                            ThemePreferences.isCustomThemeApplied(app));
                    pending.setResult(Activity.RESULT_OK,
                            directStarted ? "已调用系统主题应用服务" : "系统主题应用服务未响应，转由主题商店打开",
                            response);
                } catch (Throwable error) {
                    XposedBridge.log(error);
                    response.putBoolean(ControlActivity.BUILTIN_THEME_DIRECT_STARTED, false);
                    response.putString(ControlActivity.BUILTIN_THEME_ERROR,
                            error.getClass().getSimpleName() + ": " + error.getMessage());
                    pending.setResult(Activity.RESULT_CANCELED, "内置主题切换失败", response);
                } finally {
                    finishPendingOnce(pending, finished);
                }
            }, "NotificationGlass builtin theme").start();
            } catch (Throwable error) {
                XposedBridge.log(error);
                if (finished.compareAndSet(false, true)) {
                    Bundle response = new Bundle();
                    response.putBoolean(ControlActivity.BUILTIN_THEME_DIRECT_STARTED, false);
                    response.putString(ControlActivity.BUILTIN_THEME_ERROR,
                            error.getClass().getSimpleName() + ": " + error.getMessage());
                    pending.setResult(Activity.RESULT_CANCELED, "内置主题切换失败", response);
                    pending.finish();
                }
            }
        }

        private final SystemLockStyleBridge lockStyles = new SystemLockStyleBridge(
                lockGlass, this::systemUiModificationsEnabled);
        private final java.util.concurrent.ExecutorService styleWorker =
                java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "NG lock styles"));

        private Bundle callWallpaperProvider(Context app, String action, String arg, boolean warmed) {
            // A registered authority does not imply that ColorOS permits a background cold start.
            // Only inspect processes in our own Android user. After the foreground handshake,
            // skip this hint because ActivityManager's process list can lag behind onCreate.
            if (!warmed) {
                ActivityManager am = app.getSystemService(ActivityManager.class);
                List<ActivityManager.RunningAppProcessInfo> running = am == null ? null : am.getRunningAppProcesses();
                if (running != null && running.stream().noneMatch(p ->
                        WallpapersApplyGuard.PACKAGE.equals(p.processName)
                                && android.os.Process.myUserHandle().equals(android.os.UserHandle.getUserHandleForUid(p.uid)))) {
                    return null;
                }
            }
            int attempts = warmed ? 3 : 1;
            for (int i = 0; i < attempts; i++) {
                if (i > 0) android.os.SystemClock.sleep(120L * i);
                try (ContentProviderClient client = app.getContentResolver()
                        .acquireUnstableContentProviderClient(WallpapersApplyGuard.PROVIDER_AUTHORITY)) {
                    if (client != null) {
                        Bundle result = client.call(action, arg == null ? "" : arg, null);
                        if (result != null) return result;
                    }
                } catch (android.os.RemoteException | IllegalArgumentException unavailable) {
                    // Provider died or disappeared between the process check and acquisition.
                } catch (SecurityException denied) {
                    Bundle error = new Bundle();
                    error.putString("error", "系统界面无权访问当前用户的壁纸服务");
                    XposedBridge.log("NotificationGlass: wallpaper provider permission denied: " + denied);
                    return error;
                }
            }
            if (warmed) XposedBridge.log("NotificationGlass: wallpaper provider unavailable after foreground launch");
            return null;
        }

        private void respondToSystemLockStyle(BroadcastReceiver.PendingResult pending, Intent intent, Context app) {
            if (pending == null) {
                return;
            }
            AtomicBoolean finished = new AtomicBoolean(false);
            java.util.concurrent.Executor styleWorker = safeStyleExecutor(this.styleWorker, pending, finished);
            styleWorker.execute(() -> {
                try {
                    String action = intent.getStringExtra(ControlActivity.SYSTEM_LOCK_STYLE_ACTION);
                    String arg = intent.getStringExtra(ControlActivity.SYSTEM_LOCK_STYLE_ARG);
                    boolean list = WallpapersApplyGuard.METHOD_LIST_THEMES.equals(action);
                    boolean apply = WallpapersApplyGuard.METHOD_APPLY_LOCK_STYLE.equals(action);
                    boolean desktopWp = WallpapersApplyGuard.METHOD_GET_DESKTOP_WALLPAPER.equals(action);
                    if (!list && !apply && !desktopWp && !WallpapersApplyGuard.METHOD_GET_THUMB.equals(action)) {
                        pending.setResult(Activity.RESULT_CANCELED, "无效操作", null);
                        return;
                    }
                    Bundle reply = callWallpaperProvider(app, action, arg,
                            intent.getBooleanExtra(WallpapersApplyGuard.WARMUP, false));
                    if (reply == null) {
                        Bundle retry = new Bundle();
                        retry.putBoolean("warmup", true);
                        pending.setResult(Activity.RESULT_CANCELED, "壁纸服务未响应，请检查壁纸作用域", retry);
                        return;
                    }
                    String error = reply.getString("error");
                    if (error != null) {
                        pending.setResult(Activity.RESULT_CANCELED, error, null);
                    } else if (list) {
                        String themes = reply.getString("themes_json");
                        if (themes == null) throw new IllegalStateException("Missing themes");
                        reply.putInt("active_id", lockStyles.activeId(themes,
                                ThemePreferences.readSystemLockStyleId(app), reply.getInt("in_use_id", -1)));
                        pending.setResult(Activity.RESULT_OK, "已加载系统锁屏样式", reply);
                    } else if (apply) {
                        int id = reply.getInt("theme_id", -1);
                        if (id < 0 || !String.valueOf(id).equals(arg)) throw new IllegalStateException("Wrong theme");
                        lockStyles.apply(app, reply, lockPageBgSync.usesEngineForeground());
                        lockStyles.presetWallpaper(app);
                        lockPageBgSync.syncCustomPageViews();
                        lockBouncer.refresh();
                        boolean saved = ThemePreferences.writeSystemLockStyleId(app, id);
                        syncPanoramicAodNow(app, shouldEnablePanoramicAod(app),
                                lockPageBgSync.isCustomPageActive(), id);
                        pending.setResult(Activity.RESULT_OK, saved ? "已切换系统锁屏页面样式" : "样式已切换，编号保存失败", null);
                    } else if (desktopWp) {
                        byte[] jpeg = reply.getByteArray("desktop_wallpaper_jpeg");
                        if (jpeg == null || jpeg.length == 0) {
                            pending.setResult(Activity.RESULT_CANCELED, "该系统主题未包含可用的桌面壁纸", null);
                            return;
                        }
                        pending.setResult(Activity.RESULT_OK, "已提取主题桌面壁纸", reply);
                    } else {
                        byte[] bytes = reply.getByteArray("thumb_bytes");
                        if (bytes == null || bytes.length > 48 * 1024) throw new IllegalStateException("Invalid thumbnail");
                        pending.setResult(Activity.RESULT_OK, "", reply);
                    }
                } catch (Throwable error) {
                    XposedBridge.log(error);
                    pending.setResult(Activity.RESULT_CANCELED, "系统锁屏样式读取或应用确认失败", null);
                } finally {
                    finishPendingOnce(pending, finished);
                }
            });
        }

        private volatile int lastLockWallpaperAccent;
        private volatile int lastLockWallpaperVariant = -1;
        private volatile int lastLockWallpaperOrnament = -1;
        private boolean lastLockEngineActive;

        private void initializeWallpaper(Context app) {
            if (lockWallpaper != null) {
                return;
            }
            fingerprintTheme.attach(app);
            SurfaceOptions.migrate(app);
            lockWallpaper = new LockWallpaper(app, true);
            lockCustomPageBgSync = ThemePreferences.readLockCustomPageBgSync(app);
            lockStyles.attachWallpaper(app, lockWallpaper,
                    () -> systemUiModificationsEnabled() && lockPageBgSyncEnabled);
            lockBouncer.initialize(app);
            lastLockWallpaperAccent = lockWallpaper.accent();
            lastLockWallpaperVariant = lockWallpaper.bannerArtVariant();
            lastLockWallpaperOrnament = lockWallpaper.ornamentType();
            lastLockEngineActive = lockWallpaper.isThemedLockScreenActive();
            updateWallpaperColors();
            styleWorker.execute(() -> {
                if (systemUiModificationsEnabled()) {
                    lockStyles.syncClockWallpaperBitmap();
                    lockStyles.presetWallpaper(app);
                }
                lockBouncer.refresh();
            });
            lockWallpaper.onAccentChanged(() -> {
                int nextAccent = lockWallpaper.accent();
                boolean accentChanged = lastLockWallpaperAccent != 0 && nextAccent != lastLockWallpaperAccent;
                lastLockWallpaperAccent = nextAccent;
                int nextVariant = lockWallpaper.bannerArtVariant();
                int nextOrnament = lockWallpaper.ornamentType();
                boolean ornamentChanged = nextOrnament != lastLockWallpaperOrnament;
                lastLockWallpaperOrnament = nextOrnament;
                boolean active = lockWallpaper.isThemedLockScreenActive();
                boolean variantChanged = nextVariant != lastLockWallpaperVariant || active != lastLockEngineActive
                        || (active && lockWallpaper.clockWallpaperSource() == null);
                lastLockEngineActive = active;
                lastLockWallpaperVariant = nextVariant;
                refreshSystemUiScope();
                GlobalIconStyle.refreshCurrentProcess(app);
                lockBouncer.refresh();
                lockArtwork.refreshViews();
                if (accentChanged || variantChanged || ornamentChanged) {
                    lockPageBgSync.clearStyledWidgetCache();
                }
                lockPageBgSync.refreshViews();
                lockSignature.refresh();
                updateWallpaperColors();
                shutdownAppearance.refresh();
                volume.refresh();
                refreshOutline();
                lockGlass.refresh();
                refreshNightAppearance(false);
                if (accentChanged || variantChanged) {
                    styleWorker.execute(() -> {
                        if (!systemUiModificationsEnabled()) {
                            return;
                        }
                        if (accentChanged && nextAccent == lastLockWallpaperAccent) {
                            lockStyles.onLockWallpaperChanged(app, nextAccent);
                        }
                        if (nextVariant == lastLockWallpaperVariant) {
                            lockStyles.syncClockWallpaperBitmap();
                        }
                    });
                }
            });
            lockBouncer.refresh();
        }

        private void updateWallpaperColors() {
            backgrounds.setColors(lockWallpaper.accent(), lockWallpaper.tileBackdrop(),
                    lockWallpaper.usesChibiTilePalette(), lockWallpaper.ornamentType());
            syncFingerprintThemeState();
        }

        private int resolveActiveAccent() {
            Context app = context;
            if (app != null) {
                int resolved = LockWallpaper.resolveControlCenterAccent(app);
                if (resolved >= 0) {
                    return resolved & 0xffffff;
                }
            }
            LockWallpaper wp = lockWallpaper;
            if (wp != null) {
                int wpAccent = wp.accent();
                if (wpAccent >= 0) {
                    return wpAccent & 0xffffff;
                }
                if (wp.isThemedLockScreenActive()) {
                    int variant = wp.bannerArtVariant();
                    if (variant >= 0) {
                        if (variant == 3 && app != null) {
                            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(app);
                            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(app);
                            int portrait = wp.portraitVariant();
                            if (!chibiEnabled || (chibiFollow && (portrait == 1 || portrait == 2))) {
                                variant = portrait;
                            }
                        }
                        return LockWallpaper.clothesColor(variant) & 0xffffff;
                    }
                }
            }
            return -1;
        }

        private void syncFingerprintThemeState() {
            if (context == null) {
                return;
            }
            fingerprintTheme.setState(
                    systemUiModificationsEnabled(),
                    fingerprintThemeStyleEnabled,
                    fingerprintAccentFollowEnabled,
                    resolveActiveAccent());
        }

        private String handleControl(Intent intent) {
            boolean shortcutSaved = !intent.hasExtra(ControlActivity.LOCK_SHORTCUTS)
                    || ThemePreferences.writeLockShortcuts(context,
                            intent.getBooleanExtra(ControlActivity.LOCK_SHORTCUTS, false));
            if (intent.hasExtra(ControlActivity.LOCK_SHORTCUTS) && shortcutSaved) {
                refreshLockShortcuts();
            }
            boolean scopeSaved = !intent.hasExtra(ControlActivity.MODULE_SCOPES)
                    || ThemePreferences.writeScopes(context,
                            intent.getIntExtra(ControlActivity.MODULE_SCOPES, ThemePreferences.ALL_MODIFICATION_SCOPES));
            boolean bannerSaved = true;
            if (intent.hasExtra(ControlActivity.BANNER_SYNC)) {
                boolean next = intent.getBooleanExtra(ControlActivity.BANNER_SYNC, true);
                bannerSaved = ThemePreferences.writeBannerSync(context, next);
                if (bannerSaved && bannerSync != next) {
                    bannerSync = next;
                    refreshHeadsUp();
                    refreshOutline();
                }
            }
            boolean fluidCloudGlassSaved = true;
            if (intent.hasExtra(ControlActivity.FLUID_CLOUD_STYLE)) {
                int next = intent.getIntExtra(ControlActivity.FLUID_CLOUD_STYLE,
                        ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT);
                fluidCloudGlassSaved = ThemePreferences.writeFluidCloudStyle(context, next);
                if (fluidCloudGlassSaved) {
                    int applied = ThemePreferences.readFluidCloudStyle(context);
                    if (fluidCloudStyle != applied) {
                        fluidCloudStyle = applied;
                        lockGlass.refresh();
                        fluidCloud.refresh();
                        refreshOutline();
                        refreshHeadsUp();
                    }
                }
            } else if (intent.hasExtra(ControlActivity.FLUID_CLOUD_GLASS)) {
                boolean next = intent.getBooleanExtra(ControlActivity.FLUID_CLOUD_GLASS, false);
                fluidCloudGlassSaved = ThemePreferences.writeFluidCloudGlass(context, next);
                if (fluidCloudGlassSaved) {
                    int applied = ThemePreferences.readFluidCloudStyle(context);
                    if (fluidCloudStyle != applied) {
                        fluidCloudStyle = applied;
                        lockGlass.refresh();
                        fluidCloud.refresh();
                        refreshOutline();
                        refreshHeadsUp();
                    }
                }
            }
            boolean lockNotificationGlassSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_ISLAND_STYLE)) {
                int next = intent.getIntExtra(ControlActivity.LOCK_ISLAND_STYLE,
                        ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT);
                lockNotificationGlassSaved = ThemePreferences.writeLockIslandStyle(context, next);
                if (lockNotificationGlassSaved) {
                    int applied = ThemePreferences.readLockIslandStyle(context);
                    if (lockIslandStyle != applied) {
                        lockIslandStyle = applied;
                        lockGlass.refresh();
                        fluidCloud.refresh();
                        refreshOutline();
                        refreshHeadsUp();
                    }
                }
            } else if (intent.hasExtra(ControlActivity.LOCK_NOTIFICATION_GLASS)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_NOTIFICATION_GLASS, false);
                lockNotificationGlassSaved = ThemePreferences.writeLockNotificationGlass(context, next);
                if (lockNotificationGlassSaved) {
                    int applied = ThemePreferences.readLockIslandStyle(context);
                    if (lockIslandStyle != applied) {
                        lockIslandStyle = applied;
                        lockGlass.refresh();
                        fluidCloud.refresh();
                        refreshOutline();
                        refreshHeadsUp();
                    }
                }
            }
            boolean volumeSaved = true;
            if (intent.hasExtra(ControlActivity.VOLUME_STYLE)) {
                int next = intent.getIntExtra(ControlActivity.VOLUME_STYLE, ThemePreferences.VOLUME_STYLE_GRADIENT);
                volumeSaved = ThemePreferences.writeVolumeStyle(context, next);
                if (volumeSaved) {
                    volumeStyle = ThemePreferences.readVolumeStyle(context);
                    refreshVolumeStyle();
                }
            }
            boolean powerSaved = true;
            if (intent.hasExtra(ControlActivity.POWER_SLIDER_STYLE)) {
                int next = intent.getIntExtra(ControlActivity.POWER_SLIDER_STYLE, ThemePreferences.POWER_SLIDER_GLASS);
                powerSaved = ThemePreferences.writePowerSliderStyle(context, next);
                if (powerSaved) {
                    powerSliderStyle = ThemePreferences.readPowerSliderStyle(context);
                    shutdownAppearance.refresh();
                }
            }
            boolean qsCornerSaved = true;
            if (intent.hasExtra(ControlActivity.QS_CORNER_RADIUS)) {
                int next = intent.getIntExtra(ControlActivity.QS_CORNER_RADIUS, ThemePreferences.QS_CORNER_DEFAULT);
                qsCornerSaved = ThemePreferences.writeQsCornerRadius(context, next);
                if (qsCornerSaved) {
                    qsCornerRadiusDp = ThemePreferences.readQsCornerRadius(context);
                    syncControlCenterModifiers();
                    if (controlCenterTheme != null) {
                        try {
                            controlCenterTheme.rebind(context);
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                }
            }
            boolean followSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_FOLLOW)) {
                int next = intent.getIntExtra(ControlActivity.LOCK_FOLLOW, ThemePreferences.FOLLOW_ALL)
                        & ThemePreferences.FOLLOW_ALL;
                followSaved = ThemePreferences.writeLockFollow(context, next);
                if (followSaved && lockFollow != next) {
                    lockFollow = next;
                    refreshOutline();
                    refreshVolumeStyle();
                    lockPageBgSync.refreshViews();
                    GlobalIconStyle.refreshCurrentProcess(context);
                    syncFingerprintThemeState();
                }
            }
            boolean lockThemeChargingSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_THEME_CHARGING)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_THEME_CHARGING, true);
                lockThemeChargingSaved = ThemePreferences.writeLockThemeCharging(context, next);
                if (lockThemeChargingSaved) {
                    lockThemeChargingEnabled = next;
                    lockCharging.onThemeChargingStateChanged();
                    lockPageBgSync.notifyThemeChargingToggled(next);
                }
            }
            boolean chargingSaved = true;
            if (intent.hasExtra(ControlActivity.CHIBI_CHARGE)) {
                boolean next = intent.getBooleanExtra(ControlActivity.CHIBI_CHARGE, false);
                chargingSaved = ThemePreferences.writeChibiCharge(context, next);
                if (chargingSaved) {
                    chibiCharge = next;
                    lockCharging.onPhoneArtChanged();
                }
            }
            boolean charactersSaved = !intent.hasExtra(ControlActivity.CHARACTER_ART)
                    || applyCharacterArt(intent.getBooleanExtra(ControlActivity.CHARACTER_ART, true));
            boolean autoBrightnessDimSaved = true;
            if (intent.hasExtra(ControlActivity.AUTO_BRIGHTNESS_DIM)) {
                boolean next = intent.getBooleanExtra(ControlActivity.AUTO_BRIGHTNESS_DIM, false);
                autoBrightnessDimSaved = ThemePreferences.writeAutoBrightnessDim(context, next);
                if (autoBrightnessDimSaved) {
                    autoBrightnessDimEnabled = next;
                    syncControlCenterModifiers();
                    if (controlCenterTheme != null) {
                        try {
                            controlCenterTheme.refreshDecorations();
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                }
            }
            boolean muteVolumeDimSaved = true;
            if (intent.hasExtra(ControlActivity.MUTE_VOLUME_DIM)) {
                boolean next = intent.getBooleanExtra(ControlActivity.MUTE_VOLUME_DIM, false);
                muteVolumeDimSaved = ThemePreferences.writeMuteVolumeDim(context, next);
                if (muteVolumeDimSaved) {
                    muteVolumeDimEnabled = next;
                    syncControlCenterModifiers();
                    if (controlCenterTheme != null) {
                        try {
                            controlCenterTheme.refreshDecorations();
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                    volume.refresh();
                }
            }
            boolean largeTileGlowSaved = true;
            if (intent.hasExtra(ControlActivity.LARGE_TILE_GLOW)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LARGE_TILE_GLOW, false);
                largeTileGlowSaved = ThemePreferences.writeLargeTileGlow(context, next);
                if (largeTileGlowSaved) {
                    largeTileGlowEnabled = next;
                    syncControlCenterModifiers();
                    if (controlCenterTheme != null) {
                        try {
                            controlCenterTheme.refreshDecorations();
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                }
            }
            boolean tileLiquidGlassSaved = true;
            if (intent.hasExtra(ControlActivity.TILE_LIQUID_GLASS)) {
                boolean next = intent.getBooleanExtra(ControlActivity.TILE_LIQUID_GLASS, false);
                tileLiquidGlassSaved = ThemePreferences.writeTileLiquidGlass(context, next);
                if (tileLiquidGlassSaved) {
                    tileLiquidGlassEnabled = next;
                    syncControlCenterModifiers();
                    if (controlCenterTheme != null) {
                        try {
                            controlCenterTheme.refreshDecorations();
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                }
            }
            boolean sliderLiquidEffectSaved = true;
            if (intent.hasExtra(ControlActivity.SLIDER_LIQUID_EFFECT)) {
                boolean next = intent.getBooleanExtra(ControlActivity.SLIDER_LIQUID_EFFECT, false);
                sliderLiquidEffectSaved = ThemePreferences.writeSliderLiquidEffect(context, next);
                if (sliderLiquidEffectSaved) {
                    sliderLiquidEffectEnabled = next;
                    syncControlCenterModifiers();
                    if (controlCenterTheme != null) {
                        try {
                            controlCenterTheme.refreshDecorations();
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                            XposedBridge.log(error);
                        }
                    }
                }
            }
            boolean tileBlurStyleSaved = true;
            if (intent.hasExtra(ControlActivity.TILE_BLUR_STYLE)) {
                boolean next = intent.getBooleanExtra(ControlActivity.TILE_BLUR_STYLE, false);
                tileBlurStyleSaved = ThemePreferences.writeTileBlurStyle(context, next);
                if (tileBlurStyleSaved) {
                    tileBlurStyleEnabled = next;
                    try {
                        refreshPanelTint();
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                        XposedBridge.log(error);
                    }
                }
            }
            boolean phoneArtSaved = !intent.hasExtra(ControlActivity.PHONE_ART)
                    || applyPhoneArt(intent.getBooleanExtra(ControlActivity.PHONE_ART, true));
            boolean chibiWallpaperEnabledSaved = !intent.hasExtra(ControlActivity.CHIBI_WALLPAPER_ENABLED)
                    || applyChibiWallpaperEnabled(intent.getBooleanExtra(ControlActivity.CHIBI_WALLPAPER_ENABLED, true));
            boolean chibiWallpaperFollowSaved = !intent.hasExtra(ControlActivity.CHIBI_WALLPAPER_FOLLOW)
                    || applyChibiWallpaperFollow(intent.getBooleanExtra(ControlActivity.CHIBI_WALLPAPER_FOLLOW, false));
            boolean globalAdaptationSaved = !intent.hasExtra(ControlActivity.GLOBAL_ADAPTATION)
                    || ThemePreferences.writeGlobalAdaptation(context,
                            intent.getBooleanExtra(ControlActivity.GLOBAL_ADAPTATION, true));
            boolean disableFlagSecureSaved = !intent.hasExtra(ControlActivity.DISABLE_FLAG_SECURE)
                    || ThemePreferences.writeDisableFlagSecure(context,
                            intent.getBooleanExtra(ControlActivity.DISABLE_FLAG_SECURE, false));
            boolean disableScreenRecordProtectSaved = !intent.hasExtra(ControlActivity.DISABLE_SCREEN_RECORD_PROTECT)
                    || ThemePreferences.writeDisableScreenRecordProtect(context,
                            intent.getBooleanExtra(ControlActivity.DISABLE_SCREEN_RECORD_PROTECT, false));
            boolean fingerprintThemeSaved = true;
            if (intent.hasExtra(ControlActivity.FINGERPRINT_THEME_STYLE)) {
                boolean next = intent.getBooleanExtra(ControlActivity.FINGERPRINT_THEME_STYLE, true);
                fingerprintThemeSaved = ThemePreferences.writeFingerprintThemeStyle(context, next);
                if (fingerprintThemeSaved) {
                    fingerprintThemeEnabled = next;
                    fingerprintThemeStyleEnabled = next;
                    syncFingerprintThemeState();
                }
            } else if (intent.hasExtra(ControlActivity.FINGERPRINT_THEME)) {
                boolean next = intent.getBooleanExtra(ControlActivity.FINGERPRINT_THEME, true);
                fingerprintThemeSaved = ThemePreferences.writeFingerprintThemeStyle(context, next);
                if (fingerprintThemeSaved) {
                    fingerprintThemeEnabled = next;
                    fingerprintThemeStyleEnabled = next;
                    syncFingerprintThemeState();
                }
            }
            boolean fingerprintAccentFollowSaved = true;
            if (intent.hasExtra(ControlActivity.FINGERPRINT_ACCENT_FOLLOW)) {
                boolean next = intent.getBooleanExtra(ControlActivity.FINGERPRINT_ACCENT_FOLLOW, false);
                fingerprintAccentFollowSaved = ThemePreferences.writeFingerprintAccentFollow(context, next);
                if (fingerprintAccentFollowSaved) {
                    fingerprintAccentFollowEnabled = next;
                    syncFingerprintThemeState();
                }
            }
            boolean otaCardSaved = !intent.hasExtra(ControlActivity.OTA_CARD)
                    || ThemePreferences.writeOtaCard(context, intent.getBooleanExtra(ControlActivity.OTA_CARD, false));
            boolean browserHideSearchCardSaved = !intent.hasExtra(ControlActivity.BROWSER_HIDE_SEARCH_CARD)
                    || ThemePreferences.writeBrowserHideSearchCard(context,
                            intent.getBooleanExtra(ControlActivity.BROWSER_HIDE_SEARCH_CARD, false));
            boolean cardClockThemeGradientSaved = !intent.hasExtra(ControlActivity.CARD_CLOCK_THEME_GRADIENT)
                    || ThemePreferences.writeCardClockThemeGradient(context,
                            intent.getBooleanExtra(ControlActivity.CARD_CLOCK_THEME_GRADIENT, false));
            boolean iconSettingsChanged = false;
            boolean iconStyleSaved = true;
            if (intent.hasExtra(ControlActivity.ICON_STYLE)) {
                int nextIconStyle = intent.getIntExtra(ControlActivity.ICON_STYLE, ThemePreferences.ICON_STYLE_DEFAULT);
                iconStyleSaved = ThemePreferences.writeIconStyle(context, nextIconStyle);
                if (iconStyleSaved) {
                    iconStyleMode = ThemePreferences.readIconStyle(context);
                    iconSettingsChanged = true;
                }
            }
            boolean thirdPartyIconRadiusSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_RADIUS)) {
                int nextRadius = intent.getIntExtra(ControlActivity.THIRD_PARTY_ICON_RADIUS,
                        ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT);
                thirdPartyIconRadiusSaved = ThemePreferences.writeThirdPartyIconRadius(context, nextRadius);
                iconSettingsChanged |= thirdPartyIconRadiusSaved;
            }
            boolean thirdPartyIconCropSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_CROP)) {
                float nextCrop = intent.getFloatExtra(ControlActivity.THIRD_PARTY_ICON_CROP,
                        ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT);
                thirdPartyIconCropSaved = ThemePreferences.writeThirdPartyIconCrop(context, nextCrop);
                iconSettingsChanged |= thirdPartyIconCropSaved;
            }
            boolean thirdPartyIconScaleSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_SCALE)) {
                float nextScale = intent.getFloatExtra(ControlActivity.THIRD_PARTY_ICON_SCALE,
                        ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT);
                thirdPartyIconScaleSaved = ThemePreferences.writeThirdPartyIconScale(context, nextScale);
                iconSettingsChanged |= thirdPartyIconScaleSaved;
            }
            boolean thirdPartyIconRemoveBgSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_REMOVE_BG)) {
                boolean nextRemoveBg = intent.getBooleanExtra(ControlActivity.THIRD_PARTY_ICON_REMOVE_BG, false);
                thirdPartyIconRemoveBgSaved = ThemePreferences.writeThirdPartyIconRemoveBg(context, nextRemoveBg);
                iconSettingsChanged |= thirdPartyIconRemoveBgSaved;
            }
            if (intent.hasExtra(ControlActivity.ICON_RULES)) {
                boolean rulesSaved = ThemePreferences.writeIconRules(context,
                        intent.getStringExtra(ControlActivity.ICON_RULES));
                thirdPartyIconRemoveBgSaved &= rulesSaved;
                iconSettingsChanged |= rulesSaved;
            }
            boolean thirdPartyIconTintSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_TINT)) {
                int nextTint = intent.getIntExtra(ControlActivity.THIRD_PARTY_ICON_TINT,
                        ThemePreferences.THIRD_PARTY_ICON_TINT_OFF);
                thirdPartyIconTintSaved = ThemePreferences.writeThirdPartyIconTint(context, nextTint);
                iconSettingsChanged |= thirdPartyIconTintSaved;
            }
            boolean thirdPartyIconGlossSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_GLOSS_STRENGTH)) {
                int nextGloss = intent.getIntExtra(ControlActivity.THIRD_PARTY_ICON_GLOSS_STRENGTH,
                        ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT);
                thirdPartyIconGlossSaved = ThemePreferences.writeThirdPartyIconGlossStrength(context, nextGloss);
                iconSettingsChanged |= thirdPartyIconGlossSaved;
            }
            boolean thirdPartyIconGradientSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_GRADIENT_STRENGTH)) {
                int nextGrad = intent.getIntExtra(ControlActivity.THIRD_PARTY_ICON_GRADIENT_STRENGTH,
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT);
                thirdPartyIconGradientSaved = ThemePreferences.writeThirdPartyIconGradientStrength(context, nextGrad);
                iconSettingsChanged |= thirdPartyIconGradientSaved;
            }
            boolean thirdPartyIconHueSaved = true;
            if (intent.hasExtra(ControlActivity.THIRD_PARTY_ICON_GRADIENT_HUE)) {
                int nextHue = intent.getIntExtra(ControlActivity.THIRD_PARTY_ICON_GRADIENT_HUE,
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT);
                thirdPartyIconHueSaved = ThemePreferences.writeThirdPartyIconGradientHue(context, nextHue);
                iconSettingsChanged |= thirdPartyIconHueSaved;
            }
            if (iconSettingsChanged) {
                lockPageBgSync.refreshViews();
                GlobalIconStyle.refreshCurrentProcess(context);
            }
            boolean wallpaperEffectSaved = true;
            if (intent.hasExtra(ControlActivity.WALLPAPER_EFFECT)) {
                int nextEffect = intent.getIntExtra(ControlActivity.WALLPAPER_EFFECT,
                        ThemePreferences.WALLPAPER_EFFECT_DEFAULT);
                wallpaperEffectSaved = ThemePreferences.writeWallpaperEffect(context, nextEffect);
                if (wallpaperEffectSaved) {
                    wallpaperEffectMode = ThemePreferences.readWallpaperEffect(context);
                    lockPageBgSync.refreshViews();
                }
            }
            boolean wallpaperEffectEnabledSaved = true;
            if (intent.hasExtra(ControlActivity.WALLPAPER_EFFECT_ENABLED)) {
                boolean nextEnabled = intent.getBooleanExtra(ControlActivity.WALLPAPER_EFFECT_ENABLED, true);
                wallpaperEffectEnabledSaved = ThemePreferences.writeWallpaperEffectEnabled(context, nextEnabled);
                if (wallpaperEffectEnabledSaved) {
                    lockPageBgSync.setLockDynamicEnabled(nextEnabled);
                }
            }
            boolean pagePresetSaved = !intent.hasExtra(ControlActivity.PAGE_PRESET_WALLPAPER)
                    || ThemePreferences.writePagePresetWallpaper(context,
                            intent.getIntExtra(ControlActivity.PAGE_PRESET_WALLPAPER, 0));
            boolean pageCustomSaved = !intent.hasExtra(ControlActivity.PAGE_CUSTOM_WALLPAPER_ID)
                    || ThemePreferences.writePageCustomWallpaperId(context,
                            intent.getStringExtra(ControlActivity.PAGE_CUSTOM_WALLPAPER_ID));
            if ((intent.hasExtra(ControlActivity.PAGE_PRESET_WALLPAPER)
                    || intent.hasExtra(ControlActivity.PAGE_CUSTOM_WALLPAPER_ID))
                    && lockWallpaper != null) {
                lockWallpaper.refresh();
            }
            boolean desktopBgModeSaved = !intent.hasExtra(ControlActivity.DESKTOP_BG_MODE)
                    || ThemePreferences.writeDesktopBgMode(context,
                            intent.getIntExtra(ControlActivity.DESKTOP_BG_MODE, SurfaceOptions.DEFAULT));
            boolean desktopBgPresetSaved = !intent.hasExtra(ControlActivity.DESKTOP_BG_PRESET)
                    || ThemePreferences.writeDesktopBgPreset(context,
                            intent.getIntExtra(ControlActivity.DESKTOP_BG_PRESET, 0));
            boolean desktopBgCustomSaved = !intent.hasExtra(ControlActivity.DESKTOP_BG_CUSTOM_ID)
                    || ThemePreferences.writeDesktopBgCustomId(context,
                            intent.getStringExtra(ControlActivity.DESKTOP_BG_CUSTOM_ID));
            if (intent.hasExtra(ControlActivity.DESKTOP_BG_MODE)
                    || intent.hasExtra(ControlActivity.DESKTOP_BG_PRESET)
                    || intent.hasExtra(ControlActivity.DESKTOP_BG_CUSTOM_ID)) {
                lockBouncer.refreshDesktopImageEngine();
            }
            boolean lockPageBgSyncSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_PAGE_BG_SYNC)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_PAGE_BG_SYNC, true);
                lockPageBgSyncSaved = ThemePreferences.writeLockPageBgSync(context, next);
                if (lockPageBgSyncSaved) {
                    lockPageBgSyncEnabled = next;
                    lockCustomPageBgSync = next;
                    if (lockWallpaper != null) {
                        lockWallpaper.refresh();
                    }
                    styleWorker.execute(lockStyles::syncClockWallpaperBitmap);
                    lockPageBgSync.onSettingsChanged();
                    lockBouncer.refresh();
                    lockPageBgSync.refreshViews();
                    schedulePanoramicAodSync();
                }
            }
            boolean lockCardShiftSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_CARD_SHIFT)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_CARD_SHIFT, true);
                lockCardShiftSaved = ThemePreferences.writeLockCardShift(context, next);
                if (lockCardShiftSaved && lockCardShift != next) {
                    lockCardShift = next;
                    lockGlass.refresh();
                }
            }
            boolean lockBlankTapSwitchSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_BLANK_TAP_PAGES)) {
                int next = intent.getIntExtra(ControlActivity.LOCK_BLANK_TAP_PAGES,
                        ThemePreferences.LOCK_BLANK_TAP_ALL) & ThemePreferences.LOCK_BLANK_TAP_ALL;
                lockBlankTapSwitchSaved = ThemePreferences.writeLockBlankTapPages(context, next);
                if (lockBlankTapSwitchSaved) {
                    lockBlankTapPages = next;
                }
            } else if (intent.hasExtra(ControlActivity.LOCK_BLANK_TAP_SWITCH)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_BLANK_TAP_SWITCH, true);
                int mask = next ? ThemePreferences.LOCK_BLANK_TAP_ALL : 0;
                lockBlankTapSwitchSaved = ThemePreferences.writeLockBlankTapPages(context, mask);
                if (lockBlankTapSwitchSaved) {
                    lockBlankTapPages = mask;
                }
            }
            boolean lockHighRefreshRateSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_HIGH_REFRESH_RATE)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_HIGH_REFRESH_RATE, false);
                lockHighRefreshRateSaved = ThemePreferences.writeLockHighRefreshRate(context, next);
                if (lockHighRefreshRateSaved) {
                    lockHighRefreshRate = next;
                    lockPageBgSync.applyHighRefreshRate();
                }
            }
            boolean lockCyclicSwipeSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_CYCLIC_SWIPE)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_CYCLIC_SWIPE, true);
                lockCyclicSwipeSaved = ThemePreferences.writeLockCyclicSwipe(context, next);
                if (lockCyclicSwipeSaved) {
                    lockCyclicSwipe = next;
                    lockPageBgSync.onSettingsChanged();
                }
            }
            boolean lockCustomPageSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_CUSTOM_PAGE)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_CUSTOM_PAGE, true);
                lockCustomPageSaved = ThemePreferences.writeLockCustomPage(context, next);
                if (lockCustomPageSaved) {
                    lockCustomPage = next;
                    String rawOrder = ThemePreferences.readLockPageOrder(context);
                    if (next && !rawOrder.contains(String.valueOf(ThemePreferences.LOCK_PAGE_SYSTEM))) {
                        rawOrder = rawOrder + "," + ThemePreferences.LOCK_PAGE_SYSTEM;
                        ThemePreferences.writeLockPageOrder(context, rawOrder);
                    }
                    lockPageOrder = ThemePreferences.parseLockPageOrder(rawOrder, lockCustomPage);
                    lockPageBgSync.onSettingsChanged();
                    schedulePanoramicAodSync();
                }
            }
            boolean lockPanoramicAodSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_PANORAMIC_AOD)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_PANORAMIC_AOD, false);
                lockPanoramicAodSaved = ThemePreferences.writeLockPanoramicAod(context, next);
                if (lockPanoramicAodSaved) {
                    lockPanoramicAod = next;
                    lockPageBgSync.onSettingsChanged();
                    schedulePanoramicAodSync();
                }
            }
            boolean lockEntryAnimationSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_ENTRY_ANIMATION)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_ENTRY_ANIMATION, true);
                lockEntryAnimationSaved = ThemePreferences.writeLockEntryAnimation(context, next);
                if (lockEntryAnimationSaved) {
                    lockEntryAnimation = next;
                }
            }
            boolean lockWidgetStyleFollowSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_WIDGET_STYLE_FOLLOW)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_WIDGET_STYLE_FOLLOW, false);
                lockWidgetStyleFollowSaved = ThemePreferences.writeLockWidgetStyleFollow(context, next);
                if (lockWidgetStyleFollowSaved) {
                    lockWidgetStyleFollow = next;
                    if (!next) {
                        lockPageBgSync.clearStyledWidgetCache();
                    }
                    lockPageBgSync.refreshViews();
                }
            }
            boolean lockCustomPageBgSyncSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_CUSTOM_PAGE_BG_SYNC)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_CUSTOM_PAGE_BG_SYNC, true);
                lockCustomPageBgSyncSaved = ThemePreferences.writeLockPageBgSync(context, next);
                if (lockCustomPageBgSyncSaved) {
                    lockPageBgSyncEnabled = next;
                    lockCustomPageBgSync = next;
                    if (lockWallpaper != null) {
                        lockWallpaper.refresh();
                    }
                    styleWorker.execute(lockStyles::syncClockWallpaperBitmap);
                    lockPageBgSync.onSettingsChanged();
                    lockBouncer.refresh();
                    lockPageBgSync.refreshViews();
                    schedulePanoramicAodSync();
                }
            }
            boolean lockSystemApplyGuardSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_SYSTEM_APPLY_GUARD)) {
                boolean next = intent.getBooleanExtra(ControlActivity.LOCK_SYSTEM_APPLY_GUARD, true);
                lockSystemApplyGuardSaved = ThemePreferences.writeLockSystemApplyGuard(context, next);
            }
            if (intent.getBooleanExtra(ControlActivity.RESET_DEFAULTS, false)) {
                ThemePreferences.writeSystemLockStyleId(context, -1);
                clearLegacyGlobalSetting(context, "io.github.notificationglass.banner_lock_art");
                clearLegacyGlobalSetting(context, "io.github.notificationglass.lock_custom_aod");
            }
            boolean lockPageOrderSaved = true;
            if (intent.hasExtra(ControlActivity.LOCK_PAGE_ORDER)) {
                String next = intent.getStringExtra(ControlActivity.LOCK_PAGE_ORDER);
                lockPageOrderSaved = ThemePreferences.writeLockPageOrder(context, next);
                if (lockPageOrderSaved) {
                    lockPageOrder = ThemePreferences.parseLockPageOrder(
                            ThemePreferences.readLockPageOrder(context), lockCustomPage);
                    lockPageBgSync.onSettingsChanged();
                }
            }
            boolean appearanceSaved = !intent.hasExtra(ControlActivity.RENDER_OPTIONS)
                    || RenderOptions.write(context, intent.getStringExtra(ControlActivity.RENDER_OPTIONS));
            boolean surfacesSaved = !intent.hasExtra(ControlActivity.SURFACE_OPTIONS)
                    || SurfaceOptions.write(context, intent.getStringExtra(ControlActivity.SURFACE_OPTIONS));
            boolean materialSaved = !intent.hasExtra(ControlActivity.MATERIAL_PARAMS)
                    || MaterialParams.write(context, intent.getStringExtra(ControlActivity.MATERIAL_PARAMS));
            if (intent.hasExtra(ControlActivity.MATERIAL_PARAMS) && materialSaved) {
                MaterialParams updatedMaterial = MaterialParams.refresh(context);
                GlassDynamicLight.onMaterialParamsChanged(context, updatedMaterial);
                backgrounds.invalidateMaterialCaches();
                if (lockWallpaper != null) {
                    lockWallpaper.refresh();
                }
                refreshOutline();
                lockGlass.refresh();
                fluidCloud.refresh();
                shutdownAppearance.refresh();
                refreshVolumeStyle();
                try {
                    refreshShadeDetails();
                } catch (ReflectiveOperationException error) {
                    XposedBridge.log(error);
                }
                if (controlCenterTheme != null) {
                    try {
                        controlCenterTheme.refreshDecorations();
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                        XposedBridge.log(error);
                    }
                }
            }
            if (intent.hasExtra(ControlActivity.SURFACE_OPTIONS) && surfacesSaved) {
                if (lockWallpaper != null) {
                    lockWallpaper.refresh();
                }
                refreshOutline();
                fluidCloud.refresh();
                shutdownAppearance.refresh();
                volume.refresh();
                try {
                    refreshPanelTint();
                } catch (ReflectiveOperationException ignored) {
                }
                try {
                    refreshShadeDetails();
                } catch (ReflectiveOperationException error) {
                    XposedBridge.log(error);
                }
            }
            if (intent.hasExtra(ControlActivity.RENDER_OPTIONS) || intent.hasExtra(ControlActivity.MODULE_SCOPES)) {
                refreshSystemUiScope();
            }
            boolean wallpaperSaved = !intent.hasExtra(ControlActivity.LOCK_WALLPAPER)
                    || LockWallpaper.setOptions(context, intent.getIntExtra(
                            ControlActivity.LOCK_WALLPAPER, LockWallpaper.ALL));
            boolean hasOptions = intent.hasExtra(ControlActivity.QS_THEME)
                    && intent.hasExtra(ControlActivity.ONGOING_SNOWFLAKES);
            boolean optionsSaved = true;
            if (hasOptions) {
                boolean center = intent.getBooleanExtra(ControlActivity.QS_THEME, true);
                boolean gradient = intent.getBooleanExtra(ControlActivity.ONGOING_SNOWFLAKES, false);
                boolean hasDarkSolid = intent.hasExtra(ControlActivity.NOTIFICATION_DARK_SOLID);
                boolean darkSolid = intent.getBooleanExtra(ControlActivity.NOTIFICATION_DARK_SOLID,
                        notificationDarkSolid);
                boolean centerSaved = ThemePreferences.writeNotificationOption(context, ControlActivity.QS_THEME, center);
                boolean gradientSaved = ThemePreferences.writeNotificationOption(
                        context, ControlActivity.ONGOING_SNOWFLAKES, gradient);
                boolean darkSolidSaved = !hasDarkSolid || ThemePreferences.writeNotificationOption(
                        context, ControlActivity.NOTIFICATION_DARK_SOLID, darkSolid);
                if (centerSaved) {
                    themeInGlass = center;
                    syncFingerprintThemeState();
                }
                if (gradientSaved) {
                    ongoingGradient = gradient;
                }
                if (hasDarkSolid && darkSolidSaved) {
                    notificationDarkSolid = darkSolid;
                }
                optionsSaved = centerSaved && gradientSaved && darkSolidSaved;
            }
            boolean nightChanged = false;
            boolean nightSaved = true;
            if (intent.hasExtra(ControlActivity.DARK_THEME)) {
                boolean enabled = intent.getBooleanExtra(ControlActivity.DARK_THEME, false);
                nightSaved = ThemePreferences.write(context, enabled);
                if (nightSaved) {
                    nightChanged = enabled != darkTheme;
                    darkTheme = enabled;
                    backgrounds.setFollowNightMode(enabled);
                }
            }
            String choice = intent.getStringExtra(ControlActivity.STYLE);
            boolean nightRefreshed = !nightChanged || refreshNightAppearance(false);
            String result;
            if (choice != null || intent.hasExtra(ControlActivity.MODULE_ENABLED)) {
                Style requested = moduleOptions.style();
                try {
                    if (choice != null) {
                        requested = Style.valueOf(choice);
                    }
                } catch (IllegalArgumentException error) {
                    return "无法识别该样式。";
                }
                result = setModuleOptions(new ThemePreferences.ModuleOptions(
                        intent.getBooleanExtra(ControlActivity.MODULE_ENABLED, moduleOptions.enabled()), requested));
            } else {
                result = hasOptions ? applyOptions() : status();
            }
            if (!wallpaperSaved) {
                result += "。未能保存锁屏壁纸跟随选项。";
            }
            if (!followSaved) {
                result += "。未能保存跟随锁屏主页选项。";
            }
            if (!bannerSaved) {
                result += "。未能保存横幅样式。";
            }
            if (!fluidCloudGlassSaved) {
                result += "。未能保存流体云样式。";
            }
            if (!lockNotificationGlassSaved) {
                result += "。未能保存锁屏岛与卡片样式。";
            }
            if (!volumeSaved) {
                result += "。未能保存侧边音量条样式。";
            }
            if (!powerSaved) {
                result += "。未能保存电源滑块样式。";
            }
            if (!chargingSaved || !lockThemeChargingSaved) {
                result += "。未能保存充电动画设置。";
            }
            if (!charactersSaved) {
                result += "。未能保存立绘图装饰选项。";
            }
            if (!phoneArtSaved) {
                result += "。未能保存手机图案显示设置。";
            }
            if (!chibiWallpaperEnabledSaved) {
                result += "。未能保存 Q 版壁纸开关设置。";
            }
            if (!chibiWallpaperFollowSaved) {
                result += "。未能保存 Q 版壁纸跟随设置。";
            }
            if (!globalAdaptationSaved) {
                result += "。未能保存全局适配设置。";
            }
            if (!disableFlagSecureSaved) {
                result += "。未能保存屏蔽截屏保护设置。";
            }
            if (!disableScreenRecordProtectSaved) {
                result += "。未能保存屏蔽录屏保护设置。";
            }
            if (!fingerprintThemeSaved || !fingerprintAccentFollowSaved) {
                result += "。未能保存屏下指纹主题设置。";
            }
            if (!otaCardSaved) {
                result += "。未能保存主题 OTA 卡片设置。";
            }
            if (!browserHideSearchCardSaved) {
                result += "。未能保存浏览器搜索卡片隐藏设置。";
            }
            if (!cardClockThemeGradientSaved) {
                result += "。未能保存卡片时钟主题色渐变设置。";
            }
            if (!iconStyleSaved) {
                result += "。未能保存全局图标样式设置。";
            }
            if (!thirdPartyIconRadiusSaved) {
                result += "。未能保存第三方图标显示半径设置。";
            }
            if (!thirdPartyIconCropSaved) {
                result += "。未能保存第三方图标裁剪比例设置。";
            }
            if (!thirdPartyIconScaleSaved) {
                result += "。未能保存第三方图标缩放比例设置。";
            }
            if (!thirdPartyIconRemoveBgSaved) {
                result += "。未能保存第三方图标去底设置。";
            }
            if (!thirdPartyIconTintSaved) {
                result += "。未能保存第三方图标统一配色设置。";
            }
            if (!thirdPartyIconGlossSaved || !thirdPartyIconGradientSaved || !thirdPartyIconHueSaved) {
                result += "。未能保存第三方图标高光与渐变参数。";
            }
            if (!wallpaperEffectSaved) {
                result += "。未能保存壁纸特效设置。";
            }
            if (!wallpaperEffectEnabledSaved) {
                result += "。未能保存壁纸特效开关。";
            }
            if (!pagePresetSaved || !pageCustomSaved) {
                result += "。未能保存全局背景壁纸设置。";
            }
            if (!desktopBgModeSaved || !desktopBgPresetSaved || !desktopBgCustomSaved) {
                result += "。未能保存桌面背景设置。";
            }
            if (!lockPageBgSyncSaved) {
                result += "。未能保存锁屏页面背景同步设置。";
            }
            if (!lockCardShiftSaved) {
                result += "。未能保存锁屏卡片下移设置。";
            }
            if (!lockBlankTapSwitchSaved) {
                result += "。未能保存锁屏空白切换设置。";
            }
            if (!lockHighRefreshRateSaved) {
                result += "。未能保存锁屏高刷设置。";
            }
            if (!qsCornerSaved) {
                result += "。未能保存控制中心圆角设置。";
            }
            if (!autoBrightnessDimSaved || !muteVolumeDimSaved) {
                result += "。未能保存控制中心滑块变暗设置。";
            }
            if (!largeTileGlowSaved || !tileLiquidGlassSaved || !sliderLiquidEffectSaved || !tileBlurStyleSaved) {
                result += "。未能保存控制中心磁贴特效设置。";
            }
            if (!lockCyclicSwipeSaved) {
                result += "。未能保存锁屏循环滑动设置。";
            }
            if (!lockCustomPageSaved) {
                result += "。未能保存系统锁屏页面设置。";
            }
            if (!lockPanoramicAodSaved) {
                result += "。未能保存全景息屏样式设置。";
            }
            if (!lockEntryAnimationSaved) {
                result += "。未能保存主题锁屏进入动画设置。";
            }
            if (!lockWidgetStyleFollowSaved) {
                result += "。未能保存主题锁屏页面部件样式跟随设置。";
            }
            if (!lockCustomPageBgSyncSaved) {
                result += "。未能保存系统锁屏背景同步设置。";
            }
            if (!lockSystemApplyGuardSaved) {
                result += "。未能保存系统主题仅保存不应用设置。";
            }
            if (!lockPageOrderSaved) {
                result += "。未能保存锁屏页面顺序设置。";
            }
            if (!appearanceSaved) {
                result += "。未能保存外观选项。";
            } else if (intent.hasExtra(ControlActivity.RENDER_OPTIONS)) {
                if (lockWallpaper != null) {
                    lockWallpaper.refresh();
                }
                lockPageBgSync.refreshViews();
                GlobalIconStyle.refreshCurrentProcess(context);
                syncFingerprintThemeState();
                refreshOutline();
                shutdownAppearance.refresh();
            }
            if (!surfacesSaved) {
                result += "。未能保存卡片或页面背景。";
            }
            if (!optionsSaved) {
                result += "。未能保存通知与控制中心选项。";
            }
            if (!shortcutSaved) {
                result += "。未能保存锁屏快捷入口设置。";
            }
            if (!scopeSaved) {
                result += "。未能保存作用域设置。";
            }
            if (!nightRefreshed) {
                result += "。深色背景未能立即刷新。";
            }
            applyWhenShadeReady();
            return nightSaved ? result : result + "。未能保存应用的主题背景跟随选项。";
        }

        private String setModuleOptions(ThemePreferences.ModuleOptions requested) {
            if (!ThemePreferences.writeModule(context, requested)) {
                return status() + "。未能保存模块开关或通知样式。";
            }
            moduleOptions = requested;
            return applyModuleState();
        }

        private void refreshSystemUiScope() {
            boolean allowed = ThemePreferences.packageEnabled(context, RenderOptions.read(context),
                    ControlActivity.SYSTEM_UI);
            if (allowed != systemUiScopeEnabled || artworkEnabled != systemUiModificationsEnabled()) {
                systemUiScopeEnabled = allowed;
                applyModuleState();
            }
        }

        private void refreshLockShortcuts() {
            lockShortcuts.setEnabled(systemUiModificationsEnabled() && ThemePreferences.readLockShortcuts(context));
        }

        private String applyModuleState() {
            if (!systemUiModificationsEnabled()) {
                SnowLockWindow.releaseWindows();
            }
            awaitingShade = false;
            boolean enabled = systemUiModificationsEnabled();
            GlassDynamicLight.setModulePaused(!enabled);
            artworkEnabled = enabled;
            lockPageBgSync.updateAssetState(enabled);
            lockCharging.setArtworkEnabled(enabled);
            backgrounds.setModuleEnabled(enabled);
            syncControlCenterModifiers();
            lockStyles.refreshWidgets();
            if (lockWallpaper != null) {
                lockWallpaper.refresh();
                updateWallpaperColors();
            }
            lockPageBgSync.refreshViews();
            GlobalIconStyle.refreshCurrentProcess(context);
            syncFingerprintThemeState();
            lockCharging.onThemeChargingStateChanged();
            lockCharging.onPhoneArtChanged();
            refreshLockShortcuts();
            lockBouncer.refresh();
            lockPageBgSync.onSettingsChanged();
            schedulePanoramicAodSync();
            lockArtwork.refreshViews();
            lockSignature.refresh();
            refreshVolumeStyle();
            shutdownAppearance.refresh();
            if (!enabled) {
                boolean restored = restoreShadeAndSurfaces();
                lockBouncer.releaseCachedFrame();
                if (lockWallpaper != null) lockWallpaper.releaseArtwork();
                backgrounds.releaseArtwork();
                decoration.releaseArtwork();
                sideGestureAppearance.releaseArtwork();
                fingerprintTheme.releaseArtwork();
                return restored ? status() : "模块修改已关闭，部分系统材质需重新加载。";
            }
            Style requested = moduleOptions.style();
            if (requested == Style.OFF) {
                boolean restored = restoreShadeAndSurfaces();
                return restored ? status() : "通知样式已设为保持原样，部分系统材质需重新加载。";
            }
            MaterialInputs inputs = latestInputs;
            boolean programmatic = isProgrammaticStyle(requested);
            if (!canApplyStyle(requested, context)
                    || (!programmatic && (inputs == null || !isSupportedShade(inputs.blur(), requested)))) {
                awaitingShade = true;
                applyWhenShadeReady();
                return status();
            }
            return selectStyle(requested);
        }

        private boolean restoreShadeAndSurfaces() {
            boolean restored = restore(latestInputs);
            try {
                refreshPanelTintTheme();
                refreshOutline();
                refreshControlCenter(false);
                refreshShadeDetails();
                refreshHeadsUp();
                lockGlass.refresh();
                fluidCloud.refresh();
                if (controlCenterTheme != null) {
                    controlCenterTheme.rebind(context);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
                restored = false;
            }
            return restored;
        }

        private static void clearLegacyGlobalSetting(Context app, String key) {
            try {
                Settings.Global.putString(app.getContentResolver(), key, null);
            } catch (RuntimeException ignored) {
            }
        }

        private boolean isLockChargingSuppressedForSleep() {
            return lockPageBgSync.isSuppressedForSleep();
        }

        private void onLockCustomPageStateChanged() {
            lockBouncer.refreshLockImageEngine();
            schedulePanoramicAodSync();
        }

        private void registerSystemAodObserver(Context app) {
            try {
                ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange, Uri uri) {
                        lockPageBgSync.onSettingsChanged();
                        schedulePanoramicAodSync();
                    }
                };
                for (Uri uri : new Uri[]{
                        ThemePreferences.systemAodSwitchUri(),
                        ThemePreferences.systemAodEnableUri(),
                        ThemePreferences.systemDozeEnabledUri()}) {
                    if (uri != null) {
                        app.getContentResolver().registerContentObserver(uri, false, observer);
                    }
                }
            } catch (RuntimeException error) {
                XposedBridge.log(error);
            }
        }

        private boolean shouldEnablePanoramicAod(Context app) {
            return app != null
                    && systemUiModificationsEnabled()
                    && lockPanoramicAod
                    && ThemePreferences.isSystemAodEnabled(app);
        }

        private void schedulePanoramicAodSync() {
            Context app = context;
            if (app == null) {
                return;
            }
            boolean enablePanoramic = shouldEnablePanoramicAod(app);
            boolean onSystemPage = lockPageBgSync.isCustomPageActive();
            styleWorker.execute(() -> syncPanoramicAodNow(app, enablePanoramic, onSystemPage, -1));
        }

        private void syncPanoramicAodNow(Context app, boolean enablePanoramic,
                boolean onSystemLockPage, int requestedThemeId) {
            if (app == null) {
                return;
            }
            int themeId = requestedThemeId >= 0
                    ? requestedThemeId
                    : ThemePreferences.readSystemLockStyleId(app);
            lockStyles.syncPanoramicAod(app, enablePanoramic, onSystemLockPage, themeId);
        }

        private void applyWhenShadeReady() {
            Context app = context;
            ThemePreferences.ModuleOptions options = moduleOptions;
            MaterialInputs inputs = latestInputs;
            if (!awaitingShade || app == null
                    || !Style.canAutoApplyShade(options.style(), materialHooksInstalled, inputs != null, true)
                    || !shadeApplyPosted.compareAndSet(false, true)) {
                return;
            }
            app.getMainExecutor().execute(() -> {
                shadeApplyPosted.set(false);
                MaterialInputs current = latestInputs;
                ThemePreferences.ModuleOptions requested = moduleOptions;
                boolean shadeReady = Style.canAutoApplyShade(requested.style(), materialHooksInstalled,
                        current != null, current != null && isSupportedShade(current.blur(), requested.style()));
                if (awaitingShade && systemUiModificationsEnabled() && shadeReady
                        && canApplyStyle(requested.style(), app)) {
                    awaitingShade = false;
                    selectStyle(requested.style());
                }
            });
        }

        private boolean controlCenterModifiersEnabled() {
            return systemUiModificationsEnabled() && (activeStyle == Style.OFF || themeInGlass);
        }

        private void syncControlCenterModifiers() {
            boolean allowed = controlCenterModifiersEnabled();
            decoration.setEnabled(allowed && characterArtEnabled);
            backgrounds.setAutoBrightnessDim(allowed && autoBrightnessDimEnabled);
            backgrounds.setMuteVolumeDim(allowed && muteVolumeDimEnabled);
            backgrounds.setLargeTileGlow(allowed && largeTileGlowEnabled);
            backgrounds.setTileLiquidGlass(allowed && tileLiquidGlassEnabled);
            backgrounds.setSliderLiquidEffect(allowed && sliderLiquidEffectEnabled);
            backgrounds.setCornerRadiusDp(allowed ? qsCornerRadiusDp : 0);
        }

        private boolean applyCharacterArt(boolean enabled) {
            if (!ThemePreferences.writeCharacterArt(context, enabled)) {
                return false;
            }
            characterArtEnabled = enabled;
            syncControlCenterModifiers();
            refreshOutline();
            refreshVolumeStyle();
            if (systemUiModificationsEnabled() && controlCenterTheme != null) {
                try {
                    controlCenterTheme.refreshDecorations();
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                }
            }
            return true;
        }

        private boolean applyPhoneArt(boolean enabled) {
            if (!ThemePreferences.writePhoneArt(context, enabled)) {
                return false;
            }
            phoneArtEnabled = enabled;
            lockPageBgSync.updateAssetState(systemUiModificationsEnabled());
            decoration.setPhoneArt(enabled);
            lockCharging.onPhoneArtChanged();
            lockPageBgSync.clearMusicDiscCache();
            lockPageBgSync.refreshViews();
            if (lockWallpaper != null) {
                lockWallpaper.refresh();
            }
            refreshOutline();
            refreshVolumeStyle();
            if (systemUiModificationsEnabled() && controlCenterTheme != null) {
                try {
                    controlCenterTheme.refreshDecorations();
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                }
            }
            try {
                refreshPanelTint();
            } catch (ReflectiveOperationException ignored) {
            }
            return true;
        }

        private boolean applyChibiWallpaperEnabled(boolean enabled) {
            if (!ThemePreferences.writeChibiWallpaperEnabled(context, enabled)) {
                return false;
            }
            if (lockWallpaper != null) {
                lockWallpaper.refresh();
            }
            refreshOutline();
            refreshVolumeStyle();
            try {
                refreshPanelTint();
            } catch (ReflectiveOperationException ignored) {
            }
            return true;
        }

        private boolean applyChibiWallpaperFollow(boolean enabled) {
            if (!ThemePreferences.writeChibiWallpaperFollow(context, enabled)) {
                return false;
            }
            if (lockWallpaper != null) {
                lockWallpaper.refresh();
            }
            lockPageBgSync.clearMusicDiscCache();
            lockPageBgSync.refreshViews();
            refreshOutline();
            refreshVolumeStyle();
            try {
                refreshPanelTint();
            } catch (ReflectiveOperationException ignored) {
            }
            return true;
        }

        private void restartPackageAsync(String packageName) {
            new Thread(() -> {
                try {
                    Object service = exact(android.app.ActivityManager.class, "getService").invoke(null);
                    exact(service.getClass(), "stopAppForUser", String.class, int.class)
                            .invoke(service, packageName, 0);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                }
            }, "NotificationGlassRestart-" + packageName).start();
        }

        private String applyOptions() {
            syncControlCenterModifiers();
            if (activeStyle != Style.OFF) {
                refreshOutline();
                refreshVolumeStyle();
                try {
                    refreshPanelTint();
                } catch (ReflectiveOperationException ignored) {
                }
                if (!refreshControlCenter(!themeInGlass)) {
                    return status() + "。" + ControlActivity.QS_SWITCH_FAILED
                            + (controlCenterTheme == null ? "，主题组件未安装。" : "。");
                }
            }
            return status();
        }

        private void onSystemUiModeChanged(int mode) {
            Context app = context;
            if (app == null) {
                return;
            }
            boolean nightChanged = backgrounds.updateNightMode(mode);
            if (nightChanged && lockWallpaper != null) {
                lockWallpaper.refresh();
                updateWallpaperColors();
            }
            boolean themeChanged = backgrounds.isApplied() != systemUiModificationsEnabled();
            if ((!nightChanged && !themeChanged) || nightRefreshPosted) {
                return;
            }
            nightRefreshPosted = true;
            app.getMainExecutor().execute(() -> {
                nightRefreshPosted = false;
                if (backgrounds.isApplied() != systemUiModificationsEnabled()) {
                    applyModuleState();
                } else {
                    refreshNightAppearance(true);
                    applyWhenShadeReady();
                }
            });
        }

        private boolean refreshNightAppearance(boolean configurationChanged) {
            if (!systemUiModificationsEnabled()) {
                refreshVolumeStyle();
                return true;
            }
            boolean night = backgrounds.currentNight(context.getResources());
            boolean controlCenterReady = true;
            if (controlCenterTheme != null) {
                try {
                    controlCenterTheme.rebind(context);
                    if (configurationChanged) {
                        XposedBridge.log("NotificationGlass: control center refreshed for "
                                + (night ? "night" : "day"));
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                    controlCenterReady = false;
                }
            }
            try {
                if (activeStyle != Style.OFF) {
                    MaterialInputs inputs = latestInputs;
                    if (inputs != null && Boolean.valueOf(night).equals(inputs.blur()[2])) {
                        boolean enabled = isSupportedShade(inputs.blur(), activeStyle) && canApplyStyle(activeStyle, context);
                        if (activeStyle == Style.GLASS) {
                            recalculate(blurUpdate, inputs.blur(), 3, enabled);
                        }
                        recalculate(colorUpdate, inputs.color(), 4, enabled);
                    }
                    if (darkTheme || night || configurationChanged) {
                        refreshPanelTintTheme();
                    }
                    refreshOutline();
                    refreshRowBlur();
                    refreshShadeDetails();
                    refreshHeadsUp();
                }
                lockGlass.refresh();
                fluidCloud.refresh();
                shutdownAppearance.refresh();
                refreshVolumeStyle();
                return controlCenterReady;
            } catch (Throwable error) {
                XposedBridge.log(error);
                return false;
            }
        }

        private boolean refreshControlCenter(boolean stock) {
            return controlCenterTheme != null && controlCenterTheme.refresh(context, stock);
        }

        private String status() {
            if (!moduleOptions.enabled()) {
                return pendingRestore == Style.OFF ? "模块修改已关闭。"
                        : "模块修改已关闭，系统材质尚未完全恢复。";
            }
            if (!systemUiScopeEnabled) {
                return "系统界面的模块修改已在作用域自定义中关闭。";
            }
            if (activeStyle != Style.OFF) {
                return "当前样式：" + activeStyle.label;
            }
            if (moduleOptions.style() == Style.OFF) {
                return "当前样式：" + Style.OFF.label;
            }
            return "模块修改已启用，通知中心样式尚未应用。";
        }

        private String selectStyle(Style requested) {
            MaterialInputs inputs = latestInputs;
            boolean programmatic = isProgrammaticStyle(requested);
            if (!canApplyStyle(requested, context)
                    || (!programmatic && (inputs == null || !isSupportedShade(inputs.blur(), requested)))) {
                return "未切换。请确认当前主题，深色模式下请先启用主题背景跟随。";
            }
            if (requested == activeStyle) {
                return applyOptions();
            }
            if (!restore(inputs)) {
                return "无法立即恢复上一种样式，请重启手机。";
            }
            activeStyle = requested;
            pendingRestore = requested;
            syncControlCenterModifiers();
            try {
                if (isDarkTheme(context)) {
                    refreshPanelTintTheme();
                }
                if (requested == Style.GLASS) {
                    refreshPanelTint();
                    recalculate(blurUpdate, inputs.blur(), 3, true);
                } else if (programmatic && !themeInGlass) {
                    refreshPanelTint();
                }
                if (programmatic) {
                    if (inputs != null) {
                        try {
                            recalculate(colorUpdate, inputs.color(), 4, true);
                        } catch (Throwable ignored) {
                        }
                    }
                    refreshOutline();
                    refreshShadeDetails();
                    refreshHeadsUp();
                    lockGlass.refresh();
                    refreshVolumeStyle();
                    if (controlCenterTheme != null && backgrounds.isApplied() && themeInGlass) {
                        controlCenterTheme.rebind(context);
                    }
                    XposedBridge.log("NotificationGlass: enabled " + requested.name());
                    String result = applyOptions();
                    return result.equals(status()) ? result + "。请再次展开面板查看。" : result;
                }
                recalculate(colorUpdate, inputs.color(), 4, true);
                if (verifyModes(inputs.blur(), requested)
                        && (requested != Style.GLASS || rowBlur == null || rowBlur.refreshAndVerify())) {
                    refreshOutline();
                    refreshShadeDetails();
                    refreshHeadsUp();
                    lockGlass.refresh();
                    refreshVolumeStyle();
                    if (controlCenterTheme != null && backgrounds.isApplied()
                            && themeInGlass) {
                        controlCenterTheme.rebind(context);
                    }
                    XposedBridge.log("NotificationGlass: enabled " + requested.name());
                    String result = applyOptions();
                    return result.equals(status()) ? result + "。请再次展开面板查看。" : result;
                }
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
            return restore(latestInputs)
                    ? "没有检测到预期的卡片状态，已恢复。保留一条普通通知后重试。"
                    : "已停用接入，无法立即恢复系统材质，请重启手机。";
        }

        private boolean restore(MaterialInputs inputs) {
            Style previous = pendingRestore;
            activeStyle = Style.OFF;
            syncControlCenterModifiers();
            if (previous == Style.OFF) {
                return true;
            }
            boolean materialsRestored = isProgrammaticStyle(previous);
            try {
                if (inputs != null) {
                    if (previous == Style.GLASS) {
                        recalculate(blurUpdate, inputs.blur(), 3, false);
                    }
                    recalculate(colorUpdate, inputs.color(), 4, false);
                    materialsRestored = true;
                }
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
            try {
                if (previous == Style.GLASS && rowBlur != null) {
                    refreshRowBlur();
                    rowBlur.trackClearAllProxy(null);
                }
                refreshPanelTintTheme();
                refreshOutline();
                refreshControlCenter(false);
                refreshShadeDetails();
                refreshHeadsUp();
                lockGlass.refresh();
                fluidCloud.refresh();
                refreshVolumeStyle();
                if (controlCenterTheme != null) {
                    controlCenterTheme.rebind(context);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
                return false;
            }
            if (materialsRestored) {
                pendingRestore = Style.OFF;
                XposedBridge.log("NotificationGlass: disabled " + previous.name());
            }
            return materialsRestored;
        }

        private boolean verifyModes(Object[] inputs, Style requested) throws ReflectiveOperationException {
            if (inputs == null || flowValue == null || blurMode == null || colorMode == null) {
                return false;
            }
            Object controller = inputs[0];
            Object blur = flowValue.invoke(blurMode.invoke(controller));
            Object color = flowValue.invoke(colorMode.invoke(controller));
            if (blur instanceof Enum<?> blurValue && color instanceof Enum<?> colorValue) {
                XposedBridge.log("NotificationGlass: blur=" + blurValue.name()
                        + " color=" + colorValue.name());
                boolean night = Boolean.TRUE.equals(inputs[2]);
                String suffix = night ? "_DARK" : "_LIGHT";
                String expected = (requested == Style.GLASS ? "SHADE" : "NO_BLUR") + suffix;
                boolean customSurface = requested == Style.COLOR || requested == Style.LIQUID_GLASS
                        || requested == Style.FLAT_GLASS;
                boolean matchingBlur = expected.equals(blurValue.name())
                        || (requested != Style.GLASS && (night || customSurface && !isSupportedTheme(context))
                            && ("SHADE" + suffix).equals(blurValue.name()));
                return matchingBlur && "MATERIAL".equals(colorValue.name());
            }
            return false;
        }

        private void recalculate(Method method, Object[] snapshot, int disabledIndex, boolean useGlass)
                throws Throwable {
            if (method == null || snapshot == null) {
                return;
            }
            Object[] args = snapshot.clone();
            if (useGlass) {
                args[disabledIndex] = false;
                notificationCall.set(true);
            }
            try {
                XposedBridge.invokeOriginalMethod(method, null, args);
            } finally {
                if (useGlass) {
                    notificationCall.remove();
                }
            }
        }

        private boolean canApplyStyle(Style style, Context candidate) {
            return switch (style) {
                case GLASS -> canUseGlass(candidate);
                case COLOR, LIQUID_GLASS, FLAT_GLASS -> candidate != null && systemUiModificationsEnabled();
                case OFF -> false;
            };
        }

        private Style currentBannerStyle() {
            // HeadsUpLayout is shared by keyguard and the unlocked status bar.
            Style style = activeStyle;
            return bannerSync && canApplyStyle(style, context) ? style : Style.OFF;
        }

        private int currentBannerArt() {
            return decoration.enabled() && systemUiModificationsEnabled() && lockWallpaper != null
                    ? lockWallpaper.bannerArtVariant() : -1;
        }

        private int chargingArtVariant() {
            if (!systemUiModificationsEnabled() || !hasThemedLockWallpaper()) {
                return -1;
            }
            return lockWallpaper.bannerArtVariant();
        }

        private int currentVolumeStyle() {
            if (!systemUiModificationsEnabled()) {
                return ThemePreferences.VOLUME_STYLE_DEFAULT;
            }
            if (volumeStyle == ThemePreferences.VOLUME_STYLE_GRADIENT && !backgrounds.isApplied()) {
                return ThemePreferences.VOLUME_STYLE_DEFAULT;
            }
            return volumeStyle;
        }

        private void refreshVolumeStyle() {
            boolean install = currentVolumeStyle() != ThemePreferences.VOLUME_STYLE_DEFAULT;
            if (install != volumeHooksInstalled) {
                if (install) {
                    boolean sliders = installOptional(volumeHooks, volume::installSliders);
                    boolean buttons = installOptional(volumeHooks, volume::installButtons);
                    boolean dialog = installOptional(volumeHooks, volume::installDialog);
                    volumeHooksInstalled = sliders || buttons || dialog;
                    if (volumeHooksInstalled) {
                        installOptional(volumeHooks, volume::installBackground);
                    }
                    XposedBridge.log("NotificationGlass: volume hooks dialog=" + dialog
                            + ", sliders=" + sliders + ", buttons=" + buttons);
                } else {
                    volumeHooks.forEach(XC_MethodHook.Unhook::unhook);
                    volumeHooks.clear();
                    volumeHooksInstalled = false;
                    volume.clearRegistrations();
                }
            }
            volume.refresh();
        }

        private boolean themedSurfacesEnabled() {
            return systemUiModificationsEnabled() && backgrounds.isApplied();
        }

        private boolean customLockArtworkEnabled() {
            return !standaloneArtwork && systemUiModificationsEnabled();
        }

        private boolean showLockSignature() {
            return systemUiModificationsEnabled() && hasThemedLockWallpaper() && lockArtwork.showSignature();
        }

        private boolean hasThemedLockWallpaper() {
            return lockWallpaper != null && lockWallpaper.isThemedLockScreenActive();
        }

        private boolean systemUiModificationsEnabled() {
            return moduleOptions.enabled() && systemUiScopeEnabled && ThemePreferences.isCustomThemeApplied(context);
        }

        private static int invalidScopeMask(Context app) {
            if (app == null) {
                return 0;
            }
            PackageManager pm = app.getPackageManager();
            List<String> packages = ThemePreferences.modificationPackages();
            int mask = 0;
            for (int i = 0; i < packages.size(); i++) {
                String pkg = packages.get(i);
                try {
                    if (!pm.getApplicationInfo(pkg, 0).enabled) {
                        mask |= 1 << i;
                    }
                } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
                    mask |= 1 << i;
                }
            }
            List<String> lockPackages = ThemePreferences.THEME_LOCK_SCOPE_PACKAGES;
            for (int i = 0; i < lockPackages.size(); i++) {
                String pkg = lockPackages.get(i);
                try {
                    if (!pm.getApplicationInfo(pkg, 0).enabled) {
                        mask |= 1 << (ThemePreferences.SCOPE_COUNT + i);
                    }
                } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
                    mask |= 1 << (ThemePreferences.SCOPE_COUNT + i);
                }
            }
            return mask;
        }

        private Style currentShadeStyle() {
            Style style = activeStyle;
            if (!canApplyStyle(style, context)) {
                return Style.OFF;
            }
            if (isProgrammaticStyle(style)) {
                return style;
            }
            MaterialInputs inputs = latestInputs;
            return inputs != null && isSupportedShade(inputs.blur(), style) ? style : Style.OFF;
        }

        private boolean isSupportedTheme(Context candidate) {
            if (candidate == null) {
                return false;
            }
            try {
                int mode = candidate.getResources().getConfiguration().uiMode;
                if (ThemeBackgrounds.systemNight(candidate.getResources())) {
                    return isDarkTheme(candidate);
                }
                return (mode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO
                        && themeFlag != 0 && candidate.getResources().getBoolean(themeFlag);
            } catch (RuntimeException | LinkageError error) {
                return false;
            }
        }

        private boolean isDarkTheme(Context candidate) {
            return candidate != null && backgrounds.dark(candidate.getResources());
        }

        private boolean canUseGlass(Context candidate) {
            if (candidate == null || !systemUiModificationsEnabled()) {
                return false;
            }
            try {
                boolean superPower = powerState != null && powerObserver != null
                        && powerState.getBoolean(powerObserver.invoke(null));
                boolean gaussOff = gaussianDisabled != null
                        && Boolean.TRUE.equals(gaussianDisabled.invoke(null));
                return !superPower && !gaussOff && animLevel.evaluate(candidate);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                return false;
            }
        }

        private void deoptimizeCallers() {
            try {
                Method deopt = XposedBridge.class.getMethod("deoptimizeMethod", Member.class);
                try {
                    Method collector = exact(load(loader, CONTROLLER + "$start$2$2"),
                            "invokeSuspend", Object.class);
                    deopt.invoke(null, collector);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                }
                if (blurUpdate != null) {
                    deopt.invoke(null, blurUpdate);
                }
                if (colorUpdate != null) {
                    deopt.invoke(null, colorUpdate);
                }
                if (rowBlur != null) {
                    rowBlur.deoptimizeCallers(loader, deopt);
                }
                if (panelTint != null) {
                    panelTint.deoptimizeCallers(deopt);
                }
                if (outline != null) {
                    outline.deoptimizeCallers(deopt);
                }
                if (headsUp != null) {
                    headsUp.deoptimizeCallers(deopt);
                }
                if (shadeDetails != null) {
                    shadeDetails.deoptimizeCallers(deopt);
                }
                if (controlCenterTheme != null) {
                    controlCenterTheme.deoptimizeCallers(loader, deopt);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log("NotificationGlass: optional caller deoptimization unavailable");
            }
        }

        private boolean isSupportedShade(Object[] args, Style style) {
            return args != null && Integer.valueOf(SHADE).equals(args[1])
                    && (Boolean.FALSE.equals(args[2]) || darkTheme
                        || style == Style.GLASS || style == Style.COLOR
                        || style == Style.LIQUID_GLASS || style == Style.FLAT_GLASS);
        }

        private static MaterialInputs matchingInputs(Object[] blur, Object[] color) {
            if (blur == null || blur[0] != color[0] || !blur[1].equals(color[1])
                    || !blur[2].equals(color[2]) || !blur[3].equals(color[4])) {
                return null;
            }
            return new MaterialInputs(blur, color.clone());
        }

        private record MaterialInputs(Object[] blur, Object[] color) {}

    }

    static void addHook(List<XC_MethodHook.Unhook> installed, Member method,
            XC_MethodHook callback) {
        XC_MethodHook.Unhook handle = XposedBridge.hookMethod(method, callback);
        if (handle == null) {
            throw new IllegalStateException("Could not install notification hook: " + method);
        }
        installed.add(handle);
    }

    static void deoptimizeIfAvailable(Member caller) {
        try {
            XposedBridge.class.getMethod("deoptimizeMethod", Member.class).invoke(null, caller);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log("NotificationGlass: caller deoptimization unavailable for " + caller);
        }
    }

    static Class<?> load(ClassLoader loader, String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    static Method exact(Class<?> owner, String name, Class<?>... params)
            throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, params);
        method.setAccessible(true);
        return method;
    }

    static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
