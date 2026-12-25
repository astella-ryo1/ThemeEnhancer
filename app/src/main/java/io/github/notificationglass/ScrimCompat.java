package io.github.notificationglass;

import android.content.Context;
import android.content.res.Resources;
import android.util.TypedValue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XposedBridge;

final class ScrimCompat {
    static final String CLASS_NAME = "com.oplusos.systemui.common.util.ScrimUtil";
    private static final AtomicBoolean METHODS_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean LOAD_DRAWABLE_LOGGED = new AtomicBoolean();

    private ScrimCompat() {
    }

    record AnimPredicate(Method method, boolean passContext, boolean passFalse, boolean fallback) {
        boolean evaluate(Context context) {
            if (method == null) {
                return fallback;
            }
            try {
                Object result;
                if (passContext && passFalse) {
                    result = method.invoke(null, context, false);
                } else if (passContext) {
                    result = method.invoke(null, context);
                } else if (passFalse) {
                    result = method.invoke(null, false);
                } else {
                    result = method.invoke(null);
                }
                return result instanceof Boolean value ? value : fallback;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                return fallback;
            }
        }
    }

    static Class<?> loadScrimClass(ClassLoader loader) {
        if (loader == null) {
            log("ScrimUtil classloader is null");
            return null;
        }
        try {
            return GlassModule.load(loader, CLASS_NAME);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            log("ScrimUtil class unavailable: " + error.getClass().getSimpleName());
            return null;
        }
    }

    static AnimPredicate resolveMiddleOrHighAnimLevel(Class<?> scrim) {
        Method exact = tryStatic(scrim, "isMiddleOrHighAnimLevel", Context.class, boolean.class);
        if (exact != null) {
            return new AnimPredicate(exact, true, true, true);
        }
        Method oneContext = tryStatic(scrim, "isMiddleOrHighAnimLevel", Context.class);
        if (oneContext != null) {
            logFallback(scrim, "isMiddleOrHighAnimLevel fell back to (Context)");
            return new AnimPredicate(oneContext, true, false, true);
        }
        Method oneBool = tryStatic(scrim, "isMiddleOrHighAnimLevel", boolean.class);
        if (oneBool != null) {
            logFallback(scrim, "isMiddleOrHighAnimLevel fell back to (boolean)");
            return new AnimPredicate(oneBool, false, true, true);
        }
        Method noArg = tryStatic(scrim, "isMiddleOrHighAnimLevel");
        if (noArg != null) {
            logFallback(scrim, "isMiddleOrHighAnimLevel fell back to ()");
            return new AnimPredicate(noArg, false, false, true);
        }
        AnimPredicate gaussian = tryGaussianLevel(scrim, "isHighGaussianLevel", true);
        if (gaussian != null) {
            logFallback(scrim, "isMiddleOrHighAnimLevel fell back to " + formatSignature(gaussian.method()));
            return gaussian;
        }
        logFallback(scrim, "isMiddleOrHighAnimLevel missing; defaulting to true");
        return new AnimPredicate(null, false, false, true);
    }

    static AnimPredicate resolveLowAnimLevel(Class<?> scrim) {
        Method exact = tryStatic(scrim, "isBAnimLevel", boolean.class);
        if (exact != null) {
            return new AnimPredicate(exact, false, true, false);
        }
        Method noArg = tryStatic(scrim, "isBAnimLevel");
        if (noArg != null) {
            logFallback(scrim, "isBAnimLevel fell back to ()");
            return new AnimPredicate(noArg, false, false, false);
        }
        logFallback(scrim, "isBAnimLevel missing; defaulting to false");
        return new AnimPredicate(null, false, false, false);
    }

    static AnimPredicate resolveWallpaperAnimLevel(Class<?> scrim) {
        Method exact = tryStatic(scrim, "isBPAnimLevel", boolean.class);
        if (exact != null) {
            return new AnimPredicate(exact, false, true, false);
        }
        Method noArg = tryStatic(scrim, "isBPAnimLevel");
        if (noArg != null) {
            logFallback(scrim, "isBPAnimLevel fell back to ()");
            return new AnimPredicate(noArg, false, false, false);
        }
        logFallback(scrim, "isBPAnimLevel missing; defaulting to false");
        return new AnimPredicate(null, false, false, false);
    }

    static AnimPredicate resolveGaussianLevel(Class<?> scrim, String name, boolean fallback) {
        Method exact = tryStatic(scrim, name, Context.class);
        if (exact != null) {
            return new AnimPredicate(exact, true, false, fallback);
        }
        AnimPredicate secondary = tryGaussianLevel(scrim, name, fallback);
        if (secondary != null) {
            logFallback(scrim, name + " fell back to " + formatSignature(secondary.method()));
            return secondary;
        }
        logFallback(scrim, name + " missing; defaulting to " + fallback);
        return new AnimPredicate(null, false, false, fallback);
    }

