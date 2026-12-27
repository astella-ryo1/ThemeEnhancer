package io.github.notificationglass;

import android.content.Context;
import android.content.Intent;
import android.content.res.AssetManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.util.Xml;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.TextSwitcher;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class ControlCenterTheme {
    private static final String QS = "com.oplus.systemui.qs.";
    private static final String QS_PLUGIN = "com.oplus.systemui.plugins.qs.";
    private static final String DEVICE_SDK = "com.oplus.deviceplugin.sdk.";
    private static final String DEVICE_CARD = DEVICE_SDK + "ui.view.separatecardview.";
    private static final float DEVICE_SQUARE_CORNER_RATIO = 16f / 62f;
    private static final float DEVICE_RECT_CORNER_RATIO = 19f / 62f;
    private static final String REPOSITORY = QS + "res.data.repository.";
    private static final String RECEIVER = "com.oplusos.systemui.common.receiver.";
    private static final String THEME = "/data/theme/com.android.systemui";
    private static final String THEME_FLAG = "status_bar_qs_icon_bg_drawable_global_theme";
    private static final String ACTIVE_TITLE = "status_bar_qs_highlight_tile_label_color_active_default";
    private static final String ACTIVE_SUBTITLE = "status_bar_qs_highlight_tile_label_second_color_active";
    private static final int STATE_ACTIVE = 2;
    private static final String SQUARE_INACTIVE = "status_square_card_bg_inactive";
    private static final String RECTANGLE_INACTIVE = "status_rectangle_card_bg_inactive";
    private static final List<String> DEVICE_BACKGROUNDS = List.of(
            SQUARE_INACTIVE, RECTANGLE_INACTIVE,
            "status_square_card_bg_active", "status_rectangle_card_bg_active");
    private static final ColorStateList WHITE = ColorStateList.valueOf(Color.WHITE);

    private final Method themeValue;
    private final Method loadDrawable;
    private final Method getDrawable;
    private final Method getDrawableForDensity;
    private final Method getCompatDrawable;
    private final Method getBoolean;
    private final Method configurationChanged;
    private final Method uiModeChanged;
    private final Method qsNightMode;
    private final Method flowValue;
    private final Method qsThemeApplied;
    private final Method qsGradientTheme;
    private Method deviceThemeApplied;
    private final Constructor<?> configurationConstructor;
    private final Method addListener;
    private final Method removeListener;
    private final Class<?> themeReceiver;
    private final Method dispatchTheme;
    private final Method getApkAssets;
    private final Constructor<?> assetBuilder;
    private final Method addApkAssets;
    private final Method buildAssets;
    private Method deviceCardRefresh;
    private final Class<?> tileBaseClass;
    private final Class<?> smallTileClass;
    private final Class<?> largeTileClass;
    private final Method getTileSize;
    private final Method updateTileDrawable;
    private final Method refreshInnerLabels;
    private final Method getTileState;
    private final Method getTileBackdrop;
    private final Method getTileIconBg;
    private final Method smallTileOutlineUpdate;
    private final Method largeTileOutlineUpdate;
    private final Method smallTileCornerRadius;
    private final Method smallTileViewRadius;
    private final Method largeTileCornerRadius;
    private final Method largeTileViewRadius;
    private final Method attachTile;
    private final Method highlightLabelColors;
    private final Constructor<?> labelPair;
    private final Field tileStateValue;
    private final Method initLegacyLabels;
    private final Method refreshLegacyLabels;
    private final LegacyTileLabels legacyLabelFallback;
    private final Field legacyActiveTitle;
    private final Field legacyActiveSubtitle;
    private final DecorationArt decoration;
    private final BooleanSupplier artEnabled;
    private final ThemeBackgrounds backgrounds;
    private final IntConsumer onNightModeChanged;
    private volatile Supplier<LockWallpaper> wallpaperSupplier;
    private ControlCenterMedia media;
    private ControlCenterSliders sliders;
    private volatile Map<Integer, String> themeDrawableNames = Map.of();
    private volatile Resources systemUiResources;
    private final WeakHashMap<View, DecorationArt.Stamp> tileArt = new WeakHashMap<>();
    private final Set<Object> repositories = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private final Set<Object> listeners = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private final Set<View> devicePanels = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> pendingDeviceAttach = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> pendingDeviceLayout = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> pendingBuiltAttach = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> pendingBuiltLayout = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> resizableTiles = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> builtTileTargets = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> largeTiles = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<View> legacyTiles = Collections.newSetFromMap(new WeakHashMap<>());
    private final WeakHashMap<Resources, Resources> stockResources = new WeakHashMap<>();
    private final ThreadLocal<Boolean> loadingStock = new ThreadLocal<>();
    private volatile Set<Integer> themeIds = Set.of();
    private int themeFlag;
    private volatile boolean useStock;
    private boolean viewRefreshPosted;

    ControlCenterTheme(ClassLoader loader, DecorationArt decoration, BooleanSupplier artEnabled,
            ThemeBackgrounds backgrounds, IntConsumer onNightModeChanged) throws ReflectiveOperationException {
        this.decoration = decoration;
        this.artEnabled = artEnabled;
        this.backgrounds = backgrounds;
        this.onNightModeChanged = onNightModeChanged;
        Class<?> impl = GlassModule.load(loader, "android.content.res.ResourcesImpl");
        Class<?> ext = GlassModule.load(loader, "android.content.res.ResourcesImplExt");
        themeValue = GlassModule.exact(ext, "getThemeInt", int.class, int.class, int.class);
        getBoolean = GlassModule.exact(Resources.class, "getBoolean", int.class);
        getDrawable = GlassModule.exact(Resources.class, "getDrawable", int.class, Resources.Theme.class);
        loadDrawable = ScrimCompat.resolveLoadDrawable(impl);
        getDrawableForDensity = GlassModule.exact(Resources.class, "getDrawableForDensity",
                int.class, int.class, Resources.Theme.class);
        getCompatDrawable = GlassModule.exact(GlassModule.load(loader,
                "androidx.appcompat.content.res.AppCompatResources"), "getDrawable", Context.class, int.class);
        Class<?> configuration = GlassModule.load(loader, REPOSITORY + "QSConfigurationRepository");
        configurationConstructor = configuration.getDeclaredConstructor(Context.class,
                GlassModule.load(loader, "com.android.systemui.statusbar.policy.ConfigurationController"));
        configurationChanged = GlassModule.exact(configuration, "onConfigChanged", Configuration.class);
        uiModeChanged = GlassModule.exact(configuration, "onUiModeChanged");
        qsNightMode = GlassModule.exact(configuration, "isNightMode");
        flowValue = GlassModule.exact(qsNightMode.getReturnType(), "getValue");
        Class<?> themeConfiguration = GlassModule.load(loader, REPOSITORY + "QSThemeConfigRepository$Companion");
        qsThemeApplied = GlassModule.exact(themeConfiguration, "isGlobalThemeApplied", Context.class);
        qsGradientTheme = GlassModule.exact(themeConfiguration, "isGradientGlobalTheme", Context.class);
        Class<?> receiver = GlassModule.load(loader, RECEIVER + "AbstractReceiver");
        Class<?> listener = GlassModule.load(loader, RECEIVER + "IReceiverListener");
        themeReceiver = GlassModule.load(loader, RECEIVER + "ThemeReceiver");
        addListener = GlassModule.exact(receiver, "addListener", listener);
        removeListener = GlassModule.exact(receiver, "removeListener", listener);
        dispatchTheme = GlassModule.exact(listener, "onReceive", Context.class, Intent.class);
        Class<?> builder = GlassModule.load(loader, "android.content.res.AssetManager$Builder");
        Class<?> apkAssets = GlassModule.load(loader, "android.content.res.ApkAssets");
        assetBuilder = builder.getDeclaredConstructor();
        getApkAssets = GlassModule.exact(AssetManager.class, "getApkAssets");
        addApkAssets = GlassModule.exact(builder, "addApkAssets", apkAssets);
        buildAssets = GlassModule.exact(builder, "build");
        Class<?> state = GlassModule.load(loader, "com.android.systemui.plugins.qs.QSTile$State");
        tileStateValue = GlassModule.field(state, "state");
        String tiles = QS_PLUGIN + "customize.view.tile.";
        Class<?> tile = GlassModule.load(loader, tiles + "OplusQSResizeableTileView");
        tileBaseClass = tile;
        smallTileClass = GlassModule.load(loader, tiles + "OplusQSResizeableTileViewOneXOne");
        largeTileClass = GlassModule.load(loader, tiles + "OplusQSResizeableTileViewTwoXOne");
        getTileSize = GlassModule.exact(tile, "getTileViewSize");
        updateTileDrawable = GlassModule.exact(
                GlassModule.load(loader, "com.android.systemui.plugins.qs.QSTileView"),
                "onDrawableUpdate", List.class, boolean.class);
        Class<?> labelManager = GlassModule.load(loader, tiles + "OplusQSHighlightTileViewLabelColorManager");
        getTileState = GlassModule.exact(tile, "getTileState");
        getTileBackdrop = GlassModule.exact(tile, "getBg");
        getTileIconBg = findNoArgMethod(tile, "getIconWithBackground");
        smallTileOutlineUpdate = findOneArgMethod(smallTileClass, "onOutlineUpdate", List.class);
        largeTileOutlineUpdate = findOneArgMethod(largeTileClass, "onOutlineUpdate", List.class);
        smallTileCornerRadius = findNoArgMethod(smallTileClass, "getCornerRadius");
        smallTileViewRadius = findNoArgMethod(smallTileClass, "getViewRadius");
        largeTileCornerRadius = findNoArgMethod(largeTileClass, "getCornerRadius");
        largeTileViewRadius = findNoArgMethod(largeTileClass, "getViewRadius");
        attachTile = GlassModule.exact(tile, "onAttachedToWindow");
        refreshInnerLabels = GlassModule.exact(tile, "refreshTileInnerLabelColor", state);
        highlightLabelColors = GlassModule.exact(labelManager, "getColorByTileState", Context.class, state);
        labelPair = highlightLabelColors.getReturnType().getConstructor(Object.class, Object.class);
        Class<?> legacyTile = GlassModule.load(loader, QS + "base.tile.OplusQSHighlightTileView");
        initLegacyLabels = GlassModule.exact(legacyTile, "initLabelColor");
        refreshLegacyLabels = LegacyTileLabels.resolveRefresh(legacyTile);
        legacyLabelFallback = refreshLegacyLabels == null ? LegacyTileLabels.resolveFallback(legacyTile) : null;
        legacyActiveTitle = GlassModule.field(legacyTile, "mColorLabelActive");
        legacyActiveSubtitle = GlassModule.field(legacyTile, "mColorSecondLabelActive");
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
        XC_MethodHook themeSelection = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Resources resources = param.args[0] instanceof Context c ? c.getResources()
                        : param.args[0] instanceof Resources r ? r : systemUiResources;
                if (useStock || useManagedTheme(resources)) {
                    param.setResult(!useStock);
                }
            }
        };
        GlassModule.addHook(hooks, qsThemeApplied, themeSelection);
        installDeviceHook("theme", () -> {
            Method applied = GlassModule.exact(GlassModule.load(loader, DEVICE_SDK + "utils.PlatformUtils"),
                    "isGlobalThemeApplied", Resources.class);
            if (applied.getReturnType() != boolean.class) {
                throw new NoSuchMethodException("Unexpected device theme result type");
            }
            GlassModule.addHook(hooks, applied, themeSelection);
            deviceThemeApplied = applied;
        });
        GlassModule.addHook(hooks, qsGradientTheme, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Resources resources = ((Context) param.args[0]).getResources();
                if (useManagedTheme(resources) && backgrounds.image("status_bar_qs_tile_bg_active",
                        backgrounds.dark(resources)) != null) {
                    param.setResult(false);
                }
            }
        });
        GlassModule.addHook(hooks, getBoolean, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if ((Integer) param.args[0] == themeFlag
                        && (useStock || useManagedTheme((Resources) param.thisObject))
                        && isControlCenterLookup()) {
                    param.setResult(!useStock);
                }
            }
        });
        GlassModule.addHook(hooks, themeValue, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (useStock && (themeIds.contains(param.args[0]) || themeIds.contains(param.args[1]))
                        && isControlCenterLookup()) {
                    param.setResult(null);
                }
            }
        });
        if (loadDrawable != null) {
            GlassModule.addHook(hooks, loadDrawable, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Resources live = (Resources) param.args[0];
                    String themeName = themeDrawableNames.get(param.args[2]);
                    if (replaceThemeDrawable(param, live, themeName)) {
                        return;
                    }
                    if (!useStock || !themeIds.contains(param.args[2])
                            || Boolean.TRUE.equals(loadingStock.get()) || !isControlCenterLookup()) {
                        return;
                    }
                    loadingStock.set(true);
                    try {
                        Resources stock = stockResources(live);
                        Resources.Theme theme = null;
                        if (param.args[4] instanceof Resources.Theme liveTheme) {
                            theme = stock.newTheme();
                            theme.setTo(liveTheme);
                        }
                        Drawable drawable = stock.getDrawableForDensity(
                                (Integer) param.args[2], (Integer) param.args[3], theme);
                        param.setResult(drawable);
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                        XposedBridge.log(error);
                    } finally {
                        loadingStock.remove();
                    }
                }
            });
        }
        XC_MethodHook themedDrawable = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                replaceThemeDrawable(param, (Resources) param.thisObject,
                        themeDrawableNames.get(param.args[0]));
            }
        };
        GlassModule.addHook(hooks, getDrawable, themedDrawable);
        GlassModule.addHook(hooks, getDrawableForDensity, themedDrawable);
        GlassModule.addHook(hooks, getCompatDrawable, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                replaceThemeDrawable(param, ((Context) param.args[0]).getResources(),
                        themeDrawableNames.get(param.args[1]));
            }
        });
        installDeviceHook("card background", () -> {
            Method deviceCardBackground = GlassModule.exact(GlassModule.load(loader, DEVICE_CARD + "d"),
                    "a", String.class);
            if (!Drawable.class.isAssignableFrom(deviceCardBackground.getReturnType())) {
                throw new NoSuchMethodException("Unexpected device card background type");
            }
            GlassModule.addHook(hooks, deviceCardBackground, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Resources resources = systemUiResources;
                    boolean managed = useManagedTheme(resources);
                    if (resources != null && param.args[0] instanceof String name
                            && DEVICE_BACKGROUNDS.contains(name) && (managed || useCornerReshape(resources))) {
                        Drawable drawable = themeBackground(resources, name, managed);
                        if (drawable != null) {
                            param.setResult(drawable);
                        }
                    }
                }
            });
        });
        GlassModule.addHook(hooks, configurationConstructor, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) {
                    repositories.add(param.thisObject);
                }
            }
        });
        GlassModule.addHook(hooks, uiModeChanged, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable()
                        && flowValue.invoke(qsNightMode.invoke(param.thisObject)) instanceof Boolean night) {
                    onNightModeChanged.accept(night
                            ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
                }
            }
        });
        GlassModule.addHook(hooks, addListener, listenerHook(true));
        GlassModule.addHook(hooks, removeListener, listenerHook(false));
        installDeviceAndLabelHooks(loader, hooks);
        installEditModeThemeHooks(loader, hooks);
        List<XC_MethodHook.Unhook> mediaHooks = new ArrayList<>();
        try {
            ControlCenterMedia candidate = new ControlCenterMedia(loader, this::usesTheme,
                    this::useManagedTheme, () -> useStock, artEnabled, backgrounds, decoration,
                    () -> wallpaperSupplier != null ? wallpaperSupplier.get() : null);
            candidate.install(mediaHooks);
            hooks.addAll(mediaHooks);
            media = candidate;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook hook : mediaHooks) {
                hook.unhook();
            }
            XposedBridge.log(error);
        }
        List<XC_MethodHook.Unhook> sliderHooks = new ArrayList<>();
        try {
            ControlCenterSliders candidate = new ControlCenterSliders(loader, this::usesTheme,
                    this::useManagedTheme, artEnabled, backgrounds, decoration,
                    () -> wallpaperSupplier != null ? wallpaperSupplier.get() : null);
            candidate.install(sliderHooks);
            hooks.addAll(sliderHooks);
            sliders = candidate;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook hook : sliderHooks) {
                hook.unhook();
            }
            XposedBridge.log(error);
        }
    }

    void initialize(Resources resources) {
        systemUiResources = resources;
        themeFlag = resources.getIdentifier(THEME_FLAG, "bool", ControlActivity.SYSTEM_UI);
        Map<Integer, String> ids = new HashMap<>();
        List<String> backgrounds = new ArrayList<>(DEVICE_BACKGROUNDS);
        backgrounds.addAll(List.of(ThemeBackgrounds.SLIDER, ThemeBackgrounds.MEDIA_ACTIVE,
                 ThemeBackgrounds.MEDIA_INACTIVE,
                 "status_bar_qs_tile_bg_active", "status_bar_qs_tile_bg_inactive",
                 "status_bar_qs_tile_bg_unavailable", "status_bar_qs_highlighttile_bg_active",
                 "status_bar_qs_highlighttile_bg_inactive"));
        for (String name : backgrounds) {
            int id = resources.getIdentifier(name, "drawable", ControlActivity.SYSTEM_UI);
            if (id != 0) {
                ids.put(id, name);
            }
        }
        themeDrawableNames = Map.copyOf(ids);
    }

    private boolean replaceThemeDrawable(XC_MethodHook.MethodHookParam param, Resources resources, String name) {
        // Resolve both variants before AppCompat can reuse a cached drawable.
        boolean managed = useManagedTheme(resources);
        if (name == null || (!managed && !useCornerReshape(resources))) {
            return false;
        }
        Drawable drawable = themeBackground(resources, name, managed);
        if (drawable == null) {
            return false;
        }
        param.setResult(drawable);
        return true;
    }

    private Drawable themeBackground(Resources resources, String name, boolean managed) {
        boolean night = managed && backgrounds.dark(resources);
        Drawable drawable = managed
                ? backgrounds.tileDrawable(resources, name, night)
                : backgrounds.reshapedNativeDrawable(resources, name, false);
        if (drawable == null && RECTANGLE_INACTIVE.equals(name)) {
            drawable = managed
                    ? backgrounds.tileDrawable(resources, SQUARE_INACTIVE, night)
                    : backgrounds.reshapedNativeDrawable(resources, SQUARE_INACTIVE, false);
        }
        return drawable;
    }

    private interface DeviceHook {
        void install() throws ReflectiveOperationException;
    }

    // Each installer adds a single hook. A missing SDK member must not roll back the QS hooks.
    private static void installDeviceHook(String name, DeviceHook hook) {
        try {
            hook.install();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: optional QS device " + name + " unavailable: " + error);
        }
    }

    record DevicePlugin(Method attach, Method container, Field attached) {
        static DevicePlugin resolve(Class<?> holder) throws ReflectiveOperationException {
            Method attach = GlassModule.exact(holder, "attachPluginViewIfNeeded");
            Method container = GlassModule.exact(holder, "getRealPluginContainer");
            Field attached = GlassModule.field(holder, "isPluginViewAttached");
            if (attached.getType() != boolean.class || !View.class.isAssignableFrom(container.getReturnType())) {
                throw new NoSuchMethodException("Unexpected device plugin container or attachment state");
            }
            return new DevicePlugin(attach, container, attached);
        }
    }

    private void installDeviceAndLabelHooks(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
        installDeviceHook("panel", () -> {
            Class<?> devicePanel = GlassModule.load(loader, QS + "mydevice.MyDevicePanel");
            Constructor<?> devicePanelConstructor = devicePanel.getDeclaredConstructor(Context.class, AttributeSet.class);
            GlassModule.addHook(hooks, devicePanelConstructor, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.thisObject instanceof View panel) {
                        devicePanels.add(panel);
                    }
                }
            });
        });
        installDeviceHook("plugin", () -> {
            DevicePlugin plugin = DevicePlugin.resolve(GlassModule.load(loader,
                    QS_PLUGIN + "customize.view.viewholder.EditablePluginViewHolder"));
            GlassModule.addHook(hooks, plugin.attach(), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (!param.hasThrowable() && plugin.attached().getBoolean(param.thisObject)
                            && plugin.container().invoke(param.thisObject) instanceof View container) {
                        devicePanels.add(container);
                        syncDeviceCardGlow(container);
                    }
                }
            });
        });
        installDeviceHook("card refresh", () -> {
            Method refresh = GlassModule.exact(GlassModule.load(loader, DEVICE_CARD + "d"), "g");
            if (refresh.getReturnType() != void.class || java.lang.reflect.Modifier.isStatic(refresh.getModifiers())) {
                throw new NoSuchMethodException("Unexpected device card refresh signature");
            }
            GlassModule.addHook(hooks, refresh, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.thisObject instanceof View card) {
                        devicePanels.add(card);
                        syncDeviceCardGlow(card);
                    }
                }
            });
            deviceCardRefresh = refresh;
        });
        XC_MethodHook tileDrawableHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable() && param.thisObject instanceof View tile) {
                    if (smallTileClass.isInstance(tile) || largeTileClass.isInstance(tile)) {
                        resizableTiles.add(tile);
                        syncTileLiquidGlass(tile);
                    }
                }
            }
        };
        for (Class<?> cls : new Class<?>[] {tileBaseClass, smallTileClass, largeTileClass}) {
            try {
                Method m = cls.getDeclaredMethod("onDrawableUpdate", List.class, boolean.class);
                m.setAccessible(true);
                GlassModule.addHook(hooks, m, tileDrawableHook);
            } catch (NoSuchMethodException ignored) {
            }
        }
        try {
            Class<?> tileBuilder = GlassModule.load(tileBaseClass.getClassLoader(), QS
                    + "base.res.drawable.StateListTileDrawable$TileTypeConfig$defaultTypeBuilder$2$1");
            Method buildDrawable = GlassModule.exact(tileBuilder, "build", View.class, boolean.class, Integer.class);
            GlassModule.addHook(hooks, buildDrawable, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.args[0] instanceof View target) {
                        builtTileTargets.add(target);
                        syncBuiltTileTarget(target);
                        target.post(() -> syncBuiltTileTarget(target));
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
        GlassModule.addHook(hooks, refreshInnerLabels, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable()) {
                    return;
                }
                View tile = (View) param.thisObject;
                if (smallTileClass.isInstance(tile)) {
                    resizableTiles.add(tile);
                    syncTileLiquidGlass(tile);
                    syncTileIconBadgeTint(tile);
                    return;
                }
                largeTiles.add(tile);
                refreshTileArt(tile, param.args[0]);
                syncLargeTileGlow(tile);
                syncTileLiquidGlass(tile);
                syncTileIconBadgeTint(tile);
            }
        });
        GlassModule.addHook(hooks, highlightLabelColors, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable() || param.args[1] == null
                        || tileStateValue.getInt(param.args[1]) != STATE_ACTIVE) {
                    return;
                }
                Resources live = ((Context) param.args[0]).getResources();
                if (useStock) {
                    ActiveLabels labels = stockLabels(live);
                    if (labels != null) {
                        param.setResult(labelPair.newInstance(labels.title(), labels.subtitle()));
                    }
                } else if (useManagedTheme(live)) {
                    param.setResult(labelPair.newInstance(WHITE, WHITE));
                }
            }
        });
        GlassModule.addHook(hooks, initLegacyLabels, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable()) {
                    return;
                }
                View tile = (View) param.thisObject;
                legacyTiles.add(tile);
                if (useStock) {
                    ActiveLabels labels = stockLabels(tile.getResources());
                    if (labels != null) {
                        legacyActiveTitle.set(tile, labels.title());
                        legacyActiveSubtitle.set(tile, labels.subtitle());
                    }
                } else if (useManagedTheme(tile.getResources())) {
                    legacyActiveTitle.set(tile, WHITE);
                    legacyActiveSubtitle.set(tile, WHITE);
                }
            }
        });
        GlassModule.addHook(hooks, attachTile, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable()) {
                    return;
                }
                View tile = (View) param.thisObject;
                if (smallTileClass.isInstance(tile) || largeTileClass.isInstance(tile)) {
                    resizableTiles.add(tile);
                    applyTileCorner(tile);
                    syncTileLiquidGlass(tile);
                    syncTileIconBadgeTint(tile);
                }
                if (!smallTileClass.isInstance(tile)) {
                    largeTiles.add(tile);
                    refreshTileArt(tile, getTileState.invoke(tile));
                    syncLargeTileGlow(tile);
                    syncTileLiquidGlass(tile);
                    syncTileIconBadgeTint(tile);
                }
            }
        });
        XC_MethodHook tileRadiusHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable() && param.thisObject instanceof View tile
                        && !useStock && artEnabled.getAsBoolean()
                        && backgrounds.cornerRadiusDp() > 0 && usesTheme(tile.getResources())) {
                    float r = tileCornerPx(tile);
                    if (r > 0f) {
                        param.setResult(r);
                    }
                }
            }
        };
        for (Method m : new Method[] {
                smallTileCornerRadius, smallTileViewRadius,
                largeTileCornerRadius, largeTileViewRadius
        }) {
            if (m != null) {
                GlassModule.addHook(hooks, m, tileRadiusHook);
            }
        }
    }

    private void installEditModeThemeHooks(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) {
        try {
            Method setTransitionAlpha = GlassModule.exact(
                    GlassModule.load(loader, QS + "base.res.drawable.TileTransitionDrawable"),
                    "setTransitionAlpha", int.class);
            GlassModule.addHook(hooks, setTransitionAlpha, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!useStock && usesTheme(systemUiResources)
                            && param.args[0] instanceof Integer alpha && alpha != 0) {
                        param.args[0] = 0;
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }

        XC_MethodHook keepThemeEnabled = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(param.args[0]) && !useStock && usesTheme(systemUiResources)) {
                    param.args[0] = false;
                }
            }
        };
        String tiles = QS_PLUGIN + "customize.view.tile.";
        String seek = QS + "base.seek.";
        for (String className : new String[] {
                tiles + "OplusQSIconView",
                tiles + "OplusQSThreeStageIconView",
                tiles + "OplusQSHighlightTileViewLabelColorManager",
                tiles + "OplusQSTileViewLabelColorManager",
                seek + "OplusQsVolumeIconView",
                seek + "ClipBrightnessView"
        }) {
            try {
                Method disableTheme = GlassModule.exact(
                        GlassModule.load(loader, className), "disableTheme", boolean.class);
                GlassModule.addHook(hooks, disableTheme, keepThemeEnabled);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
            }
        }

        try {
            Class<?> sliderLayout = GlassModule.load(loader, QS_PLUGIN + "widget.OplusQsToggleSliderLayout");
            Method setIsEditable = GlassModule.exact(sliderLayout, "setIsEditable", boolean.class);
            Method setEditMode = GlassModule.exact(sliderLayout, "setEditMode", boolean.class);
            GlassModule.addHook(hooks, setIsEditable, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (!useStock && param.thisObject instanceof View view && usesTheme(view.getResources())) {
                        setEditMode.invoke(param.thisObject, param.args[0]);
                        param.setResult(null);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }

        try {
            Method deviceSetEditMode = GlassModule.exact(
                    GlassModule.load(loader, DEVICE_SDK + "utils.PlatformUtils"),
                    "setEditMode", boolean.class);
            GlassModule.addHook(hooks, deviceSetEditMode, keepThemeEnabled);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }

        try {
            Class<?> mediaPanel = GlassModule.load(loader, QS + "media.OplusQsBaseMediaPanelView");
            Method updateColor = GlassModule.exact(mediaPanel, "updateColor");
            Field mediaEditMode = GlassModule.field(mediaPanel, "isEditMode");
            GlassModule.addHook(hooks, updateColor, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (!useStock && param.thisObject instanceof View view && usesTheme(view.getResources())
                            && mediaEditMode.getBoolean(param.thisObject)) {
                        mediaEditMode.setBoolean(param.thisObject, false);
                        param.setObjectExtra("restoreEditMode", Boolean.TRUE);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    if (Boolean.TRUE.equals(param.getObjectExtra("restoreEditMode"))) {
                        mediaEditMode.setBoolean(param.thisObject, true);
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }

        try {
            Method playPauseEditMode = GlassModule.exact(
                    GlassModule.load(loader, QS + "media.OplusQsPlayPauseButton"),
                    "setEditMode", boolean.class);
            GlassModule.addHook(hooks, playPauseEditMode, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (Boolean.TRUE.equals(param.args[0]) && !useStock
                            && param.thisObject instanceof View view && usesTheme(view.getResources())) {
                        param.args[0] = false;
                    }
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    boolean usesTheme(Resources resources) {
        if (!artEnabled.getAsBoolean() || useStock || resources == null) {
            return false;
        }
        if (useManagedTheme(resources)) {
            return true;
        }
        return nativeUsesTheme(resources);
    }

    private boolean nativeUsesTheme(Resources resources) {
        if (resources == null || ThemeBackgrounds.systemNight(resources)) {
            return false;
        }
        if (themeFlag == 0) {
            themeFlag = resources.getIdentifier(THEME_FLAG, "bool", ControlActivity.SYSTEM_UI);
        }
        return themeFlag != 0 && resources.getBoolean(themeFlag);
    }

    private boolean useManagedTheme(Resources resources) {
        return !useStock && artEnabled.getAsBoolean() && resources != null
                && backgrounds.needsManagedTiles(resources);
    }

    private boolean useCornerReshape(Resources resources) {
        return !useStock && artEnabled.getAsBoolean() && resources != null
                && backgrounds.cornerRadiusDp() > 0 && backgrounds.isApplied()
                && !ThemeBackgrounds.systemNight(resources);
    }

    private void refreshTileArt(View tile, Object state) throws ReflectiveOperationException {
        DecorationArt.Stamp stamp = tileArt.get(tile);
        Resources resources = tile.getResources();
        if (state == null || !tile.isAttachedToWindow()
                || !artEnabled.getAsBoolean() || !decoration.enabled() || !usesTheme(resources)) {
            if (stamp != null) {
                stamp.setVisible(false, false);
            }
            return;
        }
        if (stamp == null && getTileBackdrop.invoke(tile) instanceof View backdrop) {
            stamp = DecorationArt.addToBackdrop(backdrop, 148);
            tileArt.put(tile, stamp);
        }
        if (stamp != null) {
            stamp.configure(decoration.tile(tileStateValue.getInt(state) == STATE_ACTIVE),
                    resources.getDisplayMetrics().density, 56, 7, 0, true);
            stamp.setVisible(true, false);
        }
    }

    private XC_MethodHook listenerHook(boolean adding) {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object listener = param.args[0];
                if (!param.hasThrowable() && themeReceiver.isInstance(param.thisObject)
                        && listener != null && isControlCenterClass(listener.getClass().getName())) {
                    if (adding) {
                        listeners.add(listener);
                    } else {
                        listeners.remove(listener);
                    }
                }
            }
        };
    }

    void deoptimizeCallers(ClassLoader loader, Method deopt) throws ReflectiveOperationException {
        Class<?> changeEvent = GlassModule.load(loader, REPOSITORY
                + "QSThemeConfigRepository$themeChangeEvent$1");
        deopt.invoke(null, GlassModule.exact(changeEvent, "invokeSuspend", Object.class));
        Class<?> resources = GlassModule.load(loader, "android.content.res.ResourcesImplExt");
        deopt.invoke(null, GlassModule.exact(resources, "getThemeInt", int.class, int.class));
        deopt.invoke(null, GlassModule.exact(resources, "getValue",
                int.class, TypedValue.class, boolean.class));
        deopt.invoke(null, GlassModule.exact(resources, "getExValue",
                int.class, TypedValue.class, boolean.class));
        deopt.invoke(null, refreshInnerLabels);
        if (refreshLegacyLabels != null) {
            deopt.invoke(null, refreshLegacyLabels);
        }
        deopt.invoke(null, qsThemeApplied);
        if (deviceThemeApplied != null) {
            GlassModule.deoptimizeIfAvailable(deviceThemeApplied);
        }
        Class<?> configCollector = GlassModule.load(loader, REPOSITORY
                + "QSThemeConfigRepository$special$$inlined$map$1$2");
        deopt.invoke(null, GlassModule.exact(configCollector, "emit", Object.class,
                GlassModule.load(loader, "kotlin.coroutines.Continuation")));
        Class<?> tileBuilder = GlassModule.load(loader, QS
                + "base.res.drawable.StateListTileDrawable$TileTypeConfig$defaultTypeBuilder$2$1");
        deopt.invoke(null, GlassModule.exact(tileBuilder, "build", View.class, boolean.class, Integer.class));
    }

    boolean refresh(Context context, boolean stock) {
        if (stock == useStock) {
            try {
                refreshDecorations();
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
                return false;
            }
        }
        if (stock) {
            try {
                Resources live = context.getResources();
                int flag = live.getIdentifier(THEME_FLAG, "bool", ControlActivity.SYSTEM_UI);
                if (flag == 0 || stockResources(live).getBoolean(flag)) {
                    return false;
                }
                themeIds = readThemeIds(live);
                if (!themeIds.contains(flag)) {
                    return false;
                }
                themeFlag = flag;
            } catch (IOException | XmlPullParserException | ReflectiveOperationException
                    | RuntimeException | LinkageError error) {
                XposedBridge.log(error);
                return false;
            }
        }
        useStock = stock;
        try {
            rebind(context);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
            if (stock) {
                useStock = false;
                try {
                    rebind(context);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError restoreError) {
                    XposedBridge.log(restoreError);
                }
            }
            return false;
        }
    }

    void rebind(Context context) throws ReflectiveOperationException {
        // Send updates only to the control center's own configuration and theme consumers.
        List<Object> configurations;
        List<Object> themeListeners;
        synchronized (repositories) {
            configurations = new ArrayList<>(repositories);
        }
        synchronized (listeners) {
            themeListeners = new ArrayList<>(listeners);
        }
        Resources resources = context.getResources();
        ThemeColors.clearResourceCaches(resources);
        Configuration config = new Configuration(resources.getConfiguration());
        int nightFlag = backgrounds.currentNight(resources)
                ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | nightFlag;
        for (Object repository : configurations) {
            configurationChanged.invoke(repository, new Configuration(config));
        }
        for (Object listener : themeListeners) {
            dispatchTheme.invoke(listener, context, new Intent("oplus.intent.action.SKIN_CHANGED"));
        }
        refreshBoundViews();
        if (!viewRefreshPosted) {
            viewRefreshPosted = true;
            // Reapply after the native theme and configuration listeners run on the UI queue.
            context.getMainExecutor().execute(() -> {
                viewRefreshPosted = false;
                try {
                    refreshBoundViews();
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log(error);
                }
            });
        }
    }

    private void refreshBoundViews() throws ReflectiveOperationException {
        for (View panel : List.copyOf(devicePanels)) {
            if (deviceCardRefresh != null && panel.isAttachedToWindow()) {
                try {
                    refreshDeviceCards(panel);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    XposedBridge.log("NotificationGlass: device panel refresh skipped: " + error);
                }
            }
        }
        for (View tile : List.copyOf(resizableTiles)) {
            if (tile.isAttachedToWindow()) {
                // The resource pool can retain an equal builder across a day/night change.
                boolean tileThemed = artEnabled.getAsBoolean()
                        ? usesTheme(tile.getResources()) : nativeUsesTheme(tile.getResources());
                updateTileDrawable.invoke(tile, List.of(getTileSize.invoke(tile)), tileThemed);
                applyTileCorner(tile);
                syncTileIconBadgeTint(tile);
            }
        }
        for (View tile : List.copyOf(largeTiles)) {
            if (tile.isAttachedToWindow()) {
                Object state = getTileState.invoke(tile);
                if (state != null) {
                    refreshInnerLabels.invoke(tile, state);
                }
            }
        }
        for (View tile : List.copyOf(legacyTiles)) {
            if (tile.isAttachedToWindow()) {
                initLegacyLabels.invoke(tile);
                if (refreshLegacyLabels != null) {
                    refreshLegacyLabels.invoke(tile);
                } else if (legacyLabelFallback != null) {
                    legacyLabelFallback.apply(tile, legacyActiveTitle);
                }
            }
        }
        refreshDecorations();
    }

    private void syncTileIconBadgeTint(View tile) {
        if (tile == null || getTileIconBg == null || useStock) {
            return;
        }
        int accent = backgrounds.accentColor();
        if (accent < 0 || !usesTheme(tile.getResources())) {
            return;
        }
        try {
            if (!(getTileIconBg.invoke(tile) instanceof View iconBg)) {
                return;
            }
            ColorStateList tint = iconBg.getBackgroundTintList();
            if (tint != null) {
                int def = tint.getDefaultColor();
                if (Color.alpha(def) >= 48 && ThemeColors.isBlue(def)) {
                    int recolored = ThemeColors.apply(def, accent);
                    if (recolored != def) {
                        iconBg.setBackgroundTintList(ColorStateList.valueOf(recolored));
                    }
                }
            }
            Drawable bg = iconBg.getBackground();
            if (bg != null) {
                recolorPurpleDrawable(bg, accent);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private static void recolorPurpleDrawable(Drawable drawable, int accent) {
        if (drawable == null) {
            return;
        }
        if (drawable instanceof DrawableWrapper wrapper) {
            recolorPurpleDrawable(wrapper.getDrawable(), accent);
            return;
        }
        if (drawable instanceof LayerDrawable layers) {
            for (int i = 0; i < layers.getNumberOfLayers(); i++) {
                recolorPurpleDrawable(layers.getDrawable(i), accent);
            }
            return;
        }
        if (drawable instanceof ColorDrawable cd) {
            int color = cd.getColor();
            if (Color.alpha(color) >= 48 && ThemeColors.isBlue(color)) {
                int recolored = ThemeColors.apply(color, accent);
                if (recolored != color) {
                    cd.mutate();
                    cd.setColor(recolored);
                }
            }
            return;
        }
        if (drawable instanceof GradientDrawable gd) {
            ColorStateList solid = gd.getColor();
            if (solid != null) {
                int color = solid.getDefaultColor();
                if (Color.alpha(color) >= 48 && ThemeColors.isBlue(color)) {
                    int recolored = ThemeColors.apply(color, accent);
                    if (recolored != color) {
                        gd.mutate();
                        gd.setColor(recolored);
                    }
                }
            }
            int[] colors = gd.getColors();
            if (colors != null && colors.length > 0) {
                boolean changed = false;
                int[] next = colors.clone();
                for (int i = 0; i < next.length; i++) {
                    if (Color.alpha(next[i]) >= 48 && ThemeColors.isBlue(next[i])) {
                        int r = ThemeColors.apply(next[i], accent);
                        if (r != next[i]) {
                            next[i] = r;
                            changed = true;
                        }
                    }
                }
                if (changed) {
                    gd.mutate();
                    gd.setColors(next);
                }
            }
        }
    }

    private void applyTileCorner(View tile) throws ReflectiveOperationException {
        if (!smallTileClass.isInstance(tile)) {
            backgrounds.applyCornerOutline(tile);
        }
        if (getTileBackdrop.invoke(tile) instanceof View backdrop) {
            backgrounds.applyCornerOutline(backdrop);
        }
        if (getTileIconBg != null && getTileIconBg.invoke(tile) instanceof View iconBg) {
            backgrounds.applyCornerOutline(iconBg);
        }
        Method outlineUpdate = smallTileClass.isInstance(tile)
                ? smallTileOutlineUpdate
                : (largeTileClass.isInstance(tile) ? largeTileOutlineUpdate : null);
        if (outlineUpdate != null) {
            try {
                outlineUpdate.invoke(tile, List.of(getTileSize.invoke(tile)));
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fallback to ViewOutlineProvider
            }
        }
    }

    private float tileCornerPx(View tile) throws ReflectiveOperationException {
        int dp = backgrounds.cornerRadiusDp();
        if (dp <= 0) {
            return 0f;
        }
        float px = dp * tile.getResources().getDisplayMetrics().density;
        View box = getTileBackdrop.invoke(tile) instanceof View backdrop && backdrop.getWidth() > 0
                ? backdrop : tile;
        int w = box.getWidth();
        int h = box.getHeight();
        return (w > 0 && h > 0) ? Math.min(px, Math.min(w, h) * 0.5f) : px;
    }

    record LegacyTileLabels(Field state, Field label) {
        static LegacyTileLabels resolveFallback(Class<?> tile) {
            try {
                Field state = GlassModule.field(tile, "mState");
                Field label = GlassModule.field(tile, "mLabel");
                if (state.getType() == int.class && (TextSwitcher.class.isAssignableFrom(label.getType())
                        || TextView.class.isAssignableFrom(label.getType()))) {
                    return new LegacyTileLabels(state, label);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }
            return null;
        }

        boolean active(Object tile) throws IllegalAccessException {
            return state.getInt(tile) == 2;
        }

        void apply(View tile, Field title) {
            try {
                if (!active(tile) || !(title.get(tile) instanceof ColorStateList colors)) return;
                Object target = label.get(tile);
                if (target instanceof TextSwitcher switcher) {
                    for (int i = 0; i < switcher.getChildCount(); i++) {
                        if (switcher.getChildAt(i) instanceof TextView text) text.setTextColor(colors);
                    }
                } else if (target instanceof TextView text) {
                    text.setTextColor(colors);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // A vendor label must not interrupt refresh of the other bound tiles.
            }
        }

        static Method resolveRefresh(Class<?> legacyTile) {
            for (Class<?> cur = legacyTile; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
                try {
                    Method m = cur.getDeclaredMethod("updateLabelColor");
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {
                    // continue
                }
            }
            return null;
        }
    }

    private static Method findNoArgMethod(Class<?> type, String name) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // continue
            }
        }
        return null;
    }

    private static Method findOneArgMethod(Class<?> type, String name, Class<?> paramType) {
        for (Class<?> cur = type; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
            try {
                Method m = cur.getDeclaredMethod(name, paramType);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // continue
            }
        }
        return null;
    }

    void setWallpaperSupplier(Supplier<LockWallpaper> supplier) {
        this.wallpaperSupplier = supplier;
    }

    void refreshDecorations() throws ReflectiveOperationException {
        for (View tile : List.copyOf(resizableTiles)) {
            syncTileLiquidGlass(tile);
        }
        for (View target : List.copyOf(builtTileTargets)) {
            syncBuiltTileTarget(target);
        }
        for (View tile : List.copyOf(largeTiles)) {
            refreshTileArt(tile, getTileState.invoke(tile));
            syncLargeTileGlow(tile);
            syncTileLiquidGlass(tile);
        }
        for (View panel : List.copyOf(devicePanels)) {
            syncDeviceCardGlow(panel);
        }
        if (media != null) {
            media.refresh();
        }
        if (sliders != null) {
            sliders.refresh();
        }
    }

    private View findAncestorTile(View view) {
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View parent ? parent : null) {
            if (smallTileClass.isInstance(cur) || largeTileClass.isInstance(cur)) {
                return cur;
            }
        }
        return null;
    }

    private View findAncestorMediaPanel(View view) {
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View parent ? parent : null) {
            String name = cur.getClass().getName();
            if (name.startsWith("com.oplus.systemui.qs.media.") && name.endsWith("MediaPanelView")) {
                return cur;
            }
        }
        return null;
    }

    private View findAncestorDeviceCard(View view) {
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View parent ? parent : null) {
            if (cur.getClass().getName().startsWith(DEVICE_CARD)) {
                return cur;
            }
        }
        return null;
    }

    private boolean isExternallyManagedGlassTarget(View view) {
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View parent ? parent : null) {
            String name = cur.getClass().getName();
            if (name.startsWith("com.oplus.systemui.qs.media.")
                    || name.contains("OplusQsVerticalSeekBar")
                    || name.contains("BrightnessSlider")
                    || name.contains("VolumeSlider")) {
                return true;
            }
        }
        return false;
    }

    private void syncBuiltTileTarget(View target) {
        if (target == null) {
            return;
        }
        View mediaPanel = findAncestorMediaPanel(target);
        if (mediaPanel != null) {
            if (media != null) {
                media.syncPanel(mediaPanel);
            }
            return;
        }
        if (isExternallyManagedGlassTarget(target)) {
            return;
        }
        View deviceCard = findAncestorDeviceCard(target);
        if (deviceCard != null) {
            devicePanels.add(deviceCard);
            if (target != deviceCard) {
                backgrounds.syncTileLiquidGlass(target, false, 0f, null, useStock, 0f);
            }
            syncDeviceCardGlow(deviceCard);
            return;
        }
        if (!target.isAttachedToWindow()) {
            if (pendingBuiltAttach.add(target)) {
                target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override
                    public void onViewAttachedToWindow(View v) {
                        pendingBuiltAttach.remove(v);
                        v.removeOnAttachStateChangeListener(this);
                        syncBuiltTileTarget(v);
                    }

                    @Override
                    public void onViewDetachedFromWindow(View v) {
                    }
                });
            }
            return;
        }
        // If this built target lives inside a tracked small/large tile, delegate directly to
        // syncTileLiquidGlass so both paths choose the exact same target view, corner radius,
        // and circular insetRatio — preventing competing TileLiquidGlassDrawable layers on
        // sibling/parent views (e.g. bg vs iconWithBackground) or w==0/h==0 square misdetection.
        View ownerTile = findAncestorTile(target);
        if (ownerTile != null) {
            try {
                View chosen = tileGlassTarget(ownerTile);
                if (chosen != null && chosen != target) {
                    backgrounds.syncTileLiquidGlass(target, false, 0f, null, useStock, 0f);
                }
                syncTileLiquidGlass(ownerTile);
                return;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        float density = target.getResources().getDisplayMetrics().density;
        int w = target.getWidth();
        int h = target.getHeight();
        if (w <= 0 || h <= 0) {
            ViewGroup.LayoutParams lp = target.getLayoutParams();
            if (lp != null && lp.width > 0 && lp.height > 0) {
                w = lp.width;
                h = lp.height;
            } else {
                w = target.getMeasuredWidth();
                h = target.getMeasuredHeight();
            }
        }
        int unifiedDp = backgrounds.cornerRadiusDp();
        boolean hasSize = w > 0 && h > 0;
        boolean isSquare = hasSize
                ? Math.abs(w - h) <= Math.max(w, h) * 0.15f
                : true;
        boolean isSmallCircle = isSquare && (!hasSize || Math.min(w, h) < Math.round(110f * density));
        float cornerPx;
        if (unifiedDp > 0) {
            float px = unifiedDp * density;
            cornerPx = hasSize ? Math.min(px, Math.min(w, h) * 0.5f) : px;
        } else if (isSmallCircle) {
            cornerPx = 0f;
        } else {
            cornerPx = 22f * density;
        }
        LockWallpaper follow = wallpaperSupplier != null ? wallpaperSupplier.get() : null;
        float fallbackInset = (isSmallCircle && deviceCard == null) ? 0.048f : 0f;
        backgrounds.syncTileLiquidGlass(target,
                artEnabled.getAsBoolean() && usesTheme(target.getResources()), cornerPx, follow, useStock,
                fallbackInset);
        if (!hasSize && pendingBuiltLayout.add(target)) {
            target.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                        int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (right > left && bottom > top) {
                        pendingBuiltLayout.remove(v);
                        v.removeOnLayoutChangeListener(this);
                        syncBuiltTileTarget(v);
                    }
                }
            });
        }
    }

    private View tileGlassTarget(View tile) throws ReflectiveOperationException {
        View backdrop = getTileBackdrop.invoke(tile) instanceof View v ? v : null;
        View iconBg = getTileIconBg != null && getTileIconBg.invoke(tile) instanceof View v ? v : null;
        if (smallTileClass.isInstance(tile)) {
            if (iconBg != null && iconBg.getVisibility() == View.VISIBLE
                    && (backdrop == null || backdrop == iconBg
                            || backdrop.getVisibility() != View.VISIBLE
                            || backdrop.getBackground() == null
                            || (iconBg.getBackground() != null && backdrop.getHeight() > iconBg.getHeight() * 1.15f))) {
                return iconBg;
            }
            if (backdrop != null && backdrop.getVisibility() == View.VISIBLE) {
                return backdrop;
            }
            return iconBg != null ? iconBg : tile;
        }
        return backdrop != null ? backdrop : (iconBg != null ? iconBg : tile);
    }

    private void syncTileLiquidGlass(View tile) throws ReflectiveOperationException {
        if (tile == null) {
            return;
        }
        View backdrop = getTileBackdrop.invoke(tile) instanceof View v ? v : null;
        View iconBg = getTileIconBg != null && getTileIconBg.invoke(tile) instanceof View v ? v : null;
        View target = tileGlassTarget(tile);
        // Ensure any non-selected candidate view on the same tile does not keep a stale glass wrapper.
        if (backdrop != null && backdrop != target) {
            backgrounds.syncTileLiquidGlass(backdrop, false, 0f, null, useStock, 0f);
        }
        if (iconBg != null && iconBg != target) {
            backgrounds.syncTileLiquidGlass(iconBg, false, 0f, null, useStock, 0f);
        }
        if (tile != target) {
            backgrounds.syncTileLiquidGlass(tile, false, 0f, null, useStock, 0f);
        }
        float explicitCornerPx;
        float fallbackCornerPx;
        boolean autoMeasure;
        float insetRatio;
        if (smallTileClass.isInstance(tile)) {
            explicitCornerPx = effectiveSmallTileCornerPx(tile, target);
            fallbackCornerPx = 0f;
            autoMeasure = false;
            insetRatio = 0.048f;
        } else {
            float unified = tileCornerPx(tile);
            if (unified > 0f) {
                explicitCornerPx = unified;
                fallbackCornerPx = unified;
                autoMeasure = false;
            } else {
                explicitCornerPx = 0f;
                fallbackCornerPx = nativeLargeTileCornerPx(tile);
                autoMeasure = true;
            }
            insetRatio = 0f;
        }
        LockWallpaper follow = wallpaperSupplier != null ? wallpaperSupplier.get() : null;
        backgrounds.syncTileLiquidGlass(target,
                artEnabled.getAsBoolean() && usesTheme(tile.getResources()),
                explicitCornerPx, fallbackCornerPx, autoMeasure, follow, useStock, insetRatio, null);
    }

    private float effectiveSmallTileCornerPx(View tile, View target) throws ReflectiveOperationException {
        float unified = tileCornerPx(tile);
        if (unified > 0f) {
            return unified;
        }
        // Return 0f when using native circular 1x1 shape so TileLiquidGlassDrawable always computes
        // exact circle radius (min(glassBounds.w, glassBounds.h) * 0.5f) after inset and layout changes.
        if (smallTileCornerRadius != null && smallTileClass.isInstance(tile)) {
            try {
                if (smallTileCornerRadius.invoke(tile) instanceof Number radius && radius.floatValue() > 0f) {
                    int w = target.getWidth();
                    int h = target.getHeight();
                    if (w > 0 && h > 0 && radius.floatValue() < Math.min(w, h) * 0.44f) {
                        return radius.floatValue();
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        return 0f;
    }

    private void syncLargeTileGlow(View tile) throws ReflectiveOperationException {
        View target = getTileBackdrop.invoke(tile) instanceof View backdrop ? backdrop : tile;
        float unified = tileCornerPx(tile);
        boolean show = artEnabled.getAsBoolean() && usesTheme(tile.getResources());
        if (unified > 0f) {
            backgrounds.syncTileGlow(target, show, unified, unified, false, null);
        } else {
            backgrounds.syncTileGlow(target, show, 0f, nativeLargeTileCornerPx(tile), true, null);
        }
    }

    private float nativeLargeTileCornerPx(View tile) {
        if (largeTileCornerRadius != null && largeTileClass.isInstance(tile)) {
            try {
                if (largeTileCornerRadius.invoke(tile) instanceof Number radius && radius.floatValue() > 0f) {
                    return radius.floatValue();
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall back to default large tile corner radius
            }
        }
        return 22f * tile.getResources().getDisplayMetrics().density;
    }

    private static float deviceCardGlassCornerPx(View view, int w, int h, float density,
            int unifiedDp, boolean isLargeCard) {
        if (unifiedDp > 0) {
            float px = unifiedDp * density;
            return (w > 0 && h > 0) ? Math.min(px, Math.min(w, h) * 0.5f) : px;
        }
        if (w > 0 && h > 0) {
            float bmpRatio = ThemeBackgrounds.measureDrawableCornerRatio(view.getBackground());
            if (bmpRatio > 0f) {
                return Math.min(w, h) * bmpRatio;
            }
            ViewOutlineProvider provider = view.getOutlineProvider();
            if (provider != null && provider != ViewOutlineProvider.BACKGROUND) {
                try {
                    Outline out = new Outline();
                    provider.getOutline(view, out);
                    float or = out.getRadius();
                    if (Float.isFinite(or) && or > 0f && or <= Math.min(w, h) * 0.5f) {
                        return or;
                    }
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (isLargeCard) {
            return (w > 0 && h > 0 && Math.min(w, h) < Math.round(110f * density))
                    ? Math.min(w, h) * DEVICE_RECT_CORNER_RATIO : 22f * density;
        }
        return (w > 0 && h > 0) ? Math.min(w, h) * DEVICE_SQUARE_CORNER_RATIO : 16f * density;
    }

    private void syncDeviceCardGlow(View view) {
        try {
            syncDeviceCardTree(view);
        } catch (RuntimeException | LinkageError error) {
            XposedBridge.log("NotificationGlass: device card decoration skipped: " + error);
        }
    }

    private void syncDeviceCardTree(View view) {
        if (view.getClass().getName().startsWith(DEVICE_CARD)) {
            backgrounds.applyCornerOutline(view);
            float density = view.getResources().getDisplayMetrics().density;
            int unifiedDp = backgrounds.cornerRadiusDp();
            int w = view.getWidth();
            int h = view.getHeight();
            boolean isLargeCard = w > 0 && h > 0
                    && (Math.max(w, h) > Math.min(w, h) * 1.25f || Math.min(w, h) >= Math.round(110f * density));
            boolean show = artEnabled.getAsBoolean() && usesTheme(view.getResources());
            float explicitCornerPx = unifiedDp > 0
                    ? ((w > 0 && h > 0) ? Math.min(unifiedDp * density, Math.min(w, h) * 0.5f) : unifiedDp * density)
                    : 0f;
            boolean autoMeasure = unifiedDp <= 0;
            float fallbackCornerPx = deviceCardGlassCornerPx(view, w, h, density, unifiedDp, isLargeCard);
            backgrounds.syncTileGlow(view, show && isLargeCard, explicitCornerPx, fallbackCornerPx, autoMeasure, null);
            LockWallpaper follow = wallpaperSupplier != null ? wallpaperSupplier.get() : null;
            backgrounds.syncTileLiquidGlass(view, show, explicitCornerPx, fallbackCornerPx, autoMeasure,
                    follow, useStock, 0f, null);
            if (!view.isAttachedToWindow()) {
                if (pendingDeviceAttach.add(view)) {
                    view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                        @Override
                        public void onViewAttachedToWindow(View v) {
                            pendingDeviceAttach.remove(v);
                            v.removeOnAttachStateChangeListener(this);
                            syncDeviceCardGlow(v);
                        }

                        @Override
                        public void onViewDetachedFromWindow(View v) {
                        }
                    });
                }
            } else if ((w == 0 || h == 0) && pendingDeviceLayout.add(view)) {
                view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int left, int top, int right, int bottom,
                            int oldLeft, int oldTop, int oldRight, int oldBottom) {
                        if (right > left && bottom > top) {
                            pendingDeviceLayout.remove(v);
                            v.removeOnLayoutChangeListener(this);
                            syncDeviceCardGlow(v);
                        }
                    }
                });
            }
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                syncDeviceCardTree(group.getChildAt(i));
            }
        }
    }

    private void refreshDeviceCards(View view) throws ReflectiveOperationException {
        if (deviceCardRefresh.getDeclaringClass().isInstance(view)) {
            deviceCardRefresh.invoke(view);
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                refreshDeviceCards(group.getChildAt(i));
            }
        }
    }

    private record ActiveLabels(ColorStateList title, ColorStateList subtitle) {}

    private ActiveLabels stockLabels(Resources live) {
        try {
            Resources stock = stockResources(live);
            int title = stock.getIdentifier(ACTIVE_TITLE, "color", ControlActivity.SYSTEM_UI);
            int subtitle = stock.getIdentifier(ACTIVE_SUBTITLE, "color", ControlActivity.SYSTEM_UI);
            if (title != 0 && subtitle != 0) {
                return new ActiveLabels(stock.getColorStateList(title, null), stock.getColorStateList(subtitle, null));
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Preserve both original labels if this resource set cannot supply the pair.
        }
        return null;
    }

    private synchronized Resources stockResources(Resources live) throws ReflectiveOperationException {
        Resources stock = stockResources.get(live);
        if (stock != null && stock.getConfiguration().equals(live.getConfiguration())) {
            return stock;
        }
        // The independent asset manager keeps stock drawables out of the themed resource cache.
        Object builder = assetBuilder.newInstance();
        for (Object asset : (Object[]) getApkAssets.invoke(live.getAssets())) {
            addApkAssets.invoke(builder, asset);
        }
        AssetManager assets = (AssetManager) buildAssets.invoke(builder);
        DisplayMetrics metrics = new DisplayMetrics();
        metrics.setTo(live.getDisplayMetrics());
        stock = new Resources(assets, metrics, new Configuration(live.getConfiguration()));
        stockResources.put(live, stock);
        return stock;
    }

    private static Set<Integer> readThemeIds(Resources resources)
            throws IOException, XmlPullParserException {
        Set<Integer> ids = new HashSet<>();
        try (ZipFile archive = new ZipFile(THEME)) {
            for (String path : List.of("assets/colors.xml", "colors.xml")) {
                ZipEntry entry = archive.getEntry(path);
                if (entry == null) {
                    continue;
                }
                try (InputStream input = archive.getInputStream(entry)) {
                    XmlPullParser parser = Xml.newPullParser();
                    parser.setInput(input, null);
                    while (parser.next() != XmlPullParser.END_DOCUMENT) {
                        if (parser.getEventType() == XmlPullParser.START_TAG) {
                            addId(ids, resources, parser.getAttributeValue(null, "name"), parser.getName());
                        }
                    }
                }
            }
            archive.stream().map(ZipEntry::getName).filter(path -> path.startsWith("res/drawable"))
                    .filter(path -> path.endsWith(".png")).forEach(path -> {
                        String file = path.substring(path.lastIndexOf('/') + 1);
                        addId(ids, resources, file.replaceFirst("(\\.9)?\\.png$", ""), "drawable");
                    });
        }
        return Set.copyOf(ids);
    }

    private static void addId(Set<Integer> ids, Resources resources, String name, String type) {
        if (name == null || !(name.startsWith("status_bar_qs_") || name.startsWith("status_qs_")
                || name.startsWith("qs_") || name.startsWith("quicksettings_")
                || name.startsWith("status_rectangle_card_") || name.startsWith("status_square_card_")
                || name.startsWith("oplus_volume_") || name.startsWith("coui_color_")
                || name.equals("media_panel_bg"))) {
            return;
        }
        int id = resources.getIdentifier(name, type, ControlActivity.SYSTEM_UI);
        if (id != 0) {
            ids.add(id);
        }
    }

    private static boolean isControlCenterLookup() {
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            String name = frame.getClassName();
            if (name.startsWith(QS + "base.util.QsColorUtil")) {
                continue; // Theme and scrim code outside QS also uses this helper.
            }
            if (isControlCenterClass(name) || name.startsWith(DEVICE_CARD)
                    || name.equals(DEVICE_SDK + "utils.PlatformUtils")) {
                return true;
            }
            if (name.startsWith("com.oplus.systemui.notification.")
                    || name.startsWith("com.android.systemui.statusbar.")
                    || name.startsWith("com.oplus.systemui.statusbar.")) {
                return false;
            }
        }
        return false;
    }

    private static boolean isControlCenterClass(String name) {
        return name.startsWith(QS) || name.startsWith(QS_PLUGIN) || name.startsWith("com.android.systemui.qs.")
                || name.startsWith("com.oplusos.systemui.qs.");
    }
}
