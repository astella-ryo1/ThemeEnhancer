package io.github.notificationglass;

import java.util.List;
import java.util.StringJoiner;

/** Standalone config backup policy tests. Run with javac and java, without the Android runtime. */
public final class ConfigBackupPolicyTest {
    private static final int ALL_25 = (1 << 25) - 1;
    private static final int BLANK_TAP_ALL = (1 << 0) | (1 << 1) | (1 << 2);
    private static final List<String> BRANDS = List.of("Apple", "Samsung", "HUAWEI", "Xiaomi", "vivo",
            "HONOR", "Redmi", "OnePlus", "realme", "iQOO");
    private static final List<String> ACTIONS = List.of("none", "flashlight", "camera", "dail", "pictorial",
            "voice_record", "calculator", "wechat_bizshortcut", "wechat_pay", "alipay_bizshorcut", "alipay_pay");

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static String buildSurface(int scopeCount, int globalCards, int globalBg,
            int scopeCards, int scopeBg, int customBgScopeIndex, boolean includeBlurRadius) {
        StringJoiner j = new StringJoiner(",");
        j.add(Integer.toString(globalCards)).add(Integer.toString(globalBg));
        for (int i = 0; i < scopeCount; i++) {
            j.add(Integer.toString(scopeCards));
            j.add(Integer.toString(i == customBgScopeIndex ? 4 : scopeBg));
        }
        j.add("10").add("20").add("30").add("100").add("105").add("110");
        if (includeBlurRadius) {
            j.add("24");
        }
        return j.toString();
    }

    private static String buildRender(int scopeCount) {
        StringJoiner j = new StringJoiner(",");
        j.add("1").add("1").add("0").add("9214658").add("0");
        for (int i = 0; i < scopeCount; i++) {
            j.add("-1").add("9214658").add("-1");
        }
        return j.toString();
    }

