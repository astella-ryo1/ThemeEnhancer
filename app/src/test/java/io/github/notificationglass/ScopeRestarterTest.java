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
        System.out.println("ScopeRestarterTest PASS (all 8 test groups)");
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
}
