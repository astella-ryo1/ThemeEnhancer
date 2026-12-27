package io.github.notificationglass;

import android.content.Context;
import android.content.res.Resources;
import android.util.TypedValue;

import java.lang.reflect.Method;
import java.util.Collections;

/** Standalone ScopeRestarter, 27-scope constant, and build-policy tests. */
public final class ScopeRestarterTest {
    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        testRestartableScopes();
        testBuildPolicyHelpers();
        testScopeHealthAndDeviceGate();
        testPhoneFirstRebootGuide();
        testOnboardingUxHelpers();
        testScrimCompatFallbacks();
        testLoadDrawableFallback();
        testUnactivatedGuideAndRootRestarter();
        testQsLagOptimizations();
        testMaterialBackdrop();
        testLensSampling();
        testTransparentCorners();
        System.out.println("ScopeRestarterTest PASS (all 12 test groups)");
    }

    private static void testRestartableScopes() {
        check(ScopeRestarter.isRestartableScope("com.android.systemui", true),
                "modification scope must be restartable");
        check(ScopeRestarter.isRestartableScope(UxDesignApplyGuard.PACKAGE, false),
                "uxdesign must be restartable");
        check(ScopeRestarter.isRestartableScope(ThemeStoreApplyGuard.PACKAGE, false),
                "themestore must be restartable");
        check(!ScopeRestarter.isRestartableScope(null, false), "null package must not be restartable");
        check(!ScopeRestarter.isRestartableScope("", false), "empty package must not be restartable");
        check(!ScopeRestarter.isRestartableScope("com.example.unknown", false),
                "unknown package must not be restartable");
    }

    private static void testBuildPolicyHelpers() {
        RenderOptions perScopeOn = new RenderOptions(true, true, RenderOptions.LOCK,
                0x123456, true, Collections.emptyList());
        RenderOptions releaseFlattened = RenderOptions.applyBuildPolicy(perScopeOn, false);
        check(!releaseFlattened.perScope(), "release must force perScope=false");
        check(releaseFlattened.colorEnabled() && releaseFlattened.colorMode() == RenderOptions.LOCK
                && releaseFlattened.color() == 0x123456 && releaseFlattened.immersive(),
                "release applyBuildPolicy must preserve non-perScope fields");
        RenderOptions debugKept = RenderOptions.applyBuildPolicy(perScopeOn, true);
        check(debugKept.perScope(), "debug must preserve perScope=true");
        check(RenderOptions.applyBuildPolicy(null, false) == null, "null options stay null");

        check(ThemePreferences.TOTAL_APP_SCOPE_COUNT == 27, "total app scope count must be 27");
        check(ThemePreferences.THEME_LOCK_SCOPES_MASK == ((1 << 25) | (1 << 26)),
                "theme lock scopes mask must occupy bits 25 and 26");
        check(ThemePreferences.resolveGlobalAdaptation(false, false), "release forces globalAdaptation=true");
        check(!ThemePreferences.resolveGlobalAdaptation(true, false), "debug respects globalAdaptation=false");
        check(ThemePreferences.resolveGlobalAdaptation(true, null), "debug defaults globalAdaptation=true");
        check(!ThemePreferences.resolveDisableFlagSecure(false, true), "release forces flagSecure unlock off");
        check(ThemePreferences.resolveDisableFlagSecure(true, true), "debug respects flagSecure unlock on");
        check(!ThemePreferences.resolveDisableScreenRecordProtect(false, true),
                "release forces screenRecord unlock off");
        check(ThemePreferences.resolveDisableScreenRecordProtect(true, true),
                "debug respects screenRecord unlock on");
    }

    private static void testScopeHealthAndDeviceGate() {
        check("共 27 项 · 已选 27 · 检测中".equals(
                ThemePreferences.formatScopeHealthTagline(27, 27, false, false, 0)),
                "unprobed state must show 检测中");
        check("共 27 项 · 已选 27 · 待激活".equals(
                ThemePreferences.formatScopeHealthTagline(27, 27, true, false, 0)),
                "inactive state with 0 invalid must show 待激活");
        check("共 27 项 · 已选 27 · 待激活".equals(
                ThemePreferences.formatScopeHealthTagline(27, 27, true, false, 1)),
                "inactive state with nonzero invalid must still show 待激活");
        check("共 27 项 · 已选 27 · 生效 27".equals(
                ThemePreferences.formatScopeHealthTagline(27, 27, true, true, 0)),
                "active state with 0 invalid must show 生效 27");
        check("共 27 项 · 已选 27 · 生效 25".equals(
                ThemePreferences.formatScopeHealthTagline(27, 27, true, true, 2)),
                "active state with 2 invalid must show 生效 25");

        check(!ThemePreferences.shouldAlertInvalidScopes(true, true, false, 1, 0),
                "inactive module must never trigger invalid-scope alert");
        check(!ThemePreferences.shouldAlertInvalidScopes(true, false, true, 1, 0),
                "unprobed state must never trigger invalid-scope alert");
        check(!ThemePreferences.shouldAlertInvalidScopes(false, true, true, 1, 0),
                "allowDialog=false must suppress invalid-scope alert");
        check(!ThemePreferences.shouldAlertInvalidScopes(true, true, true, 0, 0),
                "zero invalid mask must not trigger alert");
        check(ThemePreferences.shouldAlertInvalidScopes(true, true, true, 1 << 5, 0),
                "active module with new invalid scope must trigger alert");
        check(!ThemePreferences.shouldAlertInvalidScopes(true, true, true, 1 << 5, 1 << 5),
                "repeated invalid mask must be deduplicated");

        check(ThemePreferences.isTestedDeviceBuild("PYK110", "PYK110_17.0.1.201(CN01)"),
                "reference device and build must match");
        check(!ThemePreferences.isTestedDeviceBuild("PYK110", "PYK110_17.0.1.202(CN01)"),
                "different build display must not match");
        check(!ThemePreferences.isTestedDeviceBuild("OTHER", "PYK110_17.0.1.201(CN01)"),
                "different model must not match");
        check(!ThemePreferences.isTestedDeviceBuild(null, "PYK110_17.0.1.201(CN01)"),
                "null model must not match");
        check(!ThemePreferences.isTestedDeviceBuild("PYK110", null),
                "null display must not match");
    }

    private static void testPhoneFirstRebootGuide() {
        check(ThemePreferences.shouldShowPhoneFirstRebootGuide(false, false),
                "unresponded and never confirmed phone must show first-reboot guide");
        check(!ThemePreferences.shouldShowPhoneFirstRebootGuide(true, false),
                "responded phone must not show first-reboot guide");
        check(!ThemePreferences.shouldShowPhoneFirstRebootGuide(false, true),
                "previously confirmed phone must not show first-reboot guide");
        check(!ThemePreferences.shouldShowPhoneFirstRebootGuide(true, true),
                "responded and confirmed phone must not show first-reboot guide");

        String combinedMsg = ThemePreferences.phoneFirstRebootDialogMessage(true);
        check(combinedMsg.contains("其余所选作用域已正常重启"),
                "combined dialog message must mention other restarted scopes");
        check(combinedMsg.contains("重启一次手机"),
                "combined dialog message must guide user to reboot once");
        check(!combinedMsg.contains("未响应"),
                "combined dialog message must not report 未响应");

        String phoneOnlyMsg = ThemePreferences.phoneFirstRebootDialogMessage(false);
        check(!phoneOnlyMsg.contains("其余所选作用域已正常重启"),
                "phone-only dialog message must not mention other restarted scopes");
        check(phoneOnlyMsg.contains("重启一次手机"),
                "phone-only dialog message must guide user to reboot once");

        String fallbackMsg = ThemePreferences.phoneRestartFallbackMessage(true);
        check(fallbackMsg.contains("电话服务") && !fallbackMsg.contains("未响应"),
                "confirmed fallback message must mention 电话服务 without 未响应");
    }

    private static void testOnboardingUxHelpers() {
        check(ThemePreferences.isModuleSwitchAvailable(false, true, true),
                "switch must be available only when not waiting, active, and adapted");
        check(!ThemePreferences.isModuleSwitchAvailable(true, true, true),
                "switch must be disabled while waiting");
        check(!ThemePreferences.isModuleSwitchAvailable(false, false, true),
                "switch must be disabled when module is inactive");
        check(!ThemePreferences.isModuleSwitchAvailable(false, true, false),
                "switch must be disabled when theme is unadapted");

        check("正在检测模块状态…".equals(
                ThemePreferences.formatModuleEnabledNote(false, false, true, false)),
                "unprobed note must show detecting status");
        String inactiveNote = ThemePreferences.formatModuleEnabledNote(true, false, true, false);
        check(inactiveNote.contains("模块未激活") && inactiveNote.contains("LSPosed"),
                "inactive note must explain module is unactivated and mention LSPosed");
        String unadaptedNote = ThemePreferences.formatModuleEnabledNote(true, true, false, false);
        check(unadaptedNote.contains("主题未适配") && unadaptedNote.contains("R17 洛天依主题"),
                "unadapted note must point to R17 洛天依主题");
        check("主题已适配 · 模块已生效".equals(
                ThemePreferences.formatModuleEnabledNote(true, true, true, true)),
                "active adapted checked note must match");
        check("主题已适配 · 开启即可生效".equals(
                ThemePreferences.formatModuleEnabledNote(true, true, true, false)),
                "active adapted unchecked note must match");

        check(ThemePreferences.disabledModuleSwitchHint(false, false, false) == null,
                "unprobed switch tap must not show hint");
        check(ThemePreferences.disabledModuleSwitchHint(true, true, true) == null,
                "available switch must not return disabled hint");
        check(ThemePreferences.disabledModuleSwitchHint(true, false, true).contains("LSPosed"),
                "inactive switch hint must mention LSPosed");
        String unadaptedHint = ThemePreferences.disabledModuleSwitchHint(true, true, false);
        check(unadaptedHint.contains("R17 洛天依主题") && unadaptedHint.contains("主题管理页面"),
                "unadapted switch hint must point to theme and 主题管理页面");

        check("当前主题：洛天依".equals(ThemePreferences.formatCurrentThemeNote("洛天依", true)),
                "adapted theme note must keep theme name");
        check("当前：起步OS Pro（需切换 R17 洛天依主题）".equals(
                ThemePreferences.formatCurrentThemeNote("起步OS Pro", false)),
                "unadapted theme note must guide user to switch theme");
        check("当前：默认主题（需切换 R17 洛天依主题）".equals(
                ThemePreferences.formatCurrentThemeNote(" ", false)),
                "blank unadapted theme name must fall back to 默认主题");
    }

    private static final class FakeScrim1701 {
        public static boolean isMiddleOrHighAnimLevel(Context context, boolean flag) {
            return !flag;
        }

        public static boolean isBAnimLevel(boolean flag) {
            return !flag;
        }

        public static boolean isBPAnimLevel(boolean flag) {
            return !flag;
        }

        public static boolean isHighGaussianLevel(Context context) {
            return true;
        }

        public static boolean isMiddleGaussianLevel(Context context) {
            return false;
        }
    }

    private static final class FakeScrim1700 {
        public static boolean isMiddleOrHighAnimLevel(Context context) {
            return false;
        }

        public static boolean isBAnimLevel() {
            return true;
        }

        public static boolean isBPAnimLevel() {
            return true;
        }

        public static boolean isHighGaussianLevel(Context context, boolean flag) {
            return !flag;
        }
    }

    private static final class FakeScrimEmpty {
    }

    private static void testScrimCompatFallbacks() {
        ScrimCompat.AnimPredicate p1701Mid = ScrimCompat.resolveMiddleOrHighAnimLevel(FakeScrim1701.class);
        check(p1701Mid.method() != null && p1701Mid.passContext() && p1701Mid.passFalse(),
                "17.0.1 isMiddleOrHighAnimLevel must match (Context, boolean)");
        check(p1701Mid.evaluate(null), "17.0.1 isMiddleOrHighAnimLevel(null, false) must return true");
        check(ScrimCompat.resolveLowAnimLevel(FakeScrim1701.class).evaluate(null),
                "17.0.1 isBAnimLevel(false) must return true");
        check(ScrimCompat.resolveWallpaperAnimLevel(FakeScrim1701.class).evaluate(null),
                "17.0.1 isBPAnimLevel(false) must return true");
        check(ScrimCompat.resolveGaussianLevel(FakeScrim1701.class, "isHighGaussianLevel", false).evaluate(null),
                "17.0.1 isHighGaussianLevel(Context) must return true");
        check(!ScrimCompat.resolveGaussianLevel(FakeScrim1701.class, "isMiddleGaussianLevel", false).evaluate(null),
                "17.0.1 isMiddleGaussianLevel(Context) must return false");

        ScrimCompat.AnimPredicate p1700Mid = ScrimCompat.resolveMiddleOrHighAnimLevel(FakeScrim1700.class);
        check(p1700Mid.method() != null && p1700Mid.passContext() && !p1700Mid.passFalse(),
                "17.0.0 isMiddleOrHighAnimLevel must fall back to (Context)");
        check(!p1700Mid.evaluate(null), "17.0.0 isMiddleOrHighAnimLevel(null) must return false");
        check(ScrimCompat.resolveLowAnimLevel(FakeScrim1700.class).evaluate(null),
                "17.0.0 isBAnimLevel() must return true");
        check(ScrimCompat.resolveWallpaperAnimLevel(FakeScrim1700.class).evaluate(null),
                "17.0.0 isBPAnimLevel() must return true");
        check(ScrimCompat.resolveGaussianLevel(FakeScrim1700.class, "isHighGaussianLevel", false).evaluate(null),
                "17.0.0 isHighGaussianLevel(Context, false) must fall back and return true");

        check(ScrimCompat.resolveMiddleOrHighAnimLevel(FakeScrimEmpty.class).evaluate(null),
                "empty ScrimUtil middleOrHigh default must be true");
        check(!ScrimCompat.resolveLowAnimLevel(FakeScrimEmpty.class).evaluate(null),
                "empty ScrimUtil lowAnim default must be false");
        check(!ScrimCompat.resolveWallpaperAnimLevel(FakeScrimEmpty.class).evaluate(null),
                "empty ScrimUtil wallpaperAnim default must be false");
        check(!ScrimCompat.resolveGaussianLevel(FakeScrimEmpty.class, "isHighGaussianLevel", false).evaluate(null),
                "empty ScrimUtil gaussian default must be false");

        check(ScrimCompat.resolveMiddleOrHighAnimLevel(null).evaluate(null),
                "null ScrimUtil middleOrHigh default must be true");
        check(!ScrimCompat.resolveLowAnimLevel(null).evaluate(null),
                "null ScrimUtil lowAnim default must be false");
        check(!ScrimCompat.resolveWallpaperAnimLevel(null).evaluate(null),
                "null ScrimUtil wallpaperAnim default must be false");
        check(!ScrimCompat.resolveGaussianLevel(null, "isMiddleGaussianLevel", false).evaluate(null),
                "null ScrimUtil gaussian default must be false");
    }

    private static final class FakeResImpl6 {
        public Object loadDrawable(Resources res, TypedValue value, int id, int density,
                Resources.Theme theme, boolean useCache) {
            return null;
        }
    }

    private static final class FakeResImpl5 {
        public Object loadDrawable(Resources res, TypedValue value, int id, int density,
                Resources.Theme theme) {
            return null;
        }
    }

    private static final class FakeResImpl7 {
        public Object loadDrawable(Resources res, TypedValue value, int id, int density,
                Resources.Theme theme, boolean useCache, int extra) {
            return null;
        }
    }

    private static void testLoadDrawableFallback() {
        Method m6 = ScrimCompat.resolveLoadDrawable(FakeResImpl6.class);
        check(m6 != null && m6.getParameterCount() == 6,
                "6-arg loadDrawable must match directly");
        Method m5 = ScrimCompat.resolveLoadDrawable(FakeResImpl5.class);
        check(m5 != null && m5.getParameterCount() == 5,
                "5-arg loadDrawable must match via fallback");
        Method m7 = ScrimCompat.resolveLoadDrawable(FakeResImpl7.class);
        check(m7 != null && m7.getParameterCount() == 7,
                "7-arg loadDrawable must match via signature scan");
        check(ScrimCompat.resolveLoadDrawable(FakeScrimEmpty.class) == null,
                "empty class must return null for loadDrawable");
        check(ScrimCompat.resolveLoadDrawable(null) == null,
                "null class must return null for loadDrawable");
    }

    private static void testUnactivatedGuideAndRootRestarter() {
        check(!ThemePreferences.shouldShowUnactivatedGuide(false, false),
                "unprobed state must hide unactivated guide");
        check(ThemePreferences.shouldShowUnactivatedGuide(true, false),
                "probed inactive state must show unactivated guide");
        check(!ThemePreferences.shouldShowUnactivatedGuide(true, true),
                "probed active state must hide unactivated guide");
        String guideMsg = ThemePreferences.unactivatedGuideMessage();
        check(guideMsg != null && guideMsg.contains("LSPosed") && guideMsg.contains("重启系统界面"),
                "unactivated guide message must mention LSPosed and 重启系统界面");
        check(!guideMsg.contains("点击下方重启手机"),
                "unactivated guide message must not promise a device reboot button");

        java.util.function.Predicate<String> fakeScope = pkg ->
                ScopeRestarter.isRestartableScope(pkg,
                        "com.android.systemui".equals(pkg)
                                || "com.android.settings".equals(pkg)
                                || PhoneSettingsBackgrounds.PACKAGE.equals(pkg));
        check(RootScopeRestarter.isSafePackageName("com.android.systemui", fakeScope.test("com.android.systemui")),
                "systemui must be safe");
        check(RootScopeRestarter.isSafePackageName("com.android.settings", fakeScope.test("com.android.settings")),
                "settings must be safe");
        check(RootScopeRestarter.isSafePackageName("com.oplus.uxdesign", fakeScope.test("com.oplus.uxdesign")),
                "uxdesign must be safe");
        check(!RootScopeRestarter.isSafePackageName(null, false), "null package must be rejected");
        check(!RootScopeRestarter.isSafePackageName("", false), "empty package must be rejected");
        check(!RootScopeRestarter.isSafePackageName("com.android.systemui; reboot", true),
                "shell injection package must be rejected");
        check(!RootScopeRestarter.isSafePackageName("com.example.evil", fakeScope.test("com.example.evil")),
                "non-scope package must be rejected");

        RootScopeRestarter.Plan sysUiOnly = RootScopeRestarter.buildPlan(
                java.util.List.of("com.android.systemui"), false, fakeScope);
        check(sysUiOnly.regularPackages().isEmpty(), "sysUiOnly must have no regular packages");
        check(sysUiOnly.restartSystemUi(), "sysUiOnly must mark restartSystemUi=true");
        check(!sysUiOnly.skippedPhone(), "sysUiOnly must not mark skippedPhone");
        check(sysUiOnly.shellScript() != null
                        && sysUiOnly.shellScript().contains("NG_ROOT_OK")
                        && sysUiOnly.shellScript().contains("com.android.systemui")
                        && !sysUiOnly.shellScript().contains("reboot"),
                "sysUiOnly script must be valid and never contain reboot");

        RootScopeRestarter.Plan mixed = RootScopeRestarter.buildPlan(
                java.util.List.of("com.android.systemui", "com.android.phone",
                        "com.android.settings", "com.example.evil", "com.android.settings"),
                false, fakeScope);
        check(mixed.regularPackages().equals(java.util.List.of("com.android.settings")),
                "mixed plan must deduplicate and filter invalid packages");
        check(mixed.restartSystemUi() && mixed.skippedPhone(),
                "mixed plan must separate systemui and skip phone");
        String mixedScript = mixed.shellScript();
        int stopIdx = mixedScript.indexOf("am force-stop com.android.settings");
        int killIdx = mixedScript.indexOf("pidof com.android.systemui");
        check(stopIdx > 0 && killIdx > stopIdx,
                "regular force-stop must run before systemui kill");
        check(!mixedScript.contains("reboot") && !mixedScript.contains("com.android.phone")
                        && !mixedScript.contains("com.example.evil"),
                "mixed script must exclude reboot, phone, and invalid packages");

        RootScopeRestarter.Plan phoneOnly = RootScopeRestarter.buildPlan(
                java.util.List.of("com.android.phone"), false, fakeScope);
        check(phoneOnly.shellScript() == null && phoneOnly.skippedPhone(),
                "phoneOnly must produce no shell script and mark skippedPhone");

        RootScopeRestarter.Result denied = RootScopeRestarter.parseOutput(1, "NG_NO_ROOT\n", sysUiOnly);
        check(!denied.rootGranted() && !denied.success() && denied.message().contains("Root"),
                "denied root result must report root failure");

        RootScopeRestarter.Result sysUiOk = RootScopeRestarter.parseOutput(
                0, "NG_ROOT_OK\nNG_SYSUI_OK\n", sysUiOnly);
        check(sysUiOk.rootGranted() && sysUiOk.success() && sysUiOk.systemUiRestarted(),
                "sysUiOk result must report success");

        RootScopeRestarter.Result mixedOk = RootScopeRestarter.parseOutput(
                0, "NG_ROOT_OK\nNG_OK:com.android.settings\nNG_SYSUI_OK\n", mixed);
        check(mixedOk.rootGranted() && mixedOk.success() && mixedOk.stoppedCount() == 1
                        && mixedOk.systemUiRestarted() && mixedOk.skippedPhone()
                        && mixedOk.message().contains("1 个应用")
                        && mixedOk.message().contains("系统界面")
                        && mixedOk.message().contains("电话服务"),
                "mixedOk result must report stopped count, systemui restart, and phone notice");
    }

    private static boolean insideRoundedRect(int x, int y, int w, int h, float r) {
        float cx = x + 0.5f - w * 0.5f;
        float cy = y + 0.5f - h * 0.5f;
        float hx = w * 0.5f - r;
        float hy = h * 0.5f - r;
        float dx = Math.max(Math.abs(cx) - hx, 0f);
        float dy = Math.max(Math.abs(cy) - hy, 0f);
        return dx * dx + dy * dy <= r * r;
    }

    private static ThemeBackgrounds.PixelRowReader syntheticRoundedRect(int w, int h, float r, boolean hollow) {
        return (x0, y, width, out) -> {
            for (int i = 0; i < width; i++) {
                int x = x0 + i;
                boolean inside = insideRoundedRect(x, y, w, h, r);
                if (hollow && inside) {
                    inside = !insideRoundedRect(x - 4, y - 4, w - 8, h - 8, Math.max(0f, r - 4f));
                }
                out[i] = inside ? 0xff000000 : 0x00000000;
            }
        };
    }

    private static void testQsLagOptimizations() {
        check(LockWallpaper.lensBlurScale(4f) == 0.5f, "small blur radius must use 0.5x scale");
        check(LockWallpaper.lensBlurScale(7.9f) == 0.5f, "radius < 8px must use 0.5x scale");
        check(LockWallpaper.lensBlurScale(8f) == 0.25f, "radius >= 8px must use 0.25x scale");
        check(LockWallpaper.lensBlurScale(20f) == 0.25f, "large blur radius must use 0.25x scale");

        int[] d16 = LockWallpaper.lensBlurDimensions(1440, 3168, 16f);
        check(d16[0] == 360 && d16[1] == 792, "1440x3168 @ 16px must scale to 360x792");
        int[] d4 = LockWallpaper.lensBlurDimensions(1440, 3168, 4f);
        check(Math.max(d4[0], d4[1]) <= 960 && Math.min(d4[0], d4[1]) >= 32,
                "1440x3168 @ 4px must cap long side at 960");
        check(LockWallpaper.lensBoxBlurRadius(16f, 0.25f) == 4, "boxBlurRadius(16, 0.25) must be 4");
        check(LockWallpaper.lensBoxBlurRadius(1f, 0.5f) >= 1, "boxBlurRadius must be at least 1");

        float circleRatio = ThemeBackgrounds.CornerMetrics.measure(200, 200, syntheticRoundedRect(200, 200, 100f, false));
        check(Math.abs(circleRatio - 0.5f) < 0.001f, "circle corner ratio must be 0.5, got " + circleRatio);

        float rectRatio = ThemeBackgrounds.CornerMetrics.measure(240, 120, syntheticRoundedRect(240, 120, 24f, false));
        check(rectRatio >= 0.18f && rectRatio <= 0.22f,
                "240x120 r=24 rounded rect ratio must be ~0.20, got " + rectRatio);

        float hollowRatio = ThemeBackgrounds.CornerMetrics.measure(200, 200, syntheticRoundedRect(200, 200, 40f, true));
        check(hollowRatio >= 0.18f && hollowRatio <= 0.22f,
                "200x200 r=40 hollow border ratio must be ~0.20, got " + hollowRatio);

        check(ThemeBackgrounds.CornerMetrics.measure(6, 6, syntheticRoundedRect(6, 6, 3f, false)) == 0f,
                "tiny image must return 0");
        check(ThemeBackgrounds.CornerMetrics.measure(64, 64, (x, y, w, out) -> java.util.Arrays.fill(out, 0)) == 0f,
                "transparent image must return 0");

        float[] tx = new float[4];
        LockWallpaper.computeShaderTransform(10, 20, 360, 792, -320, -1800, 1440, 3168, tx);
        float mapLeft = 10 * tx[0] + tx[2];
        float mapTop = 20 * tx[1] + tx[3];
        float mapRight = (10 + 360) * tx[0] + tx[2];
        float mapBottom = (20 + 792) * tx[1] + tx[3];
        check(Math.abs(mapLeft - (-320f)) < 0.01f && Math.abs(mapTop - (-1800f)) < 0.01f
                        && Math.abs(mapRight - 1120f) < 0.01f && Math.abs(mapBottom - 1368f) < 0.01f,
                "shader transform must map source rect corners exactly to destination rect corners");
    }

    private static void testMaterialBackdrop() {
        int bright = WallpaperDim.brightnessForWhiteText(1, 1, (x, y) -> 0xffc8c8c8);
        check(bright == 145, "bright source should trigger white-text protection");
        check(WallpaperDim.filterDim(false, bright, true) == 145, "night cap must not compound protection");
        check(WallpaperDim.filterDim(false, 255, true) == 146, "night wallpaper cap");
        check(WallpaperDim.filterDim(false, 255, false) == 255, "dark wallpaper in daylight");
        for (boolean night : new boolean[]{false, true}) {
            check(WallpaperDim.filterDim(true, bright, night) == 255
                    && WallpaperDim.filterDim(true, 255, night) == 255, "solid ignores wallpaper and night cap");
            int rgb = LockWallpaper.resolvePageColor(0xffc8c8c8, true, night);
            check((rgb & 255) == (night ? 88 : 112), "solid page applies protection once");
        }
        check(WallpaperDim.brightnessForWhiteText(10, 10,
                (x, y) -> y * 10 + x < 86 ? 0xff202020 : 0xffffffff) == 255,
                "small highlights must not darken the entire backdrop");
    }

    private static void testLensSampling() {
        float amount = 84f; // 42% of the short side, with refraction at its cap
        check(LiquidGlass.computeLensPad(33.25f, amount, .96f, 0f, 0f) == 46,
                "untilted blur keeps tight clipping");
        check(LiquidGlass.computeLensPad(0f, amount, .96f, 0f, 0f) == 4,
                "inward refraction needs no extra border");
        for (float tilt : new float[]{0f, .2f, .68f, -.68f}) {
            for (float spread : new float[]{0f, .96f}) {
                int pad = LiquidGlass.computeLensPad(0f, amount, spread, tilt, -.68f);
                // Sweep outward normals across a quadrant and test both spectral endpoints.
                for (int angle = 0; angle <= 90; angle++) {
                    double x = Math.cos(Math.toRadians(angle)) + tilt;
                    double y = Math.sin(Math.toRadians(angle)) - .68;
                    double outward = Math.max(0, -Math.min(x, y)) / Math.hypot(x, y);
                    check(pad >= 4 + amount * outward * (1 + spread), "tilted edge sampled outside texture");
                }
            }
        }
        float[] tx = new float[4];
        for (int i = 0; i < 90; i++) {
            int width = Math.round(1440f / (1f + i / 100f));
            LockWallpaper.computeShaderTransform(0, 0, 360, 792, -12, 18, width, 3168, tx);
            check(Math.abs(360 * tx[0] + tx[2] - (width - 12)) < .001f, "scaled panel misalignment");
        }
    }

    private static void testTransparentCorners() {
        for (int alpha : new int[]{24, 96, 255}) {
            float ratio = ThemeBackgrounds.CornerMetrics.measure(329, 177, (x, y, count, out) -> {
                for (int i = 0; i < count; i++) {
                    int dx = x + i - 11, dy = y - 7;
                    boolean inside = insideRoundedRect(dx, dy, 300, 160, 32f)
                            || dx >= 0 && dy >= 0 && dx < 32 && dy < 32;
                    out[i] = (inside ? alpha : 3) << 24;
                }
            });
            check(Math.abs(ratio - .2f) < .02f, "transparent inset or damaged corner: " + ratio);
        }
        float pill = ThemeBackgrounds.CornerMetrics.measure(480, 96, syntheticRoundedRect(480, 96, 48f, true));
        check(pill == .5f, "hollow pill");
        check(ThemeBackgrounds.CornerMetrics.measure(128, 128, syntheticRoundedRect(128, 128, 0, false)) == 0f,
                "square must not gain a radius");
    }
}
