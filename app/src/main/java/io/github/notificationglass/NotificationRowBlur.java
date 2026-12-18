package io.github.notificationglass;

import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class NotificationRowBlur {
    private static final String BLUR = "com.oplusos.systemui.common.blurability.";
    private static final String MATERIAL = "com.oplus.systemui.notification.row.material.";
    private static final String MANAGER = "com.oplus.systemui.notification.blur.ViewBlurManager";
    private static final String SCOPE = "notificationGlass.cardBackend";
    private static final int NOTIFICATION_CARD = 0;

    private final Method refreshCard;
    private final Method requireProxy;
    private final Method getConfig;
    private final Method getCardType;
    private final Method getBlurType;
    private final Method decideBlurType;
    private final Method updateRows;
    private final Method nonShade;
    private final Method lowAnim;
    private final Method wallpaperAnim;
    private final Object none;
    private final Object platformStatic;
    private final Object blendWallpaper;
    private final BooleanSupplier allow;
    private final ThreadLocal<Object> desiredBackend = new ThreadLocal<>();
    private final ThreadLocal<RefreshResult> verification = new ThreadLocal<>();
    private volatile WeakReference<Object> manager = new WeakReference<>(null);
    private volatile WeakReference<Object> clearAllProxy = new WeakReference<>(null);

    NotificationRowBlur(ClassLoader loader, BooleanSupplier allow) throws ReflectiveOperationException {
        this.allow = allow;
        Class<?> managerClass = GlassModule.load(loader, MANAGER);
        Class<?> cardType = GlassModule.load(loader, MANAGER + "$CardType");
        Class<?> mode = GlassModule.load(loader, MATERIAL + "NotificationBlurMode");
        Class<?> proxy = GlassModule.load(loader, BLUR + "ViewBlurProxy");
        Class<?> config = GlassModule.load(loader, BLUR + "BlurConfig");
        Class<?> scrim = GlassModule.load(loader, "com.oplusos.systemui.common.util.ScrimUtil");
        requireProxy = GlassModule.exact(managerClass, "requireBlurProxyForView",
                View.class, cardType, float.class, mode);
        refreshCard = GlassModule.exact(managerClass, "refreshCardBlurType", proxy);
        decideBlurType = GlassModule.exact(managerClass, "decideBlurType");
        updateRows = GlassModule.exact(managerClass, "updateRowsBlur");
        nonShade = GlassModule.exact(managerClass, "isSinkFeatureNonShadeState");
        getConfig = GlassModule.exact(proxy, "getBlurConfig");
        getBlurType = GlassModule.exact(proxy, "getBlurType");
        getCardType = GlassModule.exact(config, "getCardType");
        lowAnim = GlassModule.exact(scrim, "isBAnimLevel", boolean.class);
        wallpaperAnim = GlassModule.exact(scrim, "isBPAnimLevel", boolean.class);
        none = typeInstance(loader, "Non");
        platformStatic = typeInstance(loader, "PlatformStatic");
        blendWallpaper = typeInstance(loader, "BlendWallpaper");
    }

    void install(List<XC_MethodHook.Unhook> installed) {
        GlassModule.addHook(installed, decideBlurType, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object backend = desiredBackend.get();
                if (backend != null && !param.hasThrowable() && param.getResult() == none) {
                    param.setResult(backend);
                }
            }
        });
        GlassModule.addHook(installed, refreshCard, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                boolean notification = isNotification(param.args[0]);
                boolean clearAll = param.args[0] != null && param.args[0] == clearAllProxy.get();
                if (!notification && !clearAll) {
                    return;
                }
                rememberManager(param.thisObject);
                if (!allow.getAsBoolean() || Boolean.TRUE.equals(nonShade.invoke(param.thisObject))
                        || Boolean.TRUE.equals(lowAnim.invoke(null, false))) {
                    return;
                }
                Object backend = Boolean.TRUE.equals(wallpaperAnim.invoke(null, false))
                        ? blendWallpaper : platformStatic;
                param.setObjectExtra(SCOPE, new CardScope(desiredBackend.get(), backend));
                desiredBackend.set(backend);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(param.getObjectExtra(SCOPE) instanceof CardScope scope)) {
                    return;
                }
                if (scope.previous() == null) {
                    desiredBackend.remove();
                } else {
                    desiredBackend.set(scope.previous());
                }
                RefreshResult result = verification.get();
                if (result != null && isNotification(param.args[0])) {
                    result.checked = true;
                    if (!param.hasThrowable() && getBlurType.invoke(param.args[0]) == scope.expected()) {
                        result.backend = scope.expected().getClass().getSimpleName();
                    }
                }
            }
        });
        GlassModule.addHook(installed, requireProxy, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable() && isNotification(param.getResult())) {
                    rememberManager(param.thisObject);
                    if (allow.getAsBoolean()) {
                        refreshCard.invoke(param.thisObject, param.getResult());
                    }
                }
            }
        });
    }

    boolean refreshAndVerify() throws ReflectiveOperationException {
        RefreshResult result = new RefreshResult();
        verification.set(result);
        try {
            refresh();
            XposedBridge.log("NotificationGlass: card backend="
                    + (result.backend != null ? result.backend : "unverified"));
            return !result.checked || result.backend != null;
        } finally {
            verification.remove();
        }
    }

    void refresh() throws ReflectiveOperationException {
        Object current = manager.get();
        if (current != null) {
            updateRows.invoke(current);
        }
    }

    void trackClearAllProxy(Object proxy) {
        clearAllProxy = new WeakReference<>(proxy);
    }

    void deoptimizeCallers(ClassLoader loader, Method deopt) throws ReflectiveOperationException {
        Method refreshEachCard = GlassModule.exact(
                GlassModule.load(loader, MANAGER + "$$ExternalSyntheticLambda2"),
                "invoke", Object.class, Object.class);
        for (Method caller : new Method[] {refreshCard, updateRows, refreshEachCard}) {
            deopt.invoke(null, caller);
        }
    }

    private boolean isNotification(Object proxy) throws ReflectiveOperationException {
        if (proxy == null) {
            return false;
        }
        Object config = getConfig.invoke(proxy);
        return config != null && Integer.valueOf(NOTIFICATION_CARD).equals(getCardType.invoke(config));
    }

    private void rememberManager(Object current) {
        if (manager.get() != current) {
            manager = new WeakReference<>(current);
        }
    }

    private static Object typeInstance(ClassLoader loader, String suffix) throws ReflectiveOperationException {
        return GlassModule.load(loader, BLUR + "ViewBlurProxy$BlurType$BlurType" + suffix)
                .getField("INSTANCE").get(null);
    }

    private record CardScope(Object previous, Object expected) {}

    private static final class RefreshResult {
        boolean checked;
        String backend;
    }
}
