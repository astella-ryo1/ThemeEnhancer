package io.github.notificationglass;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

import static io.github.notificationglass.LockArtworkProvider.*;

final class LockArtwork {
    private static final String ENGINE = "com.oplus.uiengine.ctrl.EngineKeyguardCtrl";
    private static final String TOP_LOGO = "logo_bot.png";
    private static final PhoneShape SNOW = new PhoneShape(1531, 986,
            new float[]{783, 74, 845, 81, 806, 245, 745, 227},
            new float[]{786, 79, 793, 75, 833, 78, 840, 82, 842, 90, 840, 98,
                802, 235, 798, 242, 789, 242, 755, 229, 748, 225, 748, 216, 780, 99});
    private static final PhoneShape AURORA = new PhoneShape(674, 953,
            new float[]{94, 180, 136, 171, 152, 290, 107, 291},
            new float[]{97, 184, 102, 180, 126, 173, 133, 174, 135, 177, 149, 280,
                147, 286, 137, 288, 116, 290, 109, 287, 107, 277, 97, 195});
    private static final PhoneShape VIOLET = new PhoneShape(1156, 960,
            new float[]{220, 127, 263, 114, 284, 242, 236, 242},
            new float[]{221, 132, 225, 126, 251, 117, 258, 116, 263, 120, 282, 228,
                281, 236, 276, 241, 245, 241, 239, 237, 236, 225, 222, 142});
    private static final Map<String, PhoneShape> PHONE_ART = Map.of(
            "mA690f6bd.png", SNOW, "mEc239ebm.png", AURORA, "mCd39a883.png", VIOLET);

    private final String packageName;
    private final Uri artworkUri;
    private final String overlayKey;
    private final BooleanSupplier enabled;
    private final BooleanSupplier logoEnabled;
    private final Runnable signatureChanged;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor worker = Executors.newSingleThreadExecutor();
    private final WeakHashMap<Class<?>, Boolean> hooks = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> views = new WeakHashMap<>();
    private final Map<String, Cached> images = new HashMap<>();
    private static final Options DEFAULT_OPTIONS = new Options(SHOW_LOGO | SHOW_PHONE, "", null, null);
    private volatile Options options = DEFAULT_OPTIONS;
    private long readVersion;

    LockArtwork(String packageName, BooleanSupplier enabled, BooleanSupplier logoEnabled,
            Runnable signatureChanged) {
        this.packageName = packageName;
        artworkUri = LockArtworkOwner.uri(packageName);
        overlayKey = packageName + ".flatPhoneArt";
        this.enabled = enabled;
        this.logoEnabled = logoEnabled;
        this.signatureChanged = signatureChanged;
    }

    void initialize(Context app) {
        ContentResolver resolver = app.getContentResolver();
        ContentObserver observer = new ContentObserver(main) {
            @Override
            public void onChange(boolean selfChange) {
                reload(app);
            }
        };
        try {
            resolver.registerContentObserver(artworkUri, false, observer);
        } catch (RuntimeException unavailable) {
            XposedBridge.log(unavailable);
        }
        reload(app);
    }

    private void reload(Context context) {
        long revision = ++readVersion;
        worker.execute(() -> {
            Options loaded = read(context);
            main.post(() -> {
                if (revision != readVersion) {
                    return;
                }
                Options previous = options;
                synchronized (this) {
                    options = loaded;
                    images.clear();
                }
                refreshViews();
                if (previous.has(SIGNATURE) != loaded.has(SIGNATURE)) {
                    signatureChanged.run();
                }
            });
        });
    }

