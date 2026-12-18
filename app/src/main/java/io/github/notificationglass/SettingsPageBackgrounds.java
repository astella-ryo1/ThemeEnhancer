package io.github.notificationglass;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.Checkable;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;

final class SettingsPageBackgrounds {
    private static final String APP_BAR_PACKAGE = "com.google.android.material.appbar.";
    private static final int HOME_ROOT = 0x7f0b0d62;
    private static final int CONTENT_PARENT = 0x7f0b0398;
    private static final int BLUR_OVERLAY = 0x7f0b01e0;
    private static final int ABL = 0x7f0b0016;
    private static final int ACTION_BAR = 0x7f0b006e;
    private static final int APP_BAR = 0x7f0b0110;
    private static final int APP_BAR_CONTAINER = 0x7f0b0111;
    private static final int HOME_APP_BAR = 0x7f0b0112;
    private static final int SIMPLE_HOME_APP_BAR = 0x7f0b0113;
    private static final int PREFERENCE_APP_BAR = 0x7f0b0132;
    private static final int HOME_COLLAPSING_TOOLBAR = 0x7f0b0343;
    private static final int COLLAPSING_TOOLBAR = 0x7f0b0344;
    private static final int BOTTOM_CLEAR_CONTAINER = 0x7f0b0326;
    private static final int STORAGE_CLEAR_CONTAINER = 0x7f0b0399;
    private static final int BOTTOM_CLEAR_BUTTON = 0x7f0b0325;
    private static final int STORAGE_CLEAR_BUTTON = 0x7f0b0282;
    private static final int PRIVACY_CONFIRM_ROOT = 0x7f0b0384;
    private static final int PRIVACY_CONFIRM_BODY = 0x7f0b0ae4;
    private static final int PRIVACY_CONFIRM_FACE = 0x7f0b01bd;
    private static final int PRIVACY_CONFIRM_DOTS = 0x7f0b0be3;
    private static final int PRIVACY_CONFIRM_KEYPAD = 0x7f0b082e;
    private static final int CONFIRM_PASSWORD_BASE = 0x7f0b073f;

    private static final Set<String> APP_LIST_CONTAINERS = Set.of(
            "manage_applications_apps_with_search", "manage_applications_apps_oplus",
            "manage_special_access_apps_oplus", "manage_apps_search_result_panel",
            "special_access_chip_group", "special_access_list_header", "list_container", "pinned_header",
            "search_result_panel", "search_empty_layout", "recycler_view", "list",
            "main_layout", "main_content_layout", "apps_list", "resultContainer", "search_content_layout",
            "resultList", "loading_container", "my_loading_container", "emptyContainer", "my_scroll_view",
            "scroll_view", "container_searchView_below_toolbar", "background_mask_searchView_below_toolbar");
    private static final List<String> APP_LIST_MARKERS = List.of(
            "apps_list", "resultContainer", "search_content_layout", "pinned_header", "special_access_chip_group");
    private static final Set<String> PAGE_BACKDROP_CONTAINERS = Set.of(
            "content_parent", "content_frame", "main_content", "container_material",
            "list_container", "recycler_view", "list", "scroll_view", "my_scroll_view",
            "action_bar_root", "main_layout", "main_content_layout",
            "loading_container", "my_loading_container", "emptyContainer");
    private static final String BLUR_OVERLAY_CLASS = "AppBarBlurOverlayView";

    private final Supplier<LockWallpaper> wallpaper;
    private final Predicate<Resources> active;
    private final Predicate<Resources> dim;
    private static final WeakHashMap<View, Boolean> WINDOWS = new WeakHashMap<>();

    private SettingsPageBackgrounds(Supplier<LockWallpaper> wallpaper, Predicate<Resources> active,
            Predicate<Resources> dim) {
        this.wallpaper = wallpaper;
        this.active = active;
        this.dim = dim;
    }

