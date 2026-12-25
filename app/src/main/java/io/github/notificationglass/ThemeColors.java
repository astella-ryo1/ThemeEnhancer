package io.github.notificationglass;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.NinePatchDrawable;
import android.util.TypedValue;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class ThemeColors {
    private static final Set<String> COLORS = Set.of(
            "coui_color_background_top", "coui_color_surface_top", "coui_color_bar",
            "coui_color_container_solid", "coui_color_container_theme",
            "coui_color_container_theme_blue", "coui_color_container_theme_green",
            "coui_color_container_theme_yellow", "coui_color_container_theme_orange",
            "coui_color_container_theme_red",
            "coui_color_container_theme_halftone_blue", "coui_color_container_theme_halftone_green",
            "coui_color_container_theme_halftone_yellow", "coui_color_container_theme_halftone_orange",
            "coui_color_container_theme_halftone_red",
            "coui_color_primary_blue", "coui_color_primary_green", "coui_color_primary_yellow",
            "coui_color_primary_orange", "coui_color_primary_red", "coui_color_primary_purple",
            "coui_color_primary_on_popup_blue", "coui_color_primary_on_popup_green",
            "coui_color_secondary_blue", "coui_color_secondary_green", "coui_color_secondary_yellow",
            "coui_color_secondary_orange", "coui_color_secondary_red", "coui_color_secondary_purple",
            "coui_color_label_theme_blue", "coui_color_label_theme_green",
            "coui_color_label_theme_yellow", "coui_color_label_theme_orange",
            "coui_color_label_theme_red",
            "coui_color_primary_text_blue", "coui_color_primary_text_green",
            "coui_color_primary_text_yellow", "coui_color_primary_text_orange",
            "coui_color_primary_text_red",
            "coui_color_disable_blue", "coui_color_disable_green", "coui_color_disable_yellow",
            "coui_color_disable_orange", "coui_color_disable_red",
            "coui_color_focus_blue", "coui_color_focus_green", "coui_color_focus_yellow",
            "coui_color_focus_orange", "coui_color_focus_red",
            "coui_color_tips", "coui_color_card",
            "coui_color_container1", "coui_color_container2", "coui_color_container3",
            "coui_color_container4", "coui_color_chip_background", "coui_color_chip_background_selected",
            "coui_color_secondary_neutral", "coui_color_press_background",
            "oplus_nav_bar_background", "oplus_navigation_bar_color",
            "coui_navigation_bar_color", "pb_color_dialpad_call_button_bg", "pb_color_bg_recent",
            "status_bar_qs_tile_bg_color_inactive", "status_bar_qs_tile_bg_color_active",
            "status_bar_qs_smalltile_bg_color_active",
            "status_bar_qs_brightness_slider_progress_color",
            "status_bar_qs_brightness_slider_mirror_progress_color",
            "oplus_volume_bar_progress_background",
            "status_qs_device_charging_image_color",
            "qs_sep_highlight_bg_active_color", "qs_sep_highlight_view_active_color",
            "media_panel_bg");
    private static final Set<String> ART = Set.of("coui_toolbar_bg",
            "coui_toolbar_largest_title_bg", "coui_with_card_toolbar_bg", "coui_list_toolbar_bg",
            "coui_list_statusbar_bg", "oplus_toolbar_bg", "common_toolbar_bg", "toolbar_bg");
    private static final Set<String> NATIVE_FAST_SCROLLER = Set.of(
            "coui_fast_scroller_message_background",
            "coui_fast_scroller_slide_bar_background",
            "coui_fast_scroller_union");
    private static final AtomicBoolean FAST_SCROLLER_INSTALLED = new AtomicBoolean();
    private static final float RED = .2126f;
    private static final float GREEN = .7152f;
    private static final float BLUE = .0722f;

    static int accent(LockWallpaper wallpaper) {
        return wallpaper == null ? -1 : wallpaper.accent();
    }

    static boolean isBlue(int color) {
        int red = Color.red(color);
        int green = Color.green(color);
        int blue = Color.blue(color);
        return (blue >= red + 8 && blue >= green)
                || (blue >= Math.min(red, green) + 12 && blue >= green + 8 && blue >= red - 4);
    }

    static int apply(int color, int accent) {
        if (accent < 0 || Color.alpha(color) == 0 || !isBlue(color)) {
            return color;
        }
        float light = luma(color);
        float[] chroma = chroma(accent);
        float strength = Math.max(Color.blue(color) - Color.red(color),
                Color.blue(color) - Color.green(color));
        for (float c : chroma) {
            if (c > 0) {
                strength = Math.min(strength, (255 - light) / c);
            } else if (c < 0) {
                strength = Math.min(strength, -light / c);
            }
        }
        return Color.argb(Color.alpha(color),
                Math.max(0, Math.min(255, Math.round(light + strength * chroma[0]))),
                Math.max(0, Math.min(255, Math.round(light + strength * chroma[1]))),
                Math.max(0, Math.min(255, Math.round(light + strength * chroma[2]))));
    }

    static String apply(String color, int accent) {
        if (accent >= 0 && color != null && color.startsWith("#")) {
            try {
                int original = Color.parseColor(color);
                int tinted = apply(original, accent);
                if (original != tinted) {
                    return String.format(Locale.ROOT, "#%08X", tinted);
                }
            } catch (IllegalArgumentException unrecognized) {
                // The native material parser handles its other formats.
            }
        }
        return color;
    }

    static Paint layerPaint(int accent) {
        Paint paint = new Paint();
        float[] chroma = chroma(accent);
        paint.setColorFilter(new ColorMatrixColorFilter(new float[] {
                RED - chroma[0], GREEN, BLUE + chroma[0], 0, 0,
                RED - chroma[1], GREEN, BLUE + chroma[1], 0, 0,
                RED - chroma[2], GREEN, BLUE + chroma[2], 0, 0,
                0, 0, 0, 1, 0
        }));
        return paint;
    }

    private static float luma(int color) {
        return RED * Color.red(color) + GREEN * Color.green(color) + BLUE * Color.blue(color);
    }

    /**
     * Prevents HSL saturation denominator blow-up on ultra-pale high-lightness pastel accents
     * (e.g. Violet Light #F5E9FD where L=0.953 and channel range is only 20/255) without altering
     * Snow, Aurora, Dark-mode, or vivid custom accents.
     */
    static float effectiveHslSaturation(int accent, float hslSat) {
        int r = Color.red(accent);
        int g = Color.green(accent);
        int b = Color.blue(accent);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int range = max - min;
        float l = (max + min) / 510f;
        if (l > 0.88f && range < 35) {
            float cap = Math.max(0.46f, (range / 255f) * 3.2f);
            if (hslSat > cap) {
                return cap;
            }
        }
        return hslSat;
    }

    /**
     * Recovers Rec.709 perceptual luminance lost when rotating a blue/cyan template pixel into a
     * lower-luminance hue (such as purple/violet where green drops to the minimum channel).
     * Leaves equal-or-brighter hues (Snow, Green, Gold) untouched and caps lightness so white
     * foreground icons retain crisp contrast.
     */
    static float compensateHueLuma(int origR, int origG, int origB, int newRgb, float origL) {
        float origY = (RED * origR + GREEN * origG + BLUE * origB) / 255f;
        float newY = (RED * Color.red(newRgb) + GREEN * Color.green(newRgb) + BLUE * Color.blue(newRgb)) / 255f;
        float deficit = origY - newY;
        if (deficit <= 0.005f) {
            return origL;
        }
        float cap = Math.max(0.91f, origL);
        return Math.min(cap, origL + Math.min(0.095f, deficit * 0.90f));
    }

    static boolean isUltraPalePastel(int accent) {
        int r = Color.red(accent);
        int g = Color.green(accent);
        int b = Color.blue(accent);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return (max + min) / 510f > 0.88f && (max - min) < 35;
    }

    static float resolveTileAccentHue(float accH, boolean ultraPale) {
        return ultraPale && accH >= 260f && accH <= 290f ? (accH + 8f) % 360f : accH;
    }

    static float computeTileHue(float accH, float origH, boolean ultraPale) {
        if (ultraPale) {
            float delta = Math.max(-0.35f, Math.min(1f, (origH - 245f) / 55f));
            return (accH + delta * 12f + 360f) % 360f;
        }
        float delta = Math.max(-1f, Math.min(1f, (origH - 245f) / 55f));
        return (accH + delta * 16f + 360f) % 360f;
    }

    static float computeTileBaseSatScale(float accS, boolean ultraPale) {
        float scale;
        if (accS < 0.12f) {
            scale = (accS / 0.12f) * 0.12f;
        } else if (accS < 0.34f) {
            scale = 0.12f + ((accS - 0.12f) / 0.22f) * 0.36f;
        } else {
            scale = Math.min(1.15f, 0.48f + ((accS - 0.34f) / 0.16f) * 0.57f);
        }
        return ultraPale ? scale * 0.92f : scale;
    }

    static float computeTileLightness(int r, int g, int b, int recolored, float origL, boolean ultraPale) {
        float adjL = compensateHueLuma(r, g, b, recolored, origL);
        if (ultraPale && adjL < 0.91f) {
            adjL = Math.min(0.91f, adjL + (0.91f - adjL) * 0.08f);
        }
        return adjL;
    }

    private static float[] chroma(int accent) {
        int red = Color.red(accent);
        int green = Color.green(accent);
        int blue = Color.blue(accent);
        float middle = luma(accent);
        int max = Math.max(red, Math.max(green, blue));
        int min = Math.min(red, Math.min(green, blue));
        float range = max - min;
        if (range < 1f) {
            return new float[] {0f, 0f, 0f};
        }
        float l = (max + min) / 510f;
        float denom = 1f - Math.abs(2f * l - 1f);
        float hslSat = denom > 1e-4f ? Math.min(1f, (range / 255f) / denom) : 0f;
        float effSat = effectiveHslSaturation(accent, hslSat);
        float satFactor = Math.min(1f, effSat / 0.52f);
        float scale = satFactor / range;
        return new float[] {(red - middle) * scale, (green - middle) * scale, (blue - middle) * scale};
    }

    static void installNativeFastScroller(Supplier<LockWallpaper> wallpaper) {
        if (!FAST_SCROLLER_INSTALLED.compareAndSet(false, true)) {
            return;
        }
        boolean installedAny = false;
        ClassLoader loader = Resources.class.getClassLoader();
        try {
            Class<?> ext = GlassModule.load(loader, "android.content.res.ResourcesImplExt");
            Method overlay = GlassModule.exact(ext, "loadOverlayDrawable", Resources.class, TypedValue.class,
                    int.class);
            GlassModule.addHook(new ArrayList<>(), overlay, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    LockWallpaper follow = wallpaper.get();
                    if (follow == null || !follow.modificationsEnabled()) {
                        return;
                    }
                    Resources resources = (Resources) param.args[0];
                    int id = (int) param.args[2];
                    try {
                        if (NATIVE_FAST_SCROLLER.contains(resources.getResourceEntryName(id))) {
                            param.setResult(null);
                        }
                    } catch (Resources.NotFoundException unrecognized) {
                        // Keep the original asset.
                    }
                }
            });
            installedAny = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        try {
            Class<?> impl = GlassModule.load(loader, "android.content.res.ResourcesImpl");
            Method loadDrawable = ScrimCompat.resolveLoadDrawable(impl);
            if (loadDrawable != null) {
                GlassModule.addHook(new ArrayList<>(), loadDrawable, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || !(param.getResult() instanceof Drawable original)
                                || original instanceof FastScrollerDrawable) {
                            return;
                        }
                        Resources resources = (Resources) param.args[0];
                        int id = (int) param.args[2];
                        try {
                            String entry = resources.getResourceEntryName(id);
                            if (!NATIVE_FAST_SCROLLER.contains(entry)) {
                                return;
                            }
                            boolean union = "coui_fast_scroller_union".equals(entry);
                            boolean night = (resources.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                                    == Configuration.UI_MODE_NIGHT_YES;
                            FastScrollerDrawable styled = new FastScrollerDrawable(original, wallpaper, union, night);
                            LockWallpaper follow = wallpaper.get();
                            if (follow != null) {
                                follow.track(styled);
                            }
                            param.setResult(styled);
                        } catch (Resources.NotFoundException unrecognized) {
                            // Keep the original asset.
                        }
                    }
                });
                installedAny = true;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        if (!installedAny) {
            FAST_SCROLLER_INSTALLED.set(false);
        }
    }

    static void install(String packageName, Supplier<LockWallpaper> wallpaper) {
        installNativeFastScroller(wallpaper);
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            ClassLoader loader = Resources.class.getClassLoader();
            Class<?> impl = GlassModule.load(loader, "android.content.res.ResourcesImpl");
            Class<?> ext = GlassModule.load(loader, "android.content.res.ResourcesImplExt");
            Method fromExt = GlassModule.exact(ext, "getResourcesImpl");
            Method nameOf = GlassModule.exact(impl, "getResourceName", int.class);
            String prefix = packageName + ":color/";
            ThreadLocal<Boolean> tintedByThemeInt = new ThreadLocal<>();
            XC_MethodHook themeIntHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    int accent = accent(wallpaper.get());
                    if (accent < 0 || param.hasThrowable() || !(param.getResult() instanceof Integer color)
                            || !isBlue(color)) {
                        return;
                    }
                    try {
                        Object resources = fromExt.invoke(param.thisObject);
                        String name = (String) nameOf.invoke(resources, param.args[0]);
                        if (name != null && name.startsWith(prefix) && COLORS.contains(name.substring(prefix.length()))) {
                            param.setResult(apply(color, accent));
                            tintedByThemeInt.set(Boolean.TRUE);
                        }
                    } catch (ReflectiveOperationException | RuntimeException unrecognized) {
                        // Keep the native color for an unresolved resource.
                    }
                }
            };
            GlassModule.addHook(hooks, GlassModule.exact(ext, "getThemeInt", int.class, int.class, int.class),
                    themeIntHook);
            try {
                GlassModule.addHook(hooks, GlassModule.exact(ext, "getThemeInt", int.class, int.class), themeIntHook);
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Method getColor = GlassModule.exact(Resources.class, "getColor", int.class, Resources.Theme.class);
                GlassModule.addHook(hooks, getColor, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        tintedByThemeInt.remove();
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        boolean alreadyTinted = Boolean.TRUE.equals(tintedByThemeInt.get());
                        tintedByThemeInt.remove();
                        if (alreadyTinted || param.hasThrowable() || !(param.getResult() instanceof Integer color)
                                || !isBlue(color)) {
                            return;
                        }
                        int accent = accent(wallpaper.get());
                        if (accent < 0) {
                            return;
                        }
                        Resources res = (Resources) param.thisObject;
                        int id = (int) param.args[0];
                        try {
                            if (packageName.equals(res.getResourcePackageName(id))
                                    && COLORS.contains(res.getResourceEntryName(id))) {
                                param.setResult(apply(color, accent));
                            }
                        } catch (Resources.NotFoundException ignored) {
                        }
                    }
                });
            } catch (NoSuchMethodException ignored) {
            }
            Method overlay = GlassModule.exact(ext, "loadOverlayDrawable", Resources.class, TypedValue.class,
                    int.class);
            GlassModule.addHook(hooks, overlay, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    LockWallpaper follow = wallpaper.get();
                    if (follow == null || param.hasThrowable()
                            || !(param.getResult() instanceof Drawable original)
                            || !isBitmap(original)) {
                        return;
                    }
                    Resources resources = (Resources) param.args[0];
                    int id = (int) param.args[2];
                    try {
                        if (packageName.equals(resources.getResourcePackageName(id))
                                && ART.contains(resources.getResourceEntryName(id))) {
                            Drawable tinted = new AccentDrawable(original, follow);
                            follow.track(tinted);
                            param.setResult(tinted);
                        }
                    } catch (Resources.NotFoundException unrecognized) {
                        // Keep the original asset.
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            hooks.forEach(XC_MethodHook.Unhook::unhook);
            XposedBridge.log(unavailable);
        }
    }

    static Runnable watchControls(ClassLoader loader, String packageName) {
        List<Control> controls = new ArrayList<>();
        watchControl(controls, loader, "com.coui.appcompat.toolbar.ToolbarMaterialEffectDelegate",
                "syncBlurAndBackground", "mView");
        watchControl(controls, loader,
                "com.coui.appcompat.bottomfloatingnavigationbar.BaseBottomFloatingMenuView",
                "com.android.mms".equals(packageName) ? "J" : "refreshThemeAppearance", null);
        if (controls.isEmpty()) {
            return () -> {};
        }
        return () -> {
            Set<Resources> cleared = new HashSet<>();
            for (Control control : controls) {
                List<Object> owners;
                synchronized (control.instances()) {
                    owners = new ArrayList<>(control.instances().keySet());
                }
                for (Object owner : owners) {
                    try {
                        View view = (View) (control.view() == null ? owner : control.view().get(owner));
                        if (view == null || !view.isAttachedToWindow()) {
                            continue;
                        }
                        Resources resources = view.getResources();
                        if (cleared.add(resources)) {
                            clearResources(resources);
                        }
                        control.refresh().invoke(owner);
                        view.invalidate();
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                        XposedBridge.log(unavailable);
                    }
                }
            }
        };
    }

    static void clearResourceCaches(Resources resources) {
        if (resources == null) {
            return;
        }
        try {
            clearResources(resources);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private static void clearResources(Resources resources) throws ReflectiveOperationException {
        Method impl = GlassModule.exact(Resources.class, "getImpl");
        Object target = impl.invoke(resources);
        if (target != null) {
            GlassModule.exact(impl.getReturnType(), "clearAllCaches").invoke(target);
        }
    }

    private static void watchControl(List<Control> controls, ClassLoader loader, String className,
            String method, String viewField) {
        try {
            Class<?> type = GlassModule.load(loader, className);
            Field field = viewField == null ? null : GlassModule.field(type, viewField);
            Method refresh = GlassModule.exact(type, method);
            Control control = new Control(refresh, field, new WeakHashMap<>());
            GlassModule.addHook(new ArrayList<>(), refresh, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable()) {
                        synchronized (control.instances()) {
                            control.instances().put(param.thisObject, true);
                        }
                    }
                }
            });
            controls.add(control);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            // This scope may use a different native widget.
        }
    }

    private record Control(Method refresh, Field view, WeakHashMap<Object, Boolean> instances) {}

    private static boolean isBitmap(Drawable drawable) {
        while (drawable instanceof DrawableWrapper wrapper) {
            drawable = wrapper.getDrawable();
        }
        return drawable instanceof BitmapDrawable || drawable instanceof NinePatchDrawable;
    }

    private static final class AccentDrawable extends DrawableWrapper {
        private final LockWallpaper wallpaper;
        private int lastAccent = -1;
        private Paint paint;

        private AccentDrawable(Drawable original, LockWallpaper wallpaper) {
            super(original);
            this.wallpaper = wallpaper;
        }

        @Override
        public void draw(Canvas canvas) {
            int accent = wallpaper.accent();
            if (accent < 0 || getBounds().isEmpty()) {
                super.draw(canvas);
                return;
            }
            if (accent != lastAccent) {
                paint = layerPaint(accent);
                lastAccent = accent;
            }
            var bounds = getBounds();
            int save = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, paint);
            try {
                super.draw(canvas);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }

    private static final class FastScrollerDrawable extends DrawableWrapper {
        private static final Paint UNION_PAINT = new Paint();
        static {
            UNION_PAINT.setColorFilter(new PorterDuffColorFilter(0xE6FFFFFF, PorterDuff.Mode.SRC_IN));
        }

        private final Supplier<LockWallpaper> wallpaper;
        private final boolean union;
        private final boolean night;
        private final Paint paint = new Paint();
        private int lastColor = Integer.MIN_VALUE;

        private FastScrollerDrawable(Drawable original, Supplier<LockWallpaper> wallpaper,
                boolean union, boolean night) {
            super(original);
            this.wallpaper = wallpaper;
            this.union = union;
            this.night = night;
        }

        @Override
        public void draw(Canvas canvas) {
            LockWallpaper follow = wallpaper.get();
            Rect bounds = getBounds();
            if (bounds.isEmpty() || !DarkOverlayAppearance.pageReady(follow, false)) {
                super.draw(canvas);
                return;
            }
            Paint layer = union ? UNION_PAINT : backgroundPaint(follow);
            int save = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, layer);
            try {
                super.draw(canvas);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        private Paint backgroundPaint(LockWallpaper follow) {
            int color = pillColor(follow.surfaceColor());
            if (color != lastColor) {
                float base = night ? 51f : 255f;
                float r = Color.red(color) / base;
                float g = Color.green(color) / base;
                float b = Color.blue(color) / base;
                paint.setColorFilter(new ColorMatrixColorFilter(new float[] {
                        r, 0f, 0f, 0f, 0f,
                        0f, g, 0f, 0f, 0f,
                        0f, 0f, b, 0f, 0f,
                        0f, 0f, 0f, 0.94f, 0f
                }));
                lastColor = color;
            }
            return paint;
        }

        private static int pillColor(int surfaceColor) {
            float[] hsv = new float[3];
            Color.colorToHSV(surfaceColor, hsv);
            if (hsv[1] >= 0.05f) {
                hsv[1] = Math.min(hsv[1], 0.45f);
                hsv[2] = 0.36f;
                return Color.HSVToColor(hsv);
            }
            return 0xFF2E3542;
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }
}
