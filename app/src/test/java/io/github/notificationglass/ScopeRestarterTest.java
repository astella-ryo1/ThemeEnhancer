package io.github.notificationglass;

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
        System.out.println("ScopeRestarterTest PASS (all 2 test groups)");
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
}
