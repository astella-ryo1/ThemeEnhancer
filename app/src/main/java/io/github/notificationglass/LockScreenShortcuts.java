package io.github.notificationglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class LockScreenShortcuts {
    private static final String CONTROLLER = "com.oplus.systemui.keyguard.OplusKeyguardBottomAreaController";
    private static final String FLOWS = "kotlinx.coroutines.flow.";
    private static final String FUNCTIONS = "kotlin.jvm.functions.";
    private static final String DRAWABLE = "com.oplus.systemui.keyguard.view.OplusLaunchableImageView";
    private static final String THEME_ENGINE = "com.oplus.uiengine.ctrl.EngineKeyguardCtrl";
    private static final String ENTRANCE = "com.zplus.engine.entrance.";
    private static final String THEME_CAMERA = ENTRANCE + "CameraEntranceButton";
    private static final String STORE =
            "com.oplus.systemui.keyguard.domain.quickaffordance.AffordanceSqlHelper";
    static final List<String> ACTIONS = List.of("none", "flashlight", "camera", "dail", "pictorial",
            "voice_record", "calculator", "wechat_bizshortcut", "wechat_pay", "alipay_bizshorcut", "alipay_pay");
    static final String[] ACTION_LABELS = {"无", "手电筒", "相机", "拨号", "乐划锁屏",
            "录音", "计算器", "微信扫一扫", "微信收付款", "支付宝扫一扫", "支付宝收付款"};

    private static final String START_BUTTON_NAME = "start_button";
    private static final String END_BUTTON_NAME = "end_button";

    private final LockScreenGlass glass;
    private final Slot start = new Slot();
    private final Slot end = new Slot();
    private final LockShortcutTouch touch;
    private final WeakHashMap<View, Slot> candidates = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> hidden = new WeakHashMap<>();
    private final WeakHashMap<View, Background> backgrounds = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> trackedButtons = new WeakHashMap<>();
    private final WeakHashMap<Class<?>, Boolean> entranceHooks = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> themeEntrances = new WeakHashMap<>();
    private volatile boolean enabled;
    private Object shortcutFlow;
    private Method setFlowValue;

    LockScreenShortcuts(LockScreenGlass glass) {
        this.glass = glass;
        touch = new LockShortcutTouch(() -> enabled && glass.isLockScreen());
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            for (View view : List.copyOf(hidden.keySet())) {
                restore(view);
            }
        }
        for (View view : List.copyOf(themeEntrances.keySet())) {
            view.invalidate();
            if (view.getParent() instanceof View parent) {
                parent.invalidate();
            }
        }
        if (shortcutFlow != null) {
            try {
                setFlowValue.invoke(shortcutFlow, enabled);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }
        glass.refresh();
    }

    void installSelectionVisibility(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> controller = GlassModule.load(loader, CONTROLLER);
        Class<?> themeGate = GlassModule.load(loader, CONTROLLER + "$disableQuickAffordanceFlow$1");
        Class<?> flowType = GlassModule.load(loader, FLOWS + "Flow");
        Class<?> flowKt = GlassModule.load(loader, FLOWS + "FlowKt");
        Class<?> function3 = GlassModule.load(loader, FUNCTIONS + "Function3");
        Class<?> function5 = GlassModule.load(loader, FUNCTIONS + "Function5");
        Method optionsFactory = GlassModule.exact(GlassModule.load(loader, FLOWS + "StateFlowKt"),
                "MutableStateFlow", Object.class);
        Object options = optionsFactory.invoke(null, enabled);
        Method setValue = GlassModule.exact(optionsFactory.getReturnType(), "setValue", Object.class);
        Method combineTwo = GlassModule.exact(flowKt, "combine", flowType, flowType, function3);
        Method combineFour = GlassModule.exact(flowKt, "combine", flowType, flowType, flowType, flowType, function5);
        Object allowTheme = Proxy.newProxyInstance(loader, new Class<?>[]{function3}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "invoke" -> Boolean.TRUE.equals(args[0]) && !Boolean.TRUE.equals(args[1]);
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "LockScreenShortcuts.themeVisibility";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(controller, "disableQuickAffordanceFlow"));
        GlassModule.addHook(hooks, combineFour, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (themeGate.isInstance(param.args[4])) {
                    // Only substitute the theme input. Native power, setup and secure-lock gates stay in the combine.
                    param.args[2] = combineTwo.invoke(null, param.args[2], options, allowTheme);
                }
            }
        });
        shortcutFlow = options;
        setFlowValue = setValue;
    }

    void installTouch(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        touch.install(loader, hooks);
    }

    void installThemeEntrance(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> host = GlassModule.load(loader, "com.android.keyguard.base.OplusKeyguardCtrl");
        GlassModule.addHook(hooks, GlassModule.exact(host, "setEnginePlugin", Object.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object plugin = param.args[0];
                if (plugin != null && THEME_ENGINE.equals(plugin.getClass().getName())) {
                    try {
                        watchThemeEntrance(plugin.getClass().getClassLoader());
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                        XposedBridge.log(error);
                    }
                }
            }
        });
        Method dispatch = GlassModule.exact(ViewGroup.class, "dispatchTouchEvent", MotionEvent.class);
        GlassModule.addHook(hooks, dispatch, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (hideThemeEntrance(param.thisObject)) {
                    param.setResult(false);
                }
            }
        });
    }

    private synchronized void watchThemeEntrance(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> entrance = GlassModule.load(loader, ENTRANCE + "EntranceButton");
        if (entranceHooks.containsKey(entrance)) {
            return;
        }
        Class<?> store = GlassModule.load(loader, ENTRANCE + "ThemeStoreEntranceButton");
        Class<?> gesture = GlassModule.load(loader, ENTRANCE + "ThemeGestureEntranceButton");
        Method add = GlassModule.exact(entrance, "a", FrameLayout.class);
        Method gestureTouch = GlassModule.exact(gesture, "onTouchEvent", MotionEvent.class);
        XposedBridge.hookMethod(add, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject instanceof View view
                        && (store.isInstance(view) || gesture.isInstance(view)
                                || THEME_CAMERA.equals(view.getClass().getName()))) {
                    themeEntrances.put(view, Boolean.TRUE);
                }
            }
        });
        XposedBridge.hookMethod(gestureTouch, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (enabled && glass.isLockScreen()) {
                    param.setResult(false);
                }
            }
        });
        entranceHooks.put(entrance, Boolean.TRUE);
    }

    private boolean hideThemeEntrance(Object view) {
        return enabled && view instanceof View && (themeEntrances.containsKey(view)
                || THEME_CAMERA.equals(view.getClass().getName())) && glass.isLockScreenIncludingDoze();
    }

    void installAppearance(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> button = GlassModule.load(loader, DRAWABLE);
        Class<?> binder = GlassModule.load(loader,
                "com.oplus.systemui.keyguard.ui.binder.OplusKeyguardBottomAreaViewBinder");
        Method update = GlassModule.exact(binder, "access$updateButton", binder, Context.class, ImageView.class,
                GlassModule.load(loader, "com.android.systemui.keyguard.ui.viewmodel.KeyguardQuickAffordanceViewModel"),
                GlassModule.load(loader, "com.oplus.keyguard.OplusKeyguardUnlockAnimationControllerExImpl"),
                GlassModule.load(loader, CONTROLLER),
                GlassModule.load(loader, "com.android.systemui.keyguard.shared.quickaffordance.ExtendAction"));
        Method draw = GlassModule.exact(button, "onDraw", Canvas.class);
        Field circleAlpha = GlassModule.field(button, "mCircleAlpha");
        Field finishing = GlassModule.field(button, "mFinishing");
        Field reset = GlassModule.field(button, "mResetCircle");
        GlassModule.addHook(hooks, update, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.args[2] instanceof ImageView view) {
                    if (isDuplicate(view)) {
                        suppress(view);
                    } else {
                        hidden.remove(view);
                        applyGlass(view);
                    }
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(draw);
        GlassModule.addHook(hooks, draw, new XC_MethodHook() {
            private static final String SAVED_ALPHA = "notificationglass.shortcutCircleAlpha";

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View view = (View) param.thisObject;
                if (applyGlass(view) && !view.isPressed() && !finishing.getBoolean(view) && !reset.getBoolean(view)) {
                    float alpha = circleAlpha.getFloat(view);
                    param.setObjectExtra(SAVED_ALPHA, alpha);
                    circleAlpha.setFloat(view, 0f);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (param.getObjectExtra(SAVED_ALPHA) instanceof Float alpha) {
                    circleAlpha.setFloat(param.thisObject, alpha);
                }
            }
        });
    }

    void installSlotDeduplication(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> style = GlassModule.load(loader,
                "com.oplus.systemui.keyguard.clockstyle.OplusKeyguardStyleBaseUIControllerImpl");
        Method left = GlassModule.exact(style, "getStartButton");
        Method right = GlassModule.exact(style, "getEndButton");
        Field bottom = GlassModule.field(style, "keyguardBottomAreaView");
        Field pluginStart = GlassModule.field(style, "oldStartButton");
        Field pluginEnd = GlassModule.field(style, "oldEndButton");
        XC_MethodHook resolved = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (param.hasThrowable() || !(param.getResult() instanceof ImageView selected)) {
                    return;
                }
                boolean isStart = left.equals(param.method);
                Slot slot = isStart ? start : end;
                Object alternate = (isStart ? pluginStart : pluginEnd).get(param.thisObject);
                if (bottom.get(param.thisObject) instanceof View area) {
                    trackCandidate(ResourceIds.findByName(area, ControlActivity.SYSTEM_UI,
                            isStart ? START_BUTTON_NAME : END_BUTTON_NAME), slot);
                }
                trackCandidate(alternate, slot);
                trackCandidate(selected, slot);
                if (slot.selected.get() != selected) {
                    slot.selected = new WeakReference<>(selected);
                    // This is the stock binder's chosen owner. It will update visibility after rebinding.
                    restore(selected);
                    for (View candidate : List.copyOf(candidates.keySet())) {
                        if (candidates.get(candidate) == slot && isDuplicate(candidate)) {
                            suppress(candidate);
                        }
                    }
                }
            }
        };
        GlassModule.addHook(hooks, left, resolved);
        GlassModule.addHook(hooks, right, resolved);
        Method drawChild = GlassModule.exact(ViewGroup.class, "drawChild", Canvas.class, View.class, long.class);
        GlassModule.addHook(hooks, drawChild, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (hideThemeEntrance(param.args[1]) || param.args[1] instanceof ImageView view && isDuplicate(view)) {
                    param.setResult(true);
                }
            }
        });
    }

    private void trackCandidate(Object object, Slot slot) {
        if (object instanceof ImageView view) {
            candidates.put(view, slot);
        }
    }

    private boolean isDuplicate(View view) {
        Slot slot = candidates.get(view);
        View current = slot == null ? null : slot.selected.get();
        return current != null && current != view && enabled && glass.isLockScreenIncludingDoze()
                && current.isAttachedToWindow() && view.getRootView() == current.getRootView();
    }

    private void suppress(View view) {
        if (view.getVisibility() == View.VISIBLE) {
            hidden.put(view, true);
            view.setVisibility(View.INVISIBLE);
        }
    }

    private void restore(View view) {
        if (hidden.remove(view) != null && view.getVisibility() == View.INVISIBLE) {
            view.setVisibility(View.VISIBLE);
        }
    }

    void refreshAppearance() {
        for (View view : List.copyOf(trackedButtons.keySet())) {
            if (view != null) {
                view.post(() -> {
                    applyGlass(view);
                    view.invalidate();
                });
            }
        }
    }

    private boolean applyGlass(View view) {
        boolean shortcut = ResourceIds.matchesId(view, ControlActivity.SYSTEM_UI, START_BUTTON_NAME)
                || ResourceIds.matchesId(view, ControlActivity.SYSTEM_UI, END_BUTTON_NAME)
                || candidates.containsKey(view);
        if (!shortcut || isDuplicate(view)) {
            return false;
        }
        trackedButtons.put(view, Boolean.TRUE);
        glass.track(view);
        Drawable current = view.getBackground();
        Background saved = backgrounds.get(view);
        if (!glass.isLockScreenIncludingDoze() || !glass.hasLockStyle()) {
            if (saved != null) {
                if (current == saved.glass()) {
                    view.setBackground(saved.original());
                }
            }
            backgrounds.remove(view);
            return false;
        }
        int styleMode = glass.lockStyle();
        if (saved == null || current != saved.glass()) {
            LockScreenGlass.Surface circle = glass.surface(view, Float.MAX_VALUE, 255, styleMode);
            backgrounds.put(view, new Background(current, circle));
            view.setBackground(circle);
        } else if (saved.glass().styleMode() != styleMode) {
            saved.glass().setStyleMode(styleMode);
        }
        return true;
    }

    static String label(String action) {
        int index = action == null ? -1 : ACTIONS.indexOf(action);
        return index < 0 ? "系统当前设置" : ACTION_LABELS[index];
    }

    static Bundle readSelection(ClassLoader loader, Context context) throws ReflectiveOperationException {
        Class<?> store = GlassModule.load(loader, STORE);
        Object helper = helper(store);
        Bundle result = new Bundle();
        result.putString(ControlActivity.SHORTCUT_START_VALUE,
                (String) GlassModule.exact(store, "queryStartSelection", Context.class).invoke(helper, context));
        result.putString(ControlActivity.SHORTCUT_END_VALUE,
                (String) GlassModule.exact(store, "queryEndSelection", Context.class).invoke(helper, context));
        result.putBoolean(ControlActivity.SHORTCUT_PICTORIAL_AVAILABLE, pictorialAvailable(loader));
        return result;
    }

    static boolean writeSelection(ClassLoader loader, Context context, int side, String action)
            throws ReflectiveOperationException {
        if ((side != 0 && side != 1) || action == null || !ACTIONS.contains(action)
                || "pictorial".equals(action) && !pictorialAvailable(loader)) {
            return false;
        }
        Class<?> store = GlassModule.load(loader, STORE);
        Object instance = helper(store);
        if ("none".equals(action)) {
            GlassModule.exact(store, side == 0 ? "deleteStartSelection" : "deleteEndSelection",
                    Context.class).invoke(instance, context);
        } else {
            GlassModule.exact(store, side == 0 ? "insertStartSelection" : "insertEndSelection",
                    Context.class, String.class).invoke(instance, context, action);
        }
        return true;
    }

    private static boolean pictorialAvailable(ClassLoader loader) {
        try {
            Class<?> dependency = GlassModule.load(loader, "com.android.systemui.DependencyEx");
            Class<?> mediator = GlassModule.load(loader,
                    "com.oplus.systemui.keyguard.wallpaper.pictorial.PictorialMediator");
            Object source = GlassModule.field(dependency, "sDependency").get(null);
            Object service = GlassModule.exact(dependency, "getDependency", Class.class).invoke(source, mediator);
            return service != null && GlassModule.field(mediator, "mPictorialExist").getBoolean(service);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static Object helper(Class<?> store) throws ReflectiveOperationException {
        Object companion = GlassModule.field(store, "Companion").get(null);
        return GlassModule.exact(companion.getClass(), "getInstance").invoke(companion);
    }

    private static final class Slot {
        private WeakReference<View> selected = new WeakReference<>(null);
    }

    private record Background(Drawable original, LockScreenGlass.Surface glass) {}
}
