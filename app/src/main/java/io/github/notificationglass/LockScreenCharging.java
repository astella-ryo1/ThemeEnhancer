package io.github.notificationglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class LockScreenCharging {
    private static final String ENGINE = "com.oplus.uiengine.ctrl.EngineKeyguardCtrl";
    private static final String CHARGING_IMAGE = "2c2f1746591c210c";
    private static final String FRAME_PATH = "source/charge_2s/img_";
    private static final String VIOLET_LOCK_PATH = "bg/mCd39a883.png";
    private static final String OEM_CHARGING_IMPL =
            "com.oplus.systemui.keyguard.charginganim.ChargingAnimationImpl";
    private static final String OEM_CHARGE_ANIM_IMPL =
            "com.oplus.charge.viewmodel.OplusChargeAnimImpl";
    private static final String OEM_CHARGE_ANIM_CONTROLLER =
            "com.oplus.charge.viewmodel.OplusChargeAnimController";
    private static final String WIRED_RIPPLE_CONTROLLER =
            "com.android.systemui.charging.WiredChargingRippleController";
    private static final int CHARGE_ANIM_STATE_CREATE = 1;
    private static final int CHARGE_ANIM_STATE_RESUME = 2;
    private static final int CHARGE_ANIM_STATE_CANCEL = 4;
    private static final int VIOLET = 2;
    private static final String[] ART = {"charge-wallpaper-snow", "charge-wallpaper-aurora",
            "charge-wallpaper-violet", "charge-chibi", "charge-chibi-aurora", "charge-chibi-violet"};
    private static final float[] AXIS = {.350f, .405f, .299f, .55f, .60f, .52f};
    private static final int[] CHIBI_ART = {3, 4, 5, 3};
    private static final int FRAME_WIDTH = 703;
    private static final int FRAME_HEIGHT = 680;

    private final IntSupplier variant;
    private final BooleanSupplier chibi;
    private final BooleanSupplier customStyleEnabled;
    private final BooleanSupplier themeChargingEnabled;
    private final BooleanSupplier phoneArtEnabled;
    private final BooleanSupplier nativeSuppressionAllowed;
    private final BooleanSupplier suppressedForSleep;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Class<?>, VioletLayer> installed = new WeakHashMap<>();
    private volatile boolean artworkEnabled;
    private Bitmap effectsMask;
    private final Sprite[] sprites = new Sprite[ART.length];
    private final boolean[] attempted = new boolean[ART.length];
    private final Sprite[] noPhoneSprites = new Sprite[ART.length];
    private final boolean[] noPhoneAttempted = new boolean[ART.length];
    private final WeakHashMap<Bitmap, Bitmap> stockNoPhoneCache = new WeakHashMap<>();
    private volatile Context context;
    private volatile boolean powerReceiverRegistered;
    private volatile boolean dismissedByTap;
    private volatile WeakReference<Object> oemChargeAnimImpl = new WeakReference<>(null);
    private volatile Method oemUpdateChargeAnimState;
    private volatile Field oemStaticControllerField;
    private volatile Field oemControllerImplField;
    private ChargingScene scene;
    private Foreground foreground;

    LockScreenCharging(IntSupplier variant, BooleanSupplier chibi, BooleanSupplier customStyleEnabled,
            BooleanSupplier themeChargingEnabled, BooleanSupplier phoneArtEnabled,
            BooleanSupplier nativeSuppressionAllowed, BooleanSupplier suppressedForSleep) {
        this.variant = variant;
        this.chibi = chibi;
        this.customStyleEnabled = customStyleEnabled;
        this.themeChargingEnabled = themeChargingEnabled != null ? themeChargingEnabled : () -> true;
        this.phoneArtEnabled = phoneArtEnabled != null ? phoneArtEnabled : () -> true;
        this.nativeSuppressionAllowed = nativeSuppressionAllowed != null ? nativeSuppressionAllowed : () -> false;
        this.suppressedForSleep = suppressedForSleep != null ? suppressedForSleep : () -> false;
    }

    private boolean isSuppressedForSleep() {
        return suppressedForSleep.getAsBoolean();
    }

    synchronized void setArtworkEnabled(boolean enabled) {
        artworkEnabled = enabled;
        if (enabled) return;
        for (VioletLayer layer : installed.values()) {
            layer.sprite = null;
            layer.root.clear();
        }
        effectsMask = null;
        java.util.Arrays.fill(sprites, null);
        java.util.Arrays.fill(noPhoneSprites, null);
        java.util.Arrays.fill(attempted, false);
        java.util.Arrays.fill(noPhoneAttempted, false);
        synchronized (stockNoPhoneCache) {
            stockNoPhoneCache.clear();
        }
    }

    private boolean isThemeChargingSuppressed() {
        return !themeChargingEnabled.getAsBoolean() || isSuppressedForSleep() || dismissedByTap;
    }

    private boolean shouldSuppressNativeCharging() {
        return nativeSuppressionAllowed.getAsBoolean();
    }

    boolean isThemeChargingVisible() {
        if (isThemeChargingSuppressed()) {
            return false;
        }
        Foreground active = foreground;
        if (active != null && active.attached) {
            return true;
        }
        ChargingScene charging = scene;
        return charging != null && charging.visible();
    }

    boolean dismissForTap() {
        if (dismissedByTap && !isThemeChargingVisible()) {
            return false;
        }
        dismissedByTap = true;
        runOnMain(this::hideThemeChargingNow);
        return true;
    }

    void resetTapDismissal() {
        if (dismissedByTap) {
            dismissedByTap = false;
            runOnMain(this::redrawChargingScene);
        }
    }

    void onSleepStateChanged() {
        runOnMain(isThemeChargingSuppressed() ? this::hideThemeChargingNow : this::redrawChargingScene);
    }

    void onPhoneArtChanged() {
        runOnMain(this::redrawChargingScene);
    }

    void onThemeChargingStateChanged() {
        if (themeChargingEnabled.getAsBoolean()) {
            runOnMain(() -> {
                if (shouldSuppressNativeCharging()) {
                    cancelNativeChargingAnim();
                }
                redrawChargingScene();
            });
        } else {
            runOnMain(this::hideThemeChargingNow);
        }
    }

    private void runOnMain(Runnable task) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            main.post(task);
        }
    }

    private void hideThemeChargingNow() {
        Foreground active = foreground;
        if (active != null) {
            active.remove();
        }
        ChargingScene charging = scene;
        if (charging != null) {
            charging.invalidateParents();
        }
    }

    private void redrawChargingScene() {
        Foreground active = foreground;
        if (active != null && active.attached) {
            active.invalidateSelf();
        }
        ChargingScene charging = scene;
        if (charging != null) {
            charging.invalidateParents();
        }
    }

    private void cancelNativeChargingAnim() {
        Method update = oemUpdateChargeAnimState;
        if (update == null) {
            return;
        }
        Object impl = oemChargeAnimImpl.get();
        if (impl == null && oemStaticControllerField != null && oemControllerImplField != null) {
            try {
                Object ctrl = oemStaticControllerField.get(null);
                if (ctrl != null) {
                    impl = oemControllerImplField.get(ctrl);
                    if (impl != null) {
                        oemChargeAnimImpl = new WeakReference<>(impl);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        if (impl == null) {
            return;
        }
        try {
            update.invoke(impl, CHARGE_ANIM_STATE_CANCEL, "ng_theme_charging");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    void initialize(Context context) {
        this.context = context;
        if (context == null || powerReceiverRegistered) {
            return;
        }
        synchronized (this) {
            if (powerReceiverRegistered) {
                return;
            }
            powerReceiverRegistered = true;
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
                filter.addAction(Intent.ACTION_POWER_CONNECTED);
                context.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        if (intent == null) {
                            return;
                        }
                        String action = intent.getAction();
                        if (Intent.ACTION_POWER_DISCONNECTED.equals(action)
                                || Intent.ACTION_POWER_CONNECTED.equals(action)) {
                            dismissedByTap = false;
                            runOnMain(LockScreenCharging.this::redrawChargingScene);
                        }
                    }
                }, filter, Context.RECEIVER_EXPORTED);
            } catch (RuntimeException error) {
                powerReceiverRegistered = false;
                XposedBridge.log(error);
            }
        }
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> host = GlassModule.load(loader, "com.android.keyguard.base.OplusKeyguardCtrl");
        Method drawChild = GlassModule.exact(ViewGroup.class, "drawChild", Canvas.class, View.class, long.class);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(ViewGroup.class, "dispatchDraw", Canvas.class));
        GlassModule.addHook(hooks, drawChild, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                ChargingScene charging = scene;
                if (charging != null && charging.contains(param.args[1]) && isThemeChargingSuppressed()) {
                    if (foreground != null) {
                        foreground.remove();
                    }
                    param.setResult(true);
                    return;
                }
                View anchor = charging == null ? null : charging.anchor().get();
                if (anchor == null || !charging.contains(param.args[1]) || !customStyleEnabled.getAsBoolean()
                        || !((Canvas) param.args[0]).isHardwareAccelerated()
                        || !(anchor.getRootView() instanceof ViewGroup root)
                        || !charging.visible()) {
                    return;
                }
                if (foreground == null || !foreground.matches(root, charging)) {
                    if (foreground != null) {
                        foreground.remove();
                    }
                    foreground = new Foreground(root, charging, drawChild);
                    root.post(foreground::attach);
                }
                if (foreground.attached && !foreground.failed) {
                    foreground.invalidateSelf();
                    param.setResult(true);
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(host, "setEnginePlugin", Object.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object plugin = param.args[0];
                if (plugin == null || !ENGINE.equals(plugin.getClass().getName())) {
                    return;
                }
                try {
                    installEngine(plugin.getClass().getClassLoader());
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                }
            }
        });
        installOemNativeChargingHooks(loader, hooks);
    }

    private void installOemNativeChargingHooks(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
        try {
            Class<?> chargingImpl = GlassModule.load(loader, OEM_CHARGING_IMPL);
            Method shouldResume = GlassModule.exact(chargingImpl, "isShouldResume");
            GlassModule.addHook(hooks, shouldResume, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (shouldSuppressNativeCharging()) {
                        param.setResult(false);
                    }
                }
            });
            Method updateAnimeState = GlassModule.exact(chargingImpl, "updateAnimeState", int.class, String.class);
            GlassModule.addHook(hooks, updateAnimeState, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    int state = (int) param.args[0];
                    if ((state == CHARGE_ANIM_STATE_CREATE || state == CHARGE_ANIM_STATE_RESUME)
                            && shouldSuppressNativeCharging()) {
                        param.setResult(null);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: ChargingAnimationImpl hook unavailable");
            XposedBridge.log(error);
        }

        try {
            Class<?> animCtrl = GlassModule.load(loader, OEM_CHARGE_ANIM_CONTROLLER);
            oemStaticControllerField = GlassModule.field(animCtrl, "mOplusChargeAnimController");
            oemControllerImplField = GlassModule.field(animCtrl, "mOplusChargeAnimImpl");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }

        try {
            Class<?> animImpl = GlassModule.load(loader, OEM_CHARGE_ANIM_IMPL);
            Method updateState = GlassModule.exact(animImpl, "updateChargeAnimState", int.class, String.class);
            oemUpdateChargeAnimState = updateState;
            GlassModule.addHook(hooks, updateState, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject != null) {
                        oemChargeAnimImpl = new WeakReference<>(param.thisObject);
                    }
                    int state = (int) param.args[0];
                    if ((state == CHARGE_ANIM_STATE_CREATE || state == CHARGE_ANIM_STATE_RESUME)
                            && shouldSuppressNativeCharging()) {
                        param.setResult(null);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: OplusChargeAnimImpl hook unavailable");
            XposedBridge.log(error);
        }

        try {
            Class<?> rippleCtrl = GlassModule.load(loader, WIRED_RIPPLE_CONTROLLER);
            Method startRipple = rippleCtrl.getDeclaredMethod("startRipple");
            startRipple.setAccessible(true);
            GlassModule.addHook(hooks, startRipple, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (shouldSuppressNativeCharging()) {
                        param.setResult(null);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private synchronized void installEngine(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> image = GlassModule.load(loader, "com.zplus.engine.lk_view.ImageElementView");
        if (installed.containsKey(image)) {
            return;
        }
        Method name = GlassModule.exact(image.getSuperclass(), "getName");
        Method parentGroup = GlassModule.exact(image.getSuperclass(), "getParentGroup");
        Class<?> group = parentGroup.getReturnType();
        Method children = GlassModule.exact(group, "getChild");
        Method visibility = GlassModule.exact(group, "getVisibility");
        Field outerGroup = GlassModule.field(group, "mParentGroup");
        Method source = GlassModule.exact(image, "getSrc");
        Method drawBitmap = GlassModule.exact(image, "p", Canvas.class, Bitmap.class, Rect.class, Paint.class);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "draw", Canvas.class));
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "q", Canvas.class));
        VioletLayer violet = new VioletLayer();
        XposedBridge.hookMethod(drawBitmap, new XC_MethodHook() {
            private final RectF character = new RectF();
            private final Paint clipping = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!(param.thisObject instanceof View view)
                        || !(source.invoke(view) instanceof String path)) {
                    return;
                }
                boolean isChargingImage = path.contains(FRAME_PATH) && path.endsWith(".png")
                        && CHARGING_IMAGE.equals(name.invoke(view));
                if (isChargingImage) {
                    findChargingScene(view, parentGroup, outerGroup, children, visibility, image, source);
                }
                if (isThemeChargingSuppressed()) {
                    ChargingScene charging = scene;
                    if (isChargingImage || isChargingAssetPath(path)
                            || (charging != null && charging.contains(view))) {
                        param.setResult(null);
                        return;
                    }
                }
                if (!(param.args[1] instanceof Bitmap frame) || frame.isRecycled()
                        || !(param.args[2] instanceof Rect bounds) || bounds.isEmpty()) {
                    return;
                }
                if (path.endsWith(VIOLET_LOCK_PATH)) {
                    if (artworkEnabled) violet.update(view, frame, bounds);
                    return;
                }
                if (!isChargingImage || !artworkEnabled) {
                    return;
                }
                boolean showPhone = phoneArtEnabled.getAsBoolean();
                Canvas canvas = (Canvas) param.args[0];
                Paint paint = (Paint) param.args[3];
                if (!customStyleEnabled.getAsBoolean()) {
                    if (!showPhone) {
                        Bitmap cleaned = stockNoPhoneFrame(frame);
                        if (cleaned != null && !cleaned.isRecycled()) {
                            canvas.drawBitmap(cleaned, null, bounds, paint);
                            param.setResult(null);
                        }
                    }
                    return;
                }
                int selected = variant.getAsInt();
                int artwork = selected < 0 || selected >= CHIBI_ART.length ? -1
                        : chibi.getAsBoolean() ? CHIBI_ART[selected] : selected;
                Sprite sprite = (artwork == VIOLET && showPhone) ? violet.sprite(view, canvas) : null;
                if (sprite == null && artwork >= 0 && ART[artwork] != null) {
                    sprite = sprite(artwork, showPhone);
                }
                float centerX = screenCenterX(view, bounds);
                if (sprite == null) {
                    Bitmap fallback = showPhone ? frame : stockNoPhoneFrame(frame);
                    character.set(bounds);
                    character.offset(centerX - (bounds.left + bounds.width() * .43f), 0);
                    canvas.drawBitmap(fallback != null ? fallback : frame, null, character, paint);
                    param.setResult(null);
                    return;
                }
                Bitmap mask = effectsMask;
                if (mask == null) effectsMask = mask = makeEffectsMask();
                if (clipping.getXfermode() == null) {
                    clipping.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
                }
                int layer = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, null);
                try {
                    canvas.drawBitmap(frame, null, bounds, paint);
                    canvas.drawBitmap(mask, null, bounds, clipping);
                } finally {
                    canvas.restoreToCount(layer);
                }
                Rect content = sprite.content();
                float aspect = (float) content.width() / content.height();
                float height = bounds.height() * .63f;
                float bottom = bounds.top + bounds.height() * .94f;
                float width = height * aspect;
                if (artwork == VIOLET) {
                    float inset = bounds.width() * .025f;
                    width = Math.min(width, Math.min((centerX - bounds.left - inset) / AXIS[VIOLET],
                            (bounds.right - centerX - inset) / (1 - AXIS[VIOLET])));
                    if (width <= 0f) {
                        width = Math.min(height * aspect, bounds.width() - 2 * inset);
                        centerX = bounds.left + inset + width * AXIS[VIOLET];
                    }
                    height = width / aspect;
                }
                float left = centerX - width * AXIS[artwork];
                character.set(left, bottom - height, left + width, bottom);
                if (artwork == VIOLET) {
                    violet.offset(view, bounds, character);
                }
                canvas.drawBitmap(sprite.bitmap(), content, character, paint);
                param.setResult(null);
            }
        });
        installed.put(image, violet);
    }

    private Bitmap stockNoPhoneFrame(Bitmap source) {
        if (source == null || source.isRecycled()) {
            return null;
        }
        synchronized (stockNoPhoneCache) {
            Bitmap cached = stockNoPhoneCache.get(source);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
        }
        Bitmap cleaned = eraseStockPhone(source);
        if (cleaned != null) {
            synchronized (stockNoPhoneCache) {
                stockNoPhoneCache.put(source, cleaned);
            }
        }
        return cleaned;
    }

    /**
     * Removes the static floating phone silhouette from stock source/charge_2s frames (703x680)
     * by smoothly blending the surrounding translucent cyan aura across the tight phone strip.
     */
    private static Bitmap eraseStockPhone(Bitmap source) {
        int w = source.getWidth();
        int h = source.getHeight();
        if (w < 100 || h < 100) {
            return source;
        }
        Bitmap copy;
        try {
            copy = source.copy(Bitmap.Config.ARGB_8888, true);
        } catch (RuntimeException | OutOfMemoryError error) {
            return source;
        }
        if (copy == null) {
            return source;
        }
        float sx = w / (float) FRAME_WIDTH;
        float sy = h / (float) FRAME_HEIGHT;
        int yTop = Math.max(4, Math.round(232f * sy));
        int yBot = Math.min(h - 5, Math.round(320f * sy));
        if (yBot <= yTop) {
            return copy;
        }
        int[] pixels = new int[w * h];
        copy.getPixels(pixels, 0, w, 0, 0, w, h);
        float spanY = yBot - yTop;
        for (int y = yTop; y <= yBot; y++) {
            float t = (y - yTop) / spanY;
            float cx = (403.5f - 21.0f * t) * sx;
            float hw = 16.5f * sx;
            int taper = Math.max(2, Math.round(4f * sy));
            if (y < yTop + taper) {
                hw = (11.0f + 5.5f * (y - yTop) / taper) * sx;
            } else if (y > yBot - taper) {
                hw = (11.0f + 5.5f * (yBot - y) / taper) * sx;
            }
            int xL = Math.max(4, Math.round(cx - hw));
            int xR = Math.min(w - 6, Math.round(cx + hw));
            if (xR <= xL) {
                continue;
            }
            float[] right = sampleHorizontalMean(pixels, w, y, xR + 2, xR + 4);
            float[] left = sampleHorizontalMean(pixels, w, y, xL - 3, xL - 1);
            if (left[3] > right[3] + 25f || left[0] > right[0] + 25f) {
                left[0] = right[0];
                left[1] = right[1];
                left[2] = right[2];
                left[3] = Math.min(255f, right[3] + 12f);
            }
            int rowOff = y * w;
            float spanX = Math.max(1, xR - xL);
            float vw = Math.max(0f, 1f - Math.min(t, 1f - t) * 4.5f) * 0.7f;
            int topRow = Math.max(0, yTop - 2) * w;
            int botRow = Math.min(h - 1, yBot + 2) * w;
            for (int x = xL; x <= xR; x++) {
                float u = (x - xL) / spanX;
                float hr = left[0] * (1f - u) + right[0] * u;
                float hg = left[1] * (1f - u) + right[1] * u;
                float hb = left[2] * (1f - u) + right[2] * u;
                float ha = left[3] * (1f - u) + right[3] * u;
                int xt = Math.min(w - 1, Math.max(0, x + Math.round(21.0f * t * sx)));
                int xb = Math.min(w - 1, Math.max(0, x - Math.round(21.0f * (1f - t) * sx)));
                int vtPx = pixels[topRow + xt];
                int vbPx = pixels[botRow + xb];
                float vtr = Color.red(vtPx), vtg = Color.green(vtPx), vtb = Color.blue(vtPx), vta = Color.alpha(vtPx);
                float vbr = Color.red(vbPx), vbg = Color.green(vbPx), vbb = Color.blue(vbPx), vba = Color.alpha(vbPx);
                if (vba > right[3] + 25f || vbr > right[0] + 25f) {
                    vbr = right[0];
                    vbg = right[1];
                    vbb = right[2];
                    vba = right[3];
                }
                float vr = vtr * (1f - t) + vbr * t;
                float vg = vtg * (1f - t) + vbg * t;
                float vb = vtb * (1f - t) + vbb * t;
                float va = vta * (1f - t) + vba * t;
                float tr = hr * (1f - vw) + vr * vw;
                float tg = hg * (1f - vw) + vg * vw;
                float tb = hb * (1f - vw) + vb * vw;
                float ta = ha * (1f - vw) + va * vw;
                int edge = Math.min(Math.min(x - xL, xR - x), Math.min(y - yTop, yBot - y));
                if (edge == 0) {
                    int orig = pixels[rowOff + x];
                    tr = Color.red(orig) * 0.3f + tr * 0.7f;
                    tg = Color.green(orig) * 0.3f + tg * 0.7f;
                    tb = Color.blue(orig) * 0.3f + tb * 0.7f;
                    ta = Color.alpha(orig) * 0.3f + ta * 0.7f;
                }
                pixels[rowOff + x] = Color.argb(
                        clampByte(ta), clampByte(tr), clampByte(tg), clampByte(tb));
            }
        }
        copy.setPixels(pixels, 0, w, 0, 0, w, h);
        return copy;
    }

    private static float[] sampleHorizontalMean(int[] pixels, int w, int y, int x0, int x1) {
        int start = Math.max(0, x0);
        int end = Math.min(w - 1, x1);
        float r = 0f, g = 0f, b = 0f, a = 0f;
        int count = 0;
        int row = y * w;
        for (int x = start; x <= end; x++) {
            int c = pixels[row + x];
            r += Color.red(c);
            g += Color.green(c);
            b += Color.blue(c);
            a += Color.alpha(c);
            count++;
        }
        if (count == 0) {
            return new float[]{0f, 0f, 0f, 0f};
        }
        return new float[]{r / count, g / count, b / count, a / count};
    }

    private static int clampByte(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    private static final class VioletLayer {
        private final Matrix transform = new Matrix();
        private final RectF position = new RectF();
        private WeakReference<View> root = new WeakReference<>(null);
        private Sprite sprite;
        private float shiftX;
        private float shiftY;

        void update(View image, Bitmap bitmap, Rect bounds) {
            View host = image.getRootView();
            if (!image.isAttachedToWindow() || host.getWidth() <= 0 || host.getHeight() <= 0) {
                return;
            }
            if (root.get() != host || sprite == null || sprite.bitmap() != bitmap) {
                root = new WeakReference<>(host);
                sprite = new Sprite(bitmap, new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight()));
            }
            transform.reset();
            image.transformMatrixToGlobal(transform);
            host.transformMatrixToLocal(transform);
            position.set(bounds);
            transform.mapRect(position);
            if (position.isEmpty()) {
                shiftX = 0f;
                shiftY = 0f;
                return;
            }
            // Theme canvas 1080 × 2640, with this layer centered at (909, 1579) before parallax.
            float neutralX = host.getWidth() * .5f + position.width() * (369f / 2194f);
            float neutralY = host.getHeight() * .5f + position.height() * (259f / 1824f);
            shiftX = (position.centerX() - neutralX) / position.width();
            shiftY = (position.centerY() - neutralY) / position.height();
        }

        Sprite sprite(View view, Canvas canvas) {
            return root.get() == view.getRootView() && sprite != null && !sprite.bitmap().isRecycled()
                    && (sprite.bitmap().getConfig() != Bitmap.Config.HARDWARE || canvas.isHardwareAccelerated())
                    ? sprite : null;
        }

        void offset(View view, Rect bounds, RectF target) {
            if (root.get() == view.getRootView()) {
                float x = Math.max(-.04f, Math.min(.04f, shiftX)) * target.width();
                float y = Math.max(-.04f, Math.min(.04f, shiftY)) * target.height();
                target.offset(Math.max(bounds.left - target.left, Math.min(bounds.right - target.right, x)), y);
            }
        }
    }

    private static boolean isChargingAssetPath(String path) {
        return "bc.png".equals(path)
                || path.endsWith("/bc.png")
                || path.endsWith("assets/a4AWfB8W.png")
                || path.endsWith("assets/gGkpAbRW.png")
                || path.contains("assets/203cb_");
    }

    private void findChargingScene(View view, Method parentGroup, Field outerGroup, Method children,
            Method visibility, Class<?> image, Method source) throws ReflectiveOperationException {
        if (scene != null && scene.anchor().get() == view) {
            return;
        }
        Object inner = parentGroup.invoke(view);
        Object outer = inner == null ? null : outerGroup.get(inner);
        if (outer == null || !(children.invoke(outer) instanceof List<?> top)
                || !(children.invoke(inner) instanceof List<?> nested)) {
            return;
        }
        boolean hasScrim = false;
        List<WeakReference<View>> layers = new ArrayList<>();
        for (Object item : top) {
            if (item == inner) {
                for (Object member : nested) {
                    if (member instanceof View layer) {
                        layers.add(new WeakReference<>(layer));
                    }
                }
            } else if (image.isInstance(item) && item instanceof View layer
                    && "bc.png".equals(source.invoke(layer))) {
                layers.add(new WeakReference<>(layer));
                hasScrim = true;
            }
        }
        if (hasScrim && layers.stream().anyMatch(layer -> layer.get() == view)) {
            scene = new ChargingScene(new WeakReference<>(view), new WeakReference<>(outer),
                    List.copyOf(layers), visibility);
        }
    }

    private record ChargingScene(WeakReference<View> anchor, WeakReference<Object> group,
            List<WeakReference<View>> layers, Method visibility) {
        boolean contains(Object view) {
            for (WeakReference<View> layer : layers) {
                if (layer.get() == view) {
                    return true;
                }
            }
            return false;
        }

        void invalidateParents() {
            for (WeakReference<View> layer : layers) {
                View child = layer.get();
                if (child != null) {
                    child.invalidate();
                    if (child.getParent() instanceof View owner) {
                        owner.invalidate();
                    }
                }
            }
        }

        boolean visible() {
            Object holder = group.get();
            View view = anchor.get();
            if (holder == null || view == null || !view.isShown()) {
                return false;
            }
            try {
                return ((Float) visibility.invoke(holder)) > 0f;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                return false;
            }
        }
    }

    private static float screenCenterX(View view, Rect bounds) {
        View root = view.getRootView();
        if (root.getWidth() <= 0 || !view.isAttachedToWindow()) {
            return bounds.exactCenterX();
        }
        Matrix global = new Matrix();
        float[] point = {root.getWidth() * .5f, root.getHeight() * .5f};
        root.transformMatrixToGlobal(global);
        global.mapPoints(point);
        Matrix local = new Matrix();
        view.transformMatrixToLocal(local);
        local.mapPoints(point);
        return point[0] >= bounds.left && point[0] <= bounds.right ? point[0] : bounds.exactCenterX();
    }

    private final class Foreground extends Drawable {
        private final WeakReference<ViewGroup> root;
        private final ChargingScene charging;
        private final Method drawChild;
        private final Matrix transform = new Matrix();
        private boolean attached;
        private boolean failed;

        Foreground(ViewGroup root, ChargingScene charging, Method drawChild) {
            this.root = new WeakReference<>(root);
            this.charging = charging;
            this.drawChild = drawChild;
        }

        boolean matches(ViewGroup root, ChargingScene charging) {
            return this.root.get() == root && this.charging == charging;
        }

        void attach() {
            ViewGroup host = root.get();
            if (foreground == this && host != null && host.isAttachedToWindow()) {
                setBounds(0, 0, host.getWidth(), host.getHeight());
                host.getOverlay().add(this);
                attached = true;
                redrawNativeParents();
                invalidateSelf();
            }
        }

        void remove() {
            ViewGroup host = root.get();
            if (host != null && attached) {
                host.getOverlay().remove(this);
            }
            attached = false;
            redrawNativeParents();
            if (!failed && foreground == this) {
                foreground = null;
            }
        }

        private void redrawNativeParents() {
            for (WeakReference<View> layer : charging.layers()) {
                View child = layer.get();
                if (child != null && child.getParent() instanceof View owner) {
                    owner.invalidate();
                }
            }
        }

        @Override
        public void draw(Canvas canvas) {
            ViewGroup host = root.get();
            if (!attached || failed || host == null || !charging.visible()
                    || isThemeChargingSuppressed() || !customStyleEnabled.getAsBoolean()) {
                if (host != null) {
                    host.post(this::remove);
                }
                return;
            }
            for (WeakReference<View> layer : charging.layers()) {
                View child = layer.get();
                if (child == null || !child.isShown() || !(child.getParent() instanceof ViewGroup owner)) {
                    continue;
                }
                transform.reset();
                owner.transformMatrixToGlobal(transform);
                host.transformMatrixToLocal(transform);
                int save = canvas.save();
                try {
                    canvas.concat(transform);
                    XposedBridge.invokeOriginalMethod(drawChild, owner,
                            new Object[]{canvas, child, SystemClock.uptimeMillis()});
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    failed = true;
                    owner.invalidate();
                    XposedBridge.log(error);
                    break;
                } finally {
                    canvas.restoreToCount(save);
                }
            }
            if (!failed) {
                host.postOnAnimation(this::invalidateSelf);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private synchronized Sprite sprite(int variant, boolean showPhone) {
        Sprite[] cache = showPhone ? sprites : noPhoneSprites;
        boolean[] tried = showPhone ? attempted : noPhoneAttempted;
        Context app = context;
        if (app == null || tried[variant]) {
            if (cache[variant] != null || showPhone) {
                return cache[variant];
            }
            return sprite(variant, true);
        }
        tried[variant] = true;
        String assetPath = (showPhone ? "art/" : "art/no-phone/") + ART[variant] + ".png";
        try (InputStream input = app.createPackageContext("io.github.themeenhancer", 0)
                .getAssets().open(assetPath)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input);
            if (bitmap != null && bitmap.hasAlpha()) {
                Rect content = variant == VIOLET ? new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight())
                        : visibleBounds(bitmap);
                if (!content.isEmpty()) {
                    cache[variant] = new Sprite(bitmap, content);
                }
            }
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException error) {
            XposedBridge.log(error);
        }
        if (cache[variant] == null && !showPhone) {
            return sprite(variant, true);
        }
        return cache[variant];
    }

    private static Rect visibleBounds(Bitmap image) {
        Rect bounds = new Rect();
        int width = image.getWidth();
        int[] row = new int[width];
        for (int y = 0; y < image.getHeight(); y++) {
            image.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                if ((row[x] >>> 24) >= 64) {
                    bounds.union(x, y, x + 1, y + 1);
                }
            }
        }
        return bounds;
    }

    private record Sprite(Bitmap bitmap, Rect content) {}

    private static Bitmap makeEffectsMask() {
        // The original theme bakes the figure into each frame. Retain the light above it
        // and the isolated music notes at the sides, with transparent edges around the figure.
        Bitmap mask = Bitmap.createBitmap(352, 340, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(mask);
        canvas.scale((float) mask.getWidth() / FRAME_WIDTH, (float) mask.getHeight() / FRAME_HEIGHT);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 174, 0, 211,
                0xffffffff, 0x00ffffff, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, FRAME_WIDTH, 211, paint);
        noteMask(canvas, paint, 65, 267, 49);
        noteMask(canvas, paint, 464, 255, 44);
        noteMask(canvas, paint, 82, 463, 45);
        return mask;
    }

    private static void noteMask(Canvas canvas, Paint paint, float x, float y, float radius) {
        paint.setShader(new RadialGradient(x, y, radius, new int[]{0xffffffff, 0xffffffff, 0x00ffffff},
                new float[]{0, .58f, 1}, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, radius, paint);
    }
}
