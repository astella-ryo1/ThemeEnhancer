package io.github.notificationglass;

import android.content.Context;
import android.net.Uri;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class ThemePreferences {
    static final String CUSTOM_THEME_ID = "AD210034B4CB404E912E424B3329CBBA";
    static final String LOCAL_THEME_ID = "local_" + CUSTOM_THEME_ID;
    static final Set<String> CUSTOM_THEME_WHITELIST = Set.of(CUSTOM_THEME_ID, LOCAL_THEME_ID);
    private static final File THEME_CONFIG = new File("/data/theme/config");
    private record ThemeState(long modified, long length, boolean applied, String wallpaperId, String systemUuid) {}
    private static volatile ThemeState cachedTheme = new ThemeState(Long.MIN_VALUE, -1, false, "", "");
    private static volatile long cachedIconConfigModified = Long.MIN_VALUE;
    private static volatile long cachedIconConfigLength = -1L;
    private static volatile String cachedIconSystemUuid = "";
    private static volatile boolean cachedIconPackFromCustomTheme;
    static final String KEY_UX_ICON_CONFIG = "key_ux_icon_config";
    static final String KEY_ICON_PACK_NAME = "icon_pack_name";
    static final String KEY_THEME_UUID = "persist.sys.oppo.theme_uuid";
    static final String KEY_LAUNCHER_THEME_FLAG = "launcher_theme_flag";
    static final String KEY_UXICON_CONFIG_VERSION = "uxicon.config_version";
    private static final String KEY = "io.github.notificationglass.dark_theme";
    private static final String BANNER_KEY = "io.github.notificationglass.banner_sync";
    private static final String FLUID_CLOUD_GLASS = "io.github.notificationglass.fluid_cloud_glass";
    private static final String LOCK_NOTIFICATION_GLASS = "io.github.notificationglass.lock_notification_glass";
    private static final String FLUID_CLOUD_STYLE = "io.github.notificationglass.fluid_cloud_style";
    private static final String LOCK_ISLAND_STYLE = "io.github.notificationglass.lock_island_style";
    static final int FLUID_CLOUD_STYLE_DEFAULT = 0;
    static final int FLUID_CLOUD_STYLE_SYSTEM = 1;
    static final int FLUID_CLOUD_STYLE_FLAT_GLASS = 2;
    static final int FLUID_CLOUD_STYLE_LIQUID_GLASS = 3;
    private static final String VOLUME_STYLE = "io.github.notificationglass.volume_style";
    static final int VOLUME_STYLE_DEFAULT = 0;
    static final int VOLUME_STYLE_GRADIENT = 1;
    static final int VOLUME_STYLE_COLOR = 2;
    static final int VOLUME_STYLE_GLASS = 3;
    static final int VOLUME_STYLE_LIQUID_GLASS = 4;
    static final int VOLUME_STYLE_FLAT_GLASS = 5;
    static final int VOLUME_STYLE_FLAT_LIQUID_GLASS = 6;
    private static final String POWER_SLIDER_STYLE = "io.github.notificationglass.power_slider_style";
    static final int POWER_SLIDER_DEFAULT = 0;
    static final int POWER_SLIDER_COLOR = 1;
    static final int POWER_SLIDER_GLASS = 2;
    static final int POWER_SLIDER_FLAT_GLASS = 3;
    private static final String ICON_STYLE = "io.github.notificationglass.icon_style";
    static final int ICON_STYLE_DEFAULT = 0;
    static final int ICON_STYLE_GRADIENT = 1;
    static final int ICON_STYLE_GLASS = 2;
    private static final String THIRD_PARTY_ICON_RADIUS = "io.github.notificationglass.third_party_icon_radius";
    static final int THIRD_PARTY_ICON_RADIUS_DEFAULT = 0;
    static final int THIRD_PARTY_ICON_RADIUS_MAX = 25;
    private static final String THIRD_PARTY_ICON_CROP = "io.github.notificationglass.third_party_icon_crop";
    static final float THIRD_PARTY_ICON_CROP_MIN = 0.5f;
    static final float THIRD_PARTY_ICON_CROP_MAX = 1.0f;
    static final float THIRD_PARTY_ICON_CROP_DEFAULT = 1.0f;
    private static final String THIRD_PARTY_ICON_SCALE = "io.github.notificationglass.third_party_icon_scale";
    static final float THIRD_PARTY_ICON_SCALE_MIN = 0.5f;
    static final float THIRD_PARTY_ICON_SCALE_MAX = 1.3f;
    static final float THIRD_PARTY_ICON_SCALE_DEFAULT = 1.0f;
    private static final String THIRD_PARTY_ICON_REMOVE_BG = "io.github.notificationglass.third_party_icon_remove_bg";
    private static final String THIRD_PARTY_ICON_TINT = "io.github.notificationglass.third_party_icon_tint";
    static final int THIRD_PARTY_ICON_TINT_OFF = 0;
    static final int THIRD_PARTY_ICON_TINT_GLOSS = 1;
    static final int THIRD_PARTY_ICON_TINT_GRADIENT = 2;
    static final int THIRD_PARTY_ICON_TINT_BOTH = THIRD_PARTY_ICON_TINT_GLOSS | THIRD_PARTY_ICON_TINT_GRADIENT;
    static final int THIRD_PARTY_ICON_TINT_ON = THIRD_PARTY_ICON_TINT_GLOSS;
    private static final String THIRD_PARTY_ICON_GLOSS_STRENGTH =
            "io.github.notificationglass.third_party_icon_gloss_strength";
    static final int THIRD_PARTY_ICON_GLOSS_STRENGTH_MIN = 0;
    static final int THIRD_PARTY_ICON_GLOSS_STRENGTH_MAX = 150;
    static final int THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT = 100;
    private static final String THIRD_PARTY_ICON_GRADIENT_STRENGTH =
            "io.github.notificationglass.third_party_icon_gradient_strength";
    static final int THIRD_PARTY_ICON_GRADIENT_STRENGTH_MIN = 0;
    static final int THIRD_PARTY_ICON_GRADIENT_STRENGTH_MAX = 150;
    static final int THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT = 100;
    private static final String THIRD_PARTY_ICON_GRADIENT_HUE =
            "io.github.notificationglass.third_party_icon_gradient_hue";
    static final int THIRD_PARTY_ICON_GRADIENT_HUE_MIN = 0;
    static final int THIRD_PARTY_ICON_GRADIENT_HUE_MAX = 360;
    static final int THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT = 0;
    private static final String WALLPAPER_EFFECT = "io.github.notificationglass.wallpaper_effect";
    static final int WALLPAPER_EFFECT_DEFAULT = 0;
    static final int WALLPAPER_EFFECT_FOLLOW = 1;
    static final int WALLPAPER_EFFECT_BUTTERFLY = 2;
    static final int WALLPAPER_EFFECT_STARS = 3;
    private static final String THEME_DYNAMIC_EFFECT = "33d273715c7549";
    private static final String QS_CORNER_RADIUS = "io.github.notificationglass.qs_corner_radius";
    static final int QS_CORNER_DEFAULT = 0;
    static final int QS_CORNER_MAX = 36;
    private static final String LOCK_FOLLOW = "io.github.notificationglass.lock_follow_items";
    static final int FOLLOW_WALLPAPER = 1;
    static final int FOLLOW_BANNER = 1 << 1;
    static final int FOLLOW_COLOR = 1 << 2;
    static final int FOLLOW_CHARGING = 1 << 3;
    static final int FOLLOW_ALL = FOLLOW_WALLPAPER | FOLLOW_BANNER | FOLLOW_COLOR | FOLLOW_CHARGING;
    private static final String CHIBI_CHARGE = "io.github.notificationglass.chibi_charge";
    private static final String LOCK_THEME_CHARGING = "io.github.notificationglass.lock_theme_charging";
    private static final String CHARACTER_ART = "io.github.notificationglass.character_art";
    private static final String AUTO_BRIGHTNESS_DIM = "io.github.notificationglass.auto_brightness_dim";
    private static final String MUTE_VOLUME_DIM = "io.github.notificationglass.mute_volume_dim";
    private static final String LARGE_TILE_GLOW = "io.github.notificationglass.large_tile_glow";
    private static final String TILE_LIQUID_GLASS = "io.github.notificationglass.tile_liquid_glass";
    private static final String SLIDER_LIQUID_EFFECT = "io.github.notificationglass.slider_liquid_effect";
    private static final String TILE_BLUR_STYLE = "io.github.notificationglass.tile_blur_style";
    private static final String PHONE_ART = "io.github.notificationglass.phone_art";
    private static final String CHIBI_WALLPAPER_ENABLED = "io.github.notificationglass.chibi_wallpaper_enabled";
    private static final String CHIBI_WALLPAPER_FOLLOW = "io.github.notificationglass.chibi_wallpaper_follow";
    private static final String GLOBAL_ADAPTATION = "io.github.notificationglass.global_adaptation";
    private static final String DISABLE_FLAG_SECURE = "io.github.notificationglass.disable_flag_secure";
    private static final String DISABLE_SCREEN_RECORD_PROTECT =
            "io.github.notificationglass.disable_screen_record_protect";
    private static final String PAGE_PRESET_WALLPAPER = "io.github.notificationglass.page_preset_wallpaper";
    private static final String PAGE_CUSTOM_WALLPAPER_ID = "io.github.notificationglass.page_custom_wallpaper_id";
    private static final String DESKTOP_BG_MODE = "io.github.notificationglass.desktop_bg_mode";
    private static final String DESKTOP_BG_PRESET = "io.github.notificationglass.desktop_bg_preset";
    private static final String DESKTOP_BG_CUSTOM_ID = "io.github.notificationglass.desktop_bg_custom_id";
    private static final String FINGERPRINT_THEME = "io.github.notificationglass.fingerprint_theme";
    private static final String FINGERPRINT_THEME_STYLE = "io.github.notificationglass.fingerprint_theme_style";
    private static final String FINGERPRINT_ACCENT_FOLLOW = "io.github.notificationglass.fingerprint_accent_follow";
    private static final String OTA_CARD = "io.github.notificationglass.ota_card";
    private static final String BROWSER_HIDE_SEARCH_CARD = "io.github.notificationglass.browser_hide_search_card";
    private static final String CARD_CLOCK_THEME_GRADIENT =
            "io.github.notificationglass.card_clock_theme_gradient";
    private static final String MODULE = "io.github.notificationglass.module_modifications";
    private static final String CONTROL_CENTER = "io.github.notificationglass.qs_theme";
    private static final String ONGOING = "io.github.notificationglass.ongoing_snowflakes";
    private static final String NOTIFICATION_DARK_SOLID = "io.github.notificationglass.notification_dark_solid";
    private static final String SCOPES = "io.github.notificationglass.modification_scopes";
    private static final int MOD_SCOPES_V6_FLAG = 1 << 26;
    private static final int MOD_SCOPES_V5_FLAG = 1 << 27;
    private static final int MOD_SCOPES_V4_FLAG = 1 << 28;
    private static final int MOD_SCOPES_V3_FLAG = 1 << 29;
    private static final int MOD_SCOPES_V2_FLAG = 1 << 30;
    private static final int V2_SCOPES = (1 << 17) - 1;
    static final int LEGACY_SCOPE_COUNT = 6;
    static final int V3_SCOPE_COUNT = 20;
    private static final int V3_SCOPES = (1 << V3_SCOPE_COUNT) - 1;
    static final int V4_SCOPE_COUNT = 23;
    private static final int V4_SCOPES = (1 << V4_SCOPE_COUNT) - 1;
    static final int V5_SCOPE_COUNT = 24;
    private static final int V5_SCOPES = (1 << V5_SCOPE_COUNT) - 1;
    static final int SCOPE_COUNT = 25;
    static final int ALL_MODIFICATION_SCOPES = (1 << SCOPE_COUNT) - 1;
    static final List<String> THEME_LOCK_SCOPE_PACKAGES = List.of(
            UxDesignApplyGuard.PACKAGE,
            ThemeStoreApplyGuard.PACKAGE
    );
    static final int TOTAL_APP_SCOPE_COUNT = SCOPE_COUNT + THEME_LOCK_SCOPE_PACKAGES.size();
    static final int THEME_LOCK_SCOPES_MASK = ((1 << THEME_LOCK_SCOPE_PACKAGES.size()) - 1) << SCOPE_COUNT;
    static final String TESTED_DEVICE_MODEL = "PYK110";
    static final String TESTED_BUILD_DISPLAY = "PYK110_17.0.1.201(CN01)";

    static boolean isTestedDeviceBuild(String model, String display) {
        return TESTED_DEVICE_MODEL.equals(model) && TESTED_BUILD_DISPLAY.equals(display);
    }

    static String formatScopeHealthTagline(int totalCount, int checkedCount,
            boolean probeReceived, boolean moduleActive, int invalidCount) {
        if (!probeReceived) {
            return "共 " + totalCount + " 项 · 已选 " + checkedCount + " · 检测中";
        }
        if (!moduleActive) {
            return "共 " + totalCount + " 项 · 已选 " + checkedCount + " · 待激活";
        }
        int activeCount = Math.max(0, checkedCount - Math.max(0, invalidCount));
        return "共 " + totalCount + " 项 · 已选 " + checkedCount + " · 生效 " + activeCount;
    }

    static boolean shouldAlertInvalidScopes(boolean allowDialog, boolean probeReceived,
            boolean moduleActive, int effectiveInvalid, int lastAlertedInvalidMask) {
        return allowDialog && probeReceived && moduleActive
                && effectiveInvalid != 0 && effectiveInvalid != lastAlertedInvalidMask;
    }

    static boolean shouldShowPhoneFirstRebootGuide(boolean phoneResponded, boolean phoneEverConfirmed) {
        return !phoneResponded && !phoneEverConfirmed;
    }

    static String phoneFirstRebootDialogMessage(boolean otherScopesRestarted) {
        String base = "「电话服务」属于系统常驻进程，首次启用或刚勾选作用域时无法通过热重启注入，请重启一次手机使其生效（同时确认已在 LSPosed 中勾选「电话服务」）。";
        return otherScopesRestarted
                ? "其余所选作用域已正常重启。\n\n" + base
                : base;
    }

    static String phoneRestartFallbackMessage(boolean phoneEverConfirmed) {
        return phoneEverConfirmed
                ? "电话服务暂未生效，请确认已在 LSPosed 勾选「电话服务」或重启手机重试。"
                : "电话服务首次注入需重启一次手机方可生效。";
    }

    static boolean isModuleSwitchAvailable(boolean waiting, boolean moduleActive, boolean customThemeActive) {
        return !waiting && moduleActive && customThemeActive;
    }

    static String formatModuleEnabledNote(boolean probeReceived, boolean moduleActive,
            boolean customThemeActive, boolean moduleChecked) {
        if (!probeReceived) {
            return "正在检测模块状态…";
        }
        if (!moduleActive) {
            return "模块未激活 · 请在 LSPosed 启用并重启系统界面";
        }
        if (!customThemeActive) {
            return "主题未适配 · 请先切换至 R17 洛天依主题";
        }
        return moduleChecked ? "主题已适配 · 模块已生效" : "主题已适配 · 开启即可生效";
    }

    static String disabledModuleSwitchHint(boolean probeReceived, boolean moduleActive, boolean customThemeActive) {
        if (!probeReceived) {
            return null;
        }
        if (!moduleActive) {
            return "请先在 LSPosed 启用模块、勾选「系统界面」并重启系统界面或手机";
        }
        if (!customThemeActive) {
            return "当前仅适配 R17 洛天依主题，请点击下方「主题管理页面」切换后再开启";
        }
        return null;
    }

    static String formatCurrentThemeNote(String themeName, boolean customThemeActive) {
        String safeName = themeName == null || themeName.isBlank() ? "默认主题" : themeName;
        return customThemeActive
                ? "当前主题：" + safeName
                : "当前：" + safeName + "（需切换 R17 洛天依主题）";
    }

    static boolean shouldShowUnactivatedGuide(boolean probeReceived, boolean moduleActive) {
        return probeReceived && !moduleActive;
    }

    static String unactivatedGuideMessage() {
        return "请先在 LSPosed 启用模块并勾选推荐作用域，再点击下方重启系统界面激活（系统框架与电话服务将在下次重启手机后注入）。";
    }
    // Bit order matches res/values/arrays.xml xposed_scope.
    private static final List<String> MODIFICATION_PACKAGES = List.of(
            "com.android.systemui", "com.android.settings", "com.android.contacts", "com.android.mms",
            "com.android.incallui", "com.heytap.browser", DesktopWallpaperArt.PACKAGE, PhoneSettingsBackgrounds.PACKAGE,
            SubSettingsBackgrounds.PKG_WIRELESS, SubSettingsBackgrounds.PKG_NOTIFICATION, SubSettingsBackgrounds.PKG_SOS,
            SubSettingsBackgrounds.PKG_WELLBEING, SubSettingsBackgrounds.PKG_BATTERY, SubSettingsBackgrounds.PKG_SECURITY,
            SubSettingsBackgrounds.PKG_LINKER, SubSettingsBackgrounds.PKG_AI, SubSettingsBackgrounds.PKG_MANUAL,
            SubSettingsBackgrounds.PKG_ACCOUNT, SubSettingsBackgrounds.PKG_CLOUD, SubSettingsBackgrounds.PKG_WALLET,
            SubSettingsBackgrounds.PKG_MULTIAPP, SubSettingsBackgrounds.PKG_INSTANT,
            SubSettingsBackgrounds.PKG_PERMISSION_CONTROLLER, GlobalIconStyle.LAUNCHER_PACKAGE,
            WallpapersApplyGuard.PACKAGE);
    private static final String LOCK_SHORTCUTS = "io.github.notificationglass.lock_shortcuts";
    private static final String LOCK_BOUNCER_WALLPAPER = "io.github.notificationglass.lock_bouncer_wallpaper";
    private static final String LOCK_PAGE_BG_SYNC = "io.github.notificationglass.lock_page_bg_sync";
    private static final String LOCK_CARD_SHIFT = "io.github.notificationglass.lock_card_shift";
    private static final String LOCK_BLANK_TAP_SWITCH = "io.github.notificationglass.lock_blank_tap_switch";
    private static final String LOCK_BLANK_TAP_PAGES = "io.github.notificationglass.lock_blank_tap_pages";
    private static final String LOCK_HIGH_REFRESH_RATE = "io.github.notificationglass.lock_high_refresh_rate";
    private static final String LOCK_CYCLIC_SWIPE = "io.github.notificationglass.lock_cyclic_swipe";
    private static final String LOCK_CUSTOM_PAGE = "io.github.notificationglass.lock_custom_page";
    private static final String LOCK_CUSTOM_PAGE_BG_SYNC = "io.github.notificationglass.lock_custom_page_bg_sync";
    private static final String LOCK_CUSTOM_PAGE_ACTIVE = "io.github.notificationglass.lock_custom_page_active";
    private static final String LOCK_CUSTOM_AOD_APPLIED = "io.github.notificationglass.lock_custom_aod_applied";
    private static final String LOCK_CUSTOM_AOD_BACKUP = "io.github.notificationglass.lock_custom_aod_backup";
    private static final String LOCK_PANORAMIC_AOD = "io.github.notificationglass.lock_panoramic_aod";
    private static final String LOCK_PANORAMIC_AOD_APPLIED = "io.github.notificationglass.lock_panoramic_aod_applied";
    private static final String LOCK_PANORAMIC_AOD_BACKUP = "io.github.notificationglass.lock_panoramic_aod_backup";
    private static final String LOCK_ENTRY_ANIMATION = "io.github.notificationglass.lock_entry_animation";
    private static final String LOCK_WIDGET_STYLE_FOLLOW = "io.github.notificationglass.lock_widget_style_follow";
    static final String SYSTEM_AOD_SWITCH_KEY = "Setting_AodSwitchEnable";
    static final String SYSTEM_AOD_ENABLE_KEY = "Setting_AodEnable";
    static final String SYSTEM_DOZE_ENABLED_KEY = "doze_enabled";
    private static final String LOCK_SYSTEM_APPLY_GUARD = "io.github.notificationglass.lock_system_apply_guard";
    private static final String SYSTEM_LOCK_STYLE_ID = "io.github.notificationglass.system_lock_style_id";
    private static final String LOCK_PAGE_ORDER = "io.github.notificationglass.lock_page_order";
    static final int LOCK_PAGE_CARD = 0;
    static final int LOCK_PAGE_PORTRAIT = 1;
    static final int LOCK_PAGE_SYSTEM = 2;
    static final int LOCK_BLANK_TAP_ALL = (1 << LOCK_PAGE_CARD) | (1 << LOCK_PAGE_PORTRAIT) | (1 << LOCK_PAGE_SYSTEM);
    static final String DEFAULT_LOCK_PAGE_ORDER = "0,1,2";

    record ModuleOptions(boolean enabled, Style style) {}

    static Uri moduleUri() {
        return Settings.Global.getUriFor(MODULE);
    }

    static Uri scopesUri() {
        return Settings.Global.getUriFor(SCOPES);
    }

    static int readScopes(Context context) {
        int raw;
        try {
            raw = Settings.Global.getInt(context.getContentResolver(), SCOPES, -1);
        } catch (RuntimeException unavailable) {
            return ALL_MODIFICATION_SCOPES;
        }
        if (raw < 0) {
            return ALL_MODIFICATION_SCOPES;
        }
        if ((raw & MOD_SCOPES_V6_FLAG) != 0) {
            return raw & ALL_MODIFICATION_SCOPES;
        }
        if ((raw & MOD_SCOPES_V5_FLAG) != 0) {
            int v5 = raw & V5_SCOPES;
            return v5 | (ALL_MODIFICATION_SCOPES & ~V5_SCOPES);
        }
        if ((raw & MOD_SCOPES_V4_FLAG) != 0) {
            int v4 = raw & V4_SCOPES;
            return v4 | (ALL_MODIFICATION_SCOPES & ~V4_SCOPES);
        }
        if ((raw & MOD_SCOPES_V3_FLAG) != 0) {
            int v3 = raw & V3_SCOPES;
            return v3 | ((v3 & (1 << 1)) != 0 ? ALL_MODIFICATION_SCOPES & ~V3_SCOPES : 0);
        }
        if ((raw & MOD_SCOPES_V2_FLAG) != 0) {
            int v2 = raw & V2_SCOPES;
            return v2 | ((v2 & (1 << 1)) != 0 ? ALL_MODIFICATION_SCOPES & ~V2_SCOPES : 0);
        }
        int legacy = raw & LockWallpaper.ALL;
        int wallpaper = legacy != 0 ? 1 << 6 : 0;
        int phone = (legacy & (1 << 2)) << 5;
        int subSettings = (legacy & (1 << 1)) != 0 ? ALL_MODIFICATION_SCOPES & ~0xff : 0;
        return legacy | wallpaper | phone | subSettings;
    }

    static boolean writeScopes(Context context, int mask) {
        int encoded = MOD_SCOPES_V6_FLAG | (mask & ALL_MODIFICATION_SCOPES);
        try {
            return Settings.Global.getInt(context.getContentResolver(), SCOPES, -1) == encoded
                    || Settings.Global.putInt(context.getContentResolver(), SCOPES, encoded);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static List<String> modificationPackages() {
        return MODIFICATION_PACKAGES;
    }

    static int modificationScopeIndex(String pkg) {
        if (pkg == null) {
            return -1;
        }
        String canonical = SubSettingsBackgrounds.canonicalScopePackage(pkg);
        return MODIFICATION_PACKAGES.indexOf(canonical);
    }

    static <T> void expandLegacyScopes(List<T> slots, T wallpaper) {
        slots.add(wallpaper);
        slots.add(slots.get(2));
        expandSettingsScopes(slots);
    }

    static <T> void expandSettingsScopes(List<T> slots) {
        T settings = slots.get(1);
        while (slots.size() < SCOPE_COUNT) {
            slots.add(settings);
        }
    }

    static boolean packageEnabled(Context context, RenderOptions appearance, String pkg) {
        return scopeEnabled(context, appearance, modificationScopeIndex(pkg));
    }

    static boolean scopeEnabled(Context context, RenderOptions appearance, int scopeIndex) {
        return !appearance.perScope() || scopeIndex >= 0 && scopeIndex < MODIFICATION_PACKAGES.size()
                && (readScopes(context) & (1 << scopeIndex)) != 0;
    }

    static boolean isCustomThemeApplied() {
        return themeState().applied();
    }

    static String wallpaperThemeId() {
        return themeState().wallpaperId();
    }

    static String readSystemThemeUuid() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object appObj = at.getMethod("currentApplication").invoke(null);
            if (!(appObj instanceof Context app)) {
                return "";
            }
            android.content.ContentResolver cr = app.getContentResolver();
            if (cr == null) {
                return "";
            }
            String uuid = Settings.System.getString(cr, KEY_THEME_UUID);
            if (uuid == null || uuid.isEmpty()) {
                uuid = Settings.Secure.getString(cr, KEY_THEME_UUID);
            }
            return uuid == null ? "" : uuid.trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static ThemeState themeState() {
        long modified = THEME_CONFIG.lastModified();
        long length = THEME_CONFIG.length();
        String systemUuid = readSystemThemeUuid();
        ThemeState state = cachedTheme;
        if (modified == state.modified() && length == state.length() && systemUuid.equals(state.systemUuid())) {
            return state;
        }
        if (length > 0) {
            try {
                JSONObject data = new JSONObject(new String(
                        Files.readAllBytes(THEME_CONFIG.toPath()), StandardCharsets.UTF_8));
                JSONArray lockArray = data.optJSONArray("lock");
                JSONArray otherArray = data.optJSONArray("other");
                String lock = customThemeId(lockArray);
                String other = customThemeId(otherArray);
                String wallpaper = customThemeId(data.optJSONArray("wallpaper"));
                if (wallpaper.isEmpty()) wallpaper = lock.isEmpty() ? other : lock;
                boolean applied = !lock.isEmpty() || !other.isEmpty();
                // ColorOS ThemeApplyService writes empty lock/other arrays on whole-theme apply (applyType=3)
                // while updating persist.sys.oppo.theme_uuid to the applied theme's UUID.
                boolean configArraysEmpty = (lockArray == null || lockArray.length() == 0)
                        && (otherArray == null || otherArray.length() == 0);
                if (!applied && configArraysEmpty && CUSTOM_THEME_WHITELIST.contains(systemUuid)) {
                    applied = true;
                    wallpaper = systemUuid;
                }
                state = new ThemeState(modified, length, applied, wallpaper, systemUuid);
                cachedTheme = state;
                return state;
            } catch (Exception unavailable) {
                // ColorOS may still be replacing config. Retry on the next read.
                return new ThemeState(modified, length, false, "", systemUuid);
            }
        }
        if (CUSTOM_THEME_WHITELIST.contains(systemUuid)) {
            return cachedTheme = new ThemeState(modified, length, true, systemUuid, systemUuid);
        }
        return cachedTheme = new ThemeState(modified, length, false, "", systemUuid);
    }

    private static String customThemeId(JSONArray entries) {
        for (int i = 0; entries != null && i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("fromPkg");
            if (CUSTOM_THEME_WHITELIST.contains(id)) return id;
        }
        return "";
    }

    static boolean isIconPackFromCustomTheme() {
        long modified = THEME_CONFIG.lastModified();
        long length = THEME_CONFIG.length();
        String systemUuid = readSystemThemeUuid();
        if (modified == cachedIconConfigModified && length == cachedIconConfigLength
                && systemUuid.equals(cachedIconSystemUuid)) {
            return cachedIconPackFromCustomTheme;
        }
        boolean matched = false;
        try {
            if (THEME_CONFIG.isFile() && length > 0) {
                String raw = new String(Files.readAllBytes(THEME_CONFIG.toPath()), StandardCharsets.UTF_8);
                JSONObject data = new JSONObject(raw);
                JSONArray icons = data.optJSONArray("icons");
                if (icons != null && icons.length() > 0) {
                    int validCount = 0;
                    boolean allCustom = true;
                    for (int i = 0; i < icons.length(); i++) {
                        JSONObject item = icons.optJSONObject(i);
                        if (item == null) {
                            continue;
                        }
                        validCount++;
                        if (!CUSTOM_THEME_WHITELIST.contains(item.optString("fromPkg"))) {
                            allCustom = false;
                            break;
                        }
                    }
                    matched = validCount > 0 && allCustom;
                } else if (CUSTOM_THEME_WHITELIST.contains(systemUuid)) {
                    matched = true;
                }
            } else if (CUSTOM_THEME_WHITELIST.contains(systemUuid)) {
                matched = true;
            }
        } catch (Exception unavailable) {
            return false;
        }
        cachedIconConfigModified = modified;
        cachedIconConfigLength = length;
        cachedIconSystemUuid = systemUuid;
        cachedIconPackFromCustomTheme = matched;
        return matched;
    }

    static String readCurrentThemeName(Context context) {
        if (context != null) {
            try {
                String raw = Settings.System.getString(
                        context.getContentResolver(), "current_wallpaper_name");
                if (raw != null && !raw.isEmpty()) {
                    int idx = raw.indexOf("InnerTheme:");
                    if (idx >= 0) {
                        String parsed = raw.substring(idx + "InnerTheme:".length()).trim();
                        if (!parsed.isEmpty()) {
                            return parsed;
                        }
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (isCustomThemeApplied()) {
            return "定制主题";
        }
        if (context != null) {
            try {
                String unlockPkg = Settings.System.getString(
                        context.getContentResolver(), WallpapersApplyGuard.UNLOCK_CHANGE_PKG);
                if (unlockPkg != null && !unlockPkg.isEmpty()
                        && !WallpapersApplyGuard.SYSTEM_UI_PKG.equals(unlockPkg)) {
                    return "第三方主题";
                }
            } catch (RuntimeException ignored) {
            }
        }
        return "系统默认主题";
    }

    static boolean isModuleEffective(Context context) {
        return isCustomThemeApplied() && readModule(context).enabled();
    }

    static boolean modificationsEnabled(Context context) {
        return isModuleEffective(context)
                && packageEnabled(context, RenderOptions.read(context), context.getPackageName());
    }

    static boolean readLockShortcuts(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_SHORTCUTS));
    }

    static boolean writeLockShortcuts(Context context, boolean value) {
        return write(context, LOCK_SHORTCUTS, value);
    }

    static ModuleOptions readModule(Context context) {
        if (context != null) {
            try {
                String value = Settings.Global.getString(context.getContentResolver(), MODULE);
                if (value != null && value.length() > 1) {
                    Style style = switch (value.substring(1)) {
                        case "OFF" -> Style.OFF;
                        case "OUTLINE", "COLOR" -> Style.COLOR;
                        case "LIQUID_GLASS" -> Style.LIQUID_GLASS;
                        case "FLAT_GLASS" -> Style.FLAT_GLASS;
                        default -> Style.GLASS;
                    };
                    return new ModuleOptions(value.startsWith("1"), style);
                }
            } catch (RuntimeException unavailable) {
                // Keep modifications off if the saved state cannot be read.
            }
        }
        return new ModuleOptions(false, Style.GLASS);
    }

    static boolean writeModule(Context context, ModuleOptions options) {
        try {
            return options.equals(readModule(context))
                    || Settings.Global.putString(context.getContentResolver(), MODULE,
                            (options.enabled() ? "1" : "0") + options.style().name());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Boolean read(Context context) {
        return read(context, KEY);
    }

    static Uri qsThemeUri() {
        return Settings.Global.getUriFor(CONTROL_CENTER);
    }

    static Boolean readNotificationOption(Context context, String option) {
        return read(context, notificationOptionKey(option));
    }

    static boolean writeNotificationOption(Context context, String option, boolean value) {
        return write(context, notificationOptionKey(option), value);
    }

    private static String notificationOptionKey(String option) {
        if (ControlActivity.QS_THEME.equals(option)) {
            return CONTROL_CENTER;
        }
        if (ControlActivity.NOTIFICATION_DARK_SOLID.equals(option)) {
            return NOTIFICATION_DARK_SOLID;
        }
        return ONGOING;
    }

    static boolean readBannerSync(Context context) {
        return !Boolean.FALSE.equals(read(context, BANNER_KEY));
    }

    static int readFluidCloudStyle(Context context) {
        if (context != null) {
            try {
                String raw = Settings.Global.getString(context.getContentResolver(), FLUID_CLOUD_STYLE);
                if (raw != null && !raw.isBlank()) {
                    int parsed = Integer.parseInt(raw.trim());
                    if (parsed >= FLUID_CLOUD_STYLE_DEFAULT && parsed <= FLUID_CLOUD_STYLE_LIQUID_GLASS) {
                        return parsed;
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }
        return Boolean.TRUE.equals(read(context, FLUID_CLOUD_GLASS))
                ? FLUID_CLOUD_STYLE_LIQUID_GLASS : FLUID_CLOUD_STYLE_DEFAULT;
    }

    static int readLockIslandStyle(Context context) {
        if (context != null) {
            try {
                String raw = Settings.Global.getString(context.getContentResolver(), LOCK_ISLAND_STYLE);
                if (raw != null && !raw.isBlank()) {
                    int parsed = Integer.parseInt(raw.trim());
                    if (parsed >= FLUID_CLOUD_STYLE_DEFAULT && parsed <= FLUID_CLOUD_STYLE_LIQUID_GLASS) {
                        return parsed;
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }
        return Boolean.TRUE.equals(read(context, LOCK_NOTIFICATION_GLASS))
                ? FLUID_CLOUD_STYLE_LIQUID_GLASS : FLUID_CLOUD_STYLE_DEFAULT;
    }

    static boolean readFluidCloudGlass(Context context) {
        return readFluidCloudStyle(context) == FLUID_CLOUD_STYLE_LIQUID_GLASS;
    }

    static boolean readLockNotificationGlass(Context context) {
        return readLockIslandStyle(context) == FLUID_CLOUD_STYLE_LIQUID_GLASS;
    }

    static int readVolumeStyle(Context context) {
        return readStyle(context, VOLUME_STYLE, VOLUME_STYLE_GRADIENT, VOLUME_STYLE_FLAT_LIQUID_GLASS);
    }

    static boolean writeVolumeStyle(Context context, int style) {
        return writeStyle(context, VOLUME_STYLE,
                Math.max(VOLUME_STYLE_DEFAULT, Math.min(VOLUME_STYLE_FLAT_LIQUID_GLASS, style)));
    }

    static int readPowerSliderStyle(Context context) {
        return readStyle(context, POWER_SLIDER_STYLE, POWER_SLIDER_GLASS, POWER_SLIDER_FLAT_GLASS);
    }

    static boolean writePowerSliderStyle(Context context, int style) {
        return writeStyle(context, POWER_SLIDER_STYLE,
                Math.max(POWER_SLIDER_DEFAULT, Math.min(POWER_SLIDER_FLAT_GLASS, style)));
    }

    static Uri iconStyleUri() {
        return Settings.Global.getUriFor(ICON_STYLE);
    }

    static Uri uxIconConfigUri() {
        return Settings.System.getUriFor(KEY_UX_ICON_CONFIG);
    }

    static Uri iconPackNameUri() {
        return Settings.System.getUriFor(KEY_ICON_PACK_NAME);
    }

    static Uri themeUuidUri() {
        return Settings.System.getUriFor(KEY_THEME_UUID);
    }

    static Uri launcherThemeFlagUri() {
        return Settings.Secure.getUriFor(KEY_LAUNCHER_THEME_FLAG);
    }

    static Uri uxIconConfigVersionUri() {
        return Settings.Global.getUriFor(KEY_UXICON_CONFIG_VERSION);
    }

    static int readIconStyle(Context context) {
        return readStyle(context, ICON_STYLE, ICON_STYLE_DEFAULT, ICON_STYLE_GLASS);
    }

    static boolean writeIconStyle(Context context, int style) {
        return writeStyle(context, ICON_STYLE,
                Math.max(ICON_STYLE_DEFAULT, Math.min(ICON_STYLE_GLASS, style)));
    }

    static Uri thirdPartyIconRadiusUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_RADIUS);
    }

    static int readThirdPartyIconRadius(Context context) {
        return readStyle(context, THIRD_PARTY_ICON_RADIUS,
                THIRD_PARTY_ICON_RADIUS_DEFAULT, THIRD_PARTY_ICON_RADIUS_MAX);
    }

    static boolean writeThirdPartyIconRadius(Context context, int radius) {
        return writeStyle(context, THIRD_PARTY_ICON_RADIUS,
                Math.max(THIRD_PARTY_ICON_RADIUS_DEFAULT, Math.min(THIRD_PARTY_ICON_RADIUS_MAX, radius)));
    }

    static Uri thirdPartyIconCropUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_CROP);
    }

    static float readThirdPartyIconCrop(Context context) {
        if (context == null) {
            return THIRD_PARTY_ICON_CROP_DEFAULT;
        }
        try {
            float crop = Settings.Global.getFloat(
                    context.getContentResolver(), THIRD_PARTY_ICON_CROP, THIRD_PARTY_ICON_CROP_DEFAULT);
            if (!Float.isFinite(crop)) {
                return THIRD_PARTY_ICON_CROP_DEFAULT;
            }
            return Math.max(THIRD_PARTY_ICON_CROP_MIN, Math.min(THIRD_PARTY_ICON_CROP_MAX, crop));
        } catch (RuntimeException unavailable) {
            return THIRD_PARTY_ICON_CROP_DEFAULT;
        }
    }

    static boolean writeThirdPartyIconCrop(Context context, float crop) {
        float clamped = !Float.isFinite(crop)
                ? THIRD_PARTY_ICON_CROP_DEFAULT
                : Math.max(THIRD_PARTY_ICON_CROP_MIN, Math.min(THIRD_PARTY_ICON_CROP_MAX, crop));
        try {
            return context != null && Settings.Global.putFloat(
                    context.getContentResolver(), THIRD_PARTY_ICON_CROP, clamped);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Uri thirdPartyIconScaleUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_SCALE);
    }

    static float readThirdPartyIconScale(Context context) {
        if (context == null) {
            return THIRD_PARTY_ICON_SCALE_DEFAULT;
        }
        try {
            float scale = Settings.Global.getFloat(
                    context.getContentResolver(), THIRD_PARTY_ICON_SCALE, THIRD_PARTY_ICON_SCALE_DEFAULT);
            if (!Float.isFinite(scale)) {
                return THIRD_PARTY_ICON_SCALE_DEFAULT;
            }
            return Math.max(THIRD_PARTY_ICON_SCALE_MIN, Math.min(THIRD_PARTY_ICON_SCALE_MAX, scale));
        } catch (RuntimeException unavailable) {
            return THIRD_PARTY_ICON_SCALE_DEFAULT;
        }
    }

    static boolean writeThirdPartyIconScale(Context context, float scale) {
        float clamped = !Float.isFinite(scale)
                ? THIRD_PARTY_ICON_SCALE_DEFAULT
                : Math.max(THIRD_PARTY_ICON_SCALE_MIN, Math.min(THIRD_PARTY_ICON_SCALE_MAX, scale));
        try {
            return context != null && Settings.Global.putFloat(
                    context.getContentResolver(), THIRD_PARTY_ICON_SCALE, clamped);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static final String ICON_RULES = "io.github.notificationglass.icon_rules";

    static Uri iconRulesUri() {
        return Settings.Global.getUriFor(ICON_RULES);
    }

    static String iconRules(Context context) {
        return readString(context, ICON_RULES, "");
    }

    static boolean writeIconRules(Context context, String rules) {
        if (rules == null || rules.length() > 16000) return false;
        if (!rules.isEmpty()) {
            for (String entry : rules.split(",", -1)) {
                if (!entry.matches("[A-Za-z0-9_.]+=[012](\\.[0-3])?")) return false;
            }
        }
        return writeString(context, ICON_RULES, rules);
    }

    static Uri thirdPartyIconRemoveBgUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_REMOVE_BG);
    }

    static boolean readThirdPartyIconRemoveBg(Context context) {
        return Boolean.TRUE.equals(read(context, THIRD_PARTY_ICON_REMOVE_BG));
    }

    static boolean writeThirdPartyIconRemoveBg(Context context, boolean value) {
        return write(context, THIRD_PARTY_ICON_REMOVE_BG, value);
    }

    static Uri thirdPartyIconTintUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_TINT);
    }

    static int readThirdPartyIconTint(Context context) {
        return readStyle(context, THIRD_PARTY_ICON_TINT,
                THIRD_PARTY_ICON_TINT_OFF, THIRD_PARTY_ICON_TINT_BOTH);
    }

    static boolean writeThirdPartyIconTint(Context context, int mode) {
        int clamped = Math.max(THIRD_PARTY_ICON_TINT_OFF, Math.min(THIRD_PARTY_ICON_TINT_BOTH, mode));
        return writeStyle(context, THIRD_PARTY_ICON_TINT, clamped);
    }

    static Uri thirdPartyIconGlossStrengthUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_GLOSS_STRENGTH);
    }

    static int readThirdPartyIconGlossStrength(Context context) {
        if (context == null) {
            return THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT;
        }
        try {
            int val = Settings.Global.getInt(context.getContentResolver(),
                    THIRD_PARTY_ICON_GLOSS_STRENGTH, THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT);
            return Math.max(THIRD_PARTY_ICON_GLOSS_STRENGTH_MIN,
                    Math.min(THIRD_PARTY_ICON_GLOSS_STRENGTH_MAX, val));
        } catch (RuntimeException unavailable) {
            return THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT;
        }
    }

    static boolean writeThirdPartyIconGlossStrength(Context context, int strength) {
        int clamped = Math.max(THIRD_PARTY_ICON_GLOSS_STRENGTH_MIN,
                Math.min(THIRD_PARTY_ICON_GLOSS_STRENGTH_MAX, strength));
        try {
            return context != null && Settings.Global.putInt(
                    context.getContentResolver(), THIRD_PARTY_ICON_GLOSS_STRENGTH, clamped);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Uri thirdPartyIconGradientStrengthUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_GRADIENT_STRENGTH);
    }

    static int readThirdPartyIconGradientStrength(Context context) {
        if (context == null) {
            return THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT;
        }
        try {
            int val = Settings.Global.getInt(context.getContentResolver(),
                    THIRD_PARTY_ICON_GRADIENT_STRENGTH, THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT);
            return Math.max(THIRD_PARTY_ICON_GRADIENT_STRENGTH_MIN,
                    Math.min(THIRD_PARTY_ICON_GRADIENT_STRENGTH_MAX, val));
        } catch (RuntimeException unavailable) {
            return THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT;
        }
    }

    static boolean writeThirdPartyIconGradientStrength(Context context, int strength) {
        int clamped = Math.max(THIRD_PARTY_ICON_GRADIENT_STRENGTH_MIN,
                Math.min(THIRD_PARTY_ICON_GRADIENT_STRENGTH_MAX, strength));
        try {
            return context != null && Settings.Global.putInt(
                    context.getContentResolver(), THIRD_PARTY_ICON_GRADIENT_STRENGTH, clamped);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Uri thirdPartyIconGradientHueUri() {
        return Settings.Global.getUriFor(THIRD_PARTY_ICON_GRADIENT_HUE);
    }

    static int readThirdPartyIconGradientHue(Context context) {
        if (context == null) {
            return THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT;
        }
        try {
            int val = Settings.Global.getInt(context.getContentResolver(),
                    THIRD_PARTY_ICON_GRADIENT_HUE, THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT);
            return Math.max(THIRD_PARTY_ICON_GRADIENT_HUE_MIN,
                    Math.min(THIRD_PARTY_ICON_GRADIENT_HUE_MAX, val));
        } catch (RuntimeException unavailable) {
            return THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT;
        }
    }

    static boolean writeThirdPartyIconGradientHue(Context context, int hue) {
        int clamped = Math.max(THIRD_PARTY_ICON_GRADIENT_HUE_MIN,
                Math.min(THIRD_PARTY_ICON_GRADIENT_HUE_MAX, hue));
        try {
            return context != null && Settings.Global.putInt(
                    context.getContentResolver(), THIRD_PARTY_ICON_GRADIENT_HUE, clamped);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Uri wallpaperEffectUri() {
        return Settings.Global.getUriFor(WALLPAPER_EFFECT);
    }

    static int readWallpaperEffect(Context context) {
        return readStyle(context, WALLPAPER_EFFECT, WALLPAPER_EFFECT_DEFAULT, WALLPAPER_EFFECT_STARS);
    }

    static boolean writeWallpaperEffect(Context context, int mode) {
        return writeStyle(context, WALLPAPER_EFFECT,
                Math.max(WALLPAPER_EFFECT_DEFAULT, Math.min(WALLPAPER_EFFECT_STARS, mode)));
    }

    static Uri wallpaperEffectEnabledUri() {
        return Settings.System.getUriFor(THEME_DYNAMIC_EFFECT);
    }

    static boolean readWallpaperEffectEnabled(Context context) {
        if (context == null) {
            return true;
        }
        try {
            String raw = Settings.System.getString(context.getContentResolver(), THEME_DYNAMIC_EFFECT);
            if (raw == null || raw.isBlank()) {
                return true;
            }
            float value = Float.parseFloat(raw.trim());
            return !Float.isFinite(value) || value > 0.5f;
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    static boolean writeWallpaperEffectEnabled(Context context, boolean enabled) {
        try {
            return context != null && Settings.System.putString(
                    context.getContentResolver(), THEME_DYNAMIC_EFFECT, enabled ? "1.0" : "0.0");
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static int readQsCornerRadius(Context context) {
        return readStyle(context, QS_CORNER_RADIUS, QS_CORNER_DEFAULT, QS_CORNER_MAX);
    }

    static boolean writeQsCornerRadius(Context context, int radiusDp) {
        return writeStyle(context, QS_CORNER_RADIUS,
                Math.max(QS_CORNER_DEFAULT, Math.min(QS_CORNER_MAX, radiusDp)));
    }

    private static int readStyle(Context context, String key, int fallback, int max) {
        if (context != null) {
            try {
                int style = Settings.Global.getInt(context.getContentResolver(), key, fallback);
                if (style >= 0 && style <= max) {
                    return style;
                }
            } catch (RuntimeException unavailable) {
                return fallback;
            }
        }
        return fallback;
    }

    private static boolean writeStyle(Context context, String key, int style) {
        try {
            return context != null && Settings.Global.putInt(context.getContentResolver(), key, style);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Uri lockFollowUri() {
        return Settings.Global.getUriFor(LOCK_FOLLOW);
    }

    static int readLockFollow(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), LOCK_FOLLOW, FOLLOW_ALL) & FOLLOW_ALL;
        } catch (RuntimeException unavailable) {
            return FOLLOW_ALL;
        }
    }

    static boolean writeLockFollow(Context context, int mask) {
        int selected = mask & FOLLOW_ALL;
        try {
            return readLockFollow(context) == selected
                    || Settings.Global.putInt(context.getContentResolver(), LOCK_FOLLOW, selected);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean readChibiCharge(Context context) {
        return Boolean.TRUE.equals(read(context, CHIBI_CHARGE));
    }

    static boolean writeChibiCharge(Context context, boolean value) {
        return write(context, CHIBI_CHARGE, value);
    }

    static Uri lockThemeChargingUri() {
        return Settings.Global.getUriFor(LOCK_THEME_CHARGING);
    }

    static boolean readLockThemeCharging(Context context) {
        return !Boolean.FALSE.equals(read(context, LOCK_THEME_CHARGING));
    }

    static boolean writeLockThemeCharging(Context context, boolean value) {
        return write(context, LOCK_THEME_CHARGING, value);
    }

    static Uri lockPageBgSyncUri() {
        return Settings.Global.getUriFor(LOCK_PAGE_BG_SYNC);
    }

    static boolean readLockPageBgSync(Context context) {
        Boolean value = read(context, LOCK_PAGE_BG_SYNC);
        if (value != null) {
            return value;
        }
        return !Boolean.FALSE.equals(read(context, LOCK_BOUNCER_WALLPAPER));
    }

    static boolean writeLockPageBgSync(Context context, boolean value) {
        boolean saved = write(context, LOCK_PAGE_BG_SYNC, value);
        write(context, LOCK_BOUNCER_WALLPAPER, value);
        write(context, LOCK_CUSTOM_PAGE_BG_SYNC, value);
        return saved;
    }

    static boolean readLockCardShift(Context context) {
        return !Boolean.FALSE.equals(read(context, LOCK_CARD_SHIFT));
    }

    static boolean writeLockCardShift(Context context, boolean value) {
        return write(context, LOCK_CARD_SHIFT, value);
    }

    static boolean readLockBlankTapSwitch(Context context) {
        return readLockBlankTapPages(context) != 0;
    }

    static boolean writeLockBlankTapSwitch(Context context, boolean value) {
        return writeLockBlankTapPages(context, value ? LOCK_BLANK_TAP_ALL : 0);
    }

    static int readLockBlankTapPages(Context context) {
        if (context == null) {
            return LOCK_BLANK_TAP_ALL;
        }
        try {
            int raw = Settings.Global.getInt(context.getContentResolver(), LOCK_BLANK_TAP_PAGES, -1);
            if (raw >= 0) {
                return raw & LOCK_BLANK_TAP_ALL;
            }
        } catch (RuntimeException ignored) {
        }
        return Boolean.FALSE.equals(read(context, LOCK_BLANK_TAP_SWITCH)) ? 0 : LOCK_BLANK_TAP_ALL;
    }

    static boolean writeLockBlankTapPages(Context context, int mask) {
        int clamped = mask & LOCK_BLANK_TAP_ALL;
        boolean saved = false;
        try {
            saved = context != null && Settings.Global.putInt(
                    context.getContentResolver(), LOCK_BLANK_TAP_PAGES, clamped);
        } catch (RuntimeException ignored) {
        }
        write(context, LOCK_BLANK_TAP_SWITCH, clamped != 0);
        return saved;
    }

    static boolean readLockHighRefreshRate(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_HIGH_REFRESH_RATE));
    }

    static boolean writeLockHighRefreshRate(Context context, boolean value) {
        return write(context, LOCK_HIGH_REFRESH_RATE, value);
    }

    static boolean readLockCyclicSwipe(Context context) {
        return !Boolean.FALSE.equals(read(context, LOCK_CYCLIC_SWIPE));
    }

    static boolean writeLockCyclicSwipe(Context context, boolean value) {
        return write(context, LOCK_CYCLIC_SWIPE, value);
    }

    static boolean readLockCustomPage(Context context) {
        return !Boolean.FALSE.equals(read(context, LOCK_CUSTOM_PAGE));
    }

    static boolean writeLockCustomPage(Context context, boolean value) {
        return write(context, LOCK_CUSTOM_PAGE, value);
    }

    static boolean readLockCustomPageBgSync(Context context) {
        return readLockPageBgSync(context);
    }

    static boolean writeLockCustomPageBgSync(Context context, boolean value) {
        return writeLockPageBgSync(context, value);
    }

    static boolean readLockCustomPageActive(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_CUSTOM_PAGE_ACTIVE));
    }

    static boolean writeLockCustomPageActive(Context context, boolean value) {
        return write(context, LOCK_CUSTOM_PAGE_ACTIVE, value);
    }

    static Uri systemAodSwitchUri() {
        return Settings.Secure.getUriFor(SYSTEM_AOD_SWITCH_KEY);
    }

    static Uri systemAodEnableUri() {
        return Settings.Secure.getUriFor(SYSTEM_AOD_ENABLE_KEY);
    }

    static Uri systemDozeEnabledUri() {
        return Settings.Secure.getUriFor(SYSTEM_DOZE_ENABLED_KEY);
    }

    static boolean isSystemAodEnabled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            android.content.ContentResolver cr = context.getContentResolver();
            int switchEnable = Settings.Secure.getInt(cr, SYSTEM_AOD_SWITCH_KEY, -1);
            int aodEnable = Settings.Secure.getInt(cr, SYSTEM_AOD_ENABLE_KEY, -1);
            if (switchEnable >= 0) {
                return switchEnable == 1 && aodEnable != 0;
            }
            if (aodEnable >= 0) {
                return aodEnable == 1;
            }
            return Settings.Secure.getInt(cr, SYSTEM_DOZE_ENABLED_KEY, 0) == 1;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean readLockPanoramicAod(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_PANORAMIC_AOD));
    }

    static boolean writeLockPanoramicAod(Context context, boolean value) {
        return write(context, LOCK_PANORAMIC_AOD, value);
    }

    static boolean readLockPanoramicAodApplied(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_PANORAMIC_AOD_APPLIED));
    }

    static boolean writeLockPanoramicAodApplied(Context context, boolean value) {
        return write(context, LOCK_PANORAMIC_AOD_APPLIED, value);
    }

    static String readLockPanoramicAodBackup(Context context) {
        if (context == null) {
            return null;
        }
        try {
            return Settings.Global.getString(context.getContentResolver(), LOCK_PANORAMIC_AOD_BACKUP);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    static boolean writeLockPanoramicAodBackup(Context context, String json) {
        if (context == null) {
            return false;
        }
        try {
            return Settings.Global.putString(context.getContentResolver(), LOCK_PANORAMIC_AOD_BACKUP,
                    json == null ? "" : json);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean readLockEntryAnimation(Context context) {
        return !Boolean.FALSE.equals(read(context, LOCK_ENTRY_ANIMATION));
    }

    static boolean writeLockEntryAnimation(Context context, boolean value) {
        return write(context, LOCK_ENTRY_ANIMATION, value);
    }

    static Uri lockWidgetStyleFollowUri() {
        return Settings.Global.getUriFor(LOCK_WIDGET_STYLE_FOLLOW);
    }

    static boolean readLockWidgetStyleFollow(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_WIDGET_STYLE_FOLLOW));
    }

    static boolean writeLockWidgetStyleFollow(Context context, boolean value) {
        return write(context, LOCK_WIDGET_STYLE_FOLLOW, value);
    }

    static boolean readLockCustomAodApplied(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_CUSTOM_AOD_APPLIED));
    }

    static boolean writeLockCustomAodApplied(Context context, boolean value) {
        return write(context, LOCK_CUSTOM_AOD_APPLIED, value);
    }

    static String readLockCustomAodBackup(Context context) {
        if (context == null) {
            return null;
        }
        try {
            return Settings.Global.getString(context.getContentResolver(), LOCK_CUSTOM_AOD_BACKUP);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    static boolean writeLockCustomAodBackup(Context context, String json) {
        if (context == null) {
            return false;
        }
        try {
            return Settings.Global.putString(context.getContentResolver(), LOCK_CUSTOM_AOD_BACKUP,
                    json == null ? "" : json);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean readLockSystemApplyGuard(Context context) {
        return Boolean.TRUE.equals(read(context, LOCK_SYSTEM_APPLY_GUARD));
    }

    static boolean writeLockSystemApplyGuard(Context context, boolean value) {
        return write(context, LOCK_SYSTEM_APPLY_GUARD, value);
    }

    static String normalizeLockPageOrder(String raw, boolean systemAllowed) {
        List<Integer> pages = new ArrayList<>(3);
        if (raw != null && !raw.isBlank()) {
            for (String token : raw.split(",")) {
                String trimmed = token.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                int id;
                try {
                    id = Integer.parseInt(trimmed);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (id != LOCK_PAGE_CARD && id != LOCK_PAGE_PORTRAIT && id != LOCK_PAGE_SYSTEM) {
                    continue;
                }
                if (id == LOCK_PAGE_SYSTEM && !systemAllowed) {
                    continue;
                }
                if (!pages.contains(id)) {
                    pages.add(id);
                }
            }
        }
        if (!pages.contains(LOCK_PAGE_PORTRAIT)) {
            pages.add(LOCK_PAGE_PORTRAIT);
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(pages.get(i));
        }
        return out.toString();
    }

    static int[] parseLockPageOrder(String raw, boolean systemAllowed) {
        String normalized = normalizeLockPageOrder(raw, systemAllowed);
        String[] parts = normalized.split(",");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = Integer.parseInt(parts[i]);
        }
        return result;
    }

    static String readLockPageOrder(Context context) {
        if (context == null) {
            return DEFAULT_LOCK_PAGE_ORDER;
        }
        try {
            String raw = Settings.Global.getString(context.getContentResolver(), LOCK_PAGE_ORDER);
            if (raw == null || raw.isBlank()) {
                return DEFAULT_LOCK_PAGE_ORDER;
            }
            return normalizeLockPageOrder(raw, true);
        } catch (RuntimeException unavailable) {
            return DEFAULT_LOCK_PAGE_ORDER;
        }
    }

    static boolean writeLockPageOrder(Context context, String order) {
        String normalized = normalizeLockPageOrder(order, true);
        try {
            return context != null && Settings.Global.putString(
                    context.getContentResolver(), LOCK_PAGE_ORDER, normalized);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static String lockPageLabel(int pageId) {
        return switch (pageId) {
            case LOCK_PAGE_CARD -> "卡片页";
            case LOCK_PAGE_PORTRAIT -> "锁屏主页";
            case LOCK_PAGE_SYSTEM -> "系统锁屏页";
            default -> "";
        };
    }

    static int readSystemLockStyleId(Context context) {
        if (context == null) {
            return -1;
        }
        try {
            return Settings.Global.getInt(context.getContentResolver(), SYSTEM_LOCK_STYLE_ID, -1);
        } catch (RuntimeException unavailable) {
            return -1;
        }
    }

    static boolean writeSystemLockStyleId(Context context, int themeId) {
        if (context == null) {
            return false;
        }
        try {
            return readSystemLockStyleId(context) == themeId
                    || Settings.Global.putInt(context.getContentResolver(), SYSTEM_LOCK_STYLE_ID, themeId);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean readCharacterArt(Context context) {
        return !Boolean.FALSE.equals(read(context, CHARACTER_ART));
    }

    static boolean readAutoBrightnessDim(Context context) {
        return Boolean.TRUE.equals(read(context, AUTO_BRIGHTNESS_DIM));
    }

    static boolean readMuteVolumeDim(Context context) {
        return Boolean.TRUE.equals(read(context, MUTE_VOLUME_DIM));
    }

    static boolean readLargeTileGlow(Context context) {
        return Boolean.TRUE.equals(read(context, LARGE_TILE_GLOW));
    }

    static boolean readTileLiquidGlass(Context context) {
        return Boolean.TRUE.equals(read(context, TILE_LIQUID_GLASS));
    }

    static boolean readSliderLiquidEffect(Context context) {
        return Boolean.TRUE.equals(read(context, SLIDER_LIQUID_EFFECT));
    }

    static boolean readTileBlurStyle(Context context) {
        return Boolean.TRUE.equals(read(context, TILE_BLUR_STYLE));
    }

    static Uri phoneArtUri() {
        return Settings.Global.getUriFor(PHONE_ART);
    }

    static boolean readPhoneArt(Context context) {
        return !Boolean.FALSE.equals(read(context, PHONE_ART));
    }

    static Uri chibiWallpaperEnabledUri() {
        return Settings.Global.getUriFor(CHIBI_WALLPAPER_ENABLED);
    }

    static boolean readChibiWallpaperEnabled(Context context) {
        return !Boolean.FALSE.equals(read(context, CHIBI_WALLPAPER_ENABLED));
    }

    static Uri chibiWallpaperFollowUri() {
        return Settings.Global.getUriFor(CHIBI_WALLPAPER_FOLLOW);
    }

    static boolean readChibiWallpaperFollow(Context context) {
        return Boolean.TRUE.equals(read(context, CHIBI_WALLPAPER_FOLLOW));
    }

    static Uri globalAdaptationUri() {
        return Settings.Global.getUriFor(GLOBAL_ADAPTATION);
    }

    static boolean resolveGlobalAdaptation(boolean debugBuild, Boolean stored) {
        return !debugBuild || !Boolean.FALSE.equals(stored);
    }

    static boolean resolveDisableFlagSecure(boolean debugBuild, Boolean stored) {
        return debugBuild && Boolean.TRUE.equals(stored);
    }

    static boolean resolveDisableScreenRecordProtect(boolean debugBuild, Boolean stored) {
        return debugBuild && Boolean.TRUE.equals(stored);
    }

    static boolean readGlobalAdaptation(Context context) {
        return resolveGlobalAdaptation(BuildConfig.DEBUG, read(context, GLOBAL_ADAPTATION));
    }

    static Uri disableFlagSecureUri() {
        return Settings.Global.getUriFor(DISABLE_FLAG_SECURE);
    }

    static boolean readDisableFlagSecure(Context context) {
        return resolveDisableFlagSecure(BuildConfig.DEBUG, read(context, DISABLE_FLAG_SECURE));
    }

    static Uri disableScreenRecordProtectUri() {
        return Settings.Global.getUriFor(DISABLE_SCREEN_RECORD_PROTECT);
    }

    static boolean readDisableScreenRecordProtect(Context context) {
        return resolveDisableScreenRecordProtect(BuildConfig.DEBUG, read(context, DISABLE_SCREEN_RECORD_PROTECT));
    }

    static Uri pagePresetWallpaperUri() {
        return Settings.Global.getUriFor(PAGE_PRESET_WALLPAPER);
    }

    static int readPagePresetWallpaper(Context context) {
        return readIntClamped(context, PAGE_PRESET_WALLPAPER, 0, 0, CustomWallpaperStore.PRESET_COUNT - 1);
    }

    static boolean writePagePresetWallpaper(Context context, int preset) {
        return writeInt(context, PAGE_PRESET_WALLPAPER,
                Math.max(0, Math.min(CustomWallpaperStore.PRESET_COUNT - 1, preset)));
    }

    static Uri pageCustomWallpaperIdUri() {
        return Settings.Global.getUriFor(PAGE_CUSTOM_WALLPAPER_ID);
    }

    static String readPageCustomWallpaperId(Context context) {
        return readString(context, PAGE_CUSTOM_WALLPAPER_ID, "");
    }

    static boolean writePageCustomWallpaperId(Context context, String id) {
        return writeString(context, PAGE_CUSTOM_WALLPAPER_ID, id == null ? "" : id);
    }

    static Uri desktopBgModeUri() {
        return Settings.Global.getUriFor(DESKTOP_BG_MODE);
    }

    static int readDesktopBgMode(Context context) {
        return readIntClamped(context, DESKTOP_BG_MODE, SurfaceOptions.DEFAULT,
                SurfaceOptions.DEFAULT, SurfaceOptions.CUSTOM);
    }

    static boolean writeDesktopBgMode(Context context, int mode) {
        return writeInt(context, DESKTOP_BG_MODE,
                Math.max(SurfaceOptions.DEFAULT, Math.min(SurfaceOptions.CUSTOM, mode)));
    }

    static Uri desktopBgPresetUri() {
        return Settings.Global.getUriFor(DESKTOP_BG_PRESET);
    }

    static int readDesktopBgPreset(Context context) {
        return readIntClamped(context, DESKTOP_BG_PRESET, 0, 0, CustomWallpaperStore.PRESET_COUNT - 1);
    }

    static boolean writeDesktopBgPreset(Context context, int preset) {
        return writeInt(context, DESKTOP_BG_PRESET,
                Math.max(0, Math.min(CustomWallpaperStore.PRESET_COUNT - 1, preset)));
    }

    static Uri desktopBgCustomIdUri() {
        return Settings.Global.getUriFor(DESKTOP_BG_CUSTOM_ID);
    }

    static String readDesktopBgCustomId(Context context) {
        return readString(context, DESKTOP_BG_CUSTOM_ID, "");
    }

    static boolean writeDesktopBgCustomId(Context context, String id) {
        return writeString(context, DESKTOP_BG_CUSTOM_ID, id == null ? "" : id);
    }

    private static int readIntClamped(Context context, String key, int def, int min, int max) {
        if (context == null) {
            return def;
        }
        try {
            int val = Settings.Global.getInt(context.getContentResolver(), key, def);
            return Math.max(min, Math.min(max, val));
        } catch (RuntimeException unavailable) {
            return def;
        }
    }

    private static boolean writeInt(Context context, String key, int value) {
        if (context == null) {
            return false;
        }
        try {
            return Settings.Global.getInt(context.getContentResolver(), key, Integer.MIN_VALUE) == value
                    || Settings.Global.putInt(context.getContentResolver(), key, value);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static String readString(Context context, String key, String def) {
        if (context == null) {
            return def;
        }
        try {
            String value = Settings.Global.getString(context.getContentResolver(), key);
            return value == null ? def : value;
        } catch (RuntimeException unavailable) {
            return def;
        }
    }

    private static boolean writeString(Context context, String key, String value) {
        if (context == null) {
            return false;
        }
        try {
            String safe = value == null ? "" : value;
            return safe.equals(Settings.Global.getString(context.getContentResolver(), key))
                    || Settings.Global.putString(context.getContentResolver(), key, safe);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static Uri fingerprintThemeUri() {
        return Settings.Global.getUriFor(FINGERPRINT_THEME);
    }

    static boolean readFingerprintTheme(Context context) {
        return !Boolean.FALSE.equals(read(context, FINGERPRINT_THEME));
    }

    static Uri fingerprintThemeStyleUri() {
        return Settings.Global.getUriFor(FINGERPRINT_THEME_STYLE);
    }

    static boolean readFingerprintThemeStyle(Context context) {
        Boolean stored = read(context, FINGERPRINT_THEME_STYLE);
        if (stored != null) {
            return stored;
        }
        return !Boolean.FALSE.equals(read(context, FINGERPRINT_THEME));
    }

    static Uri fingerprintAccentFollowUri() {
        return Settings.Global.getUriFor(FINGERPRINT_ACCENT_FOLLOW);
    }

    static boolean readFingerprintAccentFollow(Context context) {
        return Boolean.TRUE.equals(read(context, FINGERPRINT_ACCENT_FOLLOW));
    }

    static Uri otaCardUri() {
        return Settings.Global.getUriFor(OTA_CARD);
    }

    static boolean readOtaCard(Context context) {
        return Boolean.TRUE.equals(read(context, OTA_CARD));
    }

    static Uri browserHideSearchCardUri() {
        return Settings.Global.getUriFor(BROWSER_HIDE_SEARCH_CARD);
    }

    static boolean readBrowserHideSearchCard(Context context) {
        return Boolean.TRUE.equals(read(context, BROWSER_HIDE_SEARCH_CARD));
    }

    static Uri cardClockThemeGradientUri() {
        return Settings.Global.getUriFor(CARD_CLOCK_THEME_GRADIENT);
    }

    static boolean readCardClockThemeGradient(Context context) {
        return Boolean.TRUE.equals(read(context, CARD_CLOCK_THEME_GRADIENT));
    }

    private static Boolean read(Context context, String key) {
        if (context == null) {
            return null;
        }
        try {
            String value = Settings.Global.getString(context.getContentResolver(), key);
            return switch (value == null ? "" : value) {
                case "1" -> true;
                case "0" -> false;
                default -> null;
            };
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    // Called only by the signature-protected SystemUI control receiver.
    static boolean write(Context context, boolean value) {
        return write(context, KEY, value);
    }

    static boolean writeBannerSync(Context context, boolean value) {
        return write(context, BANNER_KEY, value);
    }

    static boolean writeFluidCloudStyle(Context context, int style) {
        int clamped = Math.max(FLUID_CLOUD_STYLE_DEFAULT, Math.min(FLUID_CLOUD_STYLE_LIQUID_GLASS, style));
        boolean saved = writeStyle(context, FLUID_CLOUD_STYLE, clamped);
        if (saved) {
            write(context, FLUID_CLOUD_GLASS, clamped == FLUID_CLOUD_STYLE_LIQUID_GLASS);
        }
        return saved;
    }

    static boolean writeLockIslandStyle(Context context, int style) {
        int clamped = Math.max(FLUID_CLOUD_STYLE_DEFAULT, Math.min(FLUID_CLOUD_STYLE_LIQUID_GLASS, style));
        boolean saved = writeStyle(context, LOCK_ISLAND_STYLE, clamped);
        if (saved) {
            write(context, LOCK_NOTIFICATION_GLASS, clamped == FLUID_CLOUD_STYLE_LIQUID_GLASS);
        }
        return saved;
    }

    static boolean writeFluidCloudGlass(Context context, boolean value) {
        return writeFluidCloudStyle(context,
                value ? FLUID_CLOUD_STYLE_LIQUID_GLASS : FLUID_CLOUD_STYLE_DEFAULT);
    }

    static boolean writeLockNotificationGlass(Context context, boolean value) {
        return writeLockIslandStyle(context,
                value ? FLUID_CLOUD_STYLE_LIQUID_GLASS : FLUID_CLOUD_STYLE_DEFAULT);
    }

    static boolean writeCharacterArt(Context context, boolean value) {
        return write(context, CHARACTER_ART, value);
    }

    static boolean writeAutoBrightnessDim(Context context, boolean value) {
        return write(context, AUTO_BRIGHTNESS_DIM, value);
    }

    static boolean writeMuteVolumeDim(Context context, boolean value) {
        return write(context, MUTE_VOLUME_DIM, value);
    }

    static boolean writeLargeTileGlow(Context context, boolean value) {
        return write(context, LARGE_TILE_GLOW, value);
    }

    static boolean writeTileLiquidGlass(Context context, boolean value) {
        return write(context, TILE_LIQUID_GLASS, value);
    }

    static boolean writeSliderLiquidEffect(Context context, boolean value) {
        return write(context, SLIDER_LIQUID_EFFECT, value);
    }

    static boolean writeTileBlurStyle(Context context, boolean value) {
        return write(context, TILE_BLUR_STYLE, value);
    }

    static boolean writePhoneArt(Context context, boolean value) {
        return write(context, PHONE_ART, value);
    }

    static boolean writeChibiWallpaperEnabled(Context context, boolean value) {
        return write(context, CHIBI_WALLPAPER_ENABLED, value);
    }

    static boolean writeChibiWallpaperFollow(Context context, boolean value) {
        return write(context, CHIBI_WALLPAPER_FOLLOW, value);
    }

    static boolean writeGlobalAdaptation(Context context, boolean value) {
        return write(context, GLOBAL_ADAPTATION, value);
    }

    static boolean writeDisableFlagSecure(Context context, boolean value) {
        return write(context, DISABLE_FLAG_SECURE, value);
    }

    static boolean writeDisableScreenRecordProtect(Context context, boolean value) {
        return write(context, DISABLE_SCREEN_RECORD_PROTECT, value);
    }

    static boolean writeFingerprintTheme(Context context, boolean value) {
        return write(context, FINGERPRINT_THEME, value);
    }

    static boolean writeFingerprintThemeStyle(Context context, boolean value) {
        boolean saved = write(context, FINGERPRINT_THEME_STYLE, value);
        if (saved) {
            write(context, FINGERPRINT_THEME, value);
        }
        return saved;
    }

    static boolean writeFingerprintAccentFollow(Context context, boolean value) {
        return write(context, FINGERPRINT_ACCENT_FOLLOW, value);
    }

    static boolean writeOtaCard(Context context, boolean value) {
        return write(context, OTA_CARD, value);
    }

    static boolean writeBrowserHideSearchCard(Context context, boolean value) {
        return write(context, BROWSER_HIDE_SEARCH_CARD, value);
    }

    static boolean writeCardClockThemeGradient(Context context, boolean value) {
        return write(context, CARD_CLOCK_THEME_GRADIENT, value);
    }

    private static boolean write(Context context, String key, boolean value) {
        if (context == null) {
            return false;
        }
        try {
            return Boolean.valueOf(value).equals(read(context, key))
                    || Settings.Global.putInt(context.getContentResolver(), key, value ? 1 : 0);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