    private static AnimPredicate tryGaussianLevel(Class<?> scrim, String name, boolean fallback) {
        Method ctxOnly = tryStatic(scrim, name, Context.class);
        if (ctxOnly != null) {
            return new AnimPredicate(ctxOnly, true, false, fallback);
        }
        Method ctxBool = tryStatic(scrim, name, Context.class, boolean.class);
        if (ctxBool != null) {
            return new AnimPredicate(ctxBool, true, true, fallback);
        }
        Method boolOnly = tryStatic(scrim, name, boolean.class);
        if (boolOnly != null) {
            return new AnimPredicate(boolOnly, false, true, fallback);
        }
        Method noArg = tryStatic(scrim, name);
        if (noArg != null) {
            return new AnimPredicate(noArg, false, false, fallback);
        }
        return null;
    }

    static Method resolveLoadDrawable(Class<?> resourcesImpl) {
        if (resourcesImpl == null) {
            logLoadDrawable("ResourcesImpl class is null");
            return null;
        }
        Method sixArg = tryMethod(resourcesImpl, "loadDrawable",
                Resources.class, TypedValue.class, int.class, int.class, Resources.Theme.class, boolean.class);
        if (sixArg != null) {
            return sixArg;
        }
        Method fiveArg = tryMethod(resourcesImpl, "loadDrawable",
                Resources.class, TypedValue.class, int.class, int.class, Resources.Theme.class);
        if (fiveArg != null) {
            logLoadDrawable("fell back to 5-arg " + formatSignature(fiveArg));
            return fiveArg;
        }
        try {
            for (Method candidate : resourcesImpl.getDeclaredMethods()) {
                if (!"loadDrawable".equals(candidate.getName()) || Modifier.isStatic(candidate.getModifiers())) {
                    continue;
                }
                Class<?>[] params = candidate.getParameterTypes();
                if (params.length >= 5
                        && params[0] == Resources.class
                        && params[1] == TypedValue.class
                        && params[2] == int.class
                        && params[3] == int.class
                        && params[4] == Resources.Theme.class) {
                    candidate.setAccessible(true);
                    logLoadDrawable("fell back to scanned " + formatSignature(candidate));
                    return candidate;
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        logLoadDrawable("no compatible loadDrawable method found");
        return null;
    }

    private static Method tryMethod(Class<?> type, String name, Class<?>... params) {
        if (type == null) {
            return null;
        }
        Method method;
        try {
            method = type.getDeclaredMethod(name, params);
        } catch (NoSuchMethodException | RuntimeException | LinkageError ignored) {
            try {
                method = type.getMethod(name, params);
            } catch (NoSuchMethodException | RuntimeException | LinkageError ignoredAgain) {
                return null;
            }
        }
        if (Modifier.isStatic(method.getModifiers())) {
            return null;
        }
        method.setAccessible(true);
        return method;
    }

    private static void logLoadDrawable(String message) {
        if (LOAD_DRAWABLE_LOGGED.compareAndSet(false, true)) {
            log("loadDrawable compat: " + message);
        }
    }

    private static Method tryStatic(Class<?> type, String name, Class<?>... params) {
        if (type == null) {
            return null;
        }
        Method method = null;
        try {
            method = type.getDeclaredMethod(name, params);
        } catch (NoSuchMethodException | RuntimeException | LinkageError ignored) {
            try {
                method = type.getMethod(name, params);
            } catch (NoSuchMethodException | RuntimeException | LinkageError ignoredAgain) {
                return null;
            }
        }
        if (!Modifier.isStatic(method.getModifiers())) {
            return null;
        }
        method.setAccessible(true);
        return method;
    }

    private static void logFallback(Class<?> scrim, String note) {
        log(note);
        if (scrim != null && METHODS_LOGGED.compareAndSet(false, true)) {
            List<String> available = new ArrayList<>();
            try {
                for (Method candidate : scrim.getDeclaredMethods()) {
                    String name = candidate.getName();
                    if (name.contains("AnimLevel") || name.contains("Gaussian") || name.contains("Blur")) {
                        available.add(formatSignature(candidate));
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
            }
            if (!available.isEmpty()) {
                log("available ScrimUtil methods: " + String.join(", ", available));
            }
        }
    }

    private static String formatSignature(Method method) {
        if (method == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(method.getName()).append('(');
        Class<?>[] params = method.getParameterTypes();
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(params[i].getSimpleName());
        }
        return sb.append(')').toString();
    }

    private static void log(String message) {
        try {
            XposedBridge.log("NotificationGlass: ScrimUtil compat: " + message);
        } catch (Throwable ignored) {
        }
    }
}
