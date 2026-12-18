package io.github.notificationglass;

import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import dalvik.system.BaseDexClassLoader;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class DesktopCardArt {
    private static final String ROOT_CLASS = "com.heytap.widgetengine.ScreenElementRoot";
    private static final String IMAGE_VIEW = "com.zplus.engine.lk_view.ImageElementView";
    private static final String ASSET_PREFIX = "widget/no-phone/";
    private static final Set<String> SPRITES = Set.of(
            "qCiuRQ8v.png", "qfPk3VDX.png", "yKndb4uX.png",
            "GEgSsaSi.png", "g9mMjBWQ.png", "Oo7pt80o.png",
            "5zzbS3Hs.png", "GurZud7O.png", "cASZSSgf.png",
            "ECze2Wc1.png", "vXLL442g.png", "yXEB8MQe.png",
            "jLk5NhwU.png", "PJhIZNuP.png", "P3yFt4LP.png"
    );
    private static final Set<String> CLOCK_GRADIENT_SPRITES = Set.of(
            "tCIXpkmK.png", "h3eNMvik.png", "vnSSPSJv.png", "ZmXITiqG.png"
    );

    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Object, Boolean> managers = new WeakHashMap<>();
    private final WeakHashMap<Object, Boolean> roots = new WeakHashMap<>();
    private final WeakHashMap<InputStream, String> trackedStreams = new WeakHashMap<>();
    private final WeakHashMap<FileDescriptor, String> trackedFds = new WeakHashMap<>();
    private final WeakHashMap<Class<?>, Boolean> hookedImageClasses = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> uiEngineViews = new WeakHashMap<>();
    private final ConcurrentHashMap<String, byte[]> assetCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Bitmap> uiEngineBitmaps = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Bitmap> clockGradientBitmaps = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, byte[]> clockGradientBytes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> loggedSprites = new ConcurrentHashMap<>();
    private final ThreadLocal<Boolean> internalDecode = new ThreadLocal<>();
    private volatile Method decodeStreamMethod;
    private volatile Method requestUpdateMethod;
    private volatile Context appContext;
    private volatile boolean moduleEnabled = true;
    private volatile boolean phoneArt = true;
    private volatile boolean cardClockThemeGradient;
    private volatile int activeClockAccent = -1;
    private volatile boolean observing;

    static void install(ClassLoader loader) {
        try {
            DesktopCardArt instance = new DesktopCardArt();
            Context initialCtx = currentApplicationContext();
            if (initialCtx != null) {
                instance.attach(initialCtx);
            }
            instance.hookLauncherDecoders();
            instance.hookVariUiEngine(loader);
            try {
                Class<?> rootClass = GlassModule.load(loader, ROOT_CLASS);
                Method getResMgr = findResourceManagerGetter(rootClass);
                if (getResMgr != null) {
                    Class<?> mgrClass = getResMgr.getReturnType();
                    Class<?> loaderClass = findLoaderClass(mgrClass);
                    if (loaderClass != null) {
                        instance.hookRoot(rootClass);
                        instance.hookManager(mgrClass);
                        instance.hookLoader(loaderClass);
                        XposedBridge.log("NotificationGlass: desktop widget card hooks installed ("
                                + mgrClass.getName() + " / " + loaderClass.getName() + ")");
                        return;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }
            XposedBridge.log("NotificationGlass: desktop widget card hooks installed (variui/decoders)");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: desktop widget card hooks unavailable");
            XposedBridge.log(error);
        }
    }

    static void installForLauncher(ClassLoader loader) {
        try {
            DesktopCardArt instance = new DesktopCardArt();
            Context initialCtx = currentApplicationContext();
            if (initialCtx != null) {
                instance.attach(initialCtx);
            }
            instance.hookLauncherDecoders();
            instance.hookVariUiEngine(loader);
            try {
                Class<?> rootClass = GlassModule.load(loader, ROOT_CLASS);
                Method getResMgr = findResourceManagerGetter(rootClass);
                if (getResMgr != null) {
                    Class<?> mgrClass = getResMgr.getReturnType();
                    Class<?> loaderClass = findLoaderClass(mgrClass);
                    if (loaderClass != null) {
                        instance.hookRoot(rootClass);
                        instance.hookManager(mgrClass);
                        instance.hookLoader(loaderClass);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // OplusLauncher renders card0 widgets via VariUIEngine and file decoders.
            }
            XposedBridge.log("NotificationGlass: desktop launcher card hooks installed");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: desktop launcher card hooks unavailable");
            XposedBridge.log(error);
        }
    }

    private void hookVariUiEngine(ClassLoader initialLoader) {
        if (initialLoader != null) {
            tryAttachImageElementView(initialLoader);
        }
        try {
            XposedBridge.hookAllConstructors(BaseDexClassLoader.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || !(param.thisObject instanceof ClassLoader cl)
                            || param.args == null || param.args.length == 0
                            || !(param.args[0] instanceof String dexPath)) {
                        return;
                    }
                    if (dexPath.contains("VariUIEngine")) {
                        tryAttachImageElementView(cl);
                    }
                }
            });
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private synchronized void tryAttachImageElementView(ClassLoader engineLoader) {
        if (engineLoader == null) {
            return;
        }
        try {
            Class<?> image = Class.forName(IMAGE_VIEW, false, engineLoader);
            if (hookedImageClasses.containsKey(image)) {
                return;
            }
            Method source = GlassModule.exact(image, "getSrc");
            Method draw = GlassModule.exact(image, "p", Canvas.class, Bitmap.class, Rect.class, Paint.class);
            GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "draw", Canvas.class));
            try {
                GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "q", Canvas.class));
            } catch (NoSuchMethodException ignored) {
            }
            XC_MethodHook.Unhook handle = XposedBridge.hookMethod(draw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (!(param.thisObject instanceof View view)
                            || !(source.invoke(view) instanceof String path)
                            || !(param.args[1] instanceof Bitmap original)
                            || original.isRecycled()) {
                        return;
                    }
                    String fileName = basename(path);
                    if (CLOCK_GRADIENT_SPRITES.contains(fileName)) {
                        synchronized (uiEngineViews) {
                            uiEngineViews.put(view, Boolean.TRUE);
                        }
                        Context ctx = ensureContext();
                        int accent = activeClockAccent;
                        if (ctx != null && moduleEnabled && cardClockThemeGradient && accent >= 0) {
                            Bitmap styled = recolorClockGradientBitmap(fileName, original, accent);
                            if (styled != null && !styled.isRecycled()) {
                                logReplaced(fileName, "uiengine-clock-gradient");
                                param.args[1] = styled;
                            }
                        }
                        return;
                    }
                    if (!SPRITES.contains(fileName)) {
                        return;
                    }
                    synchronized (uiEngineViews) {
                        uiEngineViews.put(view, Boolean.TRUE);
                    }
                    Context ctx = ensureContext();
                    if (ctx == null || !moduleEnabled || phoneArt) {
                        return;
                    }
                    Bitmap replacement = loadUiEngineBitmap(ctx, fileName, original.getWidth(), original.getHeight());
                    if (replacement != null && !replacement.isRecycled()) {
                        logReplaced(fileName, "uiengine-draw");
                        param.args[1] = replacement;
                    }
                }
            });
            if (handle != null) {
                hookedImageClasses.put(image, Boolean.TRUE);
                XposedBridge.log("NotificationGlass: attached desktop card uiengine image hook");
            }
        } catch (ClassNotFoundException ignored) {
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private Context ensureContext() {
        Context ctx = appContext;
        if (ctx == null || !observing) {
            Context resolved = ctx != null ? ctx : currentApplicationContext();
            if (resolved != null) {
                attach(resolved);
                ctx = appContext;
            }
        }
        return ctx;
    }

    private Bitmap loadUiEngineBitmap(Context ctx, String fileName, int targetW, int targetH) {
        String key = fileName + "@" + targetW + "x" + targetH;
        Bitmap cached = uiEngineBitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        byte[] bytes = loadAssetBytes(ctx, fileName);
        if (bytes == null) {
            return null;
        }
        Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (decoded == null) {
            return null;
        }
        Bitmap result = decoded;
        if (targetW > 0 && targetH > 0 && (decoded.getWidth() != targetW || decoded.getHeight() != targetH)) {
            Bitmap scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true);
            if (scaled != decoded) {
                decoded.recycle();
                result = scaled;
            }
        }
        uiEngineBitmaps.put(key, result);
        return result;
    }

    private void hookLauncherDecoders() throws ReflectiveOperationException {
        Method decodeFile = BitmapFactory.class.getDeclaredMethod(
                "decodeFile", String.class, BitmapFactory.Options.class);
        XposedBridge.hookMethod(decodeFile, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(internalDecode.get())) {
                    return;
                }
                Object arg = param.args[0];
                if (!(arg instanceof String path)) {
                    return;
                }
                String fileName = basename(path);
                if (CLOCK_GRADIENT_SPRITES.contains(fileName)) {
                    byte[] bytes = resolveClockGradientBytesFromFile(path, fileName);
                    if (bytes == null) {
                        return;
                    }
                    BitmapFactory.Options opts = (BitmapFactory.Options) param.args[1];
                    boolean boundsOnly = opts != null && opts.inJustDecodeBounds;
                    Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                    if (bmp != null || boundsOnly) {
                        logReplaced(fileName, boundsOnly ? "launcher-clock-bounds" : "launcher-clock-decodeFile");
                        param.setResult(bmp);
                    }
                    return;
                }
                if (!isLauncherCardSpritePath(path)) {
                    return;
                }
                byte[] bytes = resolveReplacementBytes(fileName);
                if (bytes == null) {
                    return;
                }
                BitmapFactory.Options opts = (BitmapFactory.Options) param.args[1];
                boolean boundsOnly = opts != null && opts.inJustDecodeBounds;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp != null || boundsOnly) {
                    logReplaced(fileName, boundsOnly ? "launcher-decodeFile-bounds" : "launcher-decodeFile");
                    param.setResult(bmp);
                }
            }
        });

        XposedBridge.hookMethod(FileInputStream.class.getDeclaredConstructor(File.class), new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(internalDecode.get()) || param.hasThrowable()
                        || !(param.thisObject instanceof FileInputStream stream)) {
                    return;
                }
                Object arg = param.args[0];
                if (arg instanceof File file && isLauncherCardTrackedPath(file.getPath())) {
                    trackFileInputStream(stream, file.getPath());
                }
            }
        });

        XposedBridge.hookMethod(FileInputStream.class.getDeclaredConstructor(String.class), new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(internalDecode.get()) || param.hasThrowable()
                        || !(param.thisObject instanceof FileInputStream stream)) {
                    return;
                }
                Object arg = param.args[0];
                if (arg instanceof String path && isLauncherCardTrackedPath(path)) {
                    trackFileInputStream(stream, path);
                }
            }
        });

        XposedBridge.hookAllConstructors(BufferedInputStream.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !(param.thisObject instanceof InputStream wrapper)
                        || param.args.length == 0 || !(param.args[0] instanceof InputStream inner)) {
                    return;
                }
                synchronized (trackedStreams) {
                    String name = trackedStreams.get(inner);
                    if (name != null) {
                        trackedStreams.put(wrapper, name);
                    }
                }
            }
        });

        Method decodeStream = BitmapFactory.class.getDeclaredMethod(
                "decodeStream", InputStream.class, Rect.class, BitmapFactory.Options.class);
        XposedBridge.hookMethod(decodeStream, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(internalDecode.get())) {
                    return;
                }
                Object arg = param.args[0];
                if (!(arg instanceof InputStream stream)) {
                    return;
                }
                String tracked;
                synchronized (trackedStreams) {
                    tracked = trackedStreams.get(stream);
                }
                if (tracked == null) {
                    return;
                }
                String fileName = basename(tracked);
                byte[] bytes = CLOCK_GRADIENT_SPRITES.contains(fileName)
                        ? resolveClockGradientBytesFromFile(tracked, fileName)
                        : resolveReplacementBytes(fileName);
                if (bytes == null) {
                    return;
                }
                BitmapFactory.Options opts = (BitmapFactory.Options) param.args[2];
                boolean boundsOnly = opts != null && opts.inJustDecodeBounds;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp != null || boundsOnly) {
                    logReplaced(fileName, boundsOnly ? "launcher-decodeStream-bounds" : "launcher-decodeStream");
                    param.setResult(bmp);
                }
            }
        });

        Method decodeFd = BitmapFactory.class.getDeclaredMethod(
                "decodeFileDescriptor", FileDescriptor.class, Rect.class, BitmapFactory.Options.class);
        XposedBridge.hookMethod(decodeFd, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(internalDecode.get())) {
                    return;
                }
                Object arg = param.args[0];
                if (!(arg instanceof FileDescriptor fd)) {
                    return;
                }
                String tracked;
                synchronized (trackedFds) {
                    tracked = trackedFds.get(fd);
                }
                if (tracked == null) {
                    return;
                }
                String fileName = basename(tracked);
                byte[] bytes = CLOCK_GRADIENT_SPRITES.contains(fileName)
                        ? resolveClockGradientBytesFromFile(tracked, fileName)
                        : resolveReplacementBytes(fileName);
                if (bytes == null) {
                    return;
                }
                BitmapFactory.Options opts = (BitmapFactory.Options) param.args[2];
                boolean boundsOnly = opts != null && opts.inJustDecodeBounds;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp != null || boundsOnly) {
                    logReplaced(fileName, boundsOnly ? "launcher-decodeFd-bounds" : "launcher-decodeFd");
                    param.setResult(bmp);
                }
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                Method createSource = ImageDecoder.class.getDeclaredMethod("createSource", File.class);
                XposedBridge.hookMethod(createSource, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(internalDecode.get())) {
                            return;
                        }
                        Object arg = param.args[0];
                        if (!(arg instanceof File file) || !isLauncherCardTrackedPath(file.getPath())) {
                            return;
                        }
                        String fileName = file.getName();
                        byte[] bytes = CLOCK_GRADIENT_SPRITES.contains(fileName)
                                ? resolveClockGradientBytesFromFile(file.getPath(), fileName)
                                : resolveReplacementBytes(fileName);
                        if (bytes == null) {
                            return;
                        }
                        logReplaced(fileName, "launcher-ImageDecoder");
                        param.setResult(ImageDecoder.createSource(ByteBuffer.wrap(bytes)));
                    }
                });
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    private void trackFileInputStream(FileInputStream stream, String fileName) {
        synchronized (trackedStreams) {
            trackedStreams.put(stream, fileName);
        }
        try {
            FileDescriptor fd = stream.getFD();
            if (fd != null) {
                synchronized (trackedFds) {
                    trackedFds.put(fd, fileName);
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static boolean isLauncherCardSpritePath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        return SPRITES.contains(basename(path));
    }

    private static boolean isLauncherCardTrackedPath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        String name = basename(path);
        return SPRITES.contains(name) || CLOCK_GRADIENT_SPRITES.contains(name);
    }

    private byte[] resolveClockGradientBytesFromFile(String path, String fileName) {
        Context ctx = ensureContext();
        int accent = activeClockAccent;
        if (ctx == null || !moduleEnabled || !cardClockThemeGradient || accent < 0) {
            return null;
        }
        String cacheKey = path + "|" + accent;
        byte[] cached = clockGradientBytes.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        internalDecode.set(Boolean.TRUE);
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            opts.inScaled = false;
            Bitmap decoded = BitmapFactory.decodeFile(path, opts);
            if (decoded == null || decoded.isRecycled()) {
                return null;
            }
            try {
                Bitmap styled = recolorClockGradientBitmap(fileName, decoded, accent);
                if (styled == null || styled.isRecycled()) {
                    return null;
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                boolean ok = styled.compress(Bitmap.CompressFormat.PNG, 100, baos);
                if (ok) {
                    byte[] out = baos.toByteArray();
                    if (out.length > 0) {
                        clockGradientBytes.put(cacheKey, out);
                        return out;
                    }
                }
            } finally {
                decoded.recycle();
            }
        } catch (OutOfMemoryError | RuntimeException error) {
            XposedBridge.log(error);
        } finally {
            internalDecode.remove();
        }
        return null;
    }

    private Bitmap recolorClockGradientBitmap(String fileName, Bitmap original, int accent) {
        if (original == null || original.isRecycled() || accent < 0) {
            return null;
        }
        int w = original.getWidth();
        int h = original.getHeight();
        if (w <= 0 || h <= 0) {
            return null;
        }
        String key = fileName + "|" + System.identityHashCode(original) + "|" + w + "x" + h + "|" + accent;
        Bitmap cached = clockGradientBitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap readable = original.getConfig() == Bitmap.Config.HARDWARE
                ? original.copy(Bitmap.Config.ARGB_8888, false)
                : original;
        if (readable == null || readable.isRecycled()) {
            return null;
        }
        try {
            int[] pixels = new int[w * h];
            readable.getPixels(pixels, 0, w, 0, 0, w, h);
            recolorClockGradientPixels(pixels, w, h, accent);
            Bitmap out = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
            out.setDensity(original.getDensity());
            clockGradientBitmaps.put(key, out);
            return out;
        } catch (OutOfMemoryError | RuntimeException error) {
            XposedBridge.log(error);
            return null;
        } finally {
            if (readable != original) {
                readable.recycle();
            }
        }
    }

    private static void recolorClockGradientPixels(int[] pixels, int w, int h, int accent) {
        float[] accHsl = new float[3];
        rgbToHsl(Color.red(accent), Color.green(accent), Color.blue(accent), accHsl);
        float accH = accHsl[0];
        float accS = ThemeColors.effectiveHslSaturation(accent, accHsl[1]);
        float satScale = accS < 0.10f ? (accS / 0.10f) * 0.18f
                : Math.min(1.12f, 0.45f + Math.min(1f, accS / 0.50f) * 0.65f);
        float invW = w > 1 ? 1f / (w - 1) : 0f;
        float[] hsl = new float[3];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int idx = row + x;
                int c = pixels[idx];
                int a = (c >>> 24) & 0xff;
                if (a < 8) {
                    continue;
                }
                int r = (c >>> 16) & 0xff;
                int g = (c >>> 8) & 0xff;
                int b = c & 0xff;
                rgbToHsl(r, g, b, hsl);
                float origH = hsl[0];
                float origS = hsl[1];
                float origL = hsl[2];
                if (origS < 0.05f || origL > 0.985f) {
                    continue;
                }
                float hueSpan = (origH >= 180f && origH <= 355f)
                        ? Math.max(-1f, Math.min(1f, (origH - 270f) / 60f)) : 0f;
                float hx = x * invW * 2f - 1f;
                float gradPos = Math.max(-1f, Math.min(1f, hueSpan * 0.65f + hx * 0.35f));
                float newH = (accH + gradPos * 18f + 360f) % 360f;
                float newS = Math.max(0f, Math.min(1f, origS * satScale));
                float newL = Math.max(0.08f, Math.min(0.985f, origL - gradPos * 0.015f));
                int recolored = hslToArgb(a, newH, newS, newL);
                float adjL = ThemeColors.compensateHueLuma(r, g, b, recolored, newL);
                if (adjL != newL) {
                    recolored = hslToArgb(a, newH, newS, adjL);
                }
                pixels[idx] = recolored;
            }
        }
    }

    private static void rgbToHsl(int rInt, int gInt, int bInt, float[] out) {
        float r = rInt / 255f;
        float g = gInt / 255f;
        float b = bInt / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        if (d < 1e-5f) {
            out[0] = 0f;
            out[1] = 0f;
            out[2] = l;
            return;
        }
        float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
        float h;
        if (max == r) {
            h = ((g - b) / d + (g < b ? 6f : 0f)) * 60f;
        } else if (max == g) {
            h = ((b - r) / d + 2f) * 60f;
        } else {
            h = ((r - g) / d + 4f) * 60f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    private static int hslToArgb(int alpha, float h, float s, float l) {
        if (s < 1e-5f) {
            int v = Math.max(0, Math.min(255, Math.round(l * 255f)));
            return (alpha << 24) | (v << 16) | (v << 8) | v;
        }
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float hPrime = (h % 360f) / 60f;
        float x = c * (1f - Math.abs(hPrime % 2f - 1f));
        float m = l - c * 0.5f;
        float r1, g1, b1;
        if (hPrime < 1f) {
            r1 = c; g1 = x; b1 = 0f;
        } else if (hPrime < 2f) {
            r1 = x; g1 = c; b1 = 0f;
        } else if (hPrime < 3f) {
            r1 = 0f; g1 = c; b1 = x;
        } else if (hPrime < 4f) {
            r1 = 0f; g1 = x; b1 = c;
        } else if (hPrime < 5f) {
            r1 = x; g1 = 0f; b1 = c;
        } else {
            r1 = c; g1 = 0f; b1 = x;
        }
        int r = Math.max(0, Math.min(255, Math.round((r1 + m) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round((g1 + m) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round((b1 + m) * 255f)));
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    private static int resolveClockAccent(Context app) {
        if (app == null) {
            return -1;
        }
        int resolved = LockWallpaper.resolveControlCenterAccent(app);
        if (resolved >= 0) {
            return resolved & 0xffffff;
        }
        RenderOptions options = RenderOptions.read(app);
        int follow = ThemePreferences.readLockFollow(app);
        int mode = options.effectiveMode(-1, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        if (mode == RenderOptions.CUSTOM) {
            return options.effectiveColor(-1) & 0xffffff;
        }
        int variant = LockWallpaper.readLockVariant(app, false);
        if (variant < 0 || variant >= LockWallpaper.IMAGES.length) {
            variant = LockWallpaper.readPortraitVariant(app);
        }
        if (variant == 3) {
            int portrait = LockWallpaper.readPortraitVariant(app);
            boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(app);
            boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(app);
            if (!chibiEnabled || (chibiFollow && (portrait == 1 || portrait == 2))) {
                variant = portrait;
            }
        }
        return LockWallpaper.clothesColor(variant, LockWallpaper.isNightMode(app)) & 0xffffff;
    }

    private byte[] resolveReplacementBytes(String fileName) {
        Context ctx = appContext;
        if (ctx == null || !observing) {
            Context resolved = ctx != null ? ctx : currentApplicationContext();
            if (resolved != null) {
                attach(resolved);
                ctx = appContext;
            }
        }
        if (ctx == null || !moduleEnabled || phoneArt) {
            return null;
        }
        return loadAssetBytes(ctx, fileName);
    }

    private void logReplaced(String fileName, String via) {
        if (loggedSprites.putIfAbsent(via + ":" + fileName, Boolean.TRUE) == null) {
            XposedBridge.log("NotificationGlass: desktop card sprite replaced (" + via + "): " + fileName);
        }
    }

    private static Method findResourceManagerGetter(Class<?> rootClass) {
        try {
            Method q = rootClass.getDeclaredMethod("q");
            if (q.getParameterTypes().length == 0 && !q.getReturnType().isPrimitive()
                    && q.getReturnType() != Object.class && q.getReturnType() != String.class) {
                return q;
            }
        } catch (NoSuchMethodException ignored) {
        }
        for (Method m : rootClass.getDeclaredMethods()) {
            if (m.getParameterTypes().length == 0 && !m.getReturnType().isPrimitive()) {
                if (findLoaderClass(m.getReturnType()) != null) {
                    return m;
                }
            }
        }
        return null;
    }

    private static Class<?> findLoaderClass(Class<?> mgrClass) {
        for (Field f : mgrClass.getDeclaredFields()) {
            Class<?> type = f.getType();
            if (type.isPrimitive() || type.getName().startsWith("java.") || type.getName().startsWith("android.")) {
                continue;
            }
            for (Method m : type.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getReturnType() == InputStream.class
                        && p.length == 2 && p[0] == String.class && p[1] == long[].class) {
                    return type;
                }
            }
        }
        return null;
    }

    private void hookManager(Class<?> mgrClass) {
        XposedBridge.hookAllConstructors(mgrClass, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object mgr = param.thisObject;
                if (mgr == null) {
                    return;
                }
                synchronized (managers) {
                    managers.put(mgr, Boolean.TRUE);
                }
                Context ctx = extractContext(mgr);
                if (ctx != null) {
                    attach(ctx);
                }
            }
        });
        for (Method m : mgrClass.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (m.getReturnType() == InputStream.class
                    && p.length == 2 && p[0] == String.class && p[1] == long[].class) {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (appContext == null && param.thisObject != null) {
                            Context ctx = extractContext(param.thisObject);
                            if (ctx != null) {
                                attach(ctx);
                            }
                        }
                        interceptStream(param, 0, 1);
                    }
                });
            }
        }
    }

    private void hookRoot(Class<?> rootClass) {
        try {
            Method req = rootClass.getMethod("requestUpdate");
            req.setAccessible(true);
            requestUpdateMethod = req;
        } catch (NoSuchMethodException ignored) {
        }
        XposedBridge.hookAllConstructors(rootClass, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.thisObject != null) {
                    synchronized (roots) {
                        roots.put(param.thisObject, Boolean.TRUE);
                    }
                }
            }
        });
    }

    private void hookLoader(Class<?> loaderClass) {
        for (Method m : loaderClass.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 3
                    && p[0] == BitmapFactory.Options.class
                    && p[1] == boolean.class
                    && p[2] == InputStream.class
                    && !m.getReturnType().isPrimitive()
                    && m.getReturnType() != void.class) {
                m.setAccessible(true);
                decodeStreamMethod = m;
            }
        }
        for (Method m : loaderClass.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 3
                    && p[0] == String.class
                    && p[1] == BitmapFactory.Options.class
                    && p[2] == boolean.class
                    && !m.getReturnType().isPrimitive()
                    && m.getReturnType() != void.class) {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        interceptBitmapInfo(param);
                    }
                });
                continue;
            }
            if (m.getReturnType() != InputStream.class) {
                continue;
            }
            if (p.length == 2 && p[0] == String.class && p[1] == long[].class) {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        interceptStream(param, 0, 1);
                    }
                });
            } else if (p.length == 1 && p[0] == String.class) {
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        interceptStream(param, 0, -1);
                    }
                });
            }
        }
    }

    private void interceptBitmapInfo(XC_MethodHook.MethodHookParam param) {
        Method decode = decodeStreamMethod;
        if (decode == null || param.thisObject == null) {
            return;
        }
        Object arg = param.args[0];
        if (!(arg instanceof String path) || path.isEmpty()) {
            return;
        }
        String fileName = basename(path);
        if (!SPRITES.contains(fileName)) {
            return;
        }
        Context ctx = appContext;
        if (ctx == null || !observing) {
            Context resolved = ctx != null ? ctx : currentApplicationContext();
            if (resolved != null) {
                attach(resolved);
                ctx = appContext;
            }
        }
        if (ctx == null || !moduleEnabled || phoneArt) {
            return;
        }
        byte[] bytes = loadAssetBytes(ctx, fileName);
        if (bytes == null) {
            return;
        }
        try (InputStream in = new ByteArrayInputStream(bytes)) {
            Object info = decode.invoke(param.thisObject, param.args[1], Boolean.FALSE, in);
            if (info != null) {
                if (loggedSprites.putIfAbsent(fileName, Boolean.TRUE) == null) {
                    XposedBridge.log("NotificationGlass: desktop card sprite replaced: " + fileName);
                }
                param.setResult(info);
            }
        } catch (ReflectiveOperationException | IOException | RuntimeException error) {
            XposedBridge.log(error);
        }
    }

    private void interceptStream(XC_MethodHook.MethodHookParam param, int pathIdx, int sizeIdx) {
        Object arg = param.args[pathIdx];
        if (!(arg instanceof String path) || path.isEmpty()) {
            return;
        }
        String fileName = basename(path);
        if (!SPRITES.contains(fileName)) {
            return;
        }
        Context ctx = appContext;
        if (ctx == null || !observing) {
            Context resolved = ctx != null ? ctx : currentApplicationContext();
            if (resolved != null) {
                attach(resolved);
                ctx = appContext;
            }
        }
        if (ctx == null || !moduleEnabled || phoneArt) {
            return;
        }
        byte[] bytes = loadAssetBytes(ctx, fileName);
        if (bytes == null) {
            return;
        }
        if (sizeIdx >= 0 && param.args[sizeIdx] instanceof long[] sizeOut && sizeOut.length > 0) {
            sizeOut[0] = bytes.length;
        }
        if (loggedSprites.putIfAbsent(fileName, Boolean.TRUE) == null) {
            XposedBridge.log("NotificationGlass: desktop card sprite replaced: " + fileName);
        }
        param.setResult(new ByteArrayInputStream(bytes));
    }

    private byte[] loadAssetBytes(Context ctx, String fileName) {
        byte[] cached = assetCache.get(fileName);
        if (cached != null) {
            return cached;
        }
        try (InputStream in = GlassModule.openModuleAsset(ctx, ASSET_PREFIX + fileName)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
            byte[] data = out.toByteArray();
            if (data.length > 0) {
                assetCache.put(fileName, data);
                return data;
            }
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException error) {
            XposedBridge.log(error);
        }
        return null;
    }

    private synchronized void attach(Context ctx) {
        Context app = ctx.getApplicationContext();
        appContext = app != null ? app : ctx;
        if (observing) {
            return;
        }
        observing = true;
        ContentObserver observer = new ContentObserver(main) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                refreshState(appContext);
            }
        };
        observe(appContext, ThemePreferences.phoneArtUri(), observer);
        observe(appContext, ThemePreferences.cardClockThemeGradientUri(), observer);
        observe(appContext, ThemePreferences.moduleUri(), observer);
        observe(appContext, ThemePreferences.scopesUri(), observer);
        observe(appContext, RenderOptions.uri(), observer);
        observe(appContext, ThemePreferences.lockFollowUri(), observer);
        observe(appContext, ThemePreferences.chibiWallpaperEnabledUri(), observer);
        observe(appContext, ThemePreferences.chibiWallpaperFollowUri(), observer);
        observe(appContext, LockWallpaper.lockVariantSystemUri(), observer);
        observe(appContext, Settings.Global.getUriFor(LockWallpaper.MIRROR), observer);
        observe(appContext, Settings.Global.getUriFor(LockWallpaper.PORTRAIT_MIRROR), observer);
        try {
            appContext.registerComponentCallbacks(new ComponentCallbacks() {
                @Override
                public void onConfigurationChanged(Configuration newConfig) {
                    refreshState(appContext);
                }

                @Override
                public void onLowMemory() {
                }
            });
        } catch (RuntimeException ignored) {
        }
        refreshState(appContext);
    }

    private void refreshState(Context app) {
        if (app == null) {
            return;
        }
        boolean nextEnabled = ThemePreferences.modificationsEnabled(app);
        boolean nextPhoneArt = ThemePreferences.readPhoneArt(app);
        boolean nextClockGradient = ThemePreferences.readCardClockThemeGradient(app);
        int nextClockAccent = nextEnabled && nextClockGradient ? resolveClockAccent(app) : -1;
        boolean changed = nextEnabled != moduleEnabled
                || nextPhoneArt != phoneArt
                || nextClockGradient != cardClockThemeGradient
                || nextClockAccent != activeClockAccent;
        moduleEnabled = nextEnabled;
        phoneArt = nextPhoneArt;
        cardClockThemeGradient = nextClockGradient;
        activeClockAccent = nextClockAccent;
        if (changed) {
            uiEngineBitmaps.clear();
            clockGradientBitmaps.clear();
            clockGradientBytes.clear();
            clearManagerCaches();
            requestRootsUpdate();
            main.post(this::refreshUiEngineViews);
        }
    }

    private void refreshUiEngineViews() {
        synchronized (uiEngineViews) {
            for (View view : uiEngineViews.keySet()) {
                if (view != null) {
                    view.postInvalidateOnAnimation();
                    view.invalidate();
                }
            }
        }
    }

    private void requestRootsUpdate() {
        Method req = requestUpdateMethod;
        if (req == null) {
            return;
        }
        synchronized (roots) {
            for (Object root : roots.keySet()) {
                if (root == null) {
                    continue;
                }
                try {
                    req.invoke(root);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }
        }
    }

    private void clearManagerCaches() {
        synchronized (managers) {
            for (Object mgr : managers.keySet()) {
                if (mgr == null) {
                    continue;
                }
                for (Field f : mgr.getClass().getDeclaredFields()) {
                    if (Map.class.isAssignableFrom(f.getType())) {
                        try {
                            f.setAccessible(true);
                            Object value = f.get(mgr);
                            if (value instanceof Map<?, ?> map) {
                                map.clear();
                            }
                        } catch (IllegalAccessException | RuntimeException ignored) {
                        }
                    }
                }
            }
        }
    }

    private static Context extractContext(Object mgr) {
        try {
            for (Field f : mgr.getClass().getDeclaredFields()) {
                if (Context.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object v = f.get(mgr);
                    if (v instanceof Context c) {
                        return c;
                    }
                }
                if (f.getType().getName().startsWith("com.heytap.widgetengine.")) {
                    f.setAccessible(true);
                    Object env = f.get(mgr);
                    if (env != null) {
                        for (Field ef : env.getClass().getDeclaredFields()) {
                            if (Context.class.isAssignableFrom(ef.getType())) {
                                ef.setAccessible(true);
                                Object v = ef.get(env);
                                if (v instanceof Context c) {
                                    return c;
                                }
                            }
                        }
                    }
                }
            }
        } catch (IllegalAccessException | RuntimeException ignored) {
        }
        return currentApplicationContext();
    }

    private static Context currentApplicationContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method currentApp = at.getDeclaredMethod("currentApplication");
            Object app = currentApp.invoke(null);
            if (app instanceof Context c) {
                return c;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return null;
    }

    private static String basename(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static void observe(Context app, Uri uri, ContentObserver observer) {
        try {
            app.getContentResolver().registerContentObserver(uri, false, observer);
        } catch (RuntimeException unavailable) {
            XposedBridge.log(unavailable);
        }
    }
}