    static void install(ClassLoader loader, Supplier<LockWallpaper> wallpaper,
            Predicate<Resources> active, Predicate<Resources> dim) throws ReflectiveOperationException {
        SettingsPageBackgrounds pages = new SettingsPageBackgrounds(wallpaper, active, dim);
        Class<?> home = GlassModule.load(loader,
                "com.oplus.settings.feature.homepage.OplusSettingsHomepageActivity");
        Class<?> base = GlassModule.load(loader, "com.android.settings.core.SettingsBaseActivity");
        Class<?> couiAppBar = GlassModule.load(loader, APP_BAR_PACKAGE + "COUIAppBarLayout");
        Class<?> appBar = GlassModule.load(loader, APP_BAR_PACKAGE + "AppBarLayout");
        Class<?> couiToolbar = GlassModule.load(loader, APP_BAR_PACKAGE + "COUICollapsingToolbarLayout");
        Class<?> toolbar = GlassModule.load(loader, APP_BAR_PACKAGE + "CollapsingToolbarLayout");
        Method createHome = GlassModule.exact(home, "onCreate", Bundle.class);
        Method createBase = GlassModule.exact(base, "onCreate", Bundle.class);
        Method draw = GlassModule.exact(View.class, "draw", Canvas.class);
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            XC_MethodHook window = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable()) {
                        pages.applyWindow((Activity) param.thisObject);
                    }
                }
            };
            GlassModule.addHook(hooks, createHome, window);
            GlassModule.addHook(hooks, createBase, window);
            XC_MethodHook reapplyWindow = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Activity activity = (Activity) param.thisObject;
                    if (!param.hasThrowable() && isSettingsPageActivity(activity)) {
                        pages.applyWindow(activity);
                    }
                }
            };
            GlassModule.addHook(hooks, GlassModule.exact(Activity.class, "onPostCreate", Bundle.class), reapplyWindow);
            GlassModule.addHook(hooks, GlassModule.exact(Activity.class, "onResume"), reapplyWindow);
            GlassModule.addHook(hooks, GlassModule.exact(View.class, "setBackgroundDrawable", Drawable.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!(param.thisObject instanceof View view) || view != view.getRootView()
                                    || !isTrackedWindow(view)) {
                                return;
                            }
                            LockWallpaper follow = pages.wallpaper.get();
                            if (follow == null || !follow.isSettingsTheme()) {
                                return;
                            }
                            Drawable incoming = param.args[0] instanceof Drawable d
                                    ? d : new ColorDrawable(Color.TRANSPARENT);
                            Resources resources = view.getResources();
                            Drawable wrapped = follow.wrapSettings(incoming,
                                    () -> pages.dim.test(resources), () -> pages.active.test(resources));
                            if (wrapped != incoming) {
                                param.args[0] = wrapped;
                            }
                        }
                    });
            XC_MethodHook suppressBlurOverlay = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (isBlurOverlay(view) && pages.headerWallpaperReady(view)) {
                        param.setResult(null);
                    }
                }
            };
            GlassModule.addHook(hooks, draw, suppressBlurOverlay);
            try {
                Class<?> overlay = GlassModule.load(loader, "com.coui.appcompat.toolbar.AppBarBlurOverlayView");
                Method onDraw = GlassModule.exact(overlay, "onDraw", Canvas.class);
                GlassModule.addHook(hooks, onDraw, suppressBlurOverlay);
                GlassModule.deoptimizeIfAvailable(onDraw);
            } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            }
            GlassModule.addHook(hooks, GlassModule.exact(ViewGroup.class, "dispatchDraw", Canvas.class),
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            View view = (View) param.thisObject;
                            if (!CardAppearance.isSettingsGuessCard(view) || !isTrackedWindow(view)) {
                                return;
                            }
                            LockWallpaper follow = pages.wallpaper.get();
                            if (follow != null) {
                                CardAppearance.drawSettingsIconCard(view, (Canvas) param.args[0], follow);
                            }
                        }
                    });
            GlassModule.addHook(hooks, drawBackground, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (!isTrackedWindow(view)) {
                        return;
                    }
                    LockWallpaper follow = pages.wallpaper.get();
                    if (follow == null) {
                        return;
                    }
                    Canvas canvas = (Canvas) param.args[0];
                    if (isAiSearchResultRoot(view)) {
                        if (pages.headerWallpaperReady(view)) {
                            ensureAboveHomeAppBar(view);
                            if (follow.drawInWindow(canvas, view, pages.dim.test(view.getResources()))) {
                                param.setResult(null);
                            }
                        }
                        return;
                    }
                    if (view.getParent() instanceof View host && isAiSearchResultRoot(host)
                            && pages.headerWallpaperReady(host)) {
                        boolean changed = ensureDrawable(host) | ensureAboveHomeAppBar(host);
                        if (changed) {
                            host.postInvalidateOnAnimation();
                        }
                        if ("ai_search_result_recycler_view".equals(entryName(view))) {
                            if (follow.drawInWindow(canvas, view, pages.dim.test(view.getResources()))) {
                                param.setResult(null);
                            }
                            return;
                        }
                    }
                    if (CardAppearance.isSettingsGuessCard(view)) {
                        if (CardAppearance.canDrawSettingsIconCard(view, follow)) {
                            CardAppearance.syncNativeBackgroundBounds(view);
                            param.setResult(null);
                        }
                        return;
                    }
                    if (CardAppearance.drawSettingsIconCard(view, canvas, follow)) {
                        param.setResult(null);
                        return;
                    }
                    if (CardAppearance.drawSettingsMessageCard(view, canvas, follow, entryName(view))) {
                        param.setResult(null);
                        return;
                    }
                    if (!CardAppearance.hasAppListBackground(view)
                            && CardAppearance.drawSettingsSearchSurface(view, canvas, follow, entryName(view))) {
                        param.setResult(null);
                        return;
                    }
                    if (isIntroOrFooterTextRow(view)) {
                        follow.observeView(view);
                        if (follow.settingsWallpaperReady() || follow.cardMode() != SurfaceOptions.DEFAULT) {
                            param.setResult(null);
                            return;
                        }
                    }
                    if (isAppListPage(view)) {
                        if (CardAppearance.hasAppListBackground(view)) {
                            return;
                        }
                        if (CardAppearance.drawAppListRow(view, canvas, follow)) {
                            param.setResult(null);
                            return;
                        }
                        if (isAppListContainer(view)) {
                            follow.observeView(view);
                            if (follow.settingsWallpaperReady()) {
                                param.setResult(null);
                            }
                            return;
                        }
                    }
                    if (CardAppearance.isCardListView(view)) {
                        follow.observeView(view);
                        if (DarkOverlayAppearance.ready(follow, true)
                                && CardAppearance.drawCardListBackground(view, canvas, follow)) {
                            param.setResult(null);
                        }
                        return;
                    }
                    if (!CardAppearance.hasAppListBackground(view) && isPageBackdropContainer(view)) {
                        follow.observeView(view);
                        if (follow.settingsWallpaperReady()) {
                            param.setResult(null);
                            return;
                        }
                    }
                    if (isStickyBottomBar(view) && pages.headerWallpaperReady(view)) {
                        if (follow.drawInWindow(canvas, view, pages.dim.test(view.getResources()))) {
                            param.setResult(null);
                        }
                        return;
                    }
                    boolean overlay = isBlurOverlay(view);
                    if ((overlay || isTitleBar(view)) && pages.headerWallpaperReady(view)
                            && (overlay || hasTitleBarAncestor(view)
                                || follow.drawInWindow(canvas, view, pages.dim.test(view.getResources())))) {
                        param.setResult(null);
                    }
                }
            });
            hookToolbarButtonBackground(hooks, drawBackground,
                    view -> isTrackedWindow(view) ? pages.wallpaper.get() : null);
            for (Class<?> bar : List.of(couiAppBar, appBar)) {
                pages.wrapScrim(hooks, bar, "setStatusBarForeground");
                pages.hookTitleBarDrawFlags(hooks, bar);
            }
            for (Class<?> collapsing : List.of(couiToolbar, toolbar)) {
                pages.wrapScrim(hooks, collapsing, "setContentScrim");
                pages.wrapScrim(hooks, collapsing, "setStatusBarScrim");
                pages.hookTitleBarDrawFlags(hooks, collapsing);
            }
            for (String toolbarName : new String[] {
                    "com.coui.appcompat.toolbar.COUIToolbar",
                    "androidx.appcompat.widget.Toolbar"
            }) {
                try {
                    pages.hookTitleBarDrawFlags(hooks, GlassModule.load(loader, toolbarName));
                } catch (ClassNotFoundException ignored) {
                }
            }
            GlassModule.deoptimizeIfAvailable(draw);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            hooks.forEach(XC_MethodHook.Unhook::unhook);
            throw error;
        }
    }

    static boolean isTrackedWindow(View view) {
        synchronized (WINDOWS) {
            return WINDOWS.containsKey(view.getRootView());
        }
    }

    static boolean isIntroOrFooterTextRow(View view) {
        if (!(view instanceof ViewGroup group) || view.isClickable() || CardAppearance.isCardListView(view)) {
            return false;
        }
        if (!(view.getParent() instanceof View parent)
                || !parent.getClass().getName().contains("RecyclerView")) {
            return false;
        }
        View widgetFrame = view.findViewById(android.R.id.widget_frame);
        if (widgetFrame != null && widgetFrame.getVisibility() == View.VISIBLE) {
            if (!(widgetFrame instanceof ViewGroup wg) || hasVisibleChild(wg)) {
                return false;
            }
        }
        if (containsInteractiveOrBadgeChild(group)) {
            return false;
        }
        View summaryView = view.findViewById(android.R.id.summary);
        boolean hasVisibleSummary = summaryView instanceof TextView stv
                && stv.getVisibility() == View.VISIBLE
                && stv.getText() != null && stv.getText().length() > 0;
        View titleView = view.findViewById(android.R.id.title);
        boolean hasVisibleTitle = titleView instanceof TextView ttv
                && ttv.getVisibility() == View.VISIBLE
                && ttv.getText() != null && ttv.getText().length() > 0;
        if (hasVisibleSummary && !hasVisibleTitle) {
            return true;
        }
        String selfEntry = entryName(view);
        if (selfEntry.contains("top_intro") || selfEntry.contains("footer_preference")
                || selfEntry.contains("intro_preference")) {
            return true;
        }
        return hasIntroOrFooterChildMarker(group);
    }

    private static boolean hasVisibleChild(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).getVisibility() == View.VISIBLE) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsInteractiveOrBadgeChild(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (child instanceof Checkable || child instanceof android.widget.Button
                    || child instanceof android.widget.SeekBar || child instanceof android.widget.EditText) {
                return true;
            }
            String childEntry = entryName(child);
            if ("coui_jump".equals(childEntry) || "coui_preference_widget_jump".equals(childEntry)
                    || "coui_statusText1".equals(childEntry) || "assignment".equals(childEntry)) {
                return true;
            }
            if (child instanceof ViewGroup nested && containsInteractiveOrBadgeChild(nested)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasIntroOrFooterChildMarker(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            String childEntry = entryName(child);
            if ("settingslib_learn_more".equals(childEntry) || "top_intro_text".equals(childEntry)
                    || "preference_footer".equals(childEntry) || "footer_text".equals(childEntry)) {
                return true;
            }
            if (child instanceof ViewGroup nested && hasIntroOrFooterChildMarker(nested)) {
                return true;
            }
        }
        return false;
    }

    static boolean isAppListPage(View view) {
        synchronized (WINDOWS) {
            return Boolean.TRUE.equals(WINDOWS.get(view.getRootView()));
        }
    }

    private static boolean isAppListActivity(Activity activity) {
        if (!"com.android.settings".equals(activity.getPackageName())) {
            return false;
        }
        return switch (activity.getClass().getSimpleName()) {
            case "ManageApplicationsActivity", "SpecialAccessSettingsActivity",
                    "AppSpecialAccessSettingsMainActivity" -> true;
            default -> false;
        };
    }

    private static boolean isSubSettingsHost(Activity activity) {
        String name = activity.getClass().getSimpleName();
        return "com.android.settings".equals(activity.getPackageName())
                && ("OplusSubSettings".equals(name) || "SubSettings".equals(name));
    }

    private static boolean isSettingsPageActivity(Activity activity) {
        if (activity == null || !"com.android.settings".equals(activity.getPackageName())) {
            return false;
        }
        Window window = activity.getWindow();
        if (window == null || window.isFloating()) {
            return false;
        }
        WindowManager.LayoutParams lp = window.getAttributes();
        if (lp != null && lp.type >= WindowManager.LayoutParams.FIRST_SUB_WINDOW) {
            return false;
        }
        if (isAppListActivity(activity) || isSubSettingsHost(activity)) {
            return true;
        }
        String simple = activity.getClass().getSimpleName();
        if (simple.contains("Dialog") || simple.contains("Prompt") || simple.contains("FallbackHome")
                || simple.contains("Transparent") || simple.contains("Overlay")) {
            return false;
        }
        return activity.findViewById(HOME_ROOT) != null
                || activity.findViewById(CONTENT_PARENT) != null
                || activity.findViewById(android.R.id.content) != null;
    }

    private static boolean isPageBackdropContainer(View view) {
        if (view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        int id = view.getId();
        if (id == PRIVACY_CONFIRM_ROOT || id == PRIVACY_CONFIRM_BODY || id == PRIVACY_CONFIRM_FACE
                || id == PRIVACY_CONFIRM_DOTS || id == PRIVACY_CONFIRM_KEYPAD || id == CONFIRM_PASSWORD_BASE) {
            return true;
        }
        if (view.getParent() instanceof View parent && parent.getWidth() > 0
                && view.getWidth() < parent.getWidth() * 0.7f) {
            return false;
        }
        if (id == android.R.id.content || id == CONTENT_PARENT) {
            return true;
        }
        if (PAGE_BACKDROP_CONTAINERS.contains(entryName(view))) {
            return true;
        }
        if (view instanceof ViewGroup && !(view instanceof Button) && !(view instanceof TextView)
                && !(view instanceof Checkable) && !(view instanceof EditText)
                && isPrivacyConfirmActivity(view.getContext())
                && isOpaqueDarkColorBackground(view.getBackground())) {
            return true;
        }
        return view instanceof ViewGroup && (hasType(view, "COUIPercentWidthFrameLayout")
                || hasType(view, "RecyclerView"));
    }

    private static boolean isStickyBottomBar(View view) {
        int id = view.getId();
        if (id == BOTTOM_CLEAR_CONTAINER || id == STORAGE_CLEAR_CONTAINER) {
            return true;
        }
        if (!(view instanceof ViewGroup group) || view instanceof Button || view instanceof TextView) {
            return false;
        }
        Context context = view.getContext();
        if (context == null || !"com.android.settings".equals(context.getPackageName())) {
            return false;
        }
        if (view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        if (!(view.getParent() instanceof View parent) || parent.getWidth() <= 0
                || view.getWidth() < parent.getWidth() * 0.8f) {
            return false;
        }
        if (parent.getHeight() > 0 && view.getBottom() < parent.getHeight() * 0.7f) {
            return false;
        }
        String entry = entryName(view);
        if (entry.contains("bottom_clear") || entry.contains("clear_button")
                || entry.contains("clear_btn") || entry.contains("storage_clear")) {
            return true;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            int childId = group.getChildAt(i).getId();
            if (childId == BOTTOM_CLEAR_BUTTON || childId == STORAGE_CLEAR_BUTTON) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPrivacyConfirmActivity(Context context) {
        Activity activity = unwrapActivity(context);
        if (activity == null) {
            return false;
        }
        String name = activity.getClass().getName();
        return (name.contains("Confirm") || name.contains("Reset"))
                && (name.contains("Privacy") || name.contains("Password"));
    }

    private static Activity unwrapActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) {
                return activity;
            }
            Context next = wrapper.getBaseContext();
            if (next == current) {
                break;
            }
            current = next;
        }
        return current instanceof Activity activity ? activity : null;
    }

    private static boolean isOpaqueDarkColorBackground(Drawable background) {
        if (!(background instanceof ColorDrawable colorDrawable)) {
            return false;
        }
        int color = colorDrawable.getColor();
        return Color.alpha(color) >= 240 && Color.red(color) <= 40
                && Color.green(color) <= 40 && Color.blue(color) <= 40;
    }

    private static void watchAppListMarkers(View decor, String packageName) {
        Resources resources = decor.getResources();
        int[] ids = APP_LIST_MARKERS.stream().mapToInt(name -> resources.getIdentifier(name, "id", packageName))
                .filter(id -> id != 0).toArray();
        int pinnedHeaderId = resources.getIdentifier("pinned_header", "id", packageName);
        int aiSearchRootId = resources.getIdentifier("ai_search_result_root", "id", packageName);
        if (ids.length == 0 && aiSearchRootId == 0) {
            return;
        }
        Runnable update = () -> {
            boolean appList = false;
            for (int id : ids) {
                View marker = decor.findViewById(id);
                if (marker != null && (id != pinnedHeaderId
                        || (marker.getVisibility() == View.VISIBLE
                            && marker.getWidth() > 0 && marker.getHeight() > 0))) {
                    appList = true;
                    break;
                }
            }
            synchronized (WINDOWS) {
                WINDOWS.put(decor, appList);
            }
            if (aiSearchRootId != 0) {
                View aiRoot = decor.findViewById(aiSearchRootId);
                if (aiRoot != null) {
                    ensureDrawable(aiRoot);
                    ensureAboveHomeAppBar(aiRoot);
                }
            }
        };
        update.run();
        decor.getViewTreeObserver().addOnGlobalLayoutListener(update::run);
    }

    static boolean isAppListContainer(View view) {
        if (view.getId() == android.R.id.content || hasType(view, "SearchEmptyLayout")
                || view instanceof ViewGroup && (hasType(view, "COUIPercentWidthFrameLayout")
                        || hasType(view, "RecyclerView"))) {
            return true;
        }
        return APP_LIST_CONTAINERS.contains(entryName(view));
    }

    private boolean headerWallpaperReady(View view) {
        LockWallpaper follow = wallpaper.get();
        if (follow == null || !isTrackedWindow(view) || !active.test(view.getResources())) {
            return false;
        }
        follow.observeView(view);
        return follow.settingsWallpaperReady();
    }

    private static boolean isAiSearchResultRoot(View view) {
        return view.getId() != View.NO_ID
                && view.getParent() instanceof View parent
                && parent.getId() == HOME_ROOT
                && "ai_search_result_root".equals(entryName(view));
    }

    private static boolean ensureAboveHomeAppBar(View overlay) {
        if (!(overlay.getParent() instanceof ViewGroup parent)) {
            return false;
        }
        float maxZ = overlay.getZ();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View sibling = parent.getChildAt(i);
            if (sibling != overlay && sibling.getVisibility() == View.VISIBLE) {
                float siblingZ = sibling.getZ();
                if (siblingZ > maxZ) {
                    maxZ = siblingZ;
                }
            }
        }
        if (maxZ > overlay.getZ()) {
            overlay.setTranslationZ(maxZ - overlay.getElevation() + 1f);
            return true;
        }
        return false;
    }

    private static boolean isBlurOverlay(View view) {
        return hasType(view, BLUR_OVERLAY_CLASS) || view.getId() == BLUR_OVERLAY
                || "blur_overlay".equals(entryName(view));
    }

    private static boolean hasType(View view, String name) {
        for (Class<?> type = view.getClass(); type != null && type != View.class; type = type.getSuperclass()) {
            if (name.equals(type.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private static String entryName(View view) {
        if (view.getId() == View.NO_ID) {
            return "";
        }
        try {
            return view.getResources().getResourceEntryName(view.getId());
        } catch (Resources.NotFoundException unavailable) {
            return "";
        }
    }

    static void hookToolbarButtonBackground(List<XC_MethodHook.Unhook> hooks, Method drawBackground,
            Function<View, LockWallpaper> wallpaper) {
        // The generic control hook also handles some toolbar icons.
        GlassModule.addHook(hooks, drawBackground, new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST + 1) {
            private final Outline outline = new Outline();
            private final Rect bounds = new Rect();
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                Drawable background = view.getBackground();
                if (!hasVisibleBackground(background) || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                boolean named = isNamedToolbarButton(entryName(view));
                if (!named && !(view instanceof ImageButton || hasType(view, "OverflowMenuButton"))) {
                    return;
                }
                View parent = view.getParent() instanceof View host ? host : null;
                boolean wrapped = parent != null && isNamedToolbarButton(entryName(parent));
                if (!named && !wrapped && (parent == null || !(hasType(parent, "COUIToolbar")
                        || hasType(parent, "COUIActionMenuView")) || !isRound(background))) {
                    return;
                }
                LockWallpaper follow = wallpaper.apply(view);
                if (follow == null || !follow.modificationsEnabled() || !DarkOverlayAppearance.pageReady(follow, false)) {
                    return;
                }
                follow.observeView(view);
                if (!wrapped || !hasVisibleBackground(parent.getBackground())) {
                    boolean pressed = view.isPressed();
                    if (!pressed && view instanceof ViewGroup group) {
                        for (int i = 0; i < group.getChildCount(); i++) {
                            pressed |= group.getChildAt(i).isPressed();
                        }
                    }
                    paint.setColor(pressed
                            ? SubSettingsBackgrounds.FROSTED_PRESSED : SubSettingsBackgrounds.BACK_CIRCLE_BG);
                    float radius = Math.min(Math.min(view.getWidth(), view.getHeight()) / 2f,
                            18f * view.getResources().getDisplayMetrics().density);
                    ((Canvas) param.args[0]).drawCircle(view.getScrollX() + view.getWidth() / 2f,
                            view.getScrollY() + view.getHeight() / 2f, radius, paint);
                }
                param.setResult(null);
            }

            private boolean isRound(Drawable background) {
                if (background.getCurrent() instanceof GradientDrawable gradient
                        && gradient.getShape() == GradientDrawable.OVAL) {
                    return true;
                }
                outline.setEmpty();
                background.getOutline(outline);
                return outline.getRect(bounds) && !bounds.isEmpty() && Math.abs(bounds.width() - bounds.height()) <= 1
                        && outline.getRadius() * 2f >= Math.min(bounds.width(), bounds.height()) - 1f;
            }
        });
    }

    private static boolean isNamedToolbarButton(String entry) {
        return "coui_toolbar_back_view".equals(entry) || "coui_toolbar_more_view".equals(entry);
    }

    private static boolean hasVisibleBackground(Drawable background) {
        return background != null && (!(background instanceof ColorDrawable color) || color.getAlpha() != 0);
    }

    private void applyWindow(Activity activity) {
        LockWallpaper follow = wallpaper.get();
        Window window = activity.getWindow();
        boolean appListActivity = isAppListActivity(activity);
        if (follow == null || !follow.isSettingsTheme() || window == null || window.isFloating()
                || !isSettingsPageActivity(activity)) {
            return;
        }
        View decor = window.getDecorView();
        boolean firstAttach;
        synchronized (WINDOWS) {
            firstAttach = WINDOWS.putIfAbsent(decor, appListActivity) == null;
        }
        Drawable original = decor.getBackground();
        Resources resources = activity.getResources();
        Drawable background = follow.wrapSettings(original == null
                ? new ColorDrawable(Color.TRANSPARENT) : original,
                () -> dim.test(resources), () -> active.test(resources));
        if (background != original) {
            window.setBackgroundDrawable(background);
        }
        if (firstAttach) {
            if (!appListActivity) {
                watchAppListMarkers(decor, activity.getPackageName());
            }
            Drawable mask = follow.track(new StatusBarWallpaper(decor));
            mask.setBounds(0, 0, decor.getWidth(), decor.getHeight());
            decor.getOverlay().add(mask);
            decor.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop,
                    oldRight, oldBottom) -> mask.setBounds(0, 0, right - left, bottom - top));
        }
        if (active.test(resources)) {
            enableTitleBarDraw(decor);
            decor.post(() -> {
                if (isTrackedWindow(decor) && active.test(decor.getResources())) {
                    enableTitleBarDraw(decor);
                }
            });
        }
    }

    private void hookTitleBarDrawFlags(List<XC_MethodHook.Unhook> hooks, Class<?> owner) {
        XC_MethodHook keepDrawable = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.thisObject instanceof View view
                        && isTrackedWindow(view)) {
                    LockWallpaper follow = wallpaper.get();
                    if (follow != null && active.test(view.getResources())) {
                        ensureDrawable(view);
                    }
                }
            }
        };
        try {
            Method updateWillNotDraw = owner.getDeclaredMethod("updateWillNotDraw");
            updateWillNotDraw.setAccessible(true);
            GlassModule.addHook(hooks, updateWillNotDraw, keepDrawable);
        } catch (NoSuchMethodException ignored) {
        }
        try {
            Method onLayout = owner.getDeclaredMethod("onLayout", boolean.class, int.class, int.class, int.class, int.class);
            onLayout.setAccessible(true);
            GlassModule.addHook(hooks, onLayout, keepDrawable);
        } catch (NoSuchMethodException ignored) {
        }
    }

    private static boolean ensureDrawable(View view) {
        boolean changed = false;
        if (view.willNotDraw()) {
            view.setWillNotDraw(false);
            changed = true;
        }
        if (view.getBackground() == null) {
            view.setBackground(new ColorDrawable(Color.TRANSPARENT));
            changed = true;
        }
        return changed;
    }

    private static void enableTitleBarDraw(View node) {
        if (isTitleBar(node)) {
            ensureDrawable(node);
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                enableTitleBarDraw(group.getChildAt(i));
            }
        }
    }

    private void wrapScrim(List<XC_MethodHook.Unhook> hooks, Class<?> owner, String method)
            throws ReflectiveOperationException {
        GlassModule.addHook(hooks, GlassModule.exact(owner, method, Drawable.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] instanceof Drawable original && !(original instanceof TitleScrim)) {
                    param.args[0] = new TitleScrim((View) param.thisObject, original);
                }
            }
        });
    }

    // The outer app bar masks scrolling rows. Nested toolbar backgrounds and scrims share that backdrop.
    private static boolean hasTitleBarAncestor(View view) {
        for (View node = view; node.getParent() instanceof View parent; node = parent) {
            if (isTitleBar(parent)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTitleBar(View view) {
        return switch (view.getId()) {
            case ABL, ACTION_BAR, APP_BAR, APP_BAR_CONTAINER, HOME_APP_BAR, SIMPLE_HOME_APP_BAR,
                    PREFERENCE_APP_BAR, HOME_COLLAPSING_TOOLBAR, COLLAPSING_TOOLBAR -> true;
            default -> isTitleBarClass(view);
        };
    }

    private static boolean isTitleBarClass(View view) {
        for (Class<?> type = view.getClass(); type != null && type != ViewGroup.class && type != View.class;
                type = type.getSuperclass()) {
            String name = type.getName();
            if ("com.google.android.material.appbar.AppBarLayout".equals(name)
                    || "com.google.android.material.appbar.CollapsingToolbarLayout".equals(name)
                    || "androidx.appcompat.widget.Toolbar".equals(name)
                    || "com.coui.appcompat.toolbar.COUIToolbar".equals(name)
                    || "SettingsCollapsableAppBarLayout".equals(type.getSimpleName())
                    || "SettingsCollapsingToolbarLayout".equals(type.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private final class StatusBarWallpaper extends Drawable {
        private final View decor;

        private StatusBarWallpaper(View decor) {
            this.decor = decor;
        }

        @Override
        public void draw(Canvas canvas) {
            LockWallpaper follow = wallpaper.get();
            WindowInsets insets = decor.getRootWindowInsets();
            Resources resources = decor.getResources();
            if (follow == null || insets == null || !active.test(resources) || !follow.settingsWallpaperReady()) {
                return;
            }
            Rect bounds = getBounds();
            int bottom = Math.min(bounds.bottom, insets.getInsets(WindowInsets.Type.statusBars()).top);
            if (bottom > bounds.top) {
                int save = canvas.save();
                try {
                    canvas.clipRect(bounds.left, bounds.top, bounds.right, bottom);
                    follow.drawInWindow(canvas, decor, dim.test(resources));
                } finally {
                    canvas.restoreToCount(save);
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

    private final class TitleScrim extends DrawableWrapper {
        private final View owner;

        private TitleScrim(View owner, Drawable original) {
            super(original);
            this.owner = owner;
        }

        @Override
        public void draw(Canvas canvas) {
            if (!isTitleBar(owner) || !headerWallpaperReady(owner)) {
                super.draw(canvas);
            }
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }
}
