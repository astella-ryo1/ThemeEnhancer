package io.github.notificationglass;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class SideGestureAppearance {
    private static final String NAV_VIEW =
            "com.oplus.systemui.navigationbar.gesture.sidegesture.view.SideGestureNavView";
    private static final String BEZIER_CALC =
            "com.oplus.systemui.navigationbar.gesture.sidegesture.view.animcalculator.BaseBezierCalculator";
    private static final String EXTRA_NATIVE_ICON = "te_side_native_icon";
    private static final String EXTRA_CHIBI = "te_side_chibi";
    private static final float CHIBI_TARGET_DP = 46f;
    private static final float EDGE_MARGIN_DP = 2f;
    private static final long CHIBI_RETRY_COOLDOWN_MS = 5000L;

    private final BooleanSupplier enabled;
    private final BooleanSupplier characterArt;
    private final BooleanSupplier phoneArt;
    private final Supplier<LockWallpaper> wallpaper;

    private final WeakHashMap<View, SavedColors> savedColors = new WeakHashMap<>();
    private final Map<String, Artwork> artCache = new HashMap<>();
    private final Map<String, Long> artRetryAfter = new HashMap<>();
    private final Paint chibiPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private final RectF pathBounds = new RectF();
    private final RectF drawRect = new RectF();

    void releaseArtwork() {
        synchronized (artCache) {
            artCache.clear();
            artRetryAfter.clear();
        }
    }

    SideGestureAppearance(BooleanSupplier enabled, BooleanSupplier characterArt,
            BooleanSupplier phoneArt, Supplier<LockWallpaper> wallpaper) {
        this.enabled = enabled;
        this.characterArt = characterArt;
        this.phoneArt = phoneArt;
        this.wallpaper = wallpaper;
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> navView = GlassModule.load(loader, NAV_VIEW);
        Class<?> bezierCalc = GlassModule.load(loader, BEZIER_CALC);
        Field bezierPaintField = GlassModule.field(navView, "bezierPaint");
        Field borderPaintField = GlassModule.field(navView, "borderPaint");
        Field iconPaintField = GlassModule.field(navView, "iconPaint");
        Field backIconField = GlassModule.field(navView, "backIcon");
        Field gestureStateField = GlassModule.field(navView, "gestureState");
        Field positionField = GlassModule.field(navView, "position");
        Method getBezierCalculator = GlassModule.exact(navView, "getBezierCalculator");
        Method getPath = GlassModule.exact(bezierCalc, "getPath");

        Method onDraw = GlassModule.exact(navView, "onDraw", Canvas.class);

        GlassModule.addHook(hooks, onDraw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View view = (View) param.thisObject;
                    Paint bezierPaint = (Paint) bezierPaintField.get(view);
                    Paint borderPaint = (Paint) borderPaintField.get(view);
                    syncBubbleColors(view, bezierPaint, borderPaint);

                    if (!enabled.getAsBoolean() || !characterArt.getAsBoolean()) {
                        return;
                    }
                    int state = gestureStateField.getInt(view);
                    if (state != 1 && state != 2) {
                        return;
                    }
                    Bitmap nativeIcon = (Bitmap) backIconField.get(view);
                    if (nativeIcon == null || nativeIcon.isRecycled()) {
                        return;
                    }
                    Artwork chibi = resolveChibi(view.getContext());
                    if (chibi == null || chibi.bitmap.isRecycled()) {
                        return;
                    }
                    param.setObjectExtra(EXTRA_NATIVE_ICON, nativeIcon);
                    param.setObjectExtra(EXTRA_CHIBI, chibi);
                    backIconField.set(view, null);
                } catch (ReflectiveOperationException | RuntimeException error) {
                    XposedBridge.log(error);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object saved = param.getObjectExtra(EXTRA_NATIVE_ICON);
                if (!(saved instanceof Bitmap nativeIcon)) {
                    return;
                }
                View view = (View) param.thisObject;
                try {
                    backIconField.set(view, nativeIcon);
                } catch (ReflectiveOperationException | RuntimeException error) {
                    XposedBridge.log(error);
                    return;
                }
                if (param.hasThrowable()) {
                    return;
                }
                Object artObj = param.getObjectExtra(EXTRA_CHIBI);
                if (!(artObj instanceof Artwork chibi) || chibi.bitmap.isRecycled()) {
                    return;
                }
                if (!(param.args[0] instanceof Canvas canvas)) {
                    return;
                }
                try {
                    Object calc = getBezierCalculator.invoke(view);
                    if (calc == null) {
                        return;
                    }

                    Path path = (Path) getPath.invoke(calc);
                    Paint iconPaint = (Paint) iconPaintField.get(view);
                    int position = positionField.getInt(view);
                    drawChibi(view, canvas, chibi, path, iconPaint, position);
                } catch (ReflectiveOperationException | RuntimeException error) {
                    XposedBridge.log(error);
                }
            }
        });
    }

    private void syncBubbleColors(View view, Paint bezierPaint, Paint borderPaint) {
        if (bezierPaint == null && borderPaint == null) {
            return;
        }
        SavedColors origin = savedColors.get(view);
        if (origin == null) {
            origin = new SavedColors(
                    bezierPaint != null ? bezierPaint.getColor() & 0x00ffffff : 0,
                    borderPaint != null ? borderPaint.getColor() & 0x00ffffff : 0xffffff);
            savedColors.put(view, origin);
        }
        int accent = enabled.getAsBoolean()
                ? LockWallpaper.resolveControlCenterAccent(view.getContext())
                : -1;
        if (accent < 0) {
            if (bezierPaint != null) {
                setRgbPreservingAlpha(bezierPaint, origin.bezierRgb);
            }
            if (borderPaint != null) {
                setRgbPreservingAlpha(borderPaint, origin.borderRgb);
            }
            return;
        }
        int fillRgb = accent & 0x00ffffff;
        int borderRgb = blendRgb(fillRgb, 0x00ffffff, 0.45f);
        if (bezierPaint != null) {
            setRgbPreservingAlpha(bezierPaint, fillRgb);
        }
        if (borderPaint != null) {
            setRgbPreservingAlpha(borderPaint, borderRgb);
        }
    }

    private void drawChibi(View view, Canvas canvas, Artwork chibi,
            Path path, Paint iconPaint, int position) {
        if (path == null) {
            return;
        }
        path.computeBounds(pathBounds, true);
        float depth = pathBounds.width();
        float curveHeight = pathBounds.height();
        if (depth < 2f || curveHeight < 2f) {
            return;
        }

        float density = view.getResources().getDisplayMetrics().density;
        float aspect = (float) chibi.content.width() / Math.max(1, chibi.content.height());
        float maxHeight = Math.min(CHIBI_TARGET_DP * density, curveHeight * 0.55f);
        float targetWidth = Math.min(maxHeight * aspect, depth * 0.86f);
        float targetHeight = targetWidth / aspect;
        if (targetWidth < 1f || targetHeight < 1f) {
            return;
        }

        float cx = position == 1
                ? pathBounds.right - depth * 0.44f
                : pathBounds.left + depth * 0.44f;
        float cy = pathBounds.centerY();

        chibiPaint.setAlpha(iconPaint != null ? iconPaint.getAlpha() : 255);
        drawRect.set(cx - targetWidth * 0.5f, cy - targetHeight * 0.5f,
                cx + targetWidth * 0.5f, cy + targetHeight * 0.5f);

        int save = canvas.save();
        try {
            canvas.clipPath(path);
            if (position == 1) {
                canvas.scale(-1f, 1f, cx, cy);
            }
            canvas.drawBitmap(chibi.bitmap, chibi.content, drawRect, chibiPaint);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private Artwork resolveChibi(Context context) {
        if (context == null) {
            return null;
        }
        int variant = currentVariant();
        String baseName = switch (variant) {
            case 1 -> "charge-chibi-aurora";
            case 2 -> "charge-chibi-violet";
            default -> "charge-chibi";
        };
        String prefix = phoneArt.getAsBoolean() ? "" : "no-phone/";
        String key = prefix + baseName;
        synchronized (artCache) {
            Artwork cached = artCache.get(key);
            if (cached != null) {
                return cached;
            }
            Long retryAfter = artRetryAfter.get(key);
            if (retryAfter != null && SystemClock.uptimeMillis() < retryAfter) {
                return null;
            }
        }
        Artwork loaded = loadArtwork(context, key);
        if (loaded == null && !prefix.isEmpty()) {
            loaded = loadArtwork(context, baseName);
        }
        synchronized (artCache) {
            if (!enabled.getAsBoolean()) return null;
            if (loaded != null) {
                artCache.put(key, loaded);
                artRetryAfter.remove(key);
            } else {
                artRetryAfter.put(key, SystemClock.uptimeMillis() + CHIBI_RETRY_COOLDOWN_MS);
            }
        }
        return loaded;
    }

    private int currentVariant() {
        LockWallpaper wp = wallpaper.get();
        return wp != null ? wp.portraitVariant() : 0;
    }

    private static Artwork loadArtwork(Context context, String name) {
        try (InputStream input = GlassModule.openModuleAsset(context, "art/" + name + ".png")) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 2;
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null || !bitmap.hasAlpha()) {
                return null;
            }
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            int[] row = new int[width];
            Rect content = new Rect();
            for (int y = 0; y < height; y++) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1);
                for (int x = 0; x < width; x++) {
                    if (Color.alpha(row[x]) >= 64) {
                        content.union(x, y, x + 1, y + 1);
                    }
                }
            }
            return content.isEmpty() ? null : new Artwork(bitmap, content);
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException error) {
            XposedBridge.log(error);
            return null;
        }
    }

    private static void setRgbPreservingAlpha(Paint paint, int rgb) {
        int alpha = paint.getAlpha();
        paint.setColor((alpha << 24) | (rgb & 0x00ffffff));
    }

    private static int blendRgb(int fromRgb, int toRgb, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(fromRgb) * inv + Color.red(toRgb) * ratio);
        int g = Math.round(Color.green(fromRgb) * inv + Color.green(toRgb) * ratio);
        int b = Math.round(Color.blue(fromRgb) * inv + Color.blue(toRgb) * ratio);
        return ((r & 0xff) << 16) | ((g & 0xff) << 8) | (b & 0xff);
    }

    private record SavedColors(int bezierRgb, int borderRgb) {}

    private record Artwork(Bitmap bitmap, Rect content) {}
}
