package io.github.notificationglass;

/** Standalone ThemePreset unit tests. Run with javac/java or Gradle :app:testDebugUnitTest. */
public final class ThemePresetTest {

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        testSpecs();
        testResolveGlassBackground();
        testDetectInitialPreset();
        testVisibilityAndClamping();
        System.out.println("ThemePresetTest PASS (all 4 test groups)");
    }

    private static void testSpecs() {
        ThemePreset.Spec def = ThemePreset.specFor(ThemePreset.DEFAULT, ThemePreset.BG_PRESET);
        check(def.style() == Style.GLASS, "DEFAULT style must be Style.GLASS");
        check(!def.bannerSync(), "DEFAULT bannerSync must be false");
        check(def.volumeStyle() == ThemePreset.VOLUME_DEFAULT, "DEFAULT volumeStyle must be 0");
        check(def.powerSliderStyle() == ThemePreset.POWER_DEFAULT, "DEFAULT powerSliderStyle must be 0");
        check(!def.qsTheme(), "DEFAULT qsTheme must be false");
        check(!def.ongoingSnowflakes(), "DEFAULT ongoingSnowflakes must be false");
        check(!def.notificationDarkSolid(), "DEFAULT notificationDarkSolid must be false");
        check(!def.tileBlurStyle(), "DEFAULT tileBlurStyle must be false");
        check(!def.tileLiquidGlass(), "DEFAULT tileLiquidGlass must be false");
        check(!def.sliderLiquidEffect(), "DEFAULT sliderLiquidEffect must be false");
        check(def.fluidCloudStyle() == ThemePreset.FLUID_SYSTEM, "DEFAULT fluidCloudStyle must be SYSTEM");
        check(def.lockIslandStyle() == ThemePreset.FLUID_SYSTEM, "DEFAULT lockIslandStyle must be SYSTEM");
        check(def.darkTheme(), "DEFAULT darkTheme must be true");
        check(!def.colorEnabled(), "DEFAULT colorEnabled must be false");
        check(def.colorMode() == ThemePreset.RENDER_SYSTEM, "DEFAULT colorMode must be SYSTEM");
        check(def.cards() == ThemePreset.SURFACE_DEFAULT, "DEFAULT cards must be DEFAULT");
        check(def.background() == ThemePreset.BG_DEFAULT, "DEFAULT background must be DEFAULT");
        check(def.iconStyle() == ThemePreset.ICON_DEFAULT, "DEFAULT iconStyle must be DEFAULT");
        checkSharedBaseline(def, "DEFAULT");
        check(!def.browserHideSearchCard(), "DEFAULT browserHideSearchCard must be false");
        check(!def.otaCard(), "DEFAULT otaCard must be false");

        ThemePreset.Spec solid = ThemePreset.specFor(ThemePreset.SOLID, ThemePreset.BG_DEFAULT);
        check(solid.style() == Style.COLOR, "SOLID style must be COLOR");
        check(solid.bannerSync(), "SOLID bannerSync must be true");
        check(solid.volumeStyle() == ThemePreset.VOLUME_COLOR, "SOLID volumeStyle mismatch");
        check(solid.powerSliderStyle() == ThemePreset.POWER_COLOR, "SOLID powerSliderStyle mismatch");
        check(solid.qsTheme(), "SOLID qsTheme must be true");
        check(solid.ongoingSnowflakes(), "SOLID ongoingSnowflakes must be true");
        check(!solid.notificationDarkSolid(), "SOLID notificationDarkSolid must be false");
        check(!solid.tileBlurStyle(), "SOLID tileBlurStyle must be false");
        check(!solid.tileLiquidGlass(), "SOLID tileLiquidGlass must be false");
        check(!solid.sliderLiquidEffect(), "SOLID sliderLiquidEffect must be false");
        check(solid.fluidCloudStyle() == ThemePreset.FLUID_SYSTEM, "SOLID fluidCloudStyle must be SYSTEM");
        check(solid.lockIslandStyle() == ThemePreset.FLUID_SYSTEM, "SOLID lockIslandStyle must be SYSTEM");
        check(solid.darkTheme(), "SOLID darkTheme must be true");
        check(solid.colorEnabled() && solid.colorMode() == ThemePreset.RENDER_LOCK,
                "SOLID must follow lock theme color");
        check(solid.cards() == ThemePreset.SURFACE_COLOR && solid.background() == ThemePreset.BG_COLOR,
                "SOLID surface mismatch");
        check(solid.iconStyle() == ThemePreset.ICON_GRADIENT, "SOLID iconStyle must be GRADIENT");
        checkSharedBaseline(solid, "SOLID");
        check(!solid.browserHideSearchCard(), "SOLID browserHideSearchCard must be false");
        check(solid.otaCard(), "SOLID otaCard must be true");
        ThemePreset.Extras expectedDefaultExtras = new ThemePreset.Extras(
                false, false, true, true, false, false, 0, 0);
        check(ThemePreset.extrasFor(ThemePreset.DEFAULT).equals(expectedDefaultExtras),
                "DEFAULT extras mismatch");
        ThemePreset.Extras expectedThemedExtras = new ThemePreset.Extras(
                true, true, true, true, true, true, 20, 40);
        for (int p : new int[]{ThemePreset.SOLID, ThemePreset.GLASS, ThemePreset.LIQUID_GLASS}) {
            check(ThemePreset.extrasFor(p).equals(expectedThemedExtras),
                    "Themed preset extras mismatch: " + p);
        }
        check(ThemePreset.extrasFor(ThemePreset.NONE).equals(ThemePreset.Extras.NONE),
                "NONE extras must be NONE");
        check(ThemePreset.extrasFor(ThemePreset.CUSTOM).equals(ThemePreset.Extras.NONE),
                "CUSTOM extras must be NONE");

        ThemePreset.Spec glass = ThemePreset.specFor(ThemePreset.GLASS, ThemePreset.BG_COLOR);
        check(glass.style() == Style.FLAT_GLASS, "GLASS style must be FLAT_GLASS");
        check(glass.bannerSync(), "GLASS bannerSync must be true");
        check(glass.volumeStyle() == ThemePreset.VOLUME_FLAT_GLASS, "GLASS volumeStyle mismatch");
        check(glass.powerSliderStyle() == ThemePreset.POWER_FLAT_GLASS, "GLASS powerSliderStyle mismatch");
        check(glass.qsTheme(), "GLASS qsTheme must be true");
        check(!glass.ongoingSnowflakes(), "GLASS ongoingSnowflakes must be false");
        check(!glass.tileLiquidGlass() && !glass.sliderLiquidEffect()
                && glass.fluidCloudStyle() == ThemePreset.FLUID_FLAT_GLASS
                && glass.lockIslandStyle() == ThemePreset.FLUID_FLAT_GLASS,
                "GLASS must use flat glass fluid/lock styles and disable tile/slider liquid");
        check(glass.darkTheme(), "GLASS darkTheme must be true");
        check(glass.colorEnabled() && glass.colorMode() == ThemePreset.RENDER_LOCK,
                "GLASS must follow lock theme color");
        check(glass.cards() == ThemePreset.SURFACE_FLAT_GLASS, "GLASS cards mismatch");
        check(glass.background() == ThemePreset.BG_LOCK, "GLASS must switch COLOR bg to LOCK");
        check(glass.iconStyle() == ThemePreset.ICON_GLASS, "GLASS iconStyle must be GLASS");
        checkSharedBaseline(glass, "GLASS");
        check(glass.browserHideSearchCard() && glass.otaCard(),
                "GLASS must enable browserHideSearchCard and otaCard");

        ThemePreset.Spec liquid = ThemePreset.specFor(ThemePreset.LIQUID_GLASS, ThemePreset.BG_PRESET);
        check(liquid.style() == Style.LIQUID_GLASS, "LIQUID_GLASS style mismatch");
        check(liquid.bannerSync(), "LIQUID_GLASS bannerSync must be true");
        check(liquid.volumeStyle() == ThemePreset.VOLUME_LIQUID_GLASS_NO_LIQUID,
                "LIQUID_GLASS volumeStyle must be liquid-glass without wave");
        check(liquid.powerSliderStyle() == ThemePreset.POWER_LIQUID_GLASS,
                "LIQUID_GLASS powerSliderStyle mismatch");
        check(liquid.qsTheme(), "LIQUID_GLASS qsTheme must be true");
        check(!liquid.ongoingSnowflakes(), "LIQUID_GLASS ongoingSnowflakes must be false");
        check(liquid.tileLiquidGlass()
                && liquid.fluidCloudStyle() == ThemePreset.FLUID_LIQUID_GLASS
                && liquid.lockIslandStyle() == ThemePreset.FLUID_LIQUID_GLASS,
                "LIQUID_GLASS must enable tile/fluid/lock liquid glass");
        check(!liquid.sliderLiquidEffect(), "LIQUID_GLASS sliderLiquidEffect must be false");
        check(liquid.darkTheme(), "LIQUID_GLASS darkTheme must be true");
        check(liquid.colorEnabled() && liquid.colorMode() == ThemePreset.RENDER_LOCK,
                "LIQUID_GLASS must follow lock theme color");
        check(liquid.cards() == ThemePreset.SURFACE_LIQUID_GLASS, "LIQUID_GLASS cards mismatch");
        check(liquid.background() == ThemePreset.BG_PRESET, "LIQUID_GLASS must preserve PRESET bg");
        check(liquid.iconStyle() == ThemePreset.ICON_GLASS, "LIQUID_GLASS iconStyle must be GLASS");
        checkSharedBaseline(liquid, "LIQUID_GLASS");
        check(liquid.browserHideSearchCard() && liquid.otaCard(),
                "LIQUID_GLASS must enable browserHideSearchCard and otaCard");

        boolean rejectedCustom = false;
        try {
            ThemePreset.specFor(ThemePreset.CUSTOM, ThemePreset.BG_DEFAULT);
        } catch (IllegalArgumentException expected) {
            rejectedCustom = true;
        }
        check(rejectedCustom, "CUSTOM must not have a concrete spec");
    }

    private static void checkSharedBaseline(ThemePreset.Spec spec, String label) {
        check(spec.lockCardShift(), label + " lockCardShift must be true");
        check(spec.lockHighRefreshRate(), label + " lockHighRefreshRate must be true");
        check(spec.lockPageBgSync(), label + " lockPageBgSync must be true");
        check(spec.lockCyclicSwipe(), label + " lockCyclicSwipe must be true");
        check(spec.lockBlankTapPages() == ThemePreset.LOCK_BLANK_TAP_ALL,
                label + " lockBlankTapPages must be LOCK_BLANK_TAP_ALL");
        check(spec.chibiWallpaperFollow(), label + " chibiWallpaperFollow must be true");
        check(spec.cardClockThemeGradient(), label + " cardClockThemeGradient must be true");
        check(spec.lockChargingStyle() == ThemePreset.LOCK_CHARGING_FOLLOW,
                label + " lockChargingStyle must be LOCK_CHARGING_FOLLOW");
        check(spec.wallpaperEffect() == ThemePreset.WALLPAPER_EFFECT_FOLLOW,
                label + " wallpaperEffect must be WALLPAPER_EFFECT_FOLLOW");
        check(spec.desktopBgMode() == ThemePreset.BG_LOCK,
                label + " desktopBgMode must be BG_LOCK");
    }

    private static void testResolveGlassBackground() {
        check(ThemePreset.resolveGlassBackground(ThemePreset.BG_DEFAULT) == ThemePreset.BG_LOCK,
                "BG_DEFAULT -> BG_LOCK");
        check(ThemePreset.resolveGlassBackground(ThemePreset.BG_COLOR) == ThemePreset.BG_LOCK,
                "BG_COLOR -> BG_LOCK");
        check(ThemePreset.resolveGlassBackground(ThemePreset.BG_LOCK) == ThemePreset.BG_LOCK,
                "BG_LOCK preserved");
        check(ThemePreset.resolveGlassBackground(ThemePreset.BG_PRESET) == ThemePreset.BG_PRESET,
                "BG_PRESET preserved");
        check(ThemePreset.resolveGlassBackground(ThemePreset.BG_CUSTOM) == ThemePreset.BG_CUSTOM,
                "BG_CUSTOM preserved");
    }

    private static void testDetectInitialPreset() {
        for (int preset = ThemePreset.DEFAULT; preset <= ThemePreset.LIQUID_GLASS; preset++) {
            ThemePreset.Spec spec = ThemePreset.specFor(preset, ThemePreset.BG_DEFAULT);
            check(ThemePreset.detectInitialPreset(spec, false, false, true) == preset,
                    "Expected exact match for preset " + preset);
            check(ThemePreset.detectInitialPreset(spec, true, false, true) == ThemePreset.CUSTOM,
                    "Scope surface override must yield CUSTOM for preset " + preset);
            check(ThemePreset.detectInitialPreset(spec, false, true, true) == ThemePreset.CUSTOM,
                    "Scope color override must yield CUSTOM for preset " + preset);
        }

        // Wallpaper background variants still match GLASS / LIQUID_GLASS.
        ThemePreset.Spec glassCustomBg = ThemePreset.specFor(ThemePreset.GLASS, ThemePreset.BG_CUSTOM);
        check(ThemePreset.detectInitialPreset(glassCustomBg, false, false, true) == ThemePreset.GLASS,
                "GLASS with BG_CUSTOM must still match GLASS");

        ThemePreset.Spec liquidPresetBg = ThemePreset.specFor(ThemePreset.LIQUID_GLASS, ThemePreset.BG_PRESET);
        check(ThemePreset.detectInitialPreset(liquidPresetBg, false, false, true) == ThemePreset.LIQUID_GLASS,
                "LIQUID_GLASS with BG_PRESET must still match LIQUID_GLASS");

        // When icon pack does not support zip styles, iconStyle difference is ignored.
        ThemePreset.Spec solidDefaultIcon = new ThemePreset.Spec(
                Style.COLOR, true,
                ThemePreset.VOLUME_COLOR, ThemePreset.POWER_COLOR,
                true, true, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                true, ThemePreset.RENDER_LOCK,
                ThemePreset.SURFACE_COLOR, ThemePreset.BG_COLOR,
                ThemePreset.ICON_DEFAULT,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, true,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(solidDefaultIcon, false, false, true) == ThemePreset.CUSTOM,
                "With zip icon support, wrong iconStyle must yield CUSTOM");
        check(ThemePreset.detectInitialPreset(solidDefaultIcon, false, false, false) == ThemePreset.SOLID,
                "Without zip icon support, iconStyle must be ignored");

        // Flipping any baseline optimization or optional component flag must yield CUSTOM.
        ThemePreset.Spec solidMissingShift = new ThemePreset.Spec(
                Style.COLOR, true,
                ThemePreset.VOLUME_COLOR, ThemePreset.POWER_COLOR,
                true, true, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                true, ThemePreset.RENDER_LOCK,
                ThemePreset.SURFACE_COLOR, ThemePreset.BG_COLOR,
                ThemePreset.ICON_GRADIENT,
                false, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, true,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(solidMissingShift, false, false, true) == ThemePreset.CUSTOM,
                "Missing lockCardShift must yield CUSTOM");

        ThemePreset.Spec solidWithOta = new ThemePreset.Spec(
                Style.COLOR, true,
                ThemePreset.VOLUME_COLOR, ThemePreset.POWER_COLOR,
                true, true, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                true, ThemePreset.RENDER_LOCK,
                ThemePreset.SURFACE_COLOR, ThemePreset.BG_COLOR,
                ThemePreset.ICON_GRADIENT,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, false,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(solidWithOta, false, false, true) == ThemePreset.CUSTOM,
                "SOLID with otaCard=false must yield CUSTOM");

        ThemePreset.Spec solidWithoutOngoing = new ThemePreset.Spec(
                Style.COLOR, true,
                ThemePreset.VOLUME_COLOR, ThemePreset.POWER_COLOR,
                true, false, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                true, ThemePreset.RENDER_LOCK,
                ThemePreset.SURFACE_COLOR, ThemePreset.BG_COLOR,
                ThemePreset.ICON_GRADIENT,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, true,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(solidWithoutOngoing, false, false, true) == ThemePreset.CUSTOM,
                "SOLID with ongoingSnowflakes=false must yield CUSTOM");

        ThemePreset.Spec defaultWrongDesktopBg = new ThemePreset.Spec(
                Style.GLASS, false,
                ThemePreset.VOLUME_DEFAULT, ThemePreset.POWER_DEFAULT,
                false, false, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                false, ThemePreset.RENDER_SYSTEM,
                ThemePreset.SURFACE_DEFAULT, ThemePreset.BG_DEFAULT,
                ThemePreset.ICON_DEFAULT,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, false,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_DEFAULT);
        check(ThemePreset.detectInitialPreset(defaultWrongDesktopBg, false, false, true) == ThemePreset.CUSTOM,
                "Deviating desktopBgMode must yield CUSTOM");

        ThemePreset.Spec defaultWrongEffect = new ThemePreset.Spec(
                Style.GLASS, false,
                ThemePreset.VOLUME_DEFAULT, ThemePreset.POWER_DEFAULT,
                false, false, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                false, ThemePreset.RENDER_SYSTEM,
                ThemePreset.SURFACE_DEFAULT, ThemePreset.BG_DEFAULT,
                ThemePreset.ICON_DEFAULT,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, false,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_DEFAULT, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(defaultWrongEffect, false, false, true) == ThemePreset.CUSTOM,
                "Deviating wallpaperEffect must yield CUSTOM");

        ThemePreset.Spec defaultWrongCharging = new ThemePreset.Spec(
                Style.GLASS, false,
                ThemePreset.VOLUME_DEFAULT, ThemePreset.POWER_DEFAULT,
                false, false, false, false,
                false, false, ThemePreset.FLUID_SYSTEM, ThemePreset.FLUID_SYSTEM,
                true,
                false, ThemePreset.RENDER_SYSTEM,
                ThemePreset.SURFACE_DEFAULT, ThemePreset.BG_DEFAULT,
                ThemePreset.ICON_DEFAULT,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                false, false,
                ThemePreset.LOCK_CHARGING_DEFAULT, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(defaultWrongCharging, false, false, true) == ThemePreset.CUSTOM,
                "Deviating lockChargingStyle must yield CUSTOM");

        // ConfigBackup.defaults() reset baseline (Style.OFF, qsTheme=true, rest off) -> NONE (-1).
        ThemePreset.Spec resetBaseline = new ThemePreset.Spec(
                Style.OFF, false,
                ThemePreset.VOLUME_DEFAULT, ThemePreset.POWER_DEFAULT,
                true, false, false, false,
                false, false, ThemePreset.FLUID_DEFAULT, ThemePreset.FLUID_DEFAULT,
                false,
                false, ThemePreset.RENDER_SYSTEM,
                ThemePreset.SURFACE_DEFAULT, ThemePreset.BG_DEFAULT,
                ThemePreset.ICON_DEFAULT,
                false, false, false, false, 0,
                false, false,
                false, false,
                ThemePreset.LOCK_CHARGING_DEFAULT, ThemePreset.WALLPAPER_EFFECT_DEFAULT, ThemePreset.BG_DEFAULT);
        check(ThemePreset.detectInitialPreset(resetBaseline, false, false, true) == ThemePreset.NONE,
                "Reset baseline must yield NONE");

        // Mixed config -> CUSTOM.
        ThemePreset.Spec mixed = new ThemePreset.Spec(
                Style.LIQUID_GLASS, true,
                ThemePreset.VOLUME_COLOR, ThemePreset.POWER_LIQUID_GLASS,
                true, false, false, false,
                true, true, ThemePreset.FLUID_LIQUID_GLASS, ThemePreset.FLUID_LIQUID_GLASS,
                true,
                true, ThemePreset.RENDER_LOCK,
                ThemePreset.SURFACE_LIQUID_GLASS, ThemePreset.BG_LOCK,
                ThemePreset.ICON_GLASS,
                true, true, true, true, ThemePreset.LOCK_BLANK_TAP_ALL,
                true, true,
                true, true,
                ThemePreset.LOCK_CHARGING_FOLLOW, ThemePreset.WALLPAPER_EFFECT_FOLLOW, ThemePreset.BG_LOCK);
        check(ThemePreset.detectInitialPreset(mixed, false, false, true) == ThemePreset.CUSTOM,
                "Mixed config must yield CUSTOM");
        check(ThemePreset.detectInitialPreset(null, false, false, true) == ThemePreset.NONE,
                "Null spec must yield NONE");
    }

    private static void testVisibilityAndClamping() {
        check(!ThemePreset.showsFeaturesTab(ThemePreset.NONE), "NONE hides features tab");
        check(!ThemePreset.showsFeaturesTab(ThemePreset.DEFAULT), "DEFAULT hides features tab");
        check(!ThemePreset.showsFeaturesTab(ThemePreset.SOLID), "SOLID hides features tab");
        check(!ThemePreset.showsFeaturesTab(ThemePreset.GLASS), "GLASS hides features tab");
        check(!ThemePreset.showsFeaturesTab(ThemePreset.LIQUID_GLASS), "LIQUID_GLASS hides features tab");
        check(ThemePreset.showsFeaturesTab(ThemePreset.CUSTOM), "CUSTOM shows features tab");

        check(ThemePreset.clampStoredPreset(-99) == ThemePreset.NONE, "clamp low");
        check(ThemePreset.clampStoredPreset(99) == ThemePreset.NONE, "clamp high");
        for (int p = ThemePreset.NONE; p <= ThemePreset.CUSTOM; p++) {
            check(ThemePreset.clampStoredPreset(p) == p, "clamp valid " + p);
        }
        check(ThemePreset.LABELS.length == ThemePreset.PRESET_COUNT, "LABELS length");
        check(ThemePreset.SEGMENT_WEIGHTS.length == ThemePreset.PRESET_COUNT, "SEGMENT_WEIGHTS length");
    }
}
