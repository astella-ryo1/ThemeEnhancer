package io.github.notificationglass;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Main display only. Keep the current wallpaper, shortcuts and unlock engine. */
final class SystemLockStyleBridge {
    private static final int MATERIAL_STATE_VALID = 1;
    private static final int MATERIAL_STATE_INVALID = 4;
    private static final String PRESET_WALLPAPER_FILE = "ng_preset_lock_wallpaper.jpg";
    private static final String[] AOD_SECURE_KEYS = {
            "Setting_AodState",
            "Setting_AodState_Local",
            "Setting_AodClockMode",
            "Setting_AodClockModeFolder",
            "Setting_AodClockModeOriginalType_ONEHZ",
            "Setting_AodClockModeOriginalType_ONEHZ_Id",
            "Setting_AodClockSelectItem",
            "Setting_AodApplyTypeInfo",
            "Setting_AodFileUris",
            "Setting_AodStyleInfo",
            "Setting_AodTypeTitle",
            "Setting_Aod_ShowWallpaper",
            "Origin_Setting_Aod_ShowWallpaper",
            "Setting_Inspiration_Theme_Type",
            "Setting_AodIsGlobalThemeClock",
            "Setting_AodIsCreateGlobalThemeFile",
            "aod_classical_type",
            "aod_clock_style",
            "aod_display_mode",
            "full_screen_aod",
            "panoramic_aod_enable"
    };
    private static final java.util.Set<String> AOD_MASTER_SWITCH_KEYS = java.util.Set.of(
            ThemePreferences.SYSTEM_AOD_SWITCH_KEY,
            ThemePreferences.SYSTEM_AOD_ENABLE_KEY,
            ThemePreferences.SYSTEM_DOZE_ENABLED_KEY
    );
    private static final String[] AOD_SYSTEM_KEYS = {
            "oplus_keyguardstyle_aod_wallpaper_content_height"
    };
    private static final int AOD_MODE_NONE = 0;
    private static final int AOD_MODE_SYSTEM_PANORAMIC = 1;
    private static final int AOD_MODE_OTHER_PANORAMIC = 2;

    private volatile WeakReference<Object> controller = new WeakReference<>(null);
    private volatile Context appContext;
    private volatile LockWallpaper wallpaper;
    private volatile BooleanSupplier bgSyncEnabled;
    private volatile Bitmap presetWallpaper;
    private volatile boolean presetWallpaperLoaded;
    private final Object aodSyncLock = new Object();
    private int appliedAodMode = AOD_MODE_NONE;
    private int appliedAodThemeId = -1;
    private Field files, plugin, instance;
    private Method load, save, record, reload, setStyle, setWallpaperBitmap;
    private Method loadDeepScenery, removeDeepScenery, loadMaterial;
    private Object providerCompanion;
    private Method getDeepSceneryPath, getMaterialPath, getLandMaterialPath;
    private volatile Delivery pending;
    private final LockWidgetBackdrop widgets;
    private final BooleanSupplier moduleEnabled;
    private final ThreadLocal<Boolean> pushingWallpaperBitmap = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private record Delivery(Object plugin, String key, CountDownLatch done, AtomicBoolean cancelled) {}

    SystemLockStyleBridge(LockScreenGlass lockGlass, BooleanSupplier moduleEnabled) {
        this.moduleEnabled = moduleEnabled;
        this.widgets = new LockWidgetBackdrop(lockGlass, moduleEnabled);
    }

    private boolean isModuleEnabled() {
        return moduleEnabled == null || moduleEnabled.getAsBoolean();
    }

    void refreshWidgets() {
        widgets.refresh();
    }

    void attachWallpaper(Context app, LockWallpaper wallpaper, BooleanSupplier bgSyncEnabled) {
        this.appContext = app;
        this.wallpaper = wallpaper;
        this.bgSyncEnabled = bgSyncEnabled;
    }