    public static void main(String[] args) {
        // 1. clampInt and clampFloat (NaN / Inf / out-of-range)
        check(ConfigBackupPolicy.clampInt(-5, 0, 10) == 0, "clampInt lower");
        check(ConfigBackupPolicy.clampInt(15, 0, 10) == 10, "clampInt upper");
        check(ConfigBackupPolicy.clampInt(5, 0, 10) == 5, "clampInt in range");

        check(ConfigBackupPolicy.clampFloat(Float.NaN, 0.5f, 1.3f, 1.0f) == 1.0f, "clampFloat NaN fallback");
        check(ConfigBackupPolicy.clampFloat(Float.POSITIVE_INFINITY, 0.5f, 1.3f, 1.0f) == 1.0f, "clampFloat +Inf fallback");
        check(ConfigBackupPolicy.clampFloat(Float.NEGATIVE_INFINITY, 0.5f, 1.3f, 1.0f) == 1.0f, "clampFloat -Inf fallback");
        check(ConfigBackupPolicy.clampFloat(0.2f, 0.5f, 1.3f, 1.0f) == 0.5f, "clampFloat lower");
        check(ConfigBackupPolicy.clampFloat(2.0f, 0.5f, 1.3f, 1.0f) == 1.3f, "clampFloat upper");
        check(ConfigBackupPolicy.clampFloat(0.95f, 0.5f, 1.3f, 1.0f) == 0.95f, "clampFloat in range");

        // 2. resolveLockPageBgSync
        check(ConfigBackupPolicy.resolveLockPageBgSync(true, true, true, false, true, false, false),
                "pageBgSync has top priority (true)");
        check(!ConfigBackupPolicy.resolveLockPageBgSync(true, false, true, true, true, true, true),
                "pageBgSync explicit false must win");
        check(ConfigBackupPolicy.resolveLockPageBgSync(false, false, true, true, true, false, false),
                "bouncer fallback when pageBgSync missing");
        check(!ConfigBackupPolicy.resolveLockPageBgSync(false, true, true, false, true, true, true),
                "bouncer explicit false when pageBgSync missing");
        check(ConfigBackupPolicy.resolveLockPageBgSync(false, false, false, false, true, true, false),
                "customBgSync fallback when pageBgSync & bouncer missing");
        check(ConfigBackupPolicy.resolveLockPageBgSync(false, false, false, false, false, false, true),
                "runtime default fallback when all missing");

        // 3. resolveBlankTapPages
        check(ConfigBackupPolicy.resolveBlankTapPages(true, 0b101, true, false, BLANK_TAP_ALL, BLANK_TAP_ALL) == 0b101,
                "explicit pages wins over switch");
        check(ConfigBackupPolicy.resolveBlankTapPages(true, 0, true, true, BLANK_TAP_ALL, BLANK_TAP_ALL) == 0,
                "explicit pages 0 wins over switch true");
        check(ConfigBackupPolicy.resolveBlankTapPages(true, 0xff, false, false, 0, BLANK_TAP_ALL) == BLANK_TAP_ALL,
                "pages masked to allMask");
        check(ConfigBackupPolicy.resolveBlankTapPages(false, 0, true, false, BLANK_TAP_ALL, BLANK_TAP_ALL) == 0,
                "legacy switch false -> 0");
        check(ConfigBackupPolicy.resolveBlankTapPages(false, 0, true, true, 0, BLANK_TAP_ALL) == BLANK_TAP_ALL,
                "legacy switch true -> allMask");
        check(ConfigBackupPolicy.resolveBlankTapPages(false, 0, false, false, BLANK_TAP_ALL, BLANK_TAP_ALL) == BLANK_TAP_ALL,
                "fallback when both missing");

        // 4. inferScopeCountFromEncoded (6 / 20 / 23 / 24 / 25)
        for (int count : new int[]{6, 20, 23, 24, 25}) {
            String surf6 = buildSurface(count, 0, 0, -1, -1, -1, false);
            String surf7 = buildSurface(count, 0, 0, -1, -1, -1, true);
            String rend = buildRender(count);
            check(ConfigBackupPolicy.inferScopeCountFromEncoded(surf6, null) == count, "surface 6-param " + count);
            check(ConfigBackupPolicy.inferScopeCountFromEncoded(surf7, null) == count, "surface 7-param " + count);
            check(ConfigBackupPolicy.inferScopeCountFromEncoded(null, rend) == count, "render " + count);
        }
        check(ConfigBackupPolicy.inferScopeCountFromEncoded("1,2,3", "4,5,6") == -1, "unknown encoded -> -1");

        // 5. migrateModuleScopes
        int disableBit24 = ALL_25 & ~(1 << 24);
        check(ConfigBackupPolicy.migrateModuleScopes(disableBit24, 25, 25, ALL_25) == disableBit24,
                "v6 (25) preserves explicit disable of bit 24");
        int v5All = (1 << 24) - 1;
        check(ConfigBackupPolicy.migrateModuleScopes(v5All, 24, 25, ALL_25) == ALL_25,
                "v5 (24) enables bit 24");
        int v5MinusBit0 = v5All & ~1;
        check(ConfigBackupPolicy.migrateModuleScopes(v5MinusBit0, 24, 25, ALL_25) == (ALL_25 & ~1),
                "v5 (24) keeps bit 0 off and enables bit 24");
        int v4All = (1 << 23) - 1;
        check(ConfigBackupPolicy.migrateModuleScopes(v4All, 23, 25, ALL_25) == ALL_25,
                "v4 (23) enables bits 23..24");
        int v3WithSettings = (1 << 20) - 1;
        check(ConfigBackupPolicy.migrateModuleScopes(v3WithSettings, 20, 25, ALL_25) == ALL_25,
                "v3 (20) with settings bit 1 enables bits 20..24");
        int v3WithoutSettings = v3WithSettings & ~(1 << 1);
        check(ConfigBackupPolicy.migrateModuleScopes(v3WithoutSettings, 20, 25, ALL_25) == v3WithoutSettings,
                "v3 (20) without settings bit 1 keeps high bits off");
        int v2WithSettings = (1 << 17) - 1;
        check(ConfigBackupPolicy.migrateModuleScopes(v2WithSettings, 17, 25, ALL_25) == ALL_25,
                "v2 (17) with settings bit 1 enables bits 17..24");
        int v2WithoutSettings = v2WithSettings & ~(1 << 1);
        check(ConfigBackupPolicy.migrateModuleScopes(v2WithoutSettings, 17, 25, ALL_25) == v2WithoutSettings,
                "v2 (17) without settings bit 1 keeps high bits off");
        check(ConfigBackupPolicy.migrateModuleScopes(0x3f, 6, 25, ALL_25) == ALL_25,
                "legacy 6 all -> all 25");
        check(ConfigBackupPolicy.migrateModuleScopes(0, 6, 25, ALL_25) == 0,
                "legacy 6 none -> 0");
        int legacySysUiOnly = 1;
        check(ConfigBackupPolicy.migrateModuleScopes(legacySysUiOnly, 6, 25, ALL_25) == (1 | (1 << 6)),
                "legacy 6 systemui only -> bit 0 + bit 6");

        // 6. sanitizeIconRules
        check("".equals(ConfigBackupPolicy.sanitizeIconRules(null)), "null rules -> empty");
        check("".equals(ConfigBackupPolicy.sanitizeIconRules("")), "empty rules -> empty");
        String dirty = " com.foo.bar=1 , invalid!pkg=1, com.ok.app=2.3, bad=9, a.b=0.4, x.y_1=0, , c.d=1.0 ";
        check("com.foo.bar=1,com.ok.app=2.3,x.y_1=0,c.d=1.0".equals(ConfigBackupPolicy.sanitizeIconRules(dirty)),
                "sanitizeIconRules filters dirty items");
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            if (i > 0) huge.append(',');
            huge.append("com.example.longpackagename.app").append(i).append("=1.2");
        }
        String sanitizedHuge = ConfigBackupPolicy.sanitizeIconRules(huge.toString());
        check(sanitizedHuge.length() <= ConfigBackupPolicy.MAX_ICON_RULES_LENGTH,
                "sanitizeIconRules truncates to <= 16000");
        check(!sanitizedHuge.isEmpty() && !sanitizedHuge.endsWith(","),
                "sanitizeIconRules truncated cleanly without trailing comma");

