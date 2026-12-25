package io.github.notificationglass;

/**
 * Pure Java definition of the home-screen 5-position theme preset control.
 * Avoids any android.* imports so it can be unit-tested directly with javac/java.
 */
final class ThemePreset {
    static final int NONE = -1;
    static final int DEFAULT = 0;
    static final int SOLID = 1;
    static final int GLASS = 2;
    static final int LIQUID_GLASS = 3;
    static final int CUSTOM = 4;

    static final int PRESET_COUNT = 5;
    static final String[] LABELS = {"默认", "纯色", "玻璃", "液态玻璃", "自定义"};
    static final float[] SEGMENT_WEIGHTS = {1.0f, 1.0f, 1.0f, 1.48f, 1.18f};

    // Mirrors ThemePreferences / RenderOptions / SurfaceOptions constants.
    static final int VOLUME_DEFAULT = 0;
    static final int VOLUME_COLOR = 2;
    static final int VOLUME_LIQUID_GLASS_NO_LIQUID = 3; // VOLUME_STYLE_GLASS ("液态玻璃")
    static final int VOLUME_FLAT_GLASS = 5; // VOLUME_STYLE_FLAT_GLASS ("玻璃")

    static final int POWER_DEFAULT = 0;
    static final int POWER_COLOR = 1;
    static final int POWER_LIQUID_GLASS = 2; // POWER_SLIDER_GLASS ("液态玻璃")
    static final int POWER_FLAT_GLASS = 3; // POWER_SLIDER_FLAT_GLASS ("玻璃")

    static final int ICON_DEFAULT = 0;
    static final int ICON_GRADIENT = 1;
    static final int ICON_GLASS = 2;

    static final int RENDER_SYSTEM = 0;
    static final int RENDER_LOCK = 1;

    static final int SURFACE_DEFAULT = 0;
    static final int SURFACE_COLOR = 1;
    static final int SURFACE_LIQUID_GLASS = 2; // SurfaceOptions.GLASS
    static final int SURFACE_FLAT_GLASS = 3; // SurfaceOptions.FLAT_GLASS
    static final int BG_DEFAULT = 0;
    static final int BG_COLOR = 1;
    static final int BG_LOCK = 2;
    static final int BG_PRESET = 3;
    static final int BG_CUSTOM = 4;

    static final int LOCK_BLANK_TAP_ALL = (1 << 0) | (1 << 1) | (1 << 2);

    static final int FLUID_DEFAULT = 0;
    static final int FLUID_SYSTEM = 1;
    static final int FLUID_FLAT_GLASS = 2;
    static final int FLUID_LIQUID_GLASS = 3;

    static final int LOCK_CHARGING_DEFAULT = 0;
    static final int LOCK_CHARGING_FOLLOW = 1;
    static final int LOCK_CHARGING_CHIBI = 2;

    static final int WALLPAPER_EFFECT_DEFAULT = 0;
    static final int WALLPAPER_EFFECT_FOLLOW = 1;

    private ThemePreset() {
    }

    record Spec(
            Style style,
            boolean bannerSync,
            int volumeStyle,
            int powerSliderStyle,
            boolean qsTheme,
            boolean ongoingSnowflakes,
            boolean notificationDarkSolid,
            boolean tileBlurStyle,
            boolean tileLiquidGlass,
            boolean sliderLiquidEffect,
            int fluidCloudStyle,
            int lockIslandStyle,
            boolean darkTheme,
            boolean colorEnabled,
            int colorMode,
            int cards,
            int background,
            int iconStyle,
            boolean lockCardShift,
            boolean lockHighRefreshRate,
            boolean lockPageBgSync,
            boolean lockCyclicSwipe,
            int lockBlankTapPages,
            boolean chibiWallpaperFollow,
            boolean cardClockThemeGradient,
            boolean browserHideSearchCard,
            boolean otaCard,
            int lockChargingStyle,
            int wallpaperEffect,
            int desktopBgMode
    ) {}

    /** Per-preset feature-page extras written on top of the clean default baseline. */
    record Extras(
            boolean largeTileGlow,
            boolean characterArt,
            boolean autoBrightnessDim,
            boolean muteVolumeDim,
            boolean fingerprintAccentFollow,
            boolean lockWidgetStyleFollow,
            int bgTransparency,
            int bgBackdropBlur
    ) {
        static final Extras NONE = new Extras(false, false, false, false, false, false, 0, 0);
    }

