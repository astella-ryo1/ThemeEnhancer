package io.github.notificationglass;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class LockSignature {
    private static final String RESTORE_GATE = "notificationglass.signatureEngineGate";
    private final BooleanSupplier enabled;
    private final WeakHashMap<Object, Method> controllers = new WeakHashMap<>();

    LockSignature(BooleanSupplier enabled) {
        this.enabled = enabled;
    }

    void installLegacy(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> controller = GlassModule.load(loader,
                "com.oplus.systemui.keyguard.OplusKeyguardTipsViewController");
        Method refresh = GlassModule.exact(controller, "showTips", String.class, boolean.class);
        install(hooks, controller, "getTipsInfo", "isEngineWallpaper", refresh);
    }

    void installModern(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> controller = GlassModule.load(loader,
                "com.oplus.systemui.keyguard.customize.OplusGLKgdBottomTipsController");
        Method refresh = GlassModule.exact(controller, "refreshPermanentDisplay$default",
                controller, String.class, int.class);
        install(hooks, controller, "getTripleTipsInfo", "isEngineWallpaper$1", refresh);
    }

    private void install(List<XC_MethodHook.Unhook> hooks, Class<?> controller, String queryName,
            String engineName, Method refresh) throws ReflectiveOperationException {
        Method query = GlassModule.exact(controller, queryName, boolean.class);
        Method engine = GlassModule.exact(controller, engineName);
        Field signature = GlassModule.field(controller, "signatureInfo");
        ThreadLocal<Boolean> insideSignature = new ThreadLocal<>();
        GlassModule.addHook(hooks, query, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                param.setObjectExtra(RESTORE_GATE, insideSignature.get());
                if (enabled.getAsBoolean()
                        && signature.get(param.thisObject) instanceof String text && !text.isBlank()) {
                    insideSignature.set(true);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(param.getObjectExtra(RESTORE_GATE))) {
                    insideSignature.set(true);
                } else {
                    insideSignature.remove();
                }
            }
        });
        GlassModule.addHook(hooks, engine, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(insideSignature.get())) {
                    param.setResult(false);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(query);
        GlassModule.addHook(hooks, GlassModule.exact(controller, "onViewAttached"), new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) {
                    controllers.put(param.thisObject, refresh);
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(controller, "onViewDetached"), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                controllers.remove(param.thisObject);
            }
        });
    }

    void refresh() {
        for (Object controller : List.copyOf(controllers.keySet())) {
            Method update = controllers.get(controller);
            if (update == null) {
                continue;
            }
            try {
                if (update.getParameterCount() == 3) {
                    update.invoke(null, controller, "lockArtwork", 0);
                } else {
                    update.invoke(controller, "lockArtwork", false);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }
    }
}