    private Options read(Context context) {
        ContentResolver resolver = context.getContentResolver();
        try {
            Bundle values = resolver.call(artworkUri, OPTIONS, null, null);
            if (values != null) {
                int flags = values.getInt(FLAGS);
                String logo = values.getString(LOGO, "");
                Bitmap logoImage = UPLOAD.equals(logo) ? readImage(resolver, LOGO, LOGO_WIDTH, LOGO_HEIGHT)
                        : LockLogoPreset.load(context, packageName, logo);
                boolean flat = (flags & FLAT_PHONE_ART) != 0;
                Bitmap phoneImage = (flags & CUSTOM_PHONE) != 0
                        ? readImage(resolver, flat ? FREE_IMAGE : PHONE,
                                flat ? FREE_IMAGE_SIZE : PHONE_WIDTH, flat ? FREE_IMAGE_SIZE : PHONE_HEIGHT) : null;
                return new Options(flags, logo, logoImage, phoneImage);
            }
        } catch (RuntimeException unavailable) {
            XposedBridge.log(unavailable);
        }
        return DEFAULT_OPTIONS;
    }

    private Bitmap readImage(ContentResolver resolver, String slot, int width, int height) {
        try (InputStream input = resolver.openInputStream(Uri.withAppendedPath(artworkUri, slot))) {
            Bitmap image = input == null ? null : BitmapFactory.decodeStream(input);
            return image != null && image.getWidth() == width && image.getHeight() == height ? image : null;
        } catch (IOException | RuntimeException unavailable) {
            XposedBridge.log("Lock Artwork: could not read " + artworkUri + "/" + slot);
            XposedBridge.log(unavailable);
            return null;
        }
    }

    boolean showSignature() {
        return options.has(SIGNATURE);
    }

    void refreshViews() {
        synchronized (this) {
            views.keySet().forEach(View::postInvalidateOnAnimation);
        }
    }

