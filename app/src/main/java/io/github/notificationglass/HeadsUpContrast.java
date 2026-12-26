package io.github.notificationglass;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Text-only fallback for firmware without the complete HeadsUpAppearance blur pipeline. */
final class HeadsUpContrast {
    private static final String ROW = "com.android.systemui.statusbar.notification.row.";
    private static final String MATERIAL = "com.oplus.systemui.notification.row.material.";

    private final BooleanSupplier enabled;
    private final Class<?> layout;
    private final Class<?> row;
    private final Field background;
    private final Method baseLayer;
    private final Method applyColor;
    private final Method refresh;
    private final Method getRow;
    private final Object light;
    private final Object dark;
    private WeakReference<View> current = new WeakReference<>(null);
    private Object lastPalette;
    private boolean pending;
    private boolean loggedCorrection;

    HeadsUpContrast(ClassLoader loader, BooleanSupplier enabled) throws ReflectiveOperationException {
        this.enabled = enabled;
        layout = GlassModule.load(loader, "com.oplus.systemui.notification.headsup.windowframe.HeadsUpLayout");
        row = GlassModule.load(loader, ROW + "ExpandableNotificationRow");
        background = GlassModule.field(GlassModule.load(loader, ROW + "ActivatableNotificationView"),
                "mBackgroundNormal");
        baseLayer = GlassModule.exact(background.getType(), "getBaseBackgroundLayer");
        Class<?> mode = GlassModule.load(loader, MATERIAL + "MaterialColorMode");
        light = mode.getField("NORMAL_LIGHT").get(null);
        dark = mode.getField("NORMAL_DARK").get(null);
        applyColor = GlassModule.exact(GlassModule.load(loader, MATERIAL + "MaterialColorApplier"),
                "applyColorMode", Context.class, row, mode);
        getRow = GlassModule.exact(layout, "getRow");
        refresh = resolveRefresh(layout);
    }

    static Method resolveRefresh(Class<?> layout) {
        try {
            return GlassModule.exact(layout, "onMaterialColorChanged", boolean.class);
        } catch (NoSuchMethodException missingBoolean) {
            try {
                return GlassModule.exact(layout, "onMaterialColorChanged");
            } catch (NoSuchMethodException missingBoth) {
                return null;
            }
        }
    }

    void install(List<XC_MethodHook.Unhook> hooks) {
        GlassModule.addHook(hooks, applyColor, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Object corrected = correctedPalette(param.args[1], param.args[2]);
                if (corrected != null) {
                    param.args[2] = corrected;
                    if (!loggedCorrection) {
                        loggedCorrection = true;
                        XposedBridge.log("NotificationGlass: native banner contrast applied, darkText="
                                + (corrected == light));
                    }
                }
            }
        });
    }

    void installRowMode(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> controller = GlassModule.load(loader, MATERIAL + "NotificationMaterialColorModeController");
        Method mode = GlassModule.exact(controller, "getMaterialColorModeForRow", row, boolean.class);
        if (mode.getReturnType() != applyColor.getParameterTypes()[2]) {
            throw new NoSuchMethodException("Unexpected banner color mode type");
        }
        GlassModule.addHook(hooks, mode, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()) {
                    Object corrected = correctedPalette(param.args[0], param.getResult());
                    if (corrected != null) {
                        param.setResult(corrected);
                    }
                }
            }
        });
    }

    private Object correctedPalette(Object candidate, Object original) throws ReflectiveOperationException {
        if (!(original instanceof Enum<?> mode) || !standardMode(mode.name())
                || !(candidate instanceof View view) || !layout.isInstance(view.getParent())
                || !enabled.getAsBoolean() || getRow.invoke(view.getParent()) != view) {
            return null;
        }
        return palette(view);
    }

    static boolean standardMode(String name) {
        return "NORMAL_LIGHT".equals(name) || "NORMAL_DARK".equals(name) || "MATERIAL".equals(name);
    }

    private Object palette(View view) throws ReflectiveOperationException {
        if (!(background.get(view) instanceof View layer)) {
            return null;
        }
        Object drawable = baseLayer.invoke(layer);
        int color;
        if (drawable instanceof ColorDrawable solid) {
            color = solid.getColor();
        } else if (drawable instanceof GradientDrawable shape) {
            ColorStateList fill = shape.getColor();
            if (fill == null || shape.getColors() != null) {
                return null;
            }
            color = fill.getColorForState(layer.getDrawableState(), fill.getDefaultColor());
        } else {
            return null;
        }
        // Leave transparent, blurred and multicolor surfaces to SystemUI.
        if (Color.alpha(color) < 192) {
            return null;
        }
        return Color.luminance(color) >= .18f ? light : dark;
    }

    boolean canRefresh() {
        return refresh != null;
    }

    void installRefresh(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Method added = GlassModule.exact(layout, "onViewAddedInternal", View.class, String.class);
        GlassModule.addHook(hooks, added, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && row.isInstance(param.args[0])) {
                    current = new WeakReference<>((View) param.args[0]);
                    lastPalette = null;
                    pending = false;
                    if (enabled.getAsBoolean()) {
                        refresh();
                    }
                }
            }
        });
    }

    void installTint(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Method tint = GlassModule.exact(background.getType(), "setTint", int.class);
        GlassModule.addHook(hooks, tint, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = current.get();
                if (!param.hasThrowable() && view != null && background.get(view) == param.thisObject
                        && layout.isInstance(view.getParent()) && enabled.getAsBoolean()) {
                    refresh();
                }
            }
        });
    }

    void refresh() {
        View view = current.get();
        if (view == null || pending || !layout.isInstance(view.getParent())) {
            return;
        }
        pending = true;
        WeakReference<View> token = current;
        view.postOnAnimation(() -> {
            if (current != token) {
                return;
            }
            pending = false;
            if (!view.isAttachedToWindow() || !layout.isInstance(view.getParent())) {
                return;
            }
            try {
                if (getRow.invoke(view.getParent()) != view) {
                    return;
                }
                Object next = enabled.getAsBoolean() ? palette(view) : null;
                if (next != lastPalette) {
                    lastPalette = next;
                    if (refresh.getParameterCount() == 0) {
                        refresh.invoke(view.getParent());
                    } else {
                        refresh.invoke(view.getParent(), false);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        });
    }
}
