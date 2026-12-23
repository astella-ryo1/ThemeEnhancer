package io.github.notificationglass;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

final class ConfigBackup {
    private static final String SCHEMA = "notification-glass-config";
    private static final int SCHEMA_VERSION = 2;

    private ConfigBackup() {
    }

    record FallbackResult(
            ConfigData data,
            boolean pageWallpaperFallback,
            boolean desktopWallpaperFallback
    ) {
        boolean anyFallback() {
            return pageWallpaperFallback || desktopWallpaperFallback;
        }
    }

    record ConfigData(
            boolean moduleEnabled,
            Style style,
            int volumeStyle,
            int powerSliderStyle,
            int qsCornerRadius,
            boolean qsTheme,
            boolean ongoingSnowflakes,
            boolean notificationDarkSolid,
            boolean largeTileGlow,
            boolean tileLiquidGlass,
            boolean sliderLiquidEffect,
            boolean tileBlurStyle,
            boolean darkTheme,
            boolean bannerSync,
            int fluidCloudStyle,
            int lockIslandStyle,
            boolean characterArt,
            boolean autoBrightnessDim,
            boolean muteVolumeDim,
            boolean lockShortcuts,
            boolean lockThemeCharging,
            boolean chibiCharge,
            boolean lockPageBgSync,
            boolean lockCardShift,
            boolean lockBlankTapSwitch,
            int lockBlankTapPages,
            boolean lockHighRefreshRate,
            boolean lockCyclicSwipe,
            boolean lockCustomPage,
            boolean lockCustomPageBgSync,
            boolean lockPanoramicAod,
            boolean lockEntryAnimation,
            boolean lockWidgetStyleFollow,
            boolean lockSystemApplyGuard,
            String lockPageOrder,
            int lockFollow,
            int lockWallpaper,
            boolean lockSignature,
            boolean phoneArt,
            boolean chibiWallpaperEnabled,
            boolean chibiWallpaperFollow,
            boolean globalAdaptation,
            boolean disableFlagSecure,
            boolean disableScreenRecordProtect,
            boolean fingerprintTheme,
            boolean fingerprintThemeStyle,
            boolean fingerprintAccentFollow,
            boolean otaCard,
            boolean browserHideSearchCard,
            boolean cardClockThemeGradient,
            int iconStyle,
            int thirdPartyIconRadius,
            float thirdPartyIconCrop,
            float thirdPartyIconScale,
            boolean thirdPartyIconRemoveBg,
            String iconRules,
            int thirdPartyIconTint,
            int thirdPartyIconGlossStrength,
            int thirdPartyIconGradientStrength,
            int thirdPartyIconGradientHue,
            int wallpaperEffect,
            boolean wallpaperEffectEnabled,
            int moduleScopes,
            String renderOptions,
            String surfaceOptions,
            int pagePresetWallpaper,
            String pageCustomWallpaperId,
            int desktopBgMode,
            int desktopBgPreset,
            String desktopBgCustomId,
            String materialParams,
            int uiThemeMode,
            int uiThemeColor,
            int uiBgMode,
            String lockShortcutStart,
            String lockShortcutEnd,
            boolean lockShowLogo,
            boolean lockShowPhone,
            String lockActiveLogo,
            int scopeCount
    ) {}

    static ConfigData readCurrent(Context context, SharedPreferences uiPrefs, String uiModeKey, String uiColorKey,
            String uiBgKey) {
        return readCurrent(context, uiPrefs, uiModeKey, uiColorKey, uiBgKey, false, "", "");
    }

