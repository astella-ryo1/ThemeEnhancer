package io.github.notificationglass;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class SubSettingsBackgrounds {
    static final String PKG_WIRELESS = "com.oplus.wirelesssettings";
    static final String PKG_NOTIFICATION = "com.oplus.notificationmanager";
    static final String PKG_SOS = "com.oplus.sos";
    static final String PKG_WELLBEING = "com.coloros.digitalwellbeing";
    static final String PKG_BATTERY = "com.oplus.battery";
    static final String PKG_SECURITY = "com.oplus.securitypermission";
    static final String PKG_LINKER = "com.oplus.linker";
    static final String PKG_AI = "com.oplus.pantanal.ums";
    static final String PKG_MANUAL = "com.coloros.operationManual";
    static final String PKG_MANUAL_VIP = "com.heytap.vip";
    static final String PKG_ACCOUNT = "com.oplus.account";
    static final String PKG_ACCOUNT_LEGACY = "com.heytap.usercenter";
    static final String PKG_CLOUD = "com.heytap.cloud";
    static final String PKG_WALLET = "com.finshell.wallet";

    static final String PKG_MULTIAPP = "com.oplus.multiapp";
    static final String PKG_INSTANT = "com.nearme.instant.platform";
    static final String PKG_PERMISSION_CONTROLLER = "com.android.permissioncontroller";

    private static final Set<String> PERMISSION_ACTIVITIES = Set.of(
            "ExtendDefaultAppListActivity", "DefaultAppListActivity", "DefaultAppActivity",
            "SpecialAppAccessListActivity", "HomeSettingsActivity", "AssistantSettingsActivity",
            "ManagePermissionsActivity");

    private static final Map<String, String> LABELS;
    static {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put(PKG_WIRELESS, "WLAN 与蓝牙");
        labels.put(PKG_NOTIFICATION, "通知与控制中心");
        labels.put(PKG_SOS, "SOS 紧急联络");
        labels.put(PKG_WELLBEING, "数字健康与家人守护");
        labels.put(PKG_BATTERY, "电池");
        labels.put(PKG_SECURITY, "隐私与安全");
        labels.put(PKG_LINKER, "设备互联");
        labels.put(PKG_AI, "OPPO AI");
        labels.put(PKG_MANUAL, "帮助与反馈");
        labels.put(PKG_MANUAL_VIP, "帮助与反馈");
        labels.put(PKG_ACCOUNT, "账号中心");
        labels.put(PKG_ACCOUNT_LEGACY, "账号中心");
        labels.put(PKG_CLOUD, "云服务");
        labels.put(PKG_WALLET, "钱包与支付");
        labels.put(PKG_MULTIAPP, "应用分身");
        labels.put(PKG_INSTANT, "快应用管理");
        labels.put(PKG_PERMISSION_CONTROLLER, "默认应用");
        LABELS = Collections.unmodifiableMap(labels);
    }

    private static final Set<String> TRANSPARENT_ENTRIES = Set.of(
            "action_bar_root", "fragment_container", "fragmentContainer", "coordinator", "container",
            "list_container", "recycler_view", "entrance_home_main_content", "sos_helper_setting_fragment",
            "sos_setting_head_guide_view_pager", "sos_main_content", "sos_container", "sos_root",
            "frameLayout", "consumption_content", "viewPager",
            "main_frame", "main_content", "guide_viewpager", "fragment_main_container", "home_scroll_view", "content_view", "card_area",
            "resultContainer", "search_content_layout", "resultList", "loading_container", "my_loading_container",
            "apps_list", "main_layout", "main_content_layout", "content_parent", "root_layout", "root_view",
            "grid_container", "phone_time_content_container", "searchView", "tab_layout",
            "divider_line", "entrance_card_divider", "divider", "question_item_divider_line", "sipper_list"
    );

    private static final Set<String> TRANSPARENT_CLASSES = Set.of(
            "androidx.coordinatorlayout.widget.CoordinatorLayout",
            "com.coui.appcompat.grid.COUIPercentWidthRecyclerView",
            "com.coui.appcompat.grid.COUIPercentWidthFrameLayout",
            "com.coui.appcompat.grid.COUIPercentWidthLinearLayout",
            "com.ums.aisetting.base.CustomRecycleView",
            "com.coui.appcompat.viewpager.COUIViewPager2",
            "androidx.viewpager2.widget.ViewPager2",
            "com.coui.appcompat.scrollview.COUINestedScrollView",
            "com.faltenreich.skeletonlayout.SkeletonLayout",
            "com.coui.appcompat.searchview.COUISearchBar",
            "com.coui.appcompat.tablayout.COUITabLayout",
            "com.coui.appcompat.tablayout.COUISlidingTabStrip",
            "com.google.android.material.tabs.TabLayout"
    );

    private static final Set<String> SECONDARY_TEXT_ENTRIES = Set.of(
            "assignment", "coui_statusText1", "tv_update_time", "device_space_summary",
            "device_space_assignment", "entrance_card_description", "battery_mode_high_pref_time",
            "app_count", "ignore", "super_description",
            "battery_ui_all_use_text_new", "charge_text", "screen_on_text", "screen_off_text", "tips_text",
            "ota_description_text", "text_account", "text_event_description", "text_research_description",
            "carousel_desc", "description"
    );

    private static final Set<String> ARROW_ICON_ENTRIES = Set.of(
            "coui_preference_widget_jump", "pref_item_arrow", "animated_search_icon",
            "question_item_arrow", "item_arrow_icon", "screen_off_tips_icon", "tips_icon"
    );

    private static final Set<String> ACCOUNT_PAGE = Set.of(
            "nav_main", "toolbar_layout", "user_setting_rv", "layout_head_view", "user_layout",
            "content_parent", "main_layout", "main_content", "root_layout", "coordinator", "recycler_view",
            "scroll_view", "nested_scroll_view", "fragment_container", "action_bar_root", "uc_root", "account_root");
    private static final Set<String> CLOUD_PAGE = Set.of(
            "ll_root_parent", "fl_content_parent", "content_container", "compact_viewpager", "list", "recyclerView");
    private static final Set<String> WALLET_PAGE = Set.of(
            "fl_background", "activity_base", "activity_container", "clCardPackageContainer", "wallet_systemView",
            "rv_card", "layout_vp", "card_package_vp", "rl_container", "rv_inner", "layout_card_group",
            "rl_group_title", "other_device_list_title", "layout_card_empty", "wallet_content",
            "wallet_root", "wallet_home_container", "home_container", "main_container", "tab_container");
    private static final Set<String> CLOUD_CARD_MARKERS = Set.of(
            "storage_volume_click_area", "upgrade_space_click_area", "cloud_space_view",
            "action", "btn_update_space", "widget_progress", "button1");
    private static final Set<String> CLOUD_SPACE_AREAS = Set.of("storage_volume_click_area", "upgrade_space_click_area");
    private static final Set<String> CLOUD_INNER_PILLS = Set.of("action");
    private static final Set<Method> HOOKED_CLOUD_PROGRESS = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Set<String> CLOUD_ACCENTS = Set.of(
            "tv_space_v_red_dot",
            "banner_view_pager", "banner_image", "icon", "app_icon", "compact_navigation_view");
    private static final Set<String> WALLET_ACCENTS = Set.of(
            "layout_channel", "fl_root", "mCircleNetworkImageView", "img_card", "btn_function", "other_device_icon");

    private static final WeakHashMap<View, Boolean> CLOUD_CARDS = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> HIDDEN_THIRD_BATCH_OVERLAYS = new WeakHashMap<>();
    private static final Paint THIRD_BATCH_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint WHITE_ICON_PAINT = new Paint();
    private static Field currentTextColor;
    private static Method securitySetBackgroundBounds;
    private static final String SECURITY_DASHBOARD_CARD =
            "com.oplusos.securitypermission.privacy.widget.LinearLayoutWithCard";
    private static final String SECURITY_CARD_VIEW = "com.coui.appcompat.cardview.COUICardView";
    private static final String SECURITY_TOP_TIPS = "com.coui.appcompat.tips.def.COUIDefaultTopTipsView";
    private static final String SECURITY_CHIP = "com.coui.appcompat.chip.COUIChip";
    private static final Set<String> SECURITY_BACKDROPS = Set.of(
            "background_layout", "content_layout", "record_detail_content", "record_linear_layout",
            "record_spinner_layout", "spinner_layout", "listview", "listView_tab", "records",
            "root_sv", "root_ll", "permission_chips_layout", "chip_group", "empty_frame_layout", "top_error",
            "record_relative_layout", "common_empty_state_view");

    private static final int TEXT_PRIMARY = 0xFFFFFFFF;
    private static final int TEXT_SECONDARY = 0x99FFFFFF;
    private static final int TEXT_HEADER_MUTED = 0xCCFFFFFF;
    private static final int TEXT_CATEGORY = 0xB3FFFFFF;
    private static final int TEXT_DISABLED = 0x4DEAEDF2;
    private static final int ICON_PRIMARY = 0xE6FFFFFF;
    private static final int CLOUD_CHEVRON = 0xB3FFFFFF;
    private static final int CLOUD_PILL_FILL = 0x29FFFFFF;
    private static final int CLOUD_PILL_PRESSED = 0x3DFFFFFF;
    private static final int CLOUD_NAV_MUTED = 0x8CFFFFFF;
    private static final Paint CLOUD_ICON_PAINT = new Paint();
    private static final Paint CLOUD_CHEVRON_PAINT = new Paint();
    static final int BACK_CIRCLE_BG = 0x29EAEDF2;
    private static final int FROSTED_FILL = 0x24FFFFFF;
    static final int FROSTED_PRESSED = 0x38FFFFFF;
    private static final int INDICATOR_UNSELECTED = 0x55FFFFFF;
    private static final int IMMERSIVE_STATUS_BAR_COLOR = 0x01000000;

    private static volatile LockWallpaper lockWallpaper;
    private static volatile String activePackage = "";
    private static volatile Method cardGetBgColor;
    private static volatile Method cardSetBgColor;
    private static volatile Method cardGetRadius;
    private static volatile Method cardGetElevation;
    private static volatile Method toolbarSetBlurWindow;
    private static volatile Method cardSetElevation;
    private static volatile boolean cardMethodsResolved;
    private static volatile Method indicatorSetTraceColor;
    private static volatile Method indicatorSetDotsColor;
    private static volatile boolean indicatorMethodsResolved;
    private static final WeakHashMap<View, Boolean> WINDOWS = new WeakHashMap<>();
    private static final WeakHashMap<WindowInsetsController, Boolean> THIRD_BATCH_INSETS = new WeakHashMap<>();
    private static final ConcurrentHashMap<Integer, String> ID_NAMES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, List<Field>> PAINT_FIELDS = new ConcurrentHashMap<>();
    private static final WeakHashMap<ImageView, Drawable> TINTED_ICON_DRAWABLES = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> STYLED_INDICATORS = new WeakHashMap<>();
    private record ManualWebState(String url, int cardMode, boolean night, boolean supportsGlass, long at) {}
    private static final WeakHashMap<WebView, ManualWebState> MANUAL_WEB_INJECTED = new WeakHashMap<>();
    private static final WeakHashMap<WebView, int[]> MANUAL_WEB_GEO = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> FEEDBACK_WEB_BACKDROPS = new WeakHashMap<>();
    private static final Set<Class<?>> HOOKED_WEB_CLIENTS = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Paint CHEVRON_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CHEVRON_PATH = new Path();
    // The OEM vectors use fillAlpha=.90 when selected and .54 when unselected.
    private static final ColorFilter NAV_SELECTED_ICON = whiteIconFilter(1f / .90f);
    private static final ColorFilter NAV_UNSELECTED_ICON = whiteIconFilter((204f / 255f) / .54f);
    private static final ColorFilter CLOUD_NAV_UNSELECTED_ICON = whiteIconFilter((140f / 255f) / .54f);


    private SubSettingsBackgrounds() {
    }

    static boolean supports(String packageName) {
        return packageName != null && LABELS.containsKey(packageName);
    }

    static String canonicalScopePackage(String packageName) {
        if (PKG_MANUAL_VIP.equals(packageName)) {
            return PKG_MANUAL;
        }
        if (PKG_ACCOUNT_LEGACY.equals(packageName)) {
            return PKG_ACCOUNT;
        }
        return packageName;
    }

    static boolean isManualPackage(String packageName) {
        return PKG_MANUAL.equals(packageName) || PKG_MANUAL_VIP.equals(packageName);
    }

    static boolean isAccountPackage(String packageName) {
        return PKG_ACCOUNT.equals(packageName) || PKG_ACCOUNT_LEGACY.equals(packageName);
    }

    static boolean isAppListPackage(String packageName) {
        return PKG_MULTIAPP.equals(packageName) || PKG_INSTANT.equals(packageName)
                || PKG_PERMISSION_CONTROLLER.equals(packageName);
    }

    static String labelFor(String packageName) {
        return LABELS.getOrDefault(packageName, packageName);
    }

    static void install(String packageName, ClassLoader loader) throws ReflectiveOperationException {
        activePackage = packageName;
        ThemeColors.installNativeFastScroller(() -> lockWallpaper);
        boolean thirdBatch = isThirdBatch();
        boolean security = PKG_SECURITY.equals(packageName);
        boolean appLists = isAppListPackage(packageName);
        if (appLists) {
            try {
                CardAppearance.installAppListResources(packageName, view -> isTrackedWindow(view) ? lockWallpaper : null);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                CardAppearance.installAppListDividers(loader, view -> isTrackedWindow(view) ? lockWallpaper : null);
            } catch (ClassNotFoundException | NoSuchMethodException ignored) {
                // This build may supply dividers directly from row layouts.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        WHITE_ICON_PAINT.setColorFilter(whiteIconFilter(1f));
        if (PKG_CLOUD.equals(packageName)) {
            CLOUD_ICON_PAINT.setColorFilter(whiteIconFilter(204f / 255f));
            CLOUD_CHEVRON_PAINT.setColorFilter(whiteIconFilter(179f / 255f));
        }
        if (thirdBatch || security) {
            try {
                currentTextColor = GlassModule.field(TextView.class, "mCurTextColor");
            } catch (ReflectiveOperationException unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        if (!thirdBatch && !appLists) {
            try {
                CardAppearance.installSettings(loader, () -> lockWallpaper,
                        view -> isTrackedWindow(view) && !SettingsPageBackgrounds.isIntroOrFooterTextRow(view)
                                && (!security || !isSecurityCard(view, entryName(view))),
                        security);
            } catch (NoSuchMethodException ignored) {
                // Some sub-settings packages omit androidx.preference.Preference.onBindViewHolder.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }

        XC_MethodHook attachActivity = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) {
                    attachWindow((Activity) param.thisObject);
                }
            }
        };
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(Activity.class, "onCreate", Bundle.class), attachActivity);
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(Activity.class, "onResume"), attachActivity);
        GlassModule.addHook(new ArrayList<>(),
                GlassModule.exact(Activity.class, "onWindowFocusChanged", boolean.class),
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable() && Boolean.TRUE.equals(param.args[0])) {
                            attachWindow((Activity) param.thisObject);
                        }
                    }
                });

        GlassModule.addHook(new ArrayList<>(),
                GlassModule.exact(View.class, "setSystemUiVisibility", int.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View view && view == view.getRootView()
                                && isTrackedWindow(view) && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                            int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                            if (thirdBatch) {
                                lightFlags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                            }
                            param.args[0] = ((int) param.args[0]) & ~lightFlags;
                        }
                    }
                });
        try {
            Class<?> insetsController = GlassModule.load(
                    WindowInsetsController.class.getClassLoader(), "android.view.InsetsController");
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(insetsController, "setSystemBarsAppearance", int.class, int.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            LockWallpaper wallpaper = lockWallpaper;
                            if (wallpaper != null && (!(thirdBatch || appLists) || THIRD_BATCH_INSETS.containsKey(param.thisObject))
                                    && wallpaper.pageWallpaperReady()) {
                                param.args[0] = ((int) param.args[0]) & ~lightBarAppearance();
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        try {
            Class<?> fragment = GlassModule.load(loader, "androidx.fragment.app.Fragment");
            var getActivity = GlassModule.exact(fragment, "getActivity");
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(fragment, "onViewCreated", View.class, Bundle.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                            if (!param.hasThrowable() && getActivity.invoke(param.thisObject) instanceof Activity activity) {
                                attachWindow(activity);
                            }
                        }
                    });
        } catch (ClassNotFoundException ignored) {
            // R8-obfuscated packages (e.g. wirelesssettings) rename AndroidX Fragment; AppBar/Toolbar layout hooks still cover dynamic fragments.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        try {
            Class<?> blurOverlayClass = GlassModule.load(loader,
                    "com.coui.appcompat.toolbar.AppBarBlurOverlayView");
            Method applyInitial = GlassModule.exact(blurOverlayClass, "applyInitialAppearance");
            GlassModule.addHook(new ArrayList<>(), applyInitial,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!security && !appLists && param.thisObject instanceof View view && isTrackedWindow(view)) {
                                LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                                wallpaper.observeView(view);
                                if (wallpaper.pageWallpaperReady()) {
                                    if (!thirdBatch) {
                                        view.setVisibility(View.GONE);
                                    }
                                    param.setResult(null);
                                }
                            }
                        }
                    });
        } catch (NoSuchMethodException ignored) {
            // Newer COUI builds omit applyInitialAppearance; visibility is still handled in drawBackground/syncHeaderAndFloatingViews.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        if (PKG_AI.equals(packageName)) {
            try {
                Class<?> customRv = GlassModule.load(loader, "com.ums.aisetting.base.CustomRecycleView");
                Method onDrawMethod = null;
                try {
                    onDrawMethod = GlassModule.exact(customRv, "onDraw", Canvas.class);
                } catch (NoSuchMethodException ignored) {
                    onDrawMethod = GlassModule.exact(customRv.getSuperclass(), "onDraw", Canvas.class);
                }
                GlassModule.addHook(new ArrayList<>(), onDrawMethod, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View view
                                && isInstanceOfName(view, "com.ums.aisetting.base.CustomRecycleView")
                                && isTrackedWindow(view)
                                && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                            param.setResult(null);
                        }
                    }
                });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }

        try {
            Class<?> rvClass = GlassModule.load(loader, "androidx.recyclerview.widget.RecyclerView");
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(rvClass, "onChildAttachedToWindow", View.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!param.hasThrowable() && param.args[0] instanceof View child
                                    && isTrackedWindow(child)) {
                                LockWallpaper wallpaper = ensureWallpaper(child.getContext());
                                if (thirdBatch || wallpaper.pageWallpaperReady()) {
                                    syncHeaderAndFloatingViews(child, wallpaper);
                                }
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        installAppBarStatusScrimHooks(loader);
        DarkOverlayAppearance.install(loader, view -> isTrackedWindow(view)
                        && DarkOverlayAppearance.pageReady(lockWallpaper, false),
                view -> (!thirdBatch || !isProtectedThirdBatchView(view))
                        && (!security || !(view instanceof ImageView image) || isSecurityControlIcon(image)),
                PKG_CLOUD.equals(packageName),
                view -> !appLists || isTrackedWindow(view) ? ensureWallpaper(view.getContext()) : null);
        if (security) {
            installSecurityDrawHooks(loader);
        }
        if (isManualPackage(packageName)) {
            try {
                Class<?> toolbar = GlassModule.load(loader, "com.coui.appcompat.toolbar.COUIToolbar");
                toolbarSetBlurWindow = GlassModule.exact(toolbar, "setIfInBlurWindow", boolean.class);
            } catch (ReflectiveOperationException ignored) {
            }
            installManualWebViewTheme();
        }
        if (isManualPackage(packageName) || PKG_CLOUD.equals(packageName)) {
            installBottomFloatingNavGlass(loader);
        }
        installWindowBackgroundHook();
        if (thirdBatch || appLists) {
            if (thirdBatch) {
                installThirdBatchWindowHooks();
            }
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(View.class, "draw", Canvas.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            View view = (View) param.thisObject;
                            if (isTrackedWindow(view) && (appLists ? isBlurOverlay(view, entryName(view))
                                    : isThirdBatchBackdropOverlay(view, entryName(view))
                                        || isCloudNavBackdrop(view, entryName(view)) && cloudSurfaceActive(view))) {
                                LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                                wallpaper.observeView(view);
                                if (wallpaper.pageWallpaperReady()) {
                                    param.setResult(null);
                                }
                            }
                        }
                    });
        }

        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(ImageView.class, "onDraw", Canvas.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        ImageView view = (ImageView) param.thisObject;
                        if (!isTrackedWindow(view)) {
                            return;
                        }
                        LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                        if (thirdBatch) {
                            drawThirdBatchIcon(param, view, wallpaper);
                            return;
                        }
                        if (security && isSecurityControlIcon(view)) {
                            wallpaper.observeView(view);
                        }
                        if (!DarkOverlayAppearance.pageReady(wallpaper, false)) {
                            return;
                        }
                        String entry = entryName(view);
                        if (isAppBarStatusBarView(view) || isStandaloneStatusBarView(view, entry)) {
                            wallpaper.observeView(view);
                            if (drawHeaderBackdrop((Canvas) param.args[0], view, wallpaper)) {
                                param.setResult(null);
                            }
                            return;
                        }
                        if (isManualPackage(activePackage) && "kv_image".equals(entry)) {
                            param.setResult(null);
                            return;
                        }
                        if (appLists || usesNativeCardForeground(view, wallpaper)) {
                            return;
                        }
                        if (view.getDrawable() != null && drawPageChevron(view, (Canvas) param.args[0], entry)) {
                            param.setResult(null);
                            return;
                        }
                        if (security) {
                            if (isSecurityControlIcon(view) && DarkSurfaceColors.isMonochromeDarkIcon(view)) {
                                drawWhiteIconLayer(param, view);
                            }
                            return;
                        }
                        tintMonochromeIconIfNeeded(view);
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        restoreIconLayer(param);
                    }
                });

        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(TextView.class, "onDraw", Canvas.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        if (!(param.thisObject instanceof TextView tv)) {
                            return;
                        }
                        if (!isTrackedWindow(tv)) {
                            return;
                        }
                        LockWallpaper wallpaper = ensureWallpaper(tv.getContext());
                        if (thirdBatch) {
                            drawThirdBatchText(param, tv, wallpaper);
                            return;
                        }
                        if (security) {
                            wallpaper.observeView(tv);
                        }
                        if (!DarkOverlayAppearance.pageReady(wallpaper, false)) {
                            return;
                        }
                        if (usesNativeCardForeground(tv, wallpaper)) {
                            return;
                        }
                        if (appLists) {
                            // The shared draw hook handles recycled app-list text without mutating its colors.
                            return;
                        }
                        if (security) {
                            drawSecurityText(param, tv);
                            return;
                        }
                        if (PKG_WIRELESS.equals(activePackage)) {
                            tintTextViewCompoundDrawables(tv);
                        }
                        if (PKG_AI.equals(activePackage)
                                && isInstanceOfName(tv, "com.ums.aisetting.GradientTextView")) {
                            String entry = entryName(tv);
                            int target = "ai_setting_title".equals(entry) ? TEXT_PRIMARY : TEXT_HEADER_MUTED;
                            if (tv.getPaint().getShader() != null) {
                                tv.getPaint().setShader(null);
                            }
                            if (tv.getCurrentTextColor() != target) {
                                tv.setTextColor(target);
                            }
                            tv.getPaint().setColor(target);
                            return;
                        }
                        if (isInstanceOfName(tv, "androidx.appcompat.view.menu.ActionMenuItemView")) {
                            tintActionMenuItemDrawables(tv);
                        }
                        if (tv.getId() == android.R.id.title
                                && tv.getParent() instanceof View parent
                                && isPreferenceCategoryRow(parent, entryName(parent))) {
                            if (tv.getCurrentTextColor() != TEXT_CATEGORY) {
                                tv.setTextColor(TEXT_CATEGORY);
                            }
                            tv.getPaint().setColor(TEXT_CATEGORY);
                            return;
                        }
                        if (tv.getPaint().getShader() == null && isDarkAchromatic(tv.getCurrentTextColor())) {
                            int target = resolveDarkTextTarget(tv);
                            if (tv.getCurrentTextColor() != target) {
                                tv.setTextColor(target);
                            }
                            tv.getPaint().setColor(target);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        restoreIconLayer(param);
                        DarkOverlayAppearance.restoreCloudIcons(param);
                        if (param.getObjectExtra("originalTextColor") instanceof Integer color) {
                            TextView tv = (TextView) param.thisObject;
                            currentTextColor.setInt(tv, color);
                            tv.getPaint().setColor((int) param.getObjectExtra("originalTextPaint"));
                        }
                    }
                });

        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        if (appLists || security) {
            SettingsPageBackgrounds.hookToolbarButtonBackground(new ArrayList<>(), drawBackground,
                    view -> isTrackedWindow(view) ? lockWallpaper : null);
        }
        GlassModule.addHook(new ArrayList<>(), drawBackground,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        View view = (View) param.thisObject;
                        if (!isTrackedWindow(view)) {
                            return;
                        }
                        LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                        if (thirdBatch) {
                            if (drawThirdBatchBackground(view, (Canvas) param.args[0], wallpaper)) {
                                param.setResult(null);
                            }
                            return;
                        }
                        boolean ready = wallpaper.pageWallpaperReady();
                        if (!ready) {
                            if (security && view.getBackground() != null) {
                                wallpaper.observeView(view);
                            }
                            return;
                        }
                        Canvas canvas = (Canvas) param.args[0];
                        String entry = entryName(view);
                        if (handleDrawBackground(view, canvas, wallpaper, entry, ready)) {
                            if (security) {
                                syncSecurityBackgroundBounds(view);
                            } else if (isInstanceOfName(view, SECURITY_CARD_VIEW)) {
                                CardAppearance.syncNativeBackgroundBounds(view);
                            }
                            param.setResult(null);
                        }
                    }
                });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
        XposedBridge.log("NotificationGlass: sub-settings hooks installed for " + packageName);
    }

    private static void installSecurityDrawHooks(ClassLoader loader) throws ReflectiveOperationException {
        try {
            securitySetBackgroundBounds = GlassModule.exact(View.class, "setBackgroundBounds");
        } catch (NoSuchMethodException ignored) {
        }
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(ViewGroup.class, "dispatchDraw", Canvas.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        ViewGroup group = (ViewGroup) param.thisObject;
                        if (group.getBackground() != null || !isTrackedWindow(group)) {
                            return;
                        }
                        String entry = entryName(group);
                        LockWallpaper wallpaper = ensureWallpaper(group.getContext());
                        Canvas canvas = (Canvas) param.args[0];
                        if (isSecurityCard(group, entry)) {
                            drawSecurityCard(group, canvas, wallpaper);
                        } else if ((isAppBar(group, entry) || isToolbar(group, entry))
                                && wallpaper.pageWallpaperReady()) {
                            wallpaper.observeView(group);
                            drawHeaderBackdrop(canvas, group, wallpaper);
                        }
                    }
                });
        Class<?> backdrop = GlassModule.load(loader,
                "com.oplusos.securitypermission.privacycenter.widget.BackgroundRelativeLayout");
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(backdrop, "onDraw", Canvas.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        View view = (View) param.thisObject;
                        if (isTrackedWindow(view)) {
                            LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                            wallpaper.observeView(view);
                            if (wallpaper.pageWallpaperReady()) {
                                param.setResult(null);
                            }
                        }
                    }
                });
    }

    private static void syncSecurityBackgroundBounds(View view) {
        Drawable background = view.getBackground();
        if (background == null) {
            return;
        }
        try {
            if (securitySetBackgroundBounds != null) {
                securitySetBackgroundBounds.invoke(view);
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        Rect bounds = background.getBounds();
        if (bounds.left != 0 || bounds.top != 0 || bounds.right != view.getWidth()
                || bounds.bottom != view.getHeight()) {
            background.setBounds(0, 0, view.getWidth(), view.getHeight());
            view.invalidateOutline();
        }
    }

    private static boolean isSecurityChartColumn(String entry) {
        return "bar_view".equals(entry) || "bar_background".equals(entry);
    }

    private static boolean isSecurityCard(View view, String entry) {
        if (isSecurityChartColumn(entry) || "category_root".equals(entry)) {
            return false;
        }
        if (CardAppearance.isCardListView(view)
                || isInstanceOfName(view, SECURITY_DASHBOARD_CARD)
                || isInstanceOfName(view, SECURITY_TOP_TIPS)
                || isInstanceOfName(view, SECURITY_CARD_VIEW)
                || isInstanceOfName(view, SECURITY_CHIP)
                || isInstanceOfName(view, "com.oplusos.securitypermission.common.view.PermissionRecordSettingsHeader")
                || "com.coui.appcompat.preference.ListSelectedItemLayout".equals(view.getClass().getName())) {
            return true;
        }
        if ("record_pannel".equals(entry)) {
            for (View parent = parentView(view); parent != null; parent = parentView(parent)) {
                if (CardAppearance.isCardListView(parent)) {
                    return false;
                }
            }
            return true;
        }
        if ("permission_large_header".equals(entry)
                || "card_entrance_preference_layout".equals(entry) || "secure_item_preference".equals(entry)
                || "risk_summary_result".equals(entry)) {
            return true;
        }
        if (!(view instanceof ViewGroup group) || !(view instanceof LinearLayout
                || view instanceof android.widget.RelativeLayout || view instanceof android.widget.FrameLayout
                || isInstanceOfName(view, "androidx.constraintlayout.widget.ConstraintLayout"))) {
            return false;
        }
        // Preference binds can replace the layout root ID. Match the child IDs in those layouts.
        for (int i = 0; i < group.getChildCount(); i++) {
            String child = entryName(group.getChildAt(i));
            if ("title_tips".equals(child) || "photo".equals(child) || "tip_num".equals(child)
                    || "privacy_center_summary_layout".equals(child)
                    || ("pager".equals(child) && i + 1 < group.getChildCount()
                            && "indicator".equals(entryName(group.getChildAt(i + 1))))) {
                return true;
            }
        }
        View parent = parentView(view);
        if (parent instanceof ViewGroup siblings) {
            int index = siblings.indexOfChild(view);
            return index > 0 && "display_compat_img".equals(entryName(siblings.getChildAt(index - 1)));
        }
        return false;
    }

    private static boolean drawSecurityCard(View view, Canvas canvas, LockWallpaper wallpaper) {
        wallpaper.observeView(view);
        if (!DarkOverlayAppearance.ready(wallpaper, false)) {
            return false;
        }
        if (isInstanceOfName(view, SECURITY_DASHBOARD_CARD)) {
            return CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 18f);
        }
        if (CardAppearance.isCardListView(view)) {
            return CardAppearance.drawSecurityCardListBackground(view, canvas, wallpaper);
        }
        float radius = 18f;
        int fill = 0x1FFFFFFF;
        if (isInstanceOfName(view, SECURITY_TOP_TIPS)) {
            radius = 20f;
        } else if (isInstanceOfName(view, SECURITY_CARD_VIEW)) {
            ensureCardMethods(view.getClass());
            try {
                if (cardGetRadius != null && cardGetRadius.invoke(view) instanceof Float pixels) {
                    radius = pixels / view.getResources().getDisplayMetrics().density;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        } else if (isInstanceOfName(view, SECURITY_CHIP)) {
            radius = view.getHeight() / (2f * view.getResources().getDisplayMetrics().density);
            if (view instanceof android.widget.CompoundButton chip && chip.isChecked()) {
                fill = 0x38FFFFFF;
            }
        }
        if (SurfaceOptions.isGlass(wallpaper.cardMode())
                && CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, radius)) {
            return true;
        }
        return CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, radius, radius, fill, 0x40FFFFFF);
    }

    private static boolean isSecurityControlIcon(ImageView view) {
        String entry = entryName(view);
        if (ARROW_ICON_ENTRIES.contains(entry) || entry.endsWith("_arrow") || entry.endsWith("_jump")
                || "spinner".equals(entry) || "oplus_permission_rotateview".equals(entry)
                || "expand_list_item_indicator".equals(entry)
                || "close".equals(entry) || "search_icon".equals(entry)
                || "search_close_btn".equals(entry) || "search_button".equals(entry)
                || "action_menu_item_view".equals(entry) || "back".equals(entry)
                || "coui_toolbar_back_view".equals(entry) || "coui_toolbar_more_view".equals(entry)) {
            return true;
        }
        if (view instanceof ImageButton || entry.contains("back") || entry.contains("overflow")) {
            for (View node = parentView(view); node != null; node = parentView(node)) {
                String parentEntry = entryName(node);
                if (isToolbar(node, parentEntry) || "coui_toolbar_more_view".equals(parentEntry)
                        || isInstanceOfName(node, "androidx.appcompat.widget.ActionMenuView")
                        || isInstanceOfName(node, "com.coui.appcompat.toolbar.COUIActionMenuView")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void drawSecurityText(XC_MethodHook.MethodHookParam param, TextView text)
            throws IllegalAccessException {
        int original = text.getCurrentTextColor();
        View parent = parentView(text);
        boolean disabled = isEffectivelyDisabled(text)
                && !(parent instanceof ViewGroup group && ("secure_item_preference".equals(entryName(group))
                        || hasSecurityChild(group, "photo")));
        if (currentTextColor == null || text.getPaint().getShader() != null
                || !DarkSurfaceColors.neutralText(original, disabled)) {
            return;
        }
        String entry = entryName(text);
        int target = disabled ? TEXT_DISABLED
                : isSecondaryText(text) || entry.startsWith("usage_chart_y_mark_") || "cur_date".equals(entry)
                        || "title_tip".equals(entry) || "permission_statement".equals(entry)
                        ? TEXT_SECONDARY : resolveDarkTextTarget(text);
        for (View ancestor = parent; ancestor != null; ancestor = parentView(ancestor)) {
            String parentEntry = entryName(ancestor);
            if (isPreferenceCategoryRow(ancestor, parentEntry)) {
                target = "coui_statusText1".equals(entry) ? TEXT_SECONDARY : TEXT_CATEGORY;
                break;
            }
            if (isSecurityCard(ancestor, parentEntry)) {
                break;
            }
        }
        param.setObjectExtra("originalTextColor", original);
        param.setObjectExtra("originalTextPaint", text.getPaint().getColor());
        currentTextColor.setInt(text, target);
        text.getPaint().setColor(target);
    }

    private static boolean hasSecurityChild(ViewGroup parent, String entry) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (entry.equals(entryName(parent.getChildAt(i)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isThirdBatch() {
        return isAccountPackage(activePackage) || PKG_CLOUD.equals(activePackage) || PKG_WALLET.equals(activePackage);
    }

    private static View parentView(View view) {
        return view.getParent() instanceof View parent ? parent : null;
    }

    private static boolean isProtectedThirdBatchView(View view) {
        for (View node = view; node != null; node = parentView(node)) {
            String entry = entryName(node);
            String type = node.getClass().getSimpleName();
            if (node instanceof WebView || node instanceof android.view.SurfaceView
                    || node instanceof android.view.TextureView || type.contains("RedDot")
                    || type.contains("Badge") || entry.contains("red_dot")
                    || entry.contains("badge")) {
                return true;
            }
            if (switch (activePackage) {
                case PKG_ACCOUNT, PKG_ACCOUNT_LEGACY -> "iv_user_icon".equals(entry) || "icon".equals(entry);
                case PKG_CLOUD -> CLOUD_ACCENTS.contains(entry);
                case PKG_WALLET -> WALLET_ACCENTS.contains(entry) || entry.contains("poster")
                        || entry.contains("promo") || entry.contains("banner") || entry.contains("artwork");
                default -> false;
            }) {
                return true;
            }
        }
        return false;
    }

    private static boolean isThirdBatchPageContainer(View view, String entry) {
        if (view.getId() == android.R.id.content || "container".equals(entry) || "list_container".equals(entry)) {
            return true;
        }
        return switch (activePackage) {
            case PKG_ACCOUNT, PKG_ACCOUNT_LEGACY -> ACCOUNT_PAGE.contains(entry)
                    || view instanceof android.widget.ScrollView
                    || isTransparentClass(view)
                    || isRecyclerView(view)
                    || isLargeLightPageContainer(view, entry);
            case PKG_CLOUD -> CLOUD_PAGE.contains(entry) || isCloudPagerPage(view);
            case PKG_WALLET -> WALLET_PAGE.contains(entry) || "card_package_tab".equals(entry)
                    || isWalletPageContainer(view);
            default -> false;
        };
    }

    private static boolean isCloudPagerPage(View view) {
        View parent = parentView(view);
        if (parent != null && "compact_viewpager".equals(entryName(parent)) && isRecyclerView(view)) {
            return true;
        }
        if (!isAnonymousContainer(view) || !isFullSizeContainer(view, parent)) {
            return false;
        }
        for (View node = view; node != null; node = parentView(node)) {
            String entry = entryName(node);
            if ("compact_viewpager".equals(entry)) {
                return true;
            }
            if (isCloudCard(node) || CLOUD_ACCENTS.contains(entry)
                    || isAppBar(node, entry) || isToolbar(node, entry) || CardAppearance.isCardListView(node)
                    || isRecyclerView(node) && (parentView(node) == null
                            || !"compact_viewpager".equals(entryName(parentView(node))))) {
                return false;
            }
        }
        return false;
    }

    private static boolean isWalletPageContainer(View view) {
        if (!(view instanceof ViewGroup) || view instanceof WebView) {
            return false;
        }
        boolean anonymous = isAnonymousContainer(view);
        boolean fullSize = isFullSizeContainer(view, parentView(view));
        boolean home = "WalletIndexActivity".equals(activitySimpleName(view.getContext()));
        for (View node = parentView(view); node != null; node = parentView(node)) {
            String entry = entryName(node);
            if ("layout_item".equals(entry) || "item_list_title".equals(entry) || WALLET_ACCENTS.contains(entry)
                    || isAppBar(node, entry) || isToolbar(node, entry) || CardAppearance.isCardListView(node)) {
                return false;
            }
            if ("layout_card_group".equals(entry)) {
                return anonymous && (view instanceof LinearLayout || fullSize);
            }
            if ("activity_container".equals(entry) || "clCardPackageContainer".equals(entry)) {
                return fullSize && (anonymous || DarkSurfaceColors.isLightNeutralBackground(view));
            }
            if (home && node.getId() == android.R.id.content) {
                View parent = parentView(view);
                return parent != null && view.getWidth() >= parent.getWidth() * 0.88f
                        && (fullSize || view.getHeight() >= 72f * view.getResources().getDisplayMetrics().density)
                        && DarkSurfaceColors.isLightNeutralBackground(view);
            }
        }
        return false;
    }

    private static String activitySimpleName(Context context) {
        Activity activity = DarkOverlayAppearance.activity(context);
        return activity == null ? "" : activity.getClass().getSimpleName();
    }

    private static boolean isAnonymousContainer(View view) {
        return view instanceof ViewGroup && (view.getId() == View.NO_ID || view.getId() == 0);
    }

    private static boolean isFullSizeContainer(View view, View parent) {
        if (parent == null) {
            return false;
        }
        ViewGroup.LayoutParams params = view.getLayoutParams();
        int contentWidth = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
        int contentHeight = parent.getHeight() - parent.getPaddingTop() - parent.getPaddingBottom();
        boolean fillsWidth = params != null && params.width == ViewGroup.LayoutParams.MATCH_PARENT
                || contentWidth > 0 && view.getWidth() >= contentWidth;
        boolean fillsHeight = params != null && params.height == ViewGroup.LayoutParams.MATCH_PARENT
                || contentHeight > 0 && view.getHeight() >= contentHeight;
        return fillsWidth && fillsHeight;
    }

    private static boolean isThirdBatchBackdropOverlay(View view, String entry) {
        return isBlurOverlay(view, entry) || PKG_WALLET.equals(activePackage) && "wallet_systemView".equals(entry);
    }

    private static boolean isCloudNavBackdrop(View view, String entry) {
        if (isCloudPackage() && "view_bg".equals(entry) && parentView(view) instanceof ViewGroup group) {
            if ("compact_navigation_view".equals(entryName(group))) {
                return true;
            }
            for (int i = 0; i < group.getChildCount(); i++) {
                if ("compact_navigation_view".equals(entryName(group.getChildAt(i)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isRecyclerView(View view) {
        return isInstanceOfName(view, "androidx.recyclerview.widget.RecyclerView");
    }

    private static boolean isAccountCardWrapper(View view) {
        return view instanceof ViewGroup group && group.getChildCount() == 1 && view.getBackground() != null
                && "user_setting_item".equals(entryName(group.getChildAt(0))) && !isRecyclerView(view)
                && !isThirdBatchPageContainer(view, entryName(view));
    }

    private static boolean isThirdBatchCard(View view, String entry) {
        return switch (activePackage) {
            case PKG_ACCOUNT, PKG_ACCOUNT_LEGACY -> "user_setting_item".equals(entry)
                    || isAccountCardWrapper(view)
                    || isInstanceOfName(view, SECURITY_CARD_VIEW);
            case PKG_CLOUD -> isCloudShowcase(view) || isCloudCard(view) && !isInsideCloudCard(view);
            case PKG_WALLET -> "layout_item".equals(entry) || "item_list_title".equals(entry);
            default -> false;
        };
    }

    private static void identifyCloudCard(View marker) {
        View outer = null;
        for (View candidate = parentView(marker); candidate instanceof ViewGroup group;
                candidate = parentView(candidate)) {
            String entry = entryName(candidate);
            if (CardAppearance.isCardListView(candidate) || isCloudShowcase(candidate)
                    || isCloudTopTips(candidate)) {
                return;
            }
            if (isThirdBatchPageContainer(candidate, entry) || isRecyclerView(candidate)
                    || isAppBar(candidate, entry) || isToolbar(candidate, entry)) {
                break;
            }
            if (CLOUD_ACCENTS.contains(entry) || CLOUD_INNER_PILLS.contains(entry)
                    || CLOUD_SPACE_AREAS.contains(entry) || "cloud_space_view".equals(entry)) {
                continue;
            }
            if (group.getChildCount() >= 2 && (outer == null
                    || DarkSurfaceColors.isLightNeutralBackground(candidate))) {
                outer = candidate;
            }
        }
        if (outer != null) {
            synchronized (CLOUD_CARDS) {
                CLOUD_CARDS.put(outer, Boolean.TRUE);
            }
            if (outer.willNotDraw()) {
                outer.setWillNotDraw(false);
            }
        }
    }

    private static boolean isCloudCard(View view) {
        synchronized (CLOUD_CARDS) {
            return CLOUD_CARDS.containsKey(view);
        }
    }

    private static boolean isCloudShowcase(View view) {
        return PKG_CLOUD.equals(activePackage) && DarkOverlayAppearance.namedType(view.getClass(),
                "HomePageCloudSpaceCardView", "BackupRestoreCardView", "HomePageFindPhoneView");
    }

    private static boolean isInsideCloudCard(View view) {
        for (View node = parentView(view); node != null; node = parentView(node)) {
            if (isCloudShowcase(node) || isCloudCard(node) || CardAppearance.isCardListView(node)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCloudInnerPill(View view, String entry) {
        return PKG_CLOUD.equals(activePackage) && isInsideCloudCard(view)
                && (CLOUD_INNER_PILLS.contains(entry)
                    || view instanceof android.widget.Button && !isCloudSingleButton(view, entry));
    }

    private static boolean isCloudSingleButton(View view, String entry) {
        return "btn_update_space".equals(entry) || DarkOverlayAppearance.namedType(view.getClass(), "CloudSingleButton");
    }

    static boolean isCloudFrostedButton(View view, String entry) {
        return PKG_CLOUD.equals(activePackage) && ("button1".equals(entry) || "widget_progress".equals(entry)
                || "btn_inspirit".equals(entry) || !"btn_update_space".equals(entry)
                    && DarkOverlayAppearance.namedType(view.getClass(), "CloudSingleButton")
                    && DarkSurfaceColors.isLightNeutralBackground(view));
    }

    static boolean isCloudFrostedButtonPart(View view) {
        if (!PKG_CLOUD.equals(activePackage)) {
            return false;
        }
        View button = cloudButtonAncestor(view);
        return button != null && isCloudFrostedButton(button, entryName(button));
    }

    private static View cloudButtonAncestor(View view) {
        for (View node = view; node != null; node = parentView(node)) {
            String entry = entryName(node);
            if (isCloudFrostedButton(node, entry) || isCloudSingleButton(node, entry)) {
                return node;
            }
        }
        return null;
    }

    static boolean isCloudTopTips(View view) {
        return PKG_CLOUD.equals(activePackage) && isInstanceOfName(view, SECURITY_TOP_TIPS);
    }

    static boolean isCloudTopTipsSurface(View view) {
        if (isCloudTopTips(view)) {
            return true;
        }
        if (!isCloudPackage() || !(view instanceof ViewGroup)) {
            return false;
        }
        return DarkOverlayAppearance.namedType(view.getClass(), "CloudMarqueeTopTipsView")
                || isInstanceOfName(view, SECURITY_CARD_VIEW) && isInsideCloudTopTips(view);
    }

    private static boolean isInsideCloudTopTips(View view) {
        for (View node = view; node != null; node = parentView(node)) {
            if (isCloudTopTips(node)) {
                return true;
            }
        }
        return false;
    }

    private static void prepareThirdBatchViews(View view, LockWallpaper wallpaper) {
        prepareThirdBatchViews(view, wallpaper, wallpaper.pageWallpaperReady());
    }

    private static void prepareThirdBatchViews(View view, LockWallpaper wallpaper, boolean ready) {
        String entry = entryName(view);
        if (isThirdBatchBackdropOverlay(view, entry)) {
            wallpaper.observeView(view);
            if (ready && view.getVisibility() == View.VISIBLE) {
                HIDDEN_THIRD_BATCH_OVERLAYS.put(view, Boolean.TRUE);
                view.setVisibility(View.INVISIBLE);
            } else if (!ready && HIDDEN_THIRD_BATCH_OVERLAYS.remove(view) != null
                    && view.getVisibility() == View.INVISIBLE) {
                view.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (PKG_CLOUD.equals(activePackage) && CLOUD_CARD_MARKERS.contains(entry)
                && (parentView(view) == null || !isProtectedThirdBatchView(parentView(view)))) {
            identifyCloudCard(view);
        }
        if (isProtectedThirdBatchView(view)) {
            return;
        }
        if (isCloudPackage() && "widget_progress".equals(entry) && view instanceof TextView) {
            installCloudProgressDrawHook(view.getClass());
        }
        boolean cloudMaterial = isCloudTopTipsSurface(view) || isCloudToolbarMaterialHost(view, entry);
        if (cloudMaterial) {
            DarkOverlayAppearance.prepareCloudMaterialDraw(view);
        }
        boolean card = isThirdBatchCard(view, entry) || isCloudInnerPill(view, entry)
                || isCloudFrostedButton(view, entry) || isCloudTopTips(view)
                || isCloudPackage() && CardAppearance.isCardListView(view);
        boolean header = isAppBar(view, entry) || isToolbar(view, entry);
        if (card || header || cloudMaterial || view.getBackground() != null && isThirdBatchPageContainer(view, entry)) {
            wallpaper.observeView(view);
        }
        if (view.willNotDraw() && (card || header || cloudMaterial
                || isThirdBatchToolbarButton(view, entry) || "v_divider".equals(entry))) {
            view.setWillNotDraw(false);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                prepareThirdBatchViews(group.getChildAt(i), wallpaper, ready);
            }
        }
    }

    static boolean isCloudPackage() {
        return PKG_CLOUD.equals(activePackage);
    }

    static boolean isCloudToolbarMaterialHost(View view, String entry) {
        if (!isCloudPackage() || !isThirdBatchHeader(view) || isProtectedThirdBatchView(view)) {
            return false;
        }
        if (isCloudToolbarButton(view, entry) || "coui_toolbar_more_view".equals(entry)
                || DarkOverlayAppearance.namedType(view.getClass(), "ActionMenuView", "ActionMenuItemView")) {
            return true;
        }
        for (View parent = parentView(view); parent != null; parent = parentView(parent)) {
            String name = entryName(parent);
            if (isCloudToolbarButton(parent, name) || "coui_toolbar_more_view".equals(name)) {
                return true;
            }
            if (isAppBar(parent, name) || isToolbar(parent, name)) {
                break;
            }
        }
        return false;
    }

    private static boolean isCloudToolbarButton(View view, String entry) {
        if ("coui_toolbar_back_view".equals(entry) || "action_lucky_center".equals(entry)
                || "action_online_service".equals(entry)) {
            return true;
        }
        if ("overflow".equals(entry) || DarkOverlayAppearance.namedType(view.getClass(), "OverflowMenuButton")) {
            return true;
        }
        View parent = parentView(view);
        return view instanceof ImageView && parent != null && "coui_toolbar_more_view".equals(entryName(parent));
    }

    private static boolean isThirdBatchToolbarButton(View view, String entry) {
        if (isCloudPackage()) {
            return isCloudToolbarButton(view, entry) && isThirdBatchHeader(view);
        }
        if (view instanceof ViewGroup && view.getId() == View.NO_ID) {
            return false;
        }
        boolean action = "coui_toolbar_back_view".equals(entry)
                || switch (activePackage) {
                    case PKG_ACCOUNT, PKG_ACCOUNT_LEGACY -> "msg".equals(entry) || "scanner".equals(entry) || "setting".equals(entry);
                    case PKG_WALLET -> view instanceof ImageButton || view instanceof ImageView && view.isClickable()
                            || entry.contains("back") || entry.contains("add") || entry.contains("plus");
                    default -> false;
                };
        if (!action) {
            return false;
        }
        for (View parent = parentView(view); parent != null; parent = parentView(parent)) {
            String name = entryName(parent);
            if (isAppBar(parent, name) || isToolbar(parent, name)) {
                return true;
            }
            if (isThirdBatchPageContainer(parent, name)) {
                return false;
            }
        }
        return false;
    }

    private static boolean isThirdBatchHeader(View view) {
        for (View node = view; node != null; node = parentView(node)) {
            String entry = entryName(node);
            if (isAppBar(node, entry) || isToolbar(node, entry)) {
                return true;
            }
            if (isThirdBatchPageContainer(node, entry)) {
                return false;
            }
        }
        return false;
    }

    private static boolean drawThirdBatchBackground(View view, Canvas canvas, LockWallpaper wallpaper) {
        if (!wallpaper.modificationsEnabled()) {
            return false;
        }
        String entry = entryName(view);
        boolean ready = wallpaper.pageWallpaperReady();
        if (isThirdBatchBackdropOverlay(view, entry)) {
            wallpaper.observeView(view);
            return ready;
        }
        if (isProtectedThirdBatchView(view)) {
            return false;
        }
        boolean custom = ready && wallpaper.cardMode() != SurfaceOptions.DEFAULT;
        if (ready && isCloudPackage()) {
            if (isCloudNavBackdrop(view, entry)) {
                wallpaper.observeView(view);
                return true;
            }
            if (isCloudToolbarMaterialHost(view, entry) && !isThirdBatchToolbarButton(view, entry)) {
                wallpaper.observeView(view);
                return true;
            }
        }
        if (custom && isCloudPackage()) {
            if (isCloudTopTipsSurface(view)) {
                if (isCloudTopTips(view)) {
                    float density = DarkOverlayAppearance.density(view);
                    float radiusDp = density > 0f ? Math.min(view.getHeight() / (2f * density), 20f) : 20f;
                    if (!SurfaceOptions.isGlass(wallpaper.cardMode())
                            || !CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, radiusDp)) {
                        drawCloudFill(view, canvas, wallpaper, FROSTED_FILL,
                                Math.min(view.getHeight() / 2f, 20f * density));
                    }
                }
                return true;
            }
            if (CLOUD_SPACE_AREAS.contains(entry) && isInsideCloudCard(view)) {
                return true;
            }
            View button = cloudButtonAncestor(view);
            if (button != null) {
                if (!isCloudFrostedButton(button, entryName(button))) {
                    return false;
                }
                if (button == view) {
                    if ("widget_progress".equals(entry) && view instanceof TextView) {
                        return true;
                    }
                    boolean pressed = view.isPressed();
                    if (view instanceof ViewGroup group) {
                        for (int i = 0; i < group.getChildCount(); i++) {
                            pressed |= group.getChildAt(i).isPressed();
                        }
                    }
                    drawCloudFill(view, canvas, wallpaper, pressed ? CLOUD_PILL_PRESSED : CLOUD_PILL_FILL,
                            view.getHeight() / 2f);
                    return true;
                }
                if (view instanceof android.widget.Button || DarkSurfaceColors.isLightNeutralBackground(view)) {
                    return true;
                }
            }
        }
        if (custom && isCloudInnerPill(view, entry)) {
            if (view instanceof TextView text && isColorfulAccent(text.getCurrentTextColor())
                    && !DarkSurfaceColors.isLightNeutralBackground(view)) {
                return false;
            }
            View parent = parentView(view);
            if (parent != null && isCloudInnerPill(parent, entryName(parent))
                    && (view.getBackground() == null || DarkSurfaceColors.isLightNeutralBackground(view))) {
                return true;
            }
            if (DarkSurfaceColors.isLightNeutralBackground(view)) {
                wallpaper.observeView(view);
                THIRD_BATCH_PAINT.setColor(view.isPressed() ? FROSTED_PRESSED : FROSTED_FILL);
                float radius = 12f * view.getResources().getDisplayMetrics().density;
                int x = view.getScrollX();
                int y = view.getScrollY();
                canvas.drawRoundRect(x, y, x + view.getWidth(), y + view.getHeight(), radius, radius, THIRD_BATCH_PAINT);
                return true;
            }
        }
        if (isCloudShowcase(view)) {
            boolean drawn = custom && CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 16f);
            if (drawn) {
                CardAppearance.syncNativeBackgroundBounds(view);
            }
            return drawn;
        }
        if (CardAppearance.isCardListView(view)) {
            return custom && CardAppearance.drawCardListBackground(view, canvas, wallpaper);
        }
        if (isThirdBatchCard(view, entry)) {
            if (!custom) {
                return false;
            }
            if (isAccountPackage(activePackage) && "user_setting_item".equals(entry)) {
                for (View parent = parentView(view); parent != null; parent = parentView(parent)) {
                    if (CardAppearance.isCardListView(parent) || isAccountCardWrapper(parent)) {
                        wallpaper.observeView(view);
                        return true;
                    }
                    if (isThirdBatchPageContainer(parent, entryName(parent))) {
                        break;
                    }
                }
            }
            if (isAccountPackage(activePackage) || PKG_WALLET.equals(activePackage) && "layout_item".equals(entry)) {
                String rowEntry = isAccountPackage(activePackage) ? "user_setting_item" : "layout_item";
                View row = view;
                for (View parent = parentView(row); parent != null && thirdBatchRow(parent, rowEntry) == view;
                        parent = parentView(parent)) {
                    row = parent;
                }
                float top = hasAdjacentThirdBatchRow(row, rowEntry, -1) ? 0f : 16f;
                float bottom = hasAdjacentThirdBatchRow(row, rowEntry, 1) ? 0f : 16f;
                return CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, top, bottom);
            }
            if (SurfaceOptions.isGlass(wallpaper.cardMode())
                    && CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 16f)) {
                return true;
            }
            return CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 16f, 16f);
        }
        if (custom && PKG_WALLET.equals(activePackage) && "v_divider".equals(entry)
                && usesThirdBatchCardMaterial(view, wallpaper)) {
            wallpaper.observeView(view);
            THIRD_BATCH_PAINT.setColor(0x24ffffff);
            canvas.drawRect(0, 0, view.getWidth(), view.getHeight(), THIRD_BATCH_PAINT);
            return true;
        }
        if (!ready) {
            return false;
        }
        if (isThirdBatchToolbarButton(view, entry)
                && (PKG_CLOUD.equals(activePackage) || view.getBackground() == null
                    || DarkSurfaceColors.isLightNeutralBackground(view))) {
            wallpaper.observeView(view);
            boolean pressed = view.isPressed();
            if (PKG_CLOUD.equals(activePackage) && view instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) {
                    pressed |= group.getChildAt(i).isPressed();
                }
            }
            THIRD_BATCH_PAINT.setColor(pressed ? FROSTED_PRESSED : BACK_CIRCLE_BG);
            float radius = Math.min(Math.min(view.getWidth(), view.getHeight()) / 2f,
                    18f * view.getResources().getDisplayMetrics().density);
            canvas.drawCircle(view.getScrollX() + view.getWidth() / 2f,
                    view.getScrollY() + view.getHeight() / 2f, radius, THIRD_BATCH_PAINT);
            return true;
        }
        if (view.getId() == android.R.id.statusBarBackground || isAppBar(view, entry) || isToolbar(view, entry)
                || isAppBarStatusBarView(view) || isStandaloneStatusBarView(view, entry)) {
            wallpaper.observeView(view);
            return drawHeaderBackdrop(canvas, view, wallpaper);
        }
        if (view.getId() == android.R.id.navigationBarBackground) {
            wallpaper.observeView(view);
            return true;
        }
        if (PKG_WALLET.equals(activePackage) && isTabLayout(view)
                && DarkSurfaceColors.isLightNeutralBackground(view)) {
            return true;
        }
        if (isThirdBatchPageContainer(view, entry)) {
            wallpaper.observeView(view);
            return true;
        }
        return false;
    }

    private static void drawCloudFill(View view, Canvas canvas, LockWallpaper wallpaper, int fill, float radius) {
        wallpaper.observeView(view);
        THIRD_BATCH_PAINT.setColor(fill);
        int x = view.getScrollX();
        int y = view.getScrollY();
        canvas.drawRoundRect(x, y, x + view.getWidth(), y + view.getHeight(), radius, radius, THIRD_BATCH_PAINT);
    }

    private static View thirdBatchRow(View view, String rowEntry) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        if (rowEntry.equals(entryName(view))) {
            return view;
        }
        if (view instanceof ViewGroup group && !isRecyclerView(view)) {
            if (isAccountPackage(activePackage) && group.getChildCount() == 1) {
                View child = group.getChildAt(0);
                return rowEntry.equals(entryName(child)) && child.getVisibility() == View.VISIBLE ? child : null;
            }
            if (PKG_WALLET.equals(activePackage) && isAnonymousContainer(group)) {
                View match = null;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View candidate = thirdBatchRow(group.getChildAt(i), rowEntry);
                    if (candidate != null) {
                        if (match != null) {
                            return null;
                        }
                        match = candidate;
                    }
                }
                return match;
            }
        }
        return null;
    }

    private static boolean hasAdjacentThirdBatchRow(View row, String rowEntry, int direction) {
        if (!(parentView(row) instanceof ViewGroup group)) {
            return false;
        }
        for (int i = group.indexOfChild(row) + direction; i >= 0 && i < group.getChildCount(); i += direction) {
            View sibling = group.getChildAt(i);
            if (sibling.getVisibility() == View.VISIBLE && !"v_divider".equals(entryName(sibling))) {
                if (thirdBatchRow(sibling, rowEntry) == null) {
                    return false;
                }
                int gap = direction < 0 ? row.getTop() - sibling.getBottom() : sibling.getTop() - row.getBottom();
                int dividerHeight = Math.round(2f * row.getResources().getDisplayMetrics().density);
                return Math.abs(gap) <= dividerHeight;
            }
        }
        return false;
    }

    private static View thirdBatchCardAncestor(View view) {
        for (View node = view; node != null; node = parentView(node)) {
            if (CardAppearance.isCardListView(node) || isCloudTopTips(node)
                    || isThirdBatchCard(node, entryName(node))) {
                return node;
            }
        }
        return null;
    }

    private static boolean usesThirdBatchCardMaterial(View view, LockWallpaper wallpaper) {
        return DarkOverlayAppearance.ready(wallpaper, false) && thirdBatchCardAncestor(view) != null;
    }

    private static void drawThirdBatchText(XC_MethodHook.MethodHookParam param, TextView view,
            LockWallpaper wallpaper) throws IllegalAccessException {
        if (!DarkOverlayAppearance.pageReady(wallpaper, false) || isProtectedThirdBatchView(view)
                || view.getPaint().getShader() != null) {
            return;
        }
        boolean customCards = wallpaper.cardMode() != SurfaceOptions.DEFAULT;
        String entry = entryName(view);
        int original = view.getCurrentTextColor();
        int target = original;
        boolean cloud = PKG_CLOUD.equals(activePackage);
        View button = cloud ? cloudButtonAncestor(view) : null;
        if (customCards && cloud && "tv_space_manager".equals(entry)) {
            Drawable arrow = view.getCompoundDrawablesRelative()[2];
            if (arrow == null) {
                arrow = view.getCompoundDrawables()[view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? 0 : 2];
            }
            DarkOverlayAppearance.tintCloudIcon(param, arrow, CLOUD_CHEVRON);
        }
        if (cloud && isCloudToolbarMaterialHost(view, entry)) {
            target = TEXT_PRIMARY;
            for (Drawable icon : view.getCompoundDrawables()) {
                DarkOverlayAppearance.tintCloudIcon(param, icon, TEXT_PRIMARY);
            }
        } else if (customCards && cloud && isInsideCloudTopTips(view)) {
            target = TEXT_PRIMARY;
        } else if (customCards && button != null) {
            if (!isCloudFrostedButton(button, entryName(button))) {
                return;
            }
            target = TEXT_PRIMARY;
        } else if (customCards && cloud && ("assignment".equals(entry) || "tv_info".equals(entry))) {
            float[] hsv = new float[3];
            Color.colorToHSV(original, hsv);
            if (hsv[0] >= 190f && hsv[0] <= 255f && hsv[1] >= .35f) {
                hsv[1] = Math.min(hsv[1], .58f);
                hsv[2] = Math.max(hsv[2], .96f);
                target = Color.HSVToColor(hsv);
            } else if (hsv[1] < .35f) {
                target = TEXT_HEADER_MUTED;
            }
        } else if (isColorfulAccent(original)) {
            return;
        } else if (isThirdBatchHeader(view)) {
            target = TEXT_PRIMARY;
            if (hasMonochromeCompoundIcons(view)) {
                wallpaper.observeView(view);
                drawWhiteIconLayer(param, view);
            }
        } else if (("oc_preference_title".equals(entry) || "tv_group_name".equals(entry))) {
            target = TEXT_CATEGORY;
        } else if ("tv_user_full_name".equals(entry)) {
            target = TEXT_PRIMARY;
        } else if ("tv_phone_num_or_email".equals(entry)) {
            target = TEXT_SECONDARY;
        } else if (PKG_WALLET.equals(activePackage) && isInsideWalletTabs(view)) {
            target = view.isSelected() || (parentView(view) != null && parentView(view).isSelected())
                    ? TEXT_PRIMARY : TEXT_HEADER_MUTED;
        } else if (customCards && thirdBatchCardAncestor(view) != null) {
            target = !view.isEnabled() ? TEXT_DISABLED
                    : isSecondaryText(view) || "tv_content".equals(entry) || "other_device_desc".equals(entry)
                            ? TEXT_SECONDARY : TEXT_PRIMARY;
        }
        if (target != original && currentTextColor != null) {
            wallpaper.observeView(view);
            // Restore the native TextView state after recording the themed foreground.
            param.setObjectExtra("originalTextColor", original);
            param.setObjectExtra("originalTextPaint", view.getPaint().getColor());
            currentTextColor.setInt(view, target);
            view.getPaint().setColor(target);
        }
    }

    private static boolean hasMonochromeCompoundIcons(TextView view) {
        boolean dark = false;
        for (Drawable icon : view.getCompoundDrawables()) {
            if (icon != null) {
                if (!isMonochromeDarkDrawable(icon)) {
                    return false;
                }
                dark = true;
            }
        }
        return dark;
    }

    private static boolean isInsideWalletTabs(View view) {
        for (View node = parentView(view); node != null; node = parentView(node)) {
            if ("card_package_tab".equals(entryName(node)) || isTabLayout(node)) {
                return true;
            }
        }
        return false;
    }

    private static void drawThirdBatchIcon(XC_MethodHook.MethodHookParam param, ImageView view,
            LockWallpaper wallpaper) {
        if (!DarkOverlayAppearance.pageReady(wallpaper, false) || isProtectedThirdBatchView(view)) {
            return;
        }
        boolean ready = wallpaper.pageWallpaperReady();
        boolean customCards = wallpaper.cardMode() != SurfaceOptions.DEFAULT;
        String entry = entryName(view);
        if (ready && (isAppBarStatusBarView(view) || isStandaloneStatusBarView(view, entry))) {
            wallpaper.observeView(view);
            if (drawHeaderBackdrop((Canvas) param.args[0], view, wallpaper)) {
                param.setResult(null);
            }
            return;
        }
        Drawable icon = view.getDrawable();
        if (icon == null) {
            return;
        }
        if (PKG_CLOUD.equals(activePackage)) {
            Paint paint = isCloudToolbarMaterialHost(view, entry) ? WHITE_ICON_PAINT
                    : !customCards ? null
                    : switch (entry) {
                        case "iv_info_space", "cloud_widget_rotate" -> CLOUD_ICON_PAINT;
                        case "coui_preference_widget_jump" -> CLOUD_CHEVRON_PAINT;
                        default -> null;
                    };
            if (paint != null) {
                wallpaper.observeView(view);
                drawWhiteIconLayer(param, view, paint);
                return;
            }
        }
        boolean arrow = entry.contains("arrow") || entry.contains("jump")
                || (PKG_WALLET.equals(activePackage) && parentView(view) instanceof ViewGroup row
                    && "item_list_title".equals(entryName(row)) && row.indexOfChild(view) == row.getChildCount() - 1);
        if ((arrow && usesThirdBatchCardMaterial(view, wallpaper))
                || (ready && isThirdBatchHeader(view) && isMonochromeDarkDrawable(icon))) {
            wallpaper.observeView(view);
            drawWhiteIconLayer(param, view);
        }
    }

    private static void drawWhiteIconLayer(XC_MethodHook.MethodHookParam param, View view) {
        drawWhiteIconLayer(param, view, WHITE_ICON_PAINT);
    }

    private static void drawWhiteIconLayer(XC_MethodHook.MethodHookParam param, View view, Paint paint) {
        Canvas canvas = (Canvas) param.args[0];
        int saved = canvas.saveLayer(0, 0, view.getWidth(), view.getHeight(), paint);
        param.setObjectExtra("whiteIconLayer", saved);
    }

    private static void restoreIconLayer(XC_MethodHook.MethodHookParam param) {
        if (param.getObjectExtra("whiteIconLayer") instanceof Integer saved) {
            ((Canvas) param.args[0]).restoreToCount(saved);
        }
    }

    private static boolean handleDrawBackground(View view, Canvas canvas, LockWallpaper wallpaper,
            String entry, boolean ready) {
        int id = view.getId();
        if (ready && id == android.R.id.statusBarBackground) {
            wallpaper.observeView(view);
            return drawHeaderBackdrop(canvas, view, wallpaper);
        }
        if (ready && isManualPackage(activePackage) && "view_bg".equals(entry)
                && view.getParent() instanceof ViewGroup parent
                && parent.indexOfChild(view) + 1 < parent.getChildCount()
                && "tab_navigation_view".equals(entryName(parent.getChildAt(parent.indexOfChild(view) + 1)))) {
            return true;
        }
        if (PKG_SECURITY.equals(activePackage)) {
            if (isSecurityCard(view, entry)) {
                // Background-free groups draw their surface in dispatchDraw.
                return !(view instanceof ViewGroup && view.getBackground() == null)
                        && drawSecurityCard(view, canvas, wallpaper);
            }
            if (isSecurityChartColumn(entry)) {
                return false;
            }
            if (view.getBackground() == null && view instanceof ViewGroup
                    && (isAppBar(view, entry) || isToolbar(view, entry))) {
                return false;
            }
            if (wallpaper.cardMode() == SurfaceOptions.DEFAULT && usesNativeCardForeground(view, wallpaper)) {
                return false;
            }
            if (ready && (isBlurOverlay(view, entry) || SECURITY_BACKDROPS.contains(entry)
                    || "category_root".equals(entry))) {
                wallpaper.observeView(view);
                return true;
            }
            if (ready && wallpaper.cardMode() != SurfaceOptions.DEFAULT && view.getBackground() != null
                    && "color_preference_widget_jump".equals(entry) && view instanceof ImageView arrow) {
                wallpaper.observeView(view);
                return arrow.getDrawable() != null || drawPageChevron(arrow, canvas, entry);
            }
        }
        if (isAppListPackage(activePackage)) {
            if (CardAppearance.hasAppListBackground(view)) {
                return false;
            }
            if (CardAppearance.drawAppListRow(view, canvas, wallpaper)) {
                return true;
            }
            if (CardAppearance.isCardListView(view)
                    || isInstanceOfName(view, "com.coui.appcompat.cardview.COUICardView")) {
                return false;
            }
            if (ready && (SettingsPageBackgrounds.isAppListContainer(view) || isBlurOverlay(view, entry))) {
                wallpaper.observeView(view);
                return true;
            }
        }
        if (CardAppearance.isCardListView(view)) {
            if (PKG_NOTIFICATION.equals(activePackage)
                    && ("show_on_lock_screen".equals(entry) || "show_on_banner".equals(entry)
                            || "badge_setting_entry_container".equals(entry))) {
                boolean drawn = ready && (SurfaceOptions.isGlass(wallpaper.cardMode())
                        ? CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 14f)
                        : CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 14f, 14f));
                if (drawn) {
                    styleTextOnly(view);
                    return true;
                }
                return false;
            }
            if (PKG_LINKER.equals(activePackage)
                    && isInstanceOfName(view, "com.oplus.linker.entrance.ui.view.CornerListSelectedItemLayout")) {
                if (CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 0f, 18f)) {
                    styleCardRow(view);
                    return true;
                }
                return false;
            }
            if (CardAppearance.drawCardListBackground(view, canvas, wallpaper)) {
                styleCardRow(view);
                return true;
            }
            return false;
        }

        if (SettingsPageBackgrounds.isIntroOrFooterTextRow(view)) {
            wallpaper.observeView(view);
            return ready || wallpaper.cardMode() != SurfaceOptions.DEFAULT;
        }
        if (handleCustomCardDraw(view, canvas, wallpaper, entry, ready)) {
            return true;
        }
        if (!ready) {
            return false;
        }

        if (isAppBarStatusBarView(view) || isStandaloneStatusBarView(view, entry)) {
            wallpaper.observeView(view);
            return drawHeaderBackdrop(canvas, view, wallpaper);
        }
        if (isBlurOverlay(view, entry)) {
            wallpaper.observeView(view);
            if (view.getVisibility() != View.GONE) {
                view.setVisibility(View.GONE);
            }
            return true;
        }
        if (isAppBar(view, entry) || isToolbar(view, entry)) {
            wallpaper.observeView(view);
            return drawHeaderBackdrop(canvas, view, wallpaper);
        }
        if (isTabLayout(view) && usesNativeCardForeground(view, wallpaper)) {
            return false;
        }
        if (id == android.R.id.content || TRANSPARENT_ENTRIES.contains(entry) || isTransparentClass(view)
                || isManualCoCreateBackdrop(view) || FEEDBACK_WEB_BACKDROPS.containsKey(view)
                || ((PKG_SOS.equals(activePackage) || isManualPackage(activePackage))
                        && isLargeLightPageContainer(view, entry))) {
            wallpaper.observeView(view);
            return true;
        }
        return false;
    }

    private static boolean handleCustomCardDraw(View view, Canvas canvas, LockWallpaper wallpaper,
            String entry, boolean ready) {
        if (PKG_WIRELESS.equals(activePackage) && wallpaper.cardMode() != SurfaceOptions.DEFAULT
                && isWirelessDetailActionCard(view, entry)) {
            if (CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 16f)) {
                if (isInstanceOfName(view, SECURITY_CARD_VIEW)) {
                    clearCouiCardSurface(view);
                }
                styleCardRow(view);
                if (view instanceof TextView tv) {
                    tintTextViewCompoundDrawables(tv);
                }
                return true;
            }
            return false;
        }

        if (PKG_LINKER.equals(activePackage)) {
            if (isInstanceOfName(view, "com.oplus.linker.entrance.ui.view.CornerFrameLayout")) {
                return CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 18f, 0f);
            }
            if (entry.startsWith("entrance_card_") && view instanceof ViewGroup) {
                if (CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 18f)) {
                    styleCardRow(view);
                    return true;
                }
                return false;
            }
            if (isLinkerGuideCard(view)) {
                if (CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 18f)) {
                    clearLinkerCarouselCards(view);
                    styleCardRow(view);
                    return true;
                }
                return false;
            }
            if (isLinkerCarouselCard(view) && wallpaper.cardMode() != SurfaceOptions.DEFAULT) {
                clearCouiCardSurface(view);
                return false;
            }
            if (isLinkerSupportAppCard(view) && wallpaper.cardMode() != SurfaceOptions.DEFAULT) {
                styleLinkerSupportAppCard(view, wallpaper);
                return false;
            }
        }

        if (PKG_BATTERY.equals(activePackage) && view instanceof ViewGroup group && group.getChildCount() > 0
                && !isInstanceOfName(view, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")) {
            String firstChildEntry = entryName(group.getChildAt(0));
            if (containsSegmentButton(group)) {
                if (CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 18f, 0f)) {
                    styleCardRow(view);
                    return true;
                }
                return false;
            }
            if ("battery_ui_use_time_layout".equals(firstChildEntry)
                    || "usage_graph".equals(firstChildEntry)
                    || "group_title".equals(firstChildEntry)) {
                if (CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 0f, 0f)) {
                    styleCardRow(view);
                    whitenChartPaints(view);
                    return true;
                }
                return false;
            }
        }

        if (ready && PKG_AI.equals(activePackage) && "super_item_layout".equals(entry)
                && isInstanceOfName(view, "com.coui.appcompat.cardview.COUICardView")) {
            if (!SurfaceOptions.isGlass(wallpaper.cardMode())) {
                applyCouiCardViewStyle(view, wallpaper);
                return false;
            }
            ensureCardMethods(view.getClass());
            float radius = 18f;
            try {
                if (cardGetRadius != null && cardGetRadius.invoke(view) instanceof Float pixels) {
                    radius = pixels / view.getResources().getDisplayMetrics().density;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
            if (CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper,
                    radius > 0f ? radius : 18f)) {
                clearCouiCardSurface(view);
                styleCardRow(view);
                return true;
            }
            return false;
        }

        if (isManualPackage(activePackage) && wallpaper.cardMode() != SurfaceOptions.DEFAULT) {
            if (drawManualCustomCard(view, canvas, wallpaper, entry, ready)) {
                return true;
            }
            if (isManualCard(view, entry)) {
                return drawManualCouiCard(view, canvas, wallpaper, entry, ready);
            }
        }
        return false;
    }

    private static boolean drawManualCustomCard(View view, Canvas canvas, LockWallpaper wallpaper,
            String entry, boolean ready) {
        boolean listContainer = isManualListContainer(view, entry);
        if (listContainer || isManualStandaloneCard(entry)) {
            boolean drawn = listContainer
                    ? CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, 16f, 16f)
                    : CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, 16f);
            if (drawn) {
                styleCardRow(view);
                return true;
            }
            return false;
        }
        if (!ready || !(view.getParent() instanceof View parent)) {
            return false;
        }
        if ("other_service_layout".equals(entryName(parent))) {
            if (isManualOtherServiceRow(view) && view.isPressed()) {
                boolean first = "feedbackAgree".equals(entry);
                CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper,
                        first ? 16f : 0f, first ? 0f : 16f, Color.TRANSPARENT, 0x18FFFFFF);
            }
            return true;
        }
        if ("other_service_line".equals(entry) && parent.getParent() instanceof View group
                && "other_service_layout".equals(entryName(group))) {
            int saved = canvas.save();
            canvas.clipRect(0, 0, view.getWidth(), view.getHeight());
            canvas.drawColor(0x24FFFFFF);
            canvas.restoreToCount(saved);
            return true;
        }
        return false;
    }

    private static boolean drawManualCouiCard(View view, Canvas canvas, LockWallpaper wallpaper,
            String entry, boolean ready) {
        ensureCardMethods(view.getClass());
        float radius = 20f;
        try {
            if (cardGetRadius != null && cardGetRadius.invoke(view) instanceof Float pixels) {
                radius = pixels / view.getResources().getDisplayMetrics().density;
            }
        } catch (ReflectiveOperationException ignored) {
        }
        boolean questionList = "question_list".equals(entry);
        boolean drawn = questionList
                ? CardAppearance.drawRoundedCardBackground(view, canvas, wallpaper, radius, radius)
                : CardAppearance.drawForcedLiquidGlassRoundedCard(view, canvas, wallpaper, radius > 0f ? radius : 20f);
        if (!drawn) {
            return false;
        }
        if (ready && questionList) {
            syncTabLayouts(view);
        }
        styleCardRow(view);
        return true;
    }

    private static boolean isManualCoCreateBackdrop(View view) {
        if (!isManualPackage(activePackage)) {
            return false;
        }
        String entry = entryName(view);
        if ("view_co_create_header".equals(entry) || "webViewFragment".equals(entry)) {
            return true;
        }
        if ("page_status_layout".equals(entry)
                && view.getParent() instanceof View parent
                && "webViewFragment".equals(entryName(parent))) {
            return true;
        }
        if (view.getId() == View.NO_ID && view.getClass() == View.class) {
            return isCoCreateRoot(view.getParent());
        }
        boolean coCreateContainer = "content_frame".equals(entry)
                || "page_status_layout".equals(entry)
                || "page_content".equals(entry)
                || "event_content_linear".equals(entry)
                || "tasting_content_linear".equals(entry)
                || "tasting_ota_linear".equals(entry)
                || "tasting_discuss_constraint".equals(entry)
                || "my_co_create_linear".equals(entry)
                || (entry.isEmpty() && view.getParent() instanceof View parent
                        && "page_content".equals(entryName(parent)));
        if (!coCreateContainer) {
            return false;
        }
        for (View node = view; node != null; node = node.getParent() instanceof View parent ? parent : null) {
            if ("content_frame".equals(entryName(node))) {
                return isCoCreateRoot(node.getParent());
            }
        }
        return false;
    }

    private static boolean isCoCreateRoot(ViewParent parent) {
        return parent instanceof ViewGroup group && group.getChildCount() > 0
                && "view_co_create_header".equals(entryName(group.getChildAt(0)));
    }

    private static void attachWindow(Activity activity) {
        if (!shouldStyleActivity(activity)) {
            return;
        }
        Window window = activity.getWindow();
        LockWallpaper wallpaper = ensureWallpaper(activity);
        View decor = window.getDecorView();
        boolean firstAttach;
        synchronized (WINDOWS) {
            firstAttach = WINDOWS.put(decor, Boolean.TRUE) == null;
        }
        if (firstAttach && isThirdBatch()) {
            decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> prepareThirdBatchViews(decor, wallpaper));
            decor.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                private boolean ready = wallpaper.pageWallpaperReady();

                @Override
                public boolean onPreDraw() {
                    boolean current = wallpaper.pageWallpaperReady();
                    if (current != ready) {
                        ready = current;
                        prepareThirdBatchViews(decor, wallpaper, ready);
                        if (ready) {
                            applyImmersiveSystemBars(window, decor);
                            applyLightStatusIcons(window, decor);
                        }
                    }
                    return true;
                }
            });
        }
        if (firstAttach && needsStatusBarWallpaper(activity)) {
            Drawable mask = wallpaper.track(new StatusBarWallpaper(decor, wallpaper));
            mask.setBounds(0, 0, decor.getWidth(), decor.getHeight());
            decor.getOverlay().add(mask);
            decor.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop,
                    oldRight, oldBottom) -> mask.setBounds(0, 0, right - left, bottom - top));
        }
        Drawable current = decor.getBackground();
        Drawable wrapped = wallpaper.wrapSettings(
                current == null ? new ColorDrawable(Color.TRANSPARENT) : current,
                () -> isNight(activity.getResources()), wallpaper::pageWallpaperReady);
        if (wrapped != current) {
            window.setBackgroundDrawable(wrapped);
        }
        if (PKG_SECURITY.equals(activePackage)) {
            if (firstAttach) {
                installSecuritySystemBars(window, decor, wallpaper);
            }
            return;
        }
        syncHeaderAndFloatingViews(decor, wallpaper);
        if (wallpaper.pageWallpaperReady()) {
            applyImmersiveSystemBars(window, decor);
            applyLightStatusIcons(window, decor);
            decor.post(() -> {
                if (isTrackedWindow(decor) && wallpaper.pageWallpaperReady()) {
                    applyImmersiveSystemBars(window, decor);
                    applyLightStatusIcons(window, decor);
                    syncHeaderAndFloatingViews(decor, wallpaper);
                }
            });
        }
    }

    private static void installSecuritySystemBars(Window window, View decor, LockWallpaper wallpaper) {
        ViewTreeObserver.OnPreDrawListener listener = new ViewTreeObserver.OnPreDrawListener() {
            private SecuritySystemBars nativeBars;

            @Override
            public boolean onPreDraw() {
                WindowInsetsController controller = window.getInsetsController();
                if (wallpaper.pageWallpaperReady()) {
                    if (nativeBars == null) {
                        nativeBars = new SecuritySystemBars(window.getAttributes().flags, window.getStatusBarColor(),
                                window.getNavigationBarColor(), window.isStatusBarContrastEnforced(),
                                window.isNavigationBarContrastEnforced(), decor.getSystemUiVisibility(),
                                controller == null ? 0 : controller.getSystemBarsAppearance());
                        applyImmersiveSystemBars(window, decor);
                        applyLightStatusIcons(window, decor);
                    }
                } else if (nativeBars != null) {
                    window.setFlags(nativeBars.flags(), WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                            | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                    window.setStatusBarColor(nativeBars.statusColor());
                    window.setNavigationBarColor(nativeBars.navigationColor());
                    window.setStatusBarContrastEnforced(nativeBars.statusContrast());
                    window.setNavigationBarContrastEnforced(nativeBars.navigationContrast());
                    int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    decor.setSystemUiVisibility((decor.getSystemUiVisibility() & ~light)
                            | (nativeBars.visibility() & light));
                    if (controller != null) {
                        controller.setSystemBarsAppearance(nativeBars.appearance(), lightBarAppearance());
                    }
                    nativeBars = null;
                }
                return true;
            }
        };
        decor.getViewTreeObserver().addOnPreDrawListener(listener);
        listener.onPreDraw();
    }

    private record SecuritySystemBars(int flags, int statusColor, int navigationColor,
            boolean statusContrast, boolean navigationContrast, int visibility, int appearance) {
    }

    private static boolean needsStatusBarWallpaper(Activity activity) {
        return true;
    }

    private static void installWindowBackgroundHook() {
        try {
            Class<?> phoneWindow = GlassModule.load(Window.class.getClassLoader(),
                    "com.android.internal.policy.PhoneWindow");
            GlassModule.addHook(new ArrayList<>(), phoneWindow.getMethod("setBackgroundDrawable", Drawable.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            View decor = ((Window) param.thisObject).peekDecorView();
                            LockWallpaper wallpaper = lockWallpaper;
                            if (wallpaper != null && isTrackedWindow(decor)) {
                                Drawable background = (Drawable) param.args[0];
                                param.args[0] = wallpaper.wrapSettings(
                                        background == null ? new ColorDrawable(Color.TRANSPARENT) : background,
                                        () -> isNight(decor.getResources()), wallpaper::pageWallpaperReady);
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static boolean isLargeLightPageContainer(View view, String entry) {
        if (!(view instanceof ViewGroup) || view instanceof WebView || view.getBackground() == null) {
            return false;
        }
        if (CardAppearance.isCardListView(view) || isCardContainerView(view)
                || isAppBar(view, entry) || isToolbar(view, entry)
                || isThirdBatchCard(view, entry) || isProtectedThirdBatchView(view)
                || isInstanceOfName(view, SECURITY_CARD_VIEW)
                || isInstanceOfName(view, SECURITY_TOP_TIPS)
                || isInstanceOfName(view, "com.coui.appcompat.searchview.COUISearchBar")
                || isInstanceOfName(view, "com.coui.appcompat.searchview.SearchBarBackgroundView")
                || isInstanceOfName(view, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")) {
            return false;
        }
        View root = view.getRootView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) {
            return false;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w < root.getWidth() * 0.90f || h < root.getHeight() * 0.45f) {
            return false;
        }
        return DarkSurfaceColors.isLightNeutralBackground(view);
    }

    private static void installThirdBatchWindowHooks() {
        Class<?> phoneWindow;
        try {
            phoneWindow = GlassModule.load(Window.class.getClassLoader(), "com.android.internal.policy.PhoneWindow");
        } catch (ClassNotFoundException unavailable) {
            XposedBridge.log(unavailable);
            return;
        }
        Map<String, Object> immersiveArguments = Map.of(
                "setStatusBarColor", IMMERSIVE_STATUS_BAR_COLOR,
                "setNavigationBarColor", Color.TRANSPARENT,
                "setNavigationBarDividerColor", Color.TRANSPARENT,
                "setStatusBarContrastEnforced", false,
                "setNavigationBarContrastEnforced", false);
        immersiveArguments.forEach((name, value) -> {
            try {
                Class<?> argument = value instanceof Boolean ? boolean.class : int.class;
                GlassModule.addHook(new ArrayList<>(), phoneWindow.getMethod(name, argument), new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Window window = (Window) param.thisObject;
                        LockWallpaper wallpaper = lockWallpaper;
                        if (wallpaper != null && isTrackedWindow(window.peekDecorView())
                                && wallpaper.pageWallpaperReady()) {
                            param.args[0] = value;
                        }
                    }
                });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        });
        try {
            GlassModule.addHook(new ArrayList<>(), phoneWindow.getMethod("setBackgroundDrawable", Drawable.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            View decor = ((Window) param.thisObject).peekDecorView();
                            LockWallpaper wallpaper = lockWallpaper;
                            if (wallpaper != null && isTrackedWindow(decor)) {
                                Drawable background = (Drawable) param.args[0];
                                param.args[0] = wallpaper.wrapSettings(
                                        background == null ? new ColorDrawable(Color.TRANSPARENT) : background,
                                        () -> isNight(decor.getResources()), wallpaper::pageWallpaperReady);
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static final class StatusBarWallpaper extends Drawable {
        private final View decor;
        private final LockWallpaper wallpaper;

        private StatusBarWallpaper(View decor, LockWallpaper wallpaper) {
            this.decor = decor;
            this.wallpaper = wallpaper;
        }

        @Override
        public void draw(Canvas canvas) {
            WindowInsets insets = decor.getRootWindowInsets();
            if (insets == null || !wallpaper.pageWallpaperReady()) {
                return;
            }
            Rect bounds = getBounds();
            int bottom = Math.min(bounds.bottom, insets.getInsets(WindowInsets.Type.statusBars()).top);
            if (bottom > bounds.top) {
                int save = canvas.save();
                try {
                    canvas.clipRect(bounds.left, bounds.top, bounds.right, bottom);
                    drawHeaderBackdrop(canvas, decor, wallpaper);
                } finally {
                    canvas.restoreToCount(save);
                }
            }
            if (isThirdBatch()) {
                Insets navigation = insets.getInsets(WindowInsets.Type.navigationBars());
                if (!Insets.NONE.equals(navigation)) {
                    int save = canvas.save();
                    try {
                        canvas.clipRect(bounds);
                        canvas.clipOutRect(bounds.left + navigation.left, bounds.top + navigation.top,
                                bounds.right - navigation.right, bounds.bottom - navigation.bottom);
                        drawHeaderBackdrop(canvas, decor, wallpaper);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static void applyImmersiveSystemBars(Window window, View decor) {
        int translucent = WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS;
        if (isThirdBatch()) {
            translucent |= WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION;
        }
        window.clearFlags(translucent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(IMMERSIVE_STATUS_BAR_COLOR);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (isThirdBatch()) {
            window.setNavigationBarDividerColor(Color.TRANSPARENT);
        }
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
        View statusBarBg = decor.findViewById(android.R.id.statusBarBackground);
        if (statusBarBg != null) {
            statusBarBg.invalidate();
        }
    }

    private static boolean shouldStyleActivity(Activity activity) {
        if (activity == null || isAppListPackage(activePackage) && !activePackage.equals(activity.getPackageName())) {
            return false;
        }
        Window window = activity.getWindow();
        if (window == null || window.isFloating()) {
            return false;
        }
        String name = activity.getClass().getName();
        String simpleName = activity.getClass().getSimpleName();
        if (PKG_MULTIAPP.equals(activePackage)) {
            return name.startsWith(PKG_MULTIAPP + ".")
                    && !name.contains("Resolver") && !name.contains("Dialog") && !name.contains("Chooser")
                    && !simpleName.contains("Trampoline") && !simpleName.contains("Transparent")
                    && !simpleName.contains("Alert") && !simpleName.contains("Popup");
        }
        if (PKG_INSTANT.equals(activePackage) && !name.startsWith(PKG_INSTANT + ".setting.")) {
            return false;
        }
        if (PKG_LINKER.equals(activePackage) && simpleName.endsWith("PanelActivity")) {
            return false;
        }
        if (PKG_PERMISSION_CONTROLLER.equals(activePackage)) {
            return (name.startsWith(PKG_PERMISSION_CONTROLLER + ".")
                    || name.startsWith("com.oplusos.permissioncontroller."))
                    && PERMISSION_ACTIVITIES.contains(simpleName);
        }
        return !simpleName.contains("Dialog")
                && !simpleName.contains("Alert")
                && !simpleName.contains("Popup")
                && !simpleName.contains("GrantPermissions")
                && !simpleName.contains("PermissionRequest")
                && !simpleName.contains("RequestRole")
                && !simpleName.contains("Transparent");
    }

    private static void applyLightStatusIcons(Window window, View decor) {
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            if (isThirdBatch() || isAppListPackage(activePackage)) {
                THIRD_BATCH_INSETS.put(controller, Boolean.TRUE);
            }
            controller.setSystemBarsAppearance(0, lightBarAppearance());
        }
        int flags = decor.getSystemUiVisibility();
        int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (isThirdBatch()) {
            lightFlags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        if ((flags & lightFlags) != 0) {
            decor.setSystemUiVisibility(flags & ~lightFlags);
        }
    }

    private static int lightBarAppearance() {
        return WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | (isThirdBatch() ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
    }

    private static void syncHeaderAndFloatingViews(View node, LockWallpaper wallpaper) {
        if (isThirdBatch()) {
            prepareThirdBatchViews(node, wallpaper);
            return;
        }
        if (!wallpaper.modificationsEnabled() || PKG_SECURITY.equals(activePackage)) {
            return;
        }
        boolean ready = wallpaper.pageWallpaperReady();
        boolean customCards = wallpaper.cardMode() != SurfaceOptions.DEFAULT;
        String entry = entryName(node);
        if (ready && isBlurOverlay(node, entry)) {
            if (isAppListPackage(activePackage)) {
                wallpaper.observeView(node);
                return;
            }
            if (node.getVisibility() != View.GONE) {
                node.setVisibility(View.GONE);
            }
            return;
        }
        if (isToolbar(node, entry)) {
            if (node.willNotDraw()) {
                node.setWillNotDraw(false);
            }
            if (node.getBackground() == null) {
                node.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
            if (ready && node instanceof ViewGroup toolbarGroup) {
                if (isManualPackage(activePackage) && toolbarSetBlurWindow != null
                        && toolbarSetBlurWindow.getDeclaringClass().isInstance(node)) {
                    try {
                        toolbarSetBlurWindow.invoke(node, false);
                    } catch (ReflectiveOperationException ignored) {
                    }
                }
                styleToolbarChildren(toolbarGroup);
            }
        } else if (isAppBar(node, entry) && node instanceof ViewGroup appBarGroup) {
            if (node.willNotDraw()) {
                node.setWillNotDraw(false);
            }
            if (node.getBackground() == null) {
                node.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
            for (int i = 0; i < appBarGroup.getChildCount(); i++) {
                View child = appBarGroup.getChildAt(i);
                if (isAppBarStatusBarView(child)) {
                    if (child.willNotDraw()) {
                        child.setWillNotDraw(false);
                    }
                    if (child.getBackground() == null) {
                        child.setBackground(new ColorDrawable(Color.TRANSPARENT));
                    }
                    child.invalidate();
                }
            }
        } else if (ready && isStandaloneStatusBarView(node, entry)) {
            if (node.willNotDraw()) {
                node.setWillNotDraw(false);
            }
            if (node.getBackground() == null) {
                node.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
            node.invalidate();
        } else if (ready && isTabLayout(node) && !usesNativeCardForeground(node, wallpaper)) {
            setTransparentBackgroundIfNeeded(node);
            styleTabIndicator(node);
            styleTabTexts(node);
        } else if (ready && isInstanceOfName(node, "com.coui.appcompat.indicator.COUIPageIndicator")
                && !usesNativeCardForeground(node, wallpaper)) {
            stylePageIndicator(node);
        } else if (ready && PKG_BATTERY.equals(activePackage) && "battery_status".equals(entry)) {
            styleBatteryHeader(node);
        } else if (ready && customCards && PKG_BATTERY.equals(activePackage) && node instanceof ViewGroup batteryGroup
                && batteryGroup.getChildCount() > 0 && isBatteryChartGroup(batteryGroup)) {
            whitenChartPaints(node);
        } else if (ready && PKG_AI.equals(activePackage)
                && ("ai_setting_title".equals(entry) || "ai_setting_description".equals(entry))
                && node instanceof TextView tv && !usesNativeCardForeground(node, wallpaper)) {
            if (tv.getPaint().getShader() != null) {
                tv.getPaint().setShader(null);
            }
            int target = "ai_setting_title".equals(entry) ? TEXT_PRIMARY : TEXT_HEADER_MUTED;
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        } else if (ready && customCards && PKG_LINKER.equals(activePackage) && isLinkerCarouselCard(node)) {
            clearCouiCardSurface(node);
        } else if (ready && PKG_LINKER.equals(activePackage) && isLinkerSupportAppCard(node)) {
            if (customCards) {
                styleLinkerSupportAppCard(node, wallpaper);
            } else {
                restoreLinkerSupportAppCard(node);
            }
        } else if (ready && customCards && !SurfaceOptions.isGlass(wallpaper.cardMode())
                && PKG_AI.equals(activePackage) && "super_item_layout".equals(entry)
                && isInstanceOfName(node, "com.coui.appcompat.cardview.COUICardView")) {
            applyCouiCardViewStyle(node, wallpaper);
        } else if (ready && isManualPackage(activePackage) && "problem_list_title".equals(entry)
                && node instanceof TextView tv) {
            if (tv.getCurrentTextColor() != TEXT_CATEGORY) {
                tv.setTextColor(TEXT_CATEGORY);
            }
        } else if (ready && customCards && isManualPackage(activePackage) && isManualCardContainer(node, entry)) {
            node.setWillNotDraw(false);
            if (node.getBackground() == null) {
                node.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
        } else if (ready && customCards && isManualPackage(activePackage) && node instanceof WebView webView) {
            applyManualWebViewTheme(webView, wallpaper, false);
        } else if (ready && customCards && isManualPackage(activePackage) && isManualCard(node, entry)) {
            if (node.willNotDraw()) {
                node.setWillNotDraw(false);
            }
        } else if (ready && isPreferenceCategoryRow(node, entry)) {
            styleCategoryHeader(node, wallpaper);
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                syncHeaderAndFloatingViews(group.getChildAt(i), wallpaper);
            }
        }
    }

    private static void styleToolbarChildren(ViewGroup toolbarGroup) {
        for (int i = 0; i < toolbarGroup.getChildCount(); i++) {
            View child = toolbarGroup.getChildAt(i);
            if (child instanceof TextView tv) {
                if (tv.getCurrentTextColor() != TEXT_PRIMARY) {
                    tv.setTextColor(TEXT_PRIMARY);
                }
            }
        }
    }

    private static void tintActionMenuItemDrawables(TextView tv) {
        ColorStateList cur = tv.getCompoundDrawableTintList();
        if (cur == null || (!isColorfulAccent(cur.getDefaultColor()) && cur.getDefaultColor() != TEXT_PRIMARY)) {
            tv.setCompoundDrawableTintList(ColorStateList.valueOf(TEXT_PRIMARY));
            tv.setCompoundDrawableTintMode(PorterDuff.Mode.SRC_IN);
        }
    }

    private static void styleTabTexts(View node) {
        if (node instanceof TextView tv) {
            int target = tv.isSelected() || (node.getParent() instanceof View p && p.isSelected())
                    ? TEXT_PRIMARY : TEXT_SECONDARY;
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleTabTexts(group.getChildAt(i));
            }
        }
    }

    private static void syncTabLayouts(View node) {
        if (isTabLayout(node)) {
            setTransparentBackgroundIfNeeded(node);
            styleTabIndicator(node);
            styleTabTexts(node);
            return;
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                syncTabLayouts(group.getChildAt(i));
            }
        }
    }

    private static void styleTabIndicator(View tabLayout) {
        try {
            Method setter = tabLayout.getClass().getMethod("setSelectedTabIndicatorColor", int.class);
            setter.invoke(tabLayout, TEXT_PRIMARY);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        whitenDarkPaints(tabLayout);
        if (tabLayout instanceof ViewGroup group && group.getChildCount() > 0) {
            whitenDarkPaints(group.getChildAt(0));
        }
    }

    private static void whitenDarkPaints(View node) {
        List<Field> fields = PAINT_FIELDS.computeIfAbsent(node.getClass(), cls -> {
            List<Field> found = new ArrayList<>();
            for (Class<?> type = cls; type != null && type != View.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Paint.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        found.add(field);
                    }
                }
            }
            return found;
        });
        for (Field field : fields) {
            try {
                if (field.get(node) instanceof Paint p && isDarkAchromatic(p.getColor())) {
                    p.setColor(TEXT_PRIMARY);
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
    }

    private static void setTransparentBackgroundIfNeeded(View node) {
        Drawable bg = node.getBackground();
        if (bg != null && !(bg instanceof ColorDrawable cd && cd.getColor() == Color.TRANSPARENT)) {
            node.setBackground(new ColorDrawable(Color.TRANSPARENT));
        }
    }

    private static void styleBatteryHeader(View node) {
        if (node instanceof TextView tv) {
            String entry = entryName(tv);
            int target = "battery_level_text".equals(entry) ? TEXT_PRIMARY : TEXT_HEADER_MUTED;
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleBatteryHeader(group.getChildAt(i));
            }
        }
    }

    private static void styleCategoryHeader(View node, LockWallpaper wallpaper) {
        if (usesNativeCardForeground(node, wallpaper)) {
            return;
        }
        if (node instanceof TextView tv) {
            String entry = entryName(tv);
            int target = "coui_statusText1".equals(entry) ? TEXT_SECONDARY : TEXT_CATEGORY;
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        } else if (node instanceof ImageView iv && !isAppListPackage(activePackage)) {
            tintMonochromeIconIfNeeded(iv);
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleCategoryHeader(group.getChildAt(i), wallpaper);
            }
        }
    }

    private static boolean isManualCardContainer(View view, String entry) {
        return isManualStandaloneCard(entry) || isManualListContainer(view, entry);
    }

    private static boolean isManualStandaloneCard(String entry) {
        return "layout_all_event".equals(entry)
                || "layout_co_creator".equals(entry)
                || "ota_plan_relative".equals(entry)
                || "community_relative".equals(entry)
                || "account_info".equals(entry)
                || "event_attended_layout".equals(entry)
                || "event_research_layout".equals(entry);
    }

    private static boolean isManualListContainer(View view, String entry) {
        return "other_service_layout".equals(entry)
                || (entry.isEmpty()
                        && view instanceof LinearLayout group
                        && group.getChildCount() > 0
                        && group.getChildAt(0) instanceof TextView
                        && view.getParent() instanceof View parent
                        && "my_co_create_linear".equals(entryName(parent)));
    }

    private static boolean isManualOtherServiceRow(View view) {
        String entry = entryName(view);
        return ("feedbackAgree".equals(entry) || "serviceOnline".equals(entry))
                && view.getParent() instanceof View group
                && "other_service_layout".equals(entryName(group));
    }

    private static boolean usesNativeCardForeground(View view, LockWallpaper wallpaper) {
        if (wallpaper.cardMode() != SurfaceOptions.DEFAULT) {
            return false;
        }
        for (View node = view; node != null; node = node.getParent() instanceof View parent ? parent : null) {
            String entry = entryName(node);
            if (isToolbar(node, entry)
                    || (isManualPackage(activePackage) && "problem_list_title".equals(entry))
                    || (PKG_BATTERY.equals(activePackage)
                            && ("battery_status".equals(entry) || "group_title".equals(entry)))) {
                return false;
            }
            if (isCardContainerView(node)
                    || isInstanceOfName(node, "com.coui.appcompat.searchview.SearchBarBackgroundView")
                    || isInstanceOfName(node, "com.coui.appcompat.searchview.COUISearchBar")
                    || isInstanceOfName(node, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")
                    || (PKG_SECURITY.equals(activePackage) && (isSecurityCard(node, entry)
                            || isTabLayout(node) || "top_error".equals(entry)
                            || "record_spinner_layout".equals(entry) || "spinner_layout".equals(entry)))
                    || (isManualPackage(activePackage) && "question_list".equals(entry))) {
                return true;
            }
        }
        return false;
    }

    private static boolean drawPageChevron(ImageView view, Canvas canvas, String entry) {
        boolean manualArrow = isManualPackage(activePackage) && ("question_item_arrow".equals(entry)
                || (view.getParent() instanceof ViewGroup row && isManualOtherServiceRow(row)
                        && row.indexOfChild(view) == row.getChildCount() - 1));
        boolean securityArrow = PKG_SECURITY.equals(activePackage) && "color_preference_widget_jump".equals(entry);
        if (PKG_SECURITY.equals(activePackage) && view.getParent() instanceof View parent) {
            securityArrow |= "coui_jump".equals(entry) && isInstanceOfName(
                    parent, "com.oplusos.securitypermission.privacy.widget.homepage.TopLevelListSelectedItemLayout");
        }
        if ((!manualArrow && !securityArrow)
                || (view.getDrawable() == null && !"color_preference_widget_jump".equals(entry))) {
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        float x = view.getWidth() / 2f;
        float y = view.getHeight() / 2f;
        float dx = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -3f * density : 3f * density;
        float dy = 6f * density;
        CHEVRON_PATH.reset();
        CHEVRON_PATH.moveTo(x - dx, y - dy);
        CHEVRON_PATH.lineTo(x + dx, y);
        CHEVRON_PATH.lineTo(x - dx, y + dy);
        CHEVRON_PAINT.setStyle(Paint.Style.STROKE);
        CHEVRON_PAINT.setStrokeCap(Paint.Cap.ROUND);
        CHEVRON_PAINT.setStrokeJoin(Paint.Join.ROUND);
        CHEVRON_PAINT.setStrokeWidth(1.5f * density);
        CHEVRON_PAINT.setColor(isEffectivelyDisabled(view) ? TEXT_DISABLED
                : manualArrow ? TEXT_HEADER_MUTED : TEXT_PRIMARY);
        canvas.drawPath(CHEVRON_PATH, CHEVRON_PAINT);
        return true;
    }

    private static void styleCardRow(View node) {
        if (isInstanceOfName(node, "com.coui.appcompat.indicator.COUIPageIndicator")) {
            stylePageIndicator(node);
            return;
        }
        if (isInstanceOfName(node, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")) {
            return;
        }
        if (node instanceof TextView tv) {
            if (tv.getPaint().getShader() == null) {
                int currentColor = tv.getCurrentTextColor();
                if (!isColorfulAccent(currentColor)) {
                    int id = tv.getId();
                    String entry = entryName(tv);
                    boolean secondary = id == android.R.id.summary
                            || SECONDARY_TEXT_ENTRIES.contains(entry)
                            || entry.contains("summary")
                            || entry.endsWith("_time");
                    int target = isEffectivelyDisabled(tv) ? TEXT_DISABLED : secondary ? TEXT_SECONDARY : TEXT_PRIMARY;
                    if (currentColor != target) {
                        tv.setTextColor(target);
                    }
                }
            }
        } else if (node instanceof ImageView iv) {
            String entry = entryName(iv);
            if (ARROW_ICON_ENTRIES.contains(entry)) {
                int target = isEffectivelyDisabled(iv) ? TEXT_DISABLED : TEXT_CATEGORY;
                ColorStateList current = iv.getImageTintList();
                if (current == null || current.getDefaultColor() != target) {
                    iv.setImageTintList(ColorStateList.valueOf(target));
                    iv.setImageTintMode(PorterDuff.Mode.SRC_IN);
                }
            } else {
                tintMonochromeIconIfNeeded(iv);
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleCardRow(group.getChildAt(i));
            }
        }
    }

    private static void styleTextOnly(View node) {
        if (node instanceof TextView tv && tv.getPaint().getShader() == null) {
            int currentColor = tv.getCurrentTextColor();
            if (!isColorfulAccent(currentColor)) {
                String entry = entryName(tv);
                boolean secondary = tv.getId() == android.R.id.summary
                        || SECONDARY_TEXT_ENTRIES.contains(entry)
                        || entry.contains("summary");
                int target = !tv.isEnabled() ? TEXT_DISABLED : secondary ? TEXT_SECONDARY : TEXT_PRIMARY;
                if (currentColor != target) {
                    tv.setTextColor(target);
                }
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleTextOnly(group.getChildAt(i));
            }
        }
    }

    private static boolean isColorfulAccent(int color) {
        if (Color.alpha(color) < 32) {
            return false;
        }
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        return hsv[1] >= 0.35f && hsv[2] >= 0.35f;
    }

    private static boolean isManualCard(View view, String entry) {
        return (entry.startsWith("card_view_") || "question_list".equals(entry))
                && isInstanceOfName(view, "com.coui.appcompat.cardview.COUICardView");
    }

    private static void applyCouiCardViewStyle(View view, LockWallpaper wallpaper) {
        if (wallpaper == null || wallpaper.cardMode() == SurfaceOptions.DEFAULT) {
            return;
        }
        wallpaper.observeView(view);
        ensureCardMethods(view.getClass());
        int targetColor = wallpaper.cardMode() == SurfaceOptions.COLOR
                ? (0xff000000 | wallpaper.surfaceColor())
                : isManualPackage(activePackage) ? Color.TRANSPARENT : 0x1FFFFFFF;
        try {
            boolean needsColorUpdate = true;
            if (cardGetBgColor != null) {
                Object current = cardGetBgColor.invoke(view);
                if (current instanceof ColorStateList list && list.getDefaultColor() == targetColor) {
                    needsColorUpdate = false;
                }
            }
            if (needsColorUpdate && cardSetBgColor != null) {
                cardSetBgColor.invoke(view, targetColor);
            }
            if (cardGetElevation != null && cardSetElevation != null
                    && cardGetElevation.invoke(view) instanceof Float elevation && elevation > 0f) {
                cardSetElevation.invoke(view, 0f);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        if (view.getStateListAnimator() != null) {
            view.setStateListAnimator(null);
        }
        styleCardRow(view);
    }

    private static void ensureCardMethods(Class<?> viewClass) {
        if (cardMethodsResolved) {
            return;
        }
        Class<?> cardClass = null;
        for (Class<?> type = viewClass; type != null && type != ViewGroup.class; type = type.getSuperclass()) {
            if ("com.coui.appcompat.cardview.COUICardView".equals(type.getName())) {
                cardClass = type;
                break;
            }
        }
        if (cardClass != null) {
            try {
                cardGetRadius = GlassModule.exact(cardClass, "getRadius");
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Method m = cardClass.getDeclaredMethod("getCardBackgroundColor");
                m.setAccessible(true);
                cardGetBgColor = m;
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Method m = cardClass.getDeclaredMethod("setCardBackgroundColor", int.class);
                m.setAccessible(true);
                cardSetBgColor = m;
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Method m = cardClass.getDeclaredMethod("getCardElevation");
                m.setAccessible(true);
                cardGetElevation = m;
            } catch (NoSuchMethodException ignored) {
            }
            try {
                Method m = cardClass.getDeclaredMethod("setCardElevation", float.class);
                m.setAccessible(true);
                cardSetElevation = m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        cardMethodsResolved = true;
    }

    private static boolean isPreferenceCategoryRow(View node, String entry) {
        return "category_root".equals(entry)
                || (isInstanceOfName(node, "com.coui.appcompat.preference.COUICustomLinearLayoutForPreference")
                    && !CardAppearance.isCardListView(node)
                    && !"customLinearLayoutForList".equals(entry));
    }

    private static boolean isAppBarStatusBarView(View view) {
        if (!(view.getParent() instanceof View parent) || !isAppBar(parent, entryName(parent))) {
            return false;
        }
        if (view instanceof ImageView && view.getId() == View.NO_ID) {
            return true;
        }
        String entry = entryName(view);
        if (isToolbar(view, entry) || isTabLayout(view) || isBlurOverlay(view, entry)
                || isInstanceOfName(view, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")
                || view instanceof TextView) {
            return false;
        }
        if (entry.contains("status_bar") || entry.contains("statusbar") || "statusBar".equals(entry)) {
            return true;
        }
        if (view instanceof ViewGroup vg && vg.getChildCount() > 0) {
            return false;
        }
        return view.getTop() == 0 && view.getBottom() >= 48 && view.getBottom() <= 240;
    }

    private static boolean isStandaloneStatusBarView(View view, String entry) {
        if (view instanceof TextView || view instanceof ViewGroup) {
            return false;
        }
        if (entry.contains("status_bar") || entry.contains("statusbar") || "statusBar".equals(entry)) {
            return true;
        }
        if (view.getWidth() <= 0 || view.getHeight() < 60 || view.getHeight() > 220) {
            return false;
        }
        View root = view.getRootView();
        if (root == null || root.getWidth() <= 0 || view.getWidth() < root.getWidth() - 8) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationInWindow(loc);
        return loc[1] == 0;
    }

    private static boolean isBlurOverlay(View view, String entry) {
        return "blur_overlay".equals(entry)
                || isInstanceOfName(view, "com.coui.appcompat.toolbar.AppBarBlurOverlayView");
    }

    private static boolean isAppBar(View view, String entry) {
        return "appbar_layout".equals(entry)
                || "main_app_bar_layout".equals(entry)
                || "appbar".equals(entry) && isAccountPackage(activePackage)
                || "abl".equals(entry) && PKG_CLOUD.equals(activePackage)
                || "actionBarLayout".equals(entry) && PKG_WALLET.equals(activePackage)
                || isInstanceOfName(view, "com.google.android.material.appbar.COUIAppBarLayout")
                || isInstanceOfName(view, "com.google.android.material.appbar.AppBarLayout");
    }

    private static boolean isToolbar(View view, String entry) {
        return "toolbar".equals(entry)
                || isInstanceOfName(view, "androidx.appcompat.widget.Toolbar");
    }

    private static boolean isTabLayout(View view) {
        return isInstanceOfName(view, "com.coui.appcompat.tablayout.COUITabLayout")
                || isInstanceOfName(view, "com.google.android.material.tabs.TabLayout");
    }

    private static boolean isTransparentClass(View view) {
        for (Class<?> type = view.getClass(); type != null && type != ViewGroup.class && type != View.class;
                type = type.getSuperclass()) {
            if (TRANSPARENT_CLASSES.contains(type.getName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInstanceOfName(View view, String className) {
        for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
            if (className.equals(type.getName())) {
                return true;
            }
        }
        return false;
    }

    private static String entryName(View view) {
        int id = view.getId();
        if (id == View.NO_ID || id == 0) {
            return "";
        }
        String cached = ID_NAMES.get(id);
        if (cached != null) {
            return cached;
        }
        String resolved = "";
        try {
            resolved = view.getResources().getResourceEntryName(id);
        } catch (RuntimeException ignored) {
        }
        ID_NAMES.put(id, resolved);
        return resolved;
    }

    private static boolean isTrackedWindow(View view) {
        if (view == null) {
            return false;
        }
        synchronized (WINDOWS) {
            return WINDOWS.containsKey(view.getRootView());
        }
    }

    private static boolean drawHeaderBackdrop(Canvas canvas, View view, LockWallpaper wallpaper) {
        return wallpaper.drawInWindow(canvas, view, isNight(view.getResources()));
    }

    private static LockWallpaper ensureWallpaper(Context context) {
        LockWallpaper current = lockWallpaper;
        if (current == null) {
            Context app = context.getApplicationContext();
            current = new LockWallpaper(app != null ? app : context, false);
            current.onAccentChanged(() -> {
                synchronized (MANUAL_WEB_INJECTED) {
                    MANUAL_WEB_INJECTED.clear();
                }
            });
            lockWallpaper = current;
        }
        return current;
    }

    private static boolean isNight(Resources resources) {
        return ThemeBackgrounds.systemNight(resources);
    }

    private static boolean isActivityContext(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) {
                return shouldStyleActivity(activity);
            }
            Context base = wrapper.getBaseContext();
            if (base == context) {
                return false;
            }
            context = base;
        }
        return false;
    }

    private static final class StatusBarScrim extends DrawableWrapper {
        private final View owner;

        private StatusBarScrim(View owner, Drawable original) {
            super(original);
            this.owner = owner;
        }

        @Override
        public void draw(Canvas canvas) {
            if (isTrackedWindow(owner) && isActivityContext(owner.getContext())) {
                LockWallpaper wallpaper = ensureWallpaper(owner.getContext());
                if (wallpaper.pageWallpaperReady()) {
                    Rect bounds = getBounds();
                    if (!bounds.isEmpty()) {
                        int save = canvas.save();
                        try {
                            canvas.clipRect(bounds);
                            wallpaper.drawInWindow(canvas, owner, isNight(owner.getResources()));
                        } finally {
                            canvas.restoreToCount(save);
                        }
                    }
                    return;
                }
            }
            super.draw(canvas);
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }

    private static void installAppBarStatusScrimHooks(ClassLoader loader) {
        XC_MethodHook scrimHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] instanceof Drawable original && !(original instanceof StatusBarScrim)) {
                    param.args[0] = new StatusBarScrim((View) param.thisObject, original);
                }
            }
        };
        XC_MethodHook keepDrawable = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!PKG_SECURITY.equals(activePackage)
                        && !param.hasThrowable() && param.thisObject instanceof View view
                        && isTrackedWindow(view)) {
                    LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                    if (wallpaper.pageWallpaperReady()) {
                        if (view.willNotDraw()) {
                            view.setWillNotDraw(false);
                        }
                        if (view.getBackground() == null) {
                            view.setBackground(new ColorDrawable(Color.TRANSPARENT));
                        }
                        if (!isThirdBatch() && view instanceof ViewGroup group) {
                            if (isToolbar(view, entryName(view))) {
                                styleToolbarChildren(group);
                            } else if (!isAppListPackage(activePackage)) {
                                for (int i = 0; i < group.getChildCount(); i++) {
                                    View child = group.getChildAt(i);
                                    if (isAppBarStatusBarView(child)) {
                                        if (child.willNotDraw()) {
                                            child.setWillNotDraw(false);
                                        }
                                        if (child.getBackground() == null) {
                                            child.setBackground(new ColorDrawable(Color.TRANSPARENT));
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        };
        for (String name : new String[] {
                "com.google.android.material.appbar.COUIAppBarLayout",
                "com.google.android.material.appbar.AppBarLayout",
                "com.coui.appcompat.toolbar.COUIToolbar",
                "androidx.appcompat.widget.Toolbar"
        }) {
            try {
                Class<?> headerClass = GlassModule.load(loader, name);
                try {
                    Method setter = headerClass.getDeclaredMethod("setStatusBarForeground", Drawable.class);
                    setter.setAccessible(true);
                    GlassModule.addHook(new ArrayList<>(), setter, scrimHook);
                } catch (NoSuchMethodException ignored) {
                }
                try {
                    Method updateWillNotDraw = headerClass.getDeclaredMethod("updateWillNotDraw");
                    updateWillNotDraw.setAccessible(true);
                    GlassModule.addHook(new ArrayList<>(), updateWillNotDraw, keepDrawable);
                } catch (NoSuchMethodException ignored) {
                }
                try {
                    Method onLayout = headerClass.getDeclaredMethod("onLayout",
                            boolean.class, int.class, int.class, int.class, int.class);
                    onLayout.setAccessible(true);
                    GlassModule.addHook(new ArrayList<>(), onLayout, keepDrawable);
                } catch (NoSuchMethodException ignored) {
                }
            } catch (ClassNotFoundException ignored) {
            } catch (RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
    }

    private static void stylePageIndicator(View node) {
        synchronized (STYLED_INDICATORS) {
            if (STYLED_INDICATORS.containsKey(node)) {
                return;
            }
            STYLED_INDICATORS.put(node, Boolean.TRUE);
        }
        if (!indicatorMethodsResolved) {
            try {
                indicatorSetTraceColor = GlassModule.exact(node.getClass(), "setTraceDotColor", int.class);
            } catch (NoSuchMethodException ignored) {
            }
            try {
                indicatorSetDotsColor = GlassModule.exact(node.getClass(), "setPageIndicatorDotsColor", int.class);
            } catch (NoSuchMethodException ignored) {
            }
            indicatorMethodsResolved = true;
        }
        try {
            if (indicatorSetTraceColor != null) {
                indicatorSetTraceColor.invoke(node, TEXT_PRIMARY);
            }
            if (indicatorSetDotsColor != null) {
                indicatorSetDotsColor.invoke(node, INDICATOR_UNSELECTED);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private static boolean containsSegmentButton(ViewGroup group) {
        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (isInstanceOfName(child, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")) {
                return true;
            }
            if (child instanceof ViewGroup nested) {
                int innerCount = nested.getChildCount();
                for (int j = 0; j < innerCount; j++) {
                    if (isInstanceOfName(nested.getChildAt(j),
                            "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isBatteryChartGroup(ViewGroup group) {
        if (containsSegmentButton(group)) {
            return true;
        }
        String firstChildEntry = entryName(group.getChildAt(0));
        return "battery_ui_use_time_layout".equals(firstChildEntry)
                || "usage_graph".equals(firstChildEntry)
                || "group_title".equals(firstChildEntry);
    }

    private static void whitenChartPaints(View node) {
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                whitenChartPaints(group.getChildAt(i));
            }
            return;
        }
        if (node instanceof TextView || node instanceof ImageView
                || !node.getClass().getName().startsWith("com.oplus.powermanager.")) {
            return;
        }
        List<Field> fields = PAINT_FIELDS.computeIfAbsent(node.getClass(), cls -> {
            List<Field> found = new ArrayList<>();
            for (Class<?> type = cls; type != null && type != View.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Paint.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        found.add(field);
                    }
                }
            }
            return found;
        });
        for (Field field : fields) {
            try {
                if (field.get(node) instanceof Paint p
                        && p.getStyle() != Paint.Style.STROKE
                        && isDarkAchromatic(p.getColor())) {
                    p.setColor(TEXT_HEADER_MUTED);
                }
            } catch (IllegalAccessException | RuntimeException ignored) {
            }
        }
    }

    private static int resolveDarkTextTarget(TextView tv) {
        for (ViewParent parent = tv.getParent(); parent instanceof View p; parent = parent.getParent()) {
            if (isInstanceOfName(p, "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout")) {
                return tv.isSelected() || (tv.getParent() instanceof View vp && vp.isSelected())
                        ? TEXT_PRIMARY : TEXT_CATEGORY;
            }
            if (isCardContainerView(p)) {
                if (isEffectivelyDisabled(tv)) {
                    return TEXT_DISABLED;
                }
                return isSecondaryText(tv) ? TEXT_SECONDARY : TEXT_PRIMARY;
            }
        }
        float spThreshold = 18f * tv.getResources().getDisplayMetrics().scaledDensity;
        return tv.getTextSize() >= spThreshold ? TEXT_PRIMARY : TEXT_CATEGORY;
    }

    private static boolean isCardContainerView(View p) {
        String entry = entryName(p);
        if (CardAppearance.isCardListView(p)
                || isInstanceOfName(p, "com.coui.appcompat.cardview.COUICardView")
                || isInstanceOfName(p, "com.coui.appcompat.tips.def.COUIDefaultTopTipsView")
                || isInstanceOfName(p, "com.oplusos.securitypermission.privacy.widget.LinearLayoutWithCard")
                || isInstanceOfName(p, "com.oplus.linker.entrance.ui.view.CornerFrameLayout")
                || entry.startsWith("entrance_card_")
                || (PKG_LINKER.equals(activePackage) && isLinkerGuideCard(p))
                || (PKG_WIRELESS.equals(activePackage) && isWirelessDetailActionCard(p, entry))
                || (isManualPackage(activePackage) && isManualCardContainer(p, entry))) {
            return true;
        }
        return PKG_BATTERY.equals(activePackage) && p instanceof ViewGroup vg && vg.getChildCount() > 0
                && isBatteryChartGroup(vg);
    }

    private static boolean isLinkerGuideCard(View view) {
        return view instanceof LinearLayout group && group.getChildCount() > 0
                && "guide_viewpager".equals(entryName(group.getChildAt(0)));
    }

    private static boolean isLinkerCarouselCard(View view) {
        return isInstanceOfName(view, "com.coui.appcompat.cardview.COUICardView")
                && view instanceof ViewGroup group && group.getChildCount() > 0
                && "carousel_image".equals(entryName(group.getChildAt(0)));
    }

    private static void clearLinkerCarouselCards(View node) {
        if (isLinkerCarouselCard(node)) {
            clearCouiCardSurface(node);
            return;
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                clearLinkerCarouselCards(group.getChildAt(i));
            }
        }
    }

    private static boolean isLinkerSupportAppCard(View view) {
        if (!isInstanceOfName(view, "com.coui.appcompat.cardview.COUICardView")
                || !(view instanceof ViewGroup card) || card.getChildCount() == 0
                || !(card.getChildAt(0) instanceof ViewGroup content) || content.getChildCount() < 2) {
            return false;
        }
        View top = content.getChildAt(0);
        View bottom = content.getChildAt(1);
        return top instanceof ViewGroup topGroup && topGroup.getChildCount() > 0
                && "image_bg".equals(entryName(topGroup.getChildAt(0)))
                && bottom instanceof ViewGroup bottomGroup && bottomGroup.getChildCount() > 0
                && "name".equals(entryName(bottomGroup.getChildAt(0)));
    }

    private static void styleLinkerSupportAppCard(View card, LockWallpaper wallpaper) {
        applyCouiCardViewStyle(card, wallpaper);
        if (card instanceof ViewGroup outer && outer.getChildCount() > 0
                && outer.getChildAt(0) instanceof ViewGroup content && content.getChildCount() >= 2) {
            if (DarkSurfaceColors.isLightNeutralBackground(content)) {
                setTransparentBackgroundIfNeeded(content);
            }
            View top = content.getChildAt(0);
            if (top instanceof ViewGroup topGroup && topGroup.getChildCount() > 0) {
                View imageBg = topGroup.getChildAt(0);
                if ("image_bg".equals(entryName(imageBg)) && imageBg.getAlpha() > 0.35f) {
                    imageBg.setAlpha(0.28f);
                }
            }
            View bottom = content.getChildAt(1);
            if (DarkSurfaceColors.isLightNeutralBackground(bottom)) {
                setTransparentBackgroundIfNeeded(bottom);
            }
        }
    }

    private static void restoreLinkerSupportAppCard(View card) {
        if (card instanceof ViewGroup outer && outer.getChildCount() > 0
                && outer.getChildAt(0) instanceof ViewGroup content && content.getChildCount() > 0
                && content.getChildAt(0) instanceof ViewGroup topGroup && topGroup.getChildCount() > 0) {
            View imageBg = topGroup.getChildAt(0);
            if ("image_bg".equals(entryName(imageBg)) && imageBg.getAlpha() < 1f) {
                imageBg.setAlpha(1f);
            }
        }
    }

    private static void clearCouiCardSurface(View view) {
        ensureCardMethods(view.getClass());
        try {
            boolean needsColorUpdate = true;
            if (cardGetBgColor != null) {
                Object current = cardGetBgColor.invoke(view);
                if (current instanceof ColorStateList list && list.getDefaultColor() == Color.TRANSPARENT) {
                    needsColorUpdate = false;
                }
            }
            if (needsColorUpdate && cardSetBgColor != null) {
                cardSetBgColor.invoke(view, Color.TRANSPARENT);
            }
            if (cardGetElevation != null && cardSetElevation != null
                    && cardGetElevation.invoke(view) instanceof Float elevation && elevation > 0f) {
                cardSetElevation.invoke(view, 0f);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        if (view.getStateListAnimator() != null) {
            view.setStateListAnimator(null);
        }
    }

    private static boolean isSecondaryText(TextView tv) {
        int id = tv.getId();
        String entry = entryName(tv);
        return id == android.R.id.summary
                || SECONDARY_TEXT_ENTRIES.contains(entry)
                || entry.contains("summary")
                || entry.endsWith("_time");
    }

    private static boolean isDarkAchromatic(int color) {
        if (Color.alpha(color) < 32 || isColorfulAccent(color)) {
            return false;
        }
        float luminance = (0.299f * Color.red(color)
                + 0.587f * Color.green(color)
                + 0.114f * Color.blue(color)) / 255f;
        return luminance < 0.45f;
    }

    private static boolean isEffectivelyDisabled(View v) {
        if (v.isEnabled()) {
            return false;
        }
        if (PKG_LINKER.equals(activePackage)) {
            for (ViewParent parent = v.getParent(); parent instanceof View p; parent = parent.getParent()) {
                if (entryName(p).startsWith("entrance_card_")) {
                    return !p.isEnabled();
                }
                if (isCardContainerView(p)) {
                    break;
                }
            }
        }
        return true;
    }

    private static void tintMonochromeIconIfNeeded(ImageView iv) {
        if (iv.getWidth() <= 0 || iv.getHeight() <= 0 || PKG_WELLBEING.equals(activePackage)) {
            return;
        }
        String className = iv.getClass().getName();
        if (className.contains("RedDot") || className.contains("EffectiveAnimationView")) {
            return;
        }
        String entry = entryName(iv);
        if ("app_icon".equals(entry) || "image".equals(entry) || isInsideExcludedIconContainer(iv)) {
            return;
        }
        float density = iv.getResources().getDisplayMetrics().density;
        float maxIconDp = PKG_WIRELESS.equals(activePackage) ? 96f : 56f;
        if (Math.max(iv.getWidth(), iv.getHeight()) / density > maxIconDp) {
            return;
        }
        if (PKG_BATTERY.equals(activePackage)
                && entry.startsWith("battery_mode_") && entry.endsWith("_icon")) {
            if (iv.isSelected() || (iv.getParent() instanceof View p && p.isSelected())) {
                if (TINTED_ICON_DRAWABLES.remove(iv) != null) {
                    iv.setImageTintList(null);
                }
                return;
            }
        }
        Drawable d = iv.getDrawable();
        if (d == null) {
            return;
        }
        boolean muted = ARROW_ICON_ENTRIES.contains(entry)
                || entry.contains("arrow")
                || entry.contains("jump")
                || entry.contains("info")
                || entry.contains("detail")
                || entry.contains("tips")
                || isInsideWidgetFrame(iv);
        int target = isEffectivelyDisabled(iv) ? TEXT_DISABLED : muted ? TEXT_CATEGORY : ICON_PRIMARY;
        Drawable current = d.getCurrent();
        Drawable previousTinted = TINTED_ICON_DRAWABLES.get(iv);
        if (previousTinted == current && iv.getImageTintList() != null) {
            ColorStateList applied = iv.getImageTintList();
            if (applied.getColorForState(iv.getDrawableState(), applied.getDefaultColor()) != target) {
                iv.setImageTintList(ColorStateList.valueOf(target));
            }
            return;
        }
        if (previousTinted != null && previousTinted != current) {
            TINTED_ICON_DRAWABLES.remove(iv);
            iv.setImageTintList(null);
        }
        ColorStateList existing = iv.getImageTintList();
        boolean darkExisting = false;
        if (existing != null) {
            int color = existing.getColorForState(iv.getDrawableState(), existing.getDefaultColor());
            if (isColorfulAccent(color) || !isDarkAchromatic(color)) {
                return;
            }
            darkExisting = true;
        }
        if (!darkExisting && !isMonochromeDarkDrawable(current)) {
            return;
        }
        iv.setImageTintList(ColorStateList.valueOf(target));
        iv.setImageTintMode(PorterDuff.Mode.SRC_IN);
        TINTED_ICON_DRAWABLES.put(iv, current);
    }

    private static boolean isInsideExcludedIconContainer(ImageView iv) {
        for (ViewParent parent = iv.getParent(); parent instanceof View p; parent = parent.getParent()) {
            String entry = entryName(p);
            if ("sipper_list".equals(entry) || "app_icon_layout".equals(entry)
                    || "show_on_lock_screen".equals(entry) || "show_on_banner".equals(entry)
                    || isToolbar(p, entry)
                    || isInstanceOfName(p, "com.coui.appcompat.bottomfloatingnavigationbar.BaseBottomFloatingMenuView")
                    || isInstanceOfName(p, "com.coui.appcompat.searchview.SearchBarBackgroundView")) {
                return true;
            }
            if ("recycler_view".equals(entry)) {
                return false;
            }
        }
        return false;
    }

    private static boolean isInsideWidgetFrame(ImageView iv) {
        for (ViewParent parent = iv.getParent(); parent instanceof View p; parent = parent.getParent()) {
            if (p.getId() == android.R.id.widget_frame) {
                return true;
            }
            if (CardAppearance.isCardListView(p)) {
                return false;
            }
        }
        return false;
    }

    private static boolean isMonochromeDarkDrawable(Drawable drawable) {
        return DarkSurfaceColors.isMonochromeDarkDrawable(drawable);
    }

    private static boolean isWirelessDetailActionCard(View view, String entry) {
        if (CardAppearance.isCardListView(view) || isToolbar(view, entry) || isAppBar(view, entry)
                || isRecyclerView(view) || view instanceof EditText
                || view instanceof android.widget.CompoundButton) {
            return false;
        }
        boolean hasCardSurface = view.getBackground() != null
                || isInstanceOfName(view, "com.coui.appcompat.cardview.COUICardView");
        if (!hasCardSurface) {
            return false;
        }
        boolean nameMatch = "button1".equals(entry) || "button2".equals(entry)
                || "button3".equals(entry) || "button4".equals(entry)
                || "button1_frame".equals(entry) || "button2_frame".equals(entry)
                || "button3_frame".equals(entry) || "button4_frame".equals(entry)
                || entry.contains("action_button") || entry.contains("action_btn")
                || entry.contains("wifi_detail_button") || entry.contains("detail_btn");
        if (nameMatch) {
            if (view.getParent() instanceof View parent
                    && isWirelessDetailActionCard(parent, entryName(parent))) {
                return false;
            }
            return true;
        }
        if (!(view instanceof TextView) && !(view instanceof ViewGroup)) {
            return false;
        }
        float density = view.getResources().getDisplayMetrics().density;
        float wDp = view.getWidth() / density;
        float hDp = view.getHeight() / density;
        if (wDp < 68f || wDp > 180f || hDp < 54f || hDp > 130f) {
            return false;
        }
        if (!(view.getParent() instanceof LinearLayout parent)
                || parent.getOrientation() != LinearLayout.HORIZONTAL) {
            return false;
        }
        int matchingSiblings = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View sibling = parent.getChildAt(i);
            if (sibling.getVisibility() != View.VISIBLE) {
                continue;
            }
            float sw = sibling.getWidth() / density;
            float sh = sibling.getHeight() / density;
            if (sw >= 68f && sw <= 180f && sh >= 54f && sh <= 130f
                    && Math.abs(sw - wDp) <= 12f && Math.abs(sh - hDp) <= 8f) {
                matchingSiblings++;
            }
        }
        if (matchingSiblings < 2 || matchingSiblings > 4) {
            return false;
        }
        for (ViewParent ancestor = parent.getParent(); ancestor instanceof View v; ancestor = v.getParent()) {
            if (isRecyclerView(v) || "recycler_view".equals(entryName(v))) {
                return true;
            }
        }
        return false;
    }

    private static void tintTextViewCompoundDrawables(TextView tv) {
        int target = isEffectivelyDisabled(tv) ? TEXT_DISABLED : ICON_PRIMARY;
        boolean foundDark = false;
        for (Drawable[] set : new Drawable[][] { tv.getCompoundDrawablesRelative(), tv.getCompoundDrawables() }) {
            for (Drawable d : set) {
                if (d != null && isMonochromeDarkDrawable(d.getCurrent())) {
                    foundDark = true;
                    break;
                }
            }
            if (foundDark) {
                break;
            }
        }
        if (!foundDark) {
            return;
        }
        ColorStateList current = tv.getCompoundDrawableTintList();
        if (current == null || current.getDefaultColor() != target) {
            tv.setCompoundDrawableTintList(ColorStateList.valueOf(target));
            tv.setCompoundDrawableTintMode(PorterDuff.Mode.SRC_IN);
        }
    }

    private static void installBottomFloatingNavGlass(ClassLoader loader) {
        try {
            String menuClass = "com.coui.appcompat.bottomfloatingnavigationbar.BaseBottomFloatingMenuView";
            if (PKG_CLOUD.equals(activePackage)) {
                Class<?> cloudMenu = null;
                try {
                    cloudMenu = GlassModule.load(loader, menuClass);
                } catch (ClassNotFoundException ignored) {
                }
                installCloudFloatingNav(cloudMenu, loader);
                return;
            }
            Class<?> menu = GlassModule.load(loader, menuClass);
            Field drawableMode = null;
            try {
                drawableMode = GlassModule.field(menu, "mIsDrawableMaterialEffect");
            } catch (NoSuchFieldException ignored) {
            }
            Field boundsField = GlassModule.field(menu, "mBackgroundBounds");
            Field maskField = GlassModule.field(menu, "mBackgroundPath");
            Method blur = null;
            try {
                blur = GlassModule.exact(menu, "updateBlurEffect");
            } catch (NoSuchMethodException ignored) {
            }
            Method drawableEffect = null;
            try {
                drawableEffect = GlassModule.exact(menu, "setIsDrawableMaterialEffect", boolean.class);
            } catch (NoSuchMethodException ignored) {
            }
            Method drawStroke = GlassModule.exact(menu, "drawPanelStroke", Canvas.class);
            Method shadow = null;
            try {
                shadow = GlassModule.exact(menu, "updateOuterShadow");
            } catch (NoSuchMethodException ignored) {
            }
            Method panelBackground = null;
            try {
                panelBackground = GlassModule.exact(menu, "applyPanelBackground");
            } catch (NoSuchMethodException ignored) {
            }
            Method setItemsTitleTextColor = null;
            try {
                setItemsTitleTextColor = GlassModule.exact(menu, "setItemsTitleTextColor", ColorStateList.class);
            } catch (NoSuchMethodException ignored) {
            }

            final Field fDrawableMode = drawableMode;
            final Method fDrawableEffect = drawableEffect;
            final Method fSetItemsTitleTextColor = setItemsTitleTextColor;

            WeakHashMap<View, Boolean> originalModes = new WeakHashMap<>();
            WeakHashMap<View, Boolean> textStyled = new WeakHashMap<>();
            ColorStateList navTextColors = new ColorStateList(
                    new int[][] { new int[] { android.R.attr.state_selected }, new int[0] },
                    new int[] { TEXT_PRIMARY, TEXT_HEADER_MUTED });

            XC_MethodHook useDrawnBackground = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    View view = (View) param.thisObject;
                    if (!isTrackedWindow(view)) {
                        return;
                    }
                    LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                    if (fDrawableEffect != null && fDrawableEffect.equals(param.method)) {
                        if (wallpaper.pageWallpaperReady()) {
                            originalModes.put(view, (Boolean) param.args[0]);
                            param.args[0] = true;
                        } else {
                            originalModes.remove(view);
                        }
                    } else if (fDrawableMode != null) {
                        if (wallpaper.pageWallpaperReady()) {
                            originalModes.putIfAbsent(view, fDrawableMode.getBoolean(view));
                            fDrawableMode.setBoolean(view, true);
                        } else {
                            Boolean original = originalModes.remove(view);
                            if (original != null) {
                                fDrawableMode.setBoolean(view, original);
                            }
                        }
                    }
                }
            };
            if (fDrawableEffect != null) {
                GlassModule.addHook(new ArrayList<>(), fDrawableEffect, useDrawnBackground);
            }
            if (blur != null && fDrawableMode != null) {
                GlassModule.addHook(new ArrayList<>(), blur, useDrawnBackground);
            }
            if (shadow != null) {
                GlassModule.addHook(new ArrayList<>(), shadow, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        View view = (View) param.thisObject;
                        if (isTrackedWindow(view) && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                            view.setElevation(0f);
                            param.setResult(null);
                        }
                    }
                });
            }
            if (panelBackground != null) {
                GlassModule.addHook(new ArrayList<>(), panelBackground, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable() && param.thisObject instanceof View view
                                && isTrackedWindow(view) && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                            int start = view.getPaddingStart();
                            int top = view.getPaddingTop();
                            int end = view.getPaddingEnd();
                            int bottom = view.getPaddingBottom();
                            if (view.getBackground() != null) {
                                view.setBackground(null);
                                view.setPaddingRelative(start, top, end, bottom);
                            }
                        }
                    }
                });
            }
            GlassModule.addHook(new ArrayList<>(), drawStroke, new XC_MethodHook() {
                private final Rect area = new Rect();

                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    View view = (View) param.thisObject;
                    if (!isTrackedWindow(view)) {
                        return;
                    }
                    LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                    if (!wallpaper.pageWallpaperReady()) {
                        return;
                    }
                    RectF rect = (RectF) boundsField.get(view);
                    Path path = (Path) maskField.get(view);
                    param.setResult(null);
                    if (rect == null || rect.isEmpty() || path == null || path.isEmpty()) {
                        return;
                    }
                    rect.roundOut(area);
                    if (!area.intersect(0, 0, view.getWidth(), view.getHeight())) {
                        return;
                    }
                    Canvas canvas = (Canvas) param.args[0];
                    LiquidGlass.drawLiquidCapsule(canvas, view, wallpaper, area, path, area.height() * .5f);
                    if (fSetItemsTitleTextColor != null && textStyled.put(view, Boolean.TRUE) == null) {
                        try {
                            fSetItemsTitleTextColor.invoke(view, navTextColors);
                        } catch (ReflectiveOperationException | RuntimeException ignored) {
                        }
                    }
                    tintFloatingNavItems(view);
                }
            });
            Method drawMenu = GlassModule.exact(menu, "onDraw", Canvas.class);
            GlassModule.deoptimizeIfAvailable(drawMenu);
            try {
                GlassModule.deoptimizeIfAvailable(GlassModule.exact(menu, "onAttachedToWindow"));
            } catch (NoSuchMethodException ignored) {
            }
            if (blur != null) {
                GlassModule.deoptimizeIfAvailable(blur);
            }
            try {
                GlassModule.deoptimizeIfAvailable(GlassModule.exact(menu, "refreshThemeAppearance"));
            } catch (NoSuchMethodException ignored) {
            }

            try {
                installFloatingNavIconTint(loader, menu);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                if (!PKG_CLOUD.equals(activePackage) || !(unavailable instanceof ClassNotFoundException)) {
                    XposedBridge.log(unavailable);
                }
            }
            Class<?> bar = GlassModule.load(loader,
                    "com.coui.appcompat.bottomfloatingnavigationbar.COUIBottomFloatingNavigationBar");
            Method clear = GlassModule.exact(bar, "clearMeltBallParams");
            Method merge = GlassModule.exact(bar, "setMeltBallParams");
            Method drawOrder = GlassModule.exact(bar, "setMeltBallDrawOrder");
            GlassModule.addHook(new ArrayList<>(), merge, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    View view = (View) param.thisObject;
                    if (isTrackedWindow(view) && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                        clear.invoke(view);
                        param.setResult(null);
                    }
                }
            });
            GlassModule.addHook(new ArrayList<>(), drawOrder, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (isTrackedWindow(view) && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                        param.setResult(null);
                    }
                }
            });
            try {
                GlassModule.deoptimizeIfAvailable(
                        GlassModule.exact(bar, "applyExpansionViewMeltBallState", boolean.class));
            } catch (NoSuchMethodException ignored) {
            }
        } catch (ClassNotFoundException unavailable) {
            if (!PKG_CLOUD.equals(activePackage)) {
                XposedBridge.log(unavailable);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static void installCloudProgressDrawHook(Class<?> type) {
        for (Class<?> owner = type; owner != TextView.class; owner = owner.getSuperclass()) {
            Method draw;
            try {
                draw = GlassModule.exact(owner, "onDraw", Canvas.class);
            } catch (NoSuchMethodException ignored) {
                continue;
            }
            if (!HOOKED_CLOUD_PROGRESS.add(draw)) {
                return;
            }
            try {
                GlassModule.addHook(new ArrayList<>(), draw, new XC_MethodHook() {
                    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    private final Paint.FontMetrics metrics = new Paint.FontMetrics();

                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        TextView view = (TextView) param.thisObject;
                        if (!"widget_progress".equals(entryName(view)) || !cloudSurfaceActive(view)) {
                            return;
                        }
                        CharSequence label = resolveCloudProgressLabel(view);
                        if (label == null || label.length() == 0) {
                            return;
                        }
                        Canvas canvas = (Canvas) param.args[0];
                        drawCloudFill(view, canvas, lockWallpaper,
                                view.isPressed() ? CLOUD_PILL_PRESSED : CLOUD_PILL_FILL, view.getHeight() / 2f);
                        textPaint.setColor(TEXT_PRIMARY);
                        textPaint.setTextAlign(Paint.Align.CENTER);
                        textPaint.setTextSize(view.getTextSize());
                        textPaint.setTypeface(view.getTypeface());
                        textPaint.getFontMetrics(metrics);
                        float baseline = (view.getHeight() - metrics.ascent - metrics.descent) / 2f;
                        canvas.drawText(label, 0, label.length(), view.getScrollX() + view.getWidth() / 2f,
                                view.getScrollY() + baseline, textPaint);
                        param.setResult(null);
                    }
                });
                GlassModule.deoptimizeIfAvailable(draw);
            } catch (RuntimeException | LinkageError unavailable) {
                HOOKED_CLOUD_PROGRESS.remove(draw);
                XposedBridge.log(unavailable);
            }
            return;
        }
    }

    private static CharSequence resolveCloudProgressLabel(TextView view) {
        CharSequence direct = view.getText();
        if (direct != null && direct.length() > 0) {
            return direct;
        }
        String[] candidates = {"mTextView", "mText", "mDefaultText"};
        for (Class<?> type = view.getClass(); type != null && type != TextView.class; type = type.getSuperclass()) {
            for (String fieldName : candidates) {
                try {
                    Field field = type.getDeclaredField(fieldName);
                    field.setAccessible(true);
                    Object value = field.get(view);
                    if (value instanceof CharSequence seq && seq.length() > 0) {
                        return seq;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            }
        }
        CharSequence description = view.getContentDescription();
        return description != null && description.length() > 0 ? description : null;
    }

    private static void installCloudFloatingNav(Class<?> menu, ClassLoader loader)
            throws ReflectiveOperationException {
        Field backgroundBounds = null;
        if (menu != null) {
            try {
                backgroundBounds = GlassModule.field(menu, "mBackgroundBounds");
            } catch (NoSuchFieldException ignored) {
            }
        }
        Field nativeBounds = backgroundBounds;
        XC_MethodHook suppressPanel = new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject instanceof View view && isCloudMenu(view, menu) && cloudSurfaceActive(view)) {
                    param.setResult(null);
                }
            }
        };
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(View.class, "drawBackground", Canvas.class),
                suppressPanel);
        Method frameworkDraw = GlassModule.exact(View.class, "draw", Canvas.class);
        Method dispatch = GlassModule.exact(ViewGroup.class, "dispatchDraw", Canvas.class);
        XC_MethodHook drawCapsule = new XC_MethodHook() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF capsule = new RectF();
            private final RectF selectedPill = new RectF();
            private final Rect area = new Rect();
            private final Path capsulePath = new Path();
            private View drawingMenu;

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View view = (View) param.thisObject;
                if (drawingMenu == view || !isCloudMenu(view, menu) || !cloudSurfaceActive(view)
                        || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                float density = view.getResources().getDisplayMetrics().density;
                if (nativeBounds != null && menu.isInstance(view)
                        && nativeBounds.get(view) instanceof RectF rect && !rect.isEmpty()) {
                    capsule.set(rect);
                } else {
                    capsule.set(0, 0, view.getWidth(), view.getHeight());
                }
                if (!capsule.intersect(0, 0, view.getWidth(), view.getHeight()) || capsule.isEmpty()) {
                    return;
                }
                capsule.inset(density / 2, density / 2);
                capsule.offset(view.getScrollX(), view.getScrollY());
                float radius = capsule.height() / 2;
                Canvas canvas = (Canvas) param.args[0];
                capsule.roundOut(area);
                capsulePath.reset();
                capsulePath.addRoundRect(capsule, radius, radius, Path.Direction.CW);
                LiquidGlass.drawLiquidCapsule(canvas, view, lockWallpaper, area, capsulePath, radius);
                paint.setStyle(Paint.Style.FILL);
                View selectedItem = findSelectedCloudNavChild(view);
                if (selectedItem != null && selectedItem.getWidth() > 0 && selectedItem.getHeight() > 0) {
                    int[] menuLoc = new int[2];
                    int[] itemLoc = new int[2];
                    view.getLocationInWindow(menuLoc);
                    selectedItem.getLocationInWindow(itemLoc);
                    float left = itemLoc[0] - menuLoc[0] + view.getScrollX();
                    float top = itemLoc[1] - menuLoc[1] + view.getScrollY();
                    selectedPill.set(left, top, left + selectedItem.getWidth(), top + selectedItem.getHeight());
                    selectedPill.inset(4f * density, 5f * density);
                    if (selectedPill.intersect(capsule.left + 4f * density, capsule.top + 4f * density,
                            capsule.right - 4f * density, capsule.bottom - 4f * density)
                            && !selectedPill.isEmpty()) {
                        float pillRadius = selectedPill.height() / 2f;
                        paint.setColor(CLOUD_PILL_FILL);
                        canvas.drawRoundRect(selectedPill, pillRadius, pillRadius, paint);
                    }
                }
                drawingMenu = view;
                param.setObjectExtra("cloudNavCapsule", Boolean.TRUE);
            }

            private View findSelectedCloudNavChild(View root) {
                if (!(root instanceof ViewGroup group)) {
                    return null;
                }
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.getVisibility() != View.VISIBLE) {
                        continue;
                    }
                    if (isSelectedCloudTabItem(child, child)) {
                        return child;
                    }
                    View nested = findSelectedCloudNavChild(child);
                    if (nested != null) {
                        return nested;
                    }
                }
                return null;
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("cloudNavCapsule") != null) {
                    drawingMenu = null;
                }
            }
        };
        GlassModule.addHook(new ArrayList<>(), dispatch, drawCapsule);
        if (menu != null) {
            try {
                Method nativeDispatch = GlassModule.exact(menu, "dispatchDraw", Canvas.class);
                GlassModule.addHook(new ArrayList<>(), nativeDispatch, drawCapsule);
                GlassModule.deoptimizeIfAvailable(nativeDispatch);
            } catch (NoSuchMethodException ignored) {
            } catch (RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                installCloudNativeDrawHooks(menu, suppressPanel, frameworkDraw);
            } catch (RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        GlassModule.deoptimizeIfAvailable(dispatch);
        GlassModule.deoptimizeIfAvailable(frameworkDraw);

        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(TextView.class, "onDraw", Canvas.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        TextView label = (TextView) param.thisObject;
                        View item = cloudNavItem(label, menu);
                        int nativeColor = label.getCurrentTextColor();
                        if (item != null && currentTextColor != null && !isColorfulAccent(nativeColor)) {
                            param.setObjectExtra("cloudNavText", nativeColor);
                            int color = isSelectedCloudTabItem(label, item) ? TEXT_PRIMARY : CLOUD_NAV_MUTED;
                            currentTextColor.setInt(label, color);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        if (param.getObjectExtra("cloudNavText") instanceof Integer nativeColor) {
                            TextView label = (TextView) param.thisObject;
                            currentTextColor.setInt(label, nativeColor);
                            label.getPaint().setColor(nativeColor);
                        }
                    }
                });
        XC_MethodHook navIcon = new XC_MethodHook() {
            private final Paint paint = new Paint();
            private ImageView drawingIcon;

            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                ImageView icon = (ImageView) param.thisObject;
                View item = cloudNavItem(icon, menu);
                String entry = entryName(icon);
                if (item == null || entry.contains("badge") || entry.contains("red_dot")
                        || DarkOverlayAppearance.namedType(icon.getClass(), "Badge", "RedDot")
                        || icon.getWidth() <= 0 || icon.getHeight() <= 0
                        || drawingIcon == icon) {
                    return;
                }
                paint.setColorFilter(isSelectedCloudTabItem(icon, item) ? NAV_SELECTED_ICON : WHITE_ICON_PAINT.getColorFilter());
                int saved = ((Canvas) param.args[0]).saveLayer(0, 0, icon.getWidth(), icon.getHeight(), paint);
                drawingIcon = icon;
                param.setObjectExtra("cloudNavIcon", saved);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("cloudNavIcon") instanceof Integer saved) {
                    try {
                        ((Canvas) param.args[0]).restoreToCount(saved);
                    } finally {
                        drawingIcon = null;
                    }
                }
            }
        };
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(ImageView.class, "onDraw", Canvas.class), navIcon);
        try {
            Class<?> image = GlassModule.load(loader,
                    "com.coui.appcompat.bottomfloatingnavigationbar.COUIFadeMaskImageView");
            Method drawIcon = GlassModule.exact(image, "onDraw", Canvas.class);
            GlassModule.addHook(new ArrayList<>(), drawIcon, navIcon);
            GlassModule.deoptimizeIfAvailable(drawIcon);
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
        }
    }

    private static void installCloudNativeDrawHooks(Class<?> menu, XC_MethodHook suppressPanel,
            Method frameworkDraw) {
        for (String name : new String[] {"onDraw", "drawPanelStroke"}) {
            try {
                Method draw = GlassModule.exact(menu, name, Canvas.class);
                GlassModule.addHook(new ArrayList<>(), draw, suppressPanel);
                GlassModule.deoptimizeIfAvailable(draw);
            } catch (NoSuchMethodException ignored) {
            }
        }
        for (String name : new String[] {"updateBlurEffect", "applyPanelBackground", "updateOuterShadow"}) {
            try {
                GlassModule.addHook(new ArrayList<>(), GlassModule.exact(menu, name), suppressPanel);
            } catch (NoSuchMethodException ignored) {
            }
        }

        try {
            Method nativeDraw = GlassModule.exact(menu, "draw", Canvas.class);
            GlassModule.addHook(new ArrayList<>(), nativeDraw, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                    if (cloudSurfaceActive((View) param.thisObject)) {
                        XposedBridge.invokeOriginalMethod(frameworkDraw, param.thisObject, param.args);
                        param.setResult(null);
                    }
                }
            });
            GlassModule.deoptimizeIfAvailable(nativeDraw);
        } catch (NoSuchMethodException ignored) {
        }

    }

    private static boolean isCloudMenu(View view, Class<?> menu) {
        if (!(view instanceof ViewGroup group)) {
            return false;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            if ("cloud_tab_homepage".equals(entryName(group.getChildAt(i)))) {
                return true;
            }
        }
        return menu != null && menu.isInstance(view)
                && !"compact_navigation_view".equals(entryName(view));
    }

    private static View cloudNavItem(View view, Class<?> menu) {
        for (View child = view, parent = parentView(child); parent != null; child = parent, parent = parentView(parent)) {
            if (isCloudMenu(parent, menu)) {
                return cloudSurfaceActive(parent) ? child : null;
            }
        }
        return null;
    }

    private static boolean isSelectedCloudTabItem(View view, View item) {
        for (View node = view; node != null; node = parentView(node)) {
            if (node.isSelected() || node instanceof android.widget.Checkable checkable && checkable.isChecked()) {
                return true;
            }
            for (int state : node.getDrawableState()) {
                if (state == android.R.attr.state_checked || state == android.R.attr.state_selected) {
                    return true;
                }
            }
            if (node == item) {
                break;
            }
        }
        return false;
    }

    static boolean cloudSurfaceActive(View view) {
        return isTrackedWindow(view) && DarkOverlayAppearance.pageReady(lockWallpaper, false);
    }

    private static void installFloatingNavIconTint(ClassLoader loader, Class<?> menu)
            throws ReflectiveOperationException {
        Class<?> icon = GlassModule.load(loader,
                "com.coui.appcompat.bottomfloatingnavigationbar.COUIFadeMaskImageView");
        Method drawIcon = GlassModule.exact(icon, "onDraw", Canvas.class);
        GlassModule.addHook(new ArrayList<>(), drawIcon, new XC_MethodHook() {
            private final Paint paint = new Paint();

            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!isTrackedWindow(view) || !(view.getParent() instanceof View item)
                        || !menu.isInstance(item.getParent())
                        || !ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                    return;
                }
                paint.setColorFilter(item.isSelected() ? NAV_SELECTED_ICON : NAV_UNSELECTED_ICON);
                Canvas canvas = (Canvas) param.args[0];
                int saved = canvas.saveLayer(0, 0, view.getWidth(), view.getHeight(), paint);
                param.setObjectExtra("navIconLayer", saved);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("navIconLayer") instanceof Integer saved) {
                    ((Canvas) param.args[0]).restoreToCount(saved);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(drawIcon);
    }

    private static ColorFilter whiteIconFilter(float opacityScale) {
        return new ColorMatrixColorFilter(new float[] {
                0, 0, 0, 0, 255,
                0, 0, 0, 0, 255,
                0, 0, 0, 0, 255,
                0, 0, 0, opacityScale, 0
        });
    }

    private static void tintFloatingNavItems(View node) {
        if (node instanceof TextView tv) {
            boolean selected = tv.isSelected() || (tv.getParent() instanceof View p && p.isSelected());
            int target = selected ? TEXT_PRIMARY : TEXT_HEADER_MUTED;
            if (tv.getAlpha() != 1f) {
                tv.setAlpha(1f);
            }
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        } else if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                tintFloatingNavItems(group.getChildAt(i));
            }
        }
    }

    private static final WeakHashMap<WebView, BusinessHallAppearance.FlatPanels> MANUAL_PANELS = new WeakHashMap<>();
    private static final String MANUAL_GEOMETRY = """
            (() => {
                const rows = [];
                for (const el of document.querySelectorAll('[data-ng-card="1"]')) {
                    const r = el.getBoundingClientRect();
                    if (!r.width || !r.height || r.bottom < -innerHeight || r.top > innerHeight * 2) continue;
                    const css = getComputedStyle(el);
                    if (css.visibility === 'hidden' || css.display === 'none') continue;
                    rows.push([r.left + scrollX, r.top + scrollY, r.right + scrollX, r.bottom + scrollY,
                        parseFloat(css.borderTopLeftRadius) || 0].map(Math.round));
                    if (rows.length === 64) break;
                }
                return [innerWidth, rows];
            })()
            """;

    private static void installManualWebViewTheme() {
        try {
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(WebView.class, "onDraw", Canvas.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            WebView web = (WebView) param.thisObject;
                            BusinessHallAppearance.FlatPanels panels = MANUAL_PANELS.get(web);
                            if (panels == null || !web.isShown()) return;
                            LockWallpaper follow = ensureWallpaper(web.getContext());
                            int mode = follow.cardMode();
                            if (!follow.supportsGlassSampling()
                                    || (mode != SurfaceOptions.FLAT_GLASS && mode != SurfaceOptions.GLASS)) {
                                MANUAL_PANELS.remove(web);
                                return;
                            }
                            panels.draw((Canvas) param.args[0], web, follow, mode);
                            panels.measureIfDue(web, 450L);
                        }
                    });
            XC_MethodHook scheduleTheme = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.thisObject instanceof WebView webView) {
                        LockWallpaper wallpaper = ensureWallpaper(webView.getContext());
                        if (wallpaper.pageWallpaperReady()) {
                            applyManualWebViewTheme(webView, wallpaper, true);
                        }
                    }
                }
            };
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(WebView.class, "loadUrl", String.class), scheduleTheme);
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(WebView.class, "loadUrl", String.class, Map.class), scheduleTheme);
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(WebView.class, "setWebViewClient", WebViewClient.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.hasThrowable() || !(param.args[0] instanceof WebViewClient client)) {
                                return;
                            }
                            hookWebViewClientFinished(client.getClass());
                        }
                    });
            hookWebViewClientFinished(WebViewClient.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static void hookWebViewClientFinished(Class<?> clientClass) {
        if (!HOOKED_WEB_CLIENTS.add(clientClass)) {
            return;
        }
        try {
            Method finished = clientClass.getMethod("onPageFinished", WebView.class, String.class);
            if (!HOOKED_WEB_CLIENTS.add(finished.getDeclaringClass()) && finished.getDeclaringClass() != clientClass) {
                return;
            }
            GlassModule.addHook(new ArrayList<>(), finished, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && param.args[0] instanceof WebView webView) {
                        LockWallpaper wallpaper = ensureWallpaper(webView.getContext());
                        if (wallpaper.pageWallpaperReady()) {
                            applyManualWebViewTheme(webView, wallpaper, true);
                        }
                    }
                }
            });
        } catch (NoSuchMethodException | RuntimeException ignored) {
        }
    }

    private static boolean isFeedbackActivity(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) {
                return "FeedbackActivity".equals(activity.getClass().getSimpleName());
            }
            Context base = wrapper.getBaseContext();
            if (base == context) {
                break;
            }
            context = base;
        }
        return false;
    }

    private static void trackFeedbackWebBackdrops(WebView webView) {
        ViewParent content = webView.getParent();
        while (content instanceof View view && view.getId() != android.R.id.content) {
            content = view.getParent();
        }
        if (!(content instanceof View)) {
            return;
        }
        for (ViewParent parent = webView.getParent(); parent != content && parent instanceof View view;
                parent = view.getParent()) {
            if (FEEDBACK_WEB_BACKDROPS.put(view, Boolean.TRUE) == null) {
                view.invalidate();
            }
        }
    }

    private static void applyManualWebViewTheme(WebView webView, LockWallpaper wallpaper, boolean force) {
        boolean feedback = isFeedbackActivity(webView.getContext());
        if (feedback) {
            trackFeedbackWebBackdrops(webView);
        }
        webView.setBackgroundColor(Color.TRANSPARENT);
        long now = android.os.SystemClock.uptimeMillis();
        String curUrl = webView.getUrl();
        int wallpaperMode = wallpaper.cardMode();
        boolean curNight = isNight(webView.getResources());
        boolean supportsGlass = wallpaper.supportsGlassSampling();
        boolean modeChanged;
        synchronized (MANUAL_WEB_INJECTED) {
            ManualWebState prev = MANUAL_WEB_INJECTED.get(webView);
            if (!force && prev != null && Objects.equals(prev.url(), curUrl)
                    && prev.cardMode() == wallpaperMode && prev.night() == curNight
                    && prev.supportsGlass() == supportsGlass
                    && now - prev.at() < 800L) {
                return;
            }
            modeChanged = prev != null && (prev.cardMode() != wallpaperMode
                    || prev.supportsGlass() != supportsGlass);
            MANUAL_WEB_INJECTED.put(webView,
                    new ManualWebState(curUrl, wallpaperMode, curNight, supportsGlass, now));
        }
        boolean styleCards = wallpaperMode != SurfaceOptions.DEFAULT;
        boolean glassMode = wallpaperMode != SurfaceOptions.COLOR;
        boolean flatGlassMode = wallpaperMode == SurfaceOptions.FLAT_GLASS;
        boolean nativeGlassPanels = styleCards && glassMode && supportsGlass
                && (flatGlassMode || wallpaperMode == SurfaceOptions.GLASS);
        MaterialParams mp = MaterialParams.current();
        int blurPct = mp.glassBlur();
        int blurPx = blurPct <= 0 ? 0 : Math.max(1, Math.min(32, Math.round(10f * blurPct / 100f)));
        float specScale = Math.max(0f, Math.min(2.0f, mp.glassSpecular() / 100f));
        float tintScale = Math.max(0f, Math.min(2.0f, mp.glassTint() / 100f));
        int grainPct = glassMode ? mp.glassGrain() : 0;
        float bodyBase = Math.max(0.08f, Math.min(0.42f, (100 - wallpaper.params().transparency()) / 100f * 0.34f));
        float bodyAlpha = Math.min(0.78f, bodyBase * tintScale);
        String cardFill;
        String subCardFill;
        String cardShadow = "none";
        String subCardShadow = "none";
        String cardBlur = "";
        String subCardBlur = "";
        if (!glassMode) {
            int c = LockWallpaper.resolvePageColor(wallpaper.surfaceColor(), curNight);
            int r = Color.red(c);
            int g = Color.green(c);
            int b = Color.blue(c);
            cardFill = "rgba(" + r + "," + g + "," + b + ",0.86)";
            subCardFill = "rgba(" + Math.min(255, r + 18) + "," + Math.min(255, g + 18) + ","
                    + Math.min(255, b + 18) + ",0.72)";
        } else if (nativeGlassPanels) {
            cardFill = "transparent";
            subCardFill = String.format(java.util.Locale.US, "rgba(255,255,255,%.2f)", 0.10f * tintScale);
            grainPct = 0;
            cardBlur = "none";
            subCardBlur = "none";
        } else {
            String sheen = String.format(java.util.Locale.US, "%.2f", Math.min(0.34f, 0.18f * specScale));
            String topHi = String.format(java.util.Locale.US, "%.2f", Math.min(0.34f, 0.11f * specScale));
            String alphaStr = String.format(java.util.Locale.US, "%.2f", bodyAlpha);
            String alphaDeep = String.format(java.util.Locale.US, "%.2f", Math.min(0.84f, bodyAlpha * 1.18f));
            String subAlpha = String.format(java.util.Locale.US, "%.2f", Math.min(0.45f, bodyAlpha * 0.65f));
            cardFill = "radial-gradient(120% 90% at 14% 6%,rgba(255,255,255," + sheen
                    + ") 0%,rgba(255,255,255,0) 48%),linear-gradient(180deg,rgba(255,255,255," + topHi
                    + ") 0%,rgba(16,24,38," + alphaStr + ") 32%,rgba(16,24,38," + alphaDeep
                    + ") 78%,rgba(255,255,255," + topHi + ") 100%)";
            subCardFill = "linear-gradient(180deg,rgba(255,255,255," + topHi
                    + ") 0%,rgba(16,24,38," + subAlpha + ") 40%,rgba(16,24,38," + alphaStr + ") 100%)";
            if (specScale > 0.01f) {
                String edgeTop = String.format(java.util.Locale.US, "%.2f", Math.min(0.95f, 0.72f * specScale));
                String edgeSide = String.format(java.util.Locale.US, "%.2f", Math.min(0.82f, 0.36f * specScale));
                String edgeBot = String.format(java.util.Locale.US, "%.2f", Math.min(0.86f, 0.48f * specScale));
                String bloom = String.format(java.util.Locale.US, "%.2f", Math.min(0.36f, 0.16f * specScale));
                cardShadow = "inset 0 1.5px 1.5px rgba(255,255,255," + edgeTop
                        + "),inset 0 -1.5px 2px rgba(255,255,255," + edgeBot
                        + "),inset 1.5px 0 1.5px rgba(255,255,255," + edgeSide
                        + "),inset -1.5px 0 1.5px rgba(255,255,255," + edgeSide
                        + "),inset 0 0 12px rgba(255,255,255," + bloom
                        + "),0 6px 18px rgba(0,0,0,0.20)";
                subCardShadow = "inset 0 1px 1px rgba(255,255,255," + edgeBot
                        + "),inset 0 -1px 1px rgba(255,255,255," + edgeSide
                        + "),inset 0 0 8px rgba(255,255,255," + bloom + ")";
            } else {
                cardShadow = "0 6px 18px rgba(0,0,0,0.20)";
            }
            cardBlur = blurPx > 0 ? "blur(" + blurPx + "px) saturate(1.42) brightness(1.06)" : "none";
            subCardBlur = blurPx > 0 ? "blur(" + Math.max(1, blurPx / 2) + "px) saturate(1.25)" : "none";
        }
        String wpUri = "";
        float[] wpGeo = LockWallpaper.webViewBackdropGeometry(webView);
        View rootView = webView.getRootView();
        int rootW = rootView != null ? rootView.getWidth() : 0;
        int rootH = rootView != null ? rootView.getHeight() : 0;
        int[] snapshot = new int[]{rootW, rootH, Math.round(wpGeo[0]), Math.round(wpGeo[1])};
        boolean firstGeo;
        synchronized (MANUAL_WEB_GEO) {
            firstGeo = MANUAL_WEB_GEO.put(webView, snapshot) == null;
        }
        if (firstGeo) {
            webView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (!(v instanceof WebView wv) || !wv.isAttachedToWindow()) return;
                View r = wv.getRootView();
                int cw = r != null ? r.getWidth() : 0;
                int ch = r != null ? r.getHeight() : 0;
                if (cw <= 0 || ch <= 0) return;
                float[] curGeo = LockWallpaper.webViewBackdropGeometry(wv);
                int[] curSnap = new int[]{cw, ch, Math.round(curGeo[0]), Math.round(curGeo[1])};
                boolean changed;
                synchronized (MANUAL_WEB_GEO) {
                    int[] prev = MANUAL_WEB_GEO.get(wv);
                    changed = prev == null || prev[0] != curSnap[0] || prev[1] != curSnap[1]
                            || prev[2] != curSnap[2] || prev[3] != curSnap[3];
                    if (changed) {
                        MANUAL_WEB_GEO.put(wv, curSnap);
                    }
                }
                if (changed) {
                    wv.post(() -> {
                        LockWallpaper cur = ensureWallpaper(wv.getContext());
                        if (wv.isAttachedToWindow() && cur.pageWallpaperReady()) {
                            applyManualWebViewTheme(wv, cur, true);
                        }
                    });
                }
            });
        }
        int accentColor = wallpaper.surfaceColor();
        int ar = Color.red(accentColor);
        int ag = Color.green(accentColor);
        int ab = Color.blue(accentColor);
        String badgeBg = "rgba(" + ar + "," + ag + "," + ab + ",0.42)";
        String badgeBorder = "rgba(" + Math.min(255, ar + 90) + "," + Math.min(255, ag + 90) + ","
                + Math.min(255, ab + 90) + ",0.45)";
        String js = buildManualWebThemeJs(cardFill, subCardFill, cardShadow, subCardShadow, cardBlur,
                subCardBlur, grainPct, glassMode, feedback, styleCards, wpUri, wpGeo, badgeBg, badgeBorder);
        Runnable inject = () -> {
            if (!webView.isAttachedToWindow()) {
                return;
            }
            LockWallpaper cur = ensureWallpaper(webView.getContext());
            if (!cur.pageWallpaperReady()) {
                return;
            }
            if (feedback) {
                trackFeedbackWebBackdrops(webView);
            }
            webView.setBackgroundColor(Color.TRANSPARENT);
            try {
                if (cur.cardMode() != wallpaperMode) return;
                if (nativeGlassPanels && cur.supportsGlassSampling()) {
                    BusinessHallAppearance.FlatPanels panels = MANUAL_PANELS.computeIfAbsent(webView,
                            ignored -> new BusinessHallAppearance.FlatPanels(MANUAL_GEOMETRY));
                    webView.evaluateJavascript(js, ignored -> panels.measure(webView));
                    if (modeChanged) {
                        webView.postInvalidateOnAnimation();
                    }
                } else {
                    MANUAL_PANELS.remove(webView);
                    webView.evaluateJavascript(js, null);
                }
            } catch (RuntimeException ignored) {
            }
        };
        webView.post(inject);
        if (force) {
            webView.postDelayed(inject, 450L);
            webView.postDelayed(inject, 1400L);
        }
    }

    private static String buildManualWebThemeJs(String cardFill, String subCardFill,
            String cardShadow, String subCardShadow, String cardBlur, String subCardBlur,
            int grainPct, boolean glassMode, boolean feedback, boolean styleCards,
            String wpUri, float[] wpGeo, String badgeBg, String badgeBorder) {
        String wpQuoted = org.json.JSONObject.quote(wpUri != null ? wpUri : "");
        int wpOffX = wpGeo != null && wpGeo.length >= 4 ? Math.round(wpGeo[0]) : 0;
        int wpOffY = wpGeo != null && wpGeo.length >= 4 ? Math.round(wpGeo[1]) : 0;
        int wpW = wpGeo != null && wpGeo.length >= 4 ? Math.round(wpGeo[2]) : 0;
        int wpH = wpGeo != null && wpGeo.length >= 4 ? Math.round(wpGeo[3]) : 0;
        return "(function(){"
                + "var CF='" + cardFill + "',SF='" + subCardFill + "',CS='" + cardShadow
                + "',SS='" + subCardShadow + "',CB='" + cardBlur + "',SB='" + subCardBlur
                + "',BB='" + badgeBg + "',BBD='" + badgeBorder
                + "',GP=" + grainPct + ",GM=" + glassMode + ",feedback=" + feedback
                + ",SC=" + styleCards + ",WP=" + wpQuoted + ",WX=" + wpOffX + ",WY=" + wpOffY
                + ",WW=" + wpW + ",WH=" + wpH + ";"
                + "function mkGrain(p){if(p<=0)return '';try{var s=64,c=document.createElement('canvas');"
                + "c.width=s;c.height=s;var x=c.getContext('2d'),im=x.createImageData(s,s),d=im.data,"
                + "sd=0x6d2b79f5,sc=Math.min(1,p/100);for(var i=0;i<s*s;i++){sd=(sd^(sd<<13))|0;"
                + "sd=(sd^(sd>>>17))|0;sd=(sd^(sd<<5))|0;var v=(sd&1)===0?255:0;"
                + "var a=Math.round((((sd>>>8)&255)*84/255)*sc),o=i<<2;d[o]=v;d[o+1]=v;d[o+2]=v;d[o+3]=a;}"
                + "x.putImageData(im,0,0);return 'url(\"'+c.toDataURL('image/png')+'\")';}catch(e){return '';}}"
                + "var GU=GM?mkGrain(GP):'';"
                + "function syncThemeCss(){"
                + "var ow=document.getElementById('__ng_svc_wp');if(ow)ow.remove();"
                + "var st=document.getElementById('__ng_service_style');"
                + "if(!st){st=document.createElement('style');st.id='__ng_service_style';"
                + "(document.head||document.documentElement).appendChild(st);}"
                + "var hasWp=GM&&WP&&WW>0&&WH>0;"
                + "if(hasWp){var rt=document.documentElement.style;rt.setProperty('--ng-wx',WX+'px');"
                + "rt.setProperty('--ng-wy',WY+'px');rt.setProperty('--ng-ww',WW+'px');rt.setProperty('--ng-wh',WH+'px');}"
                + "var bgRule;"
                + "if(GM&&CF==='transparent'){bgRule='background:transparent!important;';}else if(GM){var ls=[],sz=[],rp=[],ps=[],at=[];"
                + "if(GU){ls.push(GU);sz.push('16px 16px');rp.push('repeat');ps.push('0 0');at.push('scroll');}"
                + "ls.push(CF);var gc=CF.indexOf('radial-gradient')!==-1?2:1;"
                + "for(var gi=0;gi<gc;gi++){sz.push('100% 100%');rp.push('no-repeat');ps.push('0 0');at.push('scroll');}"
                + "if(hasWp){ls.push('url(\"'+WP+'\")');sz.push('var(--ng-ww) var(--ng-wh)');rp.push('no-repeat');"
                + "ps.push('var(--ng-wx) var(--ng-wy)');at.push('fixed');}"
                + "bgRule='background-color:transparent!important;background-image:'+ls.join(',')+'!important;'"
                + "+'background-size:'+sz.join(',')+'!important;background-repeat:'+rp.join(',')+'!important;'"
                + "+'background-position:'+ps.join(',')+'!important;background-attachment:'+at.join(',')+'!important;';}"
                + "else{bgRule='background:'+CF+'!important;';}"
                + "var subRule=GM&&SF.indexOf('gradient')!==-1"
                + "?('background-color:transparent!important;background-image:'+SF+'!important;')"
                + ":('background:'+SF+'!important;');"
                + "var blurRule=hasWp?'-webkit-backdrop-filter:none!important;backdrop-filter:none!important;':"
                + "(CB?('-webkit-backdrop-filter:'+CB+'!important;backdrop-filter:'+CB+'!important;'):'');"
                + "var subBlurRule=SB?('-webkit-backdrop-filter:'+SB+'!important;backdrop-filter:'+SB+'!important;'):'';"
                + "var bdRule=GM?'border:none!important;':'border:1px solid rgba(255,255,255,0.22)!important;';"
                + "var subBdRule=GM?'border:none!important;':'border:1px solid rgba(255,255,255,0.14)!important;';"
                + "if(!SC){st.textContent='html,body,#app{background:transparent!important;background-image:none!important;}';}"
                + "else{st.textContent='html,body,#app{background:transparent!important;background-image:none!important;}'"
                + "+'[data-ng-card=\"1\"]{'+bgRule+blurRule+bdRule+'box-shadow:'+CS+'!important;}'"
                + "+'[data-ng-card=\"sub\"]{'+subRule+subBlurRule+subBdRule+'box-shadow:'+SS+'!important;}';}"
                + "}"
                + "function pRgb(s){if(!s)return null;var m=s.match(/rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)(?:,\\s*([\\d.]+))?\\)/);"
                + "if(!m)return null;return[+m[1],+m[2],+m[3],m[4]===undefined?1:+m[4]];}"
                + "function isLightGray(c){if(!c||c[3]<0.65)return false;var mx=Math.max(c[0],c[1],c[2]),mn=Math.min(c[0],c[1],c[2]);"
                + "return mn>=224&&(mx-mn)<=20;}"
                + "function isDarkGray(c){if(!c||c[3]<0.25)return false;var mx=Math.max(c[0],c[1],c[2]),mn=Math.min(c[0],c[1],c[2]);"
                + "var lum=(0.299*c[0]+0.587*c[1]+0.114*c[2])/255;return(mx-mn)<=26&&lum<0.70;}"
                + "function isPale(c){return c&&c[3]>=0.5&&Math.min(c[0],c[1],c[2])>=185&&(c[0]+c[1]+c[2])/3>=210;}"
                + "function isDeepBlue(c){return c&&c[3]>=0.25&&c[2]>c[0]+40&&c[2]>c[1]+20"
                + "&&(0.299*c[0]+0.587*c[1]+0.114*c[2])/255<0.65;}"
                + "function hasPromoImg(el,r){if(r.width<140||r.height<60)return false;"
                + "var imgs=el.querySelectorAll('img');for(var i=0;i<imgs.length;i++){"
                + "var ir=imgs[i].getBoundingClientRect();if(ir.width>=r.width*0.55&&ir.height>=r.height*0.55)return true;}"
                + "return false;}"
                + "function apply(){"
                + "syncThemeCss();"
                + "if(!SC){var oldCards=document.querySelectorAll('[data-ng-card]');for(var k=0;k<oldCards.length;k++)oldCards[k].removeAttribute('data-ng-card');}"
                + "var vw=window.innerWidth||360;"
                + "var nodes=document.querySelectorAll('body *');"
                + "for(var i=0;i<nodes.length;i++){var el=nodes[i];var tag=el.tagName;"
                + "if(tag==='SCRIPT'||tag==='STYLE'||tag==='IMG'||tag==='VIDEO'||tag==='CANVAS'||tag==='SOURCE')continue;"
                + "if(el.id==='__ng_svc_wp'||el.closest('[data-ng-banner=\"1\"]'))continue;"
                + "var cs=getComputedStyle(el);var rect=el.getBoundingClientRect();"
                + "if(rect.width<=0||rect.height<=0)continue;"
                + "var bgImg=cs.backgroundImage;var hasUrlBg=bgImg&&bgImg.indexOf('url(')!==-1&&!el.hasAttribute('data-ng-card');"
                + "if(hasUrlBg&&rect.width>=vw*0.55&&rect.height>=70){el.setAttribute('data-ng-banner','1');continue;}"
                + "if(rect.width>=vw*0.65&&rect.height>=90&&rect.height<=260&&hasPromoImg(el,rect)){"
                + "el.setAttribute('data-ng-banner','1');continue;}"
                + "var bg=pRgb(cs.backgroundColor);"
                + "var fg=pRgb(cs.color);"
                + "var rad=parseFloat(cs.borderTopLeftRadius)||0;"
                + "var isFixed=cs.position==='fixed';"
                + "var feedbackBall=feedback&&isFixed&&rect.width<vw*0.5"
                + "&&Math.max(rect.width,rect.height)<=Math.min(rect.width,rect.height)*1.25"
                + "&&rad>=Math.min(rect.width,rect.height)*0.4;"
                + "if(feedback&&isFixed&&rect.top<=4&&rect.width>=vw*0.90){"
                + "el.style.setProperty('background','rgba(20,24,36,0.28)','important');"
                + "el.style.setProperty('backdrop-filter','blur(12px)','important');"
                + "el.style.setProperty('border','none','important');"
                + "el.style.setProperty('box-shadow','none','important');}"
                + "else if(SC&&feedback&&!feedbackBall&&!hasUrlBg&&isPale(bg)&&rad>=6&&rect.height>=28"
                + "&&(tag==='BUTTON'||el.getAttribute('role')==='button'||Math.max(bg[0],bg[1],bg[2])-Math.min(bg[0],bg[1],bg[2])>=8)){"
                + "el.style.setProperty('background','rgba(255,255,255,0.18)','important');"
                + "el.style.setProperty('border','1px solid rgba(255,255,255,0.28)','important');"
                + "el.style.setProperty('border-radius','999px','important');"
                + "el.style.setProperty('box-shadow','none','important');"
                + "el.setAttribute('data-ng-feedback-button','1');}"
                + "else if(SC&&!feedback&&!hasUrlBg&&rect.height<=32&&rect.width<=140&&isDeepBlue(fg)"
                + "&&((rad>=6&&el.textContent.trim())||el.textContent.trim()==='本机设备'||el.closest('[data-ng-blue-badge]'))){"
                + "if(!el.closest('[data-ng-blue-badge]')){"
                + "el.style.setProperty('background',BB,'important');"
                + "el.style.setProperty('border','1px solid '+BBD,'important');"
                + "el.style.setProperty('border-radius','999px','important');"
                + "el.setAttribute('data-ng-blue-badge','1');}"
                + "el.style.setProperty('color','#E0F2FE','important');}"
                + "else if(!hasUrlBg&&(isLightGray(bg)||(feedbackBall&&isPale(bg)))&&!el.closest('[data-ng-blue-badge]')){"
                + "if(rad<6&&rect.width>=vw*0.90&&!isFixed){"
                + "el.style.setProperty('background','transparent','important');"
                + "el.style.setProperty('background-image','none','important');}"
                + "else if(!SC){el.removeAttribute('data-ng-card');el.setAttribute('data-ng-native-card','1');}"
                + "else if(isFixed){el.style.setProperty('background','rgba(34,38,52,0.78)','important');"
                + "el.style.setProperty('border','1px solid rgba(255,255,255,0.28)','important');"
                + "el.style.setProperty('box-shadow','none','important');el.setAttribute('data-ng-card','fixed');}"
                + "else{var nested=el.parentElement&&el.parentElement.closest('[data-ng-card=\"1\"]');"
                + "el.style.removeProperty('background');el.style.removeProperty('background-image');"
                + "el.style.removeProperty('border');el.style.removeProperty('box-shadow');"
                + "el.style.removeProperty('backdrop-filter');el.style.removeProperty('-webkit-backdrop-filter');"
                + "el.setAttribute('data-ng-card',nested?'sub':'1');}"
                + "}"
                + "var inNativeCard=!SC&&el.closest('[data-ng-native-card=\"1\"]');"
                + "if((isDarkGray(fg)||isDeepBlue(fg))&&el.closest('[data-ng-feedback-button]')){"
                + "el.style.setProperty('color','#FFFFFF','important');"
                + "}else if(!inNativeCard&&isDarkGray(fg)){"
                + "var lum=(0.299*fg[0]+0.587*fg[1]+0.114*fg[2])/255;"
                + "el.style.setProperty('color',lum<0.32?'rgba(255,255,255,0.96)':'rgba(255,255,255,0.72)','important');"
                + "}"
                + "if(!inNativeCard&&(tag==='svg'||tag==='SVG')&&rect.width<=28&&rect.height<=28){"
                + "var paths=el.querySelectorAll('path,polyline,line,circle');"
                + "for(var j=0;j<paths.length;j++){var p=paths[j],pcs=getComputedStyle(p);"
                + "if(isDarkGray(pRgb(pcs.fill)))p.style.setProperty('fill','rgba(255,255,255,0.78)','important');"
                + "if(isDarkGray(pRgb(pcs.stroke)))p.style.setProperty('stroke','rgba(255,255,255,0.78)','important');}}"
                + "var brc=pRgb(cs.borderRightColor),btc=pRgb(cs.borderTopColor);"
                + "if(!inNativeCard&&rect.width<=18&&rect.height<=18&&isDarkGray(brc)&&isDarkGray(btc)){"
                + "el.style.setProperty('border-right-color','rgba(255,255,255,0.72)','important');"
                + "el.style.setProperty('border-top-color','rgba(255,255,255,0.72)','important');}"
                + "}}"
                + "apply();"
                + "if(window.__ngObs)window.__ngObs.disconnect();var t=0;window.__ngObs=new MutationObserver(function(){"
                + "if(t)return;t=requestAnimationFrame(function(){t=0;apply();});});"
                + "if(window.__ngResize)window.removeEventListener('resize',window.__ngResize);"
                + "window.__ngResize=function(){if(t)return;t=requestAnimationFrame(function(){t=0;apply();});};"
                + "window.addEventListener('resize',window.__ngResize);"
                + "if(document.body)window.__ngObs.observe(document.body,{childList:true,subtree:true});"
                + "})();";
    }
}