    static Extras extrasFor(int preset) {
        return switch (preset) {
            case DEFAULT -> new Extras(false, false, true, true, false, false, 0, 0);
            case SOLID, GLASS, LIQUID_GLASS -> new Extras(true, true, true, true, true, true, 20, 40);
            default -> Extras.NONE;
        };
    }

    static boolean isPresetMode(int preset) {
        return preset >= DEFAULT && preset <= LIQUID_GLASS;
    }

    static boolean showsFeaturesTab(int preset) {
        return preset == CUSTOM;
    }

    static int clampStoredPreset(int value) {
        return value >= NONE && value <= CUSTOM ? value : NONE;
    }

    static String label(int preset) {
        return preset >= DEFAULT && preset <= CUSTOM ? LABELS[preset] : "";
    }

    static String noteFor(int preset) {
        return switch (preset) {
            case DEFAULT -> "系统外观 + 锁屏与桌面基础优化";
            case SOLID -> "默认基础 + 主题纯色与渐变图标";
            case GLASS -> "默认基础 + 磨砂玻璃与组件优化";
            case LIQUID_GLASS -> "默认基础 + 液态折射与组件优化";
            case CUSTOM -> "自定义：已展开功能菜单自由微调";
            default -> "未选择预设 · 可点选档位或自定义";
        };
    }

    static int resolveGlassBackground(int currentBackground) {
        if (currentBackground == BG_LOCK || currentBackground == BG_PRESET || currentBackground == BG_CUSTOM) {
            return currentBackground;
        }
        return BG_LOCK;
    }

    static Spec specFor(int preset, int currentBackground) {
        int glassBg = resolveGlassBackground(currentBackground);
        return switch (preset) {
            case DEFAULT -> new Spec(
                    Style.GLASS, false,
                    VOLUME_DEFAULT, POWER_DEFAULT,
                    false, false, false, false,
                    false, false, FLUID_SYSTEM, FLUID_SYSTEM,
                    true,
                    false, RENDER_SYSTEM,
                    SURFACE_DEFAULT, BG_DEFAULT,
                    ICON_DEFAULT,
                    true, true, true, true, LOCK_BLANK_TAP_ALL,
                    true, true,
                    false, false,
                    LOCK_CHARGING_FOLLOW, WALLPAPER_EFFECT_FOLLOW, BG_LOCK);
            case SOLID -> new Spec(
                    Style.COLOR, true,
                    VOLUME_COLOR, POWER_COLOR,
                    true, true, false, false,
                    false, false, FLUID_SYSTEM, FLUID_SYSTEM,
                    true,
                    true, RENDER_LOCK,
                    SURFACE_COLOR, BG_COLOR,
                    ICON_GRADIENT,
                    true, true, true, true, LOCK_BLANK_TAP_ALL,
                    true, true,
                    false, true,
                    LOCK_CHARGING_FOLLOW, WALLPAPER_EFFECT_FOLLOW, BG_LOCK);
            case GLASS -> new Spec(
                    Style.FLAT_GLASS, true,
                    VOLUME_FLAT_GLASS, POWER_FLAT_GLASS,
                    true, false, false, false,
                    false, false, FLUID_FLAT_GLASS, FLUID_FLAT_GLASS,
                    true,
                    true, RENDER_LOCK,
                    SURFACE_FLAT_GLASS, glassBg,
                    ICON_GLASS,
                    true, true, true, true, LOCK_BLANK_TAP_ALL,
                    true, true,
                    true, true,
                    LOCK_CHARGING_FOLLOW, WALLPAPER_EFFECT_FOLLOW, BG_LOCK);
            case LIQUID_GLASS -> new Spec(
                    Style.LIQUID_GLASS, true,
                    VOLUME_LIQUID_GLASS_NO_LIQUID, POWER_LIQUID_GLASS,
                    true, false, false, false,
                    true, false, FLUID_LIQUID_GLASS, FLUID_LIQUID_GLASS,
                    true,
                    true, RENDER_LOCK,
                    SURFACE_LIQUID_GLASS, glassBg,
                    ICON_GLASS,
                    true, true, true, true, LOCK_BLANK_TAP_ALL,
                    true, true,
                    true, true,
                    LOCK_CHARGING_FOLLOW, WALLPAPER_EFFECT_FOLLOW, BG_LOCK);
            default -> throw new IllegalArgumentException("Not a concrete preset mode: " + preset);
        };
    }

