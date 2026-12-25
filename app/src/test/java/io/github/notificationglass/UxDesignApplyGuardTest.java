package io.github.notificationglass;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Standalone UxDesignApplyGuard policy tests. */
public final class UxDesignApplyGuardTest {
    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        testProtectedPaths();
        testContainsProtectedPath();
        testJsonParsing();
        testShouldInterceptApply();
        testBackgroundResetDetection();
        System.out.println("UxDesignApplyGuardTest PASS (all 5 test groups)");
    }

    private static void testProtectedPaths() {
        check(UxDesignApplyGuard.isProtectedThemePath("/data/theme"), "/data/theme must be protected");
        check(UxDesignApplyGuard.isProtectedThemePath("/data/theme/"), "/data/theme/ must be protected");
        check(UxDesignApplyGuard.isProtectedThemePath("/data/theme/config"), "/data/theme/config must be protected");
        check(UxDesignApplyGuard.isProtectedThemePath("/data/theme/applying/x"), "applying subdir must be protected");
        check(UxDesignApplyGuard.isProtectedThemePath("//data//theme//"), "normalized slashes must be protected");
        check(!UxDesignApplyGuard.isProtectedThemePath("/data/font_unclear/font"), "font path must not be protected");
        check(!UxDesignApplyGuard.isProtectedThemePath("/data/theme_backup"), "theme_backup must not match prefix");
        check(!UxDesignApplyGuard.isProtectedThemePath(null), "null path must be false");
        check(!UxDesignApplyGuard.isProtectedThemePath(""), "empty path must be false");
        check(!UxDesignApplyGuard.isProtectedThemePath("   "), "blank path must be false");
    }

    private static void testContainsProtectedPath() {
        check(UxDesignApplyGuard.containsProtectedThemePath("/data/theme/applying",
                Arrays.asList("icons", "lock")), "baseDir under /data/theme must match");
        check(UxDesignApplyGuard.containsProtectedThemePath(null,
                Collections.singletonList("/data/theme/config")), "fullPath under /data/theme must match");
        check(!UxDesignApplyGuard.containsProtectedThemePath(null,
                Arrays.asList("/data/font_unclear/a.ttf", "/data/theme_backup/x")),
                "non-theme fullPaths must not match");
        check(!UxDesignApplyGuard.containsProtectedThemePath("/data/font_unclear",
                Collections.singletonList("a.ttf")), "font baseDir must not match");
    }

    private static void testJsonParsing() {
        String resetJson = "{\n"
                + "  \"applyType\": 3,\n"
                + "  \"customThemePath\": \"\",\n"
                + "  \"icons\": [],\n"
                + "  \"lock\": [],\n"
                + "  \"other\": [],\n"
                + "  \"wallpaper\": []\n"
                + "}";
        check(UxDesignApplyGuard.parseApplyType(resetJson) == 3, "resetJson applyType must be 3");
        check("".equals(UxDesignApplyGuard.parseCustomThemePath(resetJson)), "resetJson customThemePath must be empty");
        check(UxDesignApplyGuard.parseFullPaths(resetJson) == null, "resetJson has no fullPaths");

        String customJson = "{\"applyType\": 2, \"customThemePath\": \"/storage/emulated/0/foo.theme\"}";
        check(UxDesignApplyGuard.parseApplyType(customJson) == 2, "customJson applyType must be 2");
        check("/storage/emulated/0/foo.theme".equals(UxDesignApplyGuard.parseCustomThemePath(customJson)),
                "customJson customThemePath mismatch");

        String deleteThemeJson = "{\"applyType\": 4, \"fullPaths\": [\"/data/theme/config\", \"/data/theme/icons\"]}";
        List<String> themePaths = UxDesignApplyGuard.parseFullPaths(deleteThemeJson);
        check(themePaths != null && themePaths.size() == 2
                && "/data/theme/config".equals(themePaths.get(0)), "parseFullPaths theme mismatch");

        String deleteFontJson = "{\"applyType\": 4, \"fullPaths\": [\"/data/font_unclear/a.ttf\"]}";
        List<String> fontPaths = UxDesignApplyGuard.parseFullPaths(deleteFontJson);
        check(fontPaths != null && fontPaths.size() == 1
                && "/data/font_unclear/a.ttf".equals(fontPaths.get(0)), "parseFullPaths font mismatch");

        check(UxDesignApplyGuard.parseApplyType(null) == -1, "null config applyType must be -1");
        check("".equals(UxDesignApplyGuard.parseCustomThemePath(null)), "null config path must be empty");
    }

    private static void testShouldInterceptApply() {
        String resetJson = "{\"applyType\": 3, \"customThemePath\": \"\"}";
        String deleteThemeJson = "{\"applyType\": 4, \"fullPaths\": [\"/data/theme/config\"]}";
        String deleteFontJson = "{\"applyType\": 4, \"fullPaths\": [\"/data/font_unclear/a.ttf\"]}";

        check(UxDesignApplyGuard.shouldInterceptApply(UxDesignApplyGuard.TASK_TYPE_THEME_APPLY, resetJson, null),
                "taskType 1 must be intercepted");
        check(UxDesignApplyGuard.shouldInterceptApply(UxDesignApplyGuard.TASK_TYPE_APPLYING_DIR, resetJson, null),
                "taskType 2 must be intercepted");
        check(!UxDesignApplyGuard.shouldInterceptApply(UxDesignApplyGuard.TASK_TYPE_FONT_UPDATE, null, null),
                "taskType 3 (font update) must be allowed");
        check(UxDesignApplyGuard.shouldInterceptApply(UxDesignApplyGuard.TASK_TYPE_NO_APPLYING, deleteThemeJson, null),
                "taskType 4 deleting /data/theme/config must be intercepted");
        check(UxDesignApplyGuard.shouldInterceptApply(UxDesignApplyGuard.TASK_TYPE_NO_APPLYING, null, null),
                "taskType 4 with missing fullPaths must be intercepted defensively");
        check(!UxDesignApplyGuard.shouldInterceptApply(UxDesignApplyGuard.TASK_TYPE_NO_APPLYING, deleteFontJson, null),
                "taskType 4 deleting only font file must be allowed");
        check(!UxDesignApplyGuard.shouldInterceptApply(
                UxDesignApplyGuard.TASK_TYPE_INTERACTIVE_DESK_APPLYING, null, "liveWallpaper"),
                "taskType 5 must be allowed");
    }

    private static void testBackgroundResetDetection() {
        String emptyResetJson = "{\n"
                + "  \"applyType\": 3,\n"
                + "  \"customThemePath\": \"\",\n"
                + "  \"icons\": [],\n"
                + "  \"lock\": [],\n"
                + "  \"other\": [],\n"
                + "  \"wallpaper\": []\n"
                + "}";
        String realThemeType3Json = "{\n"
                + "  \"applyType\": 3,\n"
                + "  \"customThemePath\": \"\",\n"
                + "  \"icons\": [{\"filePath\": \"icons\", \"name\": \"icons\"}],\n"
                + "  \"lock\": [],\n"
                + "  \"other\": [{\"filePath\": \"com.android.systemui\"}],\n"
                + "  \"wallpaper\": [{\"filePath\": \"wallpaper\"}]\n"
                + "}";

        check(UxDesignApplyGuard.isEmptyThemeResetConfig(emptyResetJson),
                "empty applyType 3 json must be detected as empty reset config");
        check(!UxDesignApplyGuard.isEmptyThemeResetConfig(realThemeType3Json),
                "real third-party applyType 3 json must NOT be empty reset config");
        check(!UxDesignApplyGuard.isEmptyThemeResetConfig(null),
                "null json must not be empty reset config");
        check(!UxDesignApplyGuard.isEmptyThemeResetConfig(""),
                "empty string json must not be empty reset config");

        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 3, "", emptyResetJson, "reset", null),
                "empty applyType 3 reset json must be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 3, null, emptyResetJson, null, null),
                "applyType 3 with null customThemePath and empty json must be silent reset");
        check(!UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 3, "", realThemeType3Json, "local_123",
                "content://com.heytap.themestore.fileProvider/upgrade_apk/Themes/local_123.zip"),
                "manual third-party applyType 3 theme must NOT be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 3, "", realThemeType3Json, "apply_recover_package_name", null),
                "apply_recover_package_name taskId must be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 5, "", null, null,
                "content://com.heytap.themestore.fileProvider/upgrade_apk/Themes/.data/dest/applying/sku_recover/x.zip"),
                "sku_recover URI must be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 5, "", null, null,
                "content://com.heytap.themestore.fileProvider/upgrade_apk/Themes/.data/dest/applying/resRecord/resRecordConfig.zip"),
                "resRecordConfig URI must be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, true, false, 2, "/x.theme", null, null, null),
                "isTrialEndAndRecoverDefault must be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                true, false, false, 1, "/x.theme", null, null, null),
                "isTrialRecover must be silent reset");
        check(UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, true, 1, "/x.theme", null, null, null),
                "inspirationalThemeRecover must be silent reset");
        check(!UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 2, "/storage/emulated/0/foo.theme", null, "local_1", null),
                "manual custom theme switch must not be silent reset");
        check(!UxDesignApplyGuard.isBackgroundResetRequest(
                false, false, false, 3, "/storage/emulated/0/foo.theme", emptyResetJson, "local_1", null),
                "applyType 3 with non-empty path must not be silent reset");
    }
}