    static ConfigData readCurrent(Context context, SharedPreferences uiPrefs, String uiModeKey, String uiColorKey,
            String uiBgKey, boolean standaloneArtwork, String startShortcut, String endShortcut) {
        ThemePreferences.ModuleOptions module = ThemePreferences.readModule(context);
        RenderOptions render = RenderOptions.read(context);
        SurfaceOptions surface = SurfaceOptions.read(context, render);
        Boolean qs = ThemePreferences.readNotificationOption(context, ControlActivity.QS_THEME);
        Boolean ongoing = ThemePreferences.readNotificationOption(context, ControlActivity.ONGOING_SNOWFLAKES);
        Boolean darkSolid = ThemePreferences.readNotificationOption(context, ControlActivity.NOTIFICATION_DARK_SOLID);
        Boolean dark = ThemePreferences.read(context);
        boolean signature = false;
        boolean showLogo = true;
        boolean showPhone = true;
        String activeLogo = "";
        if (!standaloneArtwork) {
            SharedPreferences artPrefs = LockArtworkProvider.preferences(context);
            int artFlags = LockArtworkProvider.flags(artPrefs);
            signature = (artFlags & LockArtworkProvider.SIGNATURE) != 0;
            showLogo = (artFlags & LockArtworkProvider.SHOW_LOGO) != 0;
            showPhone = (artFlags & LockArtworkProvider.SHOW_PHONE) != 0;
            activeLogo = ConfigBackupPolicy.normalizeLockActiveLogo(
                    LockArtworkProvider.activeLogo(artPrefs), LockArtworkProvider.BRANDS);
        }
        String normStart = ConfigBackupPolicy.normalizeShortcutAction(startShortcut, LockScreenShortcuts.ACTIONS);
        String normEnd = ConfigBackupPolicy.normalizeShortcutAction(endShortcut, LockScreenShortcuts.ACTIONS);

        return new ConfigData(
                module.enabled(),
                module.style(),
                ThemePreferences.readVolumeStyle(context),
                ThemePreferences.readPowerSliderStyle(context),
                ThemePreferences.readQsCornerRadius(context),
                !Boolean.FALSE.equals(qs),
                Boolean.TRUE.equals(ongoing),
                Boolean.TRUE.equals(darkSolid),
                ThemePreferences.readLargeTileGlow(context),
                ThemePreferences.readTileLiquidGlass(context),
                ThemePreferences.readSliderLiquidEffect(context),
                ThemePreferences.readTileBlurStyle(context),
                Boolean.TRUE.equals(dark),
                ThemePreferences.readBannerSync(context),
                ThemePreferences.readFluidCloudStyle(context),
                ThemePreferences.readLockIslandStyle(context),
                ThemePreferences.readCharacterArt(context),
                ThemePreferences.readAutoBrightnessDim(context),
                ThemePreferences.readMuteVolumeDim(context),
                ThemePreferences.readLockShortcuts(context),
                ThemePreferences.readLockThemeCharging(context),
                ThemePreferences.readChibiCharge(context),
                ThemePreferences.readLockPageBgSync(context),
                ThemePreferences.readLockCardShift(context),
                ThemePreferences.readLockBlankTapSwitch(context),
                ThemePreferences.readLockBlankTapPages(context),
                ThemePreferences.readLockHighRefreshRate(context),
                ThemePreferences.readLockCyclicSwipe(context),
                ThemePreferences.readLockCustomPage(context),
                ThemePreferences.readLockCustomPageBgSync(context),
                ThemePreferences.readLockPanoramicAod(context),
                ThemePreferences.readLockEntryAnimation(context),
                ThemePreferences.readLockWidgetStyleFollow(context),
                ThemePreferences.readLockSystemApplyGuard(context),
                ThemePreferences.readLockPageOrder(context),
                ThemePreferences.readLockFollow(context),
                LockWallpaper.options(context),
                signature,
                ThemePreferences.readPhoneArt(context),
                ThemePreferences.readChibiWallpaperEnabled(context),
                ThemePreferences.readChibiWallpaperFollow(context),
                ThemePreferences.readGlobalAdaptation(context),
                ThemePreferences.readDisableFlagSecure(context),
                ThemePreferences.readDisableScreenRecordProtect(context),
                ThemePreferences.readFingerprintTheme(context),
                ThemePreferences.readFingerprintThemeStyle(context),
                ThemePreferences.readFingerprintAccentFollow(context),
                ThemePreferences.readOtaCard(context),
                ThemePreferences.readBrowserHideSearchCard(context),
                ThemePreferences.readCardClockThemeGradient(context),
                ThemePreferences.readIconStyle(context),
                ThemePreferences.readThirdPartyIconRadius(context),
                ThemePreferences.readThirdPartyIconCrop(context),
                ThemePreferences.readThirdPartyIconScale(context),
                ThemePreferences.readThirdPartyIconRemoveBg(context),
                ThemePreferences.iconRules(context),
                ThemePreferences.readThirdPartyIconTint(context),
                ThemePreferences.readThirdPartyIconGlossStrength(context),
                ThemePreferences.readThirdPartyIconGradientStrength(context),
                ThemePreferences.readThirdPartyIconGradientHue(context),
                ThemePreferences.readWallpaperEffect(context),
                ThemePreferences.readWallpaperEffectEnabled(context),
                ThemePreferences.readScopes(context),
                render.encode(),
                surface.encode(),
                ThemePreferences.readPagePresetWallpaper(context),
                ThemePreferences.readPageCustomWallpaperId(context),
                ThemePreferences.readDesktopBgMode(context),
                ThemePreferences.readDesktopBgPreset(context),
                ThemePreferences.readDesktopBgCustomId(context),
                MaterialParams.read(context).encode(),
                uiPrefs.getInt(uiModeKey, 0),
                uiPrefs.getInt(uiColorKey, RenderOptions.DEFAULT_COLOR),
                uiPrefs.getInt(uiBgKey, 0),
                normStart,
                normEnd,
                showLogo,
                showPhone,
                activeLogo,
                ThemePreferences.SCOPE_COUNT
        );
    }

    static ConfigData defaults(boolean keepModuleEnabled) {
        RenderOptions defaultRender = new RenderOptions(
                false,
                false,
                RenderOptions.SYSTEM,
                RenderOptions.DEFAULT_COLOR,
                false,
                Collections.nCopies(ThemePreferences.SCOPE_COUNT,
                        new RenderOptions.Override(RenderOptions.INHERIT, RenderOptions.DEFAULT_COLOR,
                                RenderOptions.INHERIT))
        );
        SurfaceOptions defaultSurface = new SurfaceOptions(
                SurfaceOptions.DEFAULT,
                SurfaceOptions.DEFAULT,
                Collections.nCopies(ThemePreferences.SCOPE_COUNT,
                        new SurfaceOptions.Choice(SurfaceOptions.INHERIT, SurfaceOptions.INHERIT)),
                SurfaceOptions.BackgroundParams.STANDARD
        );
        return new ConfigData(
                keepModuleEnabled,
                Style.OFF,
                ThemePreferences.VOLUME_STYLE_DEFAULT,
                ThemePreferences.POWER_SLIDER_DEFAULT,
                ThemePreferences.QS_CORNER_DEFAULT,
                true,  // qsTheme
                false,
                false,
                false,
                false, // tileLiquidGlass
                false, // sliderLiquidEffect
                false,
                false,
                false,
                ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                false, // characterArt
                false, // autoBrightnessDim
                false, // muteVolumeDim
                false, // lockShortcuts
                true,  // lockThemeCharging
                false, // chibiCharge
                false, // lockPageBgSync
                false, // lockCardShift
                false, // lockBlankTapSwitch
                0, // lockBlankTapPages
                false, // lockHighRefreshRate
                false, // lockCyclicSwipe
                false, // lockCustomPage
                false, // lockCustomPageBgSync
                false, // lockPanoramicAod
                true,  // lockEntryAnimation
                false, // lockWidgetStyleFollow
                false, // lockSystemApplyGuard
                ThemePreferences.DEFAULT_LOCK_PAGE_ORDER,
                0,
                0,
                false, // lockSignature
                true,  // phoneArt
                true,  // chibiWallpaperEnabled
                false, // chibiWallpaperFollow
                true,  // globalAdaptation
                false, // disableFlagSecure
                false, // disableScreenRecordProtect
                true,  // fingerprintTheme
                true,  // fingerprintThemeStyle
                false,
                false,
                false,
                false,
                ThemePreferences.ICON_STYLE_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT,
                false, // thirdPartyIconRemoveBg
                "", // iconRules
                ThemePreferences.THIRD_PARTY_ICON_TINT_OFF, // thirdPartyIconTint
                ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT,
                ThemePreferences.WALLPAPER_EFFECT_DEFAULT,
                true,  // wallpaperEffectEnabled
                ThemePreferences.ALL_MODIFICATION_SCOPES,
                defaultRender.encode(),
                defaultSurface.encode(),
                0,
                "",
                SurfaceOptions.DEFAULT,
                0,
                "",
                MaterialParams.STANDARD.encode(),
                0,
                RenderOptions.DEFAULT_COLOR,
                0,
                "",
                "",
                true,
                true,
                "",
                ThemePreferences.SCOPE_COUNT
        );
    }