    XC_MethodHook.Unhook install(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> host = Class.forName("com.android.keyguard.base.OplusKeyguardCtrl", false, loader);
        XC_MethodHook.Unhook handle = XposedBridge.hookMethod(exact(host, "setEnginePlugin", Object.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Object plugin = param.args[0];
                        if (plugin != null && ENGINE.equals(plugin.getClass().getName())) {
                            try {
                                installEngine(plugin.getClass().getClassLoader());
                            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                                XposedBridge.log(error);
                            }
                        }
                    }
                });
        if (handle == null) {
            throw new IllegalStateException("Could not install Lock Artwork");
        }
        return handle;
    }

    static Method exact(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static void deoptimize(Member caller) {
        try {
            XposedBridge.class.getMethod("deoptimizeMethod", Member.class).invoke(null, caller);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log("Lock Artwork: caller deoptimization unavailable for " + caller);
        }
    }

    private synchronized void installEngine(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> image = Class.forName("com.zplus.engine.lk_view.ImageElementView", false, loader);
        if (hooks.containsKey(image)) {
            return;
        }
        Method source = exact(image, "getSrc");
        Method draw = exact(image, "p", Canvas.class, Bitmap.class, Rect.class, Paint.class);
        deoptimize(exact(image, "draw", Canvas.class));
        try {
            deoptimize(exact(image, "q", Canvas.class));
        } catch (NoSuchMethodException ignored) {
            // The drawing hook is still valid when the engine lacks this secondary caller.
        }
        XC_MethodHook.Unhook handle = XposedBridge.hookMethod(draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.thisObject instanceof View view && source.invoke(view) instanceof String path
                        && param.args[1] instanceof Bitmap original && !original.isRecycled()) {
                    render(view, path, original, param);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && enabled.getAsBoolean()
                        && param.getObjectExtra(overlayKey) instanceof FlatArtwork overlay) {
                    ((Canvas) param.args[0]).drawBitmap(overlay.image(), null, overlay.bounds(), (Paint) param.args[3]);
                }
            }
        });
        if (handle == null) {
            throw new IllegalStateException("Could not install Lock Artwork drawing hook");
        }
        hooks.put(image, true);
    }

    private synchronized void render(View view, String path, Bitmap original,
            XC_MethodHook.MethodHookParam param) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        boolean logo = TOP_LOGO.equals(name);
        PhoneShape phone = PHONE_ART.get(name);
        if (!logo && phone == null) {
            return;
        }
        views.put(view, Boolean.TRUE);
        Options selected = options;
        if (!enabled.getAsBoolean() || (logo && !logoEnabled.getAsBoolean())) {
            return;
        }
        if (logo && !selected.has(SHOW_LOGO)) {
            param.setResult(null);
            return;
        }
        if ((logo && !selected.customLogo())
                || (!logo && selected.has(SHOW_PHONE) && selected.phone() == null)) {
            return;
        }
        boolean flat = !logo && selected.has(SHOW_PHONE) && selected.has(FLAT_PHONE_ART);
        RectF overlay = flat && param.args[2] instanceof Rect bounds && !bounds.isEmpty()
                ? flatBounds(phone, bounds) : null;
        if (flat && overlay == null) {
            return;
        }
        Cached cached = images.get(name);
        if (cached == null || cached.source().get() != original) {
            Bitmap result = original.copy(Bitmap.Config.ARGB_8888, true);
            if (result == null) {
                return;
            }
            Canvas canvas = new Canvas(result);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (logo) {
                drawLogo(canvas, paint, selected, result);
            } else {
                drawPhone(canvas, paint, selected.has(SHOW_PHONE) && !flat ? selected.phone() : null,
                        phone, result);
            }
            cached = new Cached(new WeakReference<>(original), result);
            images.put(name, cached);
        }
        param.args[1] = cached.result();
        if (overlay != null) {
            param.setObjectExtra(overlayKey, new FlatArtwork(selected.phone(), overlay));
        }
    }

    private static RectF flatBounds(PhoneShape phone, Rect bounds) {
        float[] corners = phone.corners();
        float centerX = (corners[0] + corners[2] + corners[4] + corners[6]) / 4f;
        float centerY = (corners[1] + corners[3] + corners[5] + corners[7]) / 4f;
        float top = Math.min(corners[1], corners[3]);
        float bottom = Math.max(corners[5], corners[7]);
        float scaleY = bounds.height() / (float) phone.height();
        float x = bounds.left + centerX * bounds.width() / phone.width();
        float y = bounds.top + centerY * scaleY;
        float half = (bottom - top) * scaleY / 2f;
        return new RectF(x - half, y - half, x + half, y + half);
    }

    private static void drawLogo(Canvas canvas, Paint paint, Options selected, Bitmap result) {
        canvas.scale(result.getWidth() / 323f, result.getHeight() / 40f);
        paint.setBlendMode(BlendMode.CLEAR);
        canvas.drawRect(0, 0, 150, 40, paint);
        paint.setBlendMode(null);
        canvas.drawBitmap(selected.logoImage(), null, LockLogoPreset.destination(selected.logo()), paint);
    }

    private static void drawPhone(Canvas canvas, Paint paint, Bitmap photo, PhoneShape phone,
            Bitmap result) {
        canvas.scale((float) result.getWidth() / phone.width(), (float) result.getHeight() / phone.height());
        float[] border = phone.border();
        Path mask = new Path();
        mask.moveTo(border[0], border[1]);
        for (int i = 2; i < border.length; i += 2) {
            mask.lineTo(border[i], border[i + 1]);
        }
        mask.close();
        paint.setBlendMode(BlendMode.CLEAR);
        canvas.drawPath(mask, paint);
        paint.setBlendMode(null);
        if (photo == null) {
            return;
        }
        float width = photo.getWidth();
        float height = photo.getHeight();
        Matrix perspective = new Matrix();
        if (perspective.setPolyToPoly(new float[]{0, 0, width, 0, width, height, 0, height}, 0,
                phone.corners(), 0, 4)) {
            canvas.clipPath(mask);
            canvas.drawBitmap(photo, perspective, paint);
        }
    }

    private record FlatArtwork(Bitmap image, RectF bounds) {}
    private record Cached(WeakReference<Bitmap> source, Bitmap result) {}
    private record PhoneShape(int width, int height, float[] corners, float[] border) {}
    private record Options(int flags, String logo, Bitmap logoImage, Bitmap phone) {
        boolean has(int flag) { return (flags & flag) != 0; }
        boolean customLogo() { return logoImage != null; }
    }
}
