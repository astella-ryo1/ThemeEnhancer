package io.github.notificationglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class DesktopWallpaperArt {
    static final String PACKAGE = "com.heytap.colorfulengine";
    private static final String CTRL = "com.heytap.unified.wallpaper.OplusKeyguardCtrl";
    private static final String CALLBACK = "com.heytap.unified.wallpaper.OplusKeyguardCtrl$IKeyguardCallback";
    private static final String IMAGE_VIEW = "com.zplus.engine.lk_view.ImageElementView";
    private static final Map<String, String> REPLACEMENTS = Map.of(
            "bz_0.png", "wallpaper/portrait-no-phone/bz_0.png",
            "bz_1.png", "wallpaper/portrait-no-phone/bz_1.png",
            "bz_2.png", "wallpaper/portrait-no-phone/bz_2.png",
            "bz_3.jpg", "wallpaper/portrait-no-phone/bz_3.jpg");

    private final Handler main = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Class<?>, Boolean> hookedClasses = new WeakHashMap<>();
    private final WeakHashMap<View, Boolean> views = new WeakHashMap<>();
    private final Map<String, Bitmap> bitmaps = new HashMap<>();
    private final WallpaperEffectRenderer effectRenderer = new WallpaperEffectRenderer();
    private volatile boolean moduleEnabled = true;
    private volatile boolean phoneArt = true;
    private volatile boolean chibiWallpaperEnabled = true;
    private volatile boolean chibiWallpaperFollow;
    private volatile int portraitVariant;
    private volatile int lockVariant = -1;
    private volatile int lastDrawnVariant = -1;
    private volatile boolean wallpaperEffectEnabled = true;
    private volatile int wallpaperEffect = ThemePreferences.WALLPAPER_EFFECT_DEFAULT;
    private volatile int desktopBgMode = SurfaceOptions.DEFAULT;
    private volatile int desktopBgPreset;
    private volatile String desktopBgCustomId = "";
    private volatile int solidColor = 0xffeef2f8;
    private volatile boolean screenOff;
    private boolean observing;

    static void install(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> ctrl = GlassModule.load(loader, CTRL);
        Class<?> callback = GlassModule.load(loader, CALLBACK);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(
                ctrl, "h", Context.class, Bundle.class, boolean.class, callback));
        DesktopWallpaperArt instance = new DesktopWallpaperArt();
        XC_MethodHook.Unhook hook = XposedBridge.hookMethod(
                GlassModule.exact(ctrl, "i", Context.class), new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable() && param.getResult() != null
                                && param.args[0] instanceof Context ctx) {
                            Context app = ctx.getApplicationContext();
                            instance.attach(app != null ? app : ctx,
                                    param.getResult().getClass().getClassLoader());
                        }
                    }
                });
        if (hook == null) {
            throw new IllegalStateException("Could not install desktop live wallpaper hook");
        }
        XposedBridge.log("NotificationGlass: desktop live wallpaper hooks installed");
    }

    private synchronized void attach(Context app, ClassLoader engineLoader) {
        if (!observing) {
            observing = true;
            ContentObserver observer = new ContentObserver(main) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    refreshState(app);
                }
            };
            observe(app, ThemePreferences.phoneArtUri(), observer);
            observe(app, ThemePreferences.chibiWallpaperEnabledUri(), observer);
            observe(app, ThemePreferences.chibiWallpaperFollowUri(), observer);
            observe(app, ThemePreferences.wallpaperEffectEnabledUri(), observer);
            observe(app, ThemePreferences.wallpaperEffectUri(), observer);
            observe(app, ThemePreferences.desktopBgModeUri(), observer);
            observe(app, ThemePreferences.desktopBgPresetUri(), observer);
            observe(app, ThemePreferences.desktopBgCustomIdUri(), observer);
            observe(app, Settings.Global.getUriFor("io.github.notificationglass.dark_theme"), observer);
            observe(app, LockWallpaper.lockVariantSystemUri(), observer);
            observe(app, Settings.Global.getUriFor(LockWallpaper.MIRROR), observer);
            observe(app, Settings.Global.getUriFor(LockWallpaper.PORTRAIT_MIRROR), observer);
            observe(app, ThemePreferences.moduleUri(), observer);
            observe(app, ThemePreferences.scopesUri(), observer);
            observe(app, RenderOptions.uri(), observer);
            screenOff = !isDeviceInteractive(app);
            IntentFilter screenFilter = new IntentFilter();
            screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
            screenFilter.addAction(Intent.ACTION_SCREEN_ON);
            screenFilter.addAction(Intent.ACTION_USER_PRESENT);
            screenFilter.addAction(Intent.ACTION_USER_UNLOCKED);
            try {
                app.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context receiverContext, Intent intent) {
                        String action = intent == null ? null : intent.getAction();
                        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                            if (!screenOff) {
                                screenOff = true;
                                main.post(DesktopWallpaperArt.this::refreshViews);
                            }
                        } else if (Intent.ACTION_SCREEN_ON.equals(action)
                                || Intent.ACTION_USER_PRESENT.equals(action)
                                || Intent.ACTION_USER_UNLOCKED.equals(action)) {
                            if (Intent.ACTION_USER_UNLOCKED.equals(action)
                                    || Intent.ACTION_USER_PRESENT.equals(action)) {
                                refreshState(app);
                            }
                            if (screenOff) {
                                screenOff = false;
                                main.post(DesktopWallpaperArt.this::refreshViews);
                            }
                        }
                    }
                }, screenFilter);
            } catch (RuntimeException ignored) {
                // Best-effort screen power observer for wallpaper effects.
            }
            refreshState(app);
            // Re-sync after boot unlock / ContentProvider readiness so cold-boot desktop
            // background settings are never left unapplied if initial provider open failed.
            main.postDelayed(() -> refreshState(app), 2500L);
            main.postDelayed(() -> refreshState(app), 8000L);
        }
        if (engineLoader == null) {
            return;
        }
        try {
            Class<?> image = Class.forName(IMAGE_VIEW, false, engineLoader);
            if (hookedClasses.containsKey(image)) {
                return;
            }
            Method source = GlassModule.exact(image, "getSrc");
            Method draw = GlassModule.exact(image, "p", Canvas.class, Bitmap.class, Rect.class, Paint.class);
            GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "draw", Canvas.class));
            try {
                GlassModule.deoptimizeIfAvailable(GlassModule.exact(image, "q", Canvas.class));
            } catch (NoSuchMethodException ignored) {
                // Older or trimmed UIEngine builds may omit this helper caller.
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
                    if (WallpaperEffectRenderer.isDesktopSnowPath(path)) {
                        synchronized (views) {
                            views.put(view, Boolean.TRUE);
                        }
                        if (!moduleEnabled) {
                            return;
                        }
                        if (screenOff || !isDeviceInteractive(app)) {
                            param.setResult(null);
                            return;
                        }
                        if (!wallpaperEffectEnabled) {
                            param.setResult(null);
                            return;
                        }
                        int activeLock = lastDrawnVariant >= 0 ? lastDrawnVariant : lockVariant;
                        int effectiveLock = LockWallpaper.effectiveLockVariant(
                                activeLock, portraitVariant, chibiWallpaperEnabled);
                        int effect = WallpaperEffectRenderer.resolveEffect(wallpaperEffect, effectiveLock, portraitVariant);
                        if (effect == WallpaperEffectRenderer.EFFECT_SNOW) {
                            return;
                        }
                        param.setResult(null);
                        if (param.args[0] instanceof Canvas canvas
                                && param.args[2] instanceof Rect bounds) {
                            int paletteVariant = WallpaperEffectRenderer.resolvePaletteVariant(
                                    effectiveLock, portraitVariant);
                            effectRenderer.draw(canvas, bounds, effect, paletteVariant, effectiveLock == 3);
                            view.postInvalidateOnAnimation();
                        }
                        return;
                    }
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    String assetPath = REPLACEMENTS.get(name);
                    if (assetPath == null) {
                        return;
                    }
                    synchronized (views) {
                        views.put(view, Boolean.TRUE);
                    }
                    if (!moduleEnabled) return;

                    int drawnVariant = variantForBackgroundName(name);
                    // Effects follow the engine page even when a fixed desktop background replaces its art.
                    lastDrawnVariant = drawnVariant;
                    if (desktopBgMode == SurfaceOptions.COLOR) {
                        if (param.args[0] instanceof Canvas canvas && param.args[2] instanceof Rect bounds) {
                            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                            fill.setColor(solidColor);
                            canvas.drawRect(bounds, fill);
                            param.setResult(null);
                        }
                        return;
                    }
                    if (desktopBgMode == SurfaceOptions.PRESET) {
                        Bitmap replacement = presetBitmapFor(app, desktopBgPreset, phoneArt);
                        if (replacement != null && !replacement.isRecycled()
                                && param.args[0] instanceof Canvas canvas
                                && param.args[2] instanceof Rect bounds) {
                            Paint drawPaint = param.args[3] instanceof Paint p
                                    ? p : new Paint(Paint.FILTER_BITMAP_FLAG);
                            drawCenterCropped(canvas, replacement, bounds, drawPaint);
                            param.setResult(null);
                        }
                        return;
                    }
                    if (desktopBgMode == SurfaceOptions.CUSTOM) {
                        Bitmap custom = customBitmapFor(app, desktopBgCustomId);
                        if (custom != null && !custom.isRecycled()
                                && param.args[0] instanceof Canvas canvas
                                && param.args[2] instanceof Rect bounds) {
                            Paint drawPaint = param.args[3] instanceof Paint p
                                    ? p : new Paint(Paint.FILTER_BITMAP_FLAG);
                            drawCenterCropped(canvas, custom, bounds, drawPaint);
                            param.setResult(null);
                        }
                        return;
                    }
                    if (drawnVariant == 3 && chibiWallpaperEnabled) {
                        Bitmap replacement = null;
                        if (chibiWallpaperFollow && (portraitVariant == 1 || portraitVariant == 2)) {
                            replacement = chibiBitmapFor(app, portraitVariant, phoneArt);
                        }
                        if ((replacement == null || replacement.isRecycled()) && !phoneArt) {
                            replacement = bitmapFor(app, name, assetPath);
                        }
                        if (replacement != null && !replacement.isRecycled()) {
                            param.args[1] = replacement;
                        }
                        // Keep the engine's original Q image when no substitution is needed.
                        return;
                    }
                    if (desktopBgMode == SurfaceOptions.LOCK) {
                        int effectiveLock = lockVariant >= 0 ? lockVariant : drawnVariant;
                        int target = (effectiveLock == 3 && chibiWallpaperEnabled)
                                ? 3
                                : ((effectiveLock >= 0 && effectiveLock < 3)
                                        ? effectiveLock
                                        : ((portraitVariant >= 0 && portraitVariant < 3) ? portraitVariant : 0));
                        Bitmap replacement = null;
                        if (target == 3) {
                            if (chibiWallpaperFollow && (portraitVariant == 1 || portraitVariant == 2)) {
                                replacement = chibiBitmapFor(app, portraitVariant, phoneArt);
                            }
                            if (replacement == null || replacement.isRecycled()) {
                                replacement = phoneArt
                                        ? archiveBitmapFor(3)
                                        : bitmapFor(app, "bz_3.jpg", REPLACEMENTS.get("bz_3.jpg"));
                            }
                        } else {
                            String targetName = "bz_" + target + ".png";
                            replacement = phoneArt
                                    ? archiveBitmapFor(target)
                                    : bitmapFor(app, targetName, REPLACEMENTS.get(targetName));
                        }
                        if (replacement != null && !replacement.isRecycled()) {
                            if (param.args[0] instanceof Canvas canvas && param.args[2] instanceof Rect bounds) {
                                Paint drawPaint = param.args[3] instanceof Paint p
                                        ? p : new Paint(Paint.FILTER_BITMAP_FLAG);
                                drawCenterCropped(canvas, replacement, bounds, drawPaint);
                                param.setResult(null);
                            } else {
                                param.args[1] = replacement;
                            }
                        }
                        return;
                    }
                    if (drawnVariant == 3) {
                        int target = LockWallpaper.effectiveLockVariant(drawnVariant, portraitVariant, false);
                        String targetName = "bz_" + target + ".png";
                        Bitmap replacement = phoneArt
                                ? archiveBitmapFor(target)
                                : bitmapFor(app, targetName, REPLACEMENTS.get(targetName));
                        if (replacement != null && !replacement.isRecycled()) {
                            param.args[1] = replacement;
                        }
                    } else if (!phoneArt) {
                        Bitmap replacement = bitmapFor(app, name, assetPath);
                        if (replacement != null && !replacement.isRecycled()) {
                            param.args[1] = replacement;
                        }
                    }
                }
            });
            if (handle == null) {
                throw new IllegalStateException("Could not hook desktop ImageElementView draw");
            }
            hookedClasses.put(image, Boolean.TRUE);
            XposedBridge.log("NotificationGlass: attached desktop uiengine image hook");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private static boolean isDeviceInteractive(Context app) {
        if (app == null) {
            return true;
        }
        try {
            PowerManager pm = app.getSystemService(PowerManager.class);
            return pm == null || pm.isInteractive();
        } catch (RuntimeException ignored) {
            return true;
        }
    }

    private static void observe(Context app, Uri uri, ContentObserver observer) {
        try {
            app.getContentResolver().registerContentObserver(uri, false, observer);
        } catch (RuntimeException unavailable) {
            // Initial read still works if observer registration is restricted.
        }
    }

    private synchronized void refreshState(Context app) {
        moduleEnabled = ThemePreferences.isModuleEffective(app)
                && ThemePreferences.packageEnabled(app, RenderOptions.read(app), PACKAGE);
        boolean nextPhoneArt = ThemePreferences.readPhoneArt(app);
        boolean nextChibiEnabled = ThemePreferences.readChibiWallpaperEnabled(app);
        boolean nextChibiFollow = nextChibiEnabled && ThemePreferences.readChibiWallpaperFollow(app);
        int nextPortrait = LockWallpaper.readPortraitVariant(app);
        int nextLock = readLockVariant(app);
        boolean nextEffectEnabled = ThemePreferences.readWallpaperEffectEnabled(app);
        int nextEffect = ThemePreferences.readWallpaperEffect(app);
        int nextDesktopMode = ThemePreferences.readDesktopBgMode(app);
        int nextDesktopPreset = ThemePreferences.readDesktopBgPreset(app);
        String nextDesktopCustomId = ThemePreferences.readDesktopBgCustomId(app);
        if (nextPhoneArt != phoneArt || nextChibiEnabled != chibiWallpaperEnabled
                || nextChibiFollow != chibiWallpaperFollow
                || nextPortrait != portraitVariant
                || nextDesktopMode != desktopBgMode
                || nextDesktopPreset != desktopBgPreset
                || !nextDesktopCustomId.equals(desktopBgCustomId)
                || !moduleEnabled) {
            bitmaps.clear();
        }
        phoneArt = nextPhoneArt;
        chibiWallpaperEnabled = nextChibiEnabled;
        chibiWallpaperFollow = nextChibiFollow;
        portraitVariant = nextPortrait;
        if (nextLock != lockVariant || !moduleEnabled) lastDrawnVariant = -1;
        lockVariant = nextLock;
        wallpaperEffectEnabled = nextEffectEnabled;
        wallpaperEffect = nextEffect;
        desktopBgMode = nextDesktopMode;
        desktopBgPreset = nextDesktopPreset;
        desktopBgCustomId = nextDesktopCustomId;
        solidColor = resolveDesktopSolidColor(app, nextPortrait, nextLock);
        main.post(this::refreshViews);
    }

    private static int readLockVariant(Context app) {
        if (app == null) {
            return -1;
        }
        return LockWallpaper.readLockVariant(app, false);
    }

    private static int variantForBackgroundName(String name) {
        return switch (name) {
            case "bz_0.png" -> 0;
            case "bz_1.png" -> 1;
            case "bz_2.png" -> 2;
            case "bz_3.jpg" -> 3;
            default -> -1;
        };
    }

    private synchronized Bitmap chibiBitmapFor(Context app, int variant, boolean showPhone) {
        String key = "chibi_follow_" + variant + "_" + showPhone;
        Bitmap cached = bitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap built = ChibiWallpaperFollow.build(app, variant, false, showPhone);
        if (built != null) {
            bitmaps.put(key, built);
        }
        return built;
    }

    private synchronized Bitmap presetBitmapFor(Context app, int preset, boolean showPhone) {
        String key = "desktop_preset_" + preset + "_" + showPhone;
        Bitmap cached = bitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap built = CustomWallpaperStore.decodePreset(app, preset, false, showPhone);
        if (built != null) {
            bitmaps.put(key, built);
        }
        return built;
    }

    private synchronized Bitmap customBitmapFor(Context app, String customId) {
        if (customId == null || customId.isEmpty()) {
            return null;
        }
        String key = "desktop_custom_" + customId;
        Bitmap cached = bitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap decoded = CustomWallpaperStore.decodeBitmap(app, customId);
        if (decoded != null) {
            bitmaps.put(key, decoded);
        }
        return decoded;
    }

    private static void drawCenterCropped(Canvas canvas, Bitmap image, Rect destination, Paint drawPaint) {
        int bw = image.getWidth();
        int bh = image.getHeight();
        int dw = destination.width();
        int dh = destination.height();
        if (bw <= 0 || bh <= 0 || dw <= 0 || dh <= 0) {
            return;
        }
        float scale = Math.max(dw / (float) bw, dh / (float) bh);
        int insetX = Math.max(0, (bw - Math.round(dw / scale)) / 2);
        int insetY = Math.max(0, (bh - Math.round(dh / scale)) / 2);
        Rect src = new Rect(insetX, insetY, bw - insetX, bh - insetY);
        canvas.drawBitmap(image, src, destination, drawPaint);
    }

    private static int resolveDesktopSolidColor(Context app, int portraitVar, int lockVar) {
        boolean night = ThemeBackgrounds.systemNight(app.getResources())
                && Boolean.TRUE.equals(ThemePreferences.read(app));
        RenderOptions options = RenderOptions.read(app);
        int scope = ThemePreferences.modificationScopeIndex(PACKAGE);
        int follow = ThemePreferences.readLockFollow(app);
        int colorMode = options.effectiveMode(scope, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        int base;
        if (colorMode == RenderOptions.CUSTOM) {
            base = options.effectiveColor(scope);
        } else {
            int variant = lockVar >= 0 && lockVar < 3 ? lockVar : Math.max(0, Math.min(2, portraitVar));
            base = LockWallpaper.clothesColor(variant, night);
        }
        return LockWallpaper.resolvePageColor(base, night);
    }

    private void refreshViews() {
        synchronized (views) {
            for (View view : views.keySet()) {
                if (view != null) {
                    view.postInvalidateOnAnimation();
                    view.invalidate();
                    if (view.getParent() instanceof View parent) {
                        parent.invalidate();
                    }
                }
            }
        }
    }

    private synchronized Bitmap archiveBitmapFor(int target) {
        if (target < 0 || target >= LockWallpaper.IMAGES.length) {
            return null;
        }
        String key = "archive_" + target;
        Bitmap cached = bitmaps.get(key);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        try (java.util.zip.ZipFile archive = new java.util.zip.ZipFile(LockWallpaper.archive())) {
            java.util.zip.ZipEntry entry = archive.getEntry(LockWallpaper.IMAGES[target]);
            if (entry == null) {
                return null;
            }
            try (InputStream input = archive.getInputStream(entry)) {
                Bitmap decoded = BitmapFactory.decodeStream(input);
                if (decoded != null) {
                    bitmaps.put(key, decoded);
                }
                return decoded;
            }
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            XposedBridge.log(error);
            return null;
        }
    }

    private synchronized Bitmap bitmapFor(Context app, String name, String assetPath) {
        Bitmap cached = bitmaps.get(name);
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        try (InputStream input = GlassModule.openModuleAsset(app, assetPath)) {
            Bitmap decoded = BitmapFactory.decodeStream(input);
            if (decoded != null) {
                bitmaps.put(name, decoded);
            }
            return decoded;
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException | OutOfMemoryError error) {
            XposedBridge.log(error);
            return null;
        }
    }
}