        // 7. normalizeLockActiveLogo
        check("".equals(ConfigBackupPolicy.normalizeLockActiveLogo(null, BRANDS)), "null logo");
        check("".equals(ConfigBackupPolicy.normalizeLockActiveLogo("   ", BRANDS)), "blank logo");
        check("".equals(ConfigBackupPolicy.normalizeLockActiveLogo("upload", BRANDS)), "upload downgraded to empty");
        check("".equals(ConfigBackupPolicy.normalizeLockActiveLogo("UPLOAD", BRANDS)), "UPLOAD downgraded to empty");
        check("".equals(ConfigBackupPolicy.normalizeLockActiveLogo("UnknownBrand", BRANDS)), "unknown brand");
        check("OnePlus".equals(ConfigBackupPolicy.normalizeLockActiveLogo(" OnePlus ", BRANDS)), "valid brand");
        check("HUAWEI".equals(ConfigBackupPolicy.normalizeLockActiveLogo("HUAWEI", BRANDS)), "valid HUAWEI");

        // 8. normalizeShortcutAction
        check("".equals(ConfigBackupPolicy.normalizeShortcutAction(null, ACTIONS)), "null shortcut");
        check("".equals(ConfigBackupPolicy.normalizeShortcutAction(" ", ACTIONS)), "blank shortcut");
        check("".equals(ConfigBackupPolicy.normalizeShortcutAction("unknown_action", ACTIONS)), "invalid shortcut");
        check("flashlight".equals(ConfigBackupPolicy.normalizeShortcutAction(" flashlight ", ACTIONS)), "valid shortcut");
        check("pictorial".equals(ConfigBackupPolicy.normalizeShortcutAction("pictorial", ACTIONS)), "valid pictorial");