    private boolean isBgSyncEnabled() {
        BooleanSupplier supplier = bgSyncEnabled;
        return supplier == null || supplier.getAsBoolean();
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> clock = GlassModule.load(loader,
                "com.oplus.systemui.keyguard.clockstyle.KeyguardStyleClockControllerImpl");
        Class<?> util = GlassModule.load(loader, "com.oplus.systemui.util.SettingsStyleDataUtil");
        Class<?> manager = GlassModule.load(loader, "com.android.systemui.settings.UserFileManager");
        files = GlassModule.field(clock, "userFileManagerImpl");
        plugin = GlassModule.field(clock, "keyguardPlugin");
        instance = GlassModule.field(plugin.getType(), "pluginInstance");
        load = GlassModule.exact(util, "loadStyleDataFile", manager, boolean.class);
        save = GlassModule.exact(util, "saveStyleDataFile", Context.class, String.class, manager, boolean.class);
        record = GlassModule.exact(clock, "recordPersonalityData", String.class);
        reload = GlassModule.exact(clock, "loadPluginOnMainThread");
        try {
            loadDeepScenery = GlassModule.exact(clock, "loadDeepSceneryImage", int.class);
            removeDeepScenery = GlassModule.exact(clock, "removeDeepSceneryImageView");
            loadMaterial = GlassModule.exact(clock, "loadMaterialImage");
            Class<?> provider = GlassModule.load(loader,
                    "com.oplus.systemui.keyguard.data.personalise.PersonalityDataProvider");
            providerCompanion = provider.getField("Companion").get(null);
            if (providerCompanion != null) {
                Class<?> companionClass = providerCompanion.getClass();
                getDeepSceneryPath = GlassModule.exact(companionClass, "getDeepSceneryImagePath",
                        Context.class, int.class, int.class);
                getMaterialPath = GlassModule.exact(companionClass, "getMaterialImagePath",
                        Context.class, int.class, int.class);
                getLandMaterialPath = GlassModule.exact(companionClass, "getLandMaterialImagePath",
                        Context.class, int.class, int.class);
            }
        } catch (Throwable optionalError) {
            XposedBridge.log(optionalError);
        }
        GlassModule.addHook(hooks, GlassModule.exact(clock, "onInit"), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) controller = new WeakReference<>(param.thisObject);
            }
        });
        setStyle = GlassModule.exact(plugin.getType(), "setStyleData", String.class);
        GlassModule.addHook(hooks, setStyle,
                new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                        Delivery request = pending;
                        if (request != null && !request.cancelled().get()
                                && param.thisObject == request.plugin() && !param.hasThrowable()
                                && instance.get(param.thisObject) != null
                                && request.key().equals(styleKey((String) param.args[0]))) {
                            request.done().countDown();
                        }
                    }
                });
        try {
            setWallpaperBitmap = GlassModule.exact(plugin.getType(), "setWallpaperBitmap",
                    Bitmap.class, Bundle.class);
            GlassModule.addHook(hooks, setWallpaperBitmap, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isModuleEnabled() || Boolean.TRUE.equals(pushingWallpaperBitmap.get()) || param.args[0] == null) {
                        return;
                    }
                    LockWallpaper wp = wallpaper;
                    if (wp == null || !wp.isThemedLockScreenActive()) {
                        return;
                    }
                    if (isBgSyncEnabled()) {
                        Bitmap synced = wp.clockWallpaperSource();
                        if (synced == null || synced.isRecycled()) {
                            return;
                        }
                        param.args[0] = synced;
                        // KeyguardStyleWidgetsImpl.setWallpaperBitmap returns early without reading
                        // "wallpaperBitmap" whenever "wallpaperBitmapOptionData" is non-null. Preserve
                        // null option calls so bitmap-only deliveries still reach WallpaperBitmapIntent.
                        if (param.args[1] instanceof Bundle original) {
                            param.args[1] = buildWallpaperOptionBundle(original, wp);
                        }
                    } else {
                        Bitmap preset = presetWallpaper(appContext);
                        if (preset == null || preset.isRecycled()) {
                            return;
                        }
                        param.args[0] = preset;
                        if (param.args[1] instanceof Bundle original) {
                            param.args[1] = buildPresetOptionBundle(original, preset);
                        }
                    }
                }
            });
        } catch (Throwable optionalError) {
            XposedBridge.log(optionalError);
        }
        installWallpaperCacheHooks(loader, hooks);
    }

    private void installWallpaperCacheHooks(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
        try {
            Class<?> colorMgr = GlassModule.load(loader,
                    "com.oplus.systemui.keyguard.wallpaper.OplusWallpaperColorManager");
            Method getDisplayCache = GlassModule.exact(colorMgr, "getDisplayCache", int.class);
            GlassModule.addHook(hooks, getDisplayCache, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!isModuleEnabled() || !(param.args[0] instanceof Integer displayId) || displayId != 0) {
                        return;
                    }
                    LockWallpaper wp = wallpaper;
                    if (wp == null || !wp.isThemedLockScreenActive()) {
                        return;
                    }
                    Bitmap target = isBgSyncEnabled()
                            ? wp.clockWallpaperSource()
                            : presetWallpaper(appContext);
                    if (target != null && !target.isRecycled()) {
                        param.setResult(target);
                    }
                }
            });
        } catch (Throwable optionalError) {
            XposedBridge.log(optionalError);
        }
        try {
            widgets.install(loader, hooks);
        } catch (Throwable optionalError) {
            XposedBridge.log(optionalError);
        }
    }

    static String styleKey(String style) {
        try {
            JSONObject data = new JSONObject(style);
            String clock = data.getString("clockStyleConfig");
            String pkg = data.getString("pkg");
            if (pkg.isEmpty() || clock.isEmpty()) return "";
            String identity = new JSONArray().put(pkg).put(new JSONObject(clock).toString())
                    .put(data.optString("widgetStyleConfig")).toString();
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP);
        } catch (Exception invalid) {
            return "";
        }
    }

    private JSONObject read(Object manager) throws Exception {
        String raw = (String) load.invoke(null, manager, false);
        return raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
    }

    int activeId(String themes, int saved, int inUse) {
        try {
            Object clock = controller.get();
            if (clock == null) return -1;
            String key = styleKey(read(files.get(clock)).optString("styleData"));
            if (key.isEmpty()) return -1;
            JSONArray items = new JSONArray(themes);
            int match = -1;
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                if (!key.equals(item.optString("style_key"))) continue;
                int id = item.getInt("id");
                if (id == saved) return id;
                if (match < 0 || id == inUse) match = id;
            }
            return match;
        } catch (Exception error) {
            XposedBridge.log(error);
            return -1;
        }
    }

    // Called on the SystemUI bridge worker. saveStyleDataFile updates the CRC observed by
    // PersonalityDataSettingsObserver. A repeated selection can leave that CRC unchanged.
    void apply(Context context, Bundle preset, boolean engineForeground) throws Exception {
        String selected = preset != null ? preset.getString("style_data") : null;
        Object clock = controller.get();
        String key = styleKey(selected);
        if (clock == null || key.isEmpty()) throw new IllegalStateException("Clock or style unavailable");
        Object manager = files.get(clock);
        JSONObject data = read(manager);
        String previous = data.toString();
        JSONObject style = new JSONObject(selected);
        String current = data.optString("styleData");
        style.put("baseUiStyleConfig", current.isEmpty() ? null : new JSONObject(current).opt("baseUiStyleConfig"));
        data.put("styleData", style.toString());
        data.put("isDefaultConfig", false);
        data.put("lastModifyTime", System.currentTimeMillis());

        AssetBackup deepBackup = null;
        AssetBackup materialBackup = null;
        AssetBackup landMaterialBackup = null;
        Delivery request = null;
        boolean saveSucceeded = false;
        boolean committed = false;
        try {
            boolean wantVerticalDepth = preset.getBoolean("vertical_depth", false);
            boolean wantHorizontalDepth = preset.getBoolean("horizontal_depth", false);
            String aiCoreUri = preset.getString("ai_unit_core_uri");
            boolean depthCopied = false;
            // A preset cutout and its crop matrix describe the preset photo, not the moving theme.
            if (!engineForeground) {
                String deepPath = resolveAssetPath(context, getDeepSceneryPath, "/data/oplus/os/deep_scenery_image0");
                deepBackup = AssetBackup.capture(context, deepPath);
                if (wantVerticalDepth || wantHorizontalDepth) {
                    depthCopied = copyUriToPath(context, aiCoreUri, deepPath);
                    if (depthCopied) {
                        deepBackup.markMutated();
                    }
                }
            }
            if (depthCopied) {
                data.put("deepSceneryState", 1);
                data.put("isVerticalShowDepth", wantVerticalDepth);
                data.put("isHorizontalShowDepth", wantHorizontalDepth);
            } else {
                if (!engineForeground && deepBackup != null) {
                    if (clearAssetFile(deepBackup.targetPath)) {
                        deepBackup.markMutated();
                    }
                }
                data.put("deepSceneryState", 0);
                data.put("isVerticalShowDepth", false);
                data.put("isHorizontalShowDepth", false);
            }

            String stickyUri = preset.getString("sticky_uri");
            String materialPath = resolveAssetPath(context, getMaterialPath, "/data/oplus/os/material_image0");
            materialBackup = AssetBackup.capture(context, materialPath);
            boolean materialCopied = copyUriToPath(context, stickyUri, materialPath);
            if (materialCopied) {
                materialBackup.markMutated();
                data.put("materialState", MATERIAL_STATE_VALID);
            } else {
                if (clearAssetFile(materialPath)) {
                    materialBackup.markMutated();
                }
                data.put("materialState", MATERIAL_STATE_INVALID);
            }

            String landStickyUri = preset.getString("land_sticky_uri");
            boolean landMaterialCopied = false;
            if (landStickyUri != null && !landStickyUri.isEmpty()) {
                String landMaterialPath = resolveAssetPath(context, getLandMaterialPath,
                        "/data/oplus/os/material_image_secondaryDisplay0");
                landMaterialBackup = AssetBackup.capture(context, landMaterialPath);
                landMaterialCopied = copyUriToPath(context, landStickyUri, landMaterialPath);
                if (landMaterialCopied) {
                    landMaterialBackup.markMutated();
                }
            }
            data.put("landMaterialState", landMaterialCopied ? MATERIAL_STATE_VALID : MATERIAL_STATE_INVALID);

            data.put("isBlurOrFiltered", !engineForeground && preset.getBoolean("blur_or_filtered", false));
            String matrix = preset.getString("lock_wallpaper_matrix");
            if (!engineForeground && matrix != null && !matrix.isEmpty()) {
                data.put("lockWallpaperMatrix", matrix);
            }

            request = new Delivery(plugin.get(clock), key, new CountDownLatch(1), new AtomicBoolean(false));
            pending = request;
            if (!Boolean.TRUE.equals(save.invoke(null, context, data.toString(), manager, false))) {
                throw new IllegalStateException("Style file save failed");
            }
            saveSucceeded = true;
            if (!request.done().await(450, TimeUnit.MILLISECONDS)) {
                JSONObject persisted = read(manager);
                String saved = persisted.toString();
                String payload = persisted.optString("styleData");
                if (!key.equals(styleKey(payload))) {
                    throw new IllegalStateException("Style file mismatch");
                }
                Handler main = new Handler(Looper.getMainLooper());
                final Delivery activeRequest = request;
                main.post(() -> {
                    if (pending != activeRequest || activeRequest.cancelled().get()
                            || activeRequest.done().getCount() == 0) {
                        return;
                    }
                    try {
                        record.invoke(clock, saved);
                        reload.invoke(clock);
                        // tryApplyRecord skips a record already marked applied. Re-send only
                        // if the posted plugin reload did not deliver this selection.
                        main.post(() -> {
                            if (pending != activeRequest || activeRequest.cancelled().get()
                                    || activeRequest.done().getCount() == 0) {
                                return;
                            }
                            try {
                                if (instance.get(activeRequest.plugin()) != null) {
                                    setStyle.invoke(activeRequest.plugin(), payload);
                                }
                            } catch (Exception error) {
                                XposedBridge.log(error);
                            }
                        });
                    } catch (Exception error) {
                        XposedBridge.log(error);
                    }
                });
            }
            if (!request.done().await(2, TimeUnit.SECONDS)
                    || !key.equals(styleKey(read(manager).optString("styleData")))) {
                request.cancelled().set(true);
                throw new IllegalStateException("Clock plugin delivery or style readback failed");
            }
            savePresetWallpaper(context, preset);
            refreshVisualLayers(clock, depthCopied, request);
            syncClockWallpaperBitmap();
            committed = true;
        } catch (Exception failure) {
            if (request != null) {
                request.cancelled().set(true);
                if (pending == request) {
                    pending = null;
                }
            }
            try {
                if (!saveSucceeded) {
                    rollbackAssets(deepBackup, materialBackup, landMaterialBackup);
                } else if (!"{}".equals(previous) && data.toString().equals(read(manager).toString())) {
                    // Do not undo a newer system update or leave an unconfirmed selection on disk.
                    if (!Boolean.TRUE.equals(save.invoke(null, context, previous, manager, false))) {
                        XposedBridge.log("NotificationGlass: could not restore previous clock style");
                    }
                    rollbackAssets(deepBackup, materialBackup, landMaterialBackup);
                }
            } catch (Exception rollbackError) {
                XposedBridge.log(rollbackError);
            }
            throw failure;
        } finally {
            if (!committed && request != null) {
                request.cancelled().set(true);
            }
            if (request != null && pending == request) {
                pending = null;
            }
            cleanupAssetBackup(deepBackup);
            cleanupAssetBackup(materialBackup);
            cleanupAssetBackup(landMaterialBackup);
        }
    }

    // Adaptive clock/widget colors are pushed in-place via syncClockWallpaperBitmap().
    // Saving styleData to disk here triggers PersonalityDataSettingsObserver to tear down
    // and reload the entire clock + widget plugin on every wallpaper switch/tap.
    void onLockWallpaperChanged(Context context, int accentColor) {
        // Intentionally no-op: avoid plugin reload storms while keeping live bitmap/color sync.
    }

    void syncClockWallpaperBitmap() {
        if (!isModuleEnabled()) {
            return;
        }
        Object clock = controller.get();
        LockWallpaper wp = wallpaper;
        Method deliver = setWallpaperBitmap;
        if (wp == null) return;
        boolean sync = isBgSyncEnabled();
        Bitmap target;
        if (sync) {
            wp.prepareClockWallpaper();
            target = wp.clockWallpaperSource();
        } else {
            target = presetWallpaper(appContext);
        }
        Bitmap delivered = target;
        new Handler(Looper.getMainLooper()).post(() -> {
            if (wp != wallpaper) return;
            if (sync && delivered != wp.clockWallpaperSource()) return;
            widgets.refresh();
            if (clock == null || clock != controller.get() || deliver == null
                    || delivered == null || delivered.isRecycled()) return;
            Bundle option = sync
                    ? buildWallpaperOptionBundle(null, wp)
                    : buildPresetOptionBundle(null, delivered);
            try {
                Object pluginObj = plugin.get(clock);
                if (pluginObj == null || instance.get(pluginObj) == null) {
                    return;
                }
                pushingWallpaperBitmap.set(Boolean.TRUE);
                try {
                    deliver.invoke(pluginObj, delivered, option);
                } finally {
                    pushingWallpaperBitmap.set(Boolean.FALSE);
                }
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
        });
    }

    private static Bundle buildPresetOptionBundle(Bundle original, Bitmap bitmap) {
        Bundle out = original != null ? new Bundle(original) : new Bundle();
        int[] stats = sampleBitmapColorStats(bitmap);
        int seed = stats[0];
        boolean isDark = stats[1] != 0;
        int light = blendColor(seed, Color.WHITE, 0.55f);
        int dark = blendColor(seed, Color.BLACK, 0.45f);
        out.putInt("wallpaperColor", light);
        out.putInt("lightWallpaperColor", light);
        out.putInt("darkWallpaperColor", dark);
        out.putInt("colorSeed", seed);
        out.putBoolean("isLiveWallpaper", false);
        if (!out.containsKey("withBlurOption")) {
            out.putBoolean("withBlurOption", false);
        }
        if (!out.containsKey("wallpaperScene")) {
            out.putInt("wallpaperScene", 0);
        }
        out.putBoolean("isWallpaperDark", isDark);
        return out;
    }

    private static int[] sampleBitmapColorStats(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
            return new int[] { 0xFFE6D5B8, 1 };
        }
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int cols = 16;
        int rows = 24;
        long sumR = 0L, sumG = 0L, sumB = 0L;
        long satR = 0L, satG = 0L, satB = 0L, satWeight = 0L;
        int count = 0;
        float[] hsv = new float[3];
        for (int row = 0; row < rows; row++) {
            int y = Math.min(h - 1, (row * h) / rows + h / (rows * 2));
            for (int col = 0; col < cols; col++) {
                int x = Math.min(w - 1, (col * w) / cols + w / (cols * 2));
                int px = bitmap.getPixel(x, y);
                int r = Color.red(px);
                int g = Color.green(px);
                int b = Color.blue(px);
                sumR += r;
                sumG += g;
                sumB += b;
                count++;
                Color.RGBToHSV(r, g, b, hsv);
                if (hsv[1] >= 0.18f && hsv[2] >= 0.20f && hsv[2] <= 0.92f) {
                    int weight = Math.max(1, Math.round(hsv[1] * 10f));
                    satR += (long) r * weight;
                    satG += (long) g * weight;
                    satB += (long) b * weight;
                    satWeight += weight;
                }
            }
        }
        if (count == 0) {
            return new int[] { 0xFFE6D5B8, 1 };
        }
        int avgR = (int) (sumR / count);
        int avgG = (int) (sumG / count);
        int avgB = (int) (sumB / count);
        double luma = (0.299 * avgR + 0.587 * avgG + 0.114 * avgB) / 255.0;
        int seed = satWeight > 0
                ? Color.rgb((int) (satR / satWeight), (int) (satG / satWeight), (int) (satB / satWeight))
                : Color.rgb(avgR, avgG, avgB);
        return new int[] { seed, luma < 0.58 ? 1 : 0 };
    }

    private static Bundle buildWallpaperOptionBundle(Bundle original, LockWallpaper wp) {
        Bundle out = original != null ? new Bundle(original) : new Bundle();
        int variant = wp.bannerArtVariant();
        int seed = wp.accent();
        if (seed <= 0) {
            seed = LockWallpaper.clothesColor(variant >= 0 ? variant : 0);
        }
        int light = blendColor(seed, Color.WHITE, 0.55f);
        int dark = blendColor(seed, Color.BLACK, 0.45f);
        out.putInt("wallpaperColor", light);
        out.putInt("lightWallpaperColor", light);
        out.putInt("darkWallpaperColor", dark);
        out.putInt("colorSeed", seed);
        out.putBoolean("isLiveWallpaper", false);
        if (!out.containsKey("withBlurOption")) {
            out.putBoolean("withBlurOption", false);
        }
        if (!out.containsKey("wallpaperScene")) {
            out.putInt("wallpaperScene", 0);
        }
        out.putBoolean("isWallpaperDark", variant != 3);
        return out;
    }

    private boolean updateAdaptiveColors(JSONObject data, int accentColor) {
        String rawStyle = data.optString("styleData");
        if (rawStyle.isEmpty()) {
            return false;
        }
        try {
            JSONObject style = new JSONObject(rawStyle);
            boolean modified = false;
            int light = blendColor(accentColor, Color.WHITE, 0.55f);
            int dark = blendColor(accentColor, Color.BLACK, 0.45f);
            String rawClock = style.optString("clockStyleConfig");
            if (!rawClock.isEmpty()) {
                JSONObject clockCfg = new JSONObject(rawClock);
                if (clockCfg.has("lightWallpaperColor") || clockCfg.has("darkWallpaperColor")) {
                    clockCfg.put("lightWallpaperColor", light);
                    clockCfg.put("darkWallpaperColor", dark);
                    style.put("clockStyleConfig", clockCfg.toString());
                    modified = true;
                }
            }
            String rawWidget = style.optString("widgetStyleConfig");
            if (!rawWidget.isEmpty()) {
                JSONObject widgetCfg = new JSONObject(rawWidget);
                String rawStyleWidgets = widgetCfg.optString("styleWidgetsConfig");
                if (!rawStyleWidgets.isEmpty()) {
                    JSONObject sw = new JSONObject(rawStyleWidgets);
                    JSONObject wcd = sw.optJSONObject("widgetColorData");
                    if (wcd != null) {
                        wcd.put("wallpaperColor", light);
                        wcd.put("lightWallpaperColor", light);
                        wcd.put("darkWallpaperColor", dark);
                        wcd.put("colorSeed", accentColor);
                        widgetCfg.put("styleWidgetsConfig", sw.toString());
                        style.put("widgetStyleConfig", widgetCfg.toString());
                        modified = true;
                    }
                }
            }
            if (modified) {
                data.put("styleData", style.toString());
            }
            return modified;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static int blendColor(int from, int to, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(from) * inv + Color.red(to) * ratio);
        int g = Math.round(Color.green(from) * inv + Color.green(to) * ratio);
        int b = Math.round(Color.blue(from) * inv + Color.blue(to) * ratio);
        return Color.argb(255, r, g, b);
    }

    private void refreshVisualLayers(Object clock, boolean hasDepth, Delivery request) {
        Handler main = new Handler(Looper.getMainLooper());
        main.post(() -> {
            if (request != null && request.cancelled().get()) {
                return;
            }
            try {
                if (hasDepth) {
                    if (loadDeepScenery != null) {
                        loadDeepScenery.invoke(clock, 0);
                    }
                } else if (removeDeepScenery != null) {
                    removeDeepScenery.invoke(clock);
                }
                if (loadMaterial != null) {
                    loadMaterial.invoke(clock);
                }
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
        });
    }

    private String resolveAssetPath(Context context, Method pathGetter, String fallback) {
        if (providerCompanion != null && pathGetter != null) {
            try {
                Object value = pathGetter.invoke(providerCompanion, context, 0, 0);
                if (value instanceof String path && !path.isEmpty()) {
                    return path;
                }
            } catch (Throwable ignored) {
            }
        }
        return fallback;
    }

    private static boolean copyUriToPath(Context context, String uriString, String targetPath) {
        if (context == null || uriString == null || uriString.isEmpty() || targetPath == null || targetPath.isEmpty()) {
            return false;
        }
        File target = new File(targetPath);
        File parent = target.getParentFile();
        if (parent == null || (!parent.exists() && !parent.mkdirs())) {
            return false;
        }
        File temp = new File(parent, "." + target.getName() + ".ngtmp");
        boolean replaced = false;
        try {
            long copied = 0L;
            try (ParcelFileDescriptor pfd = context.getContentResolver()
                    .openFileDescriptor(Uri.parse(uriString), "r")) {
                if (pfd == null) {
                    return false;
                }
                try (FileInputStream in = new FileInputStream(pfd.getFileDescriptor());
                     FileOutputStream out = new FileOutputStream(temp, false)) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        copied += n;
                    }
                    out.flush();
                    try {
                        out.getFD().sync();
                    } catch (IOException ignored) {
                    }
                }
            }
            if (copied > 0L && temp.isFile() && temp.length() > 0L) {
                replaced = temp.renameTo(target);
            }
            return replaced;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        } finally {
            if (!replaced && temp.exists()) {
                try {
                    temp.delete();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean clearAssetFile(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        try {
            File file = new File(path);
            if (file.exists()) {
                return file.delete();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void rollbackAssets(AssetBackup... backups) {
        if (backups == null) {
            return;
        }
        for (AssetBackup backup : backups) {
            if (backup != null) {
                backup.restore();
            }
        }
    }

    private static void cleanupAssetBackup(AssetBackup backup) {
        if (backup != null) {
            backup.cleanup();
        }
    }

    private static boolean copyFileContents(File source, File dest) {
        boolean ok = false;
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest, false)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
            try {
                out.getFD().sync();
            } catch (IOException ignored) {
            }
            ok = true;
        } catch (Throwable ignored) {
            ok = false;
            return false;
        } finally {
            if (!ok && dest.exists()) {
                try {
                    dest.delete();
                } catch (Throwable ignored) {
                }
            }
        }
        return dest.isFile();
    }

    private static boolean copyFileAtomically(File source, File target) {
        File parent = target.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            return false;
        }
        File temp = new File(parent, "." + target.getName() + ".ngtmp");
        boolean replaced = false;
        try {
            if (!copyFileContents(source, temp)) {
                return false;
            }
            replaced = temp.renameTo(target);
            return replaced;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (!replaced && temp.exists()) {
                try {
                    temp.delete();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static final class AssetBackup {
        final String targetPath;
        private final File target;
        private final boolean captured;
        private final boolean existed;
        private File backupFile;
        private final boolean sameDir;
        private boolean mutated;

        private AssetBackup(String targetPath, File target, boolean captured,
                boolean existed, File backupFile, boolean sameDir) {
            this.targetPath = targetPath;
            this.target = target;
            this.captured = captured;
            this.existed = existed;
            this.backupFile = backupFile;
            this.sameDir = sameDir;
        }

        static AssetBackup capture(Context context, String targetPath) {
            if (targetPath == null || targetPath.isEmpty()) {
                return new AssetBackup(targetPath, null, false, false, null, false);
            }
            File target = new File(targetPath);
            if (!target.exists()) {
                return new AssetBackup(targetPath, target, true, false, null, false);
            }
            if (!target.isFile()) {
                return new AssetBackup(targetPath, target, false, true, null, false);
            }
            String suffix = ".ngbak." + System.nanoTime();
            File parent = target.getParentFile();
            if (parent != null && parent.isDirectory()) {
                File local = new File(parent, "." + target.getName() + suffix);
                if (copyFileContents(target, local)) {
                    return new AssetBackup(targetPath, target, true, true, local, true);
                }
            }
            if (context != null) {
                File cacheDir = context.getCacheDir();
                if (cacheDir != null && (cacheDir.isDirectory() || cacheDir.mkdirs())) {
                    File cached = new File(cacheDir, "." + target.getName() + suffix);
                    if (copyFileContents(target, cached)) {
                        return new AssetBackup(targetPath, target, true, true, cached, false);
                    }
                }
            }
            XposedBridge.log("NotificationGlass: asset backup skipped for " + targetPath
                    + " (insufficient permission or I/O error)");
            return new AssetBackup(targetPath, target, false, true, null, false);
        }

        void markMutated() {
            this.mutated = true;
        }

        void restore() {
            if (!captured || !mutated || target == null) {
                return;
            }
            try {
                if (!existed) {
                    if (target.exists()) {
                        target.delete();
                    }
                    return;
                }
                if (backupFile == null || !backupFile.isFile()) {
                    return;
                }
                if (sameDir && backupFile.renameTo(target)) {
                    backupFile = null;
                    return;
                }
                if (copyFileAtomically(backupFile, target)) {
                    return;
                }
                XposedBridge.log("NotificationGlass: failed to restore asset " + targetPath);
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
        }

        void cleanup() {
            if (backupFile != null) {
                try {
                    if (backupFile.exists()) {
                        backupFile.delete();
                    }
                } catch (Throwable ignored) {
                }
                backupFile = null;
            }
        }
    }

    Bitmap presetWallpaper(Context context) {
        Bitmap current = presetWallpaper;
        if (current != null && !current.isRecycled()) {
            return current;
        }
        if (presetWallpaperLoaded || context == null) {
            return null;
        }
        synchronized (this) {
            current = presetWallpaper;
            if (current != null && !current.isRecycled()) {
                return current;
            }
            if (presetWallpaperLoaded) {
                return null;
            }
            presetWallpaperLoaded = true;
            File file = new File(context.getFilesDir(), PRESET_WALLPAPER_FILE);
            if (file.isFile() && file.canRead()) {
                presetWallpaper = decodePresetFile(file);
            }
            return presetWallpaper;
        }
    }

    private void savePresetWallpaper(Context context, Bundle preset) {
        if (context == null || preset == null) {
            return;
        }
        File target = new File(context.getFilesDir(), PRESET_WALLPAPER_FILE);
        boolean saved = false;
        String uri = preset.getString("preset_wallpaper_uri");
        if (uri != null && !uri.isEmpty()) {
            saved = copyUriToPath(context, uri, target.getAbsolutePath());
        }
        if (!saved) {
            byte[] jpeg = preset.getByteArray("preset_wallpaper_jpeg");
            if (jpeg != null && jpeg.length > 0) {
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(jpeg);
                    out.flush();
                    saved = true;
                } catch (Throwable error) {
                    XposedBridge.log(error);
                }
            }
        }
        synchronized (this) {
            if (saved) {
                presetWallpaper = decodePresetFile(target);
            } else {
                clearAssetFile(target.getAbsolutePath());
                presetWallpaper = null;
            }
            presetWallpaperLoaded = true;
        }
    }

    private static Bitmap decodePresetFile(File file) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sample = 1;
            while (bounds.outWidth / sample > 1440 || bounds.outHeight / sample > 3168) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable error) {
            XposedBridge.log(error);
            return null;
        }
    }

    /**
     * Reversible Panoramic AOD switcher for both System Lockscreen page and other lockscreen pages.
     * Must be called on a background worker thread (never on the UI thread).
     */
    void syncPanoramicAod(Context context, boolean enablePanoramic, boolean onSystemLockPage, int requestedThemeId) {
        if (context == null) {
            return;
        }
        synchronized (aodSyncLock) {
            boolean panoramicApplied = ThemePreferences.readLockPanoramicAodApplied(context);
            boolean legacyApplied = ThemePreferences.readLockCustomAodApplied(context);
            if (!enablePanoramic) {
                if (panoramicApplied) {
                    String backup = ThemePreferences.readLockPanoramicAodBackup(context);
                    if (restoreAodSettings(context, backup)) {
                        ThemePreferences.writeLockPanoramicAodApplied(context, false);
                        ThemePreferences.writeLockPanoramicAodBackup(context, "");
                        appliedAodMode = AOD_MODE_NONE;
                        appliedAodThemeId = -1;
                        XposedBridge.log("NotificationGlass: restored user original AOD settings");
                    }
                } else if (legacyApplied) {
                    String legacyBackup = ThemePreferences.readLockCustomAodBackup(context);
                    if (restoreAodSettings(context, legacyBackup)) {
                        ThemePreferences.writeLockCustomAodApplied(context, false);
                        ThemePreferences.writeLockCustomAodBackup(context, "");
                        appliedAodMode = AOD_MODE_NONE;
                        appliedAodThemeId = -1;
                        XposedBridge.log("NotificationGlass: restored legacy custom AOD backup");
                    }
                }
                if (panoramicApplied && legacyApplied) {
                    ThemePreferences.writeLockCustomAodApplied(context, false);
                    ThemePreferences.writeLockCustomAodBackup(context, "");
                }
                return;
            }

            if (!panoramicApplied) {
                String backup = null;
                if (legacyApplied) {
                    backup = migrateLegacyAodBackup(context, ThemePreferences.readLockCustomAodBackup(context));
                }
                if (backup == null || backup.isEmpty()) {
                    backup = snapshotCurrentAodSettings(context);
                }
                if (backup == null || backup.isEmpty()) {
                    XposedBridge.log("NotificationGlass: panoramic AOD aborted (failed to snapshot current AOD)");
                    return;
                }
                if (!ThemePreferences.writeLockPanoramicAodBackup(context, backup)) {
                    XposedBridge.log("NotificationGlass: panoramic AOD aborted (failed to persist AOD backup)");
                    return;
                }
                if (legacyApplied) {
                    ThemePreferences.writeLockCustomAodApplied(context, false);
                    ThemePreferences.writeLockCustomAodBackup(context, "");
                }
            }

            int desiredMode = onSystemLockPage ? AOD_MODE_SYSTEM_PANORAMIC : AOD_MODE_OTHER_PANORAMIC;
            int themeId = requestedThemeId > 0
                    ? requestedThemeId
                    : ThemePreferences.readSystemLockStyleId(context);
            if (panoramicApplied && appliedAodMode == desiredMode
                    && (!onSystemLockPage || appliedAodThemeId == themeId)
                    && isPanoramicStateActive(context)) {
                return;
            }

            if (onSystemLockPage && themeId > 0) {
                applyPanoramicThemeAodViaProvider(context, themeId);
            }
            if (enforcePanoramicAodSettings(context)) {
                ThemePreferences.writeLockPanoramicAodApplied(context, true);
                appliedAodMode = desiredMode;
                appliedAodThemeId = onSystemLockPage ? themeId : -1;
                XposedBridge.log("NotificationGlass: panoramic AOD active (mode="
                        + (onSystemLockPage ? "system_page" : "other_page")
                        + ", themeId=" + themeId + ")");
            }
        }
    }

    private static String migrateLegacyAodBackup(Context context, String legacyJson) {
        if (legacyJson == null || legacyJson.isEmpty()) {
            return null;
        }
        long token = Binder.clearCallingIdentity();
        try {
            JSONObject root = new JSONObject(legacyJson);
            JSONObject secure = root.optJSONObject("secure");
            if (secure == null) {
                return null;
            }
            ContentResolver cr = context.getContentResolver();
            for (String skip : AOD_MASTER_SWITCH_KEYS) {
                secure.remove(skip);
            }
            for (String key : new String[]{"Setting_AodState", "Setting_AodState_Local"}) {
                if (!secure.has(key)) {
                    String val = Settings.Secure.getString(cr, key);
                    secure.put(key, val != null ? val : JSONObject.NULL);
                }
            }
            return root.toString();
        } catch (Throwable error) {
            XposedBridge.log(error);
            return null;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static boolean isPanoramicStateActive(Context context) {
        long token = Binder.clearCallingIdentity();
        try {
            ContentResolver cr = context.getContentResolver();
            return Settings.Secure.getInt(cr, "Setting_AodState", -1) == 2
                    && Settings.Secure.getInt(cr, "Setting_Aod_ShowWallpaper", -1) == 1;
        } catch (Throwable ignored) {
            return false;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static boolean enforcePanoramicAodSettings(Context context) {
        long token = Binder.clearCallingIdentity();
        try {
            ContentResolver cr = context.getContentResolver();
            Settings.Secure.putInt(cr, "Setting_Aod_ShowWallpaper", 1);
            Settings.Secure.putInt(cr, "Origin_Setting_Aod_ShowWallpaper", 1);
            Settings.Secure.putInt(cr, "Setting_AodState_Local", 2);
            Settings.Secure.putInt(cr, "Setting_AodState", 2);
            return true;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static String snapshotCurrentAodSettings(Context context) {
        long token = Binder.clearCallingIdentity();
        try {
            ContentResolver cr = context.getContentResolver();
            JSONObject root = new JSONObject();
            JSONObject secure = new JSONObject();
            for (String key : AOD_SECURE_KEYS) {
                String val = Settings.Secure.getString(cr, key);
                secure.put(key, val != null ? val : JSONObject.NULL);
            }
            JSONObject system = new JSONObject();
            for (String key : AOD_SYSTEM_KEYS) {
                String val = Settings.System.getString(cr, key);
                system.put(key, val != null ? val : JSONObject.NULL);
            }
            root.put("secure", secure);
            root.put("system", system);
            return root.toString();
        } catch (Throwable error) {
            XposedBridge.log(error);
            return null;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static boolean restoreAodSettings(Context context, String backupJson) {
        if (backupJson == null || backupJson.isEmpty()) {
            return true;
        }
        long token = Binder.clearCallingIdentity();
        try {
            ContentResolver cr = context.getContentResolver();
            JSONObject root = new JSONObject(backupJson);
            JSONObject secure = root.optJSONObject("secure");
            if (secure != null) {
                Iterator<String> keys = secure.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    if (AOD_MASTER_SWITCH_KEYS.contains(key)) {
                        continue;
                    }
                    String val = secure.isNull(key) ? null : secure.optString(key, null);
                    Settings.Secure.putString(cr, key, val);
                }
            }
            JSONObject system = root.optJSONObject("system");
            if (system != null) {
                Iterator<String> keys = system.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    String val = system.isNull(key) ? null : system.optString(key, null);
                    Settings.System.putString(cr, key, val);
                }
            }
            return true;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }

    private static boolean applyPanoramicThemeAodViaProvider(Context context, int themeId) {
        long token = Binder.clearCallingIdentity();
        try {
            Uri uri = Uri.parse("content://" + WallpapersApplyGuard.PROVIDER_AUTHORITY);
            Bundle reply = context.getContentResolver().call(
                    uri, WallpapersApplyGuard.METHOD_APPLY_PANORAMIC_AOD, String.valueOf(themeId), null);
            if (reply != null && reply.getBoolean("applied", false)) {
                return true;
            }
            String err = reply == null ? "null reply" : reply.getString("error", "unknown error");
            XposedBridge.log("NotificationGlass: applyPanoramicThemeAodViaProvider failed for id=" + themeId + ": " + err);
            return false;
        } catch (Throwable error) {
            XposedBridge.log(error);
            return false;
        } finally {
            Binder.restoreCallingIdentity(token);
        }
    }
}
