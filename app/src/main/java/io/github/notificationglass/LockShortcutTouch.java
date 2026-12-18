package io.github.notificationglass;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;

final class LockShortcutTouch {
    private static final String CONTROLLER = "com.oplus.systemui.keyguard.OplusKeyguardBottomAreaController";
    private static final String SHADE = "com.android.systemui.shade.NotificationShadeWindowView";
    private static final String HELPER = "com.oplus.systemui.keyguard.KeyguardAffordanceHelper";

    private final BooleanSupplier enabled;
    private final int[] location = new int[2];
    private Gesture gesture;
    private Gesture dispatchingDown;
    private MotionEvent routed;

    LockShortcutTouch(BooleanSupplier enabled) {
        this.enabled = enabled;
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> shade = GlassModule.load(loader, SHADE);
        Class<?> shadeController = GlassModule.load(loader, SHADE + "Controller");
        Class<?> interactionHandler = GlassModule.load(loader, SHADE + "Controller$1");
        Class<?> controller = GlassModule.load(loader, CONTROLLER);
        Class<?> helper = GlassModule.load(loader, HELPER);
        Class<?> dependency = GlassModule.load(loader, "com.android.systemui.DependencyEx");
        Class<?> keyguard = GlassModule.load(loader, "com.android.keyguard.OplusKeyguardDependencyEx");
        Field dependencies = GlassModule.field(dependency, "sDependency");
        Method getDependency = GlassModule.exact(dependency, "getDependency", Class.class);
        Method getController = GlassModule.exact(keyguard, "getOplusKeyguardBottomAreaController");
        Field interaction = GlassModule.field(shade, "mInteractionEventHandler");
        Field shadeOwner = GlassModule.field(interactionHandler, "this$0");
        Field bouncer = GlassModule.field(shadeController, "mPrimaryBouncerInteractor");
        Method bouncerShowing = GlassModule.exact(bouncer.getType(), "isBouncerShowing");
        Field occluding = GlassModule.field(shadeController, "mIsOcclusionTransitionRunning");
        Field nativeHelper = GlassModule.field(controller, "keyguardAffordanceHelper");
        Field style = GlassModule.field(helper, "oplusKeyguardStyleBaseUIController");
        Field startSelection = GlassModule.field(controller, "mCurrentStartSelection");
        Field endSelection = GlassModule.field(controller, "mCurrentEndSelection");
        Method getStart = GlassModule.exact(style.getType(), "getStartButton");
        Method getEnd = GlassModule.exact(style.getType(), "getEndButton");
        Method touch = GlassModule.exact(controller, "onTouchEvent", MotionEvent.class);
        Method getIcon = GlassModule.exact(helper, "getIconAtPosition", float.class, float.class);
        Method helperTouch = GlassModule.exact(helper, "onTouchEvent", MotionEvent.class);

        // The native hot area uses button-parent coordinates, which can differ from the theme window.
        GlassModule.addHook(hooks, getIcon, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Gesture down = dispatchingDown;
                if (down != null && down.helper == param.thisObject) {
                    param.setResult(down.button);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(helperTouch);

        Method shadeDispatch = GlassModule.exact(shade, "dispatchTouchEvent", MotionEvent.class);
        GlassModule.addHook(hooks, shadeDispatch, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                MotionEvent event = (MotionEvent) param.args[0];
                routed = null;
                if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
                    return;
                }
                View root = (View) param.thisObject;
                if (gesture != null) {
                    if (gesture.root == root) {
                        forward(touch, gesture, event, true);
                    }
                    gesture = null;
                }
                if (!enabled.getAsBoolean()) {
                    return;
                }
                Object registry = dependencies.get(null);
                if (registry == null) {
                    return;
                }
                Object keyguardDependency = getDependency.invoke(registry, keyguard);
                if (keyguardDependency == null) {
                    return;
                }
                Object area = getController.invoke(keyguardDependency);
                if (!controller.isInstance(area)) {
                    return;
                }
                Object handler = nativeHelper.get(area);
                if (handler == null) {
                    return;
                }
                Object buttons = style.get(handler);
                if (buttons == null) {
                    return;
                }
                View start = (View) getStart.invoke(buttons);
                View end = (View) getEnd.invoke(buttons);
                if (hit(start, root, event) && configuredAction((String) startSelection.get(area))) {
                    gesture = new Gesture(root, start, area, handler, event.getDownTime(), startSelection);
                } else if (hit(end, root, event) && configuredAction((String) endSelection.get(area))) {
                    gesture = new Gesture(root, end, area, handler, event.getDownTime(), endSelection);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                MotionEvent event = (MotionEvent) param.args[0];
                Gesture current = matching(param.thisObject, event);
                if (current != null && routed != event) {
                    // A native shade gate handled this event before it reached child dispatch.
                    if (current.started) {
                        forward(touch, current, event, true);
                    }
                    gesture = null;
                }
            }
        });

        Method children = GlassModule.exact(ViewGroup.class, "dispatchTouchEvent", MotionEvent.class);
        GlassModule.addHook(hooks, children, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                MotionEvent event = (MotionEvent) param.args[0];
                Gesture current = matching(param.thisObject, event);
                if (current == null) {
                    return;
                }
                routed = event;
                int action = event.getActionMasked();
                Object owner = interaction.get(current.root);
                Object shadeState = interactionHandler.isInstance(owner) ? shadeOwner.get(owner) : null;
                boolean cancel = current.cancelled || !enabled.getAsBoolean()
                        || !current.button.isAttachedToWindow() || event.getPointerCount() != 1
                        || shadeState == null || occluding.getBoolean(shadeState)
                        || Boolean.TRUE.equals(bouncerShowing.invoke(bouncer.get(shadeState)))
                        || !current.key.equals(current.selection.get(current.controller));
                if (action == MotionEvent.ACTION_DOWN) {
                    if (cancel || !forward(touch, current, event, false)) {
                        gesture = null;
                        return;
                    }
                    current.started = true;
                } else if (current.started && !current.cancelled) {
                    forward(touch, current, event, cancel);
                    current.cancelled = cancel;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    gesture = null;
                }
                param.setResult(true);
            }
        });
        GlassModule.deoptimizeIfAvailable(shadeDispatch);
    }

    private Gesture matching(Object root, MotionEvent event) {
        Gesture current = gesture;
        return current != null && current.root == root && current.downTime == event.getDownTime() ? current : null;
    }

    private boolean forward(Method touch, Gesture current, MotionEvent event, boolean cancel)
            throws ReflectiveOperationException {
        if (cancel) {
            MotionEvent cancelled = MotionEvent.obtain(event);
            try {
                cancelled.setAction(MotionEvent.ACTION_CANCEL);
                return Boolean.TRUE.equals(touch.invoke(current.controller, cancelled));
            } finally {
                cancelled.recycle();
            }
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            dispatchingDown = current;
        }
        try {
            return Boolean.TRUE.equals(touch.invoke(current.controller, event));
        } finally {
            dispatchingDown = null;
        }
    }

    private static boolean configuredAction(String key) {
        if (key == null) {
            return false;
        }
        int split = key.lastIndexOf("::");
        String action = split < 0 ? key : key.substring(split + 2);
        return !"none".equals(action) && LockScreenShortcuts.ACTIONS.contains(action);
    }

    private boolean hit(View button, View root, MotionEvent event) {
        if (button == null || !button.isAttachedToWindow() || button.getRootView() != root.getRootView()
                || !button.isShown() || !button.isEnabled() || button.getAlpha() < .2f) {
            return false;
        }
        button.getLocationOnScreen(location);
        float padding = 8f * button.getResources().getDisplayMetrics().density;
        float x = event.getRawX() - location[0];
        float y = event.getRawY() - location[1];
        return x >= -padding && x < button.getWidth() * button.getScaleX() + padding
                && y >= -padding && y < button.getHeight() * button.getScaleY() + padding;
    }

    private static final class Gesture {
        private final View root;
        private final View button;
        private final Object controller;
        private final Object helper;
        private final long downTime;
        private final Field selection;
        private final Object key;
        private boolean started;
        private boolean cancelled;

        Gesture(View root, View button, Object controller, Object helper, long downTime, Field selection)
                throws IllegalAccessException {
            this.root = root;
            this.button = button;
            this.controller = controller;
            this.helper = helper;
            this.downTime = downTime;
            this.selection = selection;
            key = selection.get(controller);
        }
    }
}