        // 9. surfaceUsesCustomBackground & stripCustomBackgroundFromSurfaceEncoded
        String noCustom = buildSurface(25, 2, 1, 3, -1, -1, true);
        check(!ConfigBackupPolicy.surfaceUsesCustomBackground(noCustom), "no custom bg detected");
        check(noCustom.equals(ConfigBackupPolicy.stripCustomBackgroundFromSurfaceEncoded(noCustom)),
                "strip no-op when no custom bg");

        String globalCustom = buildSurface(25, 2, 4, 3, -1, -1, true);
        check(ConfigBackupPolicy.surfaceUsesCustomBackground(globalCustom), "global custom bg detected");
        String strippedGlobal = ConfigBackupPolicy.stripCustomBackgroundFromSurfaceEncoded(globalCustom);
        check(!ConfigBackupPolicy.surfaceUsesCustomBackground(strippedGlobal), "global custom bg stripped");
        check(strippedGlobal.equals(buildSurface(25, 2, 0, 3, -1, -1, true)),
                "global custom bg replaced with 0 preserving cards and params");

        String scopeCustom = buildSurface(25, 2, 1, 3, -1, 5, false);
        check(ConfigBackupPolicy.surfaceUsesCustomBackground(scopeCustom), "scope custom bg detected");
        String strippedScope = ConfigBackupPolicy.stripCustomBackgroundFromSurfaceEncoded(scopeCustom);
        check(!ConfigBackupPolicy.surfaceUsesCustomBackground(strippedScope), "scope custom bg stripped");
        String[] origFields = scopeCustom.split(",", -1);
        String[] newFields = strippedScope.split(",", -1);
        check(origFields.length == newFields.length, "field count preserved");
        check("0".equals(newFields[2 + 5 * 2 + 1]), "scope 5 bg reset to 0");
        check("3".equals(newFields[2 + 5 * 2]), "scope 5 cards untouched");
        check("110".equals(newFields[newFields.length - 1]), "trailing params untouched");

        String bothCustom = buildSurface(25, 3, 4, 2, 1, 12, true);
        String strippedBoth = ConfigBackupPolicy.stripCustomBackgroundFromSurfaceEncoded(bothCustom);
        String[] bothFields = strippedBoth.split(",", -1);
        check("3".equals(bothFields[0]) && "0".equals(bothFields[1]), "global cards untouched, bg -> 0");
        check("2".equals(bothFields[2 + 12 * 2]) && "0".equals(bothFields[2 + 12 * 2 + 1]), "scope 12 cards untouched, bg -> 0");
        check("24".equals(bothFields[bothFields.length - 1]), "7th blurRadius param untouched");

        // 10. Additional fallback/edge checks
        check(ConfigBackupPolicy.migrateModuleScopes(disableBit24, 0, 25, ALL_25) == disableBit24,
                "savedScopeCount 0 keeps masked raw value");
        check(ConfigBackupPolicy.inferScopeCountFromEncoded("bad", buildRender(20)) == 20,
                "inferScopeCountFromEncoded falls back to render when surface invalid");
        check("bad".equals(ConfigBackupPolicy.stripCustomBackgroundFromSurfaceEncoded("bad")),
                "stripCustomBackgroundFromSurfaceEncoded preserves unrecognized input");

        // 11. sanitizeCustomWallpaperId
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId(null)), "null wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("")), "empty wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("   ")), "blank wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId(".")), "dot wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("../secret")), "traversal wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("a/b")), "slash wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("a\\b")), "backslash wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("bad\0id")), "nul wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("bad\nid")), "newline wallpaper id");
        check("".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("a".repeat(129))), "overlong wallpaper id");
        check("wp_1700000000".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId(" wp_1700000000 ")),
                "trimmed valid wallpaper id");
        check("theme_page_42_1700000000".equals(ConfigBackupPolicy.sanitizeCustomWallpaperId("theme_page_42_1700000000")),
                "theme page wallpaper id");

        System.out.println("ConfigBackupPolicyTest: all cases passed");
    }
}