    static ConfigData importFallback() {
        RenderOptions defaultRender = new RenderOptions(
                false,
                false,
                RenderOptions.SYSTEM,
                RenderOptions.DEFAULT_COLOR,
                false,
                Collections.nCopies(ThemePreferences.SCOPE_COUNT,
                        new RenderOptions.Override(RenderOptions.INHERIT, RenderOptions.DEFAULT_COLOR,
                                RenderOptions.INHERIT))
        );
        SurfaceOptions defaultSurface = new SurfaceOptions(
                SurfaceOptions.DEFAULT,
                SurfaceOptions.DEFAULT,
                Collections.nCopies(ThemePreferences.SCOPE_COUNT,
                        new SurfaceOptions.Choice(SurfaceOptions.INHERIT, SurfaceOptions.INHERIT)),
                SurfaceOptions.BackgroundParams.STANDARD
        );
        return new ConfigData(
                true,
                Style.OFF,
                ThemePreferences.VOLUME_STYLE_GRADIENT,
                ThemePreferences.POWER_SLIDER_GLASS,
                ThemePreferences.QS_CORNER_DEFAULT,
                true,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                true,
                ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS,
                ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS,
                true,
                false,
                false,
                false,
                true,
                false,
                true,
                true,
                true,
                ThemePreferences.LOCK_BLANK_TAP_ALL,
                false,
                true,
                true,
                true,
                false,
                true,
                false,
                false,
                ThemePreferences.DEFAULT_LOCK_PAGE_ORDER,
                ThemePreferences.FOLLOW_ALL,
                LockWallpaper.ALL,
                false,
                true,
                true,
                false,
                true,
                false,
                false,
                false,
                true,
                true,
                false,
                false,
                false,
                ThemePreferences.ICON_STYLE_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT,
                false,
                "",
                ThemePreferences.THIRD_PARTY_ICON_TINT_OFF,
                ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT,
                ThemePreferences.WALLPAPER_EFFECT_DEFAULT,
                true,
                ThemePreferences.ALL_MODIFICATION_SCOPES,
                defaultRender.encode(),
                defaultSurface.encode(),
                0,
                "",
                SurfaceOptions.DEFAULT,
                0,
                "",
                MaterialParams.STANDARD.encode(),
                0,
                RenderOptions.DEFAULT_COLOR,
                0,
                "",
                "",
                true,
                true,
                "",
                ThemePreferences.SCOPE_COUNT
        );
    }

    static FallbackResult sanitizeMissingCustomWallpapers(Context context, ConfigData data) {
        String pageId = data.pageCustomWallpaperId() == null ? "" : data.pageCustomWallpaperId().trim();
        boolean pageUsesCustom = ConfigBackupPolicy.surfaceUsesCustomBackground(data.surfaceOptions());
        boolean pageExists = !pageId.isEmpty() && CustomWallpaperStore.imageFile(context, pageId) != null;
        boolean pageFallback = (!pageId.isEmpty() && !pageExists) || (pageUsesCustom && !pageExists);

        String nextPageId = pageFallback ? "" : pageId;
        String nextSurfaceOptions = pageFallback
                ? ConfigBackupPolicy.stripCustomBackgroundFromSurfaceEncoded(data.surfaceOptions())
                : data.surfaceOptions();

        String desktopId = data.desktopBgCustomId() == null ? "" : data.desktopBgCustomId().trim();
        boolean desktopUsesCustom = data.desktopBgMode() == SurfaceOptions.CUSTOM;
        boolean desktopExists = !desktopId.isEmpty() && CustomWallpaperStore.imageFile(context, desktopId) != null;
        boolean desktopFallback = (!desktopId.isEmpty() && !desktopExists) || (desktopUsesCustom && !desktopExists);

        String nextDesktopId = desktopFallback ? "" : desktopId;
        int nextDesktopMode = (desktopFallback && desktopUsesCustom)
                ? SurfaceOptions.DEFAULT : data.desktopBgMode();

        if (!pageFallback && !desktopFallback) {
            return new FallbackResult(data, false, false);
        }
        ConfigData updated = new ConfigData(
                data.moduleEnabled(),
                data.style(),
                data.volumeStyle(),
                data.powerSliderStyle(),
                data.qsCornerRadius(),
                data.qsTheme(),
                data.ongoingSnowflakes(),
                data.notificationDarkSolid(),
                data.largeTileGlow(),
                data.tileLiquidGlass(),
                data.sliderLiquidEffect(),
                data.tileBlurStyle(),
                data.darkTheme(),
                data.bannerSync(),
                data.fluidCloudStyle(),
                data.lockIslandStyle(),
                data.characterArt(),
                data.autoBrightnessDim(),
                data.muteVolumeDim(),
                data.lockShortcuts(),
                data.lockThemeCharging(),
                data.chibiCharge(),
                data.lockPageBgSync(),
                data.lockCardShift(),
                data.lockBlankTapSwitch(),
                data.lockBlankTapPages(),
                data.lockHighRefreshRate(),
                data.lockCyclicSwipe(),
                data.lockCustomPage(),
                data.lockCustomPageBgSync(),
                data.lockPanoramicAod(),
                data.lockEntryAnimation(),
                data.lockWidgetStyleFollow(),
                data.lockSystemApplyGuard(),
                data.lockPageOrder(),
                data.lockFollow(),
                data.lockWallpaper(),
                data.lockSignature(),
                data.phoneArt(),
                data.chibiWallpaperEnabled(),
                data.chibiWallpaperFollow(),
                data.globalAdaptation(),
                data.disableFlagSecure(),
                data.disableScreenRecordProtect(),
                data.fingerprintTheme(),
                data.fingerprintThemeStyle(),
                data.fingerprintAccentFollow(),
                data.otaCard(),
                data.browserHideSearchCard(),
                data.cardClockThemeGradient(),
                data.iconStyle(),
                data.thirdPartyIconRadius(),
                data.thirdPartyIconCrop(),
                data.thirdPartyIconScale(),
                data.thirdPartyIconRemoveBg(),
                data.iconRules(),
                data.thirdPartyIconTint(),
                data.thirdPartyIconGlossStrength(),
                data.thirdPartyIconGradientStrength(),
                data.thirdPartyIconGradientHue(),
                data.wallpaperEffect(),
                data.wallpaperEffectEnabled(),
                data.moduleScopes(),
                data.renderOptions(),
                nextSurfaceOptions,
                data.pagePresetWallpaper(),
                nextPageId,
                nextDesktopMode,
                data.desktopBgPreset(),
                nextDesktopId,
                data.materialParams(),
                data.uiThemeMode(),
                data.uiThemeColor(),
                data.uiBgMode(),
                data.lockShortcutStart(),
                data.lockShortcutEnd(),
                data.lockShowLogo(),
                data.lockShowPhone(),
                data.lockActiveLogo(),
                data.scopeCount()
        );
        return new FallbackResult(updated, pageFallback, desktopFallback);
    }

