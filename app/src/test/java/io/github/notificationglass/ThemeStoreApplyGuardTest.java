package io.github.notificationglass;

/** Standalone ThemeStoreApplyGuard policy tests. */
public final class ThemeStoreApplyGuardTest {
    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        testBlockedWallpaperCallers();
        testProtectedSystemSettings();
        testBlockedReturnValues();
        System.out.println("ThemeStoreApplyGuardTest PASS (all 3 test groups)");
    }

    private static void testBlockedWallpaperCallers() {
        check(ThemeStoreApplyGuard.isBlockedWallpaperCaller(new String[]{"com.heytap.themestore"}),
                "com.heytap.themestore must be blocked");
        check(ThemeStoreApplyGuard.isBlockedWallpaperCaller(new String[]{"com.oplus.uxdesign"}),
                "com.oplus.uxdesign must be blocked");
        check(ThemeStoreApplyGuard.isBlockedWallpaperCaller(
                new String[]{"com.example.other", "com.heytap.themestore"}),
                "shared uid containing themestore must be blocked");
        check(!ThemeStoreApplyGuard.isBlockedWallpaperCaller(new String[]{"com.coloros.gallery3d"}),
                "Gallery must not be blocked");
        check(!ThemeStoreApplyGuard.isBlockedWallpaperCaller(new String[]{"com.oplus.wallpapers"}),
                "com.oplus.wallpapers must not be blocked here (handled by WallpapersApplyGuard)");
        check(!ThemeStoreApplyGuard.isBlockedWallpaperCaller(new String[]{"android"}),
                "android must not be blocked");
        check(!ThemeStoreApplyGuard.isBlockedWallpaperCaller(null),
                "null caller array must not be blocked");
        check(!ThemeStoreApplyGuard.isBlockedWallpaperCaller(new String[0]),
                "empty caller array must not be blocked");
    }

    private static void testProtectedSystemSettings() {
        check(ThemeStoreApplyGuard.isProtectedSystemSetting(WallpapersApplyGuard.UNLOCK_CHANGE_PKG),
                "unlock_change_pkg must be protected");
        check(ThemeStoreApplyGuard.isProtectedSystemSetting(
                ThemeStoreApplyGuard.SETTING_COLORFUL_LIVE_WALLPAPER),
                "colorful_change_live_wallpaper must be protected");
        check(ThemeStoreApplyGuard.isProtectedSystemSetting(
                ThemeStoreApplyGuard.SETTING_CURRENT_WALLPAPER_NAME),
                "current_wallpaper_name must be protected");
        check(!ThemeStoreApplyGuard.isProtectedSystemSetting("screen_brightness"),
                "unrelated setting must not be protected");
        check(!ThemeStoreApplyGuard.isProtectedSystemSetting(null),
                "null setting key must not be protected");
    }

    private static void testBlockedReturnValues() {
        check(Boolean.FALSE.equals(ThemeStoreApplyGuard.blockedReturnValue(boolean.class)),
                "boolean return must be Boolean.FALSE");
        check(Boolean.FALSE.equals(ThemeStoreApplyGuard.blockedReturnValue(Boolean.class)),
                "Boolean return must be Boolean.FALSE");
        check(Integer.valueOf(0).equals(ThemeStoreApplyGuard.blockedReturnValue(int.class)),
                "int return must be 0");
        check(Integer.valueOf(0).equals(ThemeStoreApplyGuard.blockedReturnValue(Integer.class)),
                "Integer return must be 0");
        check(ThemeStoreApplyGuard.blockedReturnValue(void.class) == null,
                "void return must be null");
        check(ThemeStoreApplyGuard.blockedReturnValue(Object.class) == null,
                "Object return must be null");
    }
}
