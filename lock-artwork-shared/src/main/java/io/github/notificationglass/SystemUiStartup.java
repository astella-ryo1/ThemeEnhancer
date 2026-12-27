package io.github.notificationglass;

import android.app.Application;
import android.app.Instrumentation;

import java.lang.reflect.Method;

final class SystemUiStartup {
    private static final String MODERN = "com.android.systemui.application.impl.SystemUIApplicationImpl";
    private static final String LEGACY = "com.android.systemui.SystemUIApplication";

    private SystemUiStartup() {}

    static Method resolve(ClassLoader loader) throws NoSuchMethodException {
        for (String name : new String[]{MODERN, LEGACY}) {
            try {
                Class<?> type = Class.forName(name, false, loader);
                if (Application.class.isAssignableFrom(type)) {
                    Method method = type.getDeclaredMethod("onCreate");
                    method.setAccessible(true);
                    return method;
                }
            } catch (ClassNotFoundException | NoSuchMethodException | SecurityException | LinkageError ignored) {
                // An inherited Application.onCreate may never be called as a separate method.
            }
        }
        return Instrumentation.class.getDeclaredMethod("callApplicationOnCreate", Application.class);
    }

    static Application application(Object receiver, Object[] args) {
        Object candidate = receiver instanceof Instrumentation && args != null && args.length == 1
                ? args[0] : receiver;
        return candidate instanceof Application app && LockArtworkOwner.SYSTEM_UI.equals(app.getPackageName())
                ? app : null;
    }
}