    static int detectInitialPreset(
            Spec current,
            boolean hasScopeSurfaceOverride,
            boolean hasScopeColorOverride,
            boolean supportsZipIconStyle) {
        if (current == null) {
            return NONE;
        }
        if (!hasScopeSurfaceOverride && !hasScopeColorOverride) {
            for (int preset = DEFAULT; preset <= LIQUID_GLASS; preset++) {
                Spec target = specFor(preset, current.background());
                if (matchesSpec(current, target, supportsZipIconStyle)) {
                    return preset;
                }
            }
            if (isResetBaseline(current, supportsZipIconStyle)) {
                return NONE;
            }
        }
        return CUSTOM;
    }

    private static boolean matchesSpec(Spec current, Spec target, boolean supportsZipIconStyle) {
        boolean iconMatches = !supportsZipIconStyle || current.iconStyle() == target.iconStyle();
        return current.style() == target.style()
                && current.bannerSync() == target.bannerSync()
                && current.volumeStyle() == target.volumeStyle()
                && current.powerSliderStyle() == target.powerSliderStyle()
                && current.qsTheme() == target.qsTheme()
                && current.ongoingSnowflakes() == target.ongoingSnowflakes()
                && current.notificationDarkSolid() == target.notificationDarkSolid()
                && current.tileBlurStyle() == target.tileBlurStyle()
                && current.tileLiquidGlass() == target.tileLiquidGlass()
                && current.sliderLiquidEffect() == target.sliderLiquidEffect()
                && current.fluidCloudStyle() == target.fluidCloudStyle()
                && current.lockIslandStyle() == target.lockIslandStyle()
                && current.darkTheme() == target.darkTheme()
                && current.colorEnabled() == target.colorEnabled()
                && current.colorMode() == target.colorMode()
                && current.cards() == target.cards()
                && current.background() == target.background()
                && iconMatches
                && current.lockCardShift() == target.lockCardShift()
                && current.lockHighRefreshRate() == target.lockHighRefreshRate()
                && current.lockPageBgSync() == target.lockPageBgSync()
                && current.lockCyclicSwipe() == target.lockCyclicSwipe()
                && current.lockBlankTapPages() == target.lockBlankTapPages()
                && current.chibiWallpaperFollow() == target.chibiWallpaperFollow()
                && current.cardClockThemeGradient() == target.cardClockThemeGradient()
                && current.browserHideSearchCard() == target.browserHideSearchCard()
                && current.otaCard() == target.otaCard()
                && current.lockChargingStyle() == target.lockChargingStyle()
                && current.wallpaperEffect() == target.wallpaperEffect()
                && current.desktopBgMode() == target.desktopBgMode();
    }

    private static boolean isResetBaseline(Spec current, boolean supportsZipIconStyle) {
        boolean iconDefault = !supportsZipIconStyle || current.iconStyle() == ICON_DEFAULT;
        return current.style() == Style.OFF
                && !current.bannerSync()
                && current.volumeStyle() == VOLUME_DEFAULT
                && current.powerSliderStyle() == POWER_DEFAULT
                && current.qsTheme()
                && !current.ongoingSnowflakes()
                && !current.notificationDarkSolid()
                && !current.tileBlurStyle()
                && !current.tileLiquidGlass()
                && !current.sliderLiquidEffect()
                && current.fluidCloudStyle() == FLUID_DEFAULT
                && current.lockIslandStyle() == FLUID_DEFAULT
                && !current.darkTheme()
                && !current.colorEnabled()
                && current.colorMode() == RENDER_SYSTEM
                && current.cards() == SURFACE_DEFAULT
                && current.background() == BG_DEFAULT
                && iconDefault
                && !current.lockCardShift()
                && !current.lockHighRefreshRate()
                && !current.lockPageBgSync()
                && !current.lockCyclicSwipe()
                && current.lockBlankTapPages() == 0
                && !current.chibiWallpaperFollow()
                && !current.cardClockThemeGradient()
                && !current.browserHideSearchCard()
                && !current.otaCard()
                && current.lockChargingStyle() == LOCK_CHARGING_DEFAULT
                && current.wallpaperEffect() == WALLPAPER_EFFECT_DEFAULT
                && current.desktopBgMode() == BG_DEFAULT;
    }
}