    static String toJson(ConfigData data, String appVersion) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("schema", SCHEMA);
        root.put("schemaVersion", SCHEMA_VERSION);
        root.put("appVersion", appVersion == null ? "" : appVersion);
        root.put("exportedAt", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));

        JSONObject s = new JSONObject();
        s.put("module_enabled", data.moduleEnabled());
        s.put("style", data.style().name());
        s.put("volume_style", data.volumeStyle());
        s.put("power_slider_style", data.powerSliderStyle());
        s.put("qs_corner_radius", data.qsCornerRadius());
        s.put("qs_theme", data.qsTheme());
        s.put("ongoing_snowflakes", data.ongoingSnowflakes());
        s.put("notification_dark_solid", data.notificationDarkSolid());
        s.put("large_tile_glow", data.largeTileGlow());
        s.put("tile_liquid_glass", data.tileLiquidGlass());
        s.put("slider_liquid_effect", data.sliderLiquidEffect());
        s.put("tile_blur_style", data.tileBlurStyle());
        s.put("dark_theme", data.darkTheme());
        s.put("banner_sync", data.bannerSync());
        s.put("fluid_cloud_style", data.fluidCloudStyle());
        s.put("lock_island_style", data.lockIslandStyle());
        s.put("fluid_cloud_glass", data.fluidCloudStyle() == ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS);
        s.put("lock_notification_glass", data.lockIslandStyle() == ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS);
        s.put("character_art", data.characterArt());
        s.put("auto_brightness_dim", data.autoBrightnessDim());
        s.put("mute_volume_dim", data.muteVolumeDim());
        s.put("lock_shortcuts", data.lockShortcuts());
        s.put("lock_theme_charging", data.lockThemeCharging());
        s.put("chibi_charge", data.chibiCharge());
        s.put("lock_page_bg_sync", data.lockPageBgSync());
        s.put("lock_card_shift", data.lockCardShift());
        s.put("lock_blank_tap_switch", data.lockBlankTapSwitch());
        s.put("lock_blank_tap_pages", data.lockBlankTapPages());
        s.put("lock_high_refresh_rate", data.lockHighRefreshRate());
        s.put("lock_cyclic_swipe", data.lockCyclicSwipe());
        s.put("lock_custom_page", data.lockCustomPage());
        s.put("lock_custom_page_bg_sync", data.lockCustomPageBgSync());
        s.put("lock_panoramic_aod", data.lockPanoramicAod());
        s.put("lock_entry_animation", data.lockEntryAnimation());
        s.put("lock_widget_style_follow", data.lockWidgetStyleFollow());
        s.put("lock_system_apply_guard", data.lockSystemApplyGuard());
        s.put("lock_page_order", data.lockPageOrder());
        s.put("lock_follow", data.lockFollow());
        s.put("lock_wallpaper", data.lockWallpaper());
        s.put("lock_signature", data.lockSignature());
        s.put("phone_art", data.phoneArt());
        s.put("chibi_wallpaper_enabled", data.chibiWallpaperEnabled());
        s.put("chibi_wallpaper_follow", data.chibiWallpaperFollow());
        s.put("global_adaptation", data.globalAdaptation());
        s.put("disable_flag_secure", data.disableFlagSecure());
        s.put("disable_screen_record_protect", data.disableScreenRecordProtect());
        s.put("fingerprint_theme", data.fingerprintTheme());
        s.put("fingerprint_theme_style", data.fingerprintThemeStyle());
        s.put("fingerprint_accent_follow", data.fingerprintAccentFollow());
        s.put("ota_card", data.otaCard());
        s.put("browser_hide_search_card", data.browserHideSearchCard());
        s.put("card_clock_theme_gradient", data.cardClockThemeGradient());
        s.put("icon_style", data.iconStyle());
        s.put("third_party_icon_radius", data.thirdPartyIconRadius());
        s.put("third_party_icon_crop", (double) data.thirdPartyIconCrop());
        s.put("third_party_icon_scale", (double) data.thirdPartyIconScale());
        s.put("third_party_icon_remove_bg", data.thirdPartyIconRemoveBg());
        s.put("icon_rules", data.iconRules());
        s.put("third_party_icon_tint", data.thirdPartyIconTint());
        s.put("third_party_icon_gloss_strength", data.thirdPartyIconGlossStrength());
        s.put("third_party_icon_gradient_strength", data.thirdPartyIconGradientStrength());
        s.put("third_party_icon_gradient_hue", data.thirdPartyIconGradientHue());
        s.put("wallpaper_effect", data.wallpaperEffect());
        s.put("wallpaper_effect_enabled", data.wallpaperEffectEnabled());
        s.put("module_scopes", data.moduleScopes());
        s.put("render_options", data.renderOptions());
        s.put("surface_options", data.surfaceOptions());
        s.put("page_preset_wallpaper", data.pagePresetWallpaper());
        s.put("page_custom_wallpaper_id", data.pageCustomWallpaperId());
        s.put("desktop_bg_mode", data.desktopBgMode());
        s.put("desktop_bg_preset", data.desktopBgPreset());
        s.put("desktop_bg_custom_id", data.desktopBgCustomId());
        s.put("material_params", data.materialParams());
        s.put("ui_theme_mode", data.uiThemeMode());
        s.put("ui_theme_color", data.uiThemeColor());
        s.put("ui_bg_mode", data.uiBgMode());
        s.put("lock_shortcut_start",
                ConfigBackupPolicy.normalizeShortcutAction(data.lockShortcutStart(), LockScreenShortcuts.ACTIONS));
        s.put("lock_shortcut_end",
                ConfigBackupPolicy.normalizeShortcutAction(data.lockShortcutEnd(), LockScreenShortcuts.ACTIONS));
        s.put("lock_show_logo", data.lockShowLogo());
        s.put("lock_show_phone", data.lockShowPhone());
        s.put("lock_active_logo",
                ConfigBackupPolicy.normalizeLockActiveLogo(data.lockActiveLogo(), LockArtworkProvider.BRANDS));
        s.put("scope_count", data.scopeCount() > 0 ? data.scopeCount() : ThemePreferences.SCOPE_COUNT);
        root.put("settings", s);
        return root.toString(2);
    }

    static ConfigData fromJson(String raw) throws JSONException {
        if (raw == null || raw.isBlank()) {
            throw new JSONException("配置文件为空");
        }
        JSONObject root = new JSONObject(raw);
        if (!SCHEMA.equals(root.optString("schema"))) {
            throw new JSONException("不是有效的主题增强配置文件");
        }
        JSONObject s = root.optJSONObject("settings");
        if (s == null) {
            throw new JSONException("配置文件缺少 settings 字段");
        }
        ConfigData base = importFallback();

        Style style = base.style();
        String styleName = s.optString("style", style.name());
        try {
            style = "OUTLINE".equals(styleName) ? Style.COLOR : Style.valueOf(styleName);
        } catch (IllegalArgumentException ignored) {
            throw new JSONException("无法识别的通知样式：" + styleName);
        }

        String renderEncoded = s.optString("render_options", base.renderOptions());
        RenderOptions parsedRender = RenderOptions.decode(renderEncoded);
        if (parsedRender == null) {
            throw new JSONException("render_options 格式无效");
        }

        String surfaceEncoded = s.optString("surface_options", base.surfaceOptions());
        SurfaceOptions parsedSurface = SurfaceOptions.decode(surfaceEncoded);
        if (parsedSurface == null) {
            throw new JSONException("surface_options 格式无效");
        }

        String materialEncoded = s.optString("material_params", base.materialParams());
        MaterialParams parsedMaterial = MaterialParams.decode(materialEncoded);
        if (parsedMaterial == null) {
            throw new JSONException("material_params 格式无效");
        }

        int volumeStyle = clamp(s.optInt("volume_style", base.volumeStyle()),
                ThemePreferences.VOLUME_STYLE_DEFAULT, ThemePreferences.VOLUME_STYLE_FLAT_LIQUID_GLASS);
        int powerStyle = clamp(s.optInt("power_slider_style", base.powerSliderStyle()),
                ThemePreferences.POWER_SLIDER_DEFAULT, ThemePreferences.POWER_SLIDER_FLAT_GLASS);
        int qsCornerRadius = clamp(s.optInt("qs_corner_radius", base.qsCornerRadius()),
                ThemePreferences.QS_CORNER_DEFAULT, ThemePreferences.QS_CORNER_MAX);
        int lockFollow = s.optInt("lock_follow", base.lockFollow()) & ThemePreferences.FOLLOW_ALL;
        int lockWallpaper = s.optInt("lock_wallpaper", base.lockWallpaper()) & LockWallpaper.ALL;
        int iconStyle = clamp(s.optInt("icon_style", base.iconStyle()),
                ThemePreferences.ICON_STYLE_DEFAULT, ThemePreferences.ICON_STYLE_GLASS);
        int thirdPartyIconRadius = clamp(s.optInt("third_party_icon_radius", base.thirdPartyIconRadius()),
                ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT, ThemePreferences.THIRD_PARTY_ICON_RADIUS_MAX);
        float thirdPartyIconCrop = ConfigBackupPolicy.clampFloat(
                (float) s.optDouble("third_party_icon_crop", base.thirdPartyIconCrop()),
                ThemePreferences.THIRD_PARTY_ICON_CROP_MIN, ThemePreferences.THIRD_PARTY_ICON_CROP_MAX,
                base.thirdPartyIconCrop());
        float thirdPartyIconScale = ConfigBackupPolicy.clampFloat(
                (float) s.optDouble("third_party_icon_scale", base.thirdPartyIconScale()),
                ThemePreferences.THIRD_PARTY_ICON_SCALE_MIN, ThemePreferences.THIRD_PARTY_ICON_SCALE_MAX,
                base.thirdPartyIconScale());
        int wallpaperEffect = clamp(s.optInt("wallpaper_effect", base.wallpaperEffect()),
                ThemePreferences.WALLPAPER_EFFECT_DEFAULT, ThemePreferences.WALLPAPER_EFFECT_STARS);
        int pagePresetWallpaper = clamp(s.optInt("page_preset_wallpaper", base.pagePresetWallpaper()),
                0, CustomWallpaperStore.PRESET_COUNT - 1);
        String pageCustomWallpaperId = ConfigBackupPolicy.sanitizeCustomWallpaperId(s.optString("page_custom_wallpaper_id", base.pageCustomWallpaperId()));
        int desktopBgMode = clamp(s.optInt("desktop_bg_mode", base.desktopBgMode()),
                SurfaceOptions.DEFAULT, SurfaceOptions.CUSTOM);
        int desktopBgPreset = clamp(s.optInt("desktop_bg_preset", base.desktopBgPreset()),
                0, CustomWallpaperStore.PRESET_COUNT - 1);
        String desktopBgCustomId = ConfigBackupPolicy.sanitizeCustomWallpaperId(s.optString("desktop_bg_custom_id", base.desktopBgCustomId()));
        int inferredScopeCount = ConfigBackupPolicy.inferScopeCountFromEncoded(surfaceEncoded, renderEncoded);
        int rawScopeCount = s.optInt("scope_count", -1);
        int savedScopeCount = rawScopeCount > 0
                ? rawScopeCount
                : (inferredScopeCount > 0 ? inferredScopeCount : ThemePreferences.SCOPE_COUNT);
        int moduleScopes = s.has("module_scopes")
                ? ConfigBackupPolicy.migrateModuleScopes(
                        s.optInt("module_scopes", base.moduleScopes()),
                        savedScopeCount,
                        ThemePreferences.SCOPE_COUNT,
                        ThemePreferences.ALL_MODIFICATION_SCOPES)
                : base.moduleScopes();
        int uiThemeMode = clamp(s.optInt("ui_theme_mode", base.uiThemeMode()), 0, 2);
        int uiThemeColor = s.optInt("ui_theme_color", base.uiThemeColor()) & 0xffffff;
        int uiBgMode = clamp(s.optInt("ui_bg_mode", base.uiBgMode()), 0, 2);
        boolean lockPageBgSync = ConfigBackupPolicy.resolveLockPageBgSync(
                s.has("lock_page_bg_sync"), s.optBoolean("lock_page_bg_sync", base.lockPageBgSync()),
                s.has("lock_bouncer_wallpaper"), s.optBoolean("lock_bouncer_wallpaper", base.lockPageBgSync()),
                s.has("lock_custom_page_bg_sync"), s.optBoolean("lock_custom_page_bg_sync", base.lockCustomPageBgSync()),
                base.lockPageBgSync());
        int lockBlankTapPages = ConfigBackupPolicy.resolveBlankTapPages(
                s.has("lock_blank_tap_pages"), s.optInt("lock_blank_tap_pages", base.lockBlankTapPages()),
                s.has("lock_blank_tap_switch"), s.optBoolean("lock_blank_tap_switch", base.lockBlankTapSwitch()),
                base.lockBlankTapPages(), ThemePreferences.LOCK_BLANK_TAP_ALL);
        boolean lockBlankTapSwitch = lockBlankTapPages != 0;
        String iconRules = ConfigBackupPolicy.sanitizeIconRules(s.optString("icon_rules", base.iconRules()));
        String lockShortcutStart = ConfigBackupPolicy.normalizeShortcutAction(
                s.optString("lock_shortcut_start", base.lockShortcutStart()), LockScreenShortcuts.ACTIONS);
        String lockShortcutEnd = ConfigBackupPolicy.normalizeShortcutAction(
                s.optString("lock_shortcut_end", base.lockShortcutEnd()), LockScreenShortcuts.ACTIONS);
        boolean lockShowLogo = s.optBoolean("lock_show_logo", base.lockShowLogo());
        boolean lockShowPhone = s.optBoolean("lock_show_phone", base.lockShowPhone());
        String lockActiveLogo = ConfigBackupPolicy.normalizeLockActiveLogo(
                s.optString("lock_active_logo", base.lockActiveLogo()), LockArtworkProvider.BRANDS);

        return new ConfigData(
                s.optBoolean("module_enabled", base.moduleEnabled()),
                style,
                volumeStyle,
                powerStyle,
                qsCornerRadius,
                s.optBoolean("qs_theme", base.qsTheme()),
                s.optBoolean("ongoing_snowflakes", base.ongoingSnowflakes()),
                s.optBoolean("notification_dark_solid", base.notificationDarkSolid()),
                s.optBoolean("large_tile_glow", base.largeTileGlow()),
                s.optBoolean("tile_liquid_glass", base.tileLiquidGlass()),
                s.optBoolean("slider_liquid_effect", base.sliderLiquidEffect()),
                s.optBoolean("tile_blur_style", base.tileBlurStyle()),
                s.optBoolean("dark_theme", base.darkTheme()),
                s.optBoolean("banner_sync", base.bannerSync()),
                s.has("fluid_cloud_style")
                        ? Math.max(ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                                Math.min(ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS,
                                        s.optInt("fluid_cloud_style", base.fluidCloudStyle())))
                        : (s.has("fluid_cloud_glass")
                                ? (s.optBoolean("fluid_cloud_glass", false)
                                        ? ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS
                                        : ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT)
                                : base.fluidCloudStyle()),
                s.has("lock_island_style")
                        ? Math.max(ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
                                Math.min(ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS,
                                        s.optInt("lock_island_style", base.lockIslandStyle())))
                        : (s.has("lock_notification_glass")
                                ? (s.optBoolean("lock_notification_glass", false)
                                        ? ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS
                                        : ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT)
                                : base.lockIslandStyle()),
                s.optBoolean("character_art", base.characterArt()),
                s.optBoolean("auto_brightness_dim", base.autoBrightnessDim()),
                s.optBoolean("mute_volume_dim", base.muteVolumeDim()),
                s.optBoolean("lock_shortcuts", base.lockShortcuts()),
                s.optBoolean("lock_theme_charging", base.lockThemeCharging()),
                s.optBoolean("chibi_charge", base.chibiCharge()),
                lockPageBgSync,
                s.optBoolean("lock_card_shift", base.lockCardShift()),
                lockBlankTapSwitch,
                lockBlankTapPages,
                s.optBoolean("lock_high_refresh_rate", base.lockHighRefreshRate()),
                s.optBoolean("lock_cyclic_swipe", base.lockCyclicSwipe()),
                s.optBoolean("lock_custom_page", base.lockCustomPage()),
                lockPageBgSync,
                s.optBoolean("lock_panoramic_aod", base.lockPanoramicAod()),
                s.optBoolean("lock_entry_animation", base.lockEntryAnimation()),
                s.optBoolean("lock_widget_style_follow", base.lockWidgetStyleFollow()),
                s.optBoolean("lock_system_apply_guard", base.lockSystemApplyGuard()),
                ThemePreferences.normalizeLockPageOrder(
                        s.optString("lock_page_order", base.lockPageOrder()), true),
                lockFollow,
                lockWallpaper,
                s.optBoolean("lock_signature", base.lockSignature()),
                s.optBoolean("phone_art", base.phoneArt()),
                s.optBoolean("chibi_wallpaper_enabled", base.chibiWallpaperEnabled()),
                s.optBoolean("chibi_wallpaper_follow", base.chibiWallpaperFollow()),
                s.optBoolean("global_adaptation", base.globalAdaptation()),
                s.optBoolean("disable_flag_secure", base.disableFlagSecure()),
                s.optBoolean("disable_screen_record_protect", base.disableScreenRecordProtect()),
                s.optBoolean("fingerprint_theme", base.fingerprintTheme()),
                s.has("fingerprint_theme_style")
                        ? s.optBoolean("fingerprint_theme_style", base.fingerprintThemeStyle())
                        : s.optBoolean("fingerprint_theme", base.fingerprintThemeStyle()),
                s.optBoolean("fingerprint_accent_follow", base.fingerprintAccentFollow()),
                s.optBoolean("ota_card", base.otaCard()),
                s.optBoolean("browser_hide_search_card", base.browserHideSearchCard()),
                s.optBoolean("card_clock_theme_gradient", base.cardClockThemeGradient()),
                iconStyle,
                thirdPartyIconRadius,
                thirdPartyIconCrop,
                thirdPartyIconScale,
                s.optBoolean("third_party_icon_remove_bg", base.thirdPartyIconRemoveBg()),
                iconRules,
                clamp(s.optInt("third_party_icon_tint", base.thirdPartyIconTint()),
                        ThemePreferences.THIRD_PARTY_ICON_TINT_OFF, ThemePreferences.THIRD_PARTY_ICON_TINT_BOTH),
                clamp(s.optInt("third_party_icon_gloss_strength", base.thirdPartyIconGlossStrength()),
                        ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_MIN,
                        ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_MAX),
                clamp(s.optInt("third_party_icon_gradient_strength", base.thirdPartyIconGradientStrength()),
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_MIN,
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_MAX),
                clamp(s.optInt("third_party_icon_gradient_hue", base.thirdPartyIconGradientHue()),
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_MIN,
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_MAX),
                wallpaperEffect,
                s.optBoolean("wallpaper_effect_enabled", base.wallpaperEffectEnabled()),
                moduleScopes,
                parsedRender.encode(),
                parsedSurface.encode(),
                pagePresetWallpaper,
                pageCustomWallpaperId,
                desktopBgMode,
                desktopBgPreset,
                desktopBgCustomId,
                parsedMaterial.encode(),
                uiThemeMode,
                uiThemeColor,
                uiBgMode,
                lockShortcutStart,
                lockShortcutEnd,
                lockShowLogo,
                lockShowPhone,
                lockActiveLogo,
                ThemePreferences.SCOPE_COUNT
        );
    }

    static Intent applyToIntent(Intent intent, ConfigData data) {
        intent
                .putExtra(ControlActivity.MODULE_ENABLED, data.moduleEnabled())
                .putExtra(ControlActivity.STYLE, data.style().name())
                .putExtra(ControlActivity.VOLUME_STYLE, data.volumeStyle())
                .putExtra(ControlActivity.POWER_SLIDER_STYLE, data.powerSliderStyle())
                .putExtra(ControlActivity.QS_CORNER_RADIUS, data.qsCornerRadius())
                .putExtra(ControlActivity.QS_THEME, data.qsTheme())
                .putExtra(ControlActivity.ONGOING_SNOWFLAKES, data.ongoingSnowflakes())
                .putExtra(ControlActivity.NOTIFICATION_DARK_SOLID, data.notificationDarkSolid())
                .putExtra(ControlActivity.LARGE_TILE_GLOW, data.largeTileGlow())
                .putExtra(ControlActivity.TILE_LIQUID_GLASS, data.tileLiquidGlass())
                .putExtra(ControlActivity.SLIDER_LIQUID_EFFECT, data.sliderLiquidEffect())
                .putExtra(ControlActivity.TILE_BLUR_STYLE, data.tileBlurStyle())
                .putExtra(ControlActivity.DARK_THEME, data.darkTheme())
                .putExtra(ControlActivity.BANNER_SYNC, data.bannerSync())
                .putExtra(ControlActivity.FLUID_CLOUD_STYLE, data.fluidCloudStyle())
                .putExtra(ControlActivity.LOCK_ISLAND_STYLE, data.lockIslandStyle())
                .putExtra(ControlActivity.CHARACTER_ART, data.characterArt())
                .putExtra(ControlActivity.AUTO_BRIGHTNESS_DIM, data.autoBrightnessDim())
                .putExtra(ControlActivity.MUTE_VOLUME_DIM, data.muteVolumeDim())
                .putExtra(ControlActivity.LOCK_SHORTCUTS, data.lockShortcuts())
                .putExtra(ControlActivity.LOCK_THEME_CHARGING, data.lockThemeCharging())
                .putExtra(ControlActivity.CHIBI_CHARGE, data.chibiCharge())
                .putExtra(ControlActivity.LOCK_PAGE_BG_SYNC, data.lockPageBgSync())
                .putExtra(ControlActivity.LOCK_CARD_SHIFT, data.lockCardShift())
                .putExtra(ControlActivity.LOCK_BLANK_TAP_SWITCH, data.lockBlankTapSwitch())
                .putExtra(ControlActivity.LOCK_BLANK_TAP_PAGES, data.lockBlankTapPages())
                .putExtra(ControlActivity.LOCK_HIGH_REFRESH_RATE, data.lockHighRefreshRate())
                .putExtra(ControlActivity.LOCK_CYCLIC_SWIPE, data.lockCyclicSwipe())
                .putExtra(ControlActivity.LOCK_CUSTOM_PAGE, data.lockCustomPage())
                .putExtra(ControlActivity.LOCK_CUSTOM_PAGE_BG_SYNC, data.lockPageBgSync())
                .putExtra(ControlActivity.LOCK_PANORAMIC_AOD, data.lockPanoramicAod())
                .putExtra(ControlActivity.LOCK_ENTRY_ANIMATION, data.lockEntryAnimation())
                .putExtra(ControlActivity.LOCK_WIDGET_STYLE_FOLLOW, data.lockWidgetStyleFollow())
                .putExtra(ControlActivity.LOCK_SYSTEM_APPLY_GUARD, data.lockSystemApplyGuard())
                .putExtra(ControlActivity.LOCK_PAGE_ORDER, data.lockPageOrder())
                .putExtra(ControlActivity.LOCK_FOLLOW, data.lockFollow())
                .putExtra(ControlActivity.LOCK_WALLPAPER, data.lockWallpaper())
                .putExtra(ControlActivity.PHONE_ART, data.phoneArt())
                .putExtra(ControlActivity.CHIBI_WALLPAPER_ENABLED, data.chibiWallpaperEnabled())
                .putExtra(ControlActivity.CHIBI_WALLPAPER_FOLLOW, data.chibiWallpaperFollow())
                .putExtra(ControlActivity.GLOBAL_ADAPTATION, data.globalAdaptation())
                .putExtra(ControlActivity.DISABLE_FLAG_SECURE, data.disableFlagSecure())
                .putExtra(ControlActivity.DISABLE_SCREEN_RECORD_PROTECT, data.disableScreenRecordProtect())
                .putExtra(ControlActivity.FINGERPRINT_THEME, data.fingerprintTheme())
                .putExtra(ControlActivity.FINGERPRINT_THEME_STYLE, data.fingerprintThemeStyle())
                .putExtra(ControlActivity.FINGERPRINT_ACCENT_FOLLOW, data.fingerprintAccentFollow())
                .putExtra(ControlActivity.OTA_CARD, data.otaCard())
                .putExtra(ControlActivity.BROWSER_HIDE_SEARCH_CARD, data.browserHideSearchCard())
                .putExtra(ControlActivity.CARD_CLOCK_THEME_GRADIENT, data.cardClockThemeGradient())
                .putExtra(ControlActivity.ICON_STYLE, data.iconStyle())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_RADIUS, data.thirdPartyIconRadius())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_CROP, data.thirdPartyIconCrop())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_SCALE, data.thirdPartyIconScale())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_REMOVE_BG, data.thirdPartyIconRemoveBg())
                .putExtra(ControlActivity.ICON_RULES, data.iconRules())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_TINT, data.thirdPartyIconTint())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_GLOSS_STRENGTH, data.thirdPartyIconGlossStrength())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_GRADIENT_STRENGTH, data.thirdPartyIconGradientStrength())
                .putExtra(ControlActivity.THIRD_PARTY_ICON_GRADIENT_HUE, data.thirdPartyIconGradientHue())
                .putExtra(ControlActivity.WALLPAPER_EFFECT, data.wallpaperEffect())
                .putExtra(ControlActivity.WALLPAPER_EFFECT_ENABLED, data.wallpaperEffectEnabled())
                .putExtra(ControlActivity.MODULE_SCOPES, data.moduleScopes())
                .putExtra(ControlActivity.RENDER_OPTIONS, data.renderOptions())
                .putExtra(ControlActivity.SURFACE_OPTIONS, data.surfaceOptions())
                .putExtra(ControlActivity.PAGE_PRESET_WALLPAPER, data.pagePresetWallpaper())
                .putExtra(ControlActivity.PAGE_CUSTOM_WALLPAPER_ID, data.pageCustomWallpaperId())
                .putExtra(ControlActivity.DESKTOP_BG_MODE, data.desktopBgMode())
                .putExtra(ControlActivity.DESKTOP_BG_PRESET, data.desktopBgPreset())
                .putExtra(ControlActivity.DESKTOP_BG_CUSTOM_ID, data.desktopBgCustomId())
                .putExtra(ControlActivity.MATERIAL_PARAMS, data.materialParams());
        if (data.lockShortcutStart() != null && !data.lockShortcutStart().isEmpty()) {
            intent.putExtra(ControlActivity.IMPORT_SHORTCUT_START, data.lockShortcutStart());
        }
        if (data.lockShortcutEnd() != null && !data.lockShortcutEnd().isEmpty()) {
            intent.putExtra(ControlActivity.IMPORT_SHORTCUT_END, data.lockShortcutEnd());
        }
        return intent;
    }

    private static int clamp(int value, int min, int max) {
        return ConfigBackupPolicy.clampInt(value, min, max);
    }


}
