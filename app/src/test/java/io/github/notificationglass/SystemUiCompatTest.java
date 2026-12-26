package io.github.notificationglass;

import android.app.Application;
import android.app.Instrumentation;

import java.lang.reflect.Method;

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

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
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
        System.out.println("SystemUiCompatTest PASS (10 checks)");
    }
}
