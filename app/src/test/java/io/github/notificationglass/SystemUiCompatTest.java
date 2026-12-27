package io.github.notificationglass;

import android.app.Application;
import android.app.Instrumentation;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class SystemUiCompatTest {
    private static final class Both {
        void onMaterialColorChanged() {}
        void onMaterialColorChanged(boolean animate) {}
    }

    private static final class NoArg {
        void onMaterialColorChanged() {}
    }

    private static final class Holder {
        boolean isPluginViewAttached;
        void attachPluginViewIfNeeded() {}
        android.view.View getRealPluginContainer() { return null; }
    }

    private static final class DifferentAttach {
        boolean isPluginViewAttached;
        void attachPluginViewIfNeeded(boolean animate) {}
        android.view.View getRealPluginContainer() { return null; }
    }

    private static final class MissingContainer {
        boolean isPluginViewAttached;
        void attachPluginViewIfNeeded() {}
    }

    private static final class MissingState {
        void attachPluginViewIfNeeded() {}
        android.view.View getRealPluginContainer() { return null; }
    }

    private static final class LegacyTileFull {
        void initLabelColor() {}
        void updateLabelColor() {}
    }

    private static class LegacyTileBase {
        void updateLabelColor() {}
    }

    private static final class LegacyTileSubclass extends LegacyTileBase {
        void initLabelColor() {}
    }

    private static final class LegacyTileC16 {
        int mState;
        android.widget.TextSwitcher mLabel;
        void initLabelColor() {}
    }

    private static final class LegacyTileWrongArgs {
        void initLabelColor() {}
        void updateLabelColor(int color) {}
    }

    private static final class DialogController {
        Object mOplusVolumeDialogView;
        void showH(int reason, boolean fromKey) {}
        void showH(int reason) {}
    }

    private static final class BlurManagerBoth {
        String lastReason;
        int noArgCalls;
        void refreshCurrentWallpaperBlurDrawable() { noArgCalls++; }
        void refreshCurrentWallpaperBlurDrawable(String reason) { lastReason = reason; }
    }

    private static final class BlurManagerNoArg {
        int noArgCalls;
        void refreshCurrentWallpaperBlurDrawable() { noArgCalls++; }
    }

    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void checkThemeIdentity() {
        String builtin = ThemePreferences.CUSTOM_THEME_ID;
        String local = ThemePreferences.LOCAL_THEME_ID;
        ThemeIdentity.Section empty = new ThemeIdentity.Section("", false, false);
        ThemeIdentity.Section other = new ThemeIdentity.Section("", true, false);
        ThemeIdentity.Section custom = new ThemeIdentity.Section(builtin, false, false);
        ThemeIdentity.Section imported = new ThemeIdentity.Section(local, false, false);
        ThemeIdentity.Section mixed = new ThemeIdentity.Section(builtin, true, false);
        ThemeIdentity full = ThemeIdentity.resolve(empty, empty, empty, empty, local);
        check(full.applied() && full.customIcons() && local.equals(full.wallpaperId()),
                "Whole-theme UUID restores the local archive and icon selection");
        check(!ThemeIdentity.resolve(empty, empty, empty, empty, "unrelated").applied(),
                "Unknown UUID must not enable a custom theme");
        check(!ThemeIdentity.resolve(other, empty, empty, empty, builtin).applied(),
                "Explicit foreign lock selection overrides stale UUID");
        ThemeIdentity partial = ThemeIdentity.resolve(empty, custom, imported, other, "");
        check(partial.applied() && local.equals(partial.wallpaperId()) && !partial.customIcons(),
                "Resolve wallpaper and third-party icons independently of the theme");
        check(!ThemeIdentity.resolve(custom, empty, empty, mixed, builtin).customIcons(),
                "Never override mixed icon packs with the system UUID");
        ThemeIdentity onlyIcons = ThemeIdentity.resolve(empty, empty, empty, custom, "");
        check(!onlyIcons.applied() && onlyIcons.customIcons(), "Icons alone do not enable the theme");
        check(!ThemeIdentity.resolve(empty, empty, custom, empty, "").applied(),
                "Wallpaper alone does not enable the theme");
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        checkThemeIdentity();
        check(SystemUiStartup.application(null, null) == null
                        && SystemUiStartup.application(new Object(), new Object[]{null}) == null,
                "Ignore non-application callbacks in both SystemUI modules");
        Method fallback = SystemUiStartup.resolve(SystemUiCompatTest.class.getClassLoader());
        check(fallback.equals(Instrumentation.class.getDeclaredMethod("callApplicationOnCreate", Application.class)),
                "Unknown SystemUI must use the instrumentation callback");
        check(HeadsUpContrast.resolveRefresh(Both.class).getParameterCount() == 1,
                "Prefer the original boolean callback");
        check(HeadsUpContrast.resolveRefresh(NoArg.class).getParameterCount() == 0,
                "Accept the legacy no-argument callback");
        check(HeadsUpContrast.resolveRefresh(Object.class) == null,
                "A missing refresh method must not disable text correction");
        check(HeadsUpContrast.standardMode("NORMAL_LIGHT") && HeadsUpContrast.standardMode("NORMAL_DARK")
                        && HeadsUpContrast.standardMode("MATERIAL"), "Support known system palettes");
        check(!HeadsUpContrast.standardMode("COLOR_NOTIFICATION") && !HeadsUpContrast.standardMode("UNINITIATED")
                        && !HeadsUpContrast.standardMode("OTHER"), "Preserve custom and unknown palettes");
        check(ControlCenterTheme.DevicePlugin.resolve(Holder.class).attach().getParameterCount() == 0,
                "Keep native device plugin support when all members match");
        for (Class<?> incompatible : new Class<?>[]{DifferentAttach.class, MissingContainer.class, MissingState.class}) {
            try {
                ControlCenterTheme.DevicePlugin.resolve(incompatible);
                throw new AssertionError("Incomplete plugin accepted: " + incompatible);
            } catch (NoSuchMethodException | NoSuchFieldException expected) {
                // Device plugin installation is skipped as a unit.
            }
        }
        check(ControlCenterTheme.LegacyTileLabels.resolveRefresh(LegacyTileFull.class) != null
                        && ControlCenterTheme.LegacyTileLabels.resolveRefresh(LegacyTileFull.class).getParameterCount() == 0,
                "Resolve no-arg updateLabelColor on C17 legacy tile");
        check(ControlCenterTheme.LegacyTileLabels.resolveRefresh(LegacyTileSubclass.class) != null,
                "Resolve inherited updateLabelColor on legacy tile subclass");
        check(ControlCenterTheme.LegacyTileLabels.resolveRefresh(LegacyTileC16.class) == null
                        && ControlCenterTheme.LegacyTileLabels.resolveRefresh(LegacyTileWrongArgs.class) == null,
                "Allow missing or incompatible updateLabelColor on C16 legacy tile");
        LegacyTileC16 tile = new LegacyTileC16();
        ControlCenterTheme.LegacyTileLabels labels = ControlCenterTheme.LegacyTileLabels.resolveFallback(tile.getClass());
        check(labels != null && !labels.active(tile), "Ignore unavailable tiles");
        tile.mState = 1;
        check(!labels.active(tile), "Keep inactive tile colors");
        tile.mState = 2;
        check(labels.active(tile), "Refresh active C16 switcher immediately");
        check(ControlCenterTheme.LegacyTileLabels.resolveFallback(LegacyTileWrongArgs.class) == null,
                "Isolate missing label fields");
        check(Style.canAutoApplyShade(Style.COLOR, false, true, false)
                        && !Style.canAutoApplyShade(Style.GLASS, false, true, true),
                "After hook rollback, ignore stale inputs and only allow self-drawn presets");
        check(Style.canAutoApplyShade(Style.COLOR, false, false, false)
                        && Style.canAutoApplyShade(Style.LIQUID_GLASS, false, false, false)
                        && Style.canAutoApplyShade(Style.FLAT_GLASS, false, false, false),
                "Allow programmatic styles to auto-apply without C17 material controller");
        check(!Style.canAutoApplyShade(Style.GLASS, false, false, false),
                "Do not auto-apply system glass without C17 material controller");
        check(!Style.canAutoApplyShade(Style.OFF, false, false, false)
                        && !Style.canAutoApplyShade(null, false, false, false),
                "Ignore OFF and null styles during auto-apply");
        check(!Style.canAutoApplyShade(Style.COLOR, true, false, false),
                "Keep waiting for material inputs when C17 controller is installed");
        check(Style.canAutoApplyShade(Style.COLOR, true, true, true)
                        && Style.canAutoApplyShade(Style.GLASS, true, true, true),
                "Auto-apply when C17 controller has supported shade inputs");
        check(!Style.canAutoApplyShade(Style.GLASS, true, true, false),
                "Reject unsupported shade inputs when C17 controller is installed");
        Map<String, Integer> resCache = new HashMap<>();
        AtomicInteger lookupCount = new AtomicInteger();
        ResourceIds.Lookup lookup = (name, defType, defPackage) -> {
            lookupCount.incrementAndGet();
            if ("com.android.systemui".equals(defPackage) && "id".equals(defType) && "start_button".equals(name)) {
                return 0x7f0a0de2;
            }
            return 0;
        };
        check(ResourceIds.resolve(resCache, lookup, "com.android.systemui", "id", "start_button") == 0x7f0a0de2
                        && ResourceIds.resolve(resCache, lookup, "com.android.systemui", "id", "start_button") == 0x7f0a0de2
                        && lookupCount.get() == 1,
                "Resolve resource ID by name and cache hit");
        check(ResourceIds.resolve(resCache, lookup, "com.android.systemui", "dimen", "missing") == 0
                        && ResourceIds.resolve(resCache, lookup, "com.android.systemui", "dimen", "missing") == 0
                        && lookupCount.get() == 3,
                "Retry misses without caching zero");
        check(ResourceIds.resolve(resCache, (name, type, pkg) -> 0x7f0a0d56,
                        "com.android.systemui", "dimen", "missing") == 0x7f0a0d56
                        && ResourceIds.resolve(resCache, lookup, "com.android.systemui", "dimen", "missing")
                        == 0x7f0a0d56 && lookupCount.get() == 3,
                "Cache the first successful lookup after a miss");
        resCache.put("app:id/late", 0);
        check(ResourceIds.resolve(resCache, (name, type, pkg) -> 7, "app", "id", "late") == 7,
                "Retry a previously cached zero");
        check(ResourceIds.resolve(resCache, lookup, null, "id", "start_button") == 0
                        && ResourceIds.resolve(resCache, lookup, "com.android.systemui", "", "start_button") == 0,
                "Reject null or blank resource lookup arguments safely");
        BlurManagerBoth blurBoth = new BlurManagerBoth();
        Method blurStringMethod = LockBouncerWallpaper.BlurRefreshCompat.resolveRefreshMethod(BlurManagerBoth.class);
        LockBouncerWallpaper.BlurRefreshCompat.invokeRefresh(blurStringMethod, blurBoth, "lockWallpaperChanged");
        check(blurStringMethod.getParameterCount() == 1
                        && "lockWallpaperChanged".equals(blurBoth.lastReason) && blurBoth.noArgCalls == 0,
                "Prefer 1-arg refreshCurrentWallpaperBlurDrawable(String) when available");
        BlurManagerNoArg blurNoArg = new BlurManagerNoArg();
        Method blurNoArgMethod = LockBouncerWallpaper.BlurRefreshCompat.resolveRefreshMethod(BlurManagerNoArg.class);
        LockBouncerWallpaper.BlurRefreshCompat.invokeRefresh(blurNoArgMethod, blurNoArg, "lockWallpaperChanged");
        check(blurNoArgMethod.getParameterCount() == 0 && blurNoArg.noArgCalls == 1,
                "Fall back to 0-arg refreshCurrentWallpaperBlurDrawable() on F.10 and C16");
        try {
            LockBouncerWallpaper.BlurRefreshCompat.resolveRefreshMethod(Object.class);
            throw new AssertionError("Missing refreshCurrentWallpaperBlurDrawable must fail");
        } catch (NoSuchMethodException expected) {
            // Handled by optional install isolation.
        }
        DialogController controller = new DialogController();
        Method show = VolumeAppearance.DialogCompat.resolveShow(DialogController.class);
        check(show.equals(DialogController.class.getDeclaredMethod("showH", int.class, boolean.class)),
                "Select the two-argument showH overload");
        java.lang.reflect.Field existing = DialogController.class.getDeclaredField("mOplusVolumeDialogView");
        check(VolumeAppearance.DialogCompat.existingDialog(existing, controller, Holder.class) == null,
                "Wait for initDialog when showH has no existing instance");
        controller.mOplusVolumeDialogView = new Holder();
        check(VolumeAppearance.DialogCompat.existingDialog(existing, controller, Holder.class)
                        == controller.mOplusVolumeDialogView,
                "Recover an existing dialog after enabling a custom style");
        check(VolumeAppearance.DialogCompat.existingDialog(existing, controller, String.class) == null,
                "Reject an incompatible dialog");
        check(VolumeAppearance.DialogCompat.resolvePanelAmount(Float.NaN, true) == 1f,
                "Fallback to 1.0 panel amount when expanded without VolumeBgBlurRuntime");
        check(VolumeAppearance.DialogCompat.resolvePanelAmount(Float.NaN, false) == 0f,
                "Fallback to 0.0 panel amount when collapsed without VolumeBgBlurRuntime");
        check(VolumeAppearance.DialogCompat.resolvePanelAmount(0.45f, false) == 0.45f,
                "Preserve finite tracked volume panel amount");
        check(VolumeAppearance.DialogCompat.resolvePanelAmount(-0.2f, true) == 0f
                        && VolumeAppearance.DialogCompat.resolvePanelAmount(1.5f, false) == 1f,
                "Clamp out-of-range tracked volume panel amount to [0, 1]");
        check(WallpaperDim.brightnessForWhiteText(100, 100, (x, y) -> 0xff505050) == 255,
                "Keep dark wallpaper un-dimmed for white text");
        check(WallpaperDim.brightnessForWhiteText(100, 100, (x, y) -> 0xffc8c8c8) == 145,
                "Dim bright wallpaper matching LockWallpaper white-text threshold (samples[85]=200 -> 145)");
        check(WallpaperDim.brightnessForWhiteText(0, 100, (x, y) -> 0xffffffff) == 255
                        && WallpaperDim.brightnessForWhiteText(100, 0, null) == 255,
                "Fallback to 255 on invalid dimensions or null pixel sampler");
        check(WallpaperDim.resolveDim(200, false, 180) == 200
                        && WallpaperDim.resolveDim(200, true, 180) == 180
                        && WallpaperDim.resolveDim(145, true, 180) == 145,
                "Apply night brightness cap only when nightDim is active");
        System.out.println("SystemUiCompatTest PASS (" + checks + " checks)");
    }
}
